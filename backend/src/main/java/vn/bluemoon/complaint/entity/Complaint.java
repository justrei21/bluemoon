package vn.bluemoon.complaint.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import vn.bluemoon.common.entity.BaseEntity;

/**
 * Resident complaint (P3-01). Household and author are always taken from the caller's PortalContext.
 */
@Getter
@Setter
@Entity
@Table(name = "complaints")
public class Complaint extends BaseEntity {

    @Column(name = "household_id", nullable = false, updatable = false)
    private Long householdId;

    @Column(name = "created_by_user_id", nullable = false, updatable = false)
    private Long createdByUserId;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "content", nullable = false, columnDefinition = "text")
    private String content;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 20)
    private ComplaintCategory category;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ComplaintStatus status;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "admin_response", columnDefinition = "text")
    private String adminResponse;

    @Column(name = "handled_by")
    private Long handledByUserId;

    @Column(name = "handled_at")
    private Instant handledAt;
}
