package vn.bluemoon.sepay.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record ContributionQrRequest(
        @NotNull @DecimalMin("1000") @Digits(integer = 13, fraction = 2) BigDecimal amount,
        @Size(max = 150) String payerName,
        @Size(max = 64) String idempotencyKey) {
}
