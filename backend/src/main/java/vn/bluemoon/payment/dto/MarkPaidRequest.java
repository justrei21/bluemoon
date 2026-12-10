package vn.bluemoon.payment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import vn.bluemoon.payment.entity.PaymentMethod;

public record MarkPaidRequest(

        @NotBlank(message = "payerName is required")
        @Size(max = 150, message = "payerName must not exceed 150 characters")
        String payerName,

        @NotNull(message = "method is required")
        PaymentMethod method,

        @Size(max = 500, message = "note must not exceed 500 characters")
        String note
) {}
