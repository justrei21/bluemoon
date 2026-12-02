package vn.bluemoon.resident.entity;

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
@Table(name = "residents")
public class Resident extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "household_id", nullable = false)
    private Household household;

    @Column(name = "full_name", nullable = false, length = 150)
    private String fullName;

    @Column(name = "date_of_birth", nullable = false)
    private LocalDate dateOfBirth;

    @Enumerated(EnumType.STRING)
    @Column(name = "gender", nullable = false, length = 10)
    private Gender gender;

    @Column(name = "identity_number", unique = true, length = 30)
    private String identityNumber;

    @Column(name = "phone", length = 20)
    private String phone;

    @Column(name = "relationship_to_head", nullable = false, length = 50)
    private String relationshipToHead;

    @Enumerated(EnumType.STRING)
    @Column(name = "residence_type", nullable = false, length = 20)
    private ResidenceType residenceType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ResidentStatus status;

    @Column(name = "deleted", nullable = false)
    private boolean deleted = false;
}
