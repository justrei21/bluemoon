package vn.bluemoon.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import vn.bluemoon.common.exception.ApiErrorWriter;
import vn.bluemoon.config.AppProperties;

/**
 * IP-based Caffeine rate limiter protecting anonymous authentication endpoints.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final String LOGIN_PATH = "/api/auth/login";
    private static final String REGISTER_PATH = "/api/auth/register";
    private static final String FORGOT_PASSWORD_PATH = "/api/auth/forgot-password";
    private static final String RESET_PASSWORD_PATH = "/api/auth/reset-password";
    private static final long MAX_CACHE_ENTRIES = 50_000L;

    private final ClientIpResolver clientIpResolver;
    private final ApiErrorWriter apiErrorWriter;
    private final int loginIpMaxAttempts;
    private final int registerMaxRequests;
    private final Cache<String, AtomicInteger> loginIpCounters;
    private final Cache<String, AtomicInteger> registerIpCounters;
    private final int passwordResetMaxRequests;
    /** Keyed by {@code path|ip} so forgot and reset requests have separate budgets per client. */
    private final Cache<String, AtomicInteger> passwordResetCounters;

    @Autowired
    public RateLimitFilter(
            AppProperties appProperties,
            ClientIpResolver clientIpResolver,
            ApiErrorWriter apiErrorWriter) {
        this(appProperties, clientIpResolver, apiErrorWriter, Ticker.systemTicker());
    }

    RateLimitFilter(
            AppProperties appProperties,
            ClientIpResolver clientIpResolver,
            ApiErrorWriter apiErrorWriter,
            Ticker ticker) {
        Objects.requireNonNull(appProperties, "appProperties must not be null");
        AppProperties.RateLimit rateLimit = Objects.requireNonNull(
                appProperties.getRateLimit(), "app.rate-limit must not be null");
        this.clientIpResolver = Objects.requireNonNull(clientIpResolver, "clientIpResolver must not be null");
        this.apiErrorWriter = Objects.requireNonNull(apiErrorWriter, "apiErrorWriter must not be null");
        Objects.requireNonNull(ticker, "ticker must not be null");

        this.loginIpMaxAttempts = rateLimit.getLoginIpMaxAttempts();
        this.registerMaxRequests = rateLimit.getRegisterMaxRequests();
        this.loginIpCounters = Caffeine.newBuilder()
                .ticker(ticker)
                .expireAfterWrite(Duration.ofMinutes(rateLimit.getLoginWindowMinutes()))
                .maximumSize(MAX_CACHE_ENTRIES)
                .build();
        this.registerIpCounters = Caffeine.newBuilder()
                .ticker(ticker)
                .expireAfterWrite(Duration.ofMinutes(rateLimit.getRegisterWindowMinutes()))
                .maximumSize(MAX_CACHE_ENTRIES)
                .build();
        this.passwordResetMaxRequests = rateLimit.getPasswordResetMaxRequests();
        this.passwordResetCounters = Caffeine.newBuilder()
                .ticker(ticker)
                .expireAfterWrite(Duration.ofMinutes(rateLimit.getPasswordResetWindowMinutes()))
                .maximumSize(MAX_CACHE_ENTRIES)
                .build();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!HttpMethod.POST.matches(request.getMethod())) {
            return true;
        }
        String path = extractApplicationPath(request);
        return !LOGIN_PATH.equals(path) && !REGISTER_PATH.equals(path) && !isPasswordResetPath(path);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String path = extractApplicationPath(request);
        String clientIp = clientIpResolver.resolve(request);

        boolean exceeded;
        if (LOGIN_PATH.equals(path)) {
            exceeded = incrementAndCheckExceeded(loginIpCounters, clientIp, loginIpMaxAttempts);
        } else if (isPasswordResetPath(path)) {
            exceeded = incrementAndCheckExceeded(
                    passwordResetCounters, path + "|" + clientIp, passwordResetMaxRequests);
        } else {
            exceeded = incrementAndCheckExceeded(registerIpCounters, clientIp, registerMaxRequests);
        }

        if (exceeded) {
            apiErrorWriter.write(
                    response,
                    HttpStatus.TOO_MANY_REQUESTS,
                    "RATE_LIMITED",
                    "Too many requests, please try again later");
            return;
        }

        filterChain.doFilter(request, response);
    }

    private static boolean isPasswordResetPath(String path) {
        return FORGOT_PASSWORD_PATH.equals(path) || RESET_PASSWORD_PATH.equals(path);
    }

    private static boolean incrementAndCheckExceeded(
            Cache<String, AtomicInteger> cache, String key, int maxAllowed) {
        AtomicInteger counter = cache.get(key, ignored -> new AtomicInteger(0));
        return counter != null && counter.incrementAndGet() > maxAllowed;
    }

    private static String extractApplicationPath(HttpServletRequest request) {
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
