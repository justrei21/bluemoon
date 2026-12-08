package vn.bluemoon.auth.dto;

import java.time.Instant;
import vn.bluemoon.user.dto.UserProfileResponse;

/**
 * Response payload returned with HTTP 200 after successful authentication.
 */
public record LoginResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        Instant expiresAt,
        UserProfileResponse user) {
}
