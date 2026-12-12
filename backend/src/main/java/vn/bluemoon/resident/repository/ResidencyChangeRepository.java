package vn.bluemoon.resident.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.bluemoon.resident.entity.ResidencyChange;
import vn.bluemoon.resident.entity.ResidencyChangeType;

public interface ResidencyChangeRepository extends JpaRepository<ResidencyChange, Long> {

    List<ResidencyChange> findAllByResidentIdOrderByEffectiveDateDescIdDesc(Long residentId);

    List<ResidencyChange> findAllByFromHouseholdIdOrToHouseholdIdOrderByEffectiveDateDescIdDesc(
            Long fromHouseholdId, Long toHouseholdId);

    boolean existsByResidentIdAndEffectiveDateBefore(Long residentId, LocalDate date);

    @Query("""
            SELECT rc FROM ResidencyChange rc
            JOIN FETCH rc.resident r
            LEFT JOIN FETCH rc.fromHousehold fh
            LEFT JOIN FETCH rc.toHousehold th
            JOIN FETCH rc.recordedBy u
            WHERE rc.id = :id
            """)
    Optional<ResidencyChange> findWithDetailsById(@Param("id") Long id);

    @Query(
            value = """
                    SELECT rc FROM ResidencyChange rc
                    JOIN FETCH rc.resident r
                    LEFT JOIN FETCH rc.fromHousehold fh
                    LEFT JOIN FETCH fh.apartment fa
                    LEFT JOIN FETCH rc.toHousehold th
                    LEFT JOIN FETCH th.apartment ta
                    JOIN FETCH rc.recordedBy u
                    WHERE (:residentId IS NULL OR r.id = :residentId)
                      AND (:householdId IS NULL OR fh.id = :householdId OR th.id = :householdId)
                      AND (:apartmentId IS NULL OR fa.id = :apartmentId OR ta.id = :apartmentId)
                      AND (:type IS NULL OR rc.type = :type)
                      AND (:fromDate IS NULL OR rc.effectiveDate >= :fromDate)
                      AND (:toDate IS NULL OR rc.effectiveDate <= :toDate)
                    """,
            countQuery = """
                    SELECT COUNT(rc) FROM ResidencyChange rc
                    JOIN rc.resident r
                    LEFT JOIN rc.fromHousehold fh
                    LEFT JOIN fh.apartment fa
                    LEFT JOIN rc.toHousehold th
                    LEFT JOIN th.apartment ta
                    WHERE (:residentId IS NULL OR r.id = :residentId)
                      AND (:householdId IS NULL OR fh.id = :householdId OR th.id = :householdId)
                      AND (:apartmentId IS NULL OR fa.id = :apartmentId OR ta.id = :apartmentId)
                      AND (:type IS NULL OR rc.type = :type)
                      AND (:fromDate IS NULL OR rc.effectiveDate >= :fromDate)
                      AND (:toDate IS NULL OR rc.effectiveDate <= :toDate)
                    """)
    Page<ResidencyChange> searchResidencyChanges(
            @Param("residentId") Long residentId,
            @Param("householdId") Long householdId,
            @Param("apartmentId") Long apartmentId,
            @Param("type") ResidencyChangeType type,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            Pageable pageable);
}
