package vn.bluemoon.fee.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.time.LocalDate;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.fee.entity.FeeTypeCode;

public record CreateFeeRateRequest(
        @NotNull FeeTypeCode feeTypeCode,
        ApartmentType apartmentType,
        @NotNull @Positive BigDecimal unitPrice,
        @NotNull LocalDate effectiveFrom) {
}
