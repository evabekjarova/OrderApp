package com.orderapp.service.impl;

import com.orderapp.exception.BusinessRuleViolationException;
import com.orderapp.exception.VersionConflictException;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import org.springframework.dao.OptimisticLockingFailureException;

final class ServiceChecks {

    private ServiceChecks() {
    }

    static <T> void validate(Validator validator, T request) {
        if (request == null) {
            throw new BusinessRuleViolationException("Request is required.");
        }
        var violations = validator.validate(request);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }
    }

    static void requireVersion(String resource, long id, long expectedVersion, long actualVersion) {
        if (expectedVersion != actualVersion) {
            throw new VersionConflictException(resource, id, expectedVersion, actualVersion);
        }
    }

    static void flushVersioned(Runnable flush, String resource, long id, long expectedVersion) {
        try {
            flush.run();
        } catch (OptimisticLockingFailureException exception) {
            throw new VersionConflictException(resource, id, expectedVersion, exception);
        }
    }
}
