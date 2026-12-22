package com.orderapp.exception;

import jakarta.persistence.LockTimeoutException;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.PessimisticLockException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import tools.jackson.core.JacksonException;

import java.net.URI;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final String VALIDATION = "VALIDATION_ERROR";
    private static final String INVALID_INPUT = "One or more request fields are invalid.";

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ProblemDetail> resourceNotFound(ResourceNotFoundException exception,
                                                           HttpServletRequest request) {
        return reply(problem(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", exception.getMessage(), request, List.of()));
    }

    @ExceptionHandler(BusinessRuleViolationException.class)
    public ResponseEntity<ProblemDetail> businessConflict(BusinessRuleViolationException exception,
                                                          HttpServletRequest request) {
        String code = switch (exception) {
            case VersionConflictException ignored -> "VERSION_CONFLICT";
            case InsufficientStockException ignored -> "INSUFFICIENT_STOCK";
            case InvalidInventoryOperationException ignored -> "INVALID_INVENTORY_OPERATION";
            default -> "BUSINESS_RULE_VIOLATION";
        };
        return reply(problem(HttpStatus.CONFLICT, code, exception.getMessage(), request, List.of()));
    }

    @ExceptionHandler(DuplicateCustomerEmailException.class)
    public ResponseEntity<ProblemDetail> duplicateCustomerEmail(HttpServletRequest request) {
        String message = DuplicateCustomerEmailException.MESSAGE;
        return reply(problem(HttpStatus.CONFLICT, "DUPLICATE_CUSTOMER_EMAIL", message, request,
                List.of(new FieldIssue("email", message))));
    }

    @ExceptionHandler({OptimisticLockingFailureException.class, OptimisticLockException.class})
    public ResponseEntity<ProblemDetail> optimisticConflict(HttpServletRequest request) {
        return reply(problem(HttpStatus.CONFLICT, "VERSION_CONFLICT", "The resource changed. Reload it and try again.",
                request, List.of()));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ProblemDetail> constraintViolation(ConstraintViolationException exception,
                                                             HttpServletRequest request) {
        var errors = exception.getConstraintViolations().stream()
                .map(violation -> new FieldIssue(violation.getPropertyPath().toString(), violation.getMessage()))
                .toList();
        return reply(problem(HttpStatus.BAD_REQUEST, VALIDATION, INVALID_INPUT, request, errors));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> unexpected(Exception exception, HttpServletRequest request) {
        if (exception instanceof PessimisticLockingFailureException || exception instanceof PessimisticLockException
                || exception instanceof LockTimeoutException || hasSqlServerCode(exception, 1205, 1222)) {
            var problem = problem(HttpStatus.SERVICE_UNAVAILABLE, "TRANSIENT_LOCK_CONFLICT",
                    "The resource is temporarily busy. Try again.", request, List.of());
            return ResponseEntity.status(problem.getStatus()).contentType(MediaType.APPLICATION_PROBLEM_JSON)
                    .header(HttpHeaders.RETRY_AFTER, "1").body(problem);
        }
        if (isCustomerEmailIndexViolation(exception)) {
            return duplicateCustomerEmail(request);
        }
        if (exception instanceof DuplicateKeyException || hasSqlServerCode(exception, 547, 2601, 2627)) {
            return reply(problem(HttpStatus.CONFLICT, "DATA_INTEGRITY_CONFLICT",
                    "The operation conflicts with existing data or a data constraint.", request, List.of()));
        }
        return reply(internal(exception, request));
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception exception, Object ignoredBody,
                                                              HttpHeaders headers, HttpStatusCode status,
                                                              WebRequest webRequest) {
        var request = ((ServletWebRequest) webRequest).getRequest();
        ProblemDetail problem;
        if (status.is5xxServerError()) {
            problem = internal(exception, request);
        } else if (status.value() == 400) {
            String detail = exception instanceof HttpMessageNotReadableException
                    ? "The request body contains malformed JSON or invalid field values." : INVALID_INPUT;
            problem = problem(status, VALIDATION, detail, request, mvcFieldIssues(exception));
        } else {
            String code = switch (status.value()) {
                case 404 -> "RESOURCE_NOT_FOUND";
                case 405 -> "METHOD_NOT_ALLOWED";
                case 406 -> "NOT_ACCEPTABLE";
                case 415 -> "UNSUPPORTED_MEDIA_TYPE";
                default -> "HTTP_" + status.value();
            };
            var standardStatus = HttpStatus.resolve(status.value());
            String detail = standardStatus == null ? "The request could not be processed." : standardStatus.getReasonPhrase();
            problem = problem(status, code, detail, request, List.of());
        }

        var responseHeaders = new HttpHeaders();
        responseHeaders.putAll(headers);
        responseHeaders.setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        return super.handleExceptionInternal(exception, problem, responseHeaders,
                HttpStatusCode.valueOf(problem.getStatus()), webRequest);
    }

    private static List<FieldIssue> mvcFieldIssues(Exception exception) {
        return switch (exception) {
            case MethodArgumentNotValidException validation ->
                    validation.getBindingResult().getAllErrors().stream().map(GlobalExceptionHandler::bindingError).toList();
            case HandlerMethodValidationException validation -> methodErrors(validation);
            case MissingServletRequestParameterException missing ->
                    List.of(new FieldIssue(missing.getParameterName(), "Required parameter is missing."));
            case MethodArgumentTypeMismatchException mismatch ->
                    List.of(new FieldIssue(mismatch.getName(), "Invalid value."));
            case TypeMismatchException mismatch ->
                    mismatch.getPropertyName() == null ? List.of() : List.of(new FieldIssue(mismatch.getPropertyName(), "Invalid value."));
            case HttpMessageNotReadableException unreadable -> jsonFieldIssues(unreadable);
            default -> List.of();
        };
    }

    private static List<FieldIssue> methodErrors(HandlerMethodValidationException validation) {
        var errors = new ArrayList<FieldIssue>();
        for (var result : validation.getParameterValidationResults()) {
            if (result instanceof ParameterErrors binding) {
                binding.getAllErrors().stream().map(GlobalExceptionHandler::bindingError).forEach(errors::add);
            } else {
                String name = result.getMethodParameter().getParameterName();
                for (var error : result.getResolvableErrors()) {
                    errors.add(new FieldIssue(name == null ? "request" : name, error.getDefaultMessage()));
                }
            }
        }
        return errors;
    }

    private static List<FieldIssue> jsonFieldIssues(HttpMessageNotReadableException exception) {
        if (exception.getCause() instanceof JacksonException jackson && !jackson.getPath().isEmpty()) {
            var property = jackson.getPath().getFirst().getPropertyName();
            if (property != null) {
                return List.of(new FieldIssue(property, "Invalid JSON value."));
            }
        }
        return List.of();
    }

    private static FieldIssue bindingError(ObjectError error) {
        if (error instanceof FieldError field) {
            return new FieldIssue(field.getField(), field.isBindingFailure() ? "Invalid value." : field.getDefaultMessage());
        }
        return new FieldIssue("request", error.getDefaultMessage());
    }

    private static boolean hasSqlServerCode(Throwable exception, int... codes) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql) {
                for (SQLException current = sql; current != null; current = current.getNextException()) {
                    for (int code : codes) {
                        if (current.getErrorCode() == code) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    private static boolean isCustomerEmailIndexViolation(Throwable exception) {
        String index = DuplicateCustomerEmailException.INDEX_NAME;
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof org.hibernate.exception.ConstraintViolationException hibernate
                    && index.equalsIgnoreCase(hibernate.getConstraintName())) {
                return true;
            }
            if (cause instanceof SQLException sql) {
                for (SQLException current = sql; current != null; current = current.getNextException()) {
                    String message = current.getMessage();
                    if (current.getErrorCode() == 2601 && message != null
                            && message.contains("'dbo.customers'") && message.contains("'" + index + "'")) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static ProblemDetail internal(Exception exception, HttpServletRequest request) {
        LOG.error("Unexpected API failure on {} {} ({})", request.getMethod(),
                request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE), exception.getClass().getSimpleName());
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
                "An unexpected error occurred. Try again later.", request, List.of());
    }

    private static ProblemDetail problem(HttpStatusCode status, String code, String detail, HttpServletRequest request,
                                         List<FieldIssue> fields) {
        var problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("urn:orderapp:problem:" + code.toLowerCase(Locale.ROOT).replace('_', '-')));
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("code", code);
        if (!fields.isEmpty()) {
            problem.setProperty("fieldErrors", fields.stream()
                    .sorted(Comparator.comparing(FieldIssue::field).thenComparing(FieldIssue::message))
                    .toList());
        }
        return problem;
    }

    private static ResponseEntity<ProblemDetail> reply(ProblemDetail problem) {
        return ResponseEntity.status(problem.getStatus()).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(problem);
    }

    private record FieldIssue(String field, String message) {

        private FieldIssue {
            message = message == null ? "Invalid value." : message;
        }
    }
}
