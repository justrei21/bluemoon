package vn.bluemoon.billing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record InvoiceCancelRequest(

        @NotBlank(message = "cancelReason is required")
        @Size(max = 500, message = "cancelReason must not exceed 500 characters")
        String cancelReason
) {}
