package vn.bluemoon.sepay.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import vn.bluemoon.common.entity.BaseEntity;
import vn.bluemoon.user.entity.User;

@Getter
@Setter
@Entity
@Table(name = "bank_transactions")
public class BankTransaction extends BaseEntity {

    @Column(name = "provider", nullable = false, length = 30, updatable = false)
    private String provider;

    @Column(name = "provider_transaction_id", nullable = false, length = 100, updatable = false)
    private String providerTransactionId;

    @Column(name = "bank_reference_code", length = 100, updatable = false)
    private String bankReferenceCode;

    @Column(name = "account_number", nullable = false, length = 50, updatable = false)
    private String accountNumber;

    @Column(name = "transfer_type", nullable = false, length = 10, updatable = false)
    private String transferType;

    @Column(name = "amount", nullable = false, precision = 15, scale = 2, updatable = false)
    private BigDecimal amount;

    @Column(name = "content", length = 1000, updatable = false)
    private String content;

    @Column(name = "transaction_time", nullable = false, updatable = false)
    private Instant transactionTime;

    @Column(name = "matched_reference_code", length = 32)
    private String matchedReferenceCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private BankTransactionStatus status;

    @Column(name = "review_note", length = 500)
    private String reviewNote;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resolved_by")
    private User resolvedBy;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "raw_payload", columnDefinition = "json")
    private String rawPayload;
}
