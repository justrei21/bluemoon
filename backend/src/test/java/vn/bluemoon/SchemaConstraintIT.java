package vn.bluemoon;

import static org.assertj.core.api.Assertions.assertThat;
import static vn.bluemoon.SchemaConstraintTestFixture.SAMPLE_TS;

import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.SchemaConstraintTestFixture.BaseGraph;
import vn.bluemoon.support.AbstractIntegrationTest;

@Transactional
class SchemaConstraintIT extends AbstractIntegrationTest {

    private static final LocalDate D1 = LocalDate.of(2099, 1, 1);

    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManagerFactory entityManagerFactory;
    @Autowired private Environment environment;

    private SchemaConstraintTestFixture fx;
    private SchemaConstraintAssertions assertions;

    @BeforeEach
    void setUp() {
        this.fx = new SchemaConstraintTestFixture(jdbc);
        this.assertions = new SchemaConstraintAssertions(jdbc, fx);
    }

    @Test
    void ddlAutoValidate_matchesAll21EntitiesAnd5StoredGeneratedColumns() {
        assertThat(environment.getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("validate");
        // Phase 1 + Phase 2 (Notification, NotificationRecipient, BankTransaction) + Phase 3 (Complaint, PasswordResetOtp).
        assertThat(entityManagerFactory.getMetamodel().getEntities()).hasSize(26);

        Long tableCount = jdbc.queryForObject(
                """
                SELECT COUNT(*) FROM information_schema.tables
                WHERE table_schema = DATABASE() AND table_type = 'BASE TABLE'
                  AND LOWER(table_name) <> 'flyway_schema_history'
                """,
                Long.class);
        assertThat(tableCount).isEqualTo(26L);

        List<String> storedGeneratedCols = jdbc.queryForList(
                """
                SELECT CONCAT(LOWER(table_name), '.', LOWER(column_name))
                FROM information_schema.columns
                WHERE table_schema = DATABASE() AND UPPER(extra) LIKE '%STORED GENERATED%'
                """,
                String.class);
        assertThat(storedGeneratedCols).containsExactlyInAnyOrder(
                "households.active_apartment_id",
                "vehicles.active_plate",
                "fee_rates.apartment_type_key",
                "bills.active_marker",
                "invoice_items.active_bill_id");
    }

    @Test
    void generatedColumn_householdsActiveApartment_blocksSecondActiveAndAllowsAfterEndedOrDeleted() {
        long floorId = fx.requireSeededFloorId(6);
        long aptId = fx.insertApartment(floorId, "TST-SC-HH", new BigDecimal("65.00"), "STANDARD", "OCCUPIED");
        long h1 = fx.insertHousehold(aptId, "TST-HO-SC1", "ACTIVE", LocalDate.of(2026, 10, 1), null);
        assertThat(jdbc.queryForObject("SELECT active_apartment_id FROM households WHERE id = ?", Long.class, h1))
                .isEqualTo(aptId);

        fx.assertViolates(
                "INSERT INTO households (apartment_id, code, status, start_date) VALUES (?, 'TST-HO-SC2', 'ACTIVE', ?)",
                aptId, LocalDate.of(2026, 11, 1));

        jdbc.update("UPDATE households SET status = 'ENDED', end_date = ? WHERE id = ?", LocalDate.of(2026, 11, 30), h1);
        assertThat(jdbc.queryForObject("SELECT active_apartment_id FROM households WHERE id = ?", Long.class, h1))
                .isNull();
        long h2 = fx.insertHousehold(aptId, "TST-HO-SC2", "ACTIVE", LocalDate.of(2026, 12, 1), null);

        jdbc.update("UPDATE households SET deleted = TRUE WHERE id = ?", h2);
        assertThat(jdbc.queryForObject("SELECT active_apartment_id FROM households WHERE id = ?", Long.class, h2))
                .isNull();
        long h3 = fx.insertHousehold(aptId, "TST-HO-SC3", "ACTIVE", LocalDate.of(2026, 12, 2), null);
        assertThat(jdbc.queryForObject("SELECT active_apartment_id FROM households WHERE id = ?", Long.class, h3))
                .isEqualTo(aptId);
    }

    @Test
    void generatedColumn_vehiclesActivePlate_blocksDuplicateActiveAndAllowsAfterCancelledOrDeleted() {
        long floorId = fx.requireSeededFloorId(7);
        long a1 = fx.insertApartment(floorId, "TST-SC-V1", new BigDecimal("65.00"), "STANDARD", "OCCUPIED");
        long a2 = fx.insertApartment(floorId, "TST-SC-V2", new BigDecimal("65.00"), "STANDARD", "OCCUPIED");
        long h1 = fx.insertHousehold(a1, "TST-HO-V1", "ACTIVE", LocalDate.of(2026, 11, 1), null);
        long h2 = fx.insertHousehold(a2, "TST-HO-V2", "ACTIVE", LocalDate.of(2026, 11, 1), null);

        long v1 = fx.insertVehicle(h1, "TST-30Z-001", "CAR", LocalDate.of(2026, 11, 1), null, "ACTIVE");
        assertThat(jdbc.queryForObject("SELECT active_plate FROM vehicles WHERE id = ?", String.class, v1))
                .isEqualTo("TST-30Z-001");

        fx.assertViolates(
                "INSERT INTO vehicles (household_id, plate, type, registered_from, status) VALUES (?, 'TST-30Z-001', 'CAR', ?, 'ACTIVE')",
                h2, LocalDate.of(2026, 11, 5));

        jdbc.update("UPDATE vehicles SET status = 'CANCELLED', registered_to = ? WHERE id = ?",
                LocalDate.of(2026, 11, 20), v1);
        assertThat(jdbc.queryForObject("SELECT active_plate FROM vehicles WHERE id = ?", String.class, v1)).isNull();
        long v2 = fx.insertVehicle(h2, "TST-30Z-001", "CAR", LocalDate.of(2026, 11, 21), null, "ACTIVE");

        jdbc.update("UPDATE vehicles SET deleted = TRUE WHERE id = ?", v2);
        assertThat(jdbc.queryForObject("SELECT active_plate FROM vehicles WHERE id = ?", String.class, v2)).isNull();
        long v3 = fx.insertVehicle(h1, "TST-30Z-001", "CAR", LocalDate.of(2026, 12, 1), null, "ACTIVE");
        assertThat(jdbc.queryForObject("SELECT active_plate FROM vehicles WHERE id = ?", String.class, v3))
                .isEqualTo("TST-30Z-001");
    }

    @Test
    void generatedColumn_feeRatesApartmentTypeKey_blocksDuplicateGeneralNullAndSpecificRates() {
        long serviceId = fx.requireSeededFeeTypeId("SERVICE");
        long generalId = fx.insertFeeRate(serviceId, null, new BigDecimal("10000.00"), D1);
        assertThat(jdbc.queryForObject("SELECT apartment_type_key FROM fee_rates WHERE id = ?", String.class, generalId))
                .isEqualTo("ALL");

        fx.assertViolates(
                "INSERT INTO fee_rates (fee_type_id, apartment_type, unit_price, effective_from) VALUES (?, NULL, ?, ?)",
                serviceId, new BigDecimal("11000.00"), D1);

        fx.insertFeeRate(serviceId, "STANDARD", new BigDecimal("10000.00"), D1);
        fx.assertViolates(
                "INSERT INTO fee_rates (fee_type_id, apartment_type, unit_price, effective_from) VALUES (?, 'STANDARD', ?, ?)",
                serviceId, new BigDecimal("12000.00"), D1);

        assertThat(fx.insertFeeRate(serviceId, null, new BigDecimal("10500.00"), D1.plusMonths(1))).isPositive();
        assertThat(fx.insertFeeRate(serviceId, "KIOT", new BigDecimal("10000.00"), D1)).isPositive();
    }

    @Test
    void generatedColumn_billsActiveMarkerAndInvoiceItemsActiveBill_enforceConditionalUniqueness() {
        BaseGraph g = fx.createBaseGraph("BM", 2098, 1);
        assertThat(jdbc.queryForObject("SELECT active_marker FROM bills WHERE id = ?", Integer.class, g.billId()))
                .isEqualTo(1);

        fx.assertViolates(
                """
                INSERT INTO bills (household_id, apartment_id, collection_period_id, fee_type_id, amount, status, due_date, apartment_code)
                VALUES (?, ?, ?, ?, ?, 'UNPAID', ?, 'TST-BM-A')
                """,
                g.householdId(), g.apartmentId(), g.periodId(), g.serviceFeeId(),
                new BigDecimal("100000.00"), LocalDate.of(2098, 1, 15));

        jdbc.update("UPDATE bills SET status = 'CANCELLED', cancel_reason = 'TST', cancelled_at = ? WHERE id = ?",
                SAMPLE_TS, g.billId());
        assertThat(jdbc.queryForObject("SELECT active_marker FROM bills WHERE id = ?", Integer.class, g.billId()))
                .isNull();
        long b2 = fx.insertBill(g.householdId(), g.apartmentId(), g.periodId(), g.serviceFeeId(),
                new BigDecimal("650000.00"), "UNPAID", LocalDate.of(2098, 1, 15), "TST-BM-A", null, null);
        long b3Cancelled = fx.insertBill(g.householdId(), g.apartmentId(), g.periodId(), g.serviceFeeId(),
                new BigDecimal("650000.00"), "CANCELLED", LocalDate.of(2098, 1, 15), "TST-BM-A", "TST dup cancel", SAMPLE_TS);
        assertThat(b3Cancelled).isPositive();

        long inv2 = fx.insertInvoice(g.householdId(), g.apartmentId(), "TST-INV-BM2", new BigDecimal("650000.00"),
                "UNPAID", LocalDate.of(2098, 1, 15), "TST-BM-A", "TST Res BM", null, null);
        long item1 = fx.insertInvoiceItem(g.invoiceId(), b2, "SERVICE", new BigDecimal("650000.00"), true);
        assertThat(jdbc.queryForObject("SELECT active_bill_id FROM invoice_items WHERE id = ?", Long.class, item1))
                .isEqualTo(b2);

        fx.assertViolates(
                "INSERT INTO invoice_items (invoice_id, bill_id, fee_type_code, amount, active) VALUES (?, ?, 'SERVICE', ?, FALSE)",
                g.invoiceId(), b2, new BigDecimal("650000.00"));
        fx.assertViolates(
                "INSERT INTO invoice_items (invoice_id, bill_id, fee_type_code, amount, active) VALUES (?, ?, 'SERVICE', ?, TRUE)",
                inv2, b2, new BigDecimal("650000.00"));

        jdbc.update("UPDATE invoice_items SET active = FALSE WHERE id = ?", item1);
        assertThat(jdbc.queryForObject("SELECT active_bill_id FROM invoice_items WHERE id = ?", Long.class, item1))
                .isNull();
        long item2 = fx.insertInvoiceItem(inv2, b2, "SERVICE", new BigDecimal("650000.00"), true);
        assertThat(jdbc.queryForObject("SELECT active_bill_id FROM invoice_items WHERE id = ?", Long.class, item2))
                .isEqualTo(b2);
    }

    @Test
    void financialPositiveAmountChecks_rejectZeroAndNegativeAcrossAllTables() {
        assertions.assertFinancialPositiveAmountChecks(fx.createBaseGraph("AMT", 2098, 2));
    }

    @Test
    void paymentsConstraints_enforceCkPaymentsOneTargetValidMethodsAndUniqueTargets() {
        BaseGraph g = fx.createBaseGraph("PAY", 2098, 3);
        BigDecimal ok = new BigDecimal("100000.00");
        String sql = "INSERT INTO payments (invoice_id, bill_id, resident_contribution_id, amount, method, payer_name, paid_at) VALUES (?, ?, ?, ?, ?, 'TST', ?)";

        fx.assertViolatesCheckNamed("ck_payments_one_target", sql, null, null, null, ok, "CASH", SAMPLE_TS);
        fx.assertViolatesCheckNamed("ck_payments_one_target", sql, g.invoiceId(), g.billId(), null, ok, "CASH", SAMPLE_TS);
        fx.assertViolatesCheckNamed("ck_payments_one_target", sql, g.invoiceId(), null, g.residentContributionId(), ok, "CASH", SAMPLE_TS);
        fx.assertViolatesCheckNamed("ck_payments_one_target", sql, null, g.billId(), g.residentContributionId(), ok, "CASH", SAMPLE_TS);
        fx.assertViolatesCheckNamed("ck_payments_one_target", sql, g.invoiceId(), g.billId(), g.residentContributionId(), ok, "CASH", SAMPLE_TS);
        fx.assertViolatesCheck(sql, g.invoiceId(), null, null, ok, "UNKNOWN_METHOD", SAMPLE_TS);

        assertThat(fx.insertPayment(g.invoiceId(), null, null, ok, "CASH")).isPositive();
        assertThat(fx.insertPayment(null, g.billId(), null, ok, "BANK_TRANSFER")).isPositive();
        assertThat(fx.insertPayment(null, null, g.residentContributionId(), ok, "CASH")).isPositive();

        fx.assertViolates(sql, g.invoiceId(), null, null, ok, "CASH", SAMPLE_TS);
        fx.assertViolates(sql, null, g.billId(), null, ok, "CASH", SAMPLE_TS);
        fx.assertViolates(sql, null, null, g.residentContributionId(), ok, "CASH", SAMPLE_TS);
    }

    @Test
    void paymentReferencesConstraints_enforceCkRefsOneTargetRfPrefixAndUniqueCode() {
        BaseGraph g = fx.createBaseGraph("REF", 2098, 4);
        String sql = "INSERT INTO payment_references (code, invoice_id, bill_id, resident_contribution_id) VALUES (?, ?, ?, ?)";

        fx.assertViolatesCheckNamed("ck_refs_one_target", sql, "RFTST000", null, null, null);
        fx.assertViolatesCheckNamed("ck_refs_one_target", sql, "RFTST001", g.invoiceId(), g.billId(), null);
        fx.assertViolatesCheckNamed("ck_refs_one_target", sql, "RFTST002", null, g.billId(), g.residentContributionId());
        fx.assertViolatesCheckNamed("ck_refs_one_target", sql, "RFTST003", g.invoiceId(), g.billId(), g.residentContributionId());
        fx.assertViolatesCheck(sql, "INV-TST-01", g.invoiceId(), null, null);
        fx.assertViolatesCheck(sql, "https://qr.example/1.png", g.invoiceId(), null, null);

        assertThat(fx.insertPaymentRef("RFTSTINV1", g.invoiceId(), null, null)).isPositive();
        assertThat(fx.insertPaymentRef("RFTSTBILL1", null, g.billId(), null)).isPositive();
        assertThat(fx.insertPaymentRef("RFTSTRC1", null, null, g.residentContributionId())).isPositive();

        long bill2 = fx.insertBill(g.householdId(), g.apartmentId(), g.periodId(), g.waterFeeId(),
                new BigDecimal("50000.00"), "UNPAID", LocalDate.of(2098, 4, 15), "TST-REF-A", null, null);
        fx.assertViolates(sql, "RFTSTINV1", null, bill2, null);
        fx.assertViolates(sql, "RFTSTINV2", g.invoiceId(), null, null);
    }

    @Test
    void domainDateRangeCancelMetadataAndEnumChecks_rejectInvalidRows() {
        assertions.assertDomainDateCancelAndEnumChecks(fx.createBaseGraph("CHK", 2098, 5));
    }

    @Test
    void transferFormerHeadOfEndedHousehold_toNewActiveHousehold_succeeds() {
        long floorId = fx.requireSeededFloorId(8);
        long aptA = fx.insertApartment(floorId, "TST-XFER-A", new BigDecimal("65.00"), "STANDARD", "VACANT");
        long aptB = fx.insertApartment(floorId, "TST-XFER-B", new BigDecimal("75.00"), "STANDARD", "OCCUPIED");
        long hhA = fx.insertHousehold(aptA, "TST-HO-XA", "ACTIVE", LocalDate.of(2026, 10, 1), null);
        long resX = fx.insertResident(hhA, "TST Old Head X", "TST-ID-XFER");
        jdbc.update("UPDATE households SET head_resident_id = ?, status = 'ENDED', end_date = ? WHERE id = ?",
                resX, LocalDate.of(2026, 11, 30), hhA);

        long hhB = fx.insertHousehold(aptB, "TST-HO-XB", "ACTIVE", LocalDate.of(2026, 12, 1), null);
        long actor = fx.insertUser("TST-xfer-actor", "tst-xfer@bluemoon.local", null);

        jdbc.update("UPDATE residents SET household_id = ? WHERE id = ?", hhB, resX);
        long changeId = fx.insertId(
                """
                INSERT INTO residency_changes
                  (resident_id, from_household_id, to_household_id, recorded_by, type, effective_date, reason)
                VALUES (?, ?, ?, ?, 'TRANSFER', ?, 'TST transfer former head')
                """,
                resX, hhA, hhB, actor, LocalDate.of(2026, 12, 1));

        assertThat(changeId).isPositive();
        assertThat(jdbc.queryForObject("SELECT household_id FROM residents WHERE id = ?", Long.class, resX))
                .isEqualTo(hhB);
        assertThat(jdbc.queryForObject("SELECT head_resident_id FROM households WHERE id = ?", Long.class, hhA))
                .isEqualTo(resX);
    }

    @Test
    void coreUniqueKeysAndRestrictForeignKeys_rejectDuplicatesOrphansAndParentDeletes() {
        assertions.assertCoreUniquesAndRestrictForeignKeys(fx.createBaseGraph("UK", 2098, 6));
    }
}
