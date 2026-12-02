package vn.bluemoon.fee.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.common.entity.BaseEntity;

@Getter
@Setter
@Entity
@Table(name = "fee_rates")
public class FeeRate extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fee_type_id", nullable = false)
    private FeeType feeType;

    @Enumerated(EnumType.STRING)
    @Column(name = "apartment_type", length = 20)
    private ApartmentType apartmentType;

    @Column(name = "apartment_type_key", length = 20, insertable = false, updatable = false)
    private String apartmentTypeKey;

    @Column(name = "unit_price", nullable = false, precision = 15, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;
}
