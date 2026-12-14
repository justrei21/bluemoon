package vn.bluemoon.passwordreset.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Whitelist body for {@code POST /api/auth/reset-password}. The new password follows the system rule (8..72 chars,
 * BCrypt limit) and is not silently trimmed.
 */
public record ResetPasswordRequest(
        @NotBlank @Size(max = 50) String username,
        @NotBlank @Pattern(regexp = "\\d{6}") String otp,
        @NotBlank @Size(min = 8, max = 72) String newPassword) {
}
