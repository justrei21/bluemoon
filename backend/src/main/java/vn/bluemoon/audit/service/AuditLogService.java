package vn.bluemoon.audit.service;

import java.util.Map;
import org.springframework.stereotype.Service;
import vn.bluemoon.audit.entity.AuditLog;
import vn.bluemoon.audit.repository.AuditLogRepository;
import vn.bluemoon.user.entity.User;

@Service
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;

    public AuditLogService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    public void log(User actor, String action, String entityType, Long entityId, Map<String, Object> detail) {
        AuditLog entry = new AuditLog();
        entry.setActorUser(actor);
        entry.setAction(action);
        entry.setEntityType(entityType);
        entry.setEntityId(entityId);
        entry.setDetail(detail);
        auditLogRepository.save(entry);
    }
}
