package vn.bluemoon.household.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import vn.bluemoon.household.entity.HouseholdStatus;

public record HouseholdDetailResponse(
        Long id,
        Long apartmentId,
        String apartmentCode,
        Long headResidentId,
        String headResidentName,
        String code,
        HouseholdStatus status,
        LocalDate startDate,
        LocalDate endDate,
        boolean deleted,
        List<HouseholdMemberResponse> members,
        Instant createdAt,
        Instant updatedAt) {}
