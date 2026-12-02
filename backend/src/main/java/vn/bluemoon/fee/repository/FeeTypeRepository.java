package vn.bluemoon.fee.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.bluemoon.fee.entity.FeeType;
import vn.bluemoon.fee.entity.FeeTypeCode;

public interface FeeTypeRepository extends JpaRepository<FeeType, Long> {

    /**
     * Checks existence by fee type code without filtering deleted records (used by Seeder).
     */
    boolean existsByCode(FeeTypeCode code);

    Optional<FeeType> findByCode(FeeTypeCode code);

    List<FeeType> findAllByOrderByIdAsc();
}
