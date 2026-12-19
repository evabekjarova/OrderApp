package com.orderapp.dto.response.product;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public final class ProductResponses {

    private ProductResponses() {
    }

    public record Detail(
            Long id,
            String productNumber,
            String name,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal unitPrice,
            long stockQuantity,
            long lowStockThreshold,
            LocalDateTime archivedAt,
            LocalDateTime createdAt,
            LocalDateTime updatedAt,
            long version
    ) {
    }

    public record ListItem(
            Long id,
            String productNumber,
            String name,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal unitPrice,
            long stockQuantity,
            long lowStockThreshold,
            LocalDateTime archivedAt,
            long version
    ) {
    }

    public record Selection(
            Long id,
            String productNumber,
            String name,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal unitPrice,
            long stockQuantity
    ) {
    }
}
