package vn.bluemoon.billing.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import vn.bluemoon.billing.entity.InvoiceStatus;

public record InvoiceResponse(
        Long id,
        Long householdId,
        Long apartmentId,
        String number,
        BigDecimal totalAmount,
        InvoiceStatus status,
        LocalDate dueDate,
        String apartmentCode,
        String headName,
        String paymentReferenceCode,
        String cancelReason,
        Instant cancelledAt,
        Instant createdAt,
        Instant updatedAt,
        List<InvoiceItemResponse> items
) {}
