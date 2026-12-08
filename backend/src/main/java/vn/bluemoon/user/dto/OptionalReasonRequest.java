package vn.bluemoon.user.dto;

import jakarta.validation.constraints.Size;

/**
 * Optional reason payload shared by {@code reject} and {@code lock} admin user actions.
 */
public record OptionalReasonRequest(
        @Size(max = 500) String reason) {

    public OptionalReasonRequest {
        reason = reason == null ? null : reason.trim();
    }

    public String normalizedReason() {
        return (reason == null || reason.isEmpty()) ? null : reason;
    }
}
