package vn.bluemoon.audit.repository;

import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.bluemoon.audit.entity.AuditLog;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    Page<AuditLog> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

    Page<AuditLog> findAllByEntityTypeAndEntityIdOrderByCreatedAtDescIdDesc(
            String entityType, Long entityId, Pageable pageable);

    Page<AuditLog> findAllByActorUserIdOrderByCreatedAtDescIdDesc(Long actorUserId, Pageable pageable);

    @Query(
            value = """
                    SELECT a FROM AuditLog a
                    LEFT JOIN FETCH a.actorUser u
                    WHERE (:actorUserId IS NULL OR u.id = :actorUserId)
                      AND (:action IS NULL OR LOWER(a.action) = LOWER(:action))
                      AND (:entityType IS NULL OR LOWER(a.entityType) = LOWER(:entityType))
                      AND (:entityId IS NULL OR a.entityId = :entityId)
                      AND (:fromInstant IS NULL OR a.createdAt >= :fromInstant)
                      AND (:toExclusiveInstant IS NULL OR a.createdAt < :toExclusiveInstant)
                    """,
            countQuery = """
                    SELECT COUNT(a) FROM AuditLog a
                    LEFT JOIN a.actorUser u
                    WHERE (:actorUserId IS NULL OR u.id = :actorUserId)
                      AND (:action IS NULL OR LOWER(a.action) = LOWER(:action))
                      AND (:entityType IS NULL OR LOWER(a.entityType) = LOWER(:entityType))
                      AND (:entityId IS NULL OR a.entityId = :entityId)
                      AND (:fromInstant IS NULL OR a.createdAt >= :fromInstant)
                      AND (:toExclusiveInstant IS NULL OR a.createdAt < :toExclusiveInstant)
                    """)
    Page<AuditLog> searchAuditLogs(
            @Param("actorUserId") Long actorUserId,
            @Param("action") String action,
            @Param("entityType") String entityType,
            @Param("entityId") Long entityId,
            @Param("fromInstant") Instant fromInstant,
            @Param("toExclusiveInstant") Instant toExclusiveInstant,
            Pageable pageable);
}
