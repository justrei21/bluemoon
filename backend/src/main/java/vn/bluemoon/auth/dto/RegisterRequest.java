package vn.bluemoon.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Whitelist DTO for {@code POST /api/auth/register}. Unknown fields such as {@code role} or
 * {@code status} are rejected with HTTP 400 by strict Jackson deserialization.
 */
public record RegisterRequest(
        @NotBlank @Size(min = 3, max = 50) String username,
        @NotBlank @Size(min = 8, max = 72) String password,
        @NotBlank @Size(min = 1, max = 150) String fullName,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(min = 8, max = 20) String phone) {

    public RegisterRequest {
        username = trimIfNotNull(username);
        fullName = trimIfNotNull(fullName);
        email = trimIfNotNull(email);
        phone = trimIfNotNull(phone);
    }

    private static String trimIfNotNull(String value) {
        return value == null ? null : value.trim();
    }
}
