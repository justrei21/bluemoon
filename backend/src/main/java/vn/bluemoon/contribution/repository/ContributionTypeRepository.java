package vn.bluemoon.contribution.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.bluemoon.contribution.entity.ContributionType;

public interface ContributionTypeRepository extends JpaRepository<ContributionType, Long> {

    /**
     * Checks existence by name including soft-deleted records.
     */
    boolean existsByName(String name);

    Optional<ContributionType> findByIdAndDeletedFalse(Long id);

    List<ContributionType> findAllByActiveTrueAndDeletedFalseOrderByNameAsc();
}
