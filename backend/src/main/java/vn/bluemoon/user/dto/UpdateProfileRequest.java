package vn.bluemoon.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Whitelist DTO for {@code PUT /api/me}. Rejects unknown fields via strict Jackson configuration.
 */
public record UpdateProfileRequest(
        @NotBlank @Size(min = 1, max = 150) String fullName,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(min = 8, max = 20) String phone) {

    public UpdateProfileRequest {
        fullName = trimIfNotNull(fullName);
        email = trimIfNotNull(email);
        phone = trimIfNotNull(phone);
    }

    private static String trimIfNotNull(String value) {
        return value == null ? null : value.trim();
    }
}
