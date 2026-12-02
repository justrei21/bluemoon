package vn.bluemoon.common.exception;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletResponse;
import vn.bluemoon.common.dto.ApiErrorResponse;
import vn.bluemoon.common.dto.ErrorBody;

class ApiErrorWriterTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-01T10:15:30Z");

    private ObjectMapper objectMapper;
    private ApiErrorWriter writer;

    @BeforeEach
    void setUp() {
        this.objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        Clock fixedClock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
        this.writer = new ApiErrorWriter(objectMapper, fixedClock);
    }

    @Test
    void write_outputsUtf8JsonStatusAndEmptyFieldsObject() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        writer.write(
                response,
                HttpStatus.UNAUTHORIZED,
                "UNAUTHORIZED",
                "Phiên đăng nhập không hợp lệ");

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentType()).isEqualTo("application/json;charset=UTF-8");
        assertThat(response.getCharacterEncoding()).isEqualTo(StandardCharsets.UTF_8.name());

        JsonNode root = objectMapper.readTree(response.getContentAsString(StandardCharsets.UTF_8));
        assertThat(root.get("success").asBoolean()).isFalse();
        assertThat(root.get("timestamp").asText()).isEqualTo("2026-12-01T10:15:30Z");
        assertThat(root.get("error").get("code").asText()).isEqualTo("UNAUTHORIZED");
        assertThat(root.get("error").get("message").asText()).isEqualTo("Phiên đăng nhập không hợp lệ");
        assertThat(root.get("error").get("fields").isObject()).isTrue();
        assertThat(root.get("error").get("fields").isEmpty()).isTrue();
    }

    @Test
    void write_withFieldsAndEnvelope_alwaysForcesSuccessFalse() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        ApiErrorResponse raw = new ApiErrorResponse(
                true,
                new ErrorBody("RATE_LIMITED", "Quá số lần thử", Map.of("retryAfterSeconds", "60")),
                FIXED_NOW);

        writer.write(response, HttpStatus.TOO_MANY_REQUESTS, raw);

        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getContentType()).isEqualTo("application/json;charset=UTF-8");

        JsonNode root = objectMapper.readTree(response.getContentAsString(StandardCharsets.UTF_8));
        assertThat(root.get("success").asBoolean()).isFalse();
        assertThat(root.get("error").get("code").asText()).isEqualTo("RATE_LIMITED");
        assertThat(root.get("error").get("fields").get("retryAfterSeconds").asText()).isEqualTo("60");
    }
}
