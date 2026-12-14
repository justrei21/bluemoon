package vn.bluemoon.phase2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import vn.bluemoon.apartment.repository.ApartmentRepository;
import vn.bluemoon.apartment.repository.FloorRepository;
import vn.bluemoon.config.AppClockConfig;
import vn.bluemoon.contribution.dto.ContributionCreateRequest;
import vn.bluemoon.contribution.dto.ContributionResponse;
import vn.bluemoon.contribution.dto.ContributionTypeRequest;
import vn.bluemoon.contribution.dto.ContributionTypeResponse;
import vn.bluemoon.contribution.dto.RecordContributionRequest;
import vn.bluemoon.contribution.service.ContributionPaymentService;
import vn.bluemoon.contribution.service.ContributionService;
import vn.bluemoon.contribution.service.ContributionTypeService;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.repository.HouseholdRepository;
import vn.bluemoon.support.AbstractIntegrationTest;
import vn.bluemoon.support.GateFinanceTestSupport;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.repository.UserRepository;

/**
 * P2-00: proves {@code V2__init_phase2.sql} ran on MySQL 8.4 and its constraints behave as designed.
 */
class Phase2SchemaIT extends AbstractIntegrationTest {

    private static final String PREFIX = "TST-p200-db-";
    private static final String PROVIDER = "TST-P200";

    @Autowired private JdbcTemplate jdbc;
    @Autowired private FloorRepository floorRepository;
    @Autowired private ApartmentRepository apartmentRepository;
    @Autowired private HouseholdRepository householdRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private ContributionTypeService typeService;
    @Autowired private ContributionService contributionService;
    @Autowired private ContributionPaymentService paymentService;

    private final List<Long> contributionIds = new ArrayList<>();
    private final List<Long> typeIds = new ArrayList<>();
    private final List<Long> householdIds = new ArrayList<>();
    private final List<Long> apartmentIds = new ArrayList<>();
    private User admin;

    @BeforeEach
    void setUp() {
        cleanup();
        admin = GateFinanceTestSupport.createActiveAdmin(
                userRepository, passwordEncoder, PREFIX + "admin", "0900000202");
    }

    @AfterEach
    void tearDown() {
        cleanup();
    }

    @Test
    void flywayAppliedV2AfterV1() {
        List<String> versions = jdbc.queryForList(
                "SELECT version FROM flyway_schema_history WHERE success = 1 AND version IN ('1','2') ORDER BY installed_rank",
                String.class);

        assertThat(versions).containsExactly("1", "2");
    }

    @Test
    void bankTransactionsEnforceIdempotencyAmountAndStatus() {
        String txId = "TX-" + UUID.randomUUID();
        insertBankTx(txId, "10000.00", "NEEDS_REVIEW");

        assertThatThrownBy(() -> insertBankTx(txId, "10000.00", "NEEDS_REVIEW"))
                .isInstanceOf(DataAccessException.class);
        insertBankTxWithProvider("OTHER-" + PROVIDER, txId);
        assertThatThrownBy(() -> insertBankTx("TX-" + UUID.randomUUID(), "0.00", "MATCHED"))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertBankTx("TX-" + UUID.randomUUID(), "5.00", "UNKNOWN"))
                .isInstanceOf(DataAccessException.class);
        for (String status : List.of("MATCHED", "IGNORED", "RESOLVED")) {
            insertBankTx("TX-" + UUID.randomUUID(), "5.00", status);
        }
    }

    @Test
    void paymentsAcceptSepayRejectUnknownMethodAndLinkOneBankTransactionOnce() {
        Household household = GateFinanceTestSupport.createActiveHousehold(
                floorRepository, apartmentRepository, householdRepository, "TST-P200-DB", apartmentIds, householdIds);
        Long campaignId = createCampaign();
        Long payment1 = recordPayment(campaignId, household.getId(), "100000.00");
        Long payment2 = recordPayment(campaignId, household.getId(), "200000.00");

        assertThat(jdbc.update("UPDATE payments SET method = 'SEPAY' WHERE id = ?", payment1)).isEqualTo(1);
        assertThat(jdbc.update("UPDATE payments SET method = 'BANK_TRANSFER' WHERE id = ?", payment2)).isEqualTo(1);
        assertThatThrownBy(() -> jdbc.update("UPDATE payments SET method = 'CRYPTO' WHERE id = ?", payment1))
                .isInstanceOf(DataAccessException.class);

        insertBankTx("TX-" + UUID.randomUUID(), "100000.00", "MATCHED");
        Long bankTxId = jdbc.queryForObject(
                "SELECT MAX(id) FROM bank_transactions WHERE provider = ?", Long.class, PROVIDER);
        jdbc.update("UPDATE payments SET bank_transaction_id = ? WHERE id = ?", bankTxId, payment1);
        assertThatThrownBy(() ->
                jdbc.update("UPDATE payments SET bank_transaction_id = ? WHERE id = ?", bankTxId, payment2))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE payments SET bank_transaction_id = 999999999 WHERE id = ?", payment2))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void notificationsEnforceTypeAndOneRecipientRowPerUser() {
        assertThatThrownBy(() -> insertNotification("PROMO"))
                .isInstanceOf(DataAccessException.class);
        Long generalId = insertNotification("GENERAL");
        Long billingId = insertNotification("BILLING_MONTHLY");

        jdbc.update("INSERT INTO notification_recipients (notification_id, user_id) VALUES (?, ?)",
                generalId, admin.getId());
        jdbc.update("INSERT INTO notification_recipients (notification_id, user_id) VALUES (?, ?)",
                billingId, admin.getId());
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO notification_recipients (notification_id, user_id) VALUES (?, ?)",
                generalId, admin.getId())).isInstanceOf(DataAccessException.class);

        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM notification_recipients WHERE user_id = ? AND read_at IS NULL",
                Integer.class, admin.getId())).isEqualTo(2);
    }

    private Long createCampaign() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        ContributionTypeResponse type = typeService.create(
                new ContributionTypeRequest(PREFIX + "type-" + suffix, "P2 schema"), admin.getId());
        typeIds.add(type.id());
        LocalDate today = LocalDate.now(AppClockConfig.BUSINESS_ZONE);
        ContributionResponse campaign = contributionService.create(
                new ContributionCreateRequest(type.id(), PREFIX + "camp-" + suffix,
                        today.minusDays(1), today.plusDays(5), null),
                admin.getId());
        contributionIds.add(campaign.id());
        return campaign.id();
    }

    private Long recordPayment(Long campaignId, Long householdId, String amount) {
        Long rcId = paymentService.record(campaignId, new RecordContributionRequest(
                householdId, null, new BigDecimal(amount), "Schema Payer",
                PREFIX + UUID.randomUUID().toString().substring(0, 20)), admin.getId()).id();
        return jdbc.queryForObject("SELECT id FROM payments WHERE resident_contribution_id = ?", Long.class, rcId);
    }

    private void insertBankTx(String providerTxId, String amount, String status) {
        jdbc.update("INSERT INTO bank_transactions (provider, provider_transaction_id, account_number, "
                        + "transfer_type, amount, transaction_time, status) "
                        + "VALUES (?, ?, '0000000000', 'in', ?, NOW(6), ?)",
                PROVIDER, providerTxId, new BigDecimal(amount), status);
    }

    private void insertBankTxWithProvider(String provider, String providerTxId) {
        jdbc.update("INSERT INTO bank_transactions (provider, provider_transaction_id, account_number, "
                        + "transfer_type, amount, transaction_time, status) "
                        + "VALUES (?, ?, '0000000000', 'in', 1.00, NOW(6), 'IGNORED')",
                provider, providerTxId);
    }

    private Long insertNotification(String type) {
        jdbc.update("INSERT INTO notifications (title, content, type, created_by) VALUES (?, ?, ?, ?)",
                PREFIX + "title", "content", type, admin.getId());
        return jdbc.queryForObject(
                "SELECT MAX(id) FROM notifications WHERE created_by = ?", Long.class, admin.getId());
    }

    private void cleanup() {
        jdbc.update("DELETE FROM notification_recipients WHERE user_id IN "
                + "(SELECT id FROM users WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM notifications WHERE created_by IN "
                + "(SELECT id FROM users WHERE username LIKE ?)", PREFIX + "%");
        GateFinanceTestSupport.cleanupContributionFixtures(
                jdbc, contributionIds, typeIds, householdIds, apartmentIds, PREFIX);
        jdbc.update("DELETE FROM bank_transactions WHERE provider IN (?, ?)", PROVIDER, "OTHER-" + PROVIDER);
    }
}
