package com.orderapp.dto.response.inventory;

import com.orderapp.model.enums.StockMovementType;

import java.time.LocalDateTime;

public record StockMovementResponse(
        Long id,
        Long productId,
        Long orderId,
        StockMovementType movementType,
        long quantityDelta,
        long balanceBefore,
        long balanceAfter,
        String reason,
        LocalDateTime occurredAt
) {
}
