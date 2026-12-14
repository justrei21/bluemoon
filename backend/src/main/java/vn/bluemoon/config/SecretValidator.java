package vn.bluemoon.config;

import java.util.Base64;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class SecretValidator {

    private static final int MIN_JWT_SECRET_BYTES = 32;
    private static final int MIN_ADMIN_PASSWORD_LENGTH = 8;
    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    public void validateDatasourceSecrets(String url, String username, String password) {
        validateRequiredText("spring.datasource.url (DB_URL)", url);
        validateRequiredText("spring.datasource.username (DB_USERNAME)", username);
        validateRequiredText("spring.datasource.password (DB_PASSWORD)", password);
    }

    public void validateJwtSecret(String jwtSecret) {
        validateRequiredText("app.jwt.secret (JWT_SECRET)", jwtSecret);
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(jwtSecret);
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException(
                    "Invalid Base64 value for app.jwt.secret (JWT_SECRET)");
        }
        if (decoded.length < MIN_JWT_SECRET_BYTES) {
            throw new IllegalStateException(
                    "app.jwt.secret (JWT_SECRET) must decode to at least 32 bytes");
        }
    }

    public void validateCorsAllowedOrigins(List<String> origins) {
        if (origins == null || origins.isEmpty()) {
            throw new IllegalStateException(
                    "Missing or empty configuration: app.cors.allowed-origins (APP_CORS_ALLOWED_ORIGINS)");
        }
        for (String origin : origins) {
            validateSingleCorsOrigin(origin);
        }
    }

    public void validateBootstrapAdmin(AppProperties.BootstrapAdmin admin) {
        if (admin == null) {
            throw new IllegalStateException("Missing BOOTSTRAP_ADMIN_* configuration");
        }
        validateRequiredText("BOOTSTRAP_ADMIN_USERNAME", admin.getUsername());
        validateRequiredText("BOOTSTRAP_ADMIN_PASSWORD", admin.getPassword());
        if (admin.getPassword().length() < MIN_ADMIN_PASSWORD_LENGTH) {
            throw new IllegalStateException(
                    "BOOTSTRAP_ADMIN_PASSWORD must be at least 8 characters long");
        }
        validateRequiredText("BOOTSTRAP_ADMIN_FULL_NAME", admin.getFullName());
        validateRequiredText("BOOTSTRAP_ADMIN_EMAIL", admin.getEmail());
        if (!EMAIL_PATTERN.matcher(admin.getEmail().trim()).matches()) {
            throw new IllegalStateException("Invalid email format for BOOTSTRAP_ADMIN_EMAIL");
        }
        validateRequiredText("BOOTSTRAP_ADMIN_PHONE", admin.getPhone());
    }

    /**
     * SePay configuration is mandatory only while the feature is enabled (SPEC 2.3).
     * The account name is optional because QR rendering tolerates a missing display name.
     */
    public void validateSepay(AppProperties.Sepay sepay) {
        if (sepay == null || !sepay.isEnabled()) {
            return;
        }
        validateRequiredText("app.sepay.webhook-api-key (SEPAY_WEBHOOK_API_KEY)", sepay.getWebhookApiKey());
        validateRequiredText("app.sepay.bank-code (SEPAY_BANK_CODE)", sepay.getBankCode());
        validateRequiredText("app.sepay.account-number (SEPAY_ACCOUNT_NUMBER)", sepay.getAccountNumber());
        if (sepay.getAccountName() != null && sepay.getAccountName().contains("${")) {
            throw new IllegalStateException(
                    "Unresolved placeholder detected in configuration: app.sepay.account-name");
        }
    }

    /**
     * SMTP settings are mandatory only while mail delivery is enabled (Phase 3 password reset).
     * Username/password stay optional for relays that do not require authentication.
     */
    public void validateMail(AppProperties.Mail mail) {
        if (mail == null || !mail.isEnabled()) {
            return;
        }
        validateRequiredText("app.mail.host (MAIL_HOST)", mail.getHost());
        validateRequiredText("app.mail.from (MAIL_FROM)", mail.getFrom());
        if (!EMAIL_PATTERN.matcher(mail.getFrom().trim()).matches()) {
            throw new IllegalStateException("Invalid email format for app.mail.from (MAIL_FROM)");
        }
        for (String optional : new String[] {mail.getUsername(), mail.getPassword()}) {
            if (optional != null && optional.contains("${")) {
                throw new IllegalStateException(
                        "Unresolved placeholder detected in configuration: app.mail.username/password");
            }
        }
    }

    public void validateRequiredText(String propertyName, String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing or blank required configuration: " + propertyName);
        }
        if (value.contains("${")) {
            throw new IllegalStateException(
                    "Unresolved placeholder detected in configuration: " + propertyName);
        }
    }

    private void validateSingleCorsOrigin(String origin) {
        validateRequiredText("app.cors.allowed-origins (APP_CORS_ALLOWED_ORIGINS)", origin);
        if (origin.contains("*")) {
            throw new IllegalStateException(
                    "Wildcard '*' is not allowed in app.cors.allowed-origins (APP_CORS_ALLOWED_ORIGINS)");
        }
    }
}
