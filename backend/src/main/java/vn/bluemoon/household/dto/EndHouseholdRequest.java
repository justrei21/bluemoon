package vn.bluemoon.household.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record EndHouseholdRequest(
        @NotNull(message = "endDate is required")
        LocalDate endDate,

        @Size(max = 500, message = "reason must be at most 500 characters")
        String reason) {}
