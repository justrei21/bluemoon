package vn.bluemoon.sepay.dto;

import java.math.BigDecimal;
import java.time.Instant;
import vn.bluemoon.sepay.entity.BankTransaction;
import vn.bluemoon.sepay.entity.BankTransactionStatus;

public record BankTransactionResponse(
        Long id,
        String provider,
        String providerTransactionId,
        String bankReferenceCode,
        String accountNumber,
        String transferType,
        BigDecimal amount,
        String content,
        Instant transactionTime,
        String matchedReferenceCode,
        BankTransactionStatus status,
        String reviewNote,
        Long resolvedByUserId,
        Instant resolvedAt,
        Instant createdAt) {

    public static BankTransactionResponse from(BankTransaction tx) {
        return new BankTransactionResponse(
                tx.getId(),
                tx.getProvider(),
                tx.getProviderTransactionId(),
                tx.getBankReferenceCode(),
                tx.getAccountNumber(),
                tx.getTransferType(),
                tx.getAmount(),
                tx.getContent(),
                tx.getTransactionTime(),
                tx.getMatchedReferenceCode(),
                tx.getStatus(),
                tx.getReviewNote(),
                tx.getResolvedBy() != null ? tx.getResolvedBy().getId() : null,
                tx.getResolvedAt(),
                tx.getCreatedAt());
    }
}
