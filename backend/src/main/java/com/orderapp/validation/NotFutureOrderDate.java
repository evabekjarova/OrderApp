package com.orderapp.validation;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.Retention;
import java.lang.annotation.Target;
import java.time.LocalDate;
import java.time.ZoneId;

import static java.lang.annotation.ElementType.ANNOTATION_TYPE;
import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.ElementType.METHOD;
import static java.lang.annotation.ElementType.PARAMETER;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

@Target({FIELD, METHOD, PARAMETER, ANNOTATION_TYPE})
@Retention(RUNTIME)
@Constraint(validatedBy = NotFutureOrderDate.Validator.class)
public @interface NotFutureOrderDate {
    String message() default "Order date cannot be in the future.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<NotFutureOrderDate, LocalDate> {
        private static final ZoneId BUSINESS_ZONE = ZoneId.of("Europe/Skopje");

        @Override
        public boolean isValid(LocalDate value, ConstraintValidatorContext context) {
            if (value == null) return true;
            var clock = context.getClockProvider().getClock().withZone(BUSINESS_ZONE);
            return !value.isAfter(LocalDate.now(clock));
        }
    }
}
