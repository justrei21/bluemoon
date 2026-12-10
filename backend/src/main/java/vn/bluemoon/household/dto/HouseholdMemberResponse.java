package vn.bluemoon.household.dto;

import java.time.Instant;
import java.time.LocalDate;
import vn.bluemoon.resident.entity.Gender;
import vn.bluemoon.resident.entity.ResidenceType;
import vn.bluemoon.resident.entity.ResidentStatus;

public record HouseholdMemberResponse(
        Long id,
        Long householdId,
        String householdCode,
        String apartmentCode,
        String fullName,
        LocalDate dateOfBirth,
        Gender gender,
        String identityNumber,
        String phone,
        String relationshipToHead,
        ResidenceType residenceType,
        ResidentStatus status,
        boolean deleted,
        Instant createdAt,
        Instant updatedAt) {}
