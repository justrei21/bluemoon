package vn.bluemoon.statistics.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import vn.bluemoon.billing.entity.Bill;

/**
 * Read-only statistics queries on Bill.
 * Uses Bill entity but only via SELECT — no write operations.
 */
public interface StatisticsRepository extends Repository<Bill, Long> {

    @Query("""
            SELECT COALESCE(SUM(b.amount), 0) FROM Bill b
            WHERE b.collectionPeriod.id = :periodId
              AND b.status <> vn.bluemoon.billing.entity.BillStatus.CANCELLED
            """)
    BigDecimal sumDueByPeriod(@Param("periodId") Long periodId);

    @Query("""
            SELECT COALESCE(SUM(b.amount), 0) FROM Bill b
            WHERE b.collectionPeriod.id = :periodId
              AND b.status = vn.bluemoon.billing.entity.BillStatus.PAID
            """)
    BigDecimal sumPaidByPeriod(@Param("periodId") Long periodId);

    @Query("""
            SELECT COALESCE(SUM(b.amount), 0) FROM Bill b
            WHERE b.collectionPeriod.id = :periodId
              AND b.status = vn.bluemoon.billing.entity.BillStatus.UNPAID
            """)
    BigDecimal sumUnpaidByPeriod(@Param("periodId") Long periodId);

    @Query("""
            SELECT COALESCE(SUM(b.amount), 0) FROM Bill b
            WHERE b.collectionPeriod.id = :periodId
              AND b.status = vn.bluemoon.billing.entity.BillStatus.UNPAID
              AND b.dueDate < :today
            """)
    BigDecimal sumOverdueByPeriod(@Param("periodId") Long periodId, @Param("today") LocalDate today);
}
