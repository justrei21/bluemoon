package vn.bluemoon.resident.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import vn.bluemoon.resident.entity.Gender;
import vn.bluemoon.resident.entity.ResidenceType;

/**
 * Whitelisted payload for creating a new resident inside an ACTIVE household.
 */
public record CreateResidentRequest(
        @NotNull(message = "householdId is required")
        @Min(value = 1, message = "householdId must be >= 1")
        Long householdId,

        @NotBlank(message = "fullName is required")
        @Size(max = 150, message = "fullName must be at most 150 characters")
        String fullName,

        @NotNull(message = "dateOfBirth is required")
        LocalDate dateOfBirth,

        @NotNull(message = "gender is required")
        Gender gender,

        @Size(max = 30, message = "identityNumber must be at most 30 characters")
        String identityNumber,

        @Size(max = 20, message = "phone must be at most 20 characters")
        String phone,

        @NotBlank(message = "relationshipToHead is required")
        @Size(max = 50, message = "relationshipToHead must be at most 50 characters")
        String relationshipToHead,

        @NotNull(message = "residenceType is required")
        ResidenceType residenceType,

        @NotNull(message = "effectiveDate is required")
        LocalDate effectiveDate,

        @Size(max = 500, message = "reason must be at most 500 characters")
        String reason) {}
