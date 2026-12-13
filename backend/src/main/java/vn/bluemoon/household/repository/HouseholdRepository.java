package vn.bluemoon.household.repository;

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
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;

public interface HouseholdRepository extends JpaRepository<Household, Long> {

    Optional<Household> findByIdAndDeletedFalse(Long id);

    Optional<Household> findByCodeAndDeletedFalse(String code);

    boolean existsByCode(String code);

    boolean existsByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCaseAndIdNot(String code, Long id);

    Optional<Household> findByApartmentIdAndStatusAndDeletedFalse(Long apartmentId, HouseholdStatus status);

    List<Household> findAllByApartmentIdAndDeletedFalseOrderByStartDateDesc(Long apartmentId);

    @Query("SELECT h.apartment.id FROM Household h WHERE h.id = :id AND h.deleted = false")
    Optional<Long> findApartmentIdByIdAndDeletedFalse(@Param("id") Long id);

    @Query("""
            SELECT h FROM Household h
            WHERE h.apartment.id IN :apartmentIds
              AND h.status = vn.bluemoon.household.entity.HouseholdStatus.ACTIVE
              AND h.deleted = false
            """)
    List<Household> findAllActiveByApartmentIdIn(@Param("apartmentIds") Collection<Long> apartmentIds);

    @Query("""
            SELECT h FROM Household h
            JOIN FETCH h.apartment a
            JOIN FETCH a.floor f
            LEFT JOIN FETCH h.headResident hr
            WHERE h.id = :id
              AND h.deleted = false
            """)
    Optional<Household> findWithApartmentFloorAndHeadByIdAndDeletedFalse(@Param("id") Long id);

    @Query("""
            SELECT h FROM Household h
            JOIN FETCH h.apartment a
            LEFT JOIN FETCH h.headResident hr
            WHERE h.id = :id
              AND h.deleted = false
            """)
    Optional<Household> findWithDetailsByIdAndDeletedFalse(@Param("id") Long id);

    @Query(
            value = """
                    SELECT h FROM Household h
                    JOIN FETCH h.apartment a
                    LEFT JOIN FETCH h.headResident hr
                    WHERE h.deleted = false
                      AND (:apartmentId IS NULL OR a.id = :apartmentId)
                      AND (:status IS NULL OR h.status = :status)
                      AND (
                            :keyword IS NULL
                            OR LOWER(h.code) LIKE LOWER(CONCAT('%', :keyword, '%'))
                            OR LOWER(a.code) LIKE LOWER(CONCAT('%', :keyword, '%'))
                            OR (hr IS NOT NULL AND LOWER(hr.fullName) LIKE LOWER(CONCAT('%', :keyword, '%')))
                      )
                    """,
            countQuery = """
                    SELECT COUNT(h) FROM Household h
                    JOIN h.apartment a
                    LEFT JOIN h.headResident hr
                    WHERE h.deleted = false
                      AND (:apartmentId IS NULL OR a.id = :apartmentId)
                      AND (:status IS NULL OR h.status = :status)
                      AND (
                            :keyword IS NULL
                            OR LOWER(h.code) LIKE LOWER(CONCAT('%', :keyword, '%'))
                            OR LOWER(a.code) LIKE LOWER(CONCAT('%', :keyword, '%'))
                            OR (hr IS NOT NULL AND LOWER(hr.fullName) LIKE LOWER(CONCAT('%', :keyword, '%')))
                      )
                    """)
    Page<Household> searchHouseholds(
            @Param("apartmentId") Long apartmentId,
            @Param("status") HouseholdStatus status,
            @Param("keyword") String keyword,
            Pageable pageable);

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
