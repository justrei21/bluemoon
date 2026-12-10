package vn.bluemoon.statistics.dto;

import java.math.BigDecimal;

public record BillingStatisticsResponse(
        BigDecimal totalDue,
        BigDecimal totalPaid,
        BigDecimal totalUnpaid,
        BigDecimal totalOverdue,
        double collectionRate
) {}
