package vn.bluemoon.passwordreset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import vn.bluemoon.security.JwtService;
import vn.bluemoon.support.AbstractIntegrationTest;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.repository.UserRepository;

/**
 * P3-02: forgot / reset password with email OTP — neutral responses, hashed single-use codes, expiry,
 * attempt lock, token revocation and rate limiting. JavaMailSender is mocked; no real SMTP is used.
 */
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "app.mail.enabled=true",
        "app.mail.host=smtp.test.invalid",
        "app.mail.from=no-reply@bluemoon.test"
})
class PasswordResetIT extends AbstractIntegrationTest {

    private static final String PREFIX = "TST-p3r-";
    private static final String OLD_PASSWORD = "OldPass123!";
    private static final String NEW_PASSWORD = "NewPass456!";
    private static final String NEUTRAL = "If the account exists and is active, a one-time code has been sent "
            + "to its registered email.";
    private static final Pattern OTP_IN_MAIL = Pattern.compile("\\b(\\d{6})\\b");

    @MockitoBean private JavaMailSender mailSender;
    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    @BeforeEach
    void setUp() {
        cleanup();
    }

    @AfterEach
    void tearDown() {
        cleanup();
    }

    @Test
    void forgot_isNeutralForUnknownMismatchedAndInactiveAccounts_andSendsNothing() throws Exception {
        createUser("locked", UserStatus.LOCKED);
        createUser("pending", UserStatus.PENDING);
        createUser("active", UserStatus.ACTIVE);

        forgot(PREFIX + "ghost", null, "10.30.1.1").andExpect(jsonPath("$.message").value(NEUTRAL));
        forgot(PREFIX + "locked", null, "10.30.1.2").andExpect(jsonPath("$.message").value(NEUTRAL));
        forgot(PREFIX + "pending", null, "10.30.1.3").andExpect(jsonPath("$.message").value(NEUTRAL));
        forgot(PREFIX + "active", "someone-else@example.com", "10.30.1.4")
                .andExpect(jsonPath("$.message").value(NEUTRAL));

        verify(mailSender, never()).send(any(SimpleMailMessage.class));
        assertThat(otpCount()).isZero();
    }

    @Test
    void reset_withMailedOtp_changesPassword_revokesOldJwt_andOtpIsSingleUse() throws Exception {
        User user = createUser("happy", UserStatus.ACTIVE);
        String oldToken = jwtService.generateToken(user.getId(), user.getRole(), user.getTokenVersion());
        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + oldToken))
                .andExpect(status().isOk());

        // Email in a different case still matches the account email; the response never contains the OTP.
        String body = forgot(PREFIX + "happy", emailOf("happy").toUpperCase(), "10.30.2.1")
                .andExpect(jsonPath("$.message").value(NEUTRAL))
                .andReturn().getResponse().getContentAsString();
        String otp = captureSingleOtp(emailOf("happy"));
        assertThat(body).doesNotContain(otp);
        assertThat(jdbc.queryForObject("SELECT otp_hash FROM password_reset_otps WHERE user_id = ?",
                String.class, user.getId())).isNotEqualTo(otp).startsWith("$2");

        reset(PREFIX + "happy", otp, NEW_PASSWORD, "10.30.2.2").andExpect(status().isOk());

        User reloaded = userRepository.findById(user.getId()).orElseThrow();
        assertThat(reloaded.getTokenVersion()).isEqualTo(1);
        assertThat(passwordEncoder.matches(NEW_PASSWORD, reloaded.getPasswordHash())).isTrue();
        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + oldToken))
                .andExpect(status().isUnauthorized());
        login(PREFIX + "happy", NEW_PASSWORD, "10.30.2.3").andExpect(status().isOk());

        reset(PREFIX + "happy", otp, "Another789!", "10.30.2.4")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE"));
    }

    @Test
    void newRequest_invalidatesPreviousOtp_andExpiredOtpIsRejected() throws Exception {
        User user = createUser("expiry", UserStatus.ACTIVE);
        forgot(PREFIX + "expiry", null, "10.30.3.1");
        forgot(PREFIX + "expiry", null, "10.30.3.1");
        List<String> otps = captureOtps(2);

        reset(PREFIX + "expiry", otps.get(0), NEW_PASSWORD, "10.30.3.2").andExpect(status().isBadRequest());

        jdbc.update("UPDATE password_reset_otps SET expires_at = DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 1 MINUTE) "
                + "WHERE user_id = ? AND used_at IS NULL", user.getId());
        reset(PREFIX + "expiry", otps.get(1), NEW_PASSWORD, "10.30.3.3").andExpect(status().isBadRequest());

        User reloaded = userRepository.findById(user.getId()).orElseThrow();
        assertThat(reloaded.getTokenVersion()).isZero();
        assertThat(passwordEncoder.matches(OLD_PASSWORD, reloaded.getPasswordHash())).isTrue();
    }

    @Test
    void fiveWrongAttempts_lockTheOtp_evenForTheCorrectCode() throws Exception {
        User user = createUser("brute", UserStatus.ACTIVE);
        forgot(PREFIX + "brute", null, "10.30.4.1");
        String otp = captureSingleOtp(emailOf("brute"));
        String wrong = otp.equals("000000") ? "111111" : "000000";

        for (int i = 0; i < 5; i++) {
            reset(PREFIX + "brute", wrong, NEW_PASSWORD, "10.30.4." + (10 + i))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE"));
        }
        assertThat(jdbc.queryForObject("SELECT attempt_count FROM password_reset_otps WHERE user_id = ?",
                Integer.class, user.getId())).isEqualTo(5);

        reset(PREFIX + "brute", otp, NEW_PASSWORD, "10.30.4.20").andExpect(status().isBadRequest());
        assertThat(userRepository.findById(user.getId()).orElseThrow().getTokenVersion()).isZero();
    }

    @Test
    void invalidPayloads_return400_andBothEndpointsAreRateLimitedPerIp() throws Exception {
        reset(PREFIX + "x", "12ab", NEW_PASSWORD, "10.30.5.1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
        mockMvc.perform(post("/api/auth/forgot-password").with(remoteIp("10.30.5.2"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + PREFIX + "x\",\"userId\":1}"))
                .andExpect(status().isBadRequest());

        for (int i = 0; i < 5; i++) {
            forgot(PREFIX + "ghost", null, "10.30.5.9");
        }
        mockMvc.perform(post("/api/auth/forgot-password").with(remoteIp("10.30.5.9"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", PREFIX + "ghost"))))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error.code").value("RATE_LIMITED"));

        for (int i = 0; i < 5; i++) {
            reset(PREFIX + "ghost", "123456", NEW_PASSWORD, "10.30.5.10").andExpect(status().isBadRequest());
        }
        reset(PREFIX + "ghost", "123456", NEW_PASSWORD, "10.30.5.10")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error.code").value("RATE_LIMITED"));
    }

    private ResultActions forgot(String username, String email, String ip) throws Exception {
        Map<String, String> payload = email == null
                ? Map.of("username", username)
                : Map.of("username", username, "email", email);
        return mockMvc.perform(post("/api/auth/forgot-password").with(remoteIp(ip))
                        .contentType(MediaType.APPLICATION_JSON).content(json(payload)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    private ResultActions reset(String username, String otp, String newPassword, String ip) throws Exception {
        return mockMvc.perform(post("/api/auth/reset-password").with(remoteIp(ip))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("username", username, "otp", otp, "newPassword", newPassword))));
    }

    private ResultActions login(String username, String password, String ip) throws Exception {
        return mockMvc.perform(post("/api/auth/login").with(remoteIp(ip))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("username", username, "password", password))));
    }

    private String captureSingleOtp(String expectedRecipient) {
        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, times(1)).send(captor.capture());
        SimpleMailMessage message = captor.getValue();
        assertThat(message.getTo()).containsExactly(expectedRecipient);
        assertThat(message.getFrom()).isEqualTo("no-reply@bluemoon.test");
        return extractOtp(message);
    }

    private List<String> captureOtps(int expected) {
        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, times(expected)).send(captor.capture());
        return captor.getAllValues().stream().map(PasswordResetIT::extractOtp).toList();
    }

    private static String extractOtp(SimpleMailMessage message) {
        Matcher matcher = OTP_IN_MAIL.matcher(message.getText());
        assertThat(matcher.find()).as("mail body contains a 6-digit OTP").isTrue();
        return matcher.group(1);
    }

    private User createUser(String suffix, UserStatus status) {
        User user = new User();
        user.setUsername(PREFIX + suffix);
        user.setPasswordHash(passwordEncoder.encode(OLD_PASSWORD));
        user.setFullName("Password Reset " + suffix);
        user.setEmail(emailOf(suffix));
        user.setPhone("0912345678");
        user.setRole(UserRole.USER);
        user.setStatus(status);
        user.setTokenVersion(0);
        return userRepository.saveAndFlush(user);
    }

    private static String emailOf(String suffix) {
        return "tst-p3r-" + suffix + "@example.com";
    }

    private int otpCount() {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM password_reset_otps o JOIN users u "
                + "ON u.id = o.user_id WHERE u.username LIKE ?", Integer.class, PREFIX + "%");
        return count == null ? 0 : count;
    }

    private void cleanup() {
        jdbc.update("DELETE o FROM password_reset_otps o JOIN users u ON u.id = o.user_id WHERE u.username LIKE ?",
                PREFIX + "%");
        jdbc.update("DELETE FROM users WHERE username LIKE ?", PREFIX + "%");
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private static RequestPostProcessor remoteIp(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }
}
