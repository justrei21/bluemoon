package vn.bluemoon.vehicle.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record CancelVehicleRequest(
        @NotNull(message = "registeredTo is required")
        LocalDate registeredTo) {}
