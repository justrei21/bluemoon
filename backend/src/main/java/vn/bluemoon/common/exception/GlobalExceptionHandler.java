package vn.bluemoon.common.exception;

import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import vn.bluemoon.common.dto.ApiErrorResponse;

/**
 * Central MVC exception mapper adhering to the Phase 1 API error contract.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private static final int MYSQL_DUPLICATE_KEY_ERROR_CODE = 1062;
    private static final int MAX_CAUSE_DEPTH = 32;
    private static final String DEFAULT_FIELD_MESSAGE = "Invalid value";

    private final Clock clock;

    public GlobalExceptionHandler(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleMethodArgumentNotValid(MethodArgumentNotValidException ex) {
        Map<String, String> fields = new LinkedHashMap<>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            String message = safeMessage(fieldError.getDefaultMessage(), DEFAULT_FIELD_MESSAGE);
            fields.putIfAbsent(fieldError.getField(), message);
        }
        if (fields.isEmpty()) {
            for (ObjectError globalError : ex.getBindingResult().getGlobalErrors()) {
                String message = safeMessage(globalError.getDefaultMessage(), DEFAULT_FIELD_MESSAGE);
                fields.putIfAbsent(globalError.getObjectName(), message);
            }
        }
        return buildError(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Validation failed", fields);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleConstraintViolation(ConstraintViolationException ex) {
        Map<String, String> fields = new LinkedHashMap<>();
        for (ConstraintViolation<?> violation : ex.getConstraintViolations()) {
            String field = extractLeafPropertyName(violation.getPropertyPath());
            String message = safeMessage(violation.getMessage(), DEFAULT_FIELD_MESSAGE);
            fields.putIfAbsent(field, message);
        }
        return buildError(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Validation failed", fields);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleMessageNotReadable(HttpMessageNotReadableException ex) {
        String message = hasCause(ex, UnrecognizedPropertyException.class, ignored -> true)
                ? "Request body contains unsupported fields"
                : "Malformed JSON request body";
        return buildError(HttpStatus.BAD_REQUEST, "BAD_REQUEST", message);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        String paramName = ex.getName() != null && !ex.getName().isBlank() ? ex.getName() : "parameter";
        return buildError(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "Invalid value for parameter '" + paramName + "'");
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiErrorResponse> handleMissingParam(MissingServletRequestParameterException ex) {
        String paramName = ex.getParameterName() != null && !ex.getParameterName().isBlank()
                ? ex.getParameterName()
                : "parameter";
        return buildError(
                HttpStatus.BAD_REQUEST,
                "BAD_REQUEST",
                "Missing required parameter '" + paramName + "'");
    }

    @ExceptionHandler(BusinessRuleException.class)
    public ResponseEntity<ApiErrorResponse> handleBusinessRule(BusinessRuleException ex) {
        return buildError(
                HttpStatus.BAD_REQUEST,
                "BUSINESS_RULE",
                safeMessage(ex.getMessage(), "Business rule violation"));
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiErrorResponse> handleAuthentication(AuthenticationException ex) {
        return buildError(
                HttpStatus.UNAUTHORIZED,
                "UNAUTHORIZED",
                "Authentication required or invalid credentials");
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleAccessDenied(AccessDeniedException ex) {
        return buildError(HttpStatus.FORBIDDEN, "FORBIDDEN", "Access denied");
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleResourceNotFound(ResourceNotFoundException ex) {
        return buildError(
                HttpStatus.NOT_FOUND,
                "NOT_FOUND",
                safeMessage(ex.getMessage(), "Resource not found"));
    }

    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    public ResponseEntity<ApiErrorResponse> handleNoRouteFound(Exception ex) {
        return buildError(HttpStatus.NOT_FOUND, "NOT_FOUND", "Resource not found");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiErrorResponse> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
        return buildError(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED", "HTTP method not supported");
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiErrorResponse> handleMediaTypeNotSupported(HttpMediaTypeNotSupportedException ex) {
        return buildError(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE", "Unsupported media type");
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ApiErrorResponse> handleConflict(ConflictException ex) {
        return buildError(
                HttpStatus.CONFLICT,
                "CONFLICT",
                safeMessage(ex.getMessage(), "Resource conflict"));
    }

    @ExceptionHandler(PessimisticLockingFailureException.class)
    public ResponseEntity<ApiErrorResponse> handleLockFailure(PessimisticLockingFailureException ex) {
        log.warn("Lock or concurrency conflict detected: {}", ex.getClass().getSimpleName());
        return buildError(
                HttpStatus.CONFLICT,
                "CONFLICT",
                "Resource is currently locked or in conflict, please retry");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleDataIntegrityViolation(DataIntegrityViolationException ex) {
        if (isMysqlDuplicateKey(ex)) {
            log.warn("Unique constraint violation (MySQL 1062)");
            return buildError(HttpStatus.CONFLICT, "CONFLICT", "Duplicate data violates unique constraint");
        }
        return handleUnexpected(ex);
    }

    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<ApiErrorResponse> handleRateLimit(RateLimitExceededException ex) {
        return buildError(
                HttpStatus.TOO_MANY_REQUESTS,
                "RATE_LIMITED",
                safeMessage(ex.getMessage(), "Too many requests"));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpected(Exception ex) {
        log.error("Unhandled internal error [{}]", ex.getClass().getSimpleName(), ex);
        return buildError(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "INTERNAL_ERROR",
                "An internal server error occurred");
    }

    private ResponseEntity<ApiErrorResponse> buildError(HttpStatus status, String code, String message) {
        return buildError(status, code, message, Map.of());
    }

    private ResponseEntity<ApiErrorResponse> buildError(
            HttpStatus status, String code, String message, Map<String, String> fields) {
        ApiErrorResponse body = ApiErrorResponse.of(code, message, fields, Instant.now(clock));
        return ResponseEntity.status(status).body(body);
    }

    private static boolean isMysqlDuplicateKey(Throwable root) {
        return hasCause(root, SQLException.class, sqlEx -> sqlEx.getErrorCode() == MYSQL_DUPLICATE_KEY_ERROR_CODE);
    }

    private static <T extends Throwable> boolean hasCause(
            Throwable root, Class<T> targetType, Predicate<T> matcher) {
        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        Throwable current = root;
        int depth = 0;
        while (current != null && depth < MAX_CAUSE_DEPTH && visited.add(current)) {
            if (targetType.isInstance(current) && matcher.test(targetType.cast(current))) {
                return true;
            }
            current = current.getCause();
            depth++;
        }
        return false;
    }

    private static String extractLeafPropertyName(Path path) {
        if (path == null) {
            return "request";
        }
        String leaf = null;
        for (Path.Node node : path) {
            if (node.getName() != null && !node.getName().isBlank()) {
                leaf = node.getName();
            }
        }
        return leaf != null ? leaf : "request";
    }

    private static String safeMessage(String message, String fallback) {
        return (message != null && !message.isBlank()) ? message : fallback;
    }
}
