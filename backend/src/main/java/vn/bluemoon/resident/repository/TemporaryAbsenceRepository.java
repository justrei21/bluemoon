package vn.bluemoon.resident.repository;

import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.bluemoon.resident.entity.TemporaryAbsence;

public interface TemporaryAbsenceRepository extends JpaRepository<TemporaryAbsence, Long> {

    List<TemporaryAbsence> findAllByResidentIdOrderByFromDateDescIdDesc(Long residentId);

    @Query("""
            SELECT CASE WHEN COUNT(ta) > 0 THEN true ELSE false END
            FROM TemporaryAbsence ta
            WHERE ta.resident.id = :residentId
              AND ta.status = vn.bluemoon.resident.entity.TemporaryStayStatus.ACTIVE
              AND (:excludeId IS NULL OR ta.id <> :excludeId)
              AND ta.fromDate <= :toDate
              AND ta.toDate >= :fromDate
            """)
    boolean existsOverlappingActive(
            @Param("residentId") Long residentId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("excludeId") Long excludeId);
}
