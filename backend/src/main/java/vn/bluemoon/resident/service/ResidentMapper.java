package vn.bluemoon.resident.service;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.Sort;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.common.exception.ConflictException;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;
import vn.bluemoon.resident.dto.ResidencyChangeResponse;
import vn.bluemoon.resident.dto.ResidentResponse;
import vn.bluemoon.resident.entity.ResidencyChange;
import vn.bluemoon.resident.entity.ResidencyChangeType;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.user.entity.User;

/**
 * Package-private DTO mapper, sort parser, residency-change validator helpers,
 * and MySQL 1062 inspector shared by {@link ResidentService} and {@link ResidencyChangeService}.
 */
final class ResidentMapper {

    static final String DEFAULT_HEAD_LABEL = "Chủ hộ";
    static final String DEFAULT_MEMBER_LABEL = "Thành viên";

    private static final int MYSQL_DUPLICATE_KEY_ERROR_CODE = 1062;
    private static final int MAX_CAUSE_DEPTH = 32;

    private static final Map<String, String> RESIDENT_SORT_MAP = Map.ofEntries(
            Map.entry("id", "id"),
            Map.entry("fullName", "fullName"),
            Map.entry("dateOfBirth", "dateOfBirth"),
            Map.entry("gender", "gender"),
            Map.entry("identityNumber", "identityNumber"),
            Map.entry("residenceType", "residenceType"),
            Map.entry("status", "status"),
            Map.entry("createdAt", "createdAt"),
            Map.entry("updatedAt", "updatedAt"),
            Map.entry("householdCode", "household.code"),
            Map.entry("apartmentCode", "household.apartment.code"));

    private static final Map<String, String> CHANGE_SORT_MAP = Map.of(
            "id", "id",
            "effectiveDate", "effectiveDate",
            "type", "type",
            "createdAt", "createdAt",
            "residentName", "resident.fullName");

    private ResidentMapper() {}

    static Sort parseResidentSort(String sortParam) {
        return parseSort(sortParam, RESIDENT_SORT_MAP, "createdAt");
    }

    static Sort parseChangeSort(String sortParam) {
        return parseSort(sortParam, CHANGE_SORT_MAP, "effectiveDate");
    }

    private static Sort parseSort(String sortParam, Map<String, String> allowedFields, String defaultField) {
        if (sortParam == null || sortParam.isBlank()) {
            return Sort.by(Sort.Order.desc(defaultField), Sort.Order.desc("id"));
        }
        String[] parts = sortParam.split(",", -1);
        if (parts.length > 2) {
            throw new BusinessRuleException("Invalid sort format. Expected 'field,asc' or 'field,desc'");
        }
        String field = parts[0].trim();
        String property = allowedFields.get(field);
        if (property == null) {
            throw new BusinessRuleException("Unsupported sort field: " + field);
        }
        Sort.Direction direction = switch (parts.length == 2 ? parts[1].trim().toLowerCase(Locale.ROOT) : "asc") {
            case "asc" -> Sort.Direction.ASC;
            case "desc" -> Sort.Direction.DESC;
            default -> throw new BusinessRuleException("Unsupported sort direction: " + parts[1].trim());
        };
        return "id".equals(field)
                ? Sort.by(new Sort.Order(direction, "id"))
                : Sort.by(new Sort.Order(direction, property), Sort.Order.desc("id"));
    }

    static String normalizeOptional(String raw) {
        return (raw == null || raw.isBlank()) ? null : raw.trim();
    }

    static boolean isHeadLabel(String label) {
        if (label == null) {
            return false;
        }
        String trimmed = label.trim();
        return DEFAULT_HEAD_LABEL.equalsIgnoreCase(trimmed) || "CHU_HO".equalsIgnoreCase(trimmed);
    }

    static void validateTargetPresence(ResidencyChangeType type, Long toHouseholdId) {
        if ((type == ResidencyChangeType.MOVE_IN || type == ResidencyChangeType.TRANSFER) && toHouseholdId == null) {
            throw new BusinessRuleException("toHouseholdId is required for " + type.name());
        }
        if ((type == ResidencyChangeType.MOVE_OUT || type == ResidencyChangeType.DEATH) && toHouseholdId != null) {
            throw new BusinessRuleException("toHouseholdId must not be provided for " + type.name());
        }
    }

    static void validateTargetRelation(ResidencyChangeType type, Long currentHouseholdId, Long toHouseholdId) {
        if (type == ResidencyChangeType.TRANSFER && currentHouseholdId.equals(toHouseholdId)) {
            throw new BusinessRuleException("Cannot transfer resident to the same household");
        }
        if ((type == ResidencyChangeType.BIRTH
                        || type == ResidencyChangeType.HEAD_CHANGE
                        || type == ResidencyChangeType.CORRECTION)
                && toHouseholdId != null
                && !currentHouseholdId.equals(toHouseholdId)) {
            throw new BusinessRuleException(type.name() + " cannot target a different household");
        }
    }

    static void requireActiveTargetHousehold(Household targetHousehold, LocalDate effectiveDate) {
        if (targetHousehold.getStatus() != HouseholdStatus.ACTIVE) {
            throw new ConflictException("Target household must be ACTIVE");
        }
        if (effectiveDate.isBefore(targetHousehold.getStartDate())) {
            throw new BusinessRuleException("effectiveDate must not be before target household startDate");
        }
    }

    static void ensureNotHeadOfActiveHousehold(Household household, Resident resident, String action) {
        if (household.getStatus() == HouseholdStatus.ACTIVE
                && household.getHeadResident() != null
                && household.getHeadResident().getId().equals(resident.getId())) {
            throw new ConflictException(
                    "Cannot " + action + " the head resident of an ACTIVE household; change head or end household first");
        }
    }

    static void applyMoveOrTransferRelationship(Resident resident, String normalizedRel) {
        if (normalizedRel != null) {
            resident.setRelationshipToHead(normalizedRel);
        } else if (isHeadLabel(resident.getRelationshipToHead())) {
            resident.setRelationshipToHead(DEFAULT_MEMBER_LABEL);
        }
    }

    static boolean isMysqlDuplicateKey(Throwable root) {
        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        Throwable current = root;
        int depth = 0;
        while (current != null && depth < MAX_CAUSE_DEPTH && visited.add(current)) {
            if (current instanceof SQLException sqlEx
                    && sqlEx.getErrorCode() == MYSQL_DUPLICATE_KEY_ERROR_CODE) {
                return true;
            }
            current = current.getCause();
            depth++;
        }
        return false;
    }

    static ResidentResponse toResidentResponse(Resident resident) {
        Household household = resident.getHousehold();
        return new ResidentResponse(
                resident.getId(),
                household.getId(),
                household.getCode(),
                household.getApartment().getCode(),
                resident.getFullName(),
                resident.getDateOfBirth(),
                resident.getGender(),
                resident.getIdentityNumber(),
                resident.getPhone(),
                resident.getRelationshipToHead(),
                resident.getResidenceType(),
                resident.getStatus(),
                resident.isDeleted(),
                resident.getCreatedAt(),
                resident.getUpdatedAt());
    }

    static ResidencyChangeResponse toChangeResponse(ResidencyChange change) {
        Resident resident = change.getResident();
        Household fromHousehold = change.getFromHousehold();
        Household toHousehold = change.getToHousehold();
        User recorder = change.getRecordedBy();
        return new ResidencyChangeResponse(
                change.getId(),
                resident.getId(),
                resident.getFullName(),
                fromHousehold != null ? fromHousehold.getId() : null,
                fromHousehold != null ? fromHousehold.getCode() : null,
                toHousehold != null ? toHousehold.getId() : null,
                toHousehold != null ? toHousehold.getCode() : null,
                recorder.getId(),
                recorder.getUsername(),
                change.getType(),
                change.getEffectiveDate(),
                change.getReason(),
                change.getCreatedAt());
    }
}
