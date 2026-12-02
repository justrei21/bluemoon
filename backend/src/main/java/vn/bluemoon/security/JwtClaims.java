package vn.bluemoon.security;

import vn.bluemoon.user.entity.UserRole;

/**
 * Parsed JWT claims extracted after signature, algorithm, and expiration verification.
 */
public record JwtClaims(Long userId, UserRole role, int tokenVersion) {
}
