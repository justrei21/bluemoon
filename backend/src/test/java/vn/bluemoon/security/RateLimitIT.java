package vn.bluemoon.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import vn.bluemoon.config.AppProperties;
import vn.bluemoon.support.AbstractIntegrationTest;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.repository.UserRepository;

@AutoConfigureMockMvc
class RateLimitIT extends AbstractIntegrationTest {

    private static final String TEST_PREFIX = "TST-rl-";
    private static final String VALID_PASSWORD = "Secret123!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppProperties appProperties;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        cleanupTestUsers();
    }

    @AfterEach
    void tearDown() {
        cleanupTestUsers();
    }

    @Test
    void loginEndpoint_exceedingIpLimitReturns429RateLimitedViaApiErrorWriter() throws Exception {
        String ip = "198.51.100.10";
        String otherIp = "198.51.100.11";
        int maxAttempts = appProperties.getRateLimit().getLoginIpMaxAttempts();

        for (int i = 0; i < maxAttempts; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .with(remoteIp(ip))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginPayload(TEST_PREFIX + "ip-" + i, "WrongPass123!")))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
        }

        mockMvc.perform(post("/api/auth/login")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token-should-not-win")
                        .with(remoteIp(ip))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload(TEST_PREFIX + "ip-overflow", "WrongPass123!")))
                .andExpect(status().isTooManyRequests())
                .andExpect(content().contentType("application/json;charset=UTF-8"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("RATE_LIMITED"))
                .andExpect(jsonPath("$.error.fields").isEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty());

        mockMvc.perform(post("/api/auth/login")
                        .with(remoteIp(otherIp))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload(TEST_PREFIX + "other-ip", "WrongPass123!")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void registerEndpoint_exceedingIpLimitReturns429AndDoesNotBlockLoginBucket() throws Exception {
        String ip = "198.51.100.20";
        int maxRequests = appProperties.getRateLimit().getRegisterMaxRequests();

        for (int i = 0; i < maxRequests; i++) {
            String username = TEST_PREFIX + "reg-" + i;
            mockMvc.perform(post("/api/auth/register")
                            .with(remoteIp(ip))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(registerPayload(username, username.toLowerCase() + "@example.com")))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.success").value(true));
        }

        mockMvc.perform(post("/api/auth/register")
                        .with(remoteIp(ip))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerPayload(TEST_PREFIX + "reg-overflow", "tst-rl-overflow@example.com")))
                .andExpect(status().isTooManyRequests())
                .andExpect(content().contentType("application/json;charset=UTF-8"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("RATE_LIMITED"))
                .andExpect(jsonPath("$.error.fields").isEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty());

        mockMvc.perform(post("/api/auth/login")
                        .with(remoteIp(ip))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload(TEST_PREFIX + "login-unaffected", "WrongPass123!")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void loginEndpoint_fiveFailedAttemptsForSameUsernameAndIp_blocksSixthEvenWithCorrectPassword()
            throws Exception {
        String ip = "198.51.100.30";
        String otherIp = "198.51.100.31";
        String username = TEST_PREFIX + "attempt-block";
        createActiveUser(username);

        int maxFailedAttempts = appProperties.getRateLimit().getLoginMaxAttempts();
        for (int i = 0; i < maxFailedAttempts; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .with(remoteIp(ip))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginPayload(username, "WrongPass123!")))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
        }

        mockMvc.perform(post("/api/auth/login")
                        .with(remoteIp(ip))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload(username, VALID_PASSWORD)))
                .andExpect(status().isTooManyRequests())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("RATE_LIMITED"))
                .andExpect(jsonPath("$.error.fields").isEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty());

        mockMvc.perform(post("/api/auth/login")
                        .with(remoteIp(otherIp))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload(username, VALID_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty());
    }

    @Test
    void loginEndpoint_successfulLoginResetsFailureCounter() throws Exception {
        String ip = "198.51.100.32";
        String username = TEST_PREFIX + "attempt-reset";
        createActiveUser(username);

        int maxFailedAttempts = appProperties.getRateLimit().getLoginMaxAttempts();
        for (int i = 0; i < maxFailedAttempts - 1; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .with(remoteIp(ip))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginPayload(username, "WrongPass123!")))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(post("/api/auth/login")
                        .with(remoteIp(ip))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload(username, VALID_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty());

        for (int i = 0; i < maxFailedAttempts; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .with(remoteIp(ip))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginPayload(username, "WrongPass123!")))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(post("/api/auth/login")
                        .with(remoteIp(ip))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload(username, VALID_PASSWORD)))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error.code").value("RATE_LIMITED"));
    }

    private void createActiveUser(String username) {
        User user = new User();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(VALID_PASSWORD));
        user.setFullName("Rate Limit User");
        user.setEmail(username.toLowerCase() + "@example.com");
        user.setPhone("0900000011");
        user.setRole(UserRole.USER);
        user.setStatus(UserStatus.ACTIVE);
        user.setTokenVersion(0);
        userRepository.saveAndFlush(user);
    }

    private void cleanupTestUsers() {
        List<User> testUsers = userRepository.findAll().stream()
                .filter(user -> user.getUsername() != null && user.getUsername().startsWith(TEST_PREFIX))
                .toList();
        if (!testUsers.isEmpty()) {
            userRepository.deleteAll(testUsers);
            userRepository.flush();
        }
    }

    private String loginPayload(String username, String password) throws Exception {
        return objectMapper.writeValueAsString(Map.of(
                "username", username,
                "password", password));
    }

    private String registerPayload(String username, String email) throws Exception {
        return objectMapper.writeValueAsString(Map.of(
                "username", username,
                "password", VALID_PASSWORD,
                "fullName", "Rate Limit Resident",
                "email", email,
                "phone", "0912345678"));
    }

    private static RequestPostProcessor remoteIp(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }
}
