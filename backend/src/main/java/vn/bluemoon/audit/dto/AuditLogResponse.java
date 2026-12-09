package vn.bluemoon.audit.dto;

import java.time.Instant;
import java.util.Map;

/**
 * Administrative audit log entry view matching {@code AuditLogResponse} in {@code docs/openapi.yaml}.
 */
public record AuditLogResponse(
        Long id,
        Long actorUserId,
        String actorUsername,
        String action,
        String entityType,
        Long entityId,
        Map<String, Object> detail,
        Instant createdAt) {
}
