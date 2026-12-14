package vn.bluemoon.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Objects;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import vn.bluemoon.common.exception.ApiErrorWriter;
import vn.bluemoon.config.AppProperties;

/**
 * Authenticates {@code POST /api/webhooks/sepay} with the static SePay API key
 * ({@code Authorization: Apikey <key>}) before the request reaches any controller.
 *
 * <p>Fail-closed: when no key is configured every delivery is rejected with {@code 401}.
 * The comparison is constant-time on the UTF-8 bytes of the key.
 */
@Component
public class SePayWebhookAuthFilter extends OncePerRequestFilter {

    public static final String WEBHOOK_PATH = "/api/webhooks/sepay";
    private static final String APIKEY_PREFIX = "Apikey ";

    private final AppProperties appProperties;
    private final ApiErrorWriter apiErrorWriter;

    public SePayWebhookAuthFilter(AppProperties appProperties, ApiErrorWriter apiErrorWriter) {
        this.appProperties = Objects.requireNonNull(appProperties, "appProperties must not be null");
        this.apiErrorWriter = Objects.requireNonNull(apiErrorWriter, "apiErrorWriter must not be null");
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !(HttpMethod.POST.matches(request.getMethod()) && WEBHOOK_PATH.equals(applicationPath(request)));
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String configuredKey = appProperties.getSepay() == null
                ? null
                : appProperties.getSepay().getWebhookApiKey();
        String providedKey = extractApiKey(request.getHeader(HttpHeaders.AUTHORIZATION));

        if (configuredKey == null || configuredKey.isBlank()
                || providedKey == null || !constantTimeEquals(configuredKey, providedKey)) {
            apiErrorWriter.write(
                    response,
                    HttpStatus.UNAUTHORIZED,
                    "UNAUTHORIZED",
                    "Invalid or missing webhook API key");
            return;
        }
        filterChain.doFilter(request, response);
    }

    private static String extractApiKey(String authorizationHeader) {
        if (authorizationHeader == null
                || authorizationHeader.length() <= APIKEY_PREFIX.length()
                || !authorizationHeader.regionMatches(true, 0, APIKEY_PREFIX, 0, APIKEY_PREFIX.length())) {
            return null;
        }
        String key = authorizationHeader.substring(APIKEY_PREFIX.length()).trim();
        return key.isEmpty() ? null : key;
    }

    private static boolean constantTimeEquals(String expected, String actual) {
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8));
    }

    private static String applicationPath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (uri == null) {
            return "";
        }
        if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
            return uri.substring(contextPath.length());
        }
        return uri;
    }
}
