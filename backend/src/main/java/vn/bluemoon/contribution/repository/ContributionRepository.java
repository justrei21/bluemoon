package vn.bluemoon.contribution.repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.bluemoon.contribution.entity.Contribution;
import vn.bluemoon.contribution.entity.ContributionStatus;

public interface ContributionRepository extends JpaRepository<Contribution, Long> {

    List<Contribution> findAllByStatusOrderByStartDateDescIdDesc(ContributionStatus status);

    List<Contribution> findAllByStatusInOrderByStartDateDescIdDesc(
            List<ContributionStatus> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Contribution c WHERE c.id = :id")
    Optional<Contribution> findByIdForUpdate(@Param("id") Long id);
}
