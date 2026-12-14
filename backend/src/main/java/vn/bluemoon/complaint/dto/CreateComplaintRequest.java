package vn.bluemoon.complaint.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import vn.bluemoon.complaint.entity.ComplaintCategory;

/**
 * Whitelisted body for a new complaint: no householdId/userId/status (server-assigned).
 */
public record CreateComplaintRequest(
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(max = 5000) String content,
        @NotNull ComplaintCategory category) {
}
