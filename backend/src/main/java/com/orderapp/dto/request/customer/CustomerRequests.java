package com.orderapp.dto.request.customer;

import com.orderapp.dto.request.PageOptions;
import com.orderapp.dto.request.PageOptions.Direction;
import com.orderapp.validation.CustomerFields;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import static com.orderapp.validation.CustomerFields.normalize;

public final class CustomerRequests {

    private CustomerRequests() {
    }

    public record Create(
            @NotBlank @Size(max = 200) String name,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Pattern(regexp = CustomerFields.PHONE, message = CustomerFields.PHONE_MESSAGE)
            @Size(max = 40) String phone,
            @NotBlank @Size(max = 500) String billingAddress
    ) {
        public Create {
            name = normalize(name);
            email = normalize(email);
            phone = normalize(phone);
            billingAddress = normalize(billingAddress);
        }
    }

    public record Update(
            @NotBlank @Size(max = 200) String name,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Pattern(regexp = CustomerFields.PHONE, message = CustomerFields.PHONE_MESSAGE)
            @Size(max = 40) String phone,
            @NotBlank @Size(max = 500) String billingAddress,
            @NotNull @PositiveOrZero Long expectedVersion
    ) {
        public Update {
            name = normalize(name);
            email = normalize(email);
            phone = normalize(phone);
            billingAddress = normalize(billingAddress);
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
