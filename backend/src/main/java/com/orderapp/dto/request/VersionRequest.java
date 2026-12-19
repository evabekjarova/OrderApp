package com.orderapp.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

/** The version of the resource being changed, or the parent order when removing an order item. */
public record VersionRequest(@NotNull @PositiveOrZero Long expectedVersion) {
}
