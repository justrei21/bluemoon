package vn.bluemoon.statistics.dto;

import java.math.BigDecimal;

public record ContributionStatisticsResponse(
        Long contributionId,
        String title,
        BigDecimal targetAmount,
        BigDecimal currentAmount,
        long paidCount,
        long uniqueHouseholds,
        double progressPercent
) {}
