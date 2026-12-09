package vn.bluemoon.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.apartment.entity.Floor;
import vn.bluemoon.apartment.repository.ApartmentRepository;
import vn.bluemoon.apartment.repository.FloorRepository;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;
import vn.bluemoon.household.repository.HouseholdRepository;
import vn.bluemoon.resident.entity.Gender;
import vn.bluemoon.resident.entity.ResidenceType;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.resident.entity.ResidentStatus;
import vn.bluemoon.resident.repository.ResidentRepository;
import vn.bluemoon.security.JwtService;
import vn.bluemoon.support.AbstractIntegrationTest;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.repository.UserRepository;

@AutoConfigureMockMvc
class RegistrationSecurityIT extends AbstractIntegrationTest {

    private static final String USER_PREFIX = "TST-reg-";
    private static final String GRAPH_PREFIX = "TST-REG-";
    private static final String RAW_PASSWORD = "Secret123!";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private FloorRepository floorRepository;
    @Autowired private ApartmentRepository apartmentRepository;
    @Autowired private HouseholdRepository householdRepository;
    @Autowired private ResidentRepository residentRepository;

    @BeforeEach
    void setUp() {
        cleanupTestData();
    }

    @AfterEach
    void tearDown() {
        cleanupTestData();
    }

    @Test
    void register_validRequest_createsPendingUserWithBcryptHashAndReturns201() throws Exception {
        postRegister("198.51.100.40", Map.of(
                        "username", "  " + USER_PREFIX + "valid  ",
                        "password", RAW_PASSWORD,
                        "fullName", "  Nguyen Van An  ",
                        "email", "  tst-reg-valid@example.com  ",
                        "phone", "  0912345678  "))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.username").value(USER_PREFIX + "valid"))
                .andExpect(jsonPath("$.data.fullName").value("Nguyen Van An"))
                .andExpect(jsonPath("$.data.email").value("tst-reg-valid@example.com"))
                .andExpect(jsonPath("$.data.phone").value("0912345678"))
                .andExpect(jsonPath("$.data.role").value("USER"))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist());

        User saved = userRepository.findByUsername(USER_PREFIX + "valid").orElseThrow();
        assertThat(saved.getRole()).isEqualTo(UserRole.USER);
        assertThat(saved.getStatus()).isEqualTo(UserStatus.PENDING);
        assertThat(saved.getTokenVersion()).isZero();
        assertThat(saved.getResident()).isNull();
        assertThat(saved.getPasswordHash()).isNotEqualTo(RAW_PASSWORD);
        assertThat(passwordEncoder.matches(RAW_PASSWORD, saved.getPasswordHash())).isTrue();
    }

    @Test
    void register_withRoleAdminOrStatusActiveField_returns400BadRequestAndPersistsNothing() throws Exception {
        Map<String, Object> roleSpoof = registerBody(USER_PREFIX + "spoof-role", "tst-reg-spoof-role@example.com");
        roleSpoof.put("role", "ADMIN");
        postRegister("198.51.100.41", roleSpoof)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("BAD_REQUEST"));

        Map<String, Object> statusSpoof = registerBody(USER_PREFIX + "spoof-status", "tst-reg-spoof-status@example.com");
        statusSpoof.put("status", "ACTIVE");
        postRegister("198.51.100.41", statusSpoof)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("BAD_REQUEST"));

        assertThat(userRepository.existsByUsername(USER_PREFIX + "spoof-role")).isFalse();
        assertThat(userRepository.existsByUsername(USER_PREFIX + "spoof-status")).isFalse();
    }

    @Test
    void register_invalidFieldsOrTrimmedShortValues_returns400ValidationErrorAndPersistsNothing() throws Exception {
        postRegister("198.51.100.42", Map.of(
                        "username", "   ", "password", "short",
                        "fullName", "Invalid User", "email", "not-an-email", "phone", "0912345678"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.fields.username").isNotEmpty())
                .andExpect(jsonPath("$.error.fields.password").isNotEmpty())
                .andExpect(jsonPath("$.error.fields.email").isNotEmpty());

        postRegister("198.51.100.42", Map.of(
                        "username", "  ab  ", "password", RAW_PASSWORD,
                        "fullName", "Padded Short", "email", "tst-reg-padded@example.com", "phone", "  0912  "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.fields.username").isNotEmpty())
                .andExpect(jsonPath("$.error.fields.phone").isNotEmpty());

        assertThat(userRepository.existsByEmail("tst-reg-padded@example.com")).isFalse();
    }

    @Test
    void register_duplicateUsernameOrEmail_returns409Conflict() throws Exception {
        createUser(USER_PREFIX + "dup", "tst-reg-dup@example.com", UserStatus.ACTIVE, null);

        postRegister("198.51.100.43", registerBody(USER_PREFIX + "DUP", "tst-reg-unique@example.com"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CONFLICT"));

        postRegister("198.51.100.43", registerBody(USER_PREFIX + "unique", "TST-REG-DUP@EXAMPLE.COM"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CONFLICT"));
    }

    @Test
    void login_pendingLockedOrRejectedUser_returns401Unauthorized() throws Exception {
        createUser(USER_PREFIX + "pending", "tst-reg-pending@example.com", UserStatus.PENDING, null);
        createUser(USER_PREFIX + "locked", "tst-reg-locked@example.com", UserStatus.LOCKED, null);
        createUser(USER_PREFIX + "rejected", "tst-reg-rejected@example.com", UserStatus.REJECTED, null);

        for (String suffix : List.of("pending", "locked", "rejected")) {
            mockMvc.perform(post("/api/auth/login")
                            .with(remoteIp("198.51.100.44"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "username", USER_PREFIX + suffix, "password", RAW_PASSWORD))))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
        }
    }

    @Test
    void profile_getAndUpdateOwnProfile_usesPrincipalAndRejectsMassAssignment() throws Exception {
        User unlinked = createUser(USER_PREFIX + "unlinked", "tst-reg-unlinked@example.com", UserStatus.ACTIVE, null);
        String unlinkedToken = jwtService.generateToken(unlinked.getId(), UserRole.USER, 0);

        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + unlinkedToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value(USER_PREFIX + "unlinked"))
                .andExpect(jsonPath("$.data.residentId").value(nullValue()))
                .andExpect(jsonPath("$.data.householdId").value(nullValue()))
                .andExpect(jsonPath("$.data.apartmentCode").value(nullValue()));

        Resident resident = createLinkedResidentGraph();
        User linked = createUser(USER_PREFIX + "linked", "tst-reg-linked@example.com", UserStatus.ACTIVE, resident);
        String linkedToken = jwtService.generateToken(linked.getId(), UserRole.USER, 0);

        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + linkedToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.residentId").value(resident.getId()))
                .andExpect(jsonPath("$.data.householdId").value(resident.getHousehold().getId()))
                .andExpect(jsonPath("$.data.apartmentCode").value(GRAPH_PREFIX + "A1"));

        putMe(linkedToken, Map.of(
                        "fullName", "  Updated Resident Name  ",
                        "email", "TST-REG-LINKED@EXAMPLE.COM",
                        "phone", "0988777666"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullName").value("Updated Resident Name"))
                .andExpect(jsonPath("$.data.phone").value("0988777666"))
                .andExpect(jsonPath("$.data.apartmentCode").value(GRAPH_PREFIX + "A1"));

        putMe(linkedToken, Map.of(
                        "fullName", "Conflict Email", "email", "tst-reg-unlinked@example.com", "phone", "0988777666"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CONFLICT"));

        putMe(linkedToken, Map.of(
                        "fullName", "Spoof", "email", "tst-reg-linked@example.com", "phone", "0988777666",
                        "role", "ADMIN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BAD_REQUEST"));

        putMe(linkedToken, Map.of(
                        "fullName", "Short Phone", "email", "tst-reg-linked@example.com", "phone", "  0912  "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.fields.phone").isNotEmpty());
    }

    private ResultActions postRegister(String ip, Map<String, ?> body) throws Exception {
        return mockMvc.perform(post("/api/auth/register")
                .with(remoteIp(ip))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }

    private ResultActions putMe(String token, Map<String, ?> body) throws Exception {
        return mockMvc.perform(put("/api/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }

    private static Map<String, Object> registerBody(String username, String email) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("username", username);
        body.put("password", RAW_PASSWORD);
        body.put("fullName", "Test Resident");
        body.put("email", email);
        body.put("phone", "0912345678");
        return body;
    }

    private Resident createLinkedResidentGraph() {
        Floor floor = floorRepository.findByNumber(6).orElseThrow();
        Apartment apartment = new Apartment();
        apartment.setFloor(floor);
        apartment.setCode(GRAPH_PREFIX + "A1");
        apartment.setArea(new BigDecimal("75.00"));
        apartment.setType(ApartmentType.STANDARD);
        apartment.setStatus(ApartmentStatus.OCCUPIED);
        apartment = apartmentRepository.saveAndFlush(apartment);

        Household household = new Household();
        household.setApartment(apartment);
        household.setCode(GRAPH_PREFIX + "H1");
        household.setStatus(HouseholdStatus.ACTIVE);
        household.setStartDate(LocalDate.of(2026, 1, 1));
        household = householdRepository.saveAndFlush(household);

        Resident resident = new Resident();
        resident.setHousehold(household);
        resident.setFullName(GRAPH_PREFIX + "Resident");
        resident.setDateOfBirth(LocalDate.of(1995, 5, 15));
        resident.setGender(Gender.MALE);
        resident.setPhone("0912345678");
        resident.setRelationshipToHead("HEAD");
        resident.setResidenceType(ResidenceType.PERMANENT);
        resident.setStatus(ResidentStatus.ACTIVE);
        return residentRepository.saveAndFlush(resident);
    }

    private User createUser(String username, String email, UserStatus status, Resident resident) {
        User user = new User();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(RAW_PASSWORD));
        user.setFullName("Test User " + username);
        user.setEmail(email);
        user.setPhone("0912345678");
        user.setRole(UserRole.USER);
        user.setStatus(status);
        user.setTokenVersion(0);
        user.setResident(resident);
        return userRepository.saveAndFlush(user);
    }

    private void cleanupTestData() {
        userRepository.deleteAll(userRepository.findAll().stream()
                .filter(u -> u.getUsername() != null && u.getUsername().startsWith(USER_PREFIX)).toList());
        userRepository.flush();
        residentRepository.deleteAll(residentRepository.findAll().stream()
                .filter(r -> r.getFullName() != null && r.getFullName().startsWith(GRAPH_PREFIX)).toList());
        residentRepository.flush();
        householdRepository.deleteAll(householdRepository.findAll().stream()
                .filter(h -> h.getCode() != null && h.getCode().startsWith(GRAPH_PREFIX)).toList());
        householdRepository.flush();
        apartmentRepository.deleteAll(apartmentRepository.findAll().stream()
                .filter(a -> a.getCode() != null && a.getCode().startsWith(GRAPH_PREFIX)).toList());
        apartmentRepository.flush();
    }

    private static RequestPostProcessor remoteIp(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }
}
