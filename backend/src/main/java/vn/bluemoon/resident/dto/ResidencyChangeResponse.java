package vn.bluemoon.resident.dto;

import java.time.Instant;
import java.time.LocalDate;
import vn.bluemoon.resident.entity.ResidencyChangeType;

/**
 * API response DTO representing an append-only residency change history entry.
 */
public record ResidencyChangeResponse(
        Long id,
        Long residentId,
        String residentName,
        Long fromHouseholdId,
        String fromHouseholdCode,
        Long toHouseholdId,
        String toHouseholdCode,
        Long recordedByUserId,
        String recordedByUsername,
        ResidencyChangeType type,
        LocalDate effectiveDate,
        String reason,
        Instant createdAt) {}
