package vn.bluemoon.billing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CancelBillRequest(
        @NotBlank @Size(max = 500) String reason) {
}
