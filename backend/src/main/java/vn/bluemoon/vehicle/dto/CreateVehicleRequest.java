package vn.bluemoon.vehicle.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import vn.bluemoon.vehicle.entity.VehicleType;

public record CreateVehicleRequest(
        @NotNull(message = "householdId is required")
        @Min(value = 1, message = "householdId must be >= 1")
        Long householdId,

        @NotBlank(message = "plate is required")
        @Size(min = 3, max = 20, message = "plate must be between 3 and 20 characters")
        String plate,

        @NotNull(message = "type is required")
        VehicleType type,

        @NotNull(message = "registeredFrom is required")
        LocalDate registeredFrom) {}
