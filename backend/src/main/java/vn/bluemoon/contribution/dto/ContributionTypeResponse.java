package vn.bluemoon.contribution.dto;

import java.time.Instant;
import vn.bluemoon.contribution.entity.ContributionType;

public record ContributionTypeResponse(
        Long id,
        String name,
        String description,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
    public static ContributionTypeResponse from(ContributionType ct) {
        return new ContributionTypeResponse(
                ct.getId(), ct.getName(), ct.getDescription(),
                ct.isActive(), ct.getCreatedAt(), ct.getUpdatedAt());
    }
}
