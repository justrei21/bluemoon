package vn.bluemoon.complaint.repository;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.bluemoon.complaint.entity.Complaint;
import vn.bluemoon.complaint.entity.ComplaintStatus;

public interface ComplaintRepository extends JpaRepository<Complaint, Long> {

    @Query("""
            SELECT c FROM Complaint c
            WHERE c.householdId = :householdId
              AND (:status IS NULL OR c.status = :status)
            """)
    Page<Complaint> findByHousehold(
            @Param("householdId") Long householdId,
            @Param("status") ComplaintStatus status,
            Pageable pageable);

    Optional<Complaint> findByIdAndHouseholdId(Long id, Long householdId);

    @Query("""
            SELECT c FROM Complaint c
            WHERE (:status IS NULL OR c.status = :status)
              AND (:keyword IS NULL
                   OR LOWER(c.title) LIKE :keyword
                   OR LOWER(c.content) LIKE :keyword)
            """)
    Page<Complaint> search(
            @Param("status") ComplaintStatus status,
            @Param("keyword") String keyword,
            Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Complaint c WHERE c.id = :id")
    Optional<Complaint> findByIdForUpdate(@Param("id") Long id);
}
