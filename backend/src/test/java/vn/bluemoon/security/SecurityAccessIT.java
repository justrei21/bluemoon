package vn.bluemoon.security;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import vn.bluemoon.config.AppProperties;
import vn.bluemoon.support.AbstractIntegrationTest;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.repository.UserRepository;

@AutoConfigureMockMvc
class SecurityAccessIT extends AbstractIntegrationTest {

    private static final String TEST_USER_PREFIX = "TST-";
    private static final String OTHER_BASE64_SECRET = Base64.getEncoder().encodeToString(
            "wrong-secret-key-0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private AppProperties appProperties;

    @Autowired
    private Clock clock;

    @Autowired
    private TestAdminMethodService testAdminMethodService;

    @BeforeEach
    void setUp() {
        cleanupTestUsers();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        cleanupTestUsers();
    }

    @Test
    void roleAccessRules_enforceUnauthenticated401User403AndAdmin200() throws Exception {
        User normalUser = createUser("TST-sec-user", UserRole.USER, UserStatus.ACTIVE, 0);
        User adminUser = createUser("TST-sec-admin", UserRole.ADMIN, UserStatus.ACTIVE, 0);
        String userToken = jwtService.generateToken(normalUser.getId(), UserRole.USER, 0);
        String adminToken = jwtService.generateToken(adminUser.getId(), UserRole.ADMIN, 0);

        assertApiError(get("/api/admin/security-test/ping"), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
        assertApiError(get("/api/me"), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");

        assertApiError(bearer(get("/api/admin/security-test/ping"), userToken), HttpStatus.FORBIDDEN, "FORBIDDEN");
        assertApiError(bearer(get("/api/fee-units/security-test/ping"), userToken), HttpStatus.FORBIDDEN, "FORBIDDEN");
        assertApiError(
                bearer(post("/api/utility-bills/security-test/ping"), userToken), HttpStatus.FORBIDDEN, "FORBIDDEN");

        mockMvc.perform(bearer(get("/api/admin/security-test/ping"), adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").value(adminUser.getId()));
        mockMvc.perform(bearer(get("/api/fee-units/security-test/ping"), adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(bearer(post("/api/utility-bills/security-test/ping"), adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(bearer(get("/api/me"), userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("USER"));
        mockMvc.perform(bearer(put("/api/me"), userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Updated Sec User",
                                  "email": "tst-sec-user@example.com",
                                  "phone": "0900000088"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullName").value("Updated Sec User"));

        User disposableAdmin = createUser("TST-sec-admin-pwd", UserRole.ADMIN, UserStatus.ACTIVE, 0);
        String disposableAdminToken = jwtService.generateToken(disposableAdmin.getId(), UserRole.ADMIN, 0);
        mockMvc.perform(bearer(put("/api/me/password"), disposableAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "oldPassword": "TestPassword123!",
                                  "newPassword": "NewPassword123!"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void roleFromDbOverridesTokenRoleClaim() throws Exception {
        User dbUser = createUser("TST-sec-dbrole", UserRole.USER, UserStatus.ACTIVE, 0);
        String spoofedAdminClaimToken = jwtService.generateToken(dbUser.getId(), UserRole.ADMIN, 0);

        assertApiError(
                bearer(get("/api/admin/security-test/ping"), spoofedAdminClaimToken),
                HttpStatus.FORBIDDEN,
                "FORBIDDEN");

        mockMvc.perform(bearer(get("/api/me"), spoofedAdminClaimToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("USER"));
    }

    @Test
    void invalidTokensAndLockedUsers_return401ApiErrorResponse() throws Exception {
        User activeUser = createUser("TST-sec-active", UserRole.USER, UserStatus.ACTIVE, 2);
        User lockedUser = createUser("TST-sec-locked", UserRole.ADMIN, UserStatus.LOCKED, 0);

        AppProperties otherProps = new AppProperties();
        otherProps.getJwt().setSecret(OTHER_BASE64_SECRET);
        otherProps.getJwt().setExpirationSeconds(300);
        String wrongSigToken = new JwtService(otherProps, clock).generateToken(activeUser.getId(), UserRole.USER, 2);

        Clock pastClock = Clock.offset(
                clock, Duration.ofSeconds(-(appProperties.getJwt().getExpirationSeconds() + 30)));
        String expiredToken = new JwtService(appProperties, pastClock)
                .generateToken(activeUser.getId(), UserRole.USER, 2);

        String wrongVersionToken = jwtService.generateToken(activeUser.getId(), UserRole.USER, 1);
        String lockedUserToken = jwtService.generateToken(lockedUser.getId(), UserRole.ADMIN, 0);

        assertApiError(bearer(get("/api/me"), wrongSigToken), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
        assertApiError(bearer(get("/api/me"), expiredToken), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
        assertApiError(bearer(get("/api/me"), wrongVersionToken), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
        assertApiError(bearer(get("/api/me"), lockedUserToken), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
        assertApiError(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer   "),
                HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
    }

    @Test
    void undeclaredRoutesAndSpringdocOutsideDev_return401Or403() throws Exception {
        User adminUser = createUser("TST-sec-deny", UserRole.ADMIN, UserStatus.ACTIVE, 0);
        String adminToken = jwtService.generateToken(adminUser.getId(), UserRole.ADMIN, 0);

        assertApiError(get("/api/undeclared-security-route"), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
        assertApiError(bearer(get("/api/undeclared-security-route"), adminToken), HttpStatus.FORBIDDEN, "FORBIDDEN");
        assertApiError(bearer(delete("/api/me"), adminToken), HttpStatus.FORBIDDEN, "FORBIDDEN");

        assertApiError(get("/v3/api-docs"), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
        assertApiError(bearer(get("/v3/api-docs"), adminToken), HttpStatus.FORBIDDEN, "FORBIDDEN");
    }

    @Test
    void directMethodSecurityAndCorsConfig_workAsConfigured() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new AuthPrincipal(100L, UserRole.USER),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_USER"))));

        assertThatThrownBy(() -> testAdminMethodService.executeAdminAction())
                .isInstanceOf(AccessDeniedException.class);

        String allowedOrigin = appProperties.getCors().getAllowedOrigins().get(0);
        mockMvc.perform(options("/api/auth/login")
                        .header(HttpHeaders.ORIGIN, allowedOrigin)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, allowedOrigin));

        mockMvc.perform(options("/api/auth/login")
                        .header(HttpHeaders.ORIGIN, "https://evil.example.com")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden());
    }

    private User createUser(String username, UserRole role, UserStatus status, int tokenVersion) {
        User user = new User();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode("TestPassword123!"));
        user.setFullName("Test User " + username);
        user.setEmail(username.toLowerCase() + "@example.com");
        user.setPhone("0900000099");
        user.setRole(role);
        user.setStatus(status);
        user.setTokenVersion(tokenVersion);
        return userRepository.saveAndFlush(user);
    }

    private void cleanupTestUsers() {
        List<User> testUsers = userRepository.findAll().stream()
                .filter(user -> user.getUsername() != null && user.getUsername().startsWith(TEST_USER_PREFIX))
                .toList();
        if (!testUsers.isEmpty()) {
            userRepository.deleteAll(testUsers);
            userRepository.flush();
        }
    }

    private static MockHttpServletRequestBuilder bearer(MockHttpServletRequestBuilder builder, String token) {
        return builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private void assertApiError(
            MockHttpServletRequestBuilder request, HttpStatus expectedStatus, String expectedCode)
            throws Exception {
        mockMvc.perform(request)
                .andExpect(status().is(expectedStatus.value()))
                .andExpect(content().contentType("application/json;charset=UTF-8"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value(expectedCode))
                .andExpect(jsonPath("$.error.fields").isEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }
}
