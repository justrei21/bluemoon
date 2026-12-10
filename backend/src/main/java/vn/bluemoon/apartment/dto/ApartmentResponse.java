package vn.bluemoon.apartment.dto;

import java.math.BigDecimal;
import java.time.Instant;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.entity.ApartmentType;

public record ApartmentResponse(
        Long id,
        Long floorId,
        Integer floorNumber,
        String code,
        BigDecimal area,
        ApartmentType type,
        ApartmentStatus status,
        boolean deleted,
        Long activeHouseholdId,
        String activeHouseholdCode,
        Instant createdAt,
        Instant updatedAt) {}
