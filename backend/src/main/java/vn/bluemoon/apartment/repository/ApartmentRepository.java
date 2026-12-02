package vn.bluemoon.apartment.repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.apartment.entity.ApartmentStatus;

public interface ApartmentRepository extends JpaRepository<Apartment, Long> {

    /**
     * Checks existence by code including soft-deleted records so Seeder does not recreate deleted codes.
     */
    boolean existsByCode(String code);

    Optional<Apartment> findByIdAndDeletedFalse(Long id);

    Optional<Apartment> findByCodeAndDeletedFalse(String code);

    List<Apartment> findAllByDeletedFalseOrderByCodeAsc();

    List<Apartment> findAllByFloorIdAndDeletedFalseOrderByCodeAsc(Long floorId);

    List<Apartment> findAllByDeletedFalseAndStatusNotOrderByCodeAsc(ApartmentStatus excludedStatus);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Apartment a WHERE a.id = :id AND a.deleted = false")
    Optional<Apartment> findByIdForUpdate(@Param("id") Long id);
}
