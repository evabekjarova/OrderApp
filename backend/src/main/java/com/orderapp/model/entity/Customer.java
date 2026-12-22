package com.orderapp.model.entity;

import com.orderapp.exception.BusinessRuleViolationException;
import com.orderapp.validation.CustomerFields;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Email;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.Nationalized;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "customers", schema = "dbo")
public class Customer extends NumberedEntity {

    @Generated
    @Column(name = "customer_number", length = 23, nullable = false, updatable = false)
    private String customerNumber;

    @Nationalized
    @Column(name = "name", length = 200, nullable = false)
    private String name;

    @Nationalized
    @Email
    @Column(name = "email", length = 254, nullable = false)
    private String email;

    @Nationalized
    @Column(name = "phone", length = 40, nullable = false)
    private String phone;

    @Nationalized
    @Column(name = "billing_address", length = 500, nullable = false)
    private String billingAddress;

    @Column(name = "archived_at", columnDefinition = "datetime2(3)")
    private LocalDateTime archivedAt;

    public Customer(String name, String email, String phone, String billingAddress) {
        updateDetails(name, email, phone, billingAddress);
    }

    public void updateDetails(String name, String email, String phone, String billingAddress) {
        String requiredName = required(name, "name");
        String requiredEmail = required(email, "email");
        String requiredPhone = required(phone, "phone");
        String requiredAddress = required(billingAddress, "billing address");
        if (!requiredPhone.matches(CustomerFields.PHONE)) {
            throw new BusinessRuleViolationException("Customer phone " + CustomerFields.PHONE_MESSAGE + ".");
        }
        this.name = requiredName;
        this.email = requiredEmail;
        this.phone = requiredPhone;
        this.billingAddress = requiredAddress;
    }

    private static String required(String value, String field) {
        String normalized = CustomerFields.normalize(value);
        if (normalized == null) {
            throw new BusinessRuleViolationException("Customer " + field + " is required.");
        }
        return normalized;
    }

    public void archive(LocalDateTime archivedAt) {
        if (this.archivedAt == null) {
            this.archivedAt = Objects.requireNonNull(archivedAt, "Archive time is required.")
                    .truncatedTo(ChronoUnit.MILLIS);
        }
    }

    public void reactivate() {
        archivedAt = null;
    }
}
