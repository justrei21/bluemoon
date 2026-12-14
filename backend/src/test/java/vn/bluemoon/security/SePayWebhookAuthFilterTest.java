package vn.bluemoon.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import vn.bluemoon.common.exception.ApiErrorWriter;
import vn.bluemoon.config.AppProperties;

class SePayWebhookAuthFilterTest {

    private static final String KEY = "unit-test-key-9f2c";

    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
    private final ApiErrorWriter writer = new ApiErrorWriter(objectMapper, Clock.systemUTC());

    @Test
    void correctApikeyContinuesTheChain() throws Exception {
        Result result = run(KEY, "POST", "/api/webhooks/sepay", "Apikey " + KEY);

        assertThat(result.chainInvoked()).isTrue();
        assertThat(result.status()).isEqualTo(200);
    }

    @Test
    void schemeIsCaseInsensitiveButKeyIsCaseSensitive() throws Exception {
        assertThat(run(KEY, "POST", "/api/webhooks/sepay", "apikey " + KEY).chainInvoked()).isTrue();
        assertThat(run(KEY, "POST", "/api/webhooks/sepay", "Apikey " + KEY.toUpperCase()).status()).isEqualTo(401);
    }

    @Test
    void missingWrongOrWrongSchemeHeaderIsRejectedBeforeTheChain() throws Exception {
        for (String header : new String[] {null, "", "Apikey", "Apikey wrong", "Bearer " + KEY, KEY}) {
            Result result = run(KEY, "POST", "/api/webhooks/sepay", header);
            assertThat(result.status()).as("header=%s", header).isEqualTo(401);
            assertThat(result.chainInvoked()).as("header=%s", header).isFalse();
            assertThat(result.body()).contains("\"success\":false").contains("UNAUTHORIZED");
        }
    }

    @Test
    void blankOrMissingConfiguredKeyIsFailClosed() throws Exception {
        for (String configured : new String[] {null, "", "   "}) {
            Result result = run(configured, "POST", "/api/webhooks/sepay", "Apikey " + KEY);
            assertThat(result.status()).as("configured=%s", configured).isEqualTo(401);
            assertThat(result.chainInvoked()).isFalse();
        }
    }

    @Test
    void otherPathsAndMethodsAreNotFiltered() throws Exception {
        assertThat(run(KEY, "GET", "/api/webhooks/sepay", null).chainInvoked()).isTrue();
        assertThat(run(KEY, "POST", "/api/auth/login", null).chainInvoked()).isTrue();
        assertThat(run(KEY, "POST", "/api/webhooks/sepay/extra", null).chainInvoked()).isTrue();
    }

    private Result run(String configuredKey, String method, String uri, String authorization) throws Exception {
        AppProperties properties = new AppProperties();
        properties.getSepay().setWebhookApiKey(configuredKey);
        SePayWebhookAuthFilter filter = new SePayWebhookAuthFilter(properties, writer);

        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        if (authorization != null) {
            request.addHeader(HttpHeaders.AUTHORIZATION, authorization);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        return new Result(response.getStatus(), chain.getRequest() != null, response.getContentAsString());
    }

    private record Result(int status, boolean chainInvoked, String body) {}
}
