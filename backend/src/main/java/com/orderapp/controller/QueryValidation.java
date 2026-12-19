package com.orderapp.controller;

import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

@Component
class QueryValidation {

    private final Validator validator;

    QueryValidation(Validator validator) {
        this.validator = validator;
    }

    <T> T validate(T request) {
        var violations = validator.validate(request);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }
        return request;
    }
}
