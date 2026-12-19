package com.orderapp.model.entity;

import com.orderapp.exception.BusinessRuleViolationException;
import com.orderapp.model.enums.OrderStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.Nationalized;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity(name = "SalesOrder")
@Table(name = "orders", schema = "dbo")
public class Order extends NumberedEntity {

    @Generated
    @Column(name = "order_number", length = 23, nullable = false, updatable = false)
    private String orderNumber;

    @Column(name = "order_date", nullable = false)
    private LocalDate orderDate;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false, foreignKey = @ForeignKey(name = "FK_orders_customer"))
    private Customer customer;

    @Nationalized
    @Column(name = "customer_name", length = 200, nullable = false)
    private String customerName;

    @Nationalized
    @Column(name = "customer_email", length = 254)
    private String customerEmail;

    @Nationalized
    @Column(name = "customer_billing_address", length = 500)
    private String customerBillingAddress;

    @Nationalized
    @Column(name = "note", length = 2000)
    private String note;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "currency_code", length = 3, nullable = false, updatable = false)
    private String currencyCode = "EUR";

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 16, nullable = false)
    private OrderStatus status = OrderStatus.DRAFT;

    @Column(name = "confirmed_at", columnDefinition = "datetime2(3)")
    private LocalDateTime confirmedAt;

    @Column(name = "deleted_at", columnDefinition = "datetime2(3)")
    private LocalDateTime deletedAt;

    public Order(Customer customer, LocalDate orderDate, String note) {
        copyCustomerSnapshot(customer);
        this.orderDate = Objects.requireNonNull(orderDate);
        this.note = note;
    }

    public void updateDetails(LocalDate orderDate, String note) {
        requireDraft();
        this.orderDate = Objects.requireNonNull(orderDate);
        this.note = note;
    }

    public void changeCustomer(Customer customer) {
        requireDraft();
        copyCustomerSnapshot(customer);
    }

    public void softDelete(LocalDateTime deletedAt) {
        requireDraft();
        this.deletedAt = Objects.requireNonNull(deletedAt).truncatedTo(ChronoUnit.MILLIS);
    }

    public void requireDraft() {
        if (status != OrderStatus.DRAFT || deletedAt != null) {
            throw new BusinessRuleViolationException("Only a non-deleted draft order can be modified.");
        }
    }

    public void requireTransitionTo(OrderStatus target) {
        if (deletedAt != null) {
            throw new BusinessRuleViolationException("A deleted order cannot change status.");
        }
        if (!status.canTransitionTo(target)) {
            throw new BusinessRuleViolationException("Order status cannot change from " + status + " to " + target + ".");
        }
    }

    public void transitionTo(OrderStatus target, LocalDateTime occurredAt) {
        requireTransitionTo(target);
        if (target == OrderStatus.CONFIRMED) {
            confirmedAt = Objects.requireNonNull(occurredAt).truncatedTo(ChronoUnit.MILLIS);
        }
        status = target;
    }

    private void copyCustomerSnapshot(Customer customer) {
        this.customer = Objects.requireNonNull(customer);
        customerName = customer.getName();
        customerEmail = customer.getEmail();
        customerBillingAddress = customer.getBillingAddress();
    }
}
