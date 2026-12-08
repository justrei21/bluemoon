package vn.bluemoon.auth.dto;

import java.time.Instant;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;

/**
 * Response payload returned with HTTP 201 after self-registration.
 */
public record RegisterResponse(
        Long id,
        String username,
        String fullName,
        String email,
        String phone,
        UserRole role,
        UserStatus status,
        Instant createdAt) {
}
