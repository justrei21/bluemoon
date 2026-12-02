package vn.bluemoon.fee.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import vn.bluemoon.common.entity.BaseEntity;

@Getter
@Setter
@Entity
@Table(name = "fee_types")
public class FeeType extends BaseEntity {

    @Enumerated(EnumType.STRING)
    @Column(name = "code", nullable = false, unique = true, length = 30)
    private FeeTypeCode code;

    @Column(name = "name", nullable = false, length = 100)
    private String name;
}
