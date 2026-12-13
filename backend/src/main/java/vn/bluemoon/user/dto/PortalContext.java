package vn.bluemoon.user.dto;

import java.util.Objects;

/**
 * Verified residence scope of the calling {@code USER}. Every portal query must be filtered by
 * {@code householdId}/{@code apartmentId} taken from this record, never from request input.
 */
public record PortalContext(Long userId, Long residentId, Long householdId, Long apartmentId) {

    public PortalContext {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(residentId, "residentId must not be null");
        Objects.requireNonNull(householdId, "householdId must not be null");
        Objects.requireNonNull(apartmentId, "apartmentId must not be null");
    }
}
