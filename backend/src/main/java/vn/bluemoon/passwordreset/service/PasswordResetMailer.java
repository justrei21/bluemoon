package vn.bluemoon.passwordreset.service;

import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import vn.bluemoon.config.AppProperties;

/**
 * Delivers the reset OTP by email. When {@code MAIL_ENABLED=false} nothing is sent (stub mode) so local runs and the
 * Phase 1/2 test suites need no SMTP server. The OTP and the recipient address are never written to logs.
 */
@Component
public class PasswordResetMailer {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetMailer.class);

    private final ObjectProvider<JavaMailSender> mailSender;
    private final AppProperties appProperties;

    public PasswordResetMailer(ObjectProvider<JavaMailSender> mailSender, AppProperties appProperties) {
        this.mailSender = mailSender;
        this.appProperties = appProperties;
    }

    public void sendOtp(String toEmail, String fullName, String otp, Duration ttl) {
        AppProperties.Mail mail = appProperties.getMail();
        JavaMailSender sender = mailSender.getIfAvailable();
        if (mail == null || !mail.isEnabled() || sender == null) {
            log.info("Password reset email not sent: mail delivery is disabled (MAIL_ENABLED=false)");
            return;
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(mail.getFrom());
        message.setTo(toEmail);
        message.setSubject("[BlueMoon] Mã xác nhận đặt lại mật khẩu");
        message.setText("""
                Xin chào %s,

                Mã xác nhận đặt lại mật khẩu BlueMoon của bạn là: %s

                Mã có hiệu lực trong %d phút và chỉ dùng được một lần.
                Nếu bạn không yêu cầu đặt lại mật khẩu, hãy bỏ qua email này.
                """.formatted(fullName, otp, ttl.toMinutes()));
        try {
            sender.send(message);
        } catch (MailException ex) {
            log.warn("Password reset email delivery failed ({})", ex.getClass().getSimpleName());
        }
    }
}
