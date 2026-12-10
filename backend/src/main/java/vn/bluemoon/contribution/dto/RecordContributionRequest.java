package vn.bluemoon.contribution.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record RecordContributionRequest(
        @NotNull Long householdId,
        Long residentId,
        @NotNull @DecimalMin(value = "0.01") BigDecimal amount,
        @NotBlank @Size(max = 150) String payerName,
        @NotBlank @Size(max = 64) String idempotencyKey
) {}
