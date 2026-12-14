package vn.bluemoon.complaint.dto;

import java.time.Instant;
import vn.bluemoon.complaint.entity.ComplaintCategory;
import vn.bluemoon.complaint.entity.ComplaintStatus;

public record ComplaintResponse(
        Long id,
        Long householdId,
        String apartmentCode,
        Long createdByUserId,
        String title,
        String content,
        ComplaintCategory category,
        ComplaintStatus status,
        String adminResponse,
        Long handledByUserId,
        Instant handledAt,
        Instant createdAt,
        Instant updatedAt) {
}
