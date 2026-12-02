package vn.bluemoon.common.dto;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Structured error payload nested inside {@link ApiErrorResponse}.
 */
public record ErrorBody(String code, String message, Map<String, String> fields) {

    public ErrorBody {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("code must not be blank");
        }
        Objects.requireNonNull(message, "message must not be null");
        if (fields == null || fields.isEmpty()) {
            fields = Map.of();
        } else {
            Map<String, String> normalized = new LinkedHashMap<>();
            fields.forEach((key, value) -> {
                if (key != null && !key.isBlank()) {
                    normalized.put(key, value != null ? value : "Invalid value");
                }
            });
            fields = Collections.unmodifiableMap(normalized);
        }
    }
}
