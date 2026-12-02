package vn.bluemoon.apartment.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.bluemoon.apartment.entity.Floor;

public interface FloorRepository extends JpaRepository<Floor, Long> {

    /**
     * Checks existence by floor number without filtering soft-deleted rows (used by Seeder).
     */
    boolean existsByNumber(Integer number);

    Optional<Floor> findByNumber(Integer number);

    List<Floor> findAllByOrderByNumberAsc();
}
