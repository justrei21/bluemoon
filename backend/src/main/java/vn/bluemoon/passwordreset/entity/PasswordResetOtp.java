package vn.bluemoon.passwordreset.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;
import vn.bluemoon.common.entity.BaseEntity;

/**
 * Hashed one-time code for resetting a password (P3-02). The plaintext OTP is never persisted or logged.
 */
@Getter
@Setter
@Entity
@Table(name = "password_reset_otps")
public class PasswordResetOtp extends BaseEntity {

    public static final int MAX_ATTEMPTS = 5;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(name = "otp_hash", nullable = false, length = 100, updatable = false)
    private String otpHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "purpose", nullable = false, length = 32, updatable = false)
    private OtpPurpose purpose;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    /** Set when the code is consumed or superseded by a newer request. */
    @Column(name = "used_at")
    private Instant usedAt;

    public boolean isUsable(Instant now) {
        return usedAt == null && attemptCount < MAX_ATTEMPTS && now.isBefore(expiresAt);
    }
}
