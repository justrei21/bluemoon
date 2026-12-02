package vn.bluemoon.billing.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;
import vn.bluemoon.common.entity.BaseEntity;

@Getter
@Setter
@Entity
@Table(name = "collection_periods")
public class CollectionPeriod extends BaseEntity {

    @Column(name = "year", nullable = false)
    private Short year;

    @Column(name = "month", nullable = false)
    private Byte month;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;
}
