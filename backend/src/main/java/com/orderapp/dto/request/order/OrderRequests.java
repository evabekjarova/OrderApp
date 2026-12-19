package com.orderapp.dto.request.order;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.orderapp.dto.request.PageOptions;
import com.orderapp.dto.request.PageOptions.Direction;
import com.orderapp.model.enums.OrderStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

import static com.orderapp.validation.InputText.trimToNull;

public final class OrderRequests {

    private OrderRequests() {
    }

    public record Create(
            @NotNull @Positive Long customerId,
            @NotNull LocalDate orderDate,
            @Size(max = 2000) String note
    ) {
        public Create {
            note = trimToNull(note);
        }
    }

    public record Update(
            @NotNull @Positive Long customerId,
            @NotNull LocalDate orderDate,
            @Size(max = 2000) String note,
            @NotNull @PositiveOrZero Long expectedVersion
    ) {
        public Update {
            note = trimToNull(note);
        }
    }

    /** The source order ID is supplied separately. The new draft uses the requested date. */
    public record Copy(@NotNull LocalDate orderDate) {
    }

    public record ChangeStatus(
            @NotNull OrderStatus targetStatus,
            @NotNull @PositiveOrZero Long expectedVersion,
            @Size(max = 500) String reason
    ) {
        public ChangeStatus {
            reason = trimToNull(reason);
        }
    }

    public record Search(
            @Size(max = 200) String search,
            OrderStatus status,
            @Positive Long customerId,
            LocalDate fromDate,
            LocalDate toDate,
            SortField sortBy,
            Direction direction,
            @Valid PageOptions page
    ) {
        public Search {
            sortBy = sortBy == null ? SortField.ORDER_DATE : sortBy;
            direction = direction == null ? Direction.DESC : direction;
            page = page == null ? PageOptions.DEFAULT : page;
        }

        @JsonIgnore
        @AssertTrue(message = "toDate must be on or after fromDate")
        public boolean isDateRangeValid() {
            return fromDate == null || toDate == null || !toDate.isBefore(fromDate);
        }
    }

    public enum SortField {
        ID("id"),
        ORDER_NUMBER("orderNumber"),
        ORDER_DATE("orderDate"),
        CUSTOMER_NAME("customerName"),
        STATUS("status"),
        ITEM_COUNT("itemCount"),
        TOTAL_AMOUNT("totalAmount"),
        VERSION("version");

        private final String property;

        SortField(String property) {
            this.property = property;
        }

        public String property() {
            return property;
        }
    }
}
