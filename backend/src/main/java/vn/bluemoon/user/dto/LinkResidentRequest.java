package vn.bluemoon.user.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Whitelist payload for {@code PUT /api/admin/users/{id}/link-resident}.
 */
public record LinkResidentRequest(
        @NotNull @Min(1) Long residentId) {
}
