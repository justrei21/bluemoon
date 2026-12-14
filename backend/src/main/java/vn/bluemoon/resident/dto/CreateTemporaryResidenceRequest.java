package vn.bluemoon.resident.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import vn.bluemoon.resident.entity.Gender;

/**
 * Whitelisted payload for registering a temporary residence period
 * (either creating a new {@code TEMPORARY} resident or reusing an existing one).
 */
public record CreateTemporaryResidenceRequest(
        @Min(value = 1, message = "residentId must be >= 1")
        Long residentId,

        @NotNull(message = "householdId is required")
        @Min(value = 1, message = "householdId must be >= 1")
        Long householdId,

        @Size(max = 150, message = "fullName must be at most 150 characters")
        String fullName,

        LocalDate dateOfBirth,

        Gender gender,

        @Size(max = 30, message = "identityNumber must be at most 30 characters")
        String identityNumber,

        @Size(max = 20, message = "phone must be at most 20 characters")
        String phone,

        @Size(max = 50, message = "relationshipToHead must be at most 50 characters")
        String relationshipToHead,

        @NotNull(message = "fromDate is required")
        LocalDate fromDate,

        @NotNull(message = "toDate is required")
        LocalDate toDate,

        @NotBlank(message = "permanentAddress is required")
        @Size(max = 500, message = "permanentAddress must be at most 500 characters")
        String permanentAddress,

        @NotBlank(message = "reason is required")
        @Size(max = 500, message = "reason must be at most 500 characters")
        String reason) {}
