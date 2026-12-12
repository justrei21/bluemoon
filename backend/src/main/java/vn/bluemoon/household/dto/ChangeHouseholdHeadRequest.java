package vn.bluemoon.household.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record ChangeHouseholdHeadRequest(
        @NotNull(message = "headResidentId is required")
        @Min(value = 1, message = "headResidentId must be >= 1")
        Long headResidentId,

        @NotNull(message = "effectiveDate is required")
        LocalDate effectiveDate,

        @Size(max = 500, message = "reason must be at most 500 characters")
        String reason) {}
