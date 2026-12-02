package vn.bluemoon.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.UnsupportedJwtException;
import io.jsonwebtoken.security.Keys;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Objects;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Service;
import vn.bluemoon.config.AppProperties;
import vn.bluemoon.user.entity.UserRole;

/**
 * Issues and verifies HS256 JWT tokens using Base64 secret configuration and injected {@link Clock}.
 */
@Service
public class JwtService {

    private static final String CLAIM_ROLE = "role";
    private static final String CLAIM_TOKEN_VERSION = "tv";
    private static final int MIN_KEY_BYTES = 32;

    private final SecretKey signingKey;
    private final long expirationSeconds;
    private final Clock clock;

    public JwtService(AppProperties appProperties, Clock clock) {
        Objects.requireNonNull(appProperties, "appProperties must not be null");
        Objects.requireNonNull(appProperties.getJwt(), "app.jwt must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.signingKey = buildSigningKey(appProperties.getJwt().getSecret());
        long configuredExpiration = appProperties.getJwt().getExpirationSeconds();
        if (configuredExpiration <= 0) {
            throw new IllegalStateException("app.jwt.expiration-seconds must be positive");
        }
        this.expirationSeconds = configuredExpiration;
    }

    public String generateToken(Long userId, UserRole role, int tokenVersion) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(role, "role must not be null");
        if (userId <= 0) {
            throw new IllegalArgumentException("userId must be positive");
        }

        Instant now = Instant.now(clock);
        Instant expiresAt = now.plusSeconds(expirationSeconds);

        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim(CLAIM_ROLE, role.name())
                .claim(CLAIM_TOKEN_VERSION, tokenVersion)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
    }

    public JwtClaims parseToken(String token) {
        if (token == null || token.isBlank()) {
            throw new JwtException("JWT token must not be blank");
        }

        Jws<Claims> jws = Jwts.parser()
                .verifyWith(signingKey)
                .clock(() -> Date.from(Instant.now(clock)))
                .build()
                .parseSignedClaims(token);

        String algorithm = jws.getHeader().getAlgorithm();
        if (!Jwts.SIG.HS256.getId().equals(algorithm)) {
            throw new UnsupportedJwtException("Unsupported JWT algorithm");
        }

        Claims claims = jws.getPayload();
        Long userId = parseUserId(claims.getSubject());
        int tokenVersion = parseTokenVersion(claims);
        UserRole role = parseOptionalRole(claims.get(CLAIM_ROLE));
        return new JwtClaims(userId, role, tokenVersion);
    }

    private static SecretKey buildSigningKey(String base64Secret) {
        if (base64Secret == null || base64Secret.isBlank()) {
            throw new IllegalStateException("app.jwt.secret must not be blank");
        }
        byte[] keyBytes;
        try {
            keyBytes = Base64.getDecoder().decode(base64Secret);
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("Invalid Base64 value for app.jwt.secret", ex);
        }
        if (keyBytes.length < MIN_KEY_BYTES) {
            throw new IllegalStateException("app.jwt.secret must decode to at least 32 bytes");
        }
        return Keys.hmacShaKeyFor(keyBytes);
    }

    private static Long parseUserId(String subject) {
        if (subject == null || subject.isBlank()) {
            throw new JwtException("Missing JWT subject");
        }
        try {
            long id = Long.parseLong(subject);
            if (id <= 0) {
                throw new JwtException("Invalid JWT subject");
            }
            return id;
        } catch (NumberFormatException ex) {
            throw new JwtException("Malformed JWT subject", ex);
        }
    }

    private static int parseTokenVersion(Claims claims) {
        Object raw = claims.get(CLAIM_TOKEN_VERSION);
        if (!(raw instanceof Integer tv)) {
            throw new JwtException("Missing or invalid token version claim");
        }
        if (tv < 0) {
            throw new JwtException("Invalid negative token version claim");
        }
        return tv;
    }

    private static UserRole parseOptionalRole(Object rawRole) {
        if (rawRole == null) {
            return null;
        }
        if (!(rawRole instanceof String roleName) || roleName.isBlank()) {
            throw new JwtException("Invalid role claim type");
        }
        try {
            return UserRole.valueOf(roleName);
        } catch (IllegalArgumentException ex) {
            throw new JwtException("Unknown role claim", ex);
        }
    }
}
