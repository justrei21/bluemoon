package vn.bluemoon.audit.service;

import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.audit.entity.AuditLog;
import vn.bluemoon.audit.repository.AuditLogRepository;
import vn.bluemoon.user.entity.User;

/**
 * Shared service for persisting administrative and system {@link AuditLog}
 * records
 * with recursive stripping of sensitive keys from JSON detail payloads.
 */
@Service
public class AuditLogService {

    private static final Set<String> SENSITIVE_KEY_FRAGMENTS = Set.of(
            "password",
            "token",
            "secret",
            "authorization");

    private final AuditLogRepository auditLogRepository;
    private final EntityManager entityManager;

    public AuditLogService(AuditLogRepository auditLogRepository, EntityManager entityManager) {
        this.auditLogRepository = auditLogRepository;
        this.entityManager = entityManager;
    }

    @Transactional
    public Long log(
            Long actorUserId,
            String action,
            String entityType,
            Long entityId,
            Map<String, Object> detail) {
        if (action == null || action.isBlank()) {
            throw new IllegalArgumentException("Audit action must not be blank");
        }
        if (entityType == null || entityType.isBlank()) {
            throw new IllegalArgumentException("Audit entityType must not be blank");
        }

        AuditLog entry = new AuditLog();
        entry.setActorUser(actorUserId != null ? entityManager.getReference(User.class, actorUserId) : null);
        entry.setAction(action.trim());
        entry.setEntityType(entityType.trim());
        entry.setEntityId(entityId);
        entry.setDetail(sanitizeDetail(detail));

        return auditLogRepository.save(entry).getId();
    }

    @Transactional
    public Long log(
            User actor,
            String action,
            String entityType,
            Long entityId,
            Map<String, Object> detail) {
        return log(actor != null ? actor.getId() : null, action, entityType, entityId, detail);
    }

    static Map<String, Object> sanitizeDetail(Map<String, Object> detail) {
        if (detail == null) {
            return null;
        }
        return sanitizeMap(detail);
    }

    private static Map<String, Object> sanitizeMap(Map<?, ?> source) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : source.entrySet()) {
            if (entry.getKey() == null) {
                continue;
            }
            String key = String.valueOf(entry.getKey());
            if (isSensitiveKey(key)) {
                continue;
            }
            result.put(key, sanitizeValue(entry.getValue()));
        }
        return result;
    }

    private static Object sanitizeValue(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Map<?, ?> nestedMap) {
            return sanitizeMap(nestedMap);
        }
        if (value instanceof Collection<?> collection) {
            List<Object> sanitizedList = new ArrayList<>(collection.size());
            for (Object item : collection) {
                sanitizedList.add(sanitizeValue(item));
            }
            return sanitizedList;
        }
        if (value instanceof Object[] array) {
            List<Object> sanitizedList = new ArrayList<>(array.length);
            for (Object item : array) {
                sanitizedList.add(sanitizeValue(item));
            }
            return sanitizedList;
        }
        return value;
    }

    private static boolean isSensitiveKey(String key) {
        String normalized = key.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        for (String fragment : SENSITIVE_KEY_FRAGMENTS) {
            if (normalized.contains(fragment)) {
                return true;
            }
        }
        return false;
    }
}
