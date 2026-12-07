package vn.bluemoon.common.dto;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;

/**
 * Standard API error envelope that always enforces {@code success = false}.
 */
public record ApiErrorResponse(boolean success, ErrorBody error, Instant timestamp) {

    public ApiErrorResponse {
        success = false;
        Objects.requireNonNull(error, "error must not be null");
        Objects.requireNonNull(timestamp, "timestamp must not be null");
    }

    public static ApiErrorResponse of(String code, String message, Instant timestamp) {
        return new ApiErrorResponse(false, new ErrorBody(code, message, Map.of()), timestamp);
    }

    public static ApiErrorResponse of(
            String code, String message, Map<String, String> fields, Instant timestamp) {
        return new ApiErrorResponse(false, new ErrorBody(code, message, fields), timestamp);
    }
}
