package vn.bluemoon.resident;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static vn.bluemoon.resident.TemporaryStayTestFixture.CODE_PREFIX;
import static vn.bluemoon.resident.TemporaryStayTestFixture.IDENTITY_PREFIX;
import static vn.bluemoon.resident.TemporaryStayTestFixture.RAW_PASSWORD;
import static vn.bluemoon.resident.TemporaryStayTestFixture.bearer;
import static vn.bluemoon.resident.TemporaryStayTestFixture.jsonBearer;
import static vn.bluemoon.resident.TemporaryStayTestFixture.remoteIp;
import static vn.bluemoon.resident.TemporaryStayTestFixture.residencePayload;

import com.fasterxml.jackson.databind.JsonNode;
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
import vn.bluemoon.resident.dto.CreateTemporaryResidenceRequest;
import vn.bluemoon.resident.entity.ResidenceType;
import vn.bluemoon.resident.entity.ResidencyChange;
import vn.bluemoon.resident.entity.ResidencyChangeType;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.resident.entity.ResidentStatus;
import vn.bluemoon.resident.entity.TemporaryResidence;
import vn.bluemoon.resident.entity.TemporaryStayStatus;
import vn.bluemoon.resident.repository.ResidencyChangeRepository;
import vn.bluemoon.resident.repository.ResidentRepository;
import vn.bluemoon.resident.repository.TemporaryAbsenceRepository;
import vn.bluemoon.resident.repository.TemporaryResidenceRepository;
import vn.bluemoon.resident.service.TemporaryResidenceService;
import vn.bluemoon.security.JwtService;
import vn.bluemoon.support.AbstractIntegrationTest;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.repository.UserRepository;

@AutoConfigureMockMvc
class TemporaryResidenceIT extends AbstractIntegrationTest {

    private static final String LOGIN_IP = "198.51.100.92";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PlatformTransactionManager txManager;
    @Autowired private TemporaryResidenceService temporaryResidenceService;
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
        this.adminUser = fx.createUser("tr-admin", UserRole.ADMIN, UserStatus.ACTIVE);
        User regularUser = fx.createUser("tr-user", UserRole.USER, UserStatus.ACTIVE);
        this.adminToken = jwtService.generateToken(adminUser.getId(), adminUser.getRole(), adminUser.getTokenVersion());
        this.userToken = jwtService.generateToken(regularUser.getId(), regularUser.getRole(), regularUser.getTokenVersion());
    }

    @AfterEach
    void tearDown() { fx.cleanupAll(); }

    @Test
    void securityStrictDtoAndInvalidQueryParamsAreRejected() throws Exception {
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login").with(remoteIp(LOGIN_IP))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("username", adminUser.getUsername(), "password", RAW_PASSWORD))))
                .andExpect(status().isOk()).andReturn();
        String loggedInToken = objectMapper.readTree(loginResult.getResponse().getContentAsString())
                .at("/data/accessToken").asText();
        assertThat(loggedInToken).isNotBlank();

        mockMvc.perform(get("/api/admin/temporary-residences")).andExpect(status().isUnauthorized());
        mockMvc.perform(bearer(get("/api/admin/temporary-residences"), userToken)).andExpect(status().isForbidden());
        mockMvc.perform(bearer(put("/api/admin/temporary-residences/1/end"), userToken)).andExpect(status().isForbidden());
        mockMvc.perform(bearer(put("/api/admin/temporary-residences/1/cancel"), userToken)).andExpect(status().isForbidden());
        mockMvc.perform(jsonBearer(post("/api/admin/temporary-residences/1/convert-permanent"), userToken, "{}"))
                .andExpect(status().isForbidden());
        Map<String, Object> badCreate = residencePayload(
                null, 1L, CODE_PREFIX + "Bad", "1995-01-01", "MALE", null, null,
                "2026-03-01", "2026-04-01", "Ha Noi", "Cong tac");
        badCreate.put("unknownField", "reject");
        mockMvc.perform(jsonBearer(post("/api/admin/temporary-residences"), loggedInToken, toJson(badCreate)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(jsonBearer(post("/api/admin/temporary-residences/1/convert-permanent"), loggedInToken,
                        toJson(Map.of("relationshipToHead", "Con", "effectiveDate", "2026-03-01", "extra", 1))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(bearer(get("/api/admin/temporary-residences").param("sort", "badField,asc"), loggedInToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(bearer(get("/api/admin/temporary-residences")
                        .param("fromDate", "2026-05-01").param("toDate", "2026-04-01"), loggedInToken))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createBothModesFilterByOverlapDatesAndSortNested() throws Exception {
        Household h1 = fx.createHousehold(12, "R01", HouseholdStatus.ACTIVE, LocalDate.of(2026, 1, 10), null);
        Household h2 = fx.createHousehold(12, "R02", HouseholdStatus.ACTIVE, LocalDate.of(2026, 1, 10), null);
        Resident perm = fx.createResident(
                h1, "Perm", LocalDate.of(1990, 1, 1), IDENTITY_PREFIX + "P1", "Chủ hộ",
                ResidenceType.PERMANENT, ResidentStatus.ACTIVE);
        fx.setHead(h1, perm);

        mockMvc.perform(jsonBearer(post("/api/admin/temporary-residences"), adminToken,
                        toJson(residencePayload(null, h1.getId(), "   ", "1996-05-01", "FEMALE", null, null,
                                "2026-03-01", "2026-05-01", "Hai Phong", "Hoc tap")))).andExpect(status().isBadRequest());
        mockMvc.perform(jsonBearer(post("/api/admin/temporary-residences"), adminToken,
                        toJson(residencePayload(null, h1.getId(), CODE_PREFIX + "Early", "1996-05-01", "FEMALE", null, null,
                                "2026-01-05", "2026-02-01", "Hai Phong", "Hoc tap")))).andExpect(status().isBadRequest());

        MvcResult createdRes = mockMvc.perform(jsonBearer(post("/api/admin/temporary-residences"), adminToken,
                        toJson(residencePayload(null, h1.getId(), CODE_PREFIX + "GuestA", "1996-05-01", "FEMALE",
                                IDENTITY_PREFIX + "G1", "   ", "2026-03-01", "2026-05-31", "Hai Phong", "Lam viec"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.householdCode").value(h1.getCode()))
                .andExpect(jsonPath("$.data.apartmentCode").value(h1.getApartment().getCode()))
                .andExpect(jsonPath("$.data.status").value("ACTIVE")).andReturn();
        JsonNode createdData = objectMapper.readTree(createdRes.getResponse().getContentAsString()).path("data");
        long tempResidentId = createdData.path("residentId").asLong();
        long firstStayId = createdData.path("id").asLong();

        Resident savedResident = residentRepository.findById(tempResidentId).orElseThrow();
        assertThat(savedResident.getResidenceType()).isEqualTo(ResidenceType.TEMPORARY);
        assertThat(savedResident.getRelationshipToHead()).isEqualTo("Người tạm trú");
        assertThat(auditLogRepository.findAll()).anyMatch(l ->
                TemporaryResidenceService.ACTION_CREATE.equals(l.getAction()) && firstStayId == l.getEntityId());

        mockMvc.perform(jsonBearer(post("/api/admin/temporary-residences"), adminToken,
                        toJson(residencePayload(null, h1.getId(), CODE_PREFIX + "Dup", "1996-05-01", "FEMALE",
                                IDENTITY_PREFIX + "G1", null, "2026-03-01", "2026-05-31", "Da Nang", "Dup"))))
                .andExpect(status().isConflict());
        mockMvc.perform(jsonBearer(post("/api/admin/temporary-residences"), adminToken,
                        toJson(residencePayload(perm.getId(), h1.getId(), null, null, null, null, null,
                                "2026-03-01", "2026-04-01", "Ha Noi", "Perm")))).andExpect(status().isConflict());
        mockMvc.perform(jsonBearer(post("/api/admin/temporary-residences"), adminToken,
                        toJson(residencePayload(tempResidentId, h1.getId(), null, null, null, null, null,
                                "2026-05-15", "2026-06-15", "Hai Phong", "Overlap")))).andExpect(status().isConflict());

        mockMvc.perform(jsonBearer(post("/api/admin/temporary-residences"), adminToken,
                        toJson(residencePayload(tempResidentId, h2.getId(), "IGNORED-NAME", "2000-01-01", "MALE",
                                "IGNORED-ID", "Bạn ở nhờ", "2026-07-01", "2026-09-30", "Hai Phong", "Gia han"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.residentName").value(CODE_PREFIX + "GuestA"))
                .andExpect(jsonPath("$.data.householdId").value(h2.getId()));
        assertThat(residentRepository.findById(tempResidentId).orElseThrow().getFullName()).isEqualTo(CODE_PREFIX + "GuestA");

        mockMvc.perform(bearer(get("/api/admin/temporary-residences")
                        .param("residentId", String.valueOf(tempResidentId))
                        .param("fromDate", "2026-04-01").param("toDate", "2026-04-30")
                        .param("sort", "apartmentCode,desc"), adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].id").value(firstStayId));
    }

    @Test
    void endCancelSoftDeletedAndConvertToPermanentEnforceInvariants() throws Exception {
        Household h1 = fx.createHousehold(12, "R03", HouseholdStatus.ACTIVE, LocalDate.of(2026, 1, 1), null);
        Resident temp = fx.createResident(
                h1, "TempLife", LocalDate.of(1995, 6, 1), IDENTITY_PREFIX + "L1", "Người tạm trú",
                ResidenceType.TEMPORARY, ResidentStatus.ACTIVE);

        long stay1 = createStayAndReturnId(temp.getId(), h1.getId(), "2026-02-01", "2026-04-01");
        mockMvc.perform(bearer(put("/api/admin/temporary-residences/" + stay1 + "/end"), adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("ENDED"));
        Resident afterEnd = residentRepository.findById(temp.getId()).orElseThrow();
        assertThat(afterEnd.getStatus()).isEqualTo(ResidentStatus.INACTIVE);
        assertThat(afterEnd.isDeleted()).isFalse();
        mockMvc.perform(bearer(put("/api/admin/temporary-residences/" + stay1 + "/end"), adminToken))
                .andExpect(status().isConflict());

        long stay2 = createStayAndReturnId(temp.getId(), h1.getId(), "2026-05-01", "2026-06-01");
        assertThat(residentRepository.findById(temp.getId()).orElseThrow().getStatus()).isEqualTo(ResidentStatus.ACTIVE);
        mockMvc.perform(bearer(put("/api/admin/temporary-residences/" + stay2 + "/cancel"), adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("CANCELLED"));
        assertThat(residentRepository.findById(temp.getId()).orElseThrow().getStatus()).isEqualTo(ResidentStatus.INACTIVE);

        long stay3 = createStayAndReturnId(temp.getId(), h1.getId(), "2026-07-01", "2026-10-01");
        mockMvc.perform(jsonBearer(post("/api/admin/temporary-residences/" + stay3 + "/convert-permanent"), adminToken,
                        toJson(Map.of("relationshipToHead", "Cháu", "effectiveDate", "2026-08-01"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("ENDED"));
        Resident converted = residentRepository.findById(temp.getId()).orElseThrow();
        assertThat(converted.getResidenceType()).isEqualTo(ResidenceType.PERMANENT);
        assertThat(converted.getStatus()).isEqualTo(ResidentStatus.ACTIVE);
        assertThat(converted.getRelationshipToHead()).isEqualTo("Cháu");
        List<ResidencyChange> changes = residencyChangeRepository.findAllByResidentIdOrderByEffectiveDateDescIdDesc(temp.getId());
        assertThat(changes).hasSize(1);
        assertThat(changes.get(0).getType()).isEqualTo(ResidencyChangeType.MOVE_IN);
        assertThat(changes.get(0).getReason()).isEqualTo("Chuyển từ tạm trú sang thường trú");
        mockMvc.perform(jsonBearer(post("/api/admin/temporary-residences/" + stay3 + "/convert-permanent"), adminToken,
                        toJson(Map.of("relationshipToHead", "Cháu", "effectiveDate", "2026-08-01"))))
                .andExpect(status().isConflict());

        Resident deletedTemp = fx.createResident(
                h1, "TempDel", LocalDate.of(1994, 3, 3), IDENTITY_PREFIX + "D1", "Người tạm trú",
                ResidenceType.TEMPORARY, ResidentStatus.ACTIVE);
        long delStay = createStayAndReturnId(deletedTemp.getId(), h1.getId(), "2026-02-01", "2026-05-01");
        fx.softDeleteResidentDirect(deletedTemp.getId());
        mockMvc.perform(jsonBearer(post("/api/admin/temporary-residences/" + delStay + "/convert-permanent"), adminToken,
                        toJson(Map.of("relationshipToHead", "Con", "effectiveDate", "2026-03-01"))))
                .andExpect(status().isConflict());
        mockMvc.perform(bearer(put("/api/admin/temporary-residences/" + delStay + "/end"), adminToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("ENDED"));
    }

    @Test
    void concurrentOverlappingCreateAllowsOnlyOneActiveStay() throws Exception {
        Household h1 = fx.createHousehold(12, "R04", HouseholdStatus.ACTIVE, LocalDate.of(2026, 1, 1), null);
        Resident temp = fx.createResident(
                h1, "ConcTemp", LocalDate.of(1997, 2, 2), IDENTITY_PREFIX + "C1", "Người tạm trú",
                ResidenceType.TEMPORARY, ResidentStatus.ACTIVE);

        CreateTemporaryResidenceRequest req1 = new CreateTemporaryResidenceRequest(
                temp.getId(), h1.getId(), null, null, null, null, null, null,
                LocalDate.of(2026, 4, 1), LocalDate.of(2026, 6, 30), "Nam Dinh", "Thread 1");
        CreateTemporaryResidenceRequest req2 = new CreateTemporaryResidenceRequest(
                temp.getId(), h1.getId(), null, null, null, null, null, null,
                LocalDate.of(2026, 5, 1), LocalDate.of(2026, 7, 31), "Nam Dinh", "Thread 2");

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<String> f1 = pool.submit(() -> runCreate(ready, start, req1));
            Future<String> f2 = pool.submit(() -> runCreate(ready, start, req2));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(List.of(f1.get(15, TimeUnit.SECONDS), f2.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder("OK", "CONFLICT");
        } finally { pool.shutdownNow(); }
        List<TemporaryResidence> rows = temporaryResidenceRepository.findAllByResidentIdOrderByFromDateDescIdDesc(temp.getId());
        assertThat(rows).filteredOn(r -> r.getStatus() == TemporaryStayStatus.ACTIVE).hasSize(1);
    }

    private String runCreate(CountDownLatch ready, CountDownLatch start, CreateTemporaryResidenceRequest req)
            throws InterruptedException {
        ready.countDown();
        start.await(5, TimeUnit.SECONDS);
        try { temporaryResidenceService.createTemporaryResidence(adminUser.getId(), req); return "OK"; }
        catch (ConflictException ex) { return "CONFLICT"; }
    }

    private long createStayAndReturnId(Long residentId, Long householdId, String from, String to) throws Exception {
        MvcResult res = mockMvc.perform(jsonBearer(post("/api/admin/temporary-residences"), adminToken,
                        toJson(residencePayload(residentId, householdId, null, null, null, null, null, from, to, "Ha Noi", "Tam tru"))))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).at("/data/id").asLong();
    }

    private String toJson(Object value) throws Exception { return objectMapper.writeValueAsString(value); }
}
