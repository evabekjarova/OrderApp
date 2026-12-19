package com.orderapp.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.Nationalized;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "products", schema = "dbo")
public class Product extends NumberedEntity {

    @Generated
    @Column(name = "product_number", length = 23, nullable = false, updatable = false)
    private String productNumber;

    @Nationalized
    @Column(name = "name", length = 200, nullable = false)
    private String name;

    @Column(name = "unit_price", precision = 12, scale = 2, nullable = false)
    private BigDecimal unitPrice;

    @Column(name = "stock_quantity", nullable = false)
    private long stockQuantity;

    @Column(name = "low_stock_threshold", nullable = false)
    private long lowStockThreshold;

    @Column(name = "archived_at", columnDefinition = "datetime2(3)")
    private LocalDateTime archivedAt;
}
