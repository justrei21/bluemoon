package vn.bluemoon.common.exception;

/**
 * Thrown when an operation conflicts with current resource state or uniqueness rules (HTTP 409).
 */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }

    public ConflictException(String message, Throwable cause) {
        super(message, cause);
    }
}
