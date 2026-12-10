package vn.bluemoon.fee.repository;

import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.fee.entity.FeeRate;
import vn.bluemoon.fee.entity.FeeTypeCode;

public interface FeeRateRepository extends JpaRepository<FeeRate, Long> {

    /**
     * Checks existence for (feeTypeId, apartmentType, effectiveFrom) without filtering deleted records.
     * Supports {@code apartmentType == null} for general rates.
     */
    @Query("""
            SELECT CASE WHEN COUNT(fr) > 0 THEN true ELSE false END
            FROM FeeRate fr
            WHERE fr.feeType.id = :feeTypeId
              AND ((:apartmentType IS NULL AND fr.apartmentType IS NULL) OR fr.apartmentType = :apartmentType)
              AND fr.effectiveFrom = :effectiveFrom
            """)
    boolean existsByFeeTypeIdAndApartmentTypeAndEffectiveFrom(
            @Param("feeTypeId") Long feeTypeId,
            @Param("apartmentType") ApartmentType apartmentType,
            @Param("effectiveFrom") LocalDate effectiveFrom);

    boolean existsByFeeTypeIdAndApartmentTypeKeyAndEffectiveFrom(
            Long feeTypeId,
            String apartmentTypeKey,
            LocalDate effectiveFrom);

    /**
     * Returns the full history of rates for {@code feeTypeId} with {@code effectiveFrom <= cutoffDate}
     * ordered by {@code effectiveFrom DESC, id DESC}, including both apartment-specific rates and
     * general rates ({@code apartmentType IS NULL}).
     *
     * <p>The caller Service must select the latest rate per apartment type and prefer an exact
     * apartment type match over the general rate ({@code apartmentType == null}).
     */
    @Query("""
            SELECT fr FROM FeeRate fr
            WHERE fr.feeType.id = :feeTypeId
              AND fr.effectiveFrom <= :cutoffDate
            ORDER BY fr.effectiveFrom DESC, fr.id DESC
            """)
    List<FeeRate> findEffectiveByFeeTypeIdAtDate(
            @Param("feeTypeId") Long feeTypeId,
            @Param("cutoffDate") LocalDate cutoffDate);

    List<FeeRate> findAllByFeeTypeIdOrderByEffectiveFromDescIdDesc(Long feeTypeId);

    @Query(value = """
            SELECT fr FROM FeeRate fr
            JOIN FETCH fr.feeType feeType
            WHERE (:feeTypeCode IS NULL OR feeType.code = :feeTypeCode)
              AND (:apartmentType IS NULL OR fr.apartmentType = :apartmentType)
              AND (:effectiveAt IS NULL OR fr.effectiveFrom <= :effectiveAt)
            """,
            countQuery = """
            SELECT COUNT(fr) FROM FeeRate fr
            JOIN fr.feeType feeType
            WHERE (:feeTypeCode IS NULL OR feeType.code = :feeTypeCode)
              AND (:apartmentType IS NULL OR fr.apartmentType = :apartmentType)
              AND (:effectiveAt IS NULL OR fr.effectiveFrom <= :effectiveAt)
            """)
    Page<FeeRate> findFeeRateHistory(
            @Param("feeTypeCode") FeeTypeCode feeTypeCode,
            @Param("apartmentType") ApartmentType apartmentType,
            @Param("effectiveAt") LocalDate effectiveAt,
            Pageable pageable);
}
