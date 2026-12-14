package vn.bluemoon.security;

import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import vn.bluemoon.common.exception.ApiErrorWriter;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.service.UserService;

/**
 * Authenticates requests bearing a JWT token against live DB status, role, and token version.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String LOGIN_PATH = "/api/auth/login";
    private static final String REGISTER_PATH = "/api/auth/register";
    private static final String SEPAY_WEBHOOK_PATH = "/api/webhooks/sepay";
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final UserService userService;
    private final ApiErrorWriter apiErrorWriter;

    public JwtAuthenticationFilter(
            JwtService jwtService,
            UserService userService,
            ApiErrorWriter apiErrorWriter) {
        this.jwtService = Objects.requireNonNull(jwtService, "jwtService must not be null");
        this.userService = Objects.requireNonNull(userService, "userService must not be null");
        this.apiErrorWriter = Objects.requireNonNull(apiErrorWriter, "apiErrorWriter must not be null");
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!HttpMethod.POST.matches(request.getMethod())) {
            return false;
        }
        String path = extractApplicationPath(request);
        return LOGIN_PATH.equals(path) || REGISTER_PATH.equals(path) || SEPAY_WEBHOOK_PATH.equals(path);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authHeader.substring(BEARER_PREFIX.length()).trim();
        if (token.isEmpty()) {
            rejectUnauthorized(response);
            return;
        }

        JwtClaims claims;
        try {
            claims = jwtService.parseToken(token);
        } catch (JwtException | IllegalArgumentException ex) {
            rejectUnauthorized(response);
            return;
        }

        Optional<UserService.AuthSnapshot> userOpt = userService.findAuthSnapshotById(claims.userId());
        if (userOpt.isEmpty()) {
            rejectUnauthorized(response);
            return;
        }

        UserService.AuthSnapshot user = userOpt.get();
        if (user.status() != UserStatus.ACTIVE || user.tokenVersion() != claims.tokenVersion()) {
            rejectUnauthorized(response);
            return;
        }

        AuthPrincipal principal = new AuthPrincipal(user.id(), user.role());
        SimpleGrantedAuthority authority = new SimpleGrantedAuthority("ROLE_" + user.role().name());
        UsernamePasswordAuthenticationToken authentication = UsernamePasswordAuthenticationToken.authenticated(
                principal, null, List.of(authority));
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);

        filterChain.doFilter(request, response);
    }

    private void rejectUnauthorized(HttpServletResponse response) throws IOException {
        SecurityContextHolder.clearContext();
        apiErrorWriter.write(
                response,
                HttpStatus.UNAUTHORIZED,
                "UNAUTHORIZED",
                "Invalid or expired authentication token");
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
