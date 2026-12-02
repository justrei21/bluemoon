package vn.bluemoon.resident.repository;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.bluemoon.resident.entity.Resident;

public interface ResidentRepository extends JpaRepository<Resident, Long> {

    Optional<Resident> findByIdAndDeletedFalse(Long id);

    Optional<Resident> findByIdentityNumberAndDeletedFalse(String identityNumber);

    boolean existsByIdentityNumber(String identityNumber);

    List<Resident> findAllByHouseholdIdAndDeletedFalseOrderByIdAsc(Long householdId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Resident r WHERE r.id = :id AND r.deleted = false")
    Optional<Resident> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Resident r WHERE r.id IN :ids AND r.deleted = false ORDER BY r.id ASC")
    List<Resident> findAllByIdInForUpdateOrderByIdAsc(@Param("ids") Collection<Long> ids);
}
