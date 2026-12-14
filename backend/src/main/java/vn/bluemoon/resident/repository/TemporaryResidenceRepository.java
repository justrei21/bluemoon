package vn.bluemoon.resident.repository;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.bluemoon.resident.entity.TemporaryResidence;
import vn.bluemoon.resident.entity.TemporaryStayStatus;

public interface TemporaryResidenceRepository extends JpaRepository<TemporaryResidence, Long> {

    interface HeaderIds {
        Long getResidentId();

        Long getHouseholdId();
    }

    List<TemporaryResidence> findAllByResidentIdOrderByFromDateDescIdDesc(Long residentId);

    @Query("""
            SELECT tr FROM TemporaryResidence tr
            JOIN FETCH tr.resident r
            JOIN FETCH tr.household h
            JOIN FETCH h.apartment a
            WHERE h.id = :householdId
            ORDER BY tr.fromDate DESC, tr.id DESC
            """)
    List<TemporaryResidence> findAllWithDetailsByHouseholdIdOrderByFromDateDescIdDesc(
            @Param("householdId") Long householdId);

    @Query("""
            SELECT CASE WHEN COUNT(tr) > 0 THEN true ELSE false END
            FROM TemporaryResidence tr
            WHERE tr.resident.id = :residentId
              AND tr.status = vn.bluemoon.resident.entity.TemporaryStayStatus.ACTIVE
              AND (:excludeId IS NULL OR tr.id <> :excludeId)
              AND tr.fromDate <= :toDate
              AND tr.toDate >= :fromDate
            """)
    boolean existsOverlappingActive(
            @Param("residentId") Long residentId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("excludeId") Long excludeId);

    @Query("SELECT tr.resident.id AS residentId, tr.household.id AS householdId FROM TemporaryResidence tr WHERE tr.id = :id")
    Optional<HeaderIds> findHeaderIdsById(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT tr FROM TemporaryResidence tr WHERE tr.id = :id")
    Optional<TemporaryResidence> findByIdForUpdate(@Param("id") Long id);

    @Query("""
            SELECT tr FROM TemporaryResidence tr
            JOIN FETCH tr.resident r
            JOIN FETCH tr.household h
            JOIN FETCH h.apartment a
            WHERE tr.id = :id
            """)
    Optional<TemporaryResidence> findWithDetailsById(@Param("id") Long id);

    boolean existsByResidentIdAndStatusAndIdNot(Long residentId, TemporaryStayStatus status, Long id);

    List<TemporaryResidence> findAllByResidentIdAndStatusAndIdNot(
            Long residentId, TemporaryStayStatus status, Long id);

    @Query(
            value = """
                    SELECT tr FROM TemporaryResidence tr
                    JOIN FETCH tr.resident r
                    JOIN FETCH tr.household h
                    JOIN FETCH h.apartment a
                    WHERE (:residentId IS NULL OR r.id = :residentId)
                      AND (:householdId IS NULL OR h.id = :householdId)
                      AND (:apartmentId IS NULL OR a.id = :apartmentId)
                      AND (:status IS NULL OR tr.status = :status)
                      AND (:fromDate IS NULL OR tr.toDate >= :fromDate)
                      AND (:toDate IS NULL OR tr.fromDate <= :toDate)
                      AND (
                            :keyword IS NULL
                            OR LOWER(r.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                            OR (r.identityNumber IS NOT NULL
                                AND LOWER(r.identityNumber) LIKE LOWER(CONCAT('%', :keyword, '%')))
                            OR LOWER(tr.permanentAddress) LIKE LOWER(CONCAT('%', :keyword, '%'))
                            OR LOWER(h.code) LIKE LOWER(CONCAT('%', :keyword, '%'))
                            OR LOWER(a.code) LIKE LOWER(CONCAT('%', :keyword, '%'))
                      )
                    """,
            countQuery = """
                    SELECT COUNT(tr) FROM TemporaryResidence tr
                    JOIN tr.resident r
                    JOIN tr.household h
                    JOIN h.apartment a
                    WHERE (:residentId IS NULL OR r.id = :residentId)
                      AND (:householdId IS NULL OR h.id = :householdId)
                      AND (:apartmentId IS NULL OR a.id = :apartmentId)
                      AND (:status IS NULL OR tr.status = :status)
                      AND (:fromDate IS NULL OR tr.toDate >= :fromDate)
                      AND (:toDate IS NULL OR tr.fromDate <= :toDate)
                      AND (
                            :keyword IS NULL
                            OR LOWER(r.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                            OR (r.identityNumber IS NOT NULL
                                AND LOWER(r.identityNumber) LIKE LOWER(CONCAT('%', :keyword, '%')))
                            OR LOWER(tr.permanentAddress) LIKE LOWER(CONCAT('%', :keyword, '%'))
                            OR LOWER(h.code) LIKE LOWER(CONCAT('%', :keyword, '%'))
                            OR LOWER(a.code) LIKE LOWER(CONCAT('%', :keyword, '%'))
                      )
                    """)
    Page<TemporaryResidence> searchTemporaryResidences(
            @Param("residentId") Long residentId,
            @Param("householdId") Long householdId,
            @Param("apartmentId") Long apartmentId,
            @Param("status") TemporaryStayStatus status,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("keyword") String keyword,
            Pageable pageable);
}
