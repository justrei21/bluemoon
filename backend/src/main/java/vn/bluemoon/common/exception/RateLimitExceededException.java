package vn.bluemoon.common.exception;

/**
 * Thrown when a caller exceeds configured rate or attempt limits (HTTP 429).
 */
public class RateLimitExceededException extends RuntimeException {

    public RateLimitExceededException(String message) {
        super(message);
    }

    public RateLimitExceededException(String message, Throwable cause) {
        super(message, cause);
    }
}
