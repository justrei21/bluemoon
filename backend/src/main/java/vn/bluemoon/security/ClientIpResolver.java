package vn.bluemoon.security;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Objects;
import org.springframework.security.web.util.matcher.IpAddressMatcher;
import org.springframework.stereotype.Component;
import vn.bluemoon.config.AppProperties;

/**
 * Resolves the caller IP address, trusting {@code X-Forwarded-For} only from configured proxies.
 */
@Component
public class ClientIpResolver {

    private static final String X_FORWARDED_FOR_HEADER = "X-Forwarded-For";

    private final boolean trustProxyHeaders;
    private final List<IpAddressMatcher> trustedProxyMatchers;

    public ClientIpResolver(AppProperties appProperties) {
        Objects.requireNonNull(appProperties, "appProperties must not be null");
        AppProperties.RateLimit rateLimit = Objects.requireNonNull(
                appProperties.getRateLimit(), "app.rate-limit must not be null");
        this.trustProxyHeaders = rateLimit.isTrustProxyHeaders();
        List<String> cidrs = rateLimit.getTrustedProxyCidrs();
        this.trustedProxyMatchers = (cidrs == null)
                ? List.of()
                : cidrs.stream()
                        .filter(cidr -> cidr != null && !cidr.isBlank())
                        .map(String::trim)
                        .map(IpAddressMatcher::new)
                        .toList();
    }

    public String resolve(HttpServletRequest request) {
        Objects.requireNonNull(request, "request must not be null");
        String remoteAddr = request.getRemoteAddr();
        String fallbackAddr = remoteAddr != null ? remoteAddr.trim() : "";
        if (!trustProxyHeaders || fallbackAddr.isEmpty() || !isTrustedProxy(fallbackAddr)) {
            return fallbackAddr;
        }

        String forwardedFor = request.getHeader(X_FORWARDED_FOR_HEADER);
        if (forwardedFor == null || forwardedFor.isBlank()) {
            return fallbackAddr;
        }

        int commaIndex = forwardedFor.indexOf(',');
        String firstIp = (commaIndex >= 0 ? forwardedFor.substring(0, commaIndex) : forwardedFor).trim();
        return firstIp.isEmpty() ? fallbackAddr : firstIp;
    }

    private boolean isTrustedProxy(String remoteAddr) {
        if (trustedProxyMatchers.isEmpty()) {
            return false;
        }
        for (IpAddressMatcher matcher : trustedProxyMatchers) {
            try {
                if (matcher.matches(remoteAddr)) {
                    return true;
                }
            } catch (IllegalArgumentException ignored) {
                return false;
            }
        }
        return false;
    }
}
