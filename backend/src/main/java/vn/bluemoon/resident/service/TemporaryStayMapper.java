package vn.bluemoon.resident.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.springframework.data.domain.Sort;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.common.exception.ConflictException;
import vn.bluemoon.config.AppClockConfig;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;
import vn.bluemoon.resident.dto.ConvertPermanentRequest;
import vn.bluemoon.resident.dto.CreateTemporaryResidenceRequest;
import vn.bluemoon.resident.dto.TemporaryAbsenceResponse;
import vn.bluemoon.resident.dto.TemporaryResidenceResponse;
import vn.bluemoon.resident.entity.ResidenceType;
import vn.bluemoon.resident.entity.ResidencyChange;
import vn.bluemoon.resident.entity.ResidencyChangeType;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.resident.entity.ResidentStatus;
import vn.bluemoon.resident.entity.TemporaryAbsence;
import vn.bluemoon.resident.entity.TemporaryResidence;
import vn.bluemoon.resident.entity.TemporaryStayStatus;
import vn.bluemoon.user.entity.User;

/**
 * Package-private mapper, sort whitelist parser, and domain validation helpers shared by
 * {@link TemporaryResidenceService} and {@link TemporaryAbsenceService}.
 */
final class TemporaryStayMapper {

    static final String DEFAULT_TEMP_RELATIONSHIP = "Người tạm trú";
    static final String DEFAULT_CONVERT_REASON = "Chuyển từ tạm trú sang thường trú";

    private static final Map<String, String> RESIDENCE_SORT_MAP = Map.of(
            "id", "id",
            "fromDate", "fromDate",
            "toDate", "toDate",
            "status", "status",
            "createdAt", "createdAt",
            "updatedAt", "updatedAt",
            "residentName", "resident.fullName",
            "householdCode", "household.code",
            "apartmentCode", "household.apartment.code");

    private static final Map<String, String> ABSENCE_SORT_MAP = Map.of(
            "id", "id",
            "fromDate", "fromDate",
            "toDate", "toDate",
            "status", "status",
            "createdAt", "createdAt",
            "updatedAt", "updatedAt",
            "residentName", "resident.fullName",
            "apartmentCode", "resident.household.apartment.code");

    private TemporaryStayMapper() {}

    static Sort parseResidenceSort(String sortParam) {
        return parseSort(sortParam, RESIDENCE_SORT_MAP, "fromDate");
    }

    static Sort parseAbsenceSort(String sortParam) {
        return parseSort(sortParam, ABSENCE_SORT_MAP, "fromDate");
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

    static void validateDateRange(LocalDate fromDate, LocalDate toDate) {
        if (fromDate != null && toDate != null && toDate.isBefore(fromDate)) {
            throw new BusinessRuleException("toDate must not be before fromDate");
        }
    }

    static String normalizeOptional(String raw) {
        return ResidentMapper.normalizeOptional(raw);
    }

    static String validateNewResidentInput(CreateTemporaryResidenceRequest request, Clock clock) {
        String normalizedName = normalizeOptional(request.fullName());
        if (normalizedName == null) {
            throw new BusinessRuleException("fullName is required when residentId is not provided");
        }
        if (request.dateOfBirth() == null) {
            throw new BusinessRuleException("dateOfBirth is required when residentId is not provided");
        }
        if (request.gender() == null) {
            throw new BusinessRuleException("gender is required when residentId is not provided");
        }
        LocalDate today = LocalDate.now(clock.withZone(AppClockConfig.BUSINESS_ZONE));
        if (request.dateOfBirth().isAfter(today)) {
            throw new BusinessRuleException("dateOfBirth must not be in the future");
        }
        if (request.fromDate().isBefore(request.dateOfBirth())) {
            throw new BusinessRuleException("fromDate must not be before resident dateOfBirth");
        }
        return normalizedName;
    }

    static void validateEffectiveBounds(
            LocalDate date, LocalDate dateOfBirth, LocalDate householdStartDate, String fieldName) {
        if (date.isBefore(dateOfBirth)) {
            throw new BusinessRuleException(fieldName + " must not be before resident dateOfBirth");
        }
        if (date.isBefore(householdStartDate)) {
            throw new BusinessRuleException(fieldName + " must not be before household startDate");
        }
    }

    static Resident buildNewTemporaryResident(
            CreateTemporaryResidenceRequest request, Household targetHousehold,
            String normalizedName, String normalizedIdentity) {
        String normalizedRel = normalizeOptional(request.relationshipToHead());
        Resident resident = new Resident();
        resident.setHousehold(targetHousehold);
        resident.setFullName(normalizedName);
        resident.setDateOfBirth(request.dateOfBirth());
        resident.setGender(request.gender());
        resident.setIdentityNumber(normalizedIdentity);
        resident.setPhone(normalizeOptional(request.phone()));
        resident.setRelationshipToHead(normalizedRel != null ? normalizedRel : DEFAULT_TEMP_RELATIONSHIP);
        resident.setResidenceType(ResidenceType.TEMPORARY);
        resident.setStatus(ResidentStatus.ACTIVE);
        resident.setDeleted(false);
        return resident;
    }

    static void validateExistingForTempStay(
            Resident resident, Household targetHousehold, CreateTemporaryResidenceRequest request) {
        if (targetHousehold.getStatus() != HouseholdStatus.ACTIVE) {
            throw new ConflictException("Only ACTIVE households can register temporary residence");
        }
        if (resident.getStatus() == ResidentStatus.DECEASED) {
            throw new ConflictException("Cannot register temporary residence for a DECEASED resident");
        }
        if (resident.getResidenceType() != ResidenceType.TEMPORARY) {
            throw new ConflictException("Only TEMPORARY residents can register temporary residence");
        }
        validateEffectiveBounds(request.fromDate(), resident.getDateOfBirth(), targetHousehold.getStartDate(), "fromDate");
    }

    static void validateConvertPreconditions(
            TemporaryResidence record, Resident resident, Household currentHousehold,
            Household trHousehold, ConvertPermanentRequest request) {
        if (record.getStatus() != TemporaryStayStatus.ACTIVE) {
            throw new ConflictException("Only ACTIVE temporary residence can be converted to permanent");
        }
        if (trHousehold.getStatus() != HouseholdStatus.ACTIVE) {
            throw new ConflictException("Household must be ACTIVE to convert resident to permanent");
        }
        if (resident.getStatus() == ResidentStatus.DECEASED) {
            throw new ConflictException("Cannot convert a DECEASED resident to permanent");
        }
        if (resident.getResidenceType() == ResidenceType.PERMANENT) {
            throw new ConflictException("Resident is already PERMANENT");
        }
        validateEffectiveBounds(
                request.effectiveDate(), resident.getDateOfBirth(), trHousehold.getStartDate(), "effectiveDate");
        if (!resident.getHousehold().getId().equals(trHousehold.getId())) {
            ResidentMapper.ensureNotHeadOfActiveHousehold(currentHousehold, resident, "convert");
        }
    }

    static TemporaryResidence buildActiveStay(
            Resident resident, Household targetHousehold, CreateTemporaryResidenceRequest request) {
        TemporaryResidence record = new TemporaryResidence();
        record.setResident(resident);
        record.setHousehold(targetHousehold);
        record.setFromDate(request.fromDate());
        record.setToDate(request.toDate());
        record.setPermanentAddress(request.permanentAddress().trim());
        record.setReason(request.reason().trim());
        record.setStatus(TemporaryStayStatus.ACTIVE);
        return record;
    }

    static ResidencyChange buildConvertMoveInChange(
            Resident resident, Household trHousehold, User recorder, ConvertPermanentRequest request) {
        String normalizedReason = normalizeOptional(request.reason());
        ResidencyChange change = new ResidencyChange();
        change.setResident(resident);
        change.setFromHousehold(null);
        change.setToHousehold(trHousehold);
        change.setRecordedBy(recorder);
        change.setType(ResidencyChangeType.MOVE_IN);
        change.setEffectiveDate(request.effectiveDate());
        change.setReason(normalizedReason != null ? normalizedReason : DEFAULT_CONVERT_REASON);
        return change;
    }

    static Map<String, Object> buildDetail(Object... kvPairs) {
        Map<String, Object> detail = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kvPairs.length; i += 2) {
            detail.put(String.valueOf(kvPairs[i]), kvPairs[i + 1]);
        }
        return detail;
    }

    static TemporaryResidenceResponse toResidenceResponse(TemporaryResidence record) {
        Resident resident = record.getResident();
        Household household = record.getHousehold();
        return new TemporaryResidenceResponse(
                record.getId(), resident.getId(), resident.getFullName(),
                household.getId(), household.getCode(), household.getApartment().getCode(),
                record.getFromDate(), record.getToDate(), record.getPermanentAddress(),
                record.getReason(), record.getStatus(), record.getCreatedAt(), record.getUpdatedAt());
    }

    static TemporaryAbsenceResponse toAbsenceResponse(TemporaryAbsence record) {
        Resident resident = record.getResident();
        Household household = resident.getHousehold();
        return new TemporaryAbsenceResponse(
                record.getId(), resident.getId(), resident.getFullName(),
                household.getId(), household.getApartment().getCode(),
                record.getFromDate(), record.getToDate(), record.getDestination(),
                record.getReason(), record.getStatus(), record.getCreatedAt(), record.getUpdatedAt());
    }
}
