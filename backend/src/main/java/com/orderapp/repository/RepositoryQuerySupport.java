package com.orderapp.repository;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

final class RepositoryQuerySupport {

    private RepositoryQuerySupport() {
    }

    static String contains(String search) {
        return search == null || search.isBlank() ? null : "%" + escapeLike(search.strip()) + "%";
    }

    static String startsWith(String search) {
        return search == null || search.isBlank() ? null : escapeLike(search.strip()) + "%";
    }

    private static String escapeLike(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_").replace("[", "![");
    }

    static Pageable stable(Pageable pageable, Sort defaultSort) {
        Sort sort = pageable.getSort().isSorted() ? pageable.getSort() : defaultSort;
        if (sort.getOrderFor("id") == null) {
            sort = sort.and(Sort.by("id"));
        }
        return withSort(pageable, sort);
    }

    static Pageable withSort(Pageable pageable, Sort sort) {
        return pageable.isPaged()
                ? PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), sort)
                : Pageable.unpaged(sort);
    }
}
