package vn.bluemoon.security;

import java.util.Objects;
import vn.bluemoon.user.entity.UserRole;

/**
 * Authenticated principal stored in the Spring Security context.
 */
public record AuthPrincipal(Long userId, UserRole role) {

    public AuthPrincipal {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(role, "role must not be null");
    }
}
