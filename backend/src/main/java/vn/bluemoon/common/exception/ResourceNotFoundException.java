package vn.bluemoon.common.exception;

/**
 * Thrown when a target resource does not exist or is outside the caller's ownership (HTTP 404).
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }

    public ResourceNotFoundException(String message, Throwable cause) {
        super(message, cause);
    }
}
