package vn.bluemoon.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static vn.bluemoon.vehicle.VehicleTestFixture.PLATE_PREFIX;
import static vn.bluemoon.vehicle.VehicleTestFixture.bearer;
import static vn.bluemoon.vehicle.VehicleTestFixture.jsonBearer;
import static vn.bluemoon.vehicle.VehicleTestFixture.remoteIp;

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
import vn.bluemoon.apartment.repository.ApartmentRepository;
import vn.bluemoon.apartment.repository.FloorRepository;
import vn.bluemoon.audit.repository.AuditLogRepository;
import vn.bluemoon.common.exception.ConflictException;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;
import vn.bluemoon.household.repository.HouseholdRepository;
import vn.bluemoon.security.JwtService;
import vn.bluemoon.support.AbstractIntegrationTest;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.repository.UserRepository;
import vn.bluemoon.vehicle.dto.CreateVehicleRequest;
import vn.bluemoon.vehicle.entity.Vehicle;
import vn.bluemoon.vehicle.entity.VehicleStatus;
import vn.bluemoon.vehicle.entity.VehicleType;
import vn.bluemoon.vehicle.repository.VehicleRepository;
import vn.bluemoon.vehicle.service.VehicleService;

@AutoConfigureMockMvc
class VehicleManagementIT extends AbstractIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PlatformTransactionManager txManager;
    @Autowired private VehicleService vehicleService;
    @Autowired private UserRepository userRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private FloorRepository floorRepository;
    @Autowired private ApartmentRepository apartmentRepository;
    @Autowired private HouseholdRepository householdRepository;
    @Autowired private VehicleRepository vehicleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    private VehicleTestFixture fx;
    private User adminUser;
    private String adminToken;
    private String residentToken;

    @BeforeEach
    void setUp() {
        this.fx = new VehicleTestFixture(
                txManager, userRepository, auditLogRepository, floorRepository,
                apartmentRepository, householdRepository, vehicleRepository, passwordEncoder);
        fx.cleanupAll();
        this.adminUser = fx.createUser("admin", UserRole.ADMIN, UserStatus.ACTIVE);
        User resident = fx.createUser("user", UserRole.USER, UserStatus.ACTIVE);
        this.adminToken = jwtService.generateToken(adminUser.getId(), adminUser.getRole(), adminUser.getTokenVersion());
        this.residentToken = jwtService.generateToken(resident.getId(), resident.getRole(), resident.getTokenVersion());
    }

    @AfterEach
    void tearDown() {
        fx.cleanupAll();
    }

    @Test
    void securityRejectsAnonymousAndResidentUser() throws Exception {
        mockMvc.perform(get("/api/admin/vehicles").with(remoteIp("198.51.100.80")))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(bearer(get("/api/admin/vehicles"), residentToken).with(remoteIp("198.51.100.81")))
                .andExpect(status().isForbidden());

        mockMvc.perform(jsonBearer(post("/api/admin/vehicles"), residentToken,
                        toJson(Map.of("householdId", 1, "plate", PLATE_PREFIX + "SEC", "type", "CAR", "registeredFrom", "2026-12-01")))
                        .with(remoteIp("198.51.100.81")))
                .andExpect(status().isForbidden());
    }

    @Test
    void registerNormalizesPlateValidatesRulesAndBlocksDuplicateActive() throws Exception {
        Household h1 = fx.createHousehold(6, "R01", HouseholdStatus.ACTIVE, LocalDate.of(2026, 3, 1), null);
        Household h2 = fx.createHousehold(6, "R02", HouseholdStatus.ACTIVE, LocalDate.of(2026, 3, 1), null);
        Household endedH = fx.createHousehold(6, "R03", HouseholdStatus.ENDED, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 1));

        mockMvc.perform(jsonBearer(post("/api/admin/vehicles"), adminToken,
                        toJson(Map.of("householdId", h1.getId(), "plate", PLATE_PREFIX + "001", "type", "MOTORBIKE",
                                "registeredFrom", "2026-03-05", "extraField", true))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BAD_REQUEST"));

        mockMvc.perform(jsonBearer(post("/api/admin/vehicles"), adminToken,
                        toJson(Map.of("householdId", h1.getId(), "plate", "   ", "type", "MOTORBIKE", "registeredFrom", "2026-03-05"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));

        mockMvc.perform(jsonBearer(post("/api/admin/vehicles"), adminToken,
                        toJson(Map.of("householdId", h1.getId(), "plate", "  a  ", "type", "MOTORBIKE", "registeredFrom", "2026-03-05"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE"));

        mockMvc.perform(jsonBearer(post("/api/admin/vehicles"), adminToken,
                        toJson(Map.of("householdId", 999999999L, "plate", PLATE_PREFIX + "404", "type", "CAR", "registeredFrom", "2026-03-05"))))
                .andExpect(status().isNotFound());

        mockMvc.perform(jsonBearer(post("/api/admin/vehicles"), adminToken,
                        toJson(Map.of("householdId", endedH.getId(), "plate", PLATE_PREFIX + "END", "type", "CAR", "registeredFrom", "2026-01-10"))))
                .andExpect(status().isConflict());

        mockMvc.perform(jsonBearer(post("/api/admin/vehicles"), adminToken,
                        toJson(Map.of("householdId", h1.getId(), "plate", PLATE_PREFIX + "EARLY", "type", "CAR", "registeredFrom", "2026-02-28"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE"));

        MvcResult created = mockMvc.perform(jsonBearer(post("/api/admin/vehicles"), adminToken,
                        toJson(Map.of("householdId", h1.getId(), "plate", "  tst 29-001  ", "type", "MOTORBIKE", "registeredFrom", "2026-03-05"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.plate").value("TST29-001"))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.registeredTo").value(nullValue()))
                .andExpect(jsonPath("$.data.householdCode").value(h1.getCode()))
                .andExpect(jsonPath("$.data.apartmentCode").value(h1.getApartment().getCode()))
                .andReturn();

        Long vehicleId = objectMapper.readTree(created.getResponse().getContentAsString()).path("data").path("id").asLong();
        assertAuditActionExists(VehicleService.ACTION_REGISTER, vehicleId);

        mockMvc.perform(jsonBearer(post("/api/admin/vehicles"), adminToken,
                        toJson(Map.of("householdId", h1.getId(), "plate", "tst29-001", "type", "MOTORBIKE", "registeredFrom", "2026-03-06"))))
                .andExpect(status().isConflict());

        mockMvc.perform(jsonBearer(post("/api/admin/vehicles"), adminToken,
                        toJson(Map.of("householdId", h2.getId(), "plate", " TST 29-001 ", "type", "CAR", "registeredFrom", "2026-03-06"))))
                .andExpect(status().isConflict());
    }

    @Test
    void concurrentRegisterSamePlateAcrossTwoHouseholdsAllowsExactlyOne() throws Exception {
        Household h1 = fx.createHousehold(7, "C01", HouseholdStatus.ACTIVE, LocalDate.of(2026, 4, 1), null);
        Household h2 = fx.createHousehold(7, "C02", HouseholdStatus.ACTIVE, LocalDate.of(2026, 4, 1), null);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Object> f1 = pool.submit(() -> runRegisterRace(ready, start, h1.getId(), "  tst 29-099  "));
            Future<Object> f2 = pool.submit(() -> runRegisterRace(ready, start, h2.getId(), "TST29-099"));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            List<Object> outcomes = List.of(f1.get(15, TimeUnit.SECONDS), f2.get(15, TimeUnit.SECONDS));
            assertThat(outcomes.stream().filter("OK"::equals).count()).isEqualTo(1);
            assertThat(outcomes.stream().filter(ConflictException.class::isInstance).count()).isEqualTo(1);

            long activeCount = vehicleRepository.findAll().stream()
                    .filter(v -> "TST29-099".equals(v.getPlate()) && v.getStatus() == VehicleStatus.ACTIVE && !v.isDeleted())
                    .count();
            assertThat(activeCount).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void listFilterSortGetCancelAndReRegisterLifecycleWorksIncludingEndedHousehold() throws Exception {
        Household h1 = fx.createHousehold(8, "L01", HouseholdStatus.ACTIVE, LocalDate.of(2026, 5, 1), null);
        Household h2 = fx.createHousehold(8, "L02", HouseholdStatus.ACTIVE, LocalDate.of(2026, 5, 1), null);
        Household endedH = fx.createHousehold(8, "L03", HouseholdStatus.ENDED, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 4, 30));
        Vehicle endedHhVehicle = fx.createVehicle(endedH, PLATE_PREFIX + "END1", VehicleType.MOTORBIKE, LocalDate.of(2026, 2, 1));

        MvcResult reg1 = mockMvc.perform(jsonBearer(post("/api/admin/vehicles"), adminToken,
                        toJson(Map.of("householdId", h1.getId(), "plate", PLATE_PREFIX + "010", "type", "MOTORBIKE", "registeredFrom", "2026-05-10"))))
                .andExpect(status().isCreated())
                .andReturn();
        Long v1Id = objectMapper.readTree(reg1.getResponse().getContentAsString()).path("data").path("id").asLong();

        mockMvc.perform(jsonBearer(post("/api/admin/vehicles"), adminToken,
                        toJson(Map.of("householdId", h2.getId(), "plate", PLATE_PREFIX + "020", "type", "CAR", "registeredFrom", "2026-05-11"))))
                .andExpect(status().isCreated());

        mockMvc.perform(bearer(get("/api/admin/vehicles"), adminToken)
                        .param("householdId", String.valueOf(h1.getId()))
                        .param("apartmentCode", "b203-l01")
                        .param("type", "MOTORBIKE")
                        .param("status", "ACTIVE")
                        .param("plate", " tst 29-010 ")
                        .param("sort", "apartmentCode,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].id").value(v1Id));

        mockMvc.perform(bearer(get("/api/admin/vehicles"), adminToken).param("sort", "householdCode,asc"))
                .andExpect(status().isOk());
        mockMvc.perform(bearer(get("/api/admin/vehicles"), adminToken).param("sort", "invalidField,asc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE"));

        mockMvc.perform(bearer(get("/api/admin/vehicles/" + v1Id), adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.plate").value("TST29-010"))
                .andExpect(jsonPath("$.data.deleted").value(false))
                .andExpect(jsonPath("$.data.createdAt", notNullValue()))
                .andExpect(jsonPath("$.data.updatedAt", notNullValue()));
        mockMvc.perform(bearer(get("/api/admin/vehicles/999999999"), adminToken)).andExpect(status().isNotFound());

        mockMvc.perform(jsonBearer(put("/api/admin/vehicles/" + v1Id + "/cancel"), adminToken,
                        toJson(Map.of("registeredTo", "2026-05-09"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE"));

        mockMvc.perform(jsonBearer(put("/api/admin/vehicles/" + v1Id + "/cancel"), adminToken,
                        toJson(Map.of("registeredTo", "2026-05-20"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"))
                .andExpect(jsonPath("$.data.registeredTo").value("2026-05-20"));
        assertAuditActionExists(VehicleService.ACTION_CANCEL, v1Id);

        mockMvc.perform(jsonBearer(put("/api/admin/vehicles/" + v1Id + "/cancel"), adminToken,
                        toJson(Map.of("registeredTo", "2026-05-21"))))
                .andExpect(status().isConflict());

        mockMvc.perform(jsonBearer(post("/api/admin/vehicles"), adminToken,
                        toJson(Map.of("householdId", h2.getId(), "plate", "tst29-010", "type", "MOTORBIKE", "registeredFrom", "2026-05-21"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));
        assertThat(vehicleRepository.findById(v1Id).orElseThrow().getStatus()).isEqualTo(VehicleStatus.CANCELLED);

        mockMvc.perform(jsonBearer(put("/api/admin/vehicles/" + endedHhVehicle.getId() + "/cancel"), adminToken,
                        toJson(Map.of("registeredTo", "2026-04-30"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
    }

    private Object runRegisterRace(CountDownLatch ready, CountDownLatch start, Long householdId, String plate) {
        try {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            vehicleService.registerVehicle(
                    adminUser.getId(),
                    new CreateVehicleRequest(householdId, plate, VehicleType.CAR, LocalDate.of(2026, 4, 15)));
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
                log -> VehicleService.ENTITY_TYPE_VEHICLE.equals(log.getEntityType())
                        && action.equals(log.getAction())
                        && entityId.equals(log.getEntityId()));
    }
}
