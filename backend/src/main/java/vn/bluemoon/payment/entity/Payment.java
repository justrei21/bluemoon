package vn.bluemoon.payment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;
import vn.bluemoon.billing.entity.Bill;
import vn.bluemoon.billing.entity.Invoice;
import vn.bluemoon.common.entity.BaseEntity;
import vn.bluemoon.contribution.entity.ResidentContribution;
import vn.bluemoon.user.entity.User;

@Getter
@Setter
@Entity
@Table(name = "payments")
public class Payment extends BaseEntity {

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "invoice_id", unique = true, updatable = false)
    private Invoice invoice;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "bill_id", unique = true, updatable = false)
    private Bill bill;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resident_contribution_id", unique = true, updatable = false)
    private ResidentContribution residentContribution;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "collected_by", updatable = false)
    private User collectedBy;

    @Column(name = "amount", nullable = false, precision = 15, scale = 2, updatable = false)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(name = "method", nullable = false, length = 20, updatable = false)
    private PaymentMethod method;

    @Column(name = "payer_name", nullable = false, length = 150, updatable = false)
    private String payerName;

    @Column(name = "paid_at", nullable = false, updatable = false)
    private Instant paidAt;

    @Column(name = "note", length = 500, updatable = false)
    private String note;

    @Column(name = "bank_transaction_id", updatable = false)
    private Long bankTransactionId;
}
