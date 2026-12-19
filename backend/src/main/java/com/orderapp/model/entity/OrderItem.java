package com.orderapp.model.entity;

import com.orderapp.exception.BusinessRuleViolationException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Nationalized;

import java.math.BigDecimal;
import java.util.Objects;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "order_items", schema = "dbo", uniqueConstraints =
        @UniqueConstraint(name = "UQ_order_items_order_product", columnNames = {"order_id", "product_id"}))
public class OrderItem extends AuditedEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false, foreignKey = @ForeignKey(name = "FK_order_items_order"))
    private Order order;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false, foreignKey = @ForeignKey(name = "FK_order_items_product"))
    private Product product;

    @Nationalized
    @Column(name = "product_name", length = 200, nullable = false)
    private String productName;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Column(name = "unit_price", precision = 12, scale = 2, nullable = false)
    private BigDecimal unitPrice;

    public OrderItem(Order order, Product product, int quantity, BigDecimal unitPrice) {
        this.order = Objects.requireNonNull(order);
        order.requireDraft();
        copyProductSnapshot(product);
        applyQuantityAndPrice(quantity, unitPrice);
    }

    public void updateDetails(int quantity, BigDecimal unitPrice) {
        order.requireDraft();
        applyQuantityAndPrice(quantity, unitPrice);
    }

    public void changeProduct(Product product) {
        order.requireDraft();
        copyProductSnapshot(product);
    }

    private void copyProductSnapshot(Product product) {
        this.product = Objects.requireNonNull(product);
        productName = product.getName();
    }

    private void applyQuantityAndPrice(int quantity, BigDecimal unitPrice) {
        if (quantity <= 0 || unitPrice == null || unitPrice.signum() < 0) {
            throw new BusinessRuleViolationException("An order item requires a positive quantity and a non-negative price.");
        }
        this.quantity = quantity;
        this.unitPrice = unitPrice;
    }
}
