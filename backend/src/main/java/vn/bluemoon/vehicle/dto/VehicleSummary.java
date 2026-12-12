package vn.bluemoon.vehicle.dto;

import vn.bluemoon.vehicle.entity.VehicleType;

/**
 * Read-only vehicle summary DTO exposed to other modules (e.g. Group A billing).
 */
public record VehicleSummary(
        Long id,
        Long householdId,
        String plate,
        VehicleType type) {
}
