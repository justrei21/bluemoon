package vn.bluemoon.apartment.repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.entity.ApartmentType;

public interface ApartmentRepository extends JpaRepository<Apartment, Long> {

    /**
     * Checks existence by code including soft-deleted records so Seeder does not recreate deleted codes.
     */
    boolean existsByCode(String code);

    boolean existsByCodeIgnoreCase(String code);

    Optional<Apartment> findByIdAndDeletedFalse(Long id);

    Optional<Apartment> findByCodeAndDeletedFalse(String code);

    List<Apartment> findAllByDeletedFalseOrderByCodeAsc();

    List<Apartment> findAllByFloorIdAndDeletedFalseOrderByCodeAsc(Long floorId);

    List<Apartment> findAllByDeletedFalseAndStatusNotOrderByCodeAsc(ApartmentStatus excludedStatus);

    @Query("SELECT a FROM Apartment a JOIN FETCH a.floor WHERE a.id = :id")
    Optional<Apartment> findWithFloorById(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Apartment a WHERE a.id = :id AND a.deleted = false")
    Optional<Apartment> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Apartment a WHERE a.id = :id")
    Optional<Apartment> findByIdIncludingDeletedForUpdate(@Param("id") Long id);

    @Query(
            value = """
                    SELECT a FROM Apartment a
                    JOIN FETCH a.floor f
                    WHERE (:includeDeleted = true OR a.deleted = false)
                      AND (:floorNumber IS NULL OR f.number = :floorNumber)
                      AND (:type IS NULL OR a.type = :type)
                      AND (:status IS NULL OR a.status = :status)
                      AND (:keyword IS NULL OR LOWER(a.code) LIKE LOWER(CONCAT('%', :keyword, '%')))
                    """,
            countQuery = """
                    SELECT COUNT(a) FROM Apartment a
                    JOIN a.floor f
                    WHERE (:includeDeleted = true OR a.deleted = false)
                      AND (:floorNumber IS NULL OR f.number = :floorNumber)
                      AND (:type IS NULL OR a.type = :type)
                      AND (:status IS NULL OR a.status = :status)
                      AND (:keyword IS NULL OR LOWER(a.code) LIKE LOWER(CONCAT('%', :keyword, '%')))
                    """)
    Page<Apartment> searchApartments(
            @Param("floorNumber") Integer floorNumber,
            @Param("type") ApartmentType type,
            @Param("status") ApartmentStatus status,
            @Param("keyword") String keyword,
            @Param("includeDeleted") boolean includeDeleted,
            Pageable pageable);
}
