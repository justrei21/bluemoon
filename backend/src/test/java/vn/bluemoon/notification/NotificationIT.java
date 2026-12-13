package vn.bluemoon.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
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
import org.springframework.test.web.servlet.MvcResult;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.apartment.repository.ApartmentRepository;
import vn.bluemoon.apartment.repository.FloorRepository;
import vn.bluemoon.billing.entity.Bill;
import vn.bluemoon.billing.entity.BillStatus;
import vn.bluemoon.billing.entity.CollectionPeriod;
import vn.bluemoon.billing.repository.BillRepository;
import vn.bluemoon.billing.repository.CollectionPeriodRepository;
import vn.bluemoon.fee.entity.FeeTypeCode;
import vn.bluemoon.fee.repository.FeeTypeRepository;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;
import vn.bluemoon.household.repository.HouseholdRepository;
import vn.bluemoon.notification.dto.BillingMonthlyNotificationRequest;
import vn.bluemoon.notification.dto.CreateNotificationRequest;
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

/**
 * P2-G1: verifies admin general & billing-monthly notifications, audit logging, inbox, idempotent read, and anti-IDOR.
 */
@AutoConfigureMockMvc
class NotificationIT extends AbstractIntegrationTest {

    private static final String USER_PREFIX = "TST-p2g1-nt-";
    private static final String CODE_PREFIX = "TST-G1N-";
    private static final short TEST_YEAR = 2097;
    private static final byte TEST_MONTH = 9;

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private FloorRepository floorRepository;
    @Autowired private ApartmentRepository apartmentRepository;
    @Autowired private HouseholdRepository householdRepository;
    @Autowired private ResidentRepository residentRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private CollectionPeriodRepository periodRepository;
    @Autowired private BillRepository billRepository;
    @Autowired private FeeTypeRepository feeTypeRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    private User admin;
    private String adminToken;

    @BeforeEach
    void setUp() {
        cleanup();
        admin = createUser("admin", UserRole.ADMIN, null);
        adminToken = token(admin);
    }

    @AfterEach
    void tearDown() {
        cleanup();
    }

    @Test
    void generalNotification_createsRecipientsAuditIdempotentReadAndBlocksCrossUserRead() throws Exception {
        User userA = createLinkedUser("A");
        User userB = createLinkedUser("B");
        String tokenA = token(userA);
        String tokenB = token(userB);

        CreateNotificationRequest req = new CreateNotificationRequest(
                CODE_PREFIX + "Bao tri thang may", "Thang may bao tri 08:00-10:00",
                List.of(userA.getId(), userB.getId()));

        MvcResult createResult = mockMvc.perform(post("/api/admin/notifications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.type").value("GENERAL"))
                .andExpect(jsonPath("$.data.recipientCount").value(2))
                .andExpect(jsonPath("$.data.readCount").value(0))
                .andReturn();
        long notifId = objectMapper.readTree(createResult.getResponse().getContentAsString()).at("/data/id").asLong();

        Integer auditCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit_logs WHERE action = 'NOTIFICATION_SEND' AND entity_id = ?",
                Integer.class, notifId);
        assertThat(auditCount).isEqualTo(1);

        MvcResult inboxA = mockMvc.perform(get("/api/portal/notifications?unreadOnly=true")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].read").value(false))
                .andReturn();
        long recipientAId = objectMapper.readTree(inboxA.getResponse().getContentAsString())
                .at("/data/items/0/id").asLong();

        MvcResult inboxB = mockMvc.perform(get("/api/portal/notifications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andReturn();
        long recipientBId = objectMapper.readTree(inboxB.getResponse().getContentAsString())
                .at("/data/items/0/id").asLong();

        // Anti-IDOR: User A cannot mark User B's notification as read -> 404
        mockMvc.perform(patch("/api/portal/notifications/{id}/read", recipientBId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isNotFound());

        // User A marks own notification as read -> idempotent on second call
        MvcResult firstRead = mockMvc.perform(patch("/api/portal/notifications/{id}/read", recipientAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.read").value(true))
                .andExpect(jsonPath("$.data.readAt").isNotEmpty())
                .andReturn();
        String firstReadAt = objectMapper.readTree(firstRead.getResponse().getContentAsString())
                .at("/data/readAt").asText();

        MvcResult secondRead = mockMvc.perform(patch("/api/portal/notifications/{id}/read", recipientAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper.readTree(secondRead.getResponse().getContentAsString())
                .at("/data/readAt").asText()).isEqualTo(firstReadAt);

        // Unread filter now returns 0 for User A; admin list reflects readCount = 1
        mockMvc.perform(get("/api/portal/notifications?unreadOnly=true")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(0)));

        mockMvc.perform(get("/api/admin/notifications?type=GENERAL")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[?(@.id == " + notifId + ")].readCount").value(1));

        // Role guards
        mockMvc.perform(get("/api/admin/notifications").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/portal/notifications").header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void billingMonthlyNotification_targetsOnlyHouseholdsWithNonCancelledBillsInPeriod() throws Exception {
        User userBilled = createLinkedUser("B1");
        User userCancelledOnly = createLinkedUser("C1");

        CollectionPeriod period = new CollectionPeriod();
        period.setYear(TEST_YEAR);
        period.setMonth(TEST_MONTH);
        period.setDueDate(LocalDate.of(TEST_YEAR, TEST_MONTH, 15));
        period = periodRepository.saveAndFlush(period);

        createBill(userBilled.getResident().getHousehold(), period, BillStatus.UNPAID);
        createBill(userCancelledOnly.getResident().getHousehold(), period, BillStatus.CANCELLED);

        BillingMonthlyNotificationRequest req = new BillingMonthlyNotificationRequest(
                (int) TEST_YEAR, (int) TEST_MONTH, null, null);
        MvcResult res = mockMvc.perform(post("/api/admin/notifications/billing-monthly")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.type").value("BILLING_MONTHLY"))
                .andExpect(jsonPath("$.data.collectionPeriodId").value(period.getId()))
                .andExpect(jsonPath("$.data.recipientCount").value(1))
                .andReturn();
        JsonNode created = objectMapper.readTree(res.getResponse().getContentAsString()).at("/data");
        assertThat(created.get("title").asText()).contains("09/" + TEST_YEAR);

        Integer auditCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit_logs WHERE action = 'NOTIFICATION_BILLING_MONTHLY' AND entity_id = ?",
                Integer.class, created.get("id").asLong());
        assertThat(auditCount).isEqualTo(1);

        mockMvc.perform(get("/api/portal/notifications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(userBilled)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(1)))
                .andExpect(jsonPath("$.data.items[0].type").value("BILLING_MONTHLY"));

        mockMvc.perform(get("/api/portal/notifications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(userCancelledOnly)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(0)));

        // Non-existent period -> 404
        mockMvc.perform(post("/api/admin/notifications/billing-monthly")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new BillingMonthlyNotificationRequest(2099, 12, null, null))))
                .andExpect(status().isNotFound());
    }

    private void createBill(Household hh, CollectionPeriod period, BillStatus status) {
        Bill b = new Bill();
        b.setHousehold(hh);
        b.setApartment(hh.getApartment());
        b.setCollectionPeriod(period);
        b.setFeeType(feeTypeRepository.findByCode(FeeTypeCode.SERVICE).orElseThrow());
        b.setAmount(new BigDecimal("650000.00"));
        b.setStatus(status);
        b.setDueDate(period.getDueDate());
        b.setApartmentCode(hh.getApartment().getCode());
        if (status == BillStatus.CANCELLED) {
            b.setCancelReason("Cancelled in test");
            b.setCancelledAt(Instant.now());
        }
        billRepository.saveAndFlush(b);
    }

    private User createLinkedUser(String tag) {
        String s = tag + "-" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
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
        r.setGender(Gender.FEMALE);
        r.setRelationshipToHead("Chu ho");
        r.setResidenceType(ResidenceType.PERMANENT);
        r.setStatus(ResidentStatus.ACTIVE);
        r = residentRepository.saveAndFlush(r);

        return createUser(tag.toLowerCase(), UserRole.USER, r);
    }

    private User createUser(String suffix, UserRole role, Resident resident) {
        String username = USER_PREFIX + suffix;
        User u = new User();
        u.setUsername(username);
        u.setPasswordHash(passwordEncoder.encode("TestPassword123!"));
        u.setFullName("Notif " + suffix);
        u.setEmail(username.toLowerCase() + "@example.com");
        u.setPhone("0900000211");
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
        jdbc.update("DELETE FROM notification_recipients WHERE notification_id IN "
                + "(SELECT id FROM notifications WHERE created_by IN "
                + "(SELECT id FROM users WHERE username LIKE ?))", USER_PREFIX + "%");
        jdbc.update("DELETE FROM audit_logs WHERE actor_user_id IN "
                + "(SELECT id FROM users WHERE username LIKE ?)", USER_PREFIX + "%");
        jdbc.update("DELETE FROM notifications WHERE created_by IN "
                + "(SELECT id FROM users WHERE username LIKE ?)", USER_PREFIX + "%");
        jdbc.update("DELETE FROM bills WHERE apartment_code LIKE ?", CODE_PREFIX + "%");
        jdbc.update("DELETE FROM collection_periods WHERE year = ? AND month = ? "
                + "AND NOT EXISTS (SELECT 1 FROM bills b WHERE b.collection_period_id = collection_periods.id)",
                TEST_YEAR, TEST_MONTH);
        jdbc.update("DELETE FROM users WHERE username LIKE ?", USER_PREFIX + "%");
        jdbc.update("DELETE FROM residents WHERE full_name LIKE ?", CODE_PREFIX + "%");
        jdbc.update("DELETE FROM households WHERE code LIKE ?", CODE_PREFIX + "%");
        jdbc.update("DELETE FROM apartments WHERE code LIKE ?", CODE_PREFIX + "%");
    }
}
