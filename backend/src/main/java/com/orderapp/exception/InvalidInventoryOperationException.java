package com.orderapp.exception;

public class InvalidInventoryOperationException extends BusinessRuleViolationException {

    public InvalidInventoryOperationException(String message) {
        super(message);
    }

    public InvalidInventoryOperationException(String message, Throwable cause) {
        super(message, cause);
    }
}
