package vn.bluemoon.passwordreset.repository;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.bluemoon.passwordreset.entity.OtpPurpose;
import vn.bluemoon.passwordreset.entity.PasswordResetOtp;

public interface PasswordResetOtpRepository extends JpaRepository<PasswordResetOtp, Long> {

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE PasswordResetOtp o SET o.usedAt = :now
            WHERE o.userId = :userId AND o.purpose = :purpose AND o.usedAt IS NULL
            """)
    int invalidateActive(
            @Param("userId") Long userId,
            @Param("purpose") OtpPurpose purpose,
            @Param("now") Instant now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PasswordResetOtp> findFirstByUserIdAndPurposeAndUsedAtIsNullOrderByCreatedAtDescIdDesc(
            Long userId, OtpPurpose purpose);
}
