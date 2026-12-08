package vn.bluemoon.vehicle.repository;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.bluemoon.vehicle.entity.Vehicle;
import vn.bluemoon.vehicle.entity.VehicleStatus;

public interface VehicleRepository extends JpaRepository<Vehicle, Long> {

    Optional<Vehicle> findByIdAndDeletedFalse(Long id);

    List<Vehicle> findAllByHouseholdIdAndDeletedFalseOrderByIdAsc(Long householdId);

    /**
     * Checks existence by normalized plate across all statuses and soft-deleted rows (used by Seeder).
     */
    boolean existsByPlate(String plate);

    boolean existsByPlateAndStatusAndDeletedFalse(String plate, VehicleStatus status);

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
