package vn.bluemoon.auth.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import vn.bluemoon.auth.dto.LoginRequest;
import vn.bluemoon.auth.dto.LoginResponse;
import vn.bluemoon.auth.dto.RegisterRequest;
import vn.bluemoon.auth.dto.RegisterResponse;
import vn.bluemoon.common.exception.RateLimitExceededException;
import vn.bluemoon.config.AppProperties;
import vn.bluemoon.security.JwtService;
import vn.bluemoon.security.LoginAttemptService;
import vn.bluemoon.user.dto.UserProfileResponse;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.service.ProfileService;
import vn.bluemoon.user.service.UserService;
import vn.bluemoon.user.service.UserService.RegisterPendingUserCommand;

/**
 * Authentication service coordinating self-registration, credential verification,
 * login-attempt rate limiting, and JWT issuance without {@code HttpServletRequest} coupling.
 */
@Service
public class AuthService {

    private static final String TOKEN_TYPE_BEARER = "Bearer";

    private final UserService userService;
    private final LoginAttemptService loginAttemptService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AppProperties appProperties;
    private final Clock clock;

    public AuthService(
            UserService userService,
            LoginAttemptService loginAttemptService,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AppProperties appProperties,
            Clock clock) {
        this.userService = userService;
        this.loginAttemptService = loginAttemptService;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.appProperties = appProperties;
        this.clock = clock;
    }

    public RegisterResponse register(RegisterRequest request) {
        Objects.requireNonNull(request, "request must not be null");
        User created = userService.registerPendingUser(new RegisterPendingUserCommand(
                request.username(),
                request.password(),
                request.fullName(),
                request.email(),
                request.phone()));

        return new RegisterResponse(
                created.getId(),
                created.getUsername(),
                created.getFullName(),
                created.getEmail(),
                created.getPhone(),
                created.getRole(),
                created.getStatus(),
                created.getCreatedAt());
    }

    public LoginResponse login(LoginRequest request, String clientIp) {
        Objects.requireNonNull(request, "request must not be null");

        String normalizedUsername = request.username().trim();
        if (loginAttemptService.isBlocked(normalizedUsername, clientIp)) {
            throw new RateLimitExceededException("Too many failed login attempts. Please try again later.");
        }

        User user = userService.findWithResidentGraphByUsername(normalizedUsername).orElse(null);
        if (user == null
                || !passwordEncoder.matches(request.password(), user.getPasswordHash())
                || user.getStatus() != UserStatus.ACTIVE) {
            loginAttemptService.recordFailure(normalizedUsername, clientIp);
            throw new BadCredentialsException("Invalid username or password");
        }

        loginAttemptService.reset(normalizedUsername, clientIp);

        long expiresIn = appProperties.getJwt().getExpirationSeconds();
        Instant expiresAt = Instant.now(clock).plusSeconds(expiresIn);
        String accessToken = jwtService.generateToken(user.getId(), user.getRole(), user.getTokenVersion());
        UserProfileResponse profile = ProfileService.toUserProfileResponse(user);

        return new LoginResponse(accessToken, TOKEN_TYPE_BEARER, expiresIn, expiresAt, profile);
    }
}
