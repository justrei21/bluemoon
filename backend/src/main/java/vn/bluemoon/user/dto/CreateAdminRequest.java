package vn.bluemoon.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Whitelist DTO for {@code POST /api/admin/users/admins}. Rejects unknown fields such as
 * {@code role} or {@code status} via strict Jackson configuration.
 */
public record CreateAdminRequest(
        @NotBlank @Size(min = 3, max = 50) String username,
        @NotBlank @Size(min = 8, max = 72) String password,
        @NotBlank @Size(min = 1, max = 150) String fullName,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(min = 8, max = 20) String phone) {

    public CreateAdminRequest {
        username = trimIfNotNull(username);
        fullName = trimIfNotNull(fullName);
        email = trimIfNotNull(email);
        phone = trimIfNotNull(phone);
    }

    private static String trimIfNotNull(String value) {
        return value == null ? null : value.trim();
    }
}
