package vn.bluemoon.resident.repository;

import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.bluemoon.resident.entity.TemporaryResidence;

public interface TemporaryResidenceRepository extends JpaRepository<TemporaryResidence, Long> {

    List<TemporaryResidence> findAllByResidentIdOrderByFromDateDescIdDesc(Long residentId);

    @Query("""
            SELECT CASE WHEN COUNT(tr) > 0 THEN true ELSE false END
            FROM TemporaryResidence tr
            WHERE tr.resident.id = :residentId
              AND tr.status = vn.bluemoon.resident.entity.TemporaryStayStatus.ACTIVE
              AND (:excludeId IS NULL OR tr.id <> :excludeId)
              AND tr.fromDate <= :toDate
              AND tr.toDate >= :fromDate
            """)
    boolean existsOverlappingActive(
            @Param("residentId") Long residentId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("excludeId") Long excludeId);
}
