package com.orderapp.dto.request.inventory;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.orderapp.dto.request.PageOptions;
import com.orderapp.dto.request.PageOptions.Direction;
import com.orderapp.model.enums.StockMovementType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

/** Filters movement history for the product or order identified by the caller. */
public record StockMovementSearch(
        StockMovementType movementType,
        LocalDateTime fromTime,
        LocalDateTime toTime,
        SortField sortBy,
        Direction direction,
        @Valid PageOptions page,
        ZoneId timeZone
) {
    public StockMovementSearch(StockMovementType movementType, LocalDateTime fromTime, LocalDateTime toTime,
                               SortField sortBy, Direction direction, PageOptions page) {
        this(movementType, fromTime, toTime, sortBy, direction, page, ZoneOffset.UTC);
    }

    public StockMovementSearch {
        sortBy = sortBy == null ? SortField.OCCURRED_AT : sortBy;
        direction = direction == null ? Direction.DESC : direction;
        page = page == null ? PageOptions.DEFAULT : page;
        timeZone = timeZone == null ? ZoneOffset.UTC : timeZone;
    }

    @JsonIgnore
    @AssertTrue(message = "toTime must be after fromTime")
    public boolean isTimeRangeValid() {
        return fromTime == null || toTime == null || toTime.isAfter(fromTime);
    }

    @JsonIgnore
    @AssertTrue(message = "From date cannot be in the future.")
    public boolean isFromDateAllowed() {
        return fromTime == null || fromTime.isBefore(startOfTomorrowUtc());
    }

    @JsonIgnore
    @AssertTrue(message = "To date cannot be in the future.")
    public boolean isToDateAllowed() {
        return toTime == null || !toTime.isAfter(startOfTomorrowUtc());
    }

    private LocalDateTime startOfTomorrowUtc() {
        return LocalDate.now(timeZone).plusDays(1).atStartOfDay(timeZone)
                .withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    public enum SortField {
        ID("id"),
        OCCURRED_AT("occurredAt"),
        MOVEMENT_TYPE("movementType"),
        QUANTITY_DELTA("quantityDelta");

        private final String property;

        SortField(String property) {
            this.property = property;
        }

        public String property() {
            return property;
        }
    }
}
