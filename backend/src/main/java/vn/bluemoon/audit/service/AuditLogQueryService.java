package vn.bluemoon.audit.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.audit.dto.AuditLogResponse;
import vn.bluemoon.audit.entity.AuditLog;
import vn.bluemoon.audit.repository.AuditLogRepository;
import vn.bluemoon.common.dto.PageResponse;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.config.AppClockConfig;
import vn.bluemoon.user.entity.User;

/**
 * Read-only query service for searching and paginating {@link AuditLog} records.
 */
@Service
public class AuditLogQueryService {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "id", "action", "entityType", "entityId", "createdAt");

    private final AuditLogRepository auditLogRepository;

    public AuditLogQueryService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> listAuditLogs(
            Long actorUserId,
            String action,
            String entityType,
            Long entityId,
            LocalDate fromDate,
            LocalDate toDate,
            int page,
            int size,
            String sortParam) {
        if (fromDate != null && toDate != null && toDate.isBefore(fromDate)) {
            throw new BusinessRuleException("toDate must not be before fromDate");
        }

        String normalizedAction = normalizeOptional(action);
        String normalizedEntityType = normalizeOptional(entityType);
        Instant fromInstant = fromDate != null
                ? fromDate.atStartOfDay(AppClockConfig.BUSINESS_ZONE).toInstant()
                : null;
        Instant toExclusiveInstant = toDate != null
                ? toDate.plusDays(1).atStartOfDay(AppClockConfig.BUSINESS_ZONE).toInstant()
                : null;

        Pageable pageable = PageRequest.of(page, size, parseSort(sortParam));
        Page<AuditLog> result = auditLogRepository.searchAuditLogs(
                actorUserId,
                normalizedAction,
                normalizedEntityType,
                entityId,
                fromInstant,
                toExclusiveInstant,
                pageable);

        return PageResponse.from(result, AuditLogQueryService::toResponse);
    }

    private static String normalizeOptional(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private static Sort parseSort(String sortParam) {
        if (sortParam == null || sortParam.isBlank()) {
            return Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
        }
        String[] parts = sortParam.split(",", -1);
        if (parts.length > 2) {
            throw new BusinessRuleException("Invalid sort format. Expected 'field,asc' or 'field,desc'");
        }
        String field = parts[0].trim();
        if (!ALLOWED_SORT_FIELDS.contains(field)) {
            throw new BusinessRuleException("Unsupported sort field: " + field);
        }
        Sort.Direction direction = Sort.Direction.ASC;
        if (parts.length == 2) {
            String rawDir = parts[1].trim().toLowerCase(Locale.ROOT);
            if ("asc".equals(rawDir)) {
                direction = Sort.Direction.ASC;
            } else if ("desc".equals(rawDir)) {
                direction = Sort.Direction.DESC;
            } else {
                throw new BusinessRuleException("Unsupported sort direction: " + parts[1].trim());
            }
        }
        if ("id".equals(field)) {
            return Sort.by(new Sort.Order(direction, "id"));
        }
        return Sort.by(new Sort.Order(direction, field), Sort.Order.desc("id"));
    }

    private static AuditLogResponse toResponse(AuditLog entry) {
        User actor = entry.getActorUser();
        Long actorUserId = actor != null ? actor.getId() : null;
        String actorUsername = actor != null ? actor.getUsername() : null;
        return new AuditLogResponse(
                entry.getId(),
                actorUserId,
                actorUsername,
                entry.getAction(),
                entry.getEntityType(),
                entry.getEntityId(),
                entry.getDetail(),
                entry.getCreatedAt());
    }
}
