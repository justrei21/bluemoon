package vn.bluemoon.billing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record UtilityBillItemRequest(
        @NotBlank @Size(max = 20) String apartmentCode,
        @NotNull UtilityFeeTypeCode feeTypeCode,
        BigDecimal amount,
        BigDecimal usageQuantity,
        @Size(max = 100) String providerNoticeCode) {
}
