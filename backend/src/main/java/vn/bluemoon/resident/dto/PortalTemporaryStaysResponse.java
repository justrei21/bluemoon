package vn.bluemoon.resident.dto;

import java.util.List;

/**
 * Aggregated resident portal view of temporary residences and temporary absences in the caller's household.
 */
public record PortalTemporaryStaysResponse(
        List<TemporaryResidenceResponse> temporaryResidences,
        List<TemporaryAbsenceResponse> temporaryAbsences
) {}
