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
        FeeTypeCode feeTypeCode,
        BigDecimal amount,
        BillStatus status,
        LocalDate dueDate,
        String apartmentCode,
        BigDecimal unitPrice,
        BigDecimal area,
        Integer vehicleCount,
        BigDecimal usageQuantity,
        String paymentReferenceCode,
        String cancelReason,
        Instant createdAt,
        boolean inActiveInvoice
) {}
