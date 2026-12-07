package vn.bluemoon.common.exception;

/**
 * Thrown when a request violates a domain or validation business rule (HTTP 400).
 */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }

    public BusinessRuleException(String message, Throwable cause) {
        super(message, cause);
    }
}
