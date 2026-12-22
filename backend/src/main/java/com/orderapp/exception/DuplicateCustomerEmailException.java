package com.orderapp.exception;

public final class DuplicateCustomerEmailException extends BusinessRuleViolationException {
    public static final String INDEX_NAME = "UX_customers_email_key";
    public static final String MESSAGE = "A customer with this email address already exists.";

    public DuplicateCustomerEmailException() {
        super(MESSAGE);
    }
}
