package com.orderapp.dto.request.product;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.orderapp.dto.request.PageOptions;
import com.orderapp.dto.request.PageOptions.Direction;
import com.orderapp.validation.MoneyAmount;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

import static com.orderapp.validation.InputText.trimToNull;

public final class ProductRequests {

    private ProductRequests() {
    }

    public record Create(
            @NotBlank @Size(max = 200) String name,
            @NotNull @MoneyAmount BigDecimal unitPrice,
            @PositiveOrZero Long initialStock,
            @PositiveOrZero Long lowStockThreshold
    ) {
        public Create {
            name = trimToNull(name);
            initialStock = initialStock == null ? 0L : initialStock;
            lowStockThreshold = lowStockThreshold == null ? 0L : lowStockThreshold;
        }
    }

    public record Update(
            @NotBlank @Size(max = 200) String name,
            @NotNull @MoneyAmount BigDecimal unitPrice,
            @NotNull @PositiveOrZero Long lowStockThreshold,
            @NotNull @PositiveOrZero Long expectedVersion
    ) {
        public Update {
            name = trimToNull(name);
        }
    }

    public record Restock(
            @NotNull @Positive Long quantity,
            @NotNull @PositiveOrZero Long expectedVersion
    ) {
    }

    public record AdjustStock(
            @NotNull Long quantityDelta,
            @NotBlank @Size(max = 500) String reason,
            @NotNull @PositiveOrZero Long expectedVersion
    ) {
        public AdjustStock {
            reason = trimToNull(reason);
        }

        @JsonIgnore
        @AssertTrue(message = "quantityDelta must not be zero")
        public boolean isNonZeroAdjustment() {
            return quantityDelta == null || quantityDelta != 0;
        }
    }

    // A null archived filter includes both active and archived products.
    public record Search(
            @Size(max = 200) String search,
            Boolean archived,
            SortField sortBy,
            Direction direction,
            @Valid PageOptions page
    ) {
        public Search {
            sortBy = sortBy == null ? SortField.NAME : sortBy;
            direction = direction == null ? Direction.ASC : direction;
            page = page == null ? PageOptions.DEFAULT : page;
        }
    }

    /** Lists active products at or below their individual stock thresholds. */
    public record LowStockSearch(SortField sortBy, Direction direction, @Valid PageOptions page) {
        public LowStockSearch {
            sortBy = sortBy == null ? SortField.STOCK_QUANTITY : sortBy;
            direction = direction == null ? Direction.ASC : direction;
            page = page == null ? PageOptions.DEFAULT : page;
        }
    }

    public enum SortField {
        ID("id"),
        PRODUCT_NUMBER("productNumber"),
        NAME("name"),
        UNIT_PRICE("unitPrice"),
        STOCK_QUANTITY("stockQuantity"),
        LOW_STOCK_THRESHOLD("lowStockThreshold"),
        ARCHIVED_AT("archivedAt");

        private final String property;

        SortField(String property) {
            this.property = property;
        }

        public String property() {
            return property;
        }
    }
}
