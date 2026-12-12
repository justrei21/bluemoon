package vn.bluemoon.household;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static vn.bluemoon.household.HouseholdTestFixture.CODE_PREFIX;
import static vn.bluemoon.household.HouseholdTestFixture.bearer;
import static vn.bluemoon.household.HouseholdTestFixture.createHouseholdPayload;
import static vn.bluemoon.household.HouseholdTestFixture.jsonBearer;
import static vn.bluemoon.household.HouseholdTestFixture.remoteIp;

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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.apartment.repository.ApartmentRepository;
import vn.bluemoon.apartment.repository.FloorRepository;
import vn.bluemoon.audit.repository.AuditLogRepository;
import vn.bluemoon.billing.entity.BillStatus;
import vn.bluemoon.billing.repository.BillRepository;
import vn.bluemoon.common.exception.ConflictException;
import vn.bluemoon.household.dto.CreateHouseholdRequest;
import vn.bluemoon.household.dto.CreateInitialResidentPayload;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;
import vn.bluemoon.household.repository.HouseholdRepository;
import vn.bluemoon.household.service.HouseholdService;
import vn.bluemoon.resident.entity.Gender;
import vn.bluemoon.resident.entity.ResidenceType;
import vn.bluemoon.resident.entity.ResidencyChange;
import vn.bluemoon.resident.entity.ResidencyChangeType;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.resident.entity.ResidentStatus;
import vn.bluemoon.resident.repository.ResidencyChangeRepository;
import vn.bluemoon.resident.repository.ResidentRepository;
import vn.bluemoon.security.JwtService;
import vn.bluemoon.support.AbstractIntegrationTest;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.repository.UserRepository;

@AutoConfigureMockMvc
class HouseholdManagementIT extends AbstractIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PlatformTransactionManager txManager;
    @Autowired private HouseholdService householdService;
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

    private HouseholdTestFixture fx;
    private User adminUser;
    private String adminToken;
    private String residentToken;

    @BeforeEach
    void setUp() {
        this.fx = new HouseholdTestFixture(
                txManager, userRepository, auditLogRepository, floorRepository, apartmentRepository,
                householdRepository, residentRepository, residencyChangeRepository, passwordEncoder);
        fx.cleanupAll();
        this.adminUser = fx.createUser("hh-admin", UserRole.ADMIN, UserStatus.ACTIVE);
        User user = fx.createUser("hh-user", UserRole.USER, UserStatus.ACTIVE);
        this.adminToken = jwtService.generateToken(adminUser.getId(), adminUser.getRole(), adminUser.getTokenVersion());
        this.residentToken = jwtService.generateToken(user.getId(), user.getRole(), user.getTokenVersion());
    }

    @AfterEach
    void tearDown() {
        fx.cleanupAll();
    }

    @Test
    void securityRejectsAnonymousAndResidentUsers() throws Exception {
        mockMvc.perform(get("/api/admin/households").with(remoteIp("10.21.1.1")))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(bearer(get("/api/admin/households"), residentToken).with(remoteIp("10.21.1.2")))
                .andExpect(status().isForbidden());
    }

    @Test
    void createHouseholdValidatesRulesNormalizesIdentityRecordsMoveInAndCreatesZeroBills() throws Exception {
        Apartment notHanded = fx.createApartment(6, "NH1", ApartmentType.STANDARD, ApartmentStatus.NOT_HANDED_OVER);
        Apartment vacant1 = fx.createApartment(6, "VC1", ApartmentType.STANDARD, ApartmentStatus.VACANT);
        Apartment vacant2 = fx.createApartment(6, "VC2", ApartmentType.STANDARD, ApartmentStatus.VACANT);
        Apartment vacant3 = fx.createApartment(6, "VC3", ApartmentType.STANDARD, ApartmentStatus.VACANT);

        mockMvc.perform(jsonBearer(post("/api/admin/households"), adminToken,
                        toJson(createHouseholdPayload(notHanded.getId(), CODE_PREFIX + "H-NH1", "2026-03-01", " ", null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE"));

        MvcResult created1 = mockMvc.perform(jsonBearer(post("/api/admin/households"), adminToken,
                        toJson(createHouseholdPayload(vacant1.getId(), CODE_PREFIX + "H-VC1", "2026-03-01", "   ", null))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.members", hasSize(1)))
                .andExpect(jsonPath("$.data.members[0].relationshipToHead").value("Chủ hộ"))
                .andExpect(jsonPath("$.data.members[0].identityNumber").value(nullValue()))
                .andReturn();

        Long householdId = objectMapper.readTree(created1.getResponse().getContentAsString())
                .path("data").path("id").asLong();
        assertThat(apartmentRepository.findById(vacant1.getId()).orElseThrow().getStatus())
                .isEqualTo(ApartmentStatus.OCCUPIED);
        assertThat(billRepository.findAllByHouseholdIdAndStatusOrderByIdAsc(householdId, BillStatus.UNPAID)).isEmpty();
        assertAuditActionExists(HouseholdService.ACTION_CREATE, householdId);

        List<ResidencyChange> moveInChanges = residencyChangeRepository
                .findAllByFromHouseholdIdOrToHouseholdIdOrderByEffectiveDateDescIdDesc(householdId, householdId);
        assertThat(moveInChanges).hasSize(1);
        assertThat(moveInChanges.get(0).getType()).isEqualTo(ResidencyChangeType.MOVE_IN);

        mockMvc.perform(jsonBearer(post("/api/admin/households"), adminToken,
                        toJson(createHouseholdPayload(vacant2.getId(), CODE_PREFIX + "H-VC2", "2026-03-02", "090000009999", null))))
                .andExpect(status().isCreated());

        mockMvc.perform(jsonBearer(post("/api/admin/households"), adminToken,
                        toJson(createHouseholdPayload(vacant1.getId(), CODE_PREFIX + "H-DUPA", "2026-03-05", null, "Chủ hộ"))))
                .andExpect(status().isConflict());

        mockMvc.perform(jsonBearer(post("/api/admin/households"), adminToken,
                        toJson(createHouseholdPayload(vacant3.getId(), (CODE_PREFIX + "H-VC1").toLowerCase(), "2026-03-05", null, null))))
                .andExpect(status().isConflict());

        mockMvc.perform(jsonBearer(post("/api/admin/households"), adminToken,
                        toJson(createHouseholdPayload(vacant3.getId(), CODE_PREFIX + "H-DUPID", "2026-03-05", "090000009999", null))))
                .andExpect(status().isConflict());
    }

    @Test
    void concurrentCreateHouseholdOnSameApartmentAllowsExactlyOneSuccess() throws Exception {
        Apartment apt = fx.createApartment(7, "CONC", ApartmentType.STANDARD, ApartmentStatus.VACANT);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Object> f1 = pool.submit(() -> runCreateRace(ready, start, apt.getId(), "RACE1", "090000001001"));
            Future<Object> f2 = pool.submit(() -> runCreateRace(ready, start, apt.getId(), "RACE2", "090000001002"));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            List<Object> outcomes = List.of(f1.get(15, TimeUnit.SECONDS), f2.get(15, TimeUnit.SECONDS));
            assertThat(outcomes.stream().filter("OK"::equals).count()).isEqualTo(1);
            assertThat(outcomes.stream().filter(ConflictException.class::isInstance).count()).isEqualTo(1);
            assertThat(householdRepository.findAllByApartmentIdAndDeletedFalseOrderByStartDateDesc(apt.getId()))
                    .hasSize(1)
                    .allMatch(h -> h.getStatus() == HouseholdStatus.ACTIVE);
            assertThat(apartmentRepository.findById(apt.getId()).orElseThrow().getStatus())
                    .isEqualTo(ApartmentStatus.OCCUPIED);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void listUpdateChangeHeadAndEndHouseholdFollowAllBusinessRules() throws Exception {
        Apartment apt1 = fx.createApartment(8, "LC1", ApartmentType.STANDARD, ApartmentStatus.VACANT);
        Apartment apt2 = fx.createApartment(8, "LC2", ApartmentType.STANDARD, ApartmentStatus.OCCUPIED);
        Household otherH = fx.createActiveHousehold(apt2, "LC2", LocalDate.of(2026, 1, 1));
        Resident otherMember = fx.createResident(otherH, "OTHER", ResidentStatus.ACTIVE, null);

        MvcResult created = mockMvc.perform(jsonBearer(post("/api/admin/households"), adminToken,
                        toJson(createHouseholdPayload(apt1.getId(), CODE_PREFIX + "H-LC1", "2026-04-01", "090000002001", "Chủ hộ"))))
                .andExpect(status().isCreated())
                .andReturn();
        Long h1Id = objectMapper.readTree(created.getResponse().getContentAsString()).path("data").path("id").asLong();
        Long oldHeadId = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("headResidentId").asLong();

        Household h1 = householdRepository.findById(h1Id).orElseThrow();
        Resident activeMember = fx.createResident(h1, "M2", ResidentStatus.ACTIVE, null);
        Resident inactiveMember = fx.createResident(h1, "M3", ResidentStatus.INACTIVE, null);

        mockMvc.perform(bearer(get("/api/admin/households"), adminToken)
                        .param("apartmentId", String.valueOf(apt1.getId()))
                        .param("status", "ACTIVE")
                        .param("sort", "apartmentCode,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].id").value(h1Id));

        mockMvc.perform(bearer(get("/api/admin/households/" + h1Id), adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.members", hasSize(3)));

        mockMvc.perform(jsonBearer(put("/api/admin/households/" + h1Id), adminToken,
                        toJson(Map.of("code", CODE_PREFIX + "H-LC1-UPD", "startDate", "2026-04-02"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value(CODE_PREFIX + "H-LC1-UPD"));
        assertAuditActionExists(HouseholdService.ACTION_UPDATE, h1Id);

        mockMvc.perform(jsonBearer(put("/api/admin/households/" + h1Id + "/head"), adminToken,
                        toJson(Map.of("headResidentId", oldHeadId, "effectiveDate", "2026-04-10"))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(jsonBearer(put("/api/admin/households/" + h1Id + "/head"), adminToken,
                        toJson(Map.of("headResidentId", activeMember.getId(), "effectiveDate", "2026-04-01"))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(jsonBearer(put("/api/admin/households/" + h1Id + "/head"), adminToken,
                        toJson(Map.of("headResidentId", otherMember.getId(), "effectiveDate", "2026-04-10"))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(jsonBearer(put("/api/admin/households/" + h1Id + "/head"), adminToken,
                        toJson(Map.of("headResidentId", inactiveMember.getId(), "effectiveDate", "2026-04-10"))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(jsonBearer(put("/api/admin/households/" + h1Id + "/head"), adminToken,
                        toJson(Map.of("headResidentId", activeMember.getId(), "effectiveDate", "2026-04-15", "reason", "Doi chu ho"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.headResidentId").value(activeMember.getId()));
        assertAuditActionExists(HouseholdService.ACTION_CHANGE_HEAD, h1Id);
        assertThat(residencyChangeRepository.findAllByResidentIdOrderByEffectiveDateDescIdDesc(activeMember.getId()))
                .anyMatch(c -> c.getType() == ResidencyChangeType.HEAD_CHANGE);

        mockMvc.perform(jsonBearer(put("/api/admin/households/" + h1Id + "/end"), adminToken,
                        toJson(Map.of("endDate", "2026-04-01"))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(jsonBearer(put("/api/admin/households/" + h1Id + "/end"), adminToken,
                        toJson(Map.of("endDate", "2026-05-01", "reason", "Chuyen di"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ENDED"));
        assertAuditActionExists(HouseholdService.ACTION_END, h1Id);
        assertThat(apartmentRepository.findById(apt1.getId()).orElseThrow().getStatus())
                .isEqualTo(ApartmentStatus.VACANT);

        mockMvc.perform(jsonBearer(put("/api/admin/households/" + h1Id + "/end"), adminToken,
                        toJson(Map.of("endDate", "2026-05-02"))))
                .andExpect(status().isConflict());

        mockMvc.perform(jsonBearer(post("/api/admin/households"), adminToken,
                        toJson(createHouseholdPayload(apt1.getId(), CODE_PREFIX + "H-LC1-NEW", "2026-05-05", "090000002099", "Chủ hộ"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));
    }

    private Object runCreateRace(
            CountDownLatch ready, CountDownLatch start, Long apartmentId, String suffix, String idNumber) {
        try {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            CreateHouseholdRequest req = new CreateHouseholdRequest(
                    apartmentId, CODE_PREFIX + "H-" + suffix, LocalDate.of(2026, 6, 1),
                    new CreateInitialResidentPayload(
                            CODE_PREFIX + suffix, LocalDate.of(1990, 1, 1), Gender.MALE,
                            idNumber, "0901234567", "Chủ hộ", ResidenceType.PERMANENT));
            householdService.createHousehold(adminUser.getId(), req);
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
                log -> HouseholdService.ENTITY_TYPE_HOUSEHOLD.equals(log.getEntityType())
                        && action.equals(log.getAction())
                        && entityId.equals(log.getEntityId()));
    }
}
