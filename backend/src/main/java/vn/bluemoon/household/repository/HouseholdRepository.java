package vn.bluemoon.household.repository;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;

public interface HouseholdRepository extends JpaRepository<Household, Long> {

    Optional<Household> findByIdAndDeletedFalse(Long id);

    Optional<Household> findByCodeAndDeletedFalse(String code);

    boolean existsByCode(String code);

    Optional<Household> findByApartmentIdAndStatusAndDeletedFalse(Long apartmentId, HouseholdStatus status);

    List<Household> findAllByApartmentIdAndDeletedFalseOrderByStartDateDesc(Long apartmentId);

    @Query("""
            SELECT h FROM Household h
            WHERE h.apartment.id = :apartmentId
              AND h.deleted = false
              AND h.startDate <= :cutoffDate
              AND (h.endDate IS NULL OR h.endDate >= :cutoffDate)
            ORDER BY h.startDate DESC, h.id DESC
            """)
    List<Household> findEffectiveByApartmentIdAtDate(
            @Param("apartmentId") Long apartmentId,
            @Param("cutoffDate") LocalDate cutoffDate);

    /**
     * Returns all non-deleted households effective on {@code cutoffDate} across all apartments
     * without filtering by apartment status; excluding {@code NOT_HANDED_OVER} apartments is
     * handled in {@code HouseholdQueryService}.
     */
    @Query("""
            SELECT h FROM Household h
            JOIN FETCH h.apartment a
            WHERE h.deleted = false
              AND h.startDate <= :cutoffDate
              AND (h.endDate IS NULL OR h.endDate >= :cutoffDate)
            ORDER BY h.id ASC
            """)
    List<Household> findAllEffectiveAtDate(@Param("cutoffDate") LocalDate cutoffDate);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT h FROM Household h WHERE h.id = :id AND h.deleted = false")
    Optional<Household> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT h FROM Household h WHERE h.apartment.id = :apartmentId AND h.status = vn.bluemoon.household.entity.HouseholdStatus.ACTIVE AND h.deleted = false")
    Optional<Household> findActiveByApartmentIdForUpdate(@Param("apartmentId") Long apartmentId);
}
