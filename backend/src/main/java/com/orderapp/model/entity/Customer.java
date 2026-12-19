package com.orderapp.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.Nationalized;

import java.time.LocalDateTime;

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
    @Column(name = "email", length = 254)
    private String email;

    @Nationalized
    @Column(name = "phone", length = 40)
    private String phone;

    @Nationalized
    @Column(name = "billing_address", length = 500)
    private String billingAddress;

    @Column(name = "archived_at", columnDefinition = "datetime2(3)")
    private LocalDateTime archivedAt;
}
