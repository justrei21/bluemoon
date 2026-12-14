package vn.bluemoon.passwordreset.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Whitelist body for {@code POST /api/auth/forgot-password}. The email is optional; when present it must match
 * the account's stored email (SPEC 2.2). Unknown fields are rejected with 400.
 */
public record ForgotPasswordRequest(
        @NotBlank @Size(max = 50) String username,
        @Email @Size(max = 254) String email) {
}
