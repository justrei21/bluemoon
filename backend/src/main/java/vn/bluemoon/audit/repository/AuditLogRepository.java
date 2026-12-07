package vn.bluemoon.audit.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.bluemoon.audit.entity.AuditLog;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    Page<AuditLog> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

    Page<AuditLog> findAllByEntityTypeAndEntityIdOrderByCreatedAtDescIdDesc(
            String entityType, Long entityId, Pageable pageable);

    Page<AuditLog> findAllByActorUserIdOrderByCreatedAtDescIdDesc(Long actorUserId, Pageable pageable);
}
