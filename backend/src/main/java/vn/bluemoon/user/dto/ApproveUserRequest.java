package vn.bluemoon.user.dto;

import jakarta.validation.constraints.Min;

/**
 * Optional whitelist payload for {@code PUT /api/admin/users/{id}/approve}.
 */
public record ApproveUserRequest(
        @Min(1) Long residentId) {
}
