package vn.bluemoon;

import static org.assertj.core.api.Assertions.assertThat;
import static vn.bluemoon.SchemaConstraintTestFixture.DUMMY_HASH;
import static vn.bluemoon.SchemaConstraintTestFixture.SAMPLE_TS;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import vn.bluemoon.SchemaConstraintTestFixture.BaseGraph;

/**
 * Package-private SQL assertion groups supporting {@link SchemaConstraintIT}
 * to keep every test source file strictly under 300 lines.
 */
class SchemaConstraintAssertions {

    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final BigDecimal NEG = new BigDecimal("-5.00");
    private static final LocalDate D1 = LocalDate.of(2099, 1, 1);

    private final JdbcTemplate jdbc;
    private final SchemaConstraintTestFixture fx;

    SchemaConstraintAssertions(JdbcTemplate jdbc, SchemaConstraintTestFixture fx) {
        this.jdbc = jdbc;
        this.fx = fx;
    }

    void assertFinancialPositiveAmountChecks(BaseGraph g) {
        for (BigDecimal bad : List.of(ZERO, NEG)) {
            fx.assertViolatesCheck(
                    "INSERT INTO apartments (floor_id, code, area, type, status) VALUES (?, ?, ?, 'STANDARD', 'VACANT')",
                    g.floorId(), "TST-AREA-" + bad, bad);
            fx.assertViolatesCheck(
                    "INSERT INTO fee_rates (fee_type_id, apartment_type, unit_price, effective_from) VALUES (?, 'KIOT', ?, ?)",
                    g.serviceFeeId(), bad, LocalDate.of(2098, 2, 1));
            fx.assertViolatesCheck(
                    """
                    INSERT INTO bills
                      (household_id, apartment_id, collection_period_id, fee_type_id, amount, status, due_date, apartment_code)
                    VALUES (?, ?, ?, ?, ?, 'UNPAID', ?, 'TST-AMT-A')
                    """,
                    g.householdId(), g.apartmentId(), g.periodId(), g.waterFeeId(), bad, LocalDate.of(2098, 2, 15));
            fx.assertViolatesCheck(
                    """
                    INSERT INTO invoices
                      (household_id, apartment_id, number, total_amount, status, due_date, apartment_code, head_name)
                    VALUES (?, ?, ?, ?, 'UNPAID', ?, 'TST-AMT-A', 'TST')
                    """,
                    g.householdId(), g.apartmentId(), "TST-INVBAD-" + bad, bad, LocalDate.of(2098, 2, 15));
            fx.assertViolatesCheck(
                    "INSERT INTO invoice_items (invoice_id, bill_id, fee_type_code, amount) VALUES (?, ?, 'SERVICE', ?)",
                    g.invoiceId(), g.billId(), bad);
            fx.assertViolatesCheck(
                    """
                    INSERT INTO resident_contributions
                      (contribution_id, household_id, amount, payer_name, status)
                    VALUES (?, ?, ?, 'TST', 'PENDING')
                    """,
                    g.contributionId(), g.householdId(), bad);
            fx.assertViolatesCheck(
                    "INSERT INTO payments (invoice_id, amount, method, payer_name, paid_at) VALUES (?, ?, 'CASH', 'TST', ?)",
                    g.invoiceId(), bad, SAMPLE_TS);
            fx.assertViolatesCheck(
                    """
                    INSERT INTO contributions
                      (contribution_type_id, title, start_date, end_date, target_amount, current_amount, status)
                    VALUES (?, 'TST-BadTarget', ?, ?, ?, 0, 'ACTIVE')
                    """,
                    g.contribTypeId(), D1, D1.plusDays(10), bad);
        }

        fx.assertViolatesCheck(
                """
                INSERT INTO contributions
                  (contribution_type_id, title, start_date, end_date, target_amount, current_amount, status)
                VALUES (?, 'TST-NegCur', ?, ?, NULL, ?, 'ACTIVE')
                """,
                g.contribTypeId(), D1, D1.plusDays(10), NEG);
        assertThat(fx.insertContribution(g.contribTypeId(), "TST-NullTarget", D1, D1.plusDays(10), null, ZERO))
                .isPositive();
    }

    void assertDomainDateCancelAndEnumChecks(BaseGraph g) {
        fx.assertViolatesCheck("INSERT INTO floors (number, type) VALUES (0, 'KIOT')");
        fx.assertViolatesCheck("INSERT INTO floors (number, type) VALUES (31, 'PENTHOUSE')");
        fx.assertViolatesCheck("INSERT INTO floors (number, type) VALUES (20, 'BASEMENT')");
        fx.assertViolatesCheck("INSERT INTO collection_periods (year, month, due_date) VALUES (2098, 0, ?)", D1);
        fx.assertViolatesCheck("INSERT INTO collection_periods (year, month, due_date) VALUES (2098, 13, ?)", D1);
        fx.assertViolatesCheck("INSERT INTO collection_periods (year, month, due_date) VALUES (1999, 1, ?)", D1);
        fx.assertViolatesCheck("INSERT INTO collection_periods (year, month, due_date) VALUES (2101, 1, ?)", D1);
        fx.assertViolatesCheck("INSERT INTO fee_rates (fee_type_id, unit_price, effective_from) VALUES (?, 10000.00, ?)",
                g.serviceFeeId(), LocalDate.of(2098, 5, 15));

        fx.assertViolatesCheck("UPDATE bills SET status = 'CANCELLED', cancel_reason = NULL, cancelled_at = ? WHERE id = ?",
                SAMPLE_TS, g.billId());
        fx.assertViolatesCheck("UPDATE bills SET status = 'CANCELLED', cancel_reason = 'TST', cancelled_at = NULL WHERE id = ?",
                g.billId());
        fx.assertViolatesCheck("UPDATE invoices SET status = 'CANCELLED', cancel_reason = NULL, cancelled_at = ? WHERE id = ?",
                SAMPLE_TS, g.invoiceId());
        fx.assertViolatesCheck("UPDATE invoices SET status = 'CANCELLED', cancel_reason = 'TST', cancelled_at = NULL WHERE id = ?",
                g.invoiceId());

        fx.assertViolatesCheck(
                "INSERT INTO households (apartment_id, code, status, start_date, end_date) VALUES (?, 'TST-BAD-D', 'ENDED', ?, ?)",
                g.apartmentId(), LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 1));
        fx.assertViolatesCheck(
                "INSERT INTO households (apartment_id, code, status, start_date, end_date) VALUES (?, 'TST-BAD-E', 'ENDED', ?, NULL)",
                g.apartmentId(), LocalDate.of(2026, 12, 1));
        fx.assertViolatesCheck(
                "INSERT INTO vehicles (household_id, plate, type, registered_from, registered_to, status) VALUES (?, 'TST-V-D', 'CAR', ?, ?, 'CANCELLED')",
                g.householdId(), LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 1));
        fx.assertViolatesCheck(
                "INSERT INTO vehicles (household_id, plate, type, registered_from, registered_to, status) VALUES (?, 'TST-V-C', 'CAR', ?, NULL, 'CANCELLED')",
                g.householdId(), LocalDate.of(2026, 12, 1));
        fx.assertViolatesCheck(
                "INSERT INTO temporary_residences (resident_id, household_id, from_date, to_date, permanent_address, reason, status) VALUES (?, ?, ?, ?, 'HN', 'TST', 'ACTIVE')",
                g.residentId(), g.householdId(), LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 1));
        fx.assertViolatesCheck(
                "INSERT INTO temporary_absences (resident_id, from_date, to_date, destination, reason, status) VALUES (?, ?, ?, 'DN', 'TST', 'ACTIVE')",
                g.residentId(), LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 1));
        fx.assertViolatesCheck(
                "INSERT INTO contributions (contribution_type_id, title, start_date, end_date, status) VALUES (?, 'TST-BadDates', ?, ?, 'ACTIVE')",
                g.contribTypeId(), LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 1));
        fx.assertViolatesCheck(
                "INSERT INTO apartments (floor_id, code, area, type, status) VALUES (?, 'TST-RENT', 65.00, 'STANDARD', 'RENT')",
                g.floorId());
        fx.assertViolatesCheck(
                "INSERT INTO users (username, password_hash, full_name, email, phone, role, status) VALUES ('TST-super', ?, 'TST', 'tst-sup@bluemoon.local', '0900000000', 'SUPER', 'ACTIVE')",
                DUMMY_HASH);
    }

    void assertCoreUniquesAndRestrictForeignKeys(BaseGraph g) {
        fx.assertViolates(
                "INSERT INTO users (username, password_hash, full_name, email, phone, role, status) VALUES ('TST-u-UK', ?, 'TST', 'tst-u2@bluemoon.local', '0900000001', 'USER', 'ACTIVE')",
                DUMMY_HASH);
        fx.assertViolates(
                "INSERT INTO users (username, password_hash, full_name, email, phone, role, status) VALUES ('TST-u-UK2', ?, 'TST', 'tst-uk@bluemoon.local', '0900000001', 'USER', 'ACTIVE')",
                DUMMY_HASH);
        fx.assertViolates(
                "INSERT INTO users (username, password_hash, full_name, email, phone, role, status, resident_id) VALUES ('TST-u-UK3', ?, 'TST', 'tst-u3@bluemoon.local', '0900000001', 'USER', 'ACTIVE', ?)",
                DUMMY_HASH, g.residentId());
        assertThat(fx.insertUser("TST-u-null1", "tst-null1@bluemoon.local", null)).isPositive();
        assertThat(fx.insertUser("TST-u-null2", "tst-null2@bluemoon.local", null)).isPositive();

        jdbc.update("UPDATE apartments SET deleted = TRUE WHERE id = ?", g.apartmentId());
        fx.assertViolates(
                "INSERT INTO apartments (floor_id, code, area, type, status) VALUES (?, 'TST-UK-A', 65.00, 'STANDARD', 'VACANT')",
                g.floorId());
        fx.assertViolates(
                "INSERT INTO residents (household_id, full_name, date_of_birth, gender, identity_number, relationship_to_head, residence_type, status) VALUES (?, 'TST Dup', ?, 'MALE', 'TST-ID-UK', 'CON', 'PERMANENT', 'ACTIVE')",
                g.householdId(), LocalDate.of(2000, 1, 1));
        assertThat(fx.insertResident(g.householdId(), "TST NullId 1", null)).isPositive();
        assertThat(fx.insertResident(g.householdId(), "TST NullId 2", null)).isPositive();

        jdbc.update("UPDATE contribution_types SET deleted = TRUE WHERE id = ?", g.contribTypeId());
        fx.assertViolates("INSERT INTO contribution_types (name) VALUES ('TST-Fund-UK')");
        fx.assertViolates("INSERT INTO collection_periods (year, month, due_date) VALUES (2098, 6, ?)",
                LocalDate.of(2098, 6, 15));
        fx.assertViolates(
                "INSERT INTO invoices (household_id, apartment_id, number, total_amount, status, due_date, apartment_code, head_name) VALUES (?, ?, 'TST-INV-UK', 100000.00, 'UNPAID', ?, 'TST-UK-A', 'TST')",
                g.householdId(), g.apartmentId(), LocalDate.of(2098, 6, 15));
        fx.assertViolates(
                "INSERT INTO resident_contributions (contribution_id, household_id, amount, payer_name, status, idempotency_key) VALUES (?, ?, 50000.00, 'TST', 'PENDING', 'TST-IDEM-UK')",
                g.contributionId(), g.householdId());
        assertThat(fx.insertResidentContribution(g.contributionId(), g.householdId(), null,
                new BigDecimal("50000.00"), "TST", "PENDING", null)).isPositive();
        assertThat(fx.insertResidentContribution(g.contributionId(), g.householdId(), null,
                new BigDecimal("50000.00"), "TST", "PENDING", null)).isPositive();

        long badId = -999999L;
        fx.assertViolates(
                "INSERT INTO apartments (floor_id, code, area, type, status) VALUES (?, 'TST-ORPHAN', 65.00, 'STANDARD', 'VACANT')",
                badId);
        fx.assertViolates(
                "INSERT INTO households (apartment_id, code, status, start_date) VALUES (?, 'TST-HO-ORPH', 'ACTIVE', ?)",
                badId, D1);
        fx.assertViolates(
                "INSERT INTO residents (household_id, full_name, date_of_birth, gender, relationship_to_head, residence_type, status) VALUES (?, 'TST Orph', ?, 'MALE', 'CON', 'PERMANENT', 'ACTIVE')",
                badId, LocalDate.of(2000, 1, 1));
        fx.assertViolates(
                "INSERT INTO users (username, password_hash, full_name, email, phone, role, status, resident_id) VALUES ('TST-u-orph', ?, 'TST', 'tst-orph@bluemoon.local', '0900000001', 'USER', 'ACTIVE', ?)",
                DUMMY_HASH, badId);
        fx.assertViolates(
                "INSERT INTO bills (household_id, apartment_id, collection_period_id, fee_type_id, amount, status, due_date, apartment_code) VALUES (?, ?, ?, ?, 100000.00, 'UNPAID', ?, 'TST-UK-A')",
                g.householdId(), g.apartmentId(), badId, g.waterFeeId(), D1);
        fx.assertViolates(
                "INSERT INTO payments (invoice_id, amount, method, payer_name, paid_at) VALUES (?, 100000.00, 'CASH', 'TST', ?)",
                badId, SAMPLE_TS);
        fx.assertViolates(
                "INSERT INTO audit_logs (actor_user_id, action, entity_type) VALUES (?, 'TST_ACT', 'USER')", badId);
        fx.assertViolates("DELETE FROM households WHERE id = ?", g.householdId());
    }
}
