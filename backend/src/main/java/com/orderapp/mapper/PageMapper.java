package com.orderapp.mapper;

import com.orderapp.dto.request.PageOptions;
import com.orderapp.dto.response.PageResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.function.Function;

public final class PageMapper {

    private PageMapper() {
    }

    /** sortProperty is supplied by a request's sort enum. */
    public static Pageable toPageable(PageOptions options, String sortProperty, PageOptions.Direction direction) {
        Sort.Direction springDirection = Sort.Direction.valueOf(direction.name());
        Sort sort = Sort.by(springDirection, sortProperty);
        if (!"id".equals(sortProperty)) {
            sort = sort.and(Sort.by(springDirection, "id"));
        }
        return PageRequest.of(options.pageNumber(), options.pageSize(), sort);
    }

    public static <S, T> PageResponse<T> toResponse(Page<S> page, Function<? super S, ? extends T> mapper) {
        Page<T> mapped = page.map(mapper);
        return new PageResponse<>(mapped.getContent(), mapped.getNumber(), mapped.getSize(),
                mapped.getTotalElements(), mapped.getTotalPages());
    }
}
