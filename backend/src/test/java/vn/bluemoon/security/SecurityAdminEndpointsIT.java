package vn.bluemoon.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.RestController;
import vn.bluemoon.support.AbstractIntegrationTest;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.repository.UserRepository;

/**
 * Phase 1 Gate (SPEC Criteria #1): verifies dual-layer security across all 16 real admin controllers.
 */
@AutoConfigureMockMvc
class SecurityAdminEndpointsIT extends AbstractIntegrationTest {

    private static final String TEST_USER_PREFIX = "TST-int01-sec-";
    private static final Set<String> NON_ADMIN_CONTROLLERS = Set.of(
            "AuthController", "ProfileController");

    private record EndpointCase(HttpMethod method, String path, boolean expect200ForAdmin) {}

    private static final List<EndpointCase> ADMIN_ENDPOINTS = List.of(
            new EndpointCase(HttpMethod.GET, "/api/admin/users", true),
            new EndpointCase(HttpMethod.GET, "/api/admin/audit-logs", true),
            new EndpointCase(HttpMethod.GET, "/api/admin/floors", true),
            new EndpointCase(HttpMethod.GET, "/api/admin/apartments", true),
            new EndpointCase(HttpMethod.GET, "/api/admin/households", true),
            new EndpointCase(HttpMethod.GET, "/api/admin/residents", true),
            new EndpointCase(HttpMethod.GET, "/api/admin/residency-changes", true),
            new EndpointCase(HttpMethod.GET, "/api/admin/temporary-residences", true),
            new EndpointCase(HttpMethod.GET, "/api/admin/temporary-absences", true),
            new EndpointCase(HttpMethod.GET, "/api/admin/vehicles", true),
            new EndpointCase(HttpMethod.GET, "/api/fee-units/types", true),
            new EndpointCase(HttpMethod.GET, "/api/admin/collection-periods", true),
            new EndpointCase(HttpMethod.GET, "/api/admin/bills", true),
            new EndpointCase(HttpMethod.POST, "/api/utility-bills/preview", false),
            new EndpointCase(HttpMethod.GET, "/api/bills?householdId=999999", true),
            new EndpointCase(HttpMethod.GET, "/api/invoices?householdId=999999", true),
            new EndpointCase(HttpMethod.POST, "/api/payments/invoices/999999/mark-paid", false),
            new EndpointCase(HttpMethod.GET, "/api/contribution-types", true),
            new EndpointCase(HttpMethod.GET, "/api/contributions", true),
            new EndpointCase(HttpMethod.GET, "/api/statistics/contributions", true),
            new EndpointCase(HttpMethod.GET, "/api/admin/notifications", true),
            new EndpointCase(HttpMethod.GET, "/api/admin/reconciliation/transactions", true),
            new EndpointCase(HttpMethod.GET, "/api/admin/reports/residents?format=xlsx", false),
            new EndpointCase(HttpMethod.GET, "/api/admin/complaints", true));

    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;
    @Autowired private MockMvc mockMvc;
    @Autowired private ApplicationContext applicationContext;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    @BeforeEach
    void setUp() {
        cleanupUsers();
    }

    @AfterEach
    void tearDown() {
        cleanupUsers();
    }

    @Test
    void allRealAdminControllers_declarePreAuthorizeAdmin() {
        Map<String, Object> controllers = applicationContext.getBeansWithAnnotation(RestController.class);
        List<String> adminControllers = new ArrayList<>();

        for (Object bean : controllers.values()) {
            Class<?> targetClass = AopUtils.getTargetClass(bean);
            if (!targetClass.getPackageName().startsWith("vn.bluemoon.")) {
                continue;
            }
            if (targetClass.getSimpleName().startsWith("Test")) {
                continue;
            }
            PreAuthorize annotation = AnnotatedElementUtils.findMergedAnnotation(targetClass, PreAuthorize.class);
            if ("AuthController".equals(targetClass.getSimpleName())) {
                continue;
            }
            if ("ProfileController".equals(targetClass.getSimpleName())) {
                assertThat(annotation).isNotNull();
                assertThat(annotation.value()).contains("USER").contains("ADMIN");
                continue;
            }
            if (targetClass.getSimpleName().startsWith("Portal")) {
                assertThat(annotation)
                        .as("Portal controller %s must declare @PreAuthorize(\"hasRole('USER')\")",
                                targetClass.getSimpleName())
                        .isNotNull();
                assertThat(annotation.value()).isEqualTo("hasRole('USER')");
                continue;
            }
            if ("SePayWebhookController".equals(targetClass.getSimpleName())) {
                // Authenticated by SePayWebhookAuthFilter (static API key), not by role.
                assertThat(annotation).isNull();
                continue;
            }
            // Phase 3 (P3-02): anonymous forgot/reset password, protected by rate limit + OTP instead of roles.
            if ("PasswordResetController".equals(targetClass.getSimpleName())) {
                assertThat(annotation).isNull();
                continue;
            }
            assertThat(NON_ADMIN_CONTROLLERS).doesNotContain(targetClass.getSimpleName());
            assertThat(annotation)
                    .as("Controller %s must declare @PreAuthorize(\"hasRole('ADMIN')\")", targetClass.getSimpleName())
                    .isNotNull();
            assertThat(annotation.value()).isEqualTo("hasRole('ADMIN')");
            adminControllers.add(targetClass.getSimpleName());
        }

        // 16 Phase 1 controllers + Phase 2 (notifications, SePay reconciliation, reports) + Phase 3 (complaints).
        assertThat(adminControllers)
                .hasSize(20)
                .contains("AdminNotificationController", "AdminReconciliationController",
                        "ReportController", "AdminComplaintController");
    }

    @Test
    void allRealAdminEndpoints_blockUnauthenticated401User403AndAllowAdmin() throws Exception {
        User normalUser = createUser(TEST_USER_PREFIX + "user", UserRole.USER);
        User adminUser = createUser(TEST_USER_PREFIX + "admin", UserRole.ADMIN);
        String userToken = jwtService.generateToken(normalUser.getId(), UserRole.USER, 0);
        String adminToken = jwtService.generateToken(adminUser.getId(), UserRole.ADMIN, 0);

        for (EndpointCase endpoint : ADMIN_ENDPOINTS) {
            mockMvc.perform(buildRequest(endpoint))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

            mockMvc.perform(buildRequest(endpoint)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));

            MvcResult adminResult = mockMvc.perform(buildRequest(endpoint)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andReturn();
            int adminStatus = adminResult.getResponse().getStatus();
            assertThat(adminStatus)
                    .as("ADMIN access to %s %s must not be 401/403", endpoint.method(), endpoint.path())
                    .isNotIn(HttpStatus.UNAUTHORIZED.value(), HttpStatus.FORBIDDEN.value());
            if (endpoint.expect200ForAdmin()) {
                assertThat(adminStatus)
                        .as("ADMIN GET %s should return 200 OK", endpoint.path())
                        .isEqualTo(HttpStatus.OK.value());
            }
        }
    }

    private MockHttpServletRequestBuilder buildRequest(EndpointCase endpoint) {
        if (endpoint.method() == HttpMethod.POST) {
            return post(endpoint.path())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{}");
        }
        return get(endpoint.path());
    }

    private User createUser(String username, UserRole role) {
        User user = new User();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode("TestPassword123!"));
        user.setFullName("Gate Security " + role);
        user.setEmail(username.toLowerCase() + "@example.com");
        user.setPhone("0900000196");
        user.setRole(role);
        user.setStatus(UserStatus.ACTIVE);
        user.setTokenVersion(0);
        return userRepository.saveAndFlush(user);
    }

    private void cleanupUsers() {
        // Admin report exports write EXPORT_REPORT audit rows referencing the test admin (FK on actor_user_id).
        jdbcTemplate.update(
                "DELETE a FROM audit_logs a JOIN users u ON u.id = a.actor_user_id WHERE u.username LIKE ?",
                TEST_USER_PREFIX + "%");
        List<User> users = userRepository.findAll().stream()
                .filter(u -> u.getUsername() != null && u.getUsername().startsWith(TEST_USER_PREFIX))
                .toList();
        if (!users.isEmpty()) {
            userRepository.deleteAll(users);
            userRepository.flush();
        }
    }
}
