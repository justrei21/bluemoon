package vn.bluemoon.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static vn.bluemoon.user.AdminAccountTestFixture.GRAPH_PREFIX;
import static vn.bluemoon.user.AdminAccountTestFixture.RAW_PASSWORD;
import static vn.bluemoon.user.AdminAccountTestFixture.SYSTEM_AUDIT_ACTION;
import static vn.bluemoon.user.AdminAccountTestFixture.USER_PREFIX;
import static vn.bluemoon.user.AdminAccountTestFixture.bearer;
import static vn.bluemoon.user.AdminAccountTestFixture.remoteIp;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import vn.bluemoon.apartment.repository.ApartmentRepository;
import vn.bluemoon.apartment.repository.FloorRepository;
import vn.bluemoon.audit.repository.AuditLogRepository;
import vn.bluemoon.audit.service.AuditLogService;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.repository.HouseholdRepository;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.resident.entity.ResidentStatus;
import vn.bluemoon.resident.repository.ResidentRepository;
import vn.bluemoon.security.JwtService;
import vn.bluemoon.support.AbstractIntegrationTest;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.repository.UserRepository;
import vn.bluemoon.user.service.AdminUserService;

@AutoConfigureMockMvc
class AdminAccountIT extends AbstractIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PlatformTransactionManager txManager;
    @Autowired private AdminUserService adminUserService;
    @Autowired private UserRepository userRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private AuditLogService auditLogService;
    @Autowired private FloorRepository floorRepository;
    @Autowired private ApartmentRepository apartmentRepository;
    @Autowired private HouseholdRepository householdRepository;
    @Autowired private ResidentRepository residentRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private Clock clock;

    private AdminAccountTestFixture fx;

    @BeforeEach
    void setUp() {
        this.fx = new AdminAccountTestFixture(
                txManager, userRepository, auditLogRepository, floorRepository,
                apartmentRepository, householdRepository, residentRepository, passwordEncoder);
        fx.cleanupAll();
    }

    @AfterEach
    void tearDown() {
        fx.cleanupAll();
    }

    @Test
    void adminEndpoints_enforce401UnauthenticatedAnd403ForUser() throws Exception {
        User u = fx.createUser("role-user", UserRole.USER, UserStatus.ACTIVE, null);
        String userToken = jwtService.generateToken(u.getId(), UserRole.USER, 0);

        mockMvc.perform(get("/api/admin/users")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/audit-logs")).andExpect(status().isUnauthorized());

        mockMvc.perform(bearer(get("/api/admin/users"), userToken)).andExpect(status().isForbidden());
        mockMvc.perform(bearer(get("/api/admin/users/" + u.getId()), userToken)).andExpect(status().isForbidden());
        postJson("/api/admin/users/admins", userToken, Map.of()).andExpect(status().isForbidden());
        mockMvc.perform(bearer(put("/api/admin/users/" + u.getId() + "/approve"), userToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(bearer(put("/api/admin/users/" + u.getId() + "/reject"), userToken))
                .andExpect(status().isForbidden());
        putJson("/api/admin/users/" + u.getId() + "/link-resident", userToken, Map.of("residentId", 1))
                .andExpect(status().isForbidden());
        mockMvc.perform(bearer(put("/api/admin/users/" + u.getId() + "/lock"), userToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(bearer(put("/api/admin/users/" + u.getId() + "/unlock"), userToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(bearer(get("/api/admin/audit-logs"), userToken)).andExpect(status().isForbidden());
    }

    @Test
    void listAndGetUsers_filtersPaginatesAndValidatesSort() throws Exception {
        User admin = fx.createUser("list-admin", UserRole.ADMIN, UserStatus.ACTIVE, null);
        User pending = fx.createUser("list-findme", UserRole.USER, UserStatus.PENDING, null);
        String adminToken = jwtService.generateToken(admin.getId(), UserRole.ADMIN, 0);

        mockMvc.perform(bearer(get("/api/admin/users")
                        .param("status", "PENDING").param("role", "USER")
                        .param("keyword", "list-findme").param("sort", "username,asc"), adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(1))
                .andExpect(jsonPath("$.data.items[0].username").value(USER_PREFIX + "list-findme"));

        mockMvc.perform(bearer(get("/api/admin/users").param("sort", "passwordHash,asc"), adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE"));

        mockMvc.perform(bearer(get("/api/admin/users/" + pending.getId()), adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value(pending.getUsername()));
        mockMvc.perform(bearer(get("/api/admin/users/99999999"), adminToken)).andExpect(status().isNotFound());
    }

    @Test
    void approveRejectAndLinkResident_enforcesRulesAndLogsAudit() throws Exception {
        User admin = fx.createUser("flow-admin", UserRole.ADMIN, UserStatus.ACTIVE, null);
        String adminToken = jwtService.generateToken(admin.getId(), UserRole.ADMIN, 0);
        Household hh = fx.createHouseholdGraph("A1");
        Resident rActive1 = fx.createResident(hh, "R1", ResidentStatus.ACTIVE, false);
        Resident rActive2 = fx.createResident(hh, "R2", ResidentStatus.ACTIVE, false);
        Resident rMovedOut = fx.createResident(hh, "R3", ResidentStatus.MOVED_OUT, false);
        Resident rDeleted = fx.createResident(hh, "R4", ResidentStatus.ACTIVE, true);

        User p1 = fx.createUser("pend-nobody", UserRole.USER, UserStatus.PENDING, null);
        mockMvc.perform(bearer(put("/api/admin/users/" + p1.getId() + "/approve"), adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.residentId").value(nullValue()));

        User p2 = fx.createUser("pend-link", UserRole.USER, UserStatus.PENDING, null);
        putJson("/api/admin/users/" + p2.getId() + "/approve", adminToken, Map.of("residentId", rActive1.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.residentId").value(rActive1.getId()))
                .andExpect(jsonPath("$.data.residentName").value(GRAPH_PREFIX + "R1"))
                .andExpect(jsonPath("$.data.householdId").value(hh.getId()))
                .andExpect(jsonPath("$.data.apartmentCode").value(GRAPH_PREFIX + "A1"));

        mockMvc.perform(bearer(put("/api/admin/users/" + p2.getId() + "/approve"), adminToken))
                .andExpect(status().isConflict());

        User p3 = fx.createUser("pend-rej", UserRole.USER, UserStatus.PENDING, null);
        putJson("/api/admin/users/" + p3.getId() + "/reject", adminToken, Map.of("reason", "Mismatch info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"));

        putJson("/api/admin/users/" + p1.getId() + "/link-resident", adminToken, Map.of("residentId", rActive1.getId()))
                .andExpect(status().isConflict());
        putJson("/api/admin/users/" + p1.getId() + "/link-resident", adminToken, Map.of("residentId", rDeleted.getId()))
                .andExpect(status().isNotFound());
        putJson("/api/admin/users/" + p1.getId() + "/link-resident", adminToken, Map.of("residentId", rMovedOut.getId()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE"));
        putJson("/api/admin/users/" + p1.getId() + "/link-resident", adminToken, Map.of("residentId", rActive2.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.residentId").value(rActive2.getId()));
    }

    @Test
    void lockAndUnlockUser_revokesOldJwtBlocksSelfLockAndRejectsPendingLock() throws Exception {
        User admin = fx.createUser("lock-admin", UserRole.ADMIN, UserStatus.ACTIVE, null);
        User target = fx.createUser("lock-user", UserRole.USER, UserStatus.ACTIVE, null);
        User pending = fx.createUser("lock-pend", UserRole.USER, UserStatus.PENDING, null);
        String adminToken = jwtService.generateToken(admin.getId(), UserRole.ADMIN, 0);
        String oldUserToken = jwtService.generateToken(target.getId(), UserRole.USER, 0);

        mockMvc.perform(bearer(put("/api/admin/users/" + admin.getId() + "/lock"), adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE"));
        mockMvc.perform(bearer(put("/api/admin/users/" + pending.getId() + "/lock"), adminToken))
                .andExpect(status().isConflict());

        putJson("/api/admin/users/" + target.getId() + "/lock", adminToken, Map.of("reason", "Policy violation"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("LOCKED"))
                .andExpect(jsonPath("$.data.tokenVersion").value(1));
        mockMvc.perform(bearer(get("/api/me"), oldUserToken)).andExpect(status().isUnauthorized());

        mockMvc.perform(bearer(put("/api/admin/users/" + target.getId() + "/unlock"), adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.tokenVersion").value(1));
        mockMvc.perform(bearer(get("/api/me"), oldUserToken)).andExpect(status().isUnauthorized());

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .with(remoteIp("198.51.100.60"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", target.getUsername(), "password", RAW_PASSWORD))))
                .andExpect(status().isOk()).andReturn();
        String freshToken = objectMapper.readTree(loginResult.getResponse().getContentAsString())
                .path("data").path("accessToken").asText();
        mockMvc.perform(bearer(get("/api/me"), freshToken)).andExpect(status().isOk());
    }

    @Test
    void lockAdmin_concurrentMutualLockWithTwoActiveAdmins_allowsExactlyOneWithoutDeadlock() throws Exception {
        List<Long> suspendedIds = fx.suspendPreExistingActiveAdmins();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            User adminA = fx.createUser("conc-a", UserRole.ADMIN, UserStatus.ACTIVE, null);
            User adminB = fx.createUser("conc-b", UserRole.ADMIN, UserStatus.ACTIVE, null);

            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);
            Future<String> f1 = executor.submit(() -> runConcurrentLock(adminA.getId(), adminB.getId(), ready, start));
            Future<String> f2 = executor.submit(() -> runConcurrentLock(adminB.getId(), adminA.getId(), ready, start));

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            List<String> outcomes = List.of(f1.get(15, TimeUnit.SECONDS), f2.get(15, TimeUnit.SECONDS));
            assertThat(outcomes).containsExactlyInAnyOrder("LOCKED", "BUSINESS_RULE");

            List<User> reloaded = userRepository.findAllById(List.of(adminA.getId(), adminB.getId()));
            assertThat(reloaded).filteredOn(u -> u.getStatus() == UserStatus.ACTIVE).hasSize(1);
            assertThat(reloaded).filteredOn(u -> u.getStatus() == UserStatus.LOCKED && u.getTokenVersion() == 1)
                    .hasSize(1);
        } finally {
            executor.shutdownNow();
            fx.restoreSuspendedAdmins(suspendedIds);
        }
    }

    @Test
    void createAdminAndQueryAuditLogs_logsSafelyAndSupportsFiltersAndSystemActor() throws Exception {
        User admin = fx.createUser("creator-admin", UserRole.ADMIN, UserStatus.ACTIVE, null);
        String adminToken = jwtService.generateToken(admin.getId(), UserRole.ADMIN, 0);

        postJson("/api/admin/users/admins", adminToken, Map.of(
                        "username", USER_PREFIX + "badrole", "password", RAW_PASSWORD,
                        "fullName", "Bad Role", "email", "tst-adm-badrole@example.com",
                        "phone", "0912345678", "role", "USER"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BAD_REQUEST"));

        MvcResult created = postJson("/api/admin/users/admins", adminToken, Map.of(
                        "username", "  " + USER_PREFIX + "newadm  ", "password", RAW_PASSWORD,
                        "fullName", "  New Admin  ", "email", "tst-adm-newadm@example.com", "phone", "0912345678"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.role").value("ADMIN"))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andReturn();
        long newAdminId = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        postJson("/api/admin/users/admins", adminToken, Map.of(
                        "username", USER_PREFIX + "newadm", "password", RAW_PASSWORD,
                        "fullName", "Dup Admin", "email", "tst-adm-other@example.com", "phone", "0912345678"))
                .andExpect(status().isConflict());

        MvcResult loginRes = mockMvc.perform(post("/api/auth/login")
                        .with(remoteIp("198.51.100.61"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", USER_PREFIX + "newadm", "password", RAW_PASSWORD))))
                .andExpect(status().isOk()).andReturn();
        String newToken = objectMapper.readTree(loginRes.getResponse().getContentAsString())
                .path("data").path("accessToken").asText();
        mockMvc.perform(bearer(get("/api/admin/users"), newToken)).andExpect(status().isOk());

        LocalDate today = LocalDate.now(clock);
        MvcResult auditRes = mockMvc.perform(bearer(get("/api/admin/audit-logs")
                        .param("actorUserId", String.valueOf(admin.getId()))
                        .param("action", "USER_CREATE_ADMIN").param("entityType", "USER")
                        .param("entityId", String.valueOf(newAdminId))
                        .param("fromDate", today.toString()).param("toDate", today.toString()), adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(1))
                .andExpect(jsonPath("$.data.items[0].actorUsername").value(admin.getUsername()))
                .andReturn();
        assertThat(auditRes.getResponse().getContentAsString())
                .doesNotContain(RAW_PASSWORD).doesNotContain("passwordHash");

        auditLogService.log((Long) null, SYSTEM_AUDIT_ACTION, "SYSTEM", 999999L, Map.of("source", "scheduler"));
        mockMvc.perform(bearer(get("/api/admin/audit-logs").param("action", SYSTEM_AUDIT_ACTION), adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(1))
                .andExpect(jsonPath("$.data.items[0].actorUserId").value(nullValue()))
                .andExpect(jsonPath("$.data.items[0].actorUsername").value(nullValue()));

        mockMvc.perform(bearer(get("/api/admin/audit-logs")
                        .param("fromDate", today.toString()).param("toDate", today.minusDays(1).toString()),
                        adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE"));
        mockMvc.perform(bearer(get("/api/admin/audit-logs").param("sort", "unknownField,desc"), adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE"));
    }

    private String runConcurrentLock(
            Long actorId, Long targetId, CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        assertThat(start.await(5, TimeUnit.SECONDS)).isTrue();
        try {
            adminUserService.lockUser(actorId, targetId, null);
            return "LOCKED";
        } catch (BusinessRuleException ex) {
            return "BUSINESS_RULE";
        }
    }

    private ResultActions postJson(String path, String token, Map<String, ?> body) throws Exception {
        return mockMvc.perform(bearer(post(path), token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }

    private ResultActions putJson(String path, String token, Map<String, ?> body) throws Exception {
        return mockMvc.perform(bearer(put(path), token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }
}
