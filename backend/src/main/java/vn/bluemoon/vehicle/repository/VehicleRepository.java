package vn.bluemoon.vehicle.repository;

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
import vn.bluemoon.vehicle.entity.Vehicle;
import vn.bluemoon.vehicle.entity.VehicleStatus;
import vn.bluemoon.vehicle.entity.VehicleType;

public interface VehicleRepository extends JpaRepository<Vehicle, Long> {

    Optional<Vehicle> findByIdAndDeletedFalse(Long id);

    List<Vehicle> findAllByHouseholdIdAndDeletedFalseOrderByIdAsc(Long householdId);

    @Query("""
            SELECT v FROM Vehicle v
            JOIN FETCH v.household h
            JOIN FETCH h.apartment a
            WHERE h.id = :householdId
              AND v.deleted = false
            ORDER BY v.id ASC
            """)
    List<Vehicle> findAllWithHouseholdAndApartmentByHouseholdIdAndDeletedFalseOrderByIdAsc(
            @Param("householdId") Long householdId);

    /**
     * Checks existence by normalized plate across all statuses and soft-deleted rows (used by Seeder).
     */
    boolean existsByPlate(String plate);

    boolean existsByPlateAndStatusAndDeletedFalse(String plate, VehicleStatus status);

    @Query("SELECT v.household.id FROM Vehicle v WHERE v.id = :id AND v.deleted = false")
    Optional<Long> findHouseholdIdByIdAndDeletedFalse(@Param("id") Long id);

    @Query("""
            SELECT v FROM Vehicle v
            JOIN FETCH v.household h
            JOIN FETCH h.apartment a
            WHERE v.id = :id
              AND v.deleted = false
            """)
    Optional<Vehicle> findWithHouseholdAndApartmentByIdAndDeletedFalse(@Param("id") Long id);

    @Query(
            value = """
                    SELECT v FROM Vehicle v
                    JOIN FETCH v.household h
                    JOIN FETCH h.apartment a
                    WHERE v.deleted = false
                      AND (:householdId IS NULL OR h.id = :householdId)
                      AND (:apartmentCode IS NULL OR LOWER(a.code) LIKE LOWER(CONCAT('%', :apartmentCode, '%')))
                      AND (:type IS NULL OR v.type = :type)
                      AND (:status IS NULL OR v.status = :status)
                      AND (:plate IS NULL OR UPPER(v.plate) LIKE CONCAT('%', :plate, '%'))
                    """,
            countQuery = """
                    SELECT COUNT(v) FROM Vehicle v
                    JOIN v.household h
                    JOIN h.apartment a
                    WHERE v.deleted = false
                      AND (:householdId IS NULL OR h.id = :householdId)
                      AND (:apartmentCode IS NULL OR LOWER(a.code) LIKE LOWER(CONCAT('%', :apartmentCode, '%')))
                      AND (:type IS NULL OR v.type = :type)
                      AND (:status IS NULL OR v.status = :status)
                      AND (:plate IS NULL OR UPPER(v.plate) LIKE CONCAT('%', :plate, '%'))
                    """)
    Page<Vehicle> searchVehicles(
            @Param("householdId") Long householdId,
            @Param("apartmentCode") String apartmentCode,
            @Param("type") VehicleType type,
            @Param("status") VehicleStatus status,
            @Param("plate") String plate,
            Pageable pageable);

    @Query("""
            SELECT v FROM Vehicle v
            WHERE v.household.id = :householdId
              AND v.deleted = false
              AND v.registeredFrom <= :cutoffDate
              AND (v.registeredTo IS NULL OR v.registeredTo >= :cutoffDate)
            ORDER BY v.id ASC
            """)
    List<Vehicle> findEffectiveByHouseholdIdAtDate(
            @Param("householdId") Long householdId,
            @Param("cutoffDate") LocalDate cutoffDate);

    /**
     * Returns effective non-deleted vehicles for the given households on {@code cutoffDate}.
     * Callers must ensure {@code householdIds} is non-null and non-empty.
     */
    @Query("""
            SELECT v FROM Vehicle v
            WHERE v.household.id IN :householdIds
              AND v.deleted = false
              AND v.registeredFrom <= :cutoffDate
              AND (v.registeredTo IS NULL OR v.registeredTo >= :cutoffDate)
            ORDER BY v.household.id ASC, v.id ASC
            """)
    List<Vehicle> findEffectiveByHouseholdIdsAtDate(
            @Param("householdIds") Collection<Long> householdIds,
            @Param("cutoffDate") LocalDate cutoffDate);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM Vehicle v WHERE v.id = :id AND v.deleted = false")
    Optional<Vehicle> findByIdForUpdate(@Param("id") Long id);
}
