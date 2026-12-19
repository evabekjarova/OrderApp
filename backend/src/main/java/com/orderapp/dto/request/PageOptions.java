package com.orderapp.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record PageOptions(@Min(0) Integer pageNumber, @Min(1) @Max(100) Integer pageSize) {

    public static final PageOptions DEFAULT = new PageOptions(null, null);

    public PageOptions {
        pageNumber = pageNumber == null ? 0 : pageNumber;
        pageSize = pageSize == null ? 20 : pageSize;
    }

    @JsonIgnore
    @AssertTrue(message = "pageNumber and pageSize must produce a supported offset")
    public boolean isOffsetWithinRange() {
        return pageNumber < 0 || pageSize < 1 || (long) pageNumber * pageSize <= Integer.MAX_VALUE;
    }

    public enum Direction {
        ASC, DESC
    }
}
