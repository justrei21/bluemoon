package vn.bluemoon.sepay.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** External SePay payload: unknown fields are tolerated because the provider may add new ones. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SePayWebhookRequest(
        @NotNull Long id,
        String gateway,
        String transactionDate,
        @NotBlank String accountNumber,
        String subAccount,
        String code,
        String content,
        @NotBlank String transferType,
        String description,
        @NotNull BigDecimal transferAmount,
        String referenceCode,
        BigDecimal accumulated) {
}
