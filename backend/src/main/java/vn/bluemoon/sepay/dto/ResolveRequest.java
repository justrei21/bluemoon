package vn.bluemoon.sepay.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ResolveRequest(
        @NotNull PaymentTargetType targetType,
        @NotNull @Min(1) Long targetId,
        @NotBlank @Size(max = 500) String reviewNote) {
}
