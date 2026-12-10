package vn.bluemoon.user.dto;

import java.time.Instant;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;

/**
 * Public profile view of an authenticated user, excluding password hash and internal token version.
 */
public record UserProfileResponse(
        Long id,
        String username,
        String fullName,
        String email,
        String phone,
        UserRole role,
        UserStatus status,
        Long residentId,
        Long householdId,
        String apartmentCode,
        Instant createdAt,
        Instant updatedAt) {
}
