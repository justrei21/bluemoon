package vn.bluemoon;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;

/**
 * Pure-JDBC SQL fixture builder for {@link SchemaConstraintIT}.
 * Uses {@code TST-} prefixes and never mutates seeded rows from N2-1.
 */
class SchemaConstraintTestFixture {

    static final Timestamp SAMPLE_TS = Timestamp.valueOf(LocalDateTime.of(2099, 1, 10, 12, 0));
    static final String DUMMY_HASH = "$2a$10$dummyhashfortestingonly000000000000000000000000000000";

    private final JdbcTemplate jdbc;

    SchemaConstraintTestFixture(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    record BaseGraph(
            long floorId,
            long apartmentId,
            long householdId,
            long residentId,
            long userId,
            long periodId,
            long serviceFeeId,
            long waterFeeId,
            long billId,
            long invoiceId,
            long contribTypeId,
            long contributionId,
            long residentContributionId) {
    }

    BaseGraph createBaseGraph(String tag, int periodYear, int periodMonth) {
        long floorId = requireSeededFloorId(6);
        long aptId = insertApartment(floorId, "TST-" + tag + "-A", new BigDecimal("65.00"), "STANDARD", "OCCUPIED");
        long hhId = insertHousehold(aptId, "TST-HO-" + tag, "ACTIVE", LocalDate.of(2026, 11, 1), null);
        long resId = insertResident(hhId, "TST Res " + tag, "TST-ID-" + tag);
        long userId = insertUser("TST-u-" + tag, "tst-" + tag.toLowerCase() + "@bluemoon.local", resId);
        long periodId = insertPeriod(periodYear, periodMonth, LocalDate.of(periodYear, periodMonth, 15));
        long serviceFeeId = requireSeededFeeTypeId("SERVICE");
        long waterFeeId = requireSeededFeeTypeId("WATER");
        long billId = insertBill(hhId, aptId, periodId, serviceFeeId, new BigDecimal("650000.00"),
                "UNPAID", LocalDate.of(periodYear, periodMonth, 15), "TST-" + tag + "-A", null, null);
        long invoiceId = insertInvoice(hhId, aptId, "TST-INV-" + tag, new BigDecimal("650000.00"),
                "UNPAID", LocalDate.of(periodYear, periodMonth, 15), "TST-" + tag + "-A", "TST Res " + tag, null, null);
        long contribTypeId = insertContributionType("TST-Fund-" + tag);
        long contribId = insertContribution(contribTypeId, "TST-Camp-" + tag,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), new BigDecimal("1000000.00"), BigDecimal.ZERO);
        long rcId = insertResidentContribution(contribId, hhId, resId, new BigDecimal("200000.00"),
                "TST Res " + tag, "PENDING", "TST-IDEM-" + tag);
        return new BaseGraph(floorId, aptId, hhId, resId, userId, periodId,
                serviceFeeId, waterFeeId, billId, invoiceId, contribTypeId, contribId, rcId);
    }

    long requireSeededFloorId(int floorNumber) {
        List<Long> ids = jdbc.queryForList("SELECT id FROM floors WHERE number = ?", Long.class, floorNumber);
        if (ids.isEmpty()) {
            throw new IllegalStateException("Expected seeded floor " + floorNumber + " to exist");
        }
        return ids.get(0);
    }

    long requireSeededFeeTypeId(String code) {
        List<Long> ids = jdbc.queryForList("SELECT id FROM fee_types WHERE code = ?", Long.class, code);
        if (ids.isEmpty()) {
            throw new IllegalStateException("Expected seeded fee_type " + code + " to exist");
        }
        return ids.get(0);
    }

    long insertApartment(long floorId, String code, BigDecimal area, String type, String status) {
        return insertId(
                "INSERT INTO apartments (floor_id, code, area, type, status) VALUES (?, ?, ?, ?, ?)",
                floorId, code, area, type, status);
    }

    long insertHousehold(long apartmentId, String code, String status, LocalDate startDate, LocalDate endDate) {
        return insertId(
                "INSERT INTO households (apartment_id, code, status, start_date, end_date) VALUES (?, ?, ?, ?, ?)",
                apartmentId, code, status, startDate, endDate);
    }

    long insertResident(long householdId, String fullName, String identityNumber) {
        return insertId(
                """
                INSERT INTO residents
                  (household_id, full_name, date_of_birth, gender, identity_number,
                   relationship_to_head, residence_type, status)
                VALUES (?, ?, ?, 'MALE', ?, 'CHU_HO', 'PERMANENT', 'ACTIVE')
                """,
                householdId, fullName, LocalDate.of(1990, 1, 1), identityNumber);
    }

    long insertUser(String username, String email, Long residentId) {
        return insertId(
                """
                INSERT INTO users (username, password_hash, full_name, email, phone, role, status, resident_id)
                VALUES (?, ?, 'TST User', ?, '0900000099', 'USER', 'ACTIVE', ?)
                """,
                username, DUMMY_HASH, email, residentId);
    }

    long insertVehicle(long householdId, String plate, String type, LocalDate from, LocalDate to, String status) {
        return insertId(
                """
                INSERT INTO vehicles (household_id, plate, type, registered_from, registered_to, status)
                VALUES (?, ?, ?, ?, ?, ?)
                """,
                householdId, plate, type, from, to, status);
    }

    long insertPeriod(int year, int month, LocalDate dueDate) {
        return insertId(
                "INSERT INTO collection_periods (year, month, due_date) VALUES (?, ?, ?)",
                year, month, dueDate);
    }

    long insertFeeRate(long feeTypeId, String apartmentType, BigDecimal unitPrice, LocalDate effectiveFrom) {
        return insertId(
                "INSERT INTO fee_rates (fee_type_id, apartment_type, unit_price, effective_from) VALUES (?, ?, ?, ?)",
                feeTypeId, apartmentType, unitPrice, effectiveFrom);
    }

    long insertBill(
            long householdId, long apartmentId, long periodId, long feeTypeId, BigDecimal amount,
            String status, LocalDate dueDate, String aptCode, String cancelReason, Timestamp cancelledAt) {
        return insertId(
                """
                INSERT INTO bills
                  (household_id, apartment_id, collection_period_id, fee_type_id, amount, status,
                   due_date, apartment_code, cancel_reason, cancelled_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                householdId, apartmentId, periodId, feeTypeId, amount, status,
                dueDate, aptCode, cancelReason, cancelledAt);
    }

    long insertInvoice(
            long householdId, long apartmentId, String number, BigDecimal totalAmount, String status,
            LocalDate dueDate, String aptCode, String headName, String cancelReason, Timestamp cancelledAt) {
        return insertId(
                """
                INSERT INTO invoices
                  (household_id, apartment_id, number, total_amount, status, due_date,
                   apartment_code, head_name, cancel_reason, cancelled_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                householdId, apartmentId, number, totalAmount, status, dueDate,
                aptCode, headName, cancelReason, cancelledAt);
    }

    long insertInvoiceItem(long invoiceId, long billId, String feeTypeCode, BigDecimal amount, boolean active) {
        return insertId(
                """
                INSERT INTO invoice_items (invoice_id, bill_id, fee_type_code, amount, active)
                VALUES (?, ?, ?, ?, ?)
                """,
                invoiceId, billId, feeTypeCode, amount, active);
    }

    long insertContributionType(String name) {
        return insertId("INSERT INTO contribution_types (name) VALUES (?)", name);
    }

    long insertContribution(
            long typeId, String title, LocalDate start, LocalDate end, BigDecimal target, BigDecimal current) {
        return insertId(
                """
                INSERT INTO contributions
                  (contribution_type_id, title, start_date, end_date, target_amount, current_amount, status)
                VALUES (?, ?, ?, ?, ?, ?, 'ACTIVE')
                """,
                typeId, title, start, end, target, current);
    }

    long insertResidentContribution(
            long contribId, long householdId, Long residentId, BigDecimal amount,
            String payerName, String status, String idempotencyKey) {
        return insertId(
                """
                INSERT INTO resident_contributions
                  (contribution_id, household_id, resident_id, amount, payer_name, status, idempotency_key)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                contribId, householdId, residentId, amount, payerName, status, idempotencyKey);
    }

    long insertPayment(Long invoiceId, Long billId, Long rcId, BigDecimal amount, String method) {
        return insertId(
                """
                INSERT INTO payments
                  (invoice_id, bill_id, resident_contribution_id, amount, method, payer_name, paid_at)
                VALUES (?, ?, ?, ?, ?, 'TST Payer', ?)
                """,
                invoiceId, billId, rcId, amount, method, SAMPLE_TS);
    }

    long insertPaymentRef(String code, Long invoiceId, Long billId, Long rcId) {
        return insertId(
                """
                INSERT INTO payment_references (code, invoice_id, bill_id, resident_contribution_id)
                VALUES (?, ?, ?, ?)
                """,
                code, invoiceId, billId, rcId);
    }

    long insertId(String sql, Object... args) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.length; i++) {
                ps.setObject(i + 1, args[i]);
            }
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("Expected generated key for SQL: " + sql);
        }
        return key.longValue();
    }

    void assertViolates(String sql, Object... args) {
        assertThatThrownBy(() -> jdbc.update(sql, args))
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(ex -> assertThat(extractMysqlErrorCode(ex)).isIn(1062, 1451, 1452));
    }

    void assertViolatesCheck(String sql, Object... args) {
        assertViolatesCheckNamed(null, sql, args);
    }

    void assertViolatesCheckNamed(String expectedConstraintName, String sql, Object... args) {
        assertThatThrownBy(() -> jdbc.update(sql, args))
                .isInstanceOf(DataAccessException.class)
                .satisfies(ex -> {
                    assertThat(extractMysqlErrorCode(ex)).isEqualTo(3819);
                    if (expectedConstraintName != null) {
                        assertThat(ex.getMessage()).contains(expectedConstraintName);
                    }
                });
    }

    private static int extractMysqlErrorCode(Throwable ex) {
        Throwable cursor = ex;
        while (cursor != null) {
            if (cursor instanceof SQLException sqlEx) {
                return sqlEx.getErrorCode();
            }
            cursor = cursor.getCause();
        }
        throw new AssertionError("No SQLException cause found in " + ex, ex);
    }
}
