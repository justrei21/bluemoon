package vn.bluemoon.passwordreset.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Optional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import vn.bluemoon.passwordreset.dto.ForgotPasswordRequest;
import vn.bluemoon.passwordreset.dto.ResetPasswordRequest;
import vn.bluemoon.passwordreset.entity.OtpPurpose;
import vn.bluemoon.passwordreset.entity.PasswordResetOtp;
import vn.bluemoon.passwordreset.repository.PasswordResetOtpRepository;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.service.UserService;
import vn.bluemoon.user.service.UserService.PasswordResetAccount;

/**
 * Forgot / reset password with email OTP (P3-02, SPEC 2.2 & SEC-04).
 *
 * <ul>
 *   <li>The account email is looked up server-side by username; a client email must match it.</li>
 *   <li>Only ACTIVE accounts receive a code; every other case returns the same neutral response.</li>
 *   <li>Codes are BCrypt-hashed, valid 5 minutes, single-use and locked after 5 wrong attempts.</li>
 *   <li>A successful reset changes the password and bumps {@code tokenVersion} in one transaction.</li>
 * </ul>
 */
@Service
public class PasswordResetService {

    static final Duration OTP_TTL = Duration.ofMinutes(5);
    private static final OtpPurpose PURPOSE = OtpPurpose.RESET_PASSWORD;

    private final UserService userService;
    private final PasswordResetOtpRepository otpRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordResetMailer mailer;
    private final OtpGenerator otpGenerator;
    private final Clock clock;
    private final TransactionTemplate issueTransaction;

    public PasswordResetService(
            UserService userService,
            PasswordResetOtpRepository otpRepository,
            PasswordEncoder passwordEncoder,
            PasswordResetMailer mailer,
            OtpGenerator otpGenerator,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.userService = userService;
        this.otpRepository = otpRepository;
        this.passwordEncoder = passwordEncoder;
        this.mailer = mailer;
        this.otpGenerator = otpGenerator;
        this.clock = clock;
        this.issueTransaction = new TransactionTemplate(transactionManager);
        this.issueTransaction.setIsolationLevel(TransactionTemplate.ISOLATION_READ_COMMITTED);
    }

    /**
     * Issues a new code when the request matches an ACTIVE account. Never reports whether it did.
     * The email is sent after the OTP transaction commits so SMTP latency does not hold DB locks.
     */
    public void requestReset(ForgotPasswordRequest request) {
        String otp = otpGenerator.next();
        Optional<PasswordResetAccount> account = userService.findPasswordResetAccount(request.username())
                .filter(a -> a.status() == UserStatus.ACTIVE)
                .filter(a -> emailMatches(request.email(), a.email()));
        if (account.isEmpty()) {
            passwordEncoder.encode(otp); // keep the hashing cost similar for unknown accounts
            return;
        }
        PasswordResetAccount target = account.get();
        issueTransaction.executeWithoutResult(status -> issue(target.id(), otp));
        mailer.sendOtp(target.email(), target.fullName(), otp, OTP_TTL);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED, noRollbackFor = InvalidOtpException.class)
    public void resetPassword(ResetPasswordRequest request) {
        PasswordResetAccount account = userService.findPasswordResetAccount(request.username())
                .filter(a -> a.status() == UserStatus.ACTIVE)
                .orElseThrow(InvalidOtpException::new);
        PasswordResetOtp otp = otpRepository
                .findFirstByUserIdAndPurposeAndUsedAtIsNullOrderByCreatedAtDescIdDesc(account.id(), PURPOSE)
                .orElseThrow(InvalidOtpException::new);
        Instant now = now();
        if (!otp.isUsable(now)) {
            throw new InvalidOtpException();
        }
        if (!passwordEncoder.matches(request.otp(), otp.getOtpHash())) {
            otp.setAttemptCount(otp.getAttemptCount() + 1);
            otpRepository.saveAndFlush(otp); // committed despite the exception (noRollbackFor)
            throw new InvalidOtpException();
        }
        otp.setUsedAt(now);
        otpRepository.saveAndFlush(otp);
        userService.resetPasswordAndRevokeTokens(account.id(), request.newPassword());
    }

    private void issue(Long userId, String otp) {
        Instant now = now();
        otpRepository.invalidateActive(userId, PURPOSE, now);
        PasswordResetOtp entity = new PasswordResetOtp();
        entity.setUserId(userId);
        entity.setOtpHash(passwordEncoder.encode(otp));
        entity.setPurpose(PURPOSE);
        entity.setExpiresAt(now.plus(OTP_TTL));
        entity.setAttemptCount(0);
        otpRepository.saveAndFlush(entity);
    }

    private Instant now() {
        return Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
    }

    private static boolean emailMatches(String requested, String actual) {
        if (requested == null || requested.isBlank()) {
            return true;
        }
        return actual != null && actual.trim().toLowerCase(Locale.ROOT)
                .equals(requested.trim().toLowerCase(Locale.ROOT));
    }
}
