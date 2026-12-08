package vn.bluemoon.apartment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static vn.bluemoon.household.HouseholdTestFixture.CODE_PREFIX;
import static vn.bluemoon.household.HouseholdTestFixture.bearer;
import static vn.bluemoon.household.HouseholdTestFixture.remoteIp;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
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
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.apartment.entity.Floor;
import vn.bluemoon.apartment.repository.ApartmentRepository;
import vn.bluemoon.apartment.repository.FloorRepository;
import vn.bluemoon.apartment.service.ApartmentService;
import vn.bluemoon.audit.entity.AuditLog;
import vn.bluemoon.audit.repository.AuditLogRepository;
import vn.bluemoon.household.HouseholdTestFixture;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.repository.HouseholdRepository;
import vn.bluemoon.resident.repository.ResidencyChangeRepository;
import vn.bluemoon.resident.repository.ResidentRepository;
import vn.bluemoon.security.JwtService;
import vn.bluemoon.support.AbstractIntegrationTest;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.repository.UserRepository;

@AutoConfigureMockMvc
class ApartmentManagementIT extends AbstractIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PlatformTransactionManager txManager;
    @Autowired private UserRepository userRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private FloorRepository floorRepository;
    @Autowired private ApartmentRepository apartmentRepository;
    @Autowired private HouseholdRepository householdRepository;
    @Autowired private ResidentRepository residentRepository;
    @Autowired private ResidencyChangeRepository residencyChangeRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    private HouseholdTestFixture fx;
    private String adminToken;
    private String residentToken;

    @BeforeEach
    void setUp() {
        this.fx = new HouseholdTestFixture(
                txManager, userRepository, auditLogRepository, floorRepository, apartmentRepository,
                householdRepository, residentRepository, residencyChangeRepository, passwordEncoder);
        fx.cleanupAll();
        User admin = fx.createUser("apt-admin", UserRole.ADMIN, UserStatus.ACTIVE);
        User user = fx.createUser("apt-user", UserRole.USER, UserStatus.ACTIVE);
        this.adminToken = jwtService.generateToken(admin.getId(), admin.getRole(), admin.getTokenVersion());
        this.residentToken = jwtService.generateToken(user.getId(), user.getRole(), user.getTokenVersion());
    }

    @AfterEach
    void tearDown() {
        fx.cleanupAll();
    }

    @Test
    void floorsAndSecurityEnforceAdminOnlyAndReturn30Floors() throws Exception {
        mockMvc.perform(get("/api/admin/floors").with(remoteIp("10.20.1.1")))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(bearer(get("/api/admin/floors"), residentToken).with(remoteIp("10.20.1.2")))
                .andExpect(status().isForbidden());

        mockMvc.perform(bearer(get("/api/admin/apartments"), residentToken).with(remoteIp("10.20.1.3")))
                .andExpect(status().isForbidden());

        mockMvc.perform(bearer(get("/api/admin/floors"), adminToken).with(remoteIp("10.20.1.4")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data", hasSize(30)))
                .andExpect(jsonPath("$.data[0].number").value(1))
                .andExpect(jsonPath("$.data[0].type").value("KIOT"))
                .andExpect(jsonPath("$.data[1].number").value(2))
                .andExpect(jsonPath("$.data[1].type").value("PODIUM"))
                .andExpect(jsonPath("$.data[5].number").value(6))
                .andExpect(jsonPath("$.data[5].type").value("RESIDENTIAL"))
                .andExpect(jsonPath("$.data[29].number").value(30))
                .andExpect(jsonPath("$.data[29].type").value("PENTHOUSE"));
    }

    @Test
    void createApartmentValidatesFloorTypeAreaUnknownFieldDuplicateAndLogsAudit() throws Exception {
        Floor podiumFloor = fx.floorByNumber(2);
        Floor kiotFloor = fx.floorByNumber(1);
        Floor resFloor = fx.floorByNumber(6);

        mockMvc.perform(bearer(post("/api/admin/apartments"), adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "floorId", podiumFloor.getId(), "code", CODE_PREFIX + "POD1",
                                "area", 65.00, "type", "STANDARD", "status", "VACANT"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE"));

        mockMvc.perform(bearer(post("/api/admin/apartments"), adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "floorId", kiotFloor.getId(), "code", CODE_PREFIX + "MIS1",
                                "area", 65.00, "type", "STANDARD", "status", "VACANT"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE"));

        mockMvc.perform(bearer(post("/api/admin/apartments"), adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "floorId", resFloor.getId(), "code", CODE_PREFIX + "ZERO",
                                "area", 0, "type", "STANDARD", "status", "VACANT"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));

        mockMvc.perform(bearer(post("/api/admin/apartments"), adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "floorId", resFloor.getId(), "code", CODE_PREFIX + "EXTRA",
                                "area", 65.00, "type", "STANDARD", "status", "VACANT", "extraField", true))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BAD_REQUEST"));

        String createdCode = CODE_PREFIX + "C01";
        MvcResult createResult = mockMvc.perform(bearer(post("/api/admin/apartments"), adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "floorId", resFloor.getId(), "code", createdCode,
                                "area", 82.50, "type", "STANDARD", "status", "VACANT"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.code").value(createdCode))
                .andExpect(jsonPath("$.data.floorNumber").value(6))
                .andExpect(jsonPath("$.data.area").value(82.50))
                .andExpect(jsonPath("$.data.deleted").value(false))
                .andExpect(jsonPath("$.data.activeHouseholdId").value(nullValue()))
                .andReturn();

        Long createdId = objectMapper.readTree(createResult.getResponse().getContentAsString())
                .path("data").path("id").asLong();
        assertAuditActionExists(ApartmentService.ACTION_CREATE, createdId);

        mockMvc.perform(bearer(post("/api/admin/apartments"), adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "floorId", resFloor.getId(), "code", createdCode.toLowerCase(),
                                "area", 82.50, "type", "STANDARD", "status", "VACANT"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CONFLICT"));
    }

    @Test
    void listFilterSortGetAndSoftDeleteVisibilityWorkAsSpecified() throws Exception {
        Apartment apt1 = fx.createApartment(6, "L01", ApartmentType.STANDARD, ApartmentStatus.OCCUPIED);
        Apartment apt2 = fx.createApartment(7, "L02", ApartmentType.STANDARD, ApartmentStatus.VACANT);
        Household activeH = fx.createActiveHousehold(apt1, "L01", LocalDate.of(2026, 1, 1));

        mockMvc.perform(bearer(get("/api/admin/apartments"), adminToken)
                        .param("keyword", CODE_PREFIX + "L0")
                        .param("sort", "floorNumber,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(2)))
                .andExpect(jsonPath("$.data.items[0].id").value(apt1.getId()))
                .andExpect(jsonPath("$.data.items[0].activeHouseholdId").value(activeH.getId()))
                .andExpect(jsonPath("$.data.items[0].activeHouseholdCode").value(activeH.getCode()))
                .andExpect(jsonPath("$.data.items[1].id").value(apt2.getId()))
                .andExpect(jsonPath("$.data.items[1].activeHouseholdId").value(nullValue()));

        mockMvc.perform(bearer(get("/api/admin/apartments"), adminToken)
                        .param("sort", "unknownField,asc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE"));

        mockMvc.perform(bearer(delete("/api/admin/apartments/" + apt2.getId()), adminToken))
                .andExpect(status().isOk());
        assertAuditActionExists(ApartmentService.ACTION_DELETE, apt2.getId());

        mockMvc.perform(bearer(get("/api/admin/apartments"), adminToken)
                        .param("keyword", apt2.getCode()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(0)));

        mockMvc.perform(bearer(get("/api/admin/apartments"), adminToken)
                        .param("keyword", apt2.getCode())
                        .param("includeDeleted", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].deleted").value(true));

        mockMvc.perform(bearer(get("/api/admin/apartments/" + apt2.getId()), adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.deleted").value(true));

        mockMvc.perform(bearer(post("/api/admin/apartments"), adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "floorId", apt2.getFloor().getId(), "code", apt2.getCode(),
                                "area", 70.00, "type", "STANDARD", "status", "VACANT"))))
                .andExpect(status().isConflict());
    }

    @Test
    void updateDeleteAndRestoreEnforceActiveHouseholdAndDeletedGuards() throws Exception {
        Apartment occupiedApt = fx.createApartment(6, "G01", ApartmentType.STANDARD, ApartmentStatus.OCCUPIED);
        fx.createActiveHousehold(occupiedApt, "G01", LocalDate.of(2026, 2, 1));
        Apartment vacantApt = fx.createApartment(6, "G02", ApartmentType.STANDARD, ApartmentStatus.VACANT);

        mockMvc.perform(bearer(put("/api/admin/apartments/" + occupiedApt.getId()), adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "area", 80.00, "type", "STANDARD", "status", "VACANT"))))
                .andExpect(status().isConflict());

        mockMvc.perform(bearer(put("/api/admin/apartments/" + occupiedApt.getId()), adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "area", 91.25, "type", "STANDARD", "status", "OCCUPIED"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.area").value(91.25));
        assertAuditActionExists(ApartmentService.ACTION_UPDATE, occupiedApt.getId());

        mockMvc.perform(bearer(delete("/api/admin/apartments/" + occupiedApt.getId()), adminToken))
                .andExpect(status().isConflict());

        mockMvc.perform(bearer(put("/api/admin/apartments/" + occupiedApt.getId() + "/restore"), adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE"));

        mockMvc.perform(bearer(delete("/api/admin/apartments/" + vacantApt.getId()), adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(bearer(put("/api/admin/apartments/" + vacantApt.getId() + "/restore"), adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.deleted").value(false));
        assertAuditActionExists(ApartmentService.ACTION_RESTORE, vacantApt.getId());
    }

    private void assertAuditActionExists(String action, Long entityId) {
        List<AuditLog> matched = auditLogRepository.findAll().stream()
                .filter(log -> ApartmentService.ENTITY_TYPE_APARTMENT.equals(log.getEntityType())
                        && action.equals(log.getAction())
                        && entityId.equals(log.getEntityId()))
                .toList();
        assertThat(matched).isNotEmpty();
    }
}
