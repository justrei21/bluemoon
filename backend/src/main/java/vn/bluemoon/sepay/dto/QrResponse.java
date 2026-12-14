package vn.bluemoon.sepay.dto;

import java.math.BigDecimal;

public record QrResponse(
        PaymentTargetType targetType,
        Long targetId,
        BigDecimal amount,
        String paymentReferenceCode,
        String qrCodeUrl,
        String bankCode,
        String accountNumber,
        String accountName,
        String status) {
}
