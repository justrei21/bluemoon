package vn.bluemoon.resident;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static vn.bluemoon.resident.ResidentTestFixture.CODE_PREFIX;
import static vn.bluemoon.resident.ResidentTestFixture.IDENTITY_PREFIX;
import static vn.bluemoon.resident.ResidentTestFixture.bearer;
import static vn.bluemoon.resident.ResidentTestFixture.createResidentPayload;
import static vn.bluemoon.resident.ResidentTestFixture.jsonBearer;
import static vn.bluemoon.resident.ResidentTestFixture.remoteIp;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.util.LinkedHashMap;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.repository.ApartmentRepository;
import vn.bluemoon.apartment.repository.FloorRepository;
import vn.bluemoon.audit.repository.AuditLogRepository;
import vn.bluemoon.billing.entity.BillStatus;
import vn.bluemoon.billing.repository.BillRepository;
import vn.bluemoon.common.exception.ConflictException;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;
import vn.bluemoon.household.repository.HouseholdRepository;
import vn.bluemoon.resident.dto.CreateResidentRequest;
import vn.bluemoon.resident.entity.Gender;
import vn.bluemoon.resident.entity.ResidenceType;
import vn.bluemoon.resident.entity.ResidencyChange;
import vn.bluemoon.resident.entity.ResidencyChangeType;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.resident.entity.ResidentStatus;
import vn.bluemoon.resident.repository.ResidencyChangeRepository;
import vn.bluemoon.resident.repository.ResidentRepository;
import vn.bluemoon.resident.service.ResidentService;
import vn.bluemoon.security.JwtService;
import vn.bluemoon.support.AbstractIntegrationTest;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.repository.UserRepository;

@AutoConfigureMockMvc
class ResidentManagementIT extends AbstractIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PlatformTransactionManager txManager;
    @Autowired private ResidentService residentService;
    @Autowired private UserRepository userRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private FloorRepository floorRepository;
    @Autowired private ApartmentRepository apartmentRepository;
    @Autowired private HouseholdRepository householdRepository;
    @Autowired private ResidentRepository residentRepository;
    @Autowired private ResidencyChangeRepository residencyChangeRepository;
    @Autowired private BillRepository billRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    private ResidentTestFixture fx;
    private User adminUser;
    private String adminToken;
    private String residentToken;

    @BeforeEach
    void setUp() {
        this.fx = new ResidentTestFixture(
                txManager, userRepository, auditLogRepository, floorRepository, apartmentRepository,
                householdRepository, residentRepository, residencyChangeRepository, passwordEncoder);
        fx.cleanupAll();
        this.adminUser = fx.createUser("res-admin", UserRole.ADMIN, UserStatus.ACTIVE);
        User normalUser = fx.createUser("res-user", UserRole.USER, UserStatus.ACTIVE);
        this.adminToken = jwtService.generateToken(adminUser.getId(), adminUser.getRole(), adminUser.getTokenVersion());
        this.residentToken = jwtService.generateToken(normalUser.getId(), normalUser.getRole(), normalUser.getTokenVersion());
    }

    @AfterEach
    void tearDown() {
        fx.cleanupAll();
    }

    @Test
    void securityAndStrictPayloadValidationRejectUnauthorizedAndInvalidRequests() throws Exception {
        Household activeH = fx.createHousehold(6, "S01", HouseholdStatus.ACTIVE, LocalDate.of(2026, 3, 1), null);
        Household endedH = fx.createHousehold(6, "S02", HouseholdStatus.ENDED, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 1));
        mockMvc.perform(get("/api/admin/residents").with(remoteIp("198.51.100.90"))).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/residency-changes").with(remoteIp("198.51.100.90"))).andExpect(status().isUnauthorized());
        mockMvc.perform(bearer(get("/api/admin/residents"), residentToken).with(remoteIp("198.51.100.91"))).andExpect(status().isForbidden());
        mockMvc.perform(bearer(get("/api/admin/residency-changes"), residentToken).with(remoteIp("198.51.100.91"))).andExpect(status().isForbidden());

        Map<String, Object> withExtra = new LinkedHashMap<>(createResidentPayload(
                activeH.getId(), CODE_PREFIX + "Extra", "1995-05-05", null, null, "Con", "PERMANENT", "2026-03-05", null));
        withExtra.put("deleted", true);
        mockMvc.perform(jsonBearer(post("/api/admin/residents"), adminToken, toJson(withExtra)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BAD_REQUEST"));

        mockMvc.perform(jsonBearer(post("/api/admin/residents"), adminToken, toJson(createResidentPayload(
                        activeH.getId(), "   ", "1995-05-05", null, null, "Con", "PERMANENT", "2026-03-05", null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));

        mockMvc.perform(jsonBearer(post("/api/admin/residents"), adminToken, toJson(createResidentPayload(
                        activeH.getId(), CODE_PREFIX + "Early", "1995-05-05", null, null, "Con", "PERMANENT", "2026-02-28", null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE"));

        mockMvc.perform(jsonBearer(post("/api/admin/residents"), adminToken, toJson(createResidentPayload(
                        activeH.getId(), CODE_PREFIX + "BadDob", "2026-03-10", null, null, "Con", "PERMANENT", "2026-03-05", null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE"));

        mockMvc.perform(jsonBearer(post("/api/admin/residents"), adminToken, toJson(createResidentPayload(
                        endedH.getId(), CODE_PREFIX + "Ended", "1995-05-05", null, null, "Con", "PERMANENT", "2026-01-10", null))))
                .andExpect(status().isConflict());
    }

    @Test
    void createUpdateGetSoftDeleteEnforceBirthMoveInHeadProtectionAndZeroBills() throws Exception {
        Household h1 = fx.createHousehold(7, "C01", HouseholdStatus.ACTIVE, LocalDate.of(2026, 3, 1), null);
        Resident head = fx.createResident(
                h1, "Head", LocalDate.of(1985, 1, 1), IDENTITY_PREFIX + "HEAD", "Chủ hộ",
                ResidenceType.PERMANENT, ResidentStatus.ACTIVE);
        fx.setHead(h1, head);

        MvcResult r1Res = mockMvc.perform(jsonBearer(post("/api/admin/residents"), adminToken, toJson(
                        createResidentPayload(h1.getId(), CODE_PREFIX + "Mem1", "1992-06-15", "   ", "  ",
                                "Vợ", "PERMANENT", "2026-03-10", "Chuyển về ở"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.identityNumber").value(nullValue()))
                .andExpect(jsonPath("$.data.phone").value(nullValue()))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andReturn();
        Long m1Id = objectMapper.readTree(r1Res.getResponse().getContentAsString()).path("data").path("id").asLong();

        MvcResult babyRes = mockMvc.perform(jsonBearer(post("/api/admin/residents"), adminToken, toJson(
                        createResidentPayload(h1.getId(), CODE_PREFIX + "Baby", "2026-03-15", null, null,
                                "Con", "PERMANENT", "2026-03-15", "Mới sinh"))))
                .andExpect(status().isCreated())
                .andReturn();
        Long babyId = objectMapper.readTree(babyRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        List<ResidencyChange> m1Changes = residencyChangeRepository.findAllByResidentIdOrderByEffectiveDateDescIdDesc(m1Id);
        assertThat(m1Changes).hasSize(1);
        assertThat(m1Changes.get(0).getType()).isEqualTo(ResidencyChangeType.MOVE_IN);
        List<ResidencyChange> babyChanges = residencyChangeRepository.findAllByResidentIdOrderByEffectiveDateDescIdDesc(babyId);
        assertThat(babyChanges).hasSize(1);
        assertThat(babyChanges.get(0).getType()).isEqualTo(ResidencyChangeType.BIRTH);

        assertThat(apartmentRepository.findById(h1.getApartment().getId()).orElseThrow().getStatus())
                .isEqualTo(ApartmentStatus.OCCUPIED);
        assertThat(billRepository.findAllByHouseholdIdAndStatusOrderByIdAsc(h1.getId(), BillStatus.UNPAID)).isEmpty();
        assertAuditActionExists(ResidentService.ACTION_CREATE, m1Id);

        mockMvc.perform(jsonBearer(put("/api/admin/residents/" + m1Id), adminToken, toJson(Map.of(
                        "fullName", CODE_PREFIX + "Mem1 Updated", "dateOfBirth", "1992-06-15", "gender", "FEMALE",
                        "identityNumber", IDENTITY_PREFIX + "head", "phone", "0909888777",
                        "relationshipToHead", "Vợ", "residenceType", "PERMANENT"))))
                .andExpect(status().isConflict());

        mockMvc.perform(jsonBearer(put("/api/admin/residents/" + m1Id), adminToken, toJson(Map.of(
                        "fullName", CODE_PREFIX + "Mem1 Updated", "dateOfBirth", "2026-03-20", "gender", "FEMALE",
                        "identityNumber", IDENTITY_PREFIX + "M1", "phone", "0909888777",
                        "relationshipToHead", "Vợ", "residenceType", "PERMANENT"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE"));

        mockMvc.perform(jsonBearer(put("/api/admin/residents/" + m1Id), adminToken, toJson(Map.of(
                        "fullName", CODE_PREFIX + "Mem1 Updated", "dateOfBirth", "1992-06-15", "gender", "FEMALE",
                        "identityNumber", IDENTITY_PREFIX + "M1", "phone", "0909888777",
                        "relationshipToHead", "Vợ", "residenceType", "TEMPORARY"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.identityNumber").value(IDENTITY_PREFIX + "M1"))
                .andExpect(jsonPath("$.data.residenceType").value("TEMPORARY"));
        assertAuditActionExists(ResidentService.ACTION_UPDATE, m1Id);

        mockMvc.perform(bearer(delete("/api/admin/residents/" + head.getId()), adminToken)).andExpect(status().isConflict());
        mockMvc.perform(bearer(delete("/api/admin/residents/" + m1Id), adminToken)).andExpect(status().isOk());
        assertAuditActionExists(ResidentService.ACTION_DELETE, m1Id);
        mockMvc.perform(bearer(get("/api/admin/residents/" + m1Id), adminToken)).andExpect(status().isNotFound());

        mockMvc.perform(jsonBearer(post("/api/admin/residents"), adminToken, toJson(
                        createResidentPayload(h1.getId(), CODE_PREFIX + "ReuseId", "1998-01-01", IDENTITY_PREFIX + "m1",
                                null, "Em", "PERMANENT", "2026-03-20", null))))
                .andExpect(status().isConflict());

        mockMvc.perform(bearer(get("/api/admin/residency-changes"), adminToken).param("residentId", String.valueOf(m1Id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(1)));
    }

    @Test
    void listFiltersByMultiCriteriaAndValidatesSortWhitelist() throws Exception {
        Household h1 = fx.createHousehold(8, "F01", HouseholdStatus.ACTIVE, LocalDate.of(2026, 4, 1), null);
        Household h2 = fx.createHousehold(8, "F02", HouseholdStatus.ACTIVE, LocalDate.of(2026, 4, 1), null);
        Resident r1 = fx.createResident(
                h1, "Alpha", LocalDate.of(1990, 2, 2), IDENTITY_PREFIX + "F01", "Chủ hộ",
                ResidenceType.PERMANENT, ResidentStatus.ACTIVE);
        fx.createResident(
                h2, "Beta", LocalDate.of(1995, 3, 3), IDENTITY_PREFIX + "F02", "Khách",
                ResidenceType.TEMPORARY, ResidentStatus.MOVED_OUT);

        mockMvc.perform(bearer(get("/api/admin/residents"), adminToken)
                        .param("keyword", "alpha")
                        .param("identityNumber", "tstid201-f01")
                        .param("householdId", String.valueOf(h1.getId()))
                        .param("apartmentCode", "b201-f01")
                        .param("residenceType", "PERMANENT")
                        .param("status", "ACTIVE")
                        .param("sort", "apartmentCode,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].id").value(r1.getId()));

        mockMvc.perform(bearer(get("/api/admin/residents"), adminToken).param("sort", "householdCode,desc")).andExpect(status().isOk());
        mockMvc.perform(bearer(get("/api/admin/residents"), adminToken).param("sort", "unknownField,asc"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("BUSINESS_RULE"));
    }

    @Test
    void concurrentCreateSameIdentityNumberAllowsExactlyOne() throws Exception {
        Household h1 = fx.createHousehold(9, "R01", HouseholdStatus.ACTIVE, LocalDate.of(2026, 5, 1), null);
        Household h2 = fx.createHousehold(9, "R02", HouseholdStatus.ACTIVE, LocalDate.of(2026, 5, 1), null);
        String dupIdentity = IDENTITY_PREFIX + "RACE99";
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Object> f1 = pool.submit(() -> runCreateRace(ready, start, h1.getId(), "Race1", dupIdentity));
            Future<Object> f2 = pool.submit(() -> runCreateRace(ready, start, h2.getId(), "Race2", dupIdentity.toLowerCase()));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            List<Object> outcomes = List.of(f1.get(15, TimeUnit.SECONDS), f2.get(15, TimeUnit.SECONDS));
            assertThat(outcomes.stream().filter("OK"::equals).count()).isEqualTo(1);
            assertThat(outcomes.stream().filter(ConflictException.class::isInstance).count()).isEqualTo(1);

            long count = residentRepository.findAll().stream()
                    .filter(r -> r.getIdentityNumber() != null && dupIdentity.equalsIgnoreCase(r.getIdentityNumber()))
                    .count();
            assertThat(count).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    private Object runCreateRace(
            CountDownLatch ready, CountDownLatch start, Long householdId, String suffix, String identityNumber) {
        try {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            residentService.createResident(adminUser.getId(), new CreateResidentRequest(
                    householdId, CODE_PREFIX + suffix, LocalDate.of(1994, 4, 4), Gender.MALE,
                    identityNumber, "0905556677", "Thành viên", ResidenceType.PERMANENT,
                    LocalDate.of(2026, 5, 10), null));
            return "OK";
        } catch (Throwable ex) {
            return ex;
        }
    }

    private String toJson(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private void assertAuditActionExists(String action, Long entityId) {
        assertThat(auditLogRepository.findAll()).anyMatch(
                log -> ResidentService.ENTITY_TYPE_RESIDENT.equals(log.getEntityType())
                        && action.equals(log.getAction())
                        && entityId.equals(log.getEntityId()));
    }
}
