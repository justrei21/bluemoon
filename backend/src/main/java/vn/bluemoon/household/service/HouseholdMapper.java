package vn.bluemoon.household.service;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.data.domain.Sort;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.household.dto.HouseholdDetailResponse;
import vn.bluemoon.household.dto.HouseholdMemberResponse;
import vn.bluemoon.household.dto.HouseholdResponse;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.resident.entity.Resident;

/**
 * Pure DTO mapper and sort-parameter parser for {@link Household}.
 */
final class HouseholdMapper {

    private static final Map<String, String> SORT_FIELD_MAP = Map.of(
            "id", "id",
            "code", "code",
            "apartmentCode", "apartment.code",
            "status", "status",
            "startDate", "startDate",
            "endDate", "endDate",
            "createdAt", "createdAt",
            "updatedAt", "updatedAt");

    private HouseholdMapper() {}

    static Sort parseSort(String sortParam) {
        if (sortParam == null || sortParam.isBlank()) {
            return Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
        }
        String[] parts = sortParam.split(",", -1);
        if (parts.length > 2) {
            throw new BusinessRuleException("Invalid sort format. Expected 'field,asc' or 'field,desc'");
        }
        String field = parts[0].trim();
        String property = SORT_FIELD_MAP.get(field);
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

    static HouseholdResponse toResponse(Household household) {
        Apartment apartment = household.getApartment();
        Resident head = household.getHeadResident();
        boolean hasHead = head != null && !head.isDeleted();
        return new HouseholdResponse(
                household.getId(),
                apartment.getId(),
                apartment.getCode(),
                hasHead ? head.getId() : null,
                hasHead ? head.getFullName() : null,
                household.getCode(),
                household.getStatus(),
                household.getStartDate(),
                household.getEndDate(),
                household.isDeleted(),
                household.getCreatedAt(),
                household.getUpdatedAt());
    }

    static HouseholdDetailResponse toDetailResponse(Household household, List<Resident> members) {
        Apartment apartment = household.getApartment();
        Resident head = household.getHeadResident();
        boolean hasHead = head != null && !head.isDeleted();
        List<HouseholdMemberResponse> memberResponses = members.stream()
                .map(member -> toMemberResponse(member, household, apartment))
                .toList();
        return new HouseholdDetailResponse(
                household.getId(),
                apartment.getId(),
                apartment.getCode(),
                hasHead ? head.getId() : null,
                hasHead ? head.getFullName() : null,
                household.getCode(),
                household.getStatus(),
                household.getStartDate(),
                household.getEndDate(),
                household.isDeleted(),
                memberResponses,
                household.getCreatedAt(),
                household.getUpdatedAt());
    }

    private static HouseholdMemberResponse toMemberResponse(
            Resident resident, Household household, Apartment apartment) {
        return new HouseholdMemberResponse(
                resident.getId(),
                household.getId(),
                household.getCode(),
                apartment.getCode(),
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
}
