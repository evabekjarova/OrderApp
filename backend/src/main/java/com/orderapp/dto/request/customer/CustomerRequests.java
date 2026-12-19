package com.orderapp.dto.request.customer;

import com.orderapp.dto.request.PageOptions;
import com.orderapp.dto.request.PageOptions.Direction;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import static com.orderapp.validation.InputText.trimToNull;

public final class CustomerRequests {

    private CustomerRequests() {
    }

    public record Create(
            @NotBlank @Size(max = 200) String name,
            @Email @Size(max = 254) String email,
            @Size(max = 40) String phone,
            @Size(max = 500) String billingAddress
    ) {
        public Create {
            name = trimToNull(name);
            email = trimToNull(email);
            phone = trimToNull(phone);
            billingAddress = trimToNull(billingAddress);
        }
    }

    public record Update(
            @NotBlank @Size(max = 200) String name,
            @Email @Size(max = 254) String email,
            @Size(max = 40) String phone,
            @Size(max = 500) String billingAddress,
            @NotNull @PositiveOrZero Long expectedVersion
    ) {
        public Update {
            name = trimToNull(name);
            email = trimToNull(email);
            phone = trimToNull(phone);
            billingAddress = trimToNull(billingAddress);
        }
    }

    // A null archived filter includes both active and archived customers.
    public record Search(
            @Size(max = 254) String search,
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

    public enum SortField {
        ID("id"),
        CUSTOMER_NUMBER("customerNumber"),
        NAME("name"),
        EMAIL("email"),
        PHONE("phone"),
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
