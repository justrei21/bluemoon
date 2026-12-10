package vn.bluemoon.billing.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import vn.bluemoon.billing.entity.BillStatus;
import vn.bluemoon.fee.entity.FeeTypeCode;

public record BillResponse(
        Long id,
        Long householdId,
        Long apartmentId,
        Long collectionPeriodId,
        int year,
        int month,
        FeeTypeCode feeTypeCode,
        String feeTypeName,
        Long feeRateId,
        BigDecimal amount,
        BillStatus status,
        LocalDate dueDate,
        String apartmentCode,
        BigDecimal unitPrice,
        BigDecimal area,
        Integer vehicleCount,
        String vehiclePlates,
        BigDecimal usageQuantity,
        String providerNoticeCode,
        Long activeInvoiceId,
        String paymentReferenceCode,
        String qrCodeUrl,
        String cancelReason,
        Instant cancelledAt,
        Instant createdAt,
        Instant updatedAt) {
}
