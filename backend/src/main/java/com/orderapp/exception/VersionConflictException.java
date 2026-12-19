package com.orderapp.exception;

public class VersionConflictException extends BusinessRuleViolationException {

    public VersionConflictException(String resource, long id, long expected, long actual) {
        super(resource + " with ID " + id + " has version " + actual + ", but version " + expected + " was expected.");
    }

    public VersionConflictException(String resource, long id, long expected, Throwable cause) {
        super(resource + " with ID " + id + " changed while updating version " + expected + ".", cause);
    }
}
