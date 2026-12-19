package com.orderapp.dto.response.order;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.orderapp.model.enums.OrderStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class OrderResponses {

    private OrderResponses() {
    }

    public record Summary(
            Long id,
            String orderNumber,
            LocalDate orderDate,
            String customerName,
            OrderStatus status,
            long itemCount,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal totalAmount,
            long version
    ) {
    }

    public record Detail(
            Long id,
            String orderNumber,
            LocalDate orderDate,
            Long customerId,
            String customerName,
            String customerEmail,
            String customerBillingAddress,
            OrderStatus status,
            String note,
            String currencyCode,
            LocalDateTime confirmedAt,
            LocalDateTime createdAt,
            LocalDateTime updatedAt,
            List<Item> items,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal totalAmount,
            long version
    ) {
        public Detail {
            items = List.copyOf(items);
        }
    }

    public record Item(
            Long id,
            Long productId,
            String productName,
            int quantity,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal unitPrice,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal lineTotal
    ) {
    }

    public record StatusHistoryEntry(
            Long id,
            Long orderId,
            OrderStatus fromStatus,
            OrderStatus toStatus,
            String reason,
            LocalDateTime changedAt
    ) {
    }
}
