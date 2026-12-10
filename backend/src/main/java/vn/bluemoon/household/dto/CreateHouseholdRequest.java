package vn.bluemoon.household.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record CreateHouseholdRequest(
        @NotNull(message = "apartmentId is required")
        @Min(value = 1, message = "apartmentId must be >= 1")
        Long apartmentId,

        @NotBlank(message = "code is required")
        @Size(max = 30, message = "code must be at most 30 characters")
        String code,

        @NotNull(message = "startDate is required")
        LocalDate startDate,

        @NotNull(message = "headResident is required")
        @Valid
        CreateInitialResidentPayload headResident) {}
