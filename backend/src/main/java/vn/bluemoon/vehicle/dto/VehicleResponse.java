package vn.bluemoon.vehicle.dto;

import java.time.Instant;
import java.time.LocalDate;
import vn.bluemoon.vehicle.entity.VehicleStatus;
import vn.bluemoon.vehicle.entity.VehicleType;

public record VehicleResponse(
        Long id,
        Long householdId,
        String householdCode,
        String apartmentCode,
        String plate,
        VehicleType type,
        LocalDate registeredFrom,
        LocalDate registeredTo,
        VehicleStatus status,
        boolean deleted,
        Instant createdAt,
        Instant updatedAt) {}
