package vn.bluemoon.config;

import java.nio.charset.StandardCharsets;
import java.util.Properties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/**
 * SMTP sender built from {@code app.mail.*} (Phase 3). Only created when {@code MAIL_ENABLED=true};
 * credentials come exclusively from environment variables.
 */
@Configuration
public class MailConfig {

    private static final String TIMEOUT_MS = "10000";

    @Bean
    @ConditionalOnProperty(prefix = "app.mail", name = "enabled", havingValue = "true")
    public JavaMailSender javaMailSender(AppProperties appProperties) {
        AppProperties.Mail mail = appProperties.getMail();
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(mail.getHost());
        sender.setPort(mail.getPort());
        sender.setDefaultEncoding(StandardCharsets.UTF_8.name());
        boolean auth = mail.getUsername() != null && !mail.getUsername().isBlank();
        if (auth) {
            sender.setUsername(mail.getUsername());
            sender.setPassword(mail.getPassword());
        }
        Properties props = sender.getJavaMailProperties();
        props.put("mail.smtp.auth", String.valueOf(auth));
        props.put("mail.smtp.starttls.enable", "true");
        props.put("mail.smtp.connectiontimeout", TIMEOUT_MS);
        props.put("mail.smtp.timeout", TIMEOUT_MS);
        props.put("mail.smtp.writetimeout", TIMEOUT_MS);
        return sender;
    }
}
