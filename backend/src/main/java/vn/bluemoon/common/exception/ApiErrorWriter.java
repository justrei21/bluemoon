package vn.bluemoon.common.exception;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import vn.bluemoon.common.dto.ApiErrorResponse;

/**
 * Shared UTF-8 JSON error response writer for servlet filters and security handlers.
 */
@Component
public class ApiErrorWriter {

    private static final String JSON_UTF8_CONTENT_TYPE = "application/json;charset=UTF-8";

    private final ObjectMapper objectMapper;
    private final Clock clock;

    public ApiErrorWriter(ObjectMapper objectMapper, Clock clock) {
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    public void write(HttpServletResponse response, HttpStatus status, String code, String message)
            throws IOException {
        write(response, status, code, message, Map.of());
    }

    public void write(
            HttpServletResponse response,
            HttpStatus status,
            String code,
            String message,
            Map<String, String> fields) throws IOException {
        ApiErrorResponse body = ApiErrorResponse.of(code, message, fields, Instant.now(clock));
        write(response, status, body);
    }

    public void write(HttpServletResponse response, HttpStatus status, ApiErrorResponse body)
            throws IOException {
        Objects.requireNonNull(response, "response must not be null");
        Objects.requireNonNull(status, "status must not be null");
        Objects.requireNonNull(body, "body must not be null");

        response.setStatus(status.value());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(JSON_UTF8_CONTENT_TYPE);

        String json = objectMapper.writeValueAsString(body);
        PrintWriter writer = response.getWriter();
        writer.write(json);
        writer.flush();
    }
}
