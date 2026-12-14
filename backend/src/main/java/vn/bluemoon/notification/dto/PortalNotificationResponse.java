package vn.bluemoon.notification.dto;

import java.time.Instant;
import vn.bluemoon.notification.entity.NotificationType;

public record PortalNotificationResponse(
        Long id,
        Long notificationId,
        String title,
        String content,
        NotificationType type,
        Long collectionPeriodId,
        boolean read,
        Instant readAt,
        Instant createdAt
) {}
