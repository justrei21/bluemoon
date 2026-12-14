package vn.bluemoon.contribution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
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
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import vn.bluemoon.apartment.repository.ApartmentRepository;
import vn.bluemoon.apartment.repository.FloorRepository;
import vn.bluemoon.config.AppClockConfig;
import vn.bluemoon.contribution.dto.ContributionCreateRequest;
import vn.bluemoon.contribution.dto.ContributionRecordResponse;
import vn.bluemoon.contribution.dto.ContributionResponse;
import vn.bluemoon.contribution.dto.ContributionTypeRequest;
import vn.bluemoon.contribution.dto.ContributionTypeResponse;
import vn.bluemoon.contribution.dto.RecordContributionRequest;
import vn.bluemoon.contribution.entity.Contribution;
import vn.bluemoon.contribution.entity.ContributionStatus;
import vn.bluemoon.contribution.entity.ResidentContribution;
import vn.bluemoon.contribution.entity.ResidentContributionStatus;
import vn.bluemoon.contribution.repository.ContributionRepository;
import vn.bluemoon.contribution.repository.ResidentContributionRepository;
import vn.bluemoon.contribution.service.ContributionPaymentService;
import vn.bluemoon.contribution.service.ContributionService;
import vn.bluemoon.contribution.service.ContributionTypeService;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.repository.HouseholdRepository;
import vn.bluemoon.security.JwtService;
import vn.bluemoon.support.AbstractIntegrationTest;
import vn.bluemoon.support.GateFinanceTestSupport;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.repository.UserRepository;

/**
 * Phase 1 Gate (SPEC Criteria #7): voluntary contribution payment, idempotency, concurrency, and close/cancel rules.
 */
@AutoConfigureMockMvc
class ContributionPaymentIT extends AbstractIntegrationTest {

    private static final String PREFIX = "TST-a302-";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private FloorRepository floorRepository;
    @Autowired private ApartmentRepository apartmentRepository;
    @Autowired private HouseholdRepository householdRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private ContributionTypeService typeService;
    @Autowired private ContributionService contributionService;
    @Autowired private ContributionPaymentService paymentService;
    @Autowired private ContributionRepository contributionRepository;
    @Autowired private ResidentContributionRepository rcRepository;

    private final List<Long> contributionIds = new ArrayList<>();
    private final List<Long> typeIds = new ArrayList<>();
    private final List<Long> householdIds = new ArrayList<>();
    private final List<Long> apartmentIds = new ArrayList<>();
    private User adminUser;
    private String adminToken;

    @BeforeEach
    void setUp() {
        cleanupData();
        adminUser = GateFinanceTestSupport.createActiveAdmin(
                userRepository, passwordEncoder, PREFIX + "admin", "0900000194");
        adminToken = jwtService.generateToken(adminUser.getId(), UserRole.ADMIN, 0);
    }

    @AfterEach
    void tearDown() {
        cleanupData();
    }

    @Test
    void recordPaymentViaHttp_createsPaidRecordRfPaymentAuditAndZeroBills() throws Exception {
        Household household = createHousehold("TST-C01");
        ContributionResponse campaign = createCampaign("Quy Khuyen Hoc", new BigDecimal("2000000.00"));
        RecordContributionRequest req = new RecordContributionRequest(
                household.getId(), null, new BigDecimal("500000.00"), "Nguyen Van A",
                PREFIX + UUID.randomUUID().toString().substring(0, 16));

        mockMvc.perform(post("/api/contributions/{id}/record-payment", campaign.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.contributionId").value(campaign.id()))
                .andExpect(jsonPath("$.data.status").value("PAID"))
                .andExpect(jsonPath("$.data.paymentReferenceCode").isNotEmpty());

        Contribution updated = contributionRepository.findById(campaign.id()).orElseThrow();
        assertThat(updated.getCurrentAmount()).isEqualByComparingTo("500000.00");

        List<ResidentContribution> records = rcRepository.findAllByContributionIdOrderByIdDesc(campaign.id());
        assertThat(records).hasSize(1);
        ResidentContribution rc = records.get(0);
        assertThat(rc.getStatus()).isEqualTo(ResidentContributionStatus.PAID);
        assertThat(rc.getPaymentReferenceCode()).startsWith("RF");
        assertThat(rc.getQrCodeUrl()).isNull();

        Integer paymentCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM payments WHERE resident_contribution_id = ?", Integer.class, rc.getId());
        Integer auditCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_logs WHERE action = 'CONTRIBUTION_RECORD' AND entity_id = ?",
                Integer.class, rc.getId());
        Integer billCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM bills WHERE household_id = ?", Integer.class, household.getId());

        assertThat(paymentCount).isEqualTo(1);
        assertThat(auditCount).isEqualTo(1);
        assertThat(billCount).isZero();
    }

    @Test
    void concurrentIdempotentAndDistinctPayments_updateExactContributionByContributionId() throws Exception {
        Household h1 = createHousehold("TST-C02");
        Household h2 = createHousehold("TST-C03");
        ContributionResponse campaign1 = createCampaign("Quy Dot 1", null);
        ContributionResponse campaign2 = createCampaign("Quy Dot 2", new BigDecimal("5000000.00"));
        paymentService.record(campaign1.id(), new RecordContributionRequest(
                h1.getId(), null, new BigDecimal("100000.00"), "Seed Payer",
                PREFIX + "seed-" + UUID.randomUUID().toString().substring(0, 8)), adminUser.getId());

        String sameKey = PREFIX + "idem-" + UUID.randomUUID().toString().substring(0, 12);
        RecordContributionRequest dupReq = new RecordContributionRequest(
                h1.getId(), null, new BigDecimal("300000.00"), "Tran Thi B", sameKey);

        List<ContributionRecordResponse> idemResults = runConcurrently(
                () -> paymentService.record(campaign2.id(), dupReq, adminUser.getId()),
                () -> paymentService.record(campaign2.id(), dupReq, adminUser.getId()));

        assertThat(idemResults).hasSize(2);
        assertThat(idemResults.get(0).id()).isEqualTo(idemResults.get(1).id());
        assertThat(idemResults.get(0).contributionId()).isEqualTo(campaign2.id());
        assertThat(contributionRepository.findById(campaign2.id()).orElseThrow().getCurrentAmount())
                .isEqualByComparingTo("300000.00");

        RecordContributionRequest reqA = new RecordContributionRequest(
                h1.getId(), null, new BigDecimal("250000.00"), "Payer A",
                PREFIX + "concA-" + UUID.randomUUID().toString().substring(0, 8));
        RecordContributionRequest reqB = new RecordContributionRequest(
                h2.getId(), null, new BigDecimal("450000.00"), "Payer B",
                PREFIX + "concB-" + UUID.randomUUID().toString().substring(0, 8));

        runConcurrently(
                () -> paymentService.record(campaign2.id(), reqA, adminUser.getId()),
                () -> paymentService.record(campaign2.id(), reqB, adminUser.getId()));

        assertThat(contributionRepository.findById(campaign2.id()).orElseThrow().getCurrentAmount())
                .isEqualByComparingTo("1000000.00");
        assertThat(rcRepository.countPaidByContribution(campaign2.id())).isEqualTo(3);
    }

    @Test
    void closeAndCancelRules_blockCancelWithMoneyAndBlockPaymentAfterClose() throws Exception {
        Household household = createHousehold("TST-C04");
        ContributionResponse funded = createCampaign("Quy Da Thu", null);
        ContributionResponse empty = createCampaign("Quy Chua Thu", null);

        paymentService.record(funded.id(), new RecordContributionRequest(
                household.getId(), null, new BigDecimal("150000.00"), "Le Van C",
                PREFIX + "fund-" + UUID.randomUUID().toString().substring(0, 8)), adminUser.getId());

        mockMvc.perform(post("/api/contributions/{id}/cancel", funded.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE"));

        mockMvc.perform(post("/api/contributions/{id}/close", funded.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CLOSED"));

        RecordContributionRequest afterClose = new RecordContributionRequest(
                household.getId(), null, new BigDecimal("50000.00"), "Late Payer",
                PREFIX + "late-" + UUID.randomUUID().toString().substring(0, 8));
        mockMvc.perform(post("/api/contributions/{id}/record-payment", funded.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(afterClose)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE"));

        mockMvc.perform(post("/api/contributions/{id}/cancel", empty.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
        assertThat(contributionRepository.findById(empty.id()).orElseThrow().getStatus())
                .isEqualTo(ContributionStatus.CANCELLED);
    }

    private List<ContributionRecordResponse> runConcurrently(
            Callable<ContributionRecordResponse> first,
            Callable<ContributionRecordResponse> second) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<ContributionRecordResponse> f1 = pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                return first.call();
            });
            Future<ContributionRecordResponse> f2 = pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                return second.call();
            });
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            return List.of(f1.get(15, TimeUnit.SECONDS), f2.get(15, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
        }
    }

    private ContributionResponse createCampaign(String title, BigDecimal targetAmount) {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        ContributionTypeResponse type = typeService.create(
                new ContributionTypeRequest(PREFIX + "Type-" + suffix, "Gate IT"), adminUser.getId());
        typeIds.add(type.id());
        LocalDate today = LocalDate.now(AppClockConfig.BUSINESS_ZONE);
        ContributionResponse campaign = contributionService.create(
                new ContributionCreateRequest(type.id(), PREFIX + title + "-" + suffix,
                        today.minusDays(1), today.plusDays(10), targetAmount),
                adminUser.getId());
        contributionIds.add(campaign.id());
        return campaign;
    }

    private Household createHousehold(String codePrefix) {
        return GateFinanceTestSupport.createActiveHousehold(
                floorRepository, apartmentRepository, householdRepository, codePrefix, apartmentIds, householdIds);
    }

    private void cleanupData() {
        GateFinanceTestSupport.cleanupContributionFixtures(
                jdbcTemplate, contributionIds, typeIds, householdIds, apartmentIds, PREFIX);
    }
}
