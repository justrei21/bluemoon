package vn.bluemoon.resident.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * Whitelisted payload for registering a temporary absence period for an active permanent resident.
 */
public record CreateTemporaryAbsenceRequest(
        @NotNull(message = "residentId is required")
        @Min(value = 1, message = "residentId must be >= 1")
        Long residentId,

        @NotNull(message = "fromDate is required")
        LocalDate fromDate,

        @NotNull(message = "toDate is required")
        LocalDate toDate,

        @NotBlank(message = "destination is required")
        @Size(max = 500, message = "destination must be at most 500 characters")
        String destination,

        @NotBlank(message = "reason is required")
        @Size(max = 500, message = "reason must be at most 500 characters")
        String reason) {}
