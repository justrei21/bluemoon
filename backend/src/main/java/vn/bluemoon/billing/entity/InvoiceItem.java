package vn.bluemoon.billing.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;
import vn.bluemoon.common.entity.BaseEntity;
import vn.bluemoon.fee.entity.FeeTypeCode;

@Getter
@Setter
@Entity
@Table(name = "invoice_items")
public class InvoiceItem extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false)
    private Invoice invoice;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bill_id", nullable = false)
    private Bill bill;

    @Enumerated(EnumType.STRING)
    @Column(name = "fee_type_code", nullable = false, length = 30)
    private FeeTypeCode feeTypeCode;

    @Column(name = "amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Column(name = "unit_price", precision = 15, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "area", precision = 15, scale = 2)
    private BigDecimal area;

    @Column(name = "vehicle_count")
    private Integer vehicleCount;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Column(name = "active_bill_id", insertable = false, updatable = false)
    private Long activeBillId;
}
