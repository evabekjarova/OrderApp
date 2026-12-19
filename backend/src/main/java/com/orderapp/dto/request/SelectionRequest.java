package com.orderapp.dto.request;

import jakarta.validation.constraints.Size;

/** Prefix for the active customer or product lookup. */
public record SelectionRequest(@Size(max = 200) String prefix) {
}
