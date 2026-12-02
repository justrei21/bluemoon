package vn.bluemoon.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import java.time.Duration;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import vn.bluemoon.config.AppProperties;

/**
 * Tracks failed login attempts per normalized {@code (username, clientIp)} without HttpServletRequest coupling.
 */
@Service
public class LoginAttemptService {

    private static final long MAX_CACHE_ENTRIES = 50_000L;

    private final int maxAttempts;
    private final Cache<AttemptKey, AtomicInteger> failureCounters;

    private record AttemptKey(String username, String clientIp) {
    }

    @Autowired
    public LoginAttemptService(AppProperties appProperties) {
        this(appProperties, Ticker.systemTicker());
    }

    LoginAttemptService(AppProperties appProperties, Ticker ticker) {
        Objects.requireNonNull(appProperties, "appProperties must not be null");
        AppProperties.RateLimit rateLimit = Objects.requireNonNull(
                appProperties.getRateLimit(), "app.rate-limit must not be null");
        Objects.requireNonNull(ticker, "ticker must not be null");

        this.maxAttempts = rateLimit.getLoginMaxAttempts();
        this.failureCounters = Caffeine.newBuilder()
                .ticker(ticker)
                .expireAfterWrite(Duration.ofMinutes(rateLimit.getLoginWindowMinutes()))
                .maximumSize(MAX_CACHE_ENTRIES)
                .build();
    }

    public boolean isBlocked(String username, String clientIp) {
        AtomicInteger counter = failureCounters.getIfPresent(buildKey(username, clientIp));
        return counter != null && counter.get() >= maxAttempts;
    }

    public void recordFailure(String username, String clientIp) {
        AttemptKey key = buildKey(username, clientIp);
        AtomicInteger counter = failureCounters.get(key, ignored -> new AtomicInteger(0));
        if (counter != null) {
            counter.incrementAndGet();
        }
    }

    public void reset(String username, String clientIp) {
        failureCounters.invalidate(buildKey(username, clientIp));
    }

    private static AttemptKey buildKey(String username, String clientIp) {
        String normalizedUser = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        String normalizedIp = clientIp == null ? "" : clientIp.trim();
        return new AttemptKey(normalizedUser, normalizedIp);
    }
}
