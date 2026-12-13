package vn.bluemoon.notification.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record BillingMonthlyNotificationRequest(
        @NotNull(message = "year is required")
        @Min(value = 2000, message = "year must be between 2000 and 2100")
        @Max(value = 2100, message = "year must be between 2000 and 2100")
        Integer year,

        @NotNull(message = "month is required")
        @Min(value = 1, message = "month must be between 1 and 12")
        @Max(value = 12, message = "month must be between 1 and 12")
        Integer month,

        @Size(max = 200, message = "title must not exceed 200 characters")
        String title,

        @Size(max = 5000, message = "content must not exceed 5000 characters")
        String content
) {}
