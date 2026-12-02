package vn.bluemoon.billing.repository;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.bluemoon.billing.entity.Bill;
import vn.bluemoon.billing.entity.BillStatus;

public interface BillRepository extends JpaRepository<Bill, Long> {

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
