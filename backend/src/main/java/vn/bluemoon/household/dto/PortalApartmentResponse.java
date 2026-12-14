package vn.bluemoon.household.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.entity.ApartmentType;

/**
 * Resident portal view of the caller's currently linked apartment and active household.
 */
public record PortalApartmentResponse(
        Long apartmentId,
        String apartmentCode,
        Integer floorNumber,
        ApartmentType apartmentType,
        BigDecimal area,
        ApartmentStatus apartmentStatus,
        Long householdId,
        String householdCode,
        LocalDate householdStartDate,
        String headResidentName
) {}
