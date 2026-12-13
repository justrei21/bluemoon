package vn.bluemoon.notification.dto;

import java.time.Instant;
import vn.bluemoon.notification.entity.NotificationType;

public record AdminNotificationResponse(
        Long id,
        String title,
        String content,
        NotificationType type,
        Long collectionPeriodId,
        long recipientCount,
        long readCount,
        Long createdByUserId,
        Instant createdAt
) {}
