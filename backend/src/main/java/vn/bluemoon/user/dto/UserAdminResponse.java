package vn.bluemoon.user.dto;

import java.time.Instant;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;

/**
 * Administrative view of a user account, including {@code tokenVersion} and linked residency metadata
 * while strictly excluding {@code passwordHash}.
 */
public record UserAdminResponse(
        Long id,
        String username,
        String fullName,
        String email,
        String phone,
        UserRole role,
        UserStatus status,
        int tokenVersion,
        Long residentId,
        String residentName,
        Long householdId,
        String apartmentCode,
        Instant createdAt,
        Instant updatedAt) {
}
