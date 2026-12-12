package vn.bluemoon.resident.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import vn.bluemoon.resident.entity.ResidencyChangeType;

/**
 * Whitelisted payload for recording an append-only residency change event.
 */
public record RecordResidencyChangeRequest(
        @NotNull(message = "residentId is required")
        @Min(value = 1, message = "residentId must be >= 1")
        Long residentId,

        @NotNull(message = "type is required")
        ResidencyChangeType type,

        @Min(value = 1, message = "toHouseholdId must be >= 1")
        Long toHouseholdId,

        @Size(max = 50, message = "relationshipToHead must be at most 50 characters")
        String relationshipToHead,

        @NotNull(message = "effectiveDate is required")
        LocalDate effectiveDate,

        @Size(max = 500, message = "reason must be at most 500 characters")
        String reason) {}
