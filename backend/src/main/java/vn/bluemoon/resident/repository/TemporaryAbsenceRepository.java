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
import vn.bluemoon.resident.entity.TemporaryAbsence;
import vn.bluemoon.resident.entity.TemporaryStayStatus;

public interface TemporaryAbsenceRepository extends JpaRepository<TemporaryAbsence, Long> {

    List<TemporaryAbsence> findAllByResidentIdOrderByFromDateDescIdDesc(Long residentId);

    @Query("""
            SELECT ta FROM TemporaryAbsence ta
            JOIN FETCH ta.resident r
            JOIN FETCH r.household h
            JOIN FETCH h.apartment a
            WHERE h.id = :householdId
              AND r.deleted = false
            ORDER BY ta.fromDate DESC, ta.id DESC
            """)
    List<TemporaryAbsence> findAllWithDetailsByHouseholdIdOrderByFromDateDescIdDesc(
            @Param("householdId") Long householdId);

    @Query("""
            SELECT CASE WHEN COUNT(ta) > 0 THEN true ELSE false END
            FROM TemporaryAbsence ta
            WHERE ta.resident.id = :residentId
              AND ta.status = vn.bluemoon.resident.entity.TemporaryStayStatus.ACTIVE
              AND (:excludeId IS NULL OR ta.id <> :excludeId)
              AND ta.fromDate <= :toDate
              AND ta.toDate >= :fromDate
            """)
    boolean existsOverlappingActive(
            @Param("residentId") Long residentId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("excludeId") Long excludeId);

    @Query("SELECT ta.resident.id FROM TemporaryAbsence ta WHERE ta.id = :id")
    Optional<Long> findResidentIdById(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT ta FROM TemporaryAbsence ta WHERE ta.id = :id")
    Optional<TemporaryAbsence> findByIdForUpdate(@Param("id") Long id);

    @Query("""
            SELECT ta FROM TemporaryAbsence ta
            JOIN FETCH ta.resident r
            JOIN FETCH r.household h
            JOIN FETCH h.apartment a
            WHERE ta.id = :id
            """)
    Optional<TemporaryAbsence> findWithDetailsById(@Param("id") Long id);

    @Query(
            value = """
                    SELECT ta FROM TemporaryAbsence ta
                    JOIN FETCH ta.resident r
                    JOIN FETCH r.household h
                    JOIN FETCH h.apartment a
                    WHERE (:residentId IS NULL OR r.id = :residentId)
                      AND (:householdId IS NULL OR h.id = :householdId)
                      AND (:apartmentId IS NULL OR a.id = :apartmentId)
                      AND (:status IS NULL OR ta.status = :status)
                      AND (:fromDate IS NULL OR ta.toDate >= :fromDate)
                      AND (:toDate IS NULL OR ta.fromDate <= :toDate)
                      AND (
                            :keyword IS NULL
                            OR LOWER(r.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                            OR (r.identityNumber IS NOT NULL
                                AND LOWER(r.identityNumber) LIKE LOWER(CONCAT('%', :keyword, '%')))
                            OR LOWER(ta.destination) LIKE LOWER(CONCAT('%', :keyword, '%'))
                            OR LOWER(a.code) LIKE LOWER(CONCAT('%', :keyword, '%'))
                      )
                    """,
            countQuery = """
                    SELECT COUNT(ta) FROM TemporaryAbsence ta
                    JOIN ta.resident r
                    JOIN r.household h
                    JOIN h.apartment a
                    WHERE (:residentId IS NULL OR r.id = :residentId)
                      AND (:householdId IS NULL OR h.id = :householdId)
                      AND (:apartmentId IS NULL OR a.id = :apartmentId)
                      AND (:status IS NULL OR ta.status = :status)
                      AND (:fromDate IS NULL OR ta.toDate >= :fromDate)
                      AND (:toDate IS NULL OR ta.fromDate <= :toDate)
                      AND (
                            :keyword IS NULL
                            OR LOWER(r.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                            OR (r.identityNumber IS NOT NULL
                                AND LOWER(r.identityNumber) LIKE LOWER(CONCAT('%', :keyword, '%')))
                            OR LOWER(ta.destination) LIKE LOWER(CONCAT('%', :keyword, '%'))
                            OR LOWER(a.code) LIKE LOWER(CONCAT('%', :keyword, '%'))
                      )
                    """)
    Page<TemporaryAbsence> searchTemporaryAbsences(
            @Param("residentId") Long residentId,
            @Param("householdId") Long householdId,
            @Param("apartmentId") Long apartmentId,
            @Param("status") TemporaryStayStatus status,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("keyword") String keyword,
            Pageable pageable);
}
