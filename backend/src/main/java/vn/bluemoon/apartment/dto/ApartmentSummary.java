package vn.bluemoon.apartment.dto;

import java.math.BigDecimal;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.entity.ApartmentType;

/**
 * Read-only apartment summary DTO exposed to other modules (e.g. Group A billing).
 */
public record ApartmentSummary(
        Long id,
        String code,
        BigDecimal area,
        ApartmentType type,
        ApartmentStatus status) {
}
