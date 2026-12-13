package vn.bluemoon.billing.repository;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.bluemoon.billing.entity.Bill;
import vn.bluemoon.billing.entity.BillStatus;
import vn.bluemoon.fee.entity.FeeTypeCode;

public interface BillRepository extends JpaRepository<Bill, Long> {

    @Query(
            value = """
                    SELECT b FROM Bill b
                    JOIN FETCH b.collectionPeriod cp
                    JOIN FETCH b.feeType ft
                    JOIN FETCH b.apartment a
                    WHERE (:collectionPeriodId IS NULL OR cp.id = :collectionPeriodId)
                      AND (:year IS NULL OR cp.year = :year)
                      AND (:month IS NULL OR cp.month = :month)
                      AND (:feeTypeCode IS NULL OR ft.code = :feeTypeCode)
                      AND (:householdId IS NULL OR b.household.id = :householdId)
                      AND (:apartmentId IS NULL OR a.id = :apartmentId)
                      AND (:apartmentCode IS NULL OR b.apartmentCode = :apartmentCode)
                      AND (:status IS NULL OR b.status = :status)
                      AND (:overdueOnly = false OR (b.status = vn.bluemoon.billing.entity.BillStatus.UNPAID
                          AND b.dueDate < :today))
                    """,
            countQuery = """
                    SELECT COUNT(b) FROM Bill b
                    JOIN b.collectionPeriod cp
                    JOIN b.feeType ft
                    JOIN b.apartment a
                    WHERE (:collectionPeriodId IS NULL OR cp.id = :collectionPeriodId)
                      AND (:year IS NULL OR cp.year = :year)
                      AND (:month IS NULL OR cp.month = :month)
                      AND (:feeTypeCode IS NULL OR ft.code = :feeTypeCode)
                      AND (:householdId IS NULL OR b.household.id = :householdId)
                      AND (:apartmentId IS NULL OR a.id = :apartmentId)
                      AND (:apartmentCode IS NULL OR b.apartmentCode = :apartmentCode)
                      AND (:status IS NULL OR b.status = :status)
                      AND (:overdueOnly = false OR (b.status = vn.bluemoon.billing.entity.BillStatus.UNPAID
                          AND b.dueDate < :today))
                    """)
    Page<Bill> search(
            @Param("collectionPeriodId") Long collectionPeriodId,
            @Param("year") Short year,
            @Param("month") Byte month,
            @Param("feeTypeCode") FeeTypeCode feeTypeCode,
            @Param("householdId") Long householdId,
            @Param("apartmentId") Long apartmentId,
            @Param("apartmentCode") String apartmentCode,
            @Param("status") BillStatus status,
            @Param("overdueOnly") boolean overdueOnly,
            @Param("today") LocalDate today,
            Pageable pageable);

    /**
     * Counts non-cancelled bills for a single (apartment, period, feeType) tuple.
     *
     * <p>For batch billing generation, prefer loading existing non-cancelled bills once via
     * {@link #findAllByCollectionPeriodIdAndStatusNotOrderByIdAsc} and matching in memory rather
     * than calling this method inside a loop.
     */
    @Query("""
            SELECT COUNT(b) FROM Bill b
            WHERE b.apartment.id = :apartmentId
              AND b.collectionPeriod.id = :collectionPeriodId
              AND b.feeType.id = :feeTypeId
              AND b.status <> vn.bluemoon.billing.entity.BillStatus.CANCELLED
            """)
    long countNonCancelled(
            @Param("apartmentId") Long apartmentId,
            @Param("collectionPeriodId") Long collectionPeriodId,
            @Param("feeTypeId") Long feeTypeId);

    List<Bill> findAllByCollectionPeriodIdAndStatusNotOrderByIdAsc(Long collectionPeriodId, BillStatus status);

    List<Bill> findAllByHouseholdIdAndStatusOrderByIdAsc(Long householdId, BillStatus status);

    @Query("""
            SELECT DISTINCT b.household.id FROM Bill b
            WHERE b.collectionPeriod.id = :collectionPeriodId
              AND b.status <> :excludedStatus
            ORDER BY b.household.id ASC
            """)
    List<Long> findDistinctHouseholdIdsByCollectionPeriodIdAndStatusNot(
            @Param("collectionPeriodId") Long collectionPeriodId,
            @Param("excludedStatus") BillStatus excludedStatus);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Bill b WHERE b.id = :id")
    Optional<Bill> findByIdForUpdate(@Param("id") Long id);

    /**
     * Acquires pessimistic write locks on all specified bills in ascending ID order to prevent deadlocks.
     * Callers must ensure {@code ids} is non-null and non-empty.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Bill b WHERE b.id IN :ids ORDER BY b.id ASC")
    List<Bill> findAllByIdInForUpdateOrderByIdAsc(@Param("ids") Collection<Long> ids);
}
