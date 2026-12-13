package vn.bluemoon.notification.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record CreateNotificationRequest(
        @NotBlank(message = "title is required")
        @Size(max = 200, message = "title must not exceed 200 characters")
        String title,

        @NotBlank(message = "content is required")
        @Size(max = 5000, message = "content must not exceed 5000 characters")
        String content,

        List<@NotNull @Min(1) Long> targetUserIds
) {}
