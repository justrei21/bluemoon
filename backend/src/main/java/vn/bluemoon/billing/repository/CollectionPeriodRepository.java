package vn.bluemoon.billing.repository;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.bluemoon.billing.entity.CollectionPeriod;

public interface CollectionPeriodRepository extends JpaRepository<CollectionPeriod, Long> {

    Optional<CollectionPeriod> findByYearAndMonth(Short year, Byte month);

    boolean existsByYearAndMonth(Short year, Byte month);

    @Query(
            value = """
                    SELECT cp FROM CollectionPeriod cp
                    WHERE (:year IS NULL OR cp.year = :year)
                      AND (:month IS NULL OR cp.month = :month)
                    """,
            countQuery = """
                    SELECT COUNT(cp) FROM CollectionPeriod cp
                    WHERE (:year IS NULL OR cp.year = :year)
                      AND (:month IS NULL OR cp.month = :month)
                    """)
    Page<CollectionPeriod> search(
            @Param("year") Short year,
            @Param("month") Byte month,
            Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT cp FROM CollectionPeriod cp WHERE cp.year = :year AND cp.month = :month")
    Optional<CollectionPeriod> findByYearAndMonthForUpdate(
            @Param("year") Short year,
            @Param("month") Byte month);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT cp FROM CollectionPeriod cp WHERE cp.id = :id")
    Optional<CollectionPeriod> findByIdForUpdate(@Param("id") Long id);
}
