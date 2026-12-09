package vn.bluemoon.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Whitelist DTO for {@code PUT /api/me/password}. Passwords are validated without silent trimming.
 */
public record ChangePasswordRequest(
        @NotBlank @Size(min = 1, max = 100) String oldPassword,
        @NotBlank @Size(min = 8, max = 72) String newPassword) {
}
