package vn.bluemoon.contribution.repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.bluemoon.contribution.entity.ResidentContribution;

public interface ResidentContributionRepository extends JpaRepository<ResidentContribution, Long> {

    Optional<ResidentContribution> findByIdempotencyKey(String idempotencyKey);

    List<ResidentContribution> findAllByContributionIdOrderByIdDesc(Long contributionId);

    List<ResidentContribution> findAllByHouseholdIdOrderByIdDesc(Long householdId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT rc FROM ResidentContribution rc WHERE rc.id = :id")
    Optional<ResidentContribution> findByIdForUpdate(@Param("id") Long id);
}
