package com.orderapp.exception;

public class BusinessRuleViolationException extends RuntimeException {

    public BusinessRuleViolationException(String message) {
        super(message);
    }

    protected BusinessRuleViolationException(String message, Throwable cause) {
        super(message, cause);
    }
}
