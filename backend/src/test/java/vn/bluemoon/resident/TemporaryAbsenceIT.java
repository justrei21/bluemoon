package vn.bluemoon.resident;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static vn.bluemoon.resident.TemporaryStayTestFixture.IDENTITY_PREFIX;
import static vn.bluemoon.resident.TemporaryStayTestFixture.RAW_PASSWORD;
import static vn.bluemoon.resident.TemporaryStayTestFixture.absencePayload;
import static vn.bluemoon.resident.TemporaryStayTestFixture.bearer;
import static vn.bluemoon.resident.TemporaryStayTestFixture.jsonBearer;
import static vn.bluemoon.resident.TemporaryStayTestFixture.remoteIp;

import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.springframework.transaction.PlatformTransactionManager;
import vn.bluemoon.apartment.repository.ApartmentRepository;
import vn.bluemoon.apartment.repository.FloorRepository;
import vn.bluemoon.audit.repository.AuditLogRepository;
import vn.bluemoon.common.exception.ConflictException;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;
import vn.bluemoon.household.repository.HouseholdRepository;
import vn.bluemoon.resident.dto.CreateTemporaryAbsenceRequest;
import vn.bluemoon.resident.entity.ResidenceType;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.resident.entity.ResidentStatus;
import vn.bluemoon.resident.entity.TemporaryAbsence;
import vn.bluemoon.resident.entity.TemporaryStayStatus;
import vn.bluemoon.resident.repository.ResidencyChangeRepository;
import vn.bluemoon.resident.repository.ResidentRepository;
import vn.bluemoon.resident.repository.TemporaryAbsenceRepository;
import vn.bluemoon.resident.repository.TemporaryResidenceRepository;
import vn.bluemoon.resident.service.TemporaryAbsenceService;
import vn.bluemoon.security.JwtService;
import vn.bluemoon.support.AbstractIntegrationTest;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.repository.UserRepository;

@AutoConfigureMockMvc
class TemporaryAbsenceIT extends AbstractIntegrationTest {

    private static final String LOGIN_IP = "198.51.100.93";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PlatformTransactionManager txManager;
    @Autowired private TemporaryAbsenceService temporaryAbsenceService;
    @Autowired private UserRepository userRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private FloorRepository floorRepository;
    @Autowired private ApartmentRepository apartmentRepository;
    @Autowired private HouseholdRepository householdRepository;
    @Autowired private ResidentRepository residentRepository;
    @Autowired private ResidencyChangeRepository residencyChangeRepository;
    @Autowired private TemporaryResidenceRepository temporaryResidenceRepository;
    @Autowired private TemporaryAbsenceRepository temporaryAbsenceRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    private TemporaryStayTestFixture fx;
    private User adminUser;
    private String adminToken;
    private String userToken;

    @BeforeEach
    void setUp() {
        this.fx = new TemporaryStayTestFixture(
                txManager, userRepository, auditLogRepository, floorRepository, apartmentRepository,
                householdRepository, residentRepository, residencyChangeRepository,
                temporaryResidenceRepository, temporaryAbsenceRepository, passwordEncoder);
        fx.cleanupAll();
        this.adminUser = fx.createUser("ta-admin", UserRole.ADMIN, UserStatus.ACTIVE);
        User regularUser = fx.createUser("ta-user", UserRole.USER, UserStatus.ACTIVE);
        this.adminToken = jwtService.generateToken(adminUser.getId(), adminUser.getRole(), adminUser.getTokenVersion());
        this.userToken = jwtService.generateToken(regularUser.getId(), regularUser.getRole(), regularUser.getTokenVersion());
    }

    @AfterEach
    void tearDown() {
        fx.cleanupAll();
    }

    @Test
    void securityStrictDtoAndInvalidQueryParamsAreRejected() throws Exception {
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login").with(remoteIp(LOGIN_IP))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("username", adminUser.getUsername(), "password", RAW_PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();
        String loggedInToken = objectMapper.readTree(loginResult.getResponse().getContentAsString())
                .at("/data/accessToken").asText();
        assertThat(loggedInToken).isNotBlank();

        mockMvc.perform(get("/api/admin/temporary-absences")).andExpect(status().isUnauthorized());
        mockMvc.perform(bearer(get("/api/admin/temporary-absences"), userToken)).andExpect(status().isForbidden());
        mockMvc.perform(bearer(put("/api/admin/temporary-absences/1/end"), userToken)).andExpect(status().isForbidden());
        mockMvc.perform(bearer(put("/api/admin/temporary-absences/1/cancel"), userToken)).andExpect(status().isForbidden());

        Map<String, Object> badCreate = absencePayload(1L, "2026-03-01", "2026-04-01", "Da Nang", "Cong tac");
        badCreate.put("extraField", "reject");
        mockMvc.perform(jsonBearer(post("/api/admin/temporary-absences"), loggedInToken, toJson(badCreate)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(bearer(get("/api/admin/temporary-absences").param("sort", "invalidField,asc"), loggedInToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(bearer(get("/api/admin/temporary-absences")
                        .param("fromDate", "2026-06-01").param("toDate", "2026-05-01"), loggedInToken))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createValidationsFilterOverlapDatesAndSortNested() throws Exception {
        Household activeH = fx.createHousehold(13, "A01", HouseholdStatus.ACTIVE, LocalDate.of(2026, 2, 1), null);
        Household endedH = fx.createHousehold(
                13, "A02", HouseholdStatus.ENDED, LocalDate.of(2025, 1, 1), LocalDate.of(2025, 12, 31));
        Resident perm = fx.createResident(
                activeH, "PermAbs", LocalDate.of(1990, 4, 1), IDENTITY_PREFIX + "A1", "Chủ hộ",
                ResidenceType.PERMANENT, ResidentStatus.ACTIVE);
        Resident temp = fx.createResident(
                activeH, "TempAbs", LocalDate.of(1995, 5, 1), IDENTITY_PREFIX + "A2", "Người tạm trú",
                ResidenceType.TEMPORARY, ResidentStatus.ACTIVE);
        Resident movedOut = fx.createResident(
                activeH, "OutAbs", LocalDate.of(1992, 6, 1), IDENTITY_PREFIX + "A3", "Con",
                ResidenceType.PERMANENT, ResidentStatus.MOVED_OUT);
        Resident endedMember = fx.createResident(
                endedH, "EndedAbs", LocalDate.of(1988, 7, 1), IDENTITY_PREFIX + "A4", "Chủ hộ",
                ResidenceType.PERMANENT, ResidentStatus.ACTIVE);

        mockMvc.perform(jsonBearer(post("/api/admin/temporary-absences"), adminToken,
                        toJson(absencePayload(temp.getId(), "2026-03-01", "2026-04-01", "TP HCM", "Du lich"))))
                .andExpect(status().isConflict());
        mockMvc.perform(jsonBearer(post("/api/admin/temporary-absences"), adminToken,
                        toJson(absencePayload(movedOut.getId(), "2026-03-01", "2026-04-01", "TP HCM", "Du lich"))))
                .andExpect(status().isConflict());
        mockMvc.perform(jsonBearer(post("/api/admin/temporary-absences"), adminToken,
                        toJson(absencePayload(endedMember.getId(), "2026-03-01", "2026-04-01", "TP HCM", "Du lich"))))
                .andExpect(status().isConflict());
        mockMvc.perform(jsonBearer(post("/api/admin/temporary-absences"), adminToken,
                        toJson(absencePayload(perm.getId(), "2026-04-10", "2026-04-01", "TP HCM", "Sai ngay"))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(jsonBearer(post("/api/admin/temporary-absences"), adminToken,
                        toJson(absencePayload(perm.getId(), "2026-01-15", "2026-02-15", "TP HCM", "Truoc start"))))
                .andExpect(status().isBadRequest());

        MvcResult created = mockMvc.perform(jsonBearer(post("/api/admin/temporary-absences"), adminToken,
                        toJson(absencePayload(perm.getId(), "2026-03-01", "2026-05-01", "Da Nang", "Cong tac dai han"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.residentId").value(perm.getId()))
                .andExpect(jsonPath("$.data.apartmentCode").value(activeH.getApartment().getCode()))
                .andExpect(jsonPath("$.data.householdCode").doesNotExist())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andReturn();
        long absId = objectMapper.readTree(created.getResponse().getContentAsString()).at("/data/id").asLong();

        assertThat(residentRepository.findById(perm.getId()).orElseThrow().getStatus()).isEqualTo(ResidentStatus.ACTIVE);
        assertThat(auditLogRepository.findAll()).anyMatch(l ->
                TemporaryAbsenceService.ACTION_CREATE.equals(l.getAction()) && absId == l.getEntityId());

        mockMvc.perform(bearer(get("/api/admin/temporary-absences")
                        .param("apartmentId", String.valueOf(activeH.getApartment().getId()))
                        .param("fromDate", "2026-04-01").param("toDate", "2026-04-15")
                        .param("keyword", "Da Nang")
                        .param("sort", "residentName,asc"), adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].id").value(absId));
    }

    @Test
    void overlapEndCancelAndSoftDeletedResidentLifecycle() throws Exception {
        Household activeH = fx.createHousehold(13, "A03", HouseholdStatus.ACTIVE, LocalDate.of(2026, 1, 1), null);
        Resident perm = fx.createResident(
                activeH, "PermCycle", LocalDate.of(1991, 8, 1), IDENTITY_PREFIX + "C2", "Thành viên",
                ResidenceType.PERMANENT, ResidentStatus.ACTIVE);

        long abs1 = createAbsenceAndReturnId(perm.getId(), "2026-03-01", "2026-04-30");
        mockMvc.perform(jsonBearer(post("/api/admin/temporary-absences"), adminToken,
                        toJson(absencePayload(perm.getId(), "2026-04-15", "2026-05-15", "Hue", "Overlap"))))
                .andExpect(status().isConflict());

        long abs2 = createAbsenceAndReturnId(perm.getId(), "2026-05-01", "2026-05-31");
        mockMvc.perform(bearer(put("/api/admin/temporary-absences/" + abs1 + "/end"), adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ENDED"));
        mockMvc.perform(bearer(put("/api/admin/temporary-absences/" + abs1 + "/end"), adminToken))
                .andExpect(status().isConflict());

        createAbsenceAndReturnId(perm.getId(), "2026-03-01", "2026-04-30");
        mockMvc.perform(bearer(put("/api/admin/temporary-absences/" + abs2 + "/cancel"), adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
        mockMvc.perform(bearer(put("/api/admin/temporary-absences/" + abs2 + "/cancel"), adminToken))
                .andExpect(status().isConflict());
        assertThat(auditLogRepository.findAll()).anyMatch(l ->
                TemporaryAbsenceService.ACTION_CANCEL.equals(l.getAction()) && abs2 == l.getEntityId());

        Resident delPerm = fx.createResident(
                activeH, "PermDel", LocalDate.of(1993, 9, 1), IDENTITY_PREFIX + "D2", "Thành viên",
                ResidenceType.PERMANENT, ResidentStatus.ACTIVE);
        long delAbs = createAbsenceAndReturnId(delPerm.getId(), "2026-03-01", "2026-04-01");
        fx.softDeleteResidentDirect(delPerm.getId());
        mockMvc.perform(bearer(put("/api/admin/temporary-absences/" + delAbs + "/end"), adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ENDED"));
    }

    @Test
    void concurrentOverlappingCreateAllowsOnlyOneActiveAbsence() throws Exception {
        Household activeH = fx.createHousehold(13, "A04", HouseholdStatus.ACTIVE, LocalDate.of(2026, 1, 1), null);
        Resident perm = fx.createResident(
                activeH, "ConcPerm", LocalDate.of(1989, 10, 10), IDENTITY_PREFIX + "C3", "Thành viên",
                ResidenceType.PERMANENT, ResidentStatus.ACTIVE);

        CreateTemporaryAbsenceRequest req1 = new CreateTemporaryAbsenceRequest(
                perm.getId(), LocalDate.of(2026, 4, 1), LocalDate.of(2026, 5, 31), "Nha Trang", "Thread 1");
        CreateTemporaryAbsenceRequest req2 = new CreateTemporaryAbsenceRequest(
                perm.getId(), LocalDate.of(2026, 5, 1), LocalDate.of(2026, 6, 30), "Nha Trang", "Thread 2");

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<String> f1 = pool.submit(() -> runCreate(ready, start, req1));
            Future<String> f2 = pool.submit(() -> runCreate(ready, start, req2));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<String> outcomes = List.of(f1.get(15, TimeUnit.SECONDS), f2.get(15, TimeUnit.SECONDS));
            assertThat(outcomes).containsExactlyInAnyOrder("OK", "CONFLICT");
        } finally {
            pool.shutdownNow();
        }
        List<TemporaryAbsence> rows = temporaryAbsenceRepository.findAllByResidentIdOrderByFromDateDescIdDesc(perm.getId());
        assertThat(rows).filteredOn(r -> r.getStatus() == TemporaryStayStatus.ACTIVE).hasSize(1);
    }

    private String runCreate(CountDownLatch ready, CountDownLatch start, CreateTemporaryAbsenceRequest req)
            throws InterruptedException {
        ready.countDown();
        start.await(5, TimeUnit.SECONDS);
        try {
            temporaryAbsenceService.createTemporaryAbsence(adminUser.getId(), req);
            return "OK";
        } catch (ConflictException ex) {
            return "CONFLICT";
        }
    }

    private long createAbsenceAndReturnId(Long residentId, String from, String to) throws Exception {
        MvcResult res = mockMvc.perform(jsonBearer(post("/api/admin/temporary-absences"), adminToken,
                        toJson(absencePayload(residentId, from, to, "Da Nang", "Cong tac"))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).at("/data/id").asLong();
    }

    private String toJson(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }
}
