package vn.bluemoon.resident.dto;

import java.time.Instant;
import java.time.LocalDate;
import vn.bluemoon.resident.entity.TemporaryStayStatus;

/**
 * API response DTO representing a temporary residence registration record.
 */
public record TemporaryResidenceResponse(
        Long id,
        Long residentId,
        String residentName,
        Long householdId,
        String householdCode,
        String apartmentCode,
        LocalDate fromDate,
        LocalDate toDate,
        String permanentAddress,
        String reason,
        TemporaryStayStatus status,
        Instant createdAt,
        Instant updatedAt) {}
