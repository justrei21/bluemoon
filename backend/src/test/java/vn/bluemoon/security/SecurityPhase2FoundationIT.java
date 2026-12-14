package vn.bluemoon.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.apartment.repository.ApartmentRepository;
import vn.bluemoon.apartment.repository.FloorRepository;
import vn.bluemoon.config.AppProperties;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;
import vn.bluemoon.household.repository.HouseholdRepository;
import vn.bluemoon.resident.entity.Gender;
import vn.bluemoon.resident.entity.ResidenceType;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.resident.entity.ResidentStatus;
import vn.bluemoon.resident.repository.ResidentRepository;
import vn.bluemoon.support.AbstractIntegrationTest;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.repository.UserRepository;

/**
 * P2-00: SePay webhook API-key gate and USER-only portal matchers.
 */
@AutoConfigureMockMvc
class SecurityPhase2FoundationIT extends AbstractIntegrationTest {

    private static final String PREFIX = "TST-p200-sec-";
    private static final String CODE_PREFIX = "TST-P2S-";
    private static final String WEBHOOK = "/api/webhooks/sepay";

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private FloorRepository floorRepository;
    @Autowired private ApartmentRepository apartmentRepository;
    @Autowired private HouseholdRepository householdRepository;
    @Autowired private ResidentRepository residentRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private AppProperties appProperties;

    private String userToken;
    private String adminToken;

    @BeforeEach
    void setUp() {
        cleanup();
        Resident linkedResident = createActiveLinkedResident();
        userToken = jwtService.generateToken(createUser("user", UserRole.USER, linkedResident).getId(), UserRole.USER, 0);
        adminToken = jwtService.generateToken(createUser("admin", UserRole.ADMIN, null).getId(), UserRole.ADMIN, 0);
    }

    @AfterEach
    void tearDown() {
        cleanup();
    }

    @Test
    void webhookRejectsMissingWrongOrNonApikeyCredentialsWith401() throws Exception {
        expectUnauthorized(post(WEBHOOK).contentType(MediaType.APPLICATION_JSON).content("{}"));
        expectUnauthorized(webhook("Apikey wrong-key"));
        expectUnauthorized(webhook("Apikey "));
        expectUnauthorized(webhook("Bearer " + appProperties.getSepay().getWebhookApiKey()));
        expectUnauthorized(webhook("Bearer " + adminToken));
    }

    @Test
    void webhookWithCorrectApikeyPassesTheSecurityLayer() throws Exception {
        int statusCode = mockMvc.perform(webhook("Apikey " + appProperties.getSepay().getWebhookApiKey()))
                .andReturn().getResponse().getStatus();

        org.assertj.core.api.Assertions.assertThat(statusCode).isNotIn(401, 403);
    }

    @Test
    void portalMatchersRequireUserRole() throws Exception {
        List<Supplier<MockHttpServletRequestBuilder>> portalCalls = List.of(
                () -> get("/api/portal/apartment"),
                () -> get("/api/portal/bills/1"),
                () -> patch("/api/portal/notifications/1/read"),
                () -> post("/api/portal/bills/999999999/qr"),
                () -> post("/api/portal/invoices/999999999/qr"),
                () -> post("/api/portal/contributions/999999999/qr"));

        for (Supplier<MockHttpServletRequestBuilder> call : portalCalls) {
            mockMvc.perform(call.get()).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
            mockMvc.perform(withBearer(call.get(), adminToken)).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
            int userStatus = mockMvc.perform(withBearer(call.get(), userToken)).andReturn().getResponse().getStatus();
            org.assertj.core.api.Assertions.assertThat(userStatus).isNotIn(401, 403);
        }
    }

    @Test
    void unlistedPortalMethodsAndPathsStayDeniedByDefault() throws Exception {
        mockMvc.perform(withBearer(delete("/api/portal/bills/1"), userToken)).andExpect(status().isForbidden());
        mockMvc.perform(withBearer(post("/api/portal/notifications/1/read"), userToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(withBearer(post("/api/portal/bills/1/pay"), userToken)).andExpect(status().isForbidden());
        mockMvc.perform(withBearer(get("/api/portal-other/apartment"), userToken)).andExpect(status().isForbidden());
    }

    @Test
    void adminApisRemainClosedToUserTokens() throws Exception {
        mockMvc.perform(withBearer(get("/api/admin/users"), userToken)).andExpect(status().isForbidden());
        mockMvc.perform(withBearer(get("/api/admin/notifications"), userToken)).andExpect(status().isForbidden());
        mockMvc.perform(withBearer(get("/api/admin/reconciliation/transactions"), userToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(withBearer(get("/api/admin/reports/residents"), userToken))
                .andExpect(status().isForbidden());
    }

    private MockHttpServletRequestBuilder webhook(String authorization) {
        return post(WEBHOOK)
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}");
    }

    private void expectUnauthorized(MockHttpServletRequestBuilder request) throws Exception {
        ResultActions result = mockMvc.perform(request);
        result.andExpect(MockMvcResultMatchers.status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    private static MockHttpServletRequestBuilder withBearer(MockHttpServletRequestBuilder builder, String token) {
        return builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private Resident createActiveLinkedResident() {
        String s = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        Apartment apt = new Apartment();
        apt.setFloor(floorRepository.findByNumber(6).orElseThrow());
        apt.setCode(CODE_PREFIX + s);
        apt.setArea(new BigDecimal("65.00"));
        apt.setType(ApartmentType.STANDARD);
        apt.setStatus(ApartmentStatus.OCCUPIED);
        apt = apartmentRepository.saveAndFlush(apt);

        Household hh = new Household();
        hh.setApartment(apt);
        hh.setCode(CODE_PREFIX + "H-" + s);
        hh.setStatus(HouseholdStatus.ACTIVE);
        hh.setStartDate(LocalDate.of(2026, 1, 1));
        hh = householdRepository.saveAndFlush(hh);

        Resident r = new Resident();
        r.setHousehold(hh);
        r.setFullName(CODE_PREFIX + "Res-" + s);
        r.setDateOfBirth(LocalDate.of(1990, 1, 1));
        r.setGender(Gender.MALE);
        r.setRelationshipToHead("Chu ho");
        r.setResidenceType(ResidenceType.PERMANENT);
        r.setStatus(ResidentStatus.ACTIVE);
        return residentRepository.saveAndFlush(r);
    }

    private User createUser(String name, UserRole role, Resident resident) {
        String username = PREFIX + name;
        User user = new User();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode("TestPassword123!"));
        user.setFullName("Phase2 Security " + name);
        user.setEmail(username.toLowerCase() + "@example.com");
        user.setPhone("0900000201");
        user.setRole(role);
        user.setStatus(UserStatus.ACTIVE);
        user.setTokenVersion(0);
        user.setResident(resident);
        return userRepository.saveAndFlush(user);
    }

    private void cleanup() {
        jdbc.update("DELETE FROM users WHERE username LIKE ?", PREFIX + "%");
        jdbc.update("DELETE FROM residents WHERE full_name LIKE ?", CODE_PREFIX + "%");
        jdbc.update("DELETE FROM households WHERE code LIKE ?", CODE_PREFIX + "%");
        jdbc.update("DELETE FROM apartments WHERE code LIKE ?", CODE_PREFIX + "%");
    }
}
