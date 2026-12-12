package vn.bluemoon.fee.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.fee.entity.FeeTypeCode;

public record FeeRateResponse(
        Long id,
        Long feeTypeId,
        FeeTypeCode feeTypeCode,
        ApartmentType apartmentType,
        BigDecimal unitPrice,
        LocalDate effectiveFrom,
        Instant createdAt) {
}
