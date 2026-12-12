package vn.bluemoon.resident.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * Whitelisted payload for converting an active temporary resident into a permanent resident.
 */
public record ConvertPermanentRequest(
        @NotBlank(message = "relationshipToHead is required")
        @Size(max = 50, message = "relationshipToHead must be at most 50 characters")
        String relationshipToHead,

        @NotNull(message = "effectiveDate is required")
        LocalDate effectiveDate,

        @Size(max = 500, message = "reason must be at most 500 characters")
        String reason) {}
