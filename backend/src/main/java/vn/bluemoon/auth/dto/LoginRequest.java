package vn.bluemoon.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Whitelist DTO for {@code POST /api/auth/login}.
 */
public record LoginRequest(
        @NotBlank @Size(min = 1, max = 50) String username,
        @NotBlank @Size(min = 1, max = 100) String password) {

    public LoginRequest {
        username = username == null ? null : username.trim();
    }
}
