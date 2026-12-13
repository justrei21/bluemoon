package vn.bluemoon.resident.repository;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.bluemoon.resident.entity.ResidenceType;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.resident.entity.ResidentStatus;

public interface ResidentRepository extends JpaRepository<Resident, Long> {

    Optional<Resident> findByIdAndDeletedFalse(Long id);

    Optional<Resident> findByIdentityNumberAndDeletedFalse(String identityNumber);

    boolean existsByIdentityNumber(String identityNumber);

    boolean existsByIdentityNumberIgnoreCase(String identityNumber);

    boolean existsByIdentityNumberIgnoreCaseAndIdNot(String identityNumber, Long id);

    List<Resident> findAllByHouseholdIdAndDeletedFalseOrderByIdAsc(Long householdId);

    @Query("""
            SELECT r FROM Resident r
            JOIN FETCH r.household h
            JOIN FETCH h.apartment a
            WHERE h.id = :householdId
              AND r.deleted = false
            ORDER BY r.id ASC
            """)
    List<Resident> findAllWithHouseholdAndApartmentByHouseholdIdAndDeletedFalseOrderByIdAsc(
            @Param("householdId") Long householdId);

    @Query("SELECT r.household.id FROM Resident r WHERE r.id = :id AND r.deleted = false")
    Optional<Long> findHouseholdIdByIdAndDeletedFalse(@Param("id") Long id);

    @Query("""
            SELECT r FROM Resident r
            JOIN FETCH r.household h
            JOIN FETCH h.apartment a
            WHERE r.id = :id
              AND r.deleted = false
            """)
    Optional<Resident> findWithHouseholdAndApartmentByIdAndDeletedFalse(@Param("id") Long id);

    @Query(
            value = """
                    SELECT r FROM Resident r
                    JOIN FETCH r.household h
                    JOIN FETCH h.apartment a
                    WHERE r.deleted = false
                      AND (
                            :keyword IS NULL
                            OR LOWER(r.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                            OR (r.phone IS NOT NULL AND LOWER(r.phone) LIKE LOWER(CONCAT('%', :keyword, '%')))
                      )
                      AND (
                            :identityNumber IS NULL
                            OR (r.identityNumber IS NOT NULL
                                AND LOWER(r.identityNumber) LIKE LOWER(CONCAT('%', :identityNumber, '%')))
                      )
                      AND (:householdId IS NULL OR h.id = :householdId)
                      AND (:apartmentCode IS NULL OR LOWER(a.code) LIKE LOWER(CONCAT('%', :apartmentCode, '%')))
                      AND (:residenceType IS NULL OR r.residenceType = :residenceType)
                      AND (:status IS NULL OR r.status = :status)
                    """,
            countQuery = """
                    SELECT COUNT(r) FROM Resident r
                    JOIN r.household h
                    JOIN h.apartment a
                    WHERE r.deleted = false
                      AND (
                            :keyword IS NULL
                            OR LOWER(r.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                            OR (r.phone IS NOT NULL AND LOWER(r.phone) LIKE LOWER(CONCAT('%', :keyword, '%')))
                      )
                      AND (
                            :identityNumber IS NULL
                            OR (r.identityNumber IS NOT NULL
                                AND LOWER(r.identityNumber) LIKE LOWER(CONCAT('%', :identityNumber, '%')))
                      )
                      AND (:householdId IS NULL OR h.id = :householdId)
                      AND (:apartmentCode IS NULL OR LOWER(a.code) LIKE LOWER(CONCAT('%', :apartmentCode, '%')))
                      AND (:residenceType IS NULL OR r.residenceType = :residenceType)
                      AND (:status IS NULL OR r.status = :status)
                    """)
    Page<Resident> searchResidents(
            @Param("keyword") String keyword,
            @Param("identityNumber") String identityNumber,
            @Param("householdId") Long householdId,
            @Param("apartmentCode") String apartmentCode,
            @Param("residenceType") ResidenceType residenceType,
            @Param("status") ResidentStatus status,
            Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Resident r WHERE r.id = :id AND r.deleted = false")
    Optional<Resident> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Resident r WHERE r.id IN :ids AND r.deleted = false ORDER BY r.id ASC")
    List<Resident> findAllByIdInForUpdateOrderByIdAsc(@Param("ids") Collection<Long> ids);
}
