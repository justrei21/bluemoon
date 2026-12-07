package vn.bluemoon.payment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import vn.bluemoon.billing.entity.Bill;
import vn.bluemoon.billing.entity.Invoice;
import vn.bluemoon.common.entity.BaseEntity;
import vn.bluemoon.contribution.entity.ResidentContribution;

@Getter
@Setter
@Entity
@Table(name = "payment_references")
public class PaymentReference extends BaseEntity {

    @Column(name = "code", nullable = false, unique = true, length = 32, updatable = false)
    private String code;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "invoice_id", unique = true, updatable = false)
    private Invoice invoice;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "bill_id", unique = true, updatable = false)
    private Bill bill;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resident_contribution_id", unique = true, updatable = false)
    private ResidentContribution residentContribution;
}
