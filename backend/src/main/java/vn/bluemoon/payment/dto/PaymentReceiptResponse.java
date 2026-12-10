package vn.bluemoon.payment.dto;

import java.math.BigDecimal;
import java.time.Instant;
import vn.bluemoon.payment.entity.PaymentMethod;

public record PaymentReceiptResponse(
        Long paymentId,
        Long invoiceId,
        Long billId,
        String payerName,
        PaymentMethod method,
        BigDecimal amount,
        Instant paidAt,
        String note,
        String collectedByName
) {}
