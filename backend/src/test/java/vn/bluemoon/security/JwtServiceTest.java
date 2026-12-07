package vn.bluemoon.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.UnsupportedJwtException;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.SignatureException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Date;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vn.bluemoon.config.AppProperties;
import vn.bluemoon.user.entity.UserRole;

class JwtServiceTest {

    private static final String SECRET_A = Base64.getEncoder().encodeToString(
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
                    .getBytes(StandardCharsets.UTF_8));
    private static final String SECRET_B = Base64.getEncoder().encodeToString(
            "fedcba9876543210fedcba9876543210fedcba9876543210fedcba9876543210"
                    .getBytes(StandardCharsets.UTF_8));

    private MutableClock clock;
    private JwtService jwtService;
    private SecretKey keyA;

    @BeforeEach
    void setUp() {
        this.clock = new MutableClock(Instant.parse("2026-12-01T10:00:00Z"));
        this.jwtService = new JwtService(createProperties(SECRET_A, 60L), clock);
        this.keyA = Keys.hmacShaKeyFor(Base64.getDecoder().decode(SECRET_A));
    }

    @Test
    void generateAndParse_validTokenReturnsExpectedClaims() {
        String token = jwtService.generateToken(42L, UserRole.ADMIN, 3);

        JwtClaims claims = jwtService.parseToken(token);

        assertThat(claims.userId()).isEqualTo(42L);
        assertThat(claims.role()).isEqualTo(UserRole.ADMIN);
        assertThat(claims.tokenVersion()).isEqualTo(3);
    }

    @Test
    void parseToken_rejectsExpiredTokenUsingInjectedClock() {
        String token = jwtService.generateToken(7L, UserRole.USER, 0);

        clock.advance(Duration.ofSeconds(59));
        assertThat(jwtService.parseToken(token).userId()).isEqualTo(7L);

        clock.advance(Duration.ofSeconds(2));
        assertThatThrownBy(() -> jwtService.parseToken(token))
                .isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    void parseToken_rejectsWrongSignatureAndNonHs256Algorithm() {
        JwtService otherSecretService = new JwtService(createProperties(SECRET_B, 60L), clock);
        String wrongSigToken = otherSecretService.generateToken(1L, UserRole.USER, 0);

        assertThatThrownBy(() -> jwtService.parseToken(wrongSigToken))
                .isInstanceOf(SignatureException.class);

        Instant now = Instant.now(clock);
        String hs512Token = Jwts.builder()
                .subject("1")
                .claim("tv", 0)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(60)))
                .signWith(keyA, Jwts.SIG.HS512)
                .compact();

        assertThatThrownBy(() -> jwtService.parseToken(hs512Token))
                .isInstanceOf(UnsupportedJwtException.class);
    }

    @Test
    void parseToken_rejectsMissingOrInvalidSubAndTvClaims() {
        Instant now = Instant.now(clock);
        Date issued = Date.from(now);
        Date expires = Date.from(now.plusSeconds(60));

        String missingSub = Jwts.builder()
                .claim("tv", 0)
                .issuedAt(issued)
                .expiration(expires)
                .signWith(keyA, Jwts.SIG.HS256)
                .compact();
        assertThatThrownBy(() -> jwtService.parseToken(missingSub)).isInstanceOf(JwtException.class);

        String nonNumericSub = Jwts.builder()
                .subject("admin")
                .claim("tv", 0)
                .issuedAt(issued)
                .expiration(expires)
                .signWith(keyA, Jwts.SIG.HS256)
                .compact();
        assertThatThrownBy(() -> jwtService.parseToken(nonNumericSub)).isInstanceOf(JwtException.class);

        String missingTv = Jwts.builder()
                .subject("10")
                .issuedAt(issued)
                .expiration(expires)
                .signWith(keyA, Jwts.SIG.HS256)
                .compact();
        assertThatThrownBy(() -> jwtService.parseToken(missingTv)).isInstanceOf(JwtException.class);

        String stringTv = Jwts.builder()
                .subject("10")
                .claim("tv", "0")
                .issuedAt(issued)
                .expiration(expires)
                .signWith(keyA, Jwts.SIG.HS256)
                .compact();
        assertThatThrownBy(() -> jwtService.parseToken(stringTv)).isInstanceOf(JwtException.class);
    }

    private static AppProperties createProperties(String base64Secret, long expirationSeconds) {
        AppProperties properties = new AppProperties();
        properties.getJwt().setSecret(base64Secret);
        properties.getJwt().setExpirationSeconds(expirationSeconds);
        return properties;
    }

    private static final class MutableClock extends Clock {
        private Instant current;

        private MutableClock(Instant initial) {
            this.current = initial;
        }

        private void advance(Duration duration) {
            this.current = this.current.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }
}
