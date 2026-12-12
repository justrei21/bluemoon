package vn.bluemoon.resident;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static vn.bluemoon.resident.ResidentTestFixture.IDENTITY_PREFIX;
import static vn.bluemoon.resident.ResidentTestFixture.bearer;
import static vn.bluemoon.resident.ResidentTestFixture.changePayload;
import static vn.bluemoon.resident.ResidentTestFixture.jsonBearer;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.util.List;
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
import vn.bluemoon.apartment.repository.ApartmentRepository;
import vn.bluemoon.apartment.repository.FloorRepository;
import vn.bluemoon.audit.repository.AuditLogRepository;
import vn.bluemoon.common.exception.ConflictException;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;
import vn.bluemoon.household.repository.HouseholdRepository;
import vn.bluemoon.resident.dto.RecordResidencyChangeRequest;
import vn.bluemoon.resident.entity.ResidenceType;
import vn.bluemoon.resident.entity.ResidencyChange;
import vn.bluemoon.resident.entity.ResidencyChangeType;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.resident.entity.ResidentStatus;
import vn.bluemoon.resident.repository.ResidencyChangeRepository;
import vn.bluemoon.resident.repository.ResidentRepository;
import vn.bluemoon.resident.service.ResidencyChangeService;
import vn.bluemoon.security.JwtService;
import vn.bluemoon.support.AbstractIntegrationTest;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.repository.UserRepository;

@AutoConfigureMockMvc
class ResidencyChangeIT extends AbstractIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PlatformTransactionManager txManager;
    @Autowired private ResidencyChangeService residencyChangeService;
    @Autowired private UserRepository userRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private FloorRepository floorRepository;
    @Autowired private ApartmentRepository apartmentRepository;
    @Autowired private HouseholdRepository householdRepository;
    @Autowired private ResidentRepository residentRepository;
    @Autowired private ResidencyChangeRepository residencyChangeRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    private ResidentTestFixture fx;
    private User adminUser;
    private String adminToken;

    @BeforeEach
    void setUp() {
        this.fx = new ResidentTestFixture(
                txManager, userRepository, auditLogRepository, floorRepository, apartmentRepository,
                householdRepository, residentRepository, residencyChangeRepository, passwordEncoder);
        fx.cleanupAll();
        this.adminUser = fx.createUser("chg-admin", UserRole.ADMIN, UserStatus.ACTIVE);
        this.adminToken = jwtService.generateToken(adminUser.getId(), adminUser.getRole(), adminUser.getTokenVersion());
    }

    @AfterEach
    void tearDown() {
        fx.cleanupAll();
    }

    @Test
    void recordAllChangeTypesProtectActiveHeadAndSyncHeadLabels() throws Exception {
        Household h1 = fx.createHousehold(10, "A01", HouseholdStatus.ACTIVE, LocalDate.of(2026, 2, 1), null);
        Household h2 = fx.createHousehold(10, "A02", HouseholdStatus.ACTIVE, LocalDate.of(2026, 2, 1), null);
        Resident head1 = fx.createResident(
                h1, "Head1", LocalDate.of(1980, 1, 1), IDENTITY_PREFIX + "A1", "Chủ hộ",
                ResidenceType.PERMANENT, ResidentStatus.ACTIVE);
        fx.setHead(h1, head1);
        Resident m1 = fx.createResident(
                h1, "Mem1", LocalDate.of(1990, 5, 5), IDENTITY_PREFIX + "A2", "Vợ",
                ResidenceType.PERMANENT, ResidentStatus.ACTIVE);
        Resident m2 = fx.createResident(
                h1, "Mem2", LocalDate.of(2026, 2, 10), null, "Con",
                ResidenceType.PERMANENT, ResidentStatus.ACTIVE);

        mockMvc.perform(jsonBearer(post("/api/admin/residency-changes"), adminToken,
                        toJson(changePayload(head1.getId(), "MOVE_OUT", null, null, "2026-03-01", "Di xa"))))
                .andExpect(status().isConflict());
        mockMvc.perform(jsonBearer(post("/api/admin/residency-changes"), adminToken,
                        toJson(changePayload(head1.getId(), "TRANSFER", h2.getId(), "Thành viên", "2026-03-01", null))))
                .andExpect(status().isConflict());
        mockMvc.perform(jsonBearer(post("/api/admin/residency-changes"), adminToken,
                        toJson(changePayload(head1.getId(), "DEATH", null, null, "2026-03-01", null))))
                .andExpect(status().isConflict());

        mockMvc.perform(jsonBearer(post("/api/admin/residency-changes"), adminToken,
                        toJson(changePayload(m2.getId(), "BIRTH", null, "Con ruột", "2026-02-10", "Khai sinh"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.recordedByUsername").value(adminUser.getUsername()));

        mockMvc.perform(jsonBearer(post("/api/admin/residency-changes"), adminToken,
                        toJson(changePayload(m1.getId(), "CORRECTION", null, "Vợ hợp pháp", "2026-02-15", "Đính chính"))))
                .andExpect(status().isCreated());
        assertThat(residentRepository.findById(m1.getId()).orElseThrow().getRelationshipToHead()).isEqualTo("Vợ hợp pháp");

        mockMvc.perform(jsonBearer(post("/api/admin/residency-changes"), adminToken,
                        toJson(changePayload(head1.getId(), "HEAD_CHANGE", null, null, "2026-03-01", null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE"));

        MvcResult headChangeRes = mockMvc.perform(jsonBearer(post("/api/admin/residency-changes"), adminToken,
                        toJson(changePayload(m1.getId(), "HEAD_CHANGE", null, null, "2026-03-02", "Đổi chủ hộ"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.fromHouseholdId").value(h1.getId()))
                .andExpect(jsonPath("$.data.toHouseholdId").value(h1.getId()))
                .andReturn();
        Long headChangeId = objectMapper.readTree(headChangeRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();
        assertAuditActionExists(headChangeId);
        assertThat(householdRepository.findById(h1.getId()).orElseThrow().getHeadResident().getId()).isEqualTo(m1.getId());
        assertThat(residentRepository.findById(m1.getId()).orElseThrow().getRelationshipToHead()).isEqualTo("Chủ hộ");
        assertThat(residentRepository.findById(head1.getId()).orElseThrow().getRelationshipToHead()).isEqualTo("Thành viên");

        mockMvc.perform(jsonBearer(post("/api/admin/residency-changes"), adminToken,
                        toJson(changePayload(head1.getId(), "MOVE_OUT", null, null, "2026-03-05", "Chuyển đi"))))
                .andExpect(status().isCreated());
        assertThat(residentRepository.findById(head1.getId()).orElseThrow().getStatus()).isEqualTo(ResidentStatus.MOVED_OUT);

        mockMvc.perform(jsonBearer(post("/api/admin/residency-changes"), adminToken,
                        toJson(changePayload(head1.getId(), "MOVE_IN", h2.getId(), "Em", "2026-03-06", "Nhập hộ mới"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.toHouseholdId").value(h2.getId()));
        Resident movedBack = residentRepository.findById(head1.getId()).orElseThrow();
        assertThat(movedBack.getStatus()).isEqualTo(ResidentStatus.ACTIVE);
        assertThat(movedBack.getHousehold().getId()).isEqualTo(h2.getId());
        assertThat(movedBack.getRelationshipToHead()).isEqualTo("Em");

        mockMvc.perform(jsonBearer(post("/api/admin/residency-changes"), adminToken,
                        toJson(changePayload(m2.getId(), "DEATH", null, null, "2026-03-08", "Báo tử"))))
                .andExpect(status().isCreated());
        assertThat(residentRepository.findById(m2.getId()).orElseThrow().getStatus()).isEqualTo(ResidentStatus.DECEASED);

        mockMvc.perform(jsonBearer(post("/api/admin/residency-changes"), adminToken,
                        toJson(changePayload(m2.getId(), "MOVE_IN", h2.getId(), null, "2026-03-09", null))))
                .andExpect(status().isConflict());
    }

    @Test
    void transferFormerHeadOfEndedHouseholdSucceedsAndPreservesHistory() throws Exception {
        Household endedH = fx.createHousehold(
                11, "E01", HouseholdStatus.ENDED, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 28));
        Household targetH = fx.createHousehold(11, "E02", HouseholdStatus.ACTIVE, LocalDate.of(2026, 3, 1), null);
        Resident formerHead = fx.createResident(
                endedH, "OldHead", LocalDate.of(1982, 7, 7), IDENTITY_PREFIX + "E1", "Chủ hộ",
                ResidenceType.PERMANENT, ResidentStatus.ACTIVE);
        fx.setHead(endedH, formerHead);
        Resident targetHead = fx.createResident(
                targetH, "TargetHead", LocalDate.of(1984, 8, 8), IDENTITY_PREFIX + "E2", "Chủ hộ",
                ResidenceType.PERMANENT, ResidentStatus.ACTIVE);
        fx.setHead(targetH, targetHead);

        MvcResult res = mockMvc.perform(jsonBearer(post("/api/admin/residency-changes"), adminToken,
                        toJson(changePayload(formerHead.getId(), "TRANSFER", targetH.getId(), null, "2026-03-05", "Chuyển sang hộ mới"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.fromHouseholdId").value(endedH.getId()))
                .andExpect(jsonPath("$.data.toHouseholdId").value(targetH.getId()))
                .andExpect(jsonPath("$.data.type").value("TRANSFER"))
                .andReturn();
        Long changeId = objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
        assertAuditActionExists(changeId);

        Resident transferred = residentRepository.findById(formerHead.getId()).orElseThrow();
        assertThat(transferred.getHousehold().getId()).isEqualTo(targetH.getId());
        assertThat(transferred.getStatus()).isEqualTo(ResidentStatus.ACTIVE);
        assertThat(transferred.getRelationshipToHead()).isEqualTo("Thành viên");
        assertThat(householdRepository.findById(endedH.getId()).orElseThrow().getHeadResident().getId())
                .isEqualTo(formerHead.getId());
        assertThat(householdRepository.findById(targetH.getId()).orElseThrow().getHeadResident().getId())
                .isEqualTo(targetHead.getId());
    }

    @Test
    void listResidencyChangesFiltersByApartmentWithoutDroppingNullSidesAndValidatesDateSort() throws Exception {
        Household h1 = fx.createHousehold(12, "L01", HouseholdStatus.ACTIVE, LocalDate.of(2026, 3, 1), null);
        Household h2 = fx.createHousehold(12, "L02", HouseholdStatus.ACTIVE, LocalDate.of(2026, 3, 1), null);
        Resident r1 = fx.createResident(
                h1, "LMem1", LocalDate.of(1993, 1, 1), IDENTITY_PREFIX + "L1", "Thành viên",
                ResidenceType.PERMANENT, ResidentStatus.ACTIVE);
        Resident r2 = fx.createResident(
                h1, "LMem2", LocalDate.of(1996, 1, 1), IDENTITY_PREFIX + "L2", "Thành viên",
                ResidenceType.PERMANENT, ResidentStatus.ACTIVE);

        residencyChangeService.recordResidencyChange(adminUser.getId(), new RecordResidencyChangeRequest(
                r1.getId(), ResidencyChangeType.BIRTH, null, null, LocalDate.of(2026, 3, 2), null));
        residencyChangeService.recordResidencyChange(adminUser.getId(), new RecordResidencyChangeRequest(
                r1.getId(), ResidencyChangeType.MOVE_OUT, null, null, LocalDate.of(2026, 3, 5), null));
        residencyChangeService.recordResidencyChange(adminUser.getId(), new RecordResidencyChangeRequest(
                r2.getId(), ResidencyChangeType.TRANSFER, h2.getId(), null, LocalDate.of(2026, 3, 10), null));

        mockMvc.perform(bearer(get("/api/admin/residency-changes"), adminToken)
                        .param("apartmentId", String.valueOf(h1.getApartment().getId()))
                        .param("sort", "residentName,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(3)));

        mockMvc.perform(bearer(get("/api/admin/residency-changes"), adminToken)
                        .param("householdId", String.valueOf(h2.getId()))
                        .param("type", "TRANSFER")
                        .param("fromDate", "2026-03-08")
                        .param("toDate", "2026-03-12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].residentId").value(r2.getId()));

        mockMvc.perform(bearer(get("/api/admin/residency-changes"), adminToken)
                        .param("fromDate", "2026-03-10")
                        .param("toDate", "2026-03-05"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE"));

        mockMvc.perform(bearer(get("/api/admin/residency-changes"), adminToken).param("sort", "badField,desc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE"));
    }

    @Test
    void concurrentMoveOutAndTransferSameResidentSerializesCleanly() throws Exception {
        Household h1 = fx.createHousehold(13, "X01", HouseholdStatus.ACTIVE, LocalDate.of(2026, 4, 1), null);
        Household h2 = fx.createHousehold(13, "X02", HouseholdStatus.ACTIVE, LocalDate.of(2026, 4, 1), null);
        Resident target = fx.createResident(
                h1, "RaceRes", LocalDate.of(1995, 6, 6), IDENTITY_PREFIX + "X1", "Thành viên",
                ResidenceType.PERMANENT, ResidentStatus.ACTIVE);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Object> f1 = pool.submit(() -> runChangeRace(ready, start, new RecordResidencyChangeRequest(
                    target.getId(), ResidencyChangeType.MOVE_OUT, null, null, LocalDate.of(2026, 4, 10), "Out")));
            Future<Object> f2 = pool.submit(() -> runChangeRace(ready, start, new RecordResidencyChangeRequest(
                    target.getId(), ResidencyChangeType.TRANSFER, h2.getId(), null, LocalDate.of(2026, 4, 10), "Transfer")));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            List<Object> outcomes = List.of(f1.get(15, TimeUnit.SECONDS), f2.get(15, TimeUnit.SECONDS));
            assertThat(outcomes.stream().filter("OK"::equals).count()).isEqualTo(1);
            assertThat(outcomes.stream().filter(ConflictException.class::isInstance).count()).isEqualTo(1);

            List<ResidencyChange> persisted = residencyChangeRepository
                    .findAllByResidentIdOrderByEffectiveDateDescIdDesc(target.getId());
            assertThat(persisted).hasSize(1);
        } finally {
            pool.shutdownNow();
        }
    }

    private Object runChangeRace(CountDownLatch ready, CountDownLatch start, RecordResidencyChangeRequest req) {
        try {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            residencyChangeService.recordResidencyChange(adminUser.getId(), req);
            return "OK";
        } catch (Throwable ex) {
            return ex;
        }
    }

    private String toJson(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private void assertAuditActionExists(Long entityId) {
        assertThat(auditLogRepository.findAll()).anyMatch(
                log -> ResidencyChangeService.ENTITY_TYPE_RESIDENCY_CHANGE.equals(log.getEntityType())
                        && ResidencyChangeService.ACTION_RECORD_CHANGE.equals(log.getAction())
                        && entityId.equals(log.getEntityId()));
    }
}
