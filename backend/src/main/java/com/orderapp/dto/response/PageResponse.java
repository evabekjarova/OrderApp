package com.orderapp.dto.response;

import java.util.List;

public record PageResponse<T>(
        List<T> content,
        int pageNumber,
        int pageSize,
        long totalElements,
        int totalPages
) {
    public PageResponse {
        content = List.copyOf(content);
    }
}
