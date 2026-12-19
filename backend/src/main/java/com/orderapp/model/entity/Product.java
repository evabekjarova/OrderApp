package com.orderapp.model.entity;

import com.orderapp.exception.BusinessRuleViolationException;
import com.orderapp.exception.InvalidInventoryOperationException;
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
import java.time.temporal.ChronoUnit;
import java.util.Objects;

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

    public Product(String name, BigDecimal unitPrice, long initialStock, long lowStockThreshold) {
        updateDetails(name, unitPrice, lowStockThreshold);
        if (initialStock < 0) {
            throw new InvalidInventoryOperationException("Initial stock must not be negative.");
        }
        stockQuantity = initialStock;
    }

    public void updateDetails(String name, BigDecimal unitPrice, long lowStockThreshold) {
        if (name == null || name.isBlank()) {
            throw new BusinessRuleViolationException("Product name is required.");
        }
        if (unitPrice == null || unitPrice.signum() < 0) {
            throw new BusinessRuleViolationException("Unit price must be non-negative.");
        }
        if (lowStockThreshold < 0) {
            throw new BusinessRuleViolationException("Low-stock threshold must not be negative.");
        }
        this.name = name;
        this.unitPrice = unitPrice;
        this.lowStockThreshold = lowStockThreshold;
    }

    public long restock(long quantity) {
        if (quantity <= 0) {
            throw new InvalidInventoryOperationException("Restock quantity must be positive.");
        }
        return changeStock(quantity);
    }

    public long adjustStock(long quantityDelta) {
        if (quantityDelta == 0) {
            throw new InvalidInventoryOperationException("Stock adjustment must change the balance.");
        }
        return changeStock(quantityDelta);
    }

    private long changeStock(long quantityDelta) {
        if (archivedAt != null) {
            throw new InvalidInventoryOperationException("Stock cannot be changed for an archived product.");
        }

        long newBalance;
        try {
            newBalance = Math.addExact(stockQuantity, quantityDelta);
        } catch (ArithmeticException exception) {
            throw new InvalidInventoryOperationException("Stock would exceed the supported quantity.", exception);
        }
        if (newBalance < 0) {
            throw new InvalidInventoryOperationException("Stock cannot be reduced below zero.");
        }

        long previousBalance = stockQuantity;
        stockQuantity = newBalance;
        return previousBalance;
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
