package com.orderapp.dto.request.order;

import com.orderapp.validation.MoneyAmount;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;

public final class OrderItemRequests {

    private OrderItemRequests() {
    }

    /** A line supplied when creating the draft, before an order version exists. */
    public record Initial(
            @NotNull @Positive Long productId,
            @NotNull @Positive Integer quantity,
            @MoneyAmount BigDecimal unitPrice
    ) {
    }

    /** A null unit price requests the price from the product catalog. */
    public record Save(
            @NotNull @Positive Long productId,
            @NotNull @Positive Integer quantity,
            @MoneyAmount BigDecimal unitPrice,
            @NotNull @PositiveOrZero Long expectedOrderVersion
    ) {
    }
}
