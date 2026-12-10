package vn.bluemoon.contribution.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import vn.bluemoon.contribution.entity.Contribution;
import vn.bluemoon.contribution.entity.ContributionStatus;

public record ContributionResponse(
        Long id,
        Long contributionTypeId,
        String contributionTypeName,
        String title,
        LocalDate startDate,
        LocalDate endDate,
        BigDecimal targetAmount,
        BigDecimal currentAmount,
        ContributionStatus status,
        Instant createdAt,
        Instant updatedAt
) {
    public static ContributionResponse from(Contribution c) {
        return new ContributionResponse(
                c.getId(),
                c.getContributionType().getId(),
                c.getContributionType().getName(),
                c.getTitle(),
                c.getStartDate(),
                c.getEndDate(),
                c.getTargetAmount(),
                c.getCurrentAmount(),
                c.getStatus(),
                c.getCreatedAt(),
                c.getUpdatedAt());
    }
}
