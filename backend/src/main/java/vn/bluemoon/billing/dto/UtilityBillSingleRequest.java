package vn.bluemoon.billing.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record UtilityBillSingleRequest(
        @NotNull @Min(2000) @Max(2100) Integer year,
        @NotNull @Min(1) @Max(12) Integer month,
        @NotNull LocalDate dueDate,
        @NotBlank @Size(max = 20) String apartmentCode,
        @NotNull UtilityFeeTypeCode feeTypeCode,
        @NotNull @Digits(integer = 13, fraction = 2) BigDecimal amount,
        @Digits(integer = 13, fraction = 2) BigDecimal usageQuantity,
        @Size(max = 100) String providerNoticeCode) {
}
