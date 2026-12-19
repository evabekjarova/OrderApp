package com.orderapp.dto.response.customer;

import java.time.LocalDateTime;

public final class CustomerResponses {

    private CustomerResponses() {
    }

    public record Detail(
            Long id,
            String customerNumber,
            String name,
            String email,
            String phone,
            String billingAddress,
            LocalDateTime archivedAt,
            LocalDateTime createdAt,
            LocalDateTime updatedAt,
            long version
    ) {
    }

    public record ListItem(
            Long id,
            String customerNumber,
            String name,
            String email,
            String phone,
            LocalDateTime archivedAt,
            long version
    ) {
    }

    public record Selection(Long id, String customerNumber, String name) {
    }
}
