package vn.bluemoon.complaint.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import vn.bluemoon.complaint.entity.ComplaintStatus;

/**
 * Admin update: new status plus optional response shown to the resident.
 */
public record UpdateComplaintRequest(
        @NotNull ComplaintStatus status,
        @Size(max = 5000) String adminResponse) {
}
