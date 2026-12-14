package vn.bluemoon.billing.dto;

import java.math.BigDecimal;

public record PortalBillingSummaryResponse(
        BigDecimal totalUnpaid,
        BigDecimal totalOverdue,
        long unpaidBillCount,
        long unpaidInvoiceCount,
        BigDecimal totalPaidThisYear,
        BigDecimal totalContributed) {
}
