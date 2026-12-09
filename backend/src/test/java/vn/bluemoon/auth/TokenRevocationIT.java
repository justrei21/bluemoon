package vn.bluemoon.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import vn.bluemoon.support.AbstractIntegrationTest;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.repository.UserRepository;

@AutoConfigureMockMvc
class TokenRevocationIT extends AbstractIntegrationTest {

    private static final String USER_PREFIX = "TST-tr-";
    private static final String INITIAL_PASSWORD = "InitialPass123!";
    private static final String NEW_PASSWORD = "RotatedPass456!";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        cleanupTestUsers();
    }

    @AfterEach
    void tearDown() {
        cleanupTestUsers();
    }

    @Test
    void changePassword_incrementsTokenVersionAndRevokesOldJwtImmediately() throws Exception {
        String username = USER_PREFIX + "rotate";
        createActiveUser(username);

        String oldToken = loginAndExtractToken(username, INITIAL_PASSWORD, "198.51.100.50");

        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + oldToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value(username));

        mockMvc.perform(put("/api/me/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + oldToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "oldPassword", INITIAL_PASSWORD,
                                "newPassword", NEW_PASSWORD))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value(nullValue()));

        User reloaded = userRepository.findByUsername(username).orElseThrow();
        assertThat(reloaded.getTokenVersion()).isEqualTo(1);
        assertThat(passwordEncoder.matches(NEW_PASSWORD, reloaded.getPasswordHash())).isTrue();

        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + oldToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

        mockMvc.perform(post("/api/auth/login")
                        .with(remoteIp("198.51.100.51"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", INITIAL_PASSWORD))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

        String newToken = loginAndExtractToken(username, NEW_PASSWORD, "198.51.100.52");
        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + newToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value(username));
    }

    @Test
    void changePassword_wrongOldPassword_returns400BusinessRuleAndKeepsTokenValid() throws Exception {
        String username = USER_PREFIX + "wrong-old";
        createActiveUser(username);
        String token = loginAndExtractToken(username, INITIAL_PASSWORD, "198.51.100.53");

        mockMvc.perform(put("/api/me/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "oldPassword", "WrongOldPass123!",
                                "newPassword", NEW_PASSWORD))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE"));

        User reloaded = userRepository.findByUsername(username).orElseThrow();
        assertThat(reloaded.getTokenVersion()).isZero();

        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value(username));
    }

    @Test
    void changePassword_unknownFieldInBody_returns400BadRequestAndKeepsTokenValid() throws Exception {
        String username = USER_PREFIX + "unknown-field";
        createActiveUser(username);
        String token = loginAndExtractToken(username, INITIAL_PASSWORD, "198.51.100.54");

        mockMvc.perform(put("/api/me/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "oldPassword", INITIAL_PASSWORD,
                                "newPassword", NEW_PASSWORD,
                                "tokenVersion", 0))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("BAD_REQUEST"));

        User reloaded = userRepository.findByUsername(username).orElseThrow();
        assertThat(reloaded.getTokenVersion()).isZero();

        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value(username));
    }

    private String loginAndExtractToken(String username, String password, String ip) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .with(remoteIp(ip))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.data.expiresIn").isNumber())
                .andExpect(jsonPath("$.data.expiresAt").isNotEmpty())
                .andExpect(jsonPath("$.data.user.username").value(username))
                .andReturn();

        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.path("data").path("accessToken").asText();
    }

    private void createActiveUser(String username) {
        User user = new User();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(INITIAL_PASSWORD));
        user.setFullName("Token Revocation User");
        user.setEmail(username.toLowerCase() + "@example.com");
        user.setPhone("0912345678");
        user.setRole(UserRole.USER);
        user.setStatus(UserStatus.ACTIVE);
        user.setTokenVersion(0);
        userRepository.saveAndFlush(user);
    }

    private void cleanupTestUsers() {
        List<User> users = userRepository.findAll().stream()
                .filter(u -> u.getUsername() != null && u.getUsername().startsWith(USER_PREFIX))
                .toList();
        if (!users.isEmpty()) {
            userRepository.deleteAll(users);
            userRepository.flush();
        }
    }

    private static RequestPostProcessor remoteIp(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }
}
