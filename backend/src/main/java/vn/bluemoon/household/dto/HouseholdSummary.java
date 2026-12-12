package vn.bluemoon.household.dto;

/**
 * Read-only household summary DTO exposed to other modules (e.g. Group A billing).
 */
public record HouseholdSummary(
        Long id,
        String apartmentCode,
        Long apartmentId,
        String headResidentName) {
}
