package vn.bluemoon.vehicle.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;
import vn.bluemoon.common.entity.BaseEntity;
import vn.bluemoon.household.entity.Household;

@Getter
@Setter
@Entity
@Table(name = "vehicles")
public class Vehicle extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "household_id", nullable = false)
    private Household household;

    @Column(name = "plate", nullable = false, length = 20)
    private String plate;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 15)
    private VehicleType type;

    @Column(name = "registered_from", nullable = false)
    private LocalDate registeredFrom;

    @Column(name = "registered_to")
    private LocalDate registeredTo;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private VehicleStatus status;

    @Column(name = "deleted", nullable = false)
    private boolean deleted = false;

    @Column(name = "active_plate", length = 20, insertable = false, updatable = false)
    private String activePlate;
}
