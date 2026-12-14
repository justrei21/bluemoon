package vn.bluemoon.resident.dto;

import java.time.Instant;
import java.time.LocalDate;
import vn.bluemoon.resident.entity.TemporaryStayStatus;

/**
 * API response DTO representing a temporary absence registration record.
 */
public record TemporaryAbsenceResponse(
        Long id,
        Long residentId,
        String residentName,
        Long householdId,
        String apartmentCode,
        LocalDate fromDate,
        LocalDate toDate,
        String destination,
        String reason,
        TemporaryStayStatus status,
        Instant createdAt,
        Instant updatedAt) {}
