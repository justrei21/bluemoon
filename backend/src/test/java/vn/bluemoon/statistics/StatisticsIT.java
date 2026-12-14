package vn.bluemoon.statistics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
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
import vn.bluemoon.apartment.repository.ApartmentRepository;
import vn.bluemoon.apartment.repository.FloorRepository;
import vn.bluemoon.billing.dto.InvoiceCreateRequest;
import vn.bluemoon.billing.dto.InvoiceResponse;
import vn.bluemoon.billing.entity.Bill;
import vn.bluemoon.billing.entity.BillStatus;
import vn.bluemoon.billing.entity.CollectionPeriod;
import vn.bluemoon.billing.repository.BillRepository;
import vn.bluemoon.billing.repository.CollectionPeriodRepository;
import vn.bluemoon.billing.service.InvoiceService;
import vn.bluemoon.config.AppClockConfig;
import vn.bluemoon.contribution.dto.ContributionCreateRequest;
import vn.bluemoon.contribution.dto.ContributionResponse;
import vn.bluemoon.contribution.dto.ContributionTypeRequest;
import vn.bluemoon.contribution.dto.ContributionTypeResponse;
import vn.bluemoon.contribution.dto.RecordContributionRequest;
import vn.bluemoon.contribution.service.ContributionPaymentService;
import vn.bluemoon.contribution.service.ContributionService;
import vn.bluemoon.contribution.service.ContributionTypeService;
import vn.bluemoon.fee.entity.FeeType;
import vn.bluemoon.fee.entity.FeeTypeCode;
import vn.bluemoon.fee.repository.FeeTypeRepository;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.repository.HouseholdRepository;
import vn.bluemoon.security.JwtService;
import vn.bluemoon.support.AbstractIntegrationTest;
import vn.bluemoon.support.GateFinanceTestSupport;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.repository.UserRepository;

/**
 * Phase 1 Gate (SPEC Criteria #8): billing statistics without Invoice double-counting & voluntary contribution stats.
 */
@AutoConfigureMockMvc
class StatisticsIT extends AbstractIntegrationTest {

    private static final String PREFIX = "TST-a303-";
    private static final short TEST_YEAR = 2098;
    private static final byte TEST_MONTH = 11;

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private FloorRepository floorRepository;
    @Autowired private ApartmentRepository apartmentRepository;
    @Autowired private HouseholdRepository householdRepository;
    @Autowired private FeeTypeRepository feeTypeRepository;
    @Autowired private CollectionPeriodRepository periodRepository;
    @Autowired private BillRepository billRepository;
    @Autowired private InvoiceService invoiceService;
    @Autowired private ContributionTypeService typeService;
    @Autowired private ContributionService contributionService;
    @Autowired private ContributionPaymentService contributionPaymentService;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    private final List<Long> invoiceIds = new ArrayList<>();
    private final List<Long> billIds = new ArrayList<>();
    private final List<Long> periodIds = new ArrayList<>();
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
                userRepository, passwordEncoder, PREFIX + "admin", "0900000195");
        adminToken = jwtService.generateToken(adminUser.getId(), UserRole.ADMIN, 0);
    }

    @AfterEach
    void tearDown() {
        cleanupData();
    }

    @Test
    void billingStatistics_readsFromBillOnlyExcludesCancelledAndDoesNotDoubleCountInvoice() throws Exception {
        LocalDate today = LocalDate.now(AppClockConfig.BUSINESS_ZONE);
        CollectionPeriod period = new CollectionPeriod();
        period.setYear(TEST_YEAR);
        period.setMonth(TEST_MONTH);
        period.setDueDate(today.minusDays(2));
        period = periodRepository.saveAndFlush(period);
        periodIds.add(period.getId());

        Household h1 = createHousehold("TST-S01");
        FeeType serviceFee = feeTypeRepository.findByCode(FeeTypeCode.SERVICE).orElseThrow();
        FeeType managementFee = feeTypeRepository.findByCode(FeeTypeCode.MANAGEMENT).orElseThrow();
        FeeType electricFee = feeTypeRepository.findByCode(FeeTypeCode.ELECTRICITY).orElseThrow();
        FeeType waterFee = feeTypeRepository.findByCode(FeeTypeCode.WATER).orElseThrow();

        createBill(h1, period, serviceFee, new BigDecimal("500000.00"), BillStatus.PAID, today.minusDays(5));
        Bill unpaidOverdue = createBill(
                h1, period, managementFee, new BigDecimal("300000.00"), BillStatus.UNPAID, today.minusDays(1));
        Bill unpaidUpcoming = createBill(
                h1, period, electricFee, new BigDecimal("200000.00"), BillStatus.UNPAID, today.plusDays(5));
        createBill(h1, period, waterFee, new BigDecimal("999000.00"), BillStatus.CANCELLED, today.minusDays(1));

        InvoiceResponse invoice = invoiceService.createInvoice(
                new InvoiceCreateRequest(h1.getId(), List.of(unpaidOverdue.getId(), unpaidUpcoming.getId())),
                adminUser.getId());
        invoiceIds.add(invoice.id());

        mockMvc.perform(get("/api/statistics/billing")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .param("year", String.valueOf(TEST_YEAR))
                        .param("month", String.valueOf(TEST_MONTH)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalDue").value(1000000.0))
                .andExpect(jsonPath("$.data.totalPaid").value(500000.0))
                .andExpect(jsonPath("$.data.totalUnpaid").value(500000.0))
                .andExpect(jsonPath("$.data.totalOverdue").value(300000.0))
                .andExpect(jsonPath("$.data.collectionRate").value(50.0));
    }

    @Test
    void contributionStatistics_countsDistinctPaidHouseholdsAndNeverCreatesDebtForNonParticipants() throws Exception {
        Household participant = createHousehold("TST-S02");
        Household nonParticipant = createHousehold("TST-S03");
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        ContributionTypeResponse type = typeService.create(
                new ContributionTypeRequest(PREFIX + "Type-" + suffix, "Stats IT"), adminUser.getId());
        typeIds.add(type.id());

        LocalDate today = LocalDate.now(AppClockConfig.BUSINESS_ZONE);
        ContributionResponse campaign = contributionService.create(
                new ContributionCreateRequest(type.id(), PREFIX + "Quy Tu Thien-" + suffix,
                        today.minusDays(1), today.plusDays(15), new BigDecimal("1000000.00")),
                adminUser.getId());
        contributionIds.add(campaign.id());

        contributionPaymentService.record(campaign.id(), new RecordContributionRequest(
                participant.getId(), null, new BigDecimal("250000.00"), "Ho 1 - Lan 1",
                PREFIX + "p1-" + suffix), adminUser.getId());
        contributionPaymentService.record(campaign.id(), new RecordContributionRequest(
                participant.getId(), null, new BigDecimal("150000.00"), "Ho 1 - Lan 2",
                PREFIX + "p2-" + suffix), adminUser.getId());

        mockMvc.perform(get("/api/statistics/contributions/{id}", campaign.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.contributionId").value(campaign.id()))
                .andExpect(jsonPath("$.data.currentAmount").value(400000.0))
                .andExpect(jsonPath("$.data.paidCount").value(2))
                .andExpect(jsonPath("$.data.uniqueHouseholds").value(1))
                .andExpect(jsonPath("$.data.progressPercent").value(40.0));

        mockMvc.perform(get("/api/statistics/contributions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.contributionId == " + campaign.id() + ")].uniqueHouseholds").value(1));

        Integer nonParticipantBills = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM bills WHERE household_id = ?", Integer.class, nonParticipant.getId());
        Integer nonParticipantRc = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM resident_contributions WHERE household_id = ?",
                Integer.class, nonParticipant.getId());
        assertThat(nonParticipantBills).isZero();
        assertThat(nonParticipantRc).isZero();
    }

    private Bill createBill(
            Household h, CollectionPeriod p, FeeType ft, BigDecimal amount, BillStatus status, LocalDate dueDate) {
        Bill b = new Bill();
        b.setHousehold(h);
        b.setApartment(h.getApartment());
        b.setCollectionPeriod(p);
        b.setFeeType(ft);
        b.setAmount(amount);
        b.setStatus(status);
        b.setDueDate(dueDate);
        b.setApartmentCode(h.getApartment().getCode());
        if (status == BillStatus.CANCELLED) {
            b.setCancelReason("Test cancelled bill");
            b.setCancelledAt(Instant.now());
        }
        b = billRepository.saveAndFlush(b);
        billIds.add(b.getId());
        return b;
    }

    private Household createHousehold(String codePrefix) {
        return GateFinanceTestSupport.createActiveHousehold(
                floorRepository, apartmentRepository, householdRepository, codePrefix, apartmentIds, householdIds);
    }

    private void cleanupData() {
        for (Long iid : invoiceIds) {
            jdbcTemplate.update("DELETE FROM invoice_items WHERE invoice_id = ?", iid);
            jdbcTemplate.update("DELETE FROM payment_references WHERE invoice_id = ?", iid);
            jdbcTemplate.update("DELETE FROM audit_logs WHERE entity_id = ? AND entity_type IN ('Invoice','invoices')", iid);
            jdbcTemplate.update("DELETE FROM invoices WHERE id = ?", iid);
        }
        for (Long bid : billIds) {
            jdbcTemplate.update("DELETE FROM invoice_items WHERE bill_id = ?", bid);
            jdbcTemplate.update("DELETE FROM bills WHERE id = ?", bid);
        }
        for (Long pid : periodIds) {
            jdbcTemplate.update("DELETE FROM collection_periods WHERE id = ?", pid);
        }
        jdbcTemplate.update("DELETE FROM collection_periods WHERE year = ? AND month = ? "
                + "AND NOT EXISTS (SELECT 1 FROM bills b WHERE b.collection_period_id = collection_periods.id)",
                TEST_YEAR, TEST_MONTH);
        invoiceIds.clear();
        billIds.clear();
        periodIds.clear();
        GateFinanceTestSupport.cleanupContributionFixtures(
                jdbcTemplate, contributionIds, typeIds, householdIds, apartmentIds, PREFIX);
    }
}
