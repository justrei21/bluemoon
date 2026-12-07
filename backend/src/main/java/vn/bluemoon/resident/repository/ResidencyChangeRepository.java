package vn.bluemoon.resident.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.bluemoon.resident.entity.ResidencyChange;

public interface ResidencyChangeRepository extends JpaRepository<ResidencyChange, Long> {

    List<ResidencyChange> findAllByResidentIdOrderByEffectiveDateDescIdDesc(Long residentId);

    List<ResidencyChange> findAllByFromHouseholdIdOrToHouseholdIdOrderByEffectiveDateDescIdDesc(
            Long fromHouseholdId, Long toHouseholdId);
}
