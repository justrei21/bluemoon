package vn.bluemoon.household;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.apartment.repository.ApartmentRepository;
import vn.bluemoon.apartment.repository.FloorRepository;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;
import vn.bluemoon.household.repository.HouseholdRepository;
import vn.bluemoon.resident.entity.Gender;
import vn.bluemoon.resident.entity.ResidenceType;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.resident.entity.ResidentStatus;
import vn.bluemoon.resident.entity.TemporaryAbsence;
import vn.bluemoon.resident.entity.TemporaryResidence;
import vn.bluemoon.resident.entity.TemporaryStayStatus;
import vn.bluemoon.resident.repository.ResidentRepository;
import vn.bluemoon.resident.repository.TemporaryAbsenceRepository;
import vn.bluemoon.resident.repository.TemporaryResidenceRepository;
import vn.bluemoon.security.JwtService;
import vn.bluemoon.support.AbstractIntegrationTest;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.repository.UserRepository;
import vn.bluemoon.vehicle.entity.Vehicle;
import vn.bluemoon.vehicle.entity.VehicleStatus;
import vn.bluemoon.vehicle.entity.VehicleType;
import vn.bluemoon.vehicle.repository.VehicleRepository;

/**
 * P2-G1: verifies all 4 Portal Residence read-only APIs and anti-IDOR isolation across households.
 */
@AutoConfigureMockMvc
class PortalResidenceIT extends AbstractIntegrationTest {

    private static final String USER_PREFIX = "TST-p2g1-pr-";
    private static final String CODE_PREFIX = "TST-G1P-";
    private static final List<String> ENDPOINTS = List.of(
            "/api/portal/apartment",
            "/api/portal/residents",
            "/api/portal/vehicles",
            "/api/portal/temporary-stays");

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private FloorRepository floorRepository;
    @Autowired private ApartmentRepository apartmentRepository;
    @Autowired private HouseholdRepository householdRepository;
    @Autowired private ResidentRepository residentRepository;
    @Autowired private TemporaryResidenceRepository tempResRepository;
    @Autowired private TemporaryAbsenceRepository tempAbsRepository;
    @Autowired private VehicleRepository vehicleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    @BeforeEach
    void setUp() {
        cleanup();
    }

    @AfterEach
    void tearDown() {
        cleanup();
    }

    @Test
    void enforcesAuthRoleAndActiveResidentHouseholdLink() throws Exception {
        String adminToken = token(createUser("admin", UserRole.ADMIN, null));
        String unlinkedToken = token(createUser("unlinked", UserRole.USER, null));

        Household activeH = createHousehold("A1", HouseholdStatus.ACTIVE);
        Resident movedOut = createResident(activeH, "MovedOut", ResidenceType.PERMANENT, ResidentStatus.MOVED_OUT, false);
        String movedOutToken = token(createUser("movedout", UserRole.USER, movedOut));

        Household endedH = createHousehold("E1", HouseholdStatus.ENDED);
        Resident inEnded = createResident(endedH, "InEnded", ResidenceType.PERMANENT, ResidentStatus.ACTIVE, false);
        String endedToken = token(createUser("ended", UserRole.USER, inEnded));

        for (String endpoint : ENDPOINTS) {
            mockMvc.perform(get(endpoint)).andExpect(status().isUnauthorized());
            mockMvc.perform(get(endpoint).header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get(endpoint).header(HttpHeaders.AUTHORIZATION, "Bearer " + unlinkedToken))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get(endpoint).header(HttpHeaders.AUTHORIZATION, "Bearer " + movedOutToken))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get(endpoint).header(HttpHeaders.AUTHORIZATION, "Bearer " + endedToken))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void returnsOnlyCallerHouseholdDataWithZeroCrossHouseholdLeak() throws Exception {
        Household hhA = createHousehold("HA", HouseholdStatus.ACTIVE);
        Resident headA = createResident(hhA, "HeadA", ResidenceType.PERMANENT, ResidentStatus.ACTIVE, false);
        hhA.setHeadResident(headA);
        householdRepository.saveAndFlush(hhA);
        Resident tempGuestA = createResident(hhA, "GuestA", ResidenceType.TEMPORARY, ResidentStatus.ACTIVE, false);
        createResident(hhA, "DeletedA", ResidenceType.PERMANENT, ResidentStatus.ACTIVE, true);
        createVehicle(hhA, "29P2-001", false);
        createVehicle(hhA, "29P2-DEL", true);
        createTempResidence(hhA, tempGuestA, "Ha Nam A");
        createTempAbsence(headA, "Da Nang A");

        Household hhB = createHousehold("HB", HouseholdStatus.ACTIVE);
        Resident headB = createResident(hhB, "HeadB", ResidenceType.PERMANENT, ResidentStatus.ACTIVE, false);
        createVehicle(hhB, "30P2-999", false);
        createTempResidence(hhB, headB, "Hai Phong B");
        createTempAbsence(headB, "Hue B");

        String userAToken = token(createUser("usera", UserRole.USER, headA));

        mockMvc.perform(get("/api/portal/apartment").header(HttpHeaders.AUTHORIZATION, "Bearer " + userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.apartmentId").value(hhA.getApartment().getId()))
                .andExpect(jsonPath("$.data.apartmentCode").value(hhA.getApartment().getCode()))
                .andExpect(jsonPath("$.data.floorNumber").value(6))
                .andExpect(jsonPath("$.data.householdId").value(hhA.getId()))
                .andExpect(jsonPath("$.data.householdCode").value(hhA.getCode()))
                .andExpect(jsonPath("$.data.headResidentName").value(headA.getFullName()));

        mockMvc.perform(get("/api/portal/residents").header(HttpHeaders.AUTHORIZATION, "Bearer " + userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(2)))
                .andExpect(jsonPath("$.data[*].fullName",
                        containsInAnyOrder(headA.getFullName(), tempGuestA.getFullName())));

        mockMvc.perform(get("/api/portal/vehicles").header(HttpHeaders.AUTHORIZATION, "Bearer " + userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].plate").value("29P2-001"));

        mockMvc.perform(get("/api/portal/temporary-stays").header(HttpHeaders.AUTHORIZATION, "Bearer " + userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.temporaryResidences", hasSize(1)))
                .andExpect(jsonPath("$.data.temporaryResidences[0].permanentAddress").value("Ha Nam A"))
                .andExpect(jsonPath("$.data.temporaryAbsences", hasSize(1)))
                .andExpect(jsonPath("$.data.temporaryAbsences[0].destination").value("Da Nang A"));
    }

    private Household createHousehold(String tag, HouseholdStatus status) {
        String s = tag + "-" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
        Apartment apt = new Apartment();
        apt.setFloor(floorRepository.findByNumber(6).orElseThrow());
        apt.setCode(CODE_PREFIX + s);
        apt.setArea(new BigDecimal("75.00"));
        apt.setType(ApartmentType.STANDARD);
        apt.setStatus(status == HouseholdStatus.ACTIVE ? ApartmentStatus.OCCUPIED : ApartmentStatus.VACANT);
        apt = apartmentRepository.saveAndFlush(apt);

        Household hh = new Household();
        hh.setApartment(apt);
        hh.setCode(CODE_PREFIX + "H-" + s);
        hh.setStatus(status);
        hh.setStartDate(LocalDate.of(2026, 1, 1));
        hh.setEndDate(status == HouseholdStatus.ENDED ? LocalDate.of(2026, 2, 1) : null);
        return householdRepository.saveAndFlush(hh);
    }

    private Resident createResident(
            Household hh, String name, ResidenceType type, ResidentStatus status, boolean deleted) {
        Resident r = new Resident();
        r.setHousehold(hh);
        r.setFullName(CODE_PREFIX + name);
        r.setDateOfBirth(LocalDate.of(1992, 3, 15));
        r.setGender(Gender.MALE);
        r.setPhone("0901234567");
        r.setRelationshipToHead("Thanh vien");
        r.setResidenceType(type);
        r.setStatus(status);
        r.setDeleted(deleted);
        return residentRepository.saveAndFlush(r);
    }

    private void createVehicle(Household hh, String plate, boolean deleted) {
        Vehicle v = new Vehicle();
        v.setHousehold(hh);
        v.setPlate(plate);
        v.setType(VehicleType.MOTORBIKE);
        v.setRegisteredFrom(LocalDate.of(2026, 2, 1));
        v.setStatus(VehicleStatus.ACTIVE);
        v.setDeleted(deleted);
        vehicleRepository.saveAndFlush(v);
    }

    private void createTempResidence(Household hh, Resident r, String permanentAddress) {
        TemporaryResidence tr = new TemporaryResidence();
        tr.setHousehold(hh);
        tr.setResident(r);
        tr.setFromDate(LocalDate.of(2026, 3, 1));
        tr.setToDate(LocalDate.of(2026, 6, 1));
        tr.setPermanentAddress(permanentAddress);
        tr.setReason("Cong tac");
        tr.setStatus(TemporaryStayStatus.ACTIVE);
        tempResRepository.saveAndFlush(tr);
    }

    private void createTempAbsence(Resident r, String destination) {
        TemporaryAbsence ta = new TemporaryAbsence();
        ta.setResident(r);
        ta.setFromDate(LocalDate.of(2026, 4, 1));
        ta.setToDate(LocalDate.of(2026, 4, 20));
        ta.setDestination(destination);
        ta.setReason("Du lich");
        ta.setStatus(TemporaryStayStatus.ACTIVE);
        tempAbsRepository.saveAndFlush(ta);
    }

    private User createUser(String suffix, UserRole role, Resident resident) {
        String username = USER_PREFIX + suffix;
        User u = new User();
        u.setUsername(username);
        u.setPasswordHash(passwordEncoder.encode("TestPassword123!"));
        u.setFullName("Portal Res " + suffix);
        u.setEmail(username.toLowerCase() + "@example.com");
        u.setPhone("0900000210");
        u.setRole(role);
        u.setStatus(UserStatus.ACTIVE);
        u.setTokenVersion(0);
        u.setResident(resident);
        return userRepository.saveAndFlush(u);
    }

    private String token(User user) {
        return jwtService.generateToken(user.getId(), user.getRole(), 0);
    }

    private void cleanup() {
        jdbc.update("DELETE FROM users WHERE username LIKE ?", USER_PREFIX + "%");
        jdbc.update("DELETE FROM temporary_residences WHERE household_id IN "
                + "(SELECT id FROM households WHERE code LIKE ?)", CODE_PREFIX + "%");
        jdbc.update("DELETE FROM temporary_absences WHERE resident_id IN "
                + "(SELECT id FROM residents WHERE full_name LIKE ?)", CODE_PREFIX + "%");
        jdbc.update("DELETE FROM vehicles WHERE household_id IN "
                + "(SELECT id FROM households WHERE code LIKE ?)", CODE_PREFIX + "%");
        jdbc.update("UPDATE households SET head_resident_id = NULL WHERE code LIKE ?", CODE_PREFIX + "%");
        jdbc.update("DELETE FROM residents WHERE full_name LIKE ?", CODE_PREFIX + "%");
        jdbc.update("DELETE FROM households WHERE code LIKE ?", CODE_PREFIX + "%");
        jdbc.update("DELETE FROM apartments WHERE code LIKE ?", CODE_PREFIX + "%");
    }
}
