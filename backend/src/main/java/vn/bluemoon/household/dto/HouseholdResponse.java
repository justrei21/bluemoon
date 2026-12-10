package vn.bluemoon.household.dto;

import java.time.Instant;
import java.time.LocalDate;
import vn.bluemoon.household.entity.HouseholdStatus;

public record HouseholdResponse(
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
        Instant createdAt,
        Instant updatedAt) {}
