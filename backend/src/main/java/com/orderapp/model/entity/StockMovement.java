package com.orderapp.model.entity;

import com.orderapp.exception.InvalidInventoryOperationException;
import com.orderapp.model.enums.StockMovementType;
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
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.Nationalized;

import java.time.LocalDateTime;
import java.util.Objects;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Immutable
@Entity
@Table(name = "stock_movements", schema = "dbo")
public class StockMovement extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false, foreignKey = @ForeignKey(name = "FK_stock_movements_product"))
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", foreignKey = @ForeignKey(name = "FK_stock_movements_order"))
    private Order order;

    @Enumerated(EnumType.STRING)
    @Column(name = "movement_type", length = 24, nullable = false)
    private StockMovementType movementType;

    @Column(name = "quantity_delta", nullable = false)
    private long quantityDelta;

    @Column(name = "balance_before", nullable = false)
    private long balanceBefore;

    @Column(name = "balance_after", nullable = false)
    private long balanceAfter;

    @Nationalized
    @Column(name = "reason", length = 500)
    private String reason;

    @Generated
    @Column(name = "occurred_at", nullable = false, updatable = false, columnDefinition = "datetime2(3)")
    private LocalDateTime occurredAt;

    private StockMovement(Product product, Order order, StockMovementType type, long balanceBefore, String reason) {
        long balanceAfter = product.getStockQuantity();
        long delta = balanceAfter - balanceBefore;
        boolean validDirection = switch (type) {
            case ORDER_DEDUCTION -> delta < 0;
            case ADJUSTMENT -> delta != 0;
            case INITIAL_STOCK, RESTOCK, ORDER_RESTORE -> delta > 0;
        };
        if (balanceBefore < 0 || !validDirection) {
            throw new InvalidInventoryOperationException("Stock movement balances do not match " + type + ".");
        }
        this.product = product;
        this.order = order;
        this.movementType = type;
        this.balanceBefore = balanceBefore;
        this.balanceAfter = balanceAfter;
        this.quantityDelta = delta;
        this.reason = reason;
    }

    public static StockMovement initialStock(Product product) {
        return new StockMovement(product, null, StockMovementType.INITIAL_STOCK, 0L, null);
    }

    public static StockMovement restock(Product product, long balanceBefore) {
        return new StockMovement(product, null, StockMovementType.RESTOCK, balanceBefore, null);
    }

    public static StockMovement adjustment(Product product, long balanceBefore, String reason) {
        if (reason == null || reason.isBlank() || reason.length() > 500) {
            throw new InvalidInventoryOperationException("Stock adjustment requires a reason of up to 500 characters.");
        }
        return new StockMovement(product, null, StockMovementType.ADJUSTMENT, balanceBefore, reason);
    }

    public static StockMovement orderDeduction(Order order, Product product, long balanceBefore) {
        return new StockMovement(product, Objects.requireNonNull(order), StockMovementType.ORDER_DEDUCTION,
                balanceBefore, null);
    }

    public static StockMovement orderRestoration(Order order, Product product, long balanceBefore, String reason) {
        return new StockMovement(product, Objects.requireNonNull(order), StockMovementType.ORDER_RESTORE,
                balanceBefore, reason);
    }
}
