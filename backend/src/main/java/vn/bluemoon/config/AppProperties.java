package vn.bluemoon.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    @Valid
    @NotNull
    private Jwt jwt = new Jwt();

    @Valid
    @NotNull
    private Cors cors = new Cors();

    @Valid
    @NotNull
    private RateLimit rateLimit = new RateLimit();

    @Valid
    @NotNull
    private Billing billing = new Billing();

    // Phase 2: SePay QR/webhook. Secrets are validated at startup only when enabled=true.
    @Valid
    @NotNull
    private Sepay sepay = new Sepay();

    // Phase 3: SMTP for password reset OTP. Host/from are validated at startup only when enabled=true.
    @Valid
    @NotNull
    private Mail mail = new Mail();

    // Intentionally NOT annotated with @Valid/@NotBlank/@Email:
    // BOOTSTRAP_ADMIN_* variables are required only when DB has no ADMIN user yet.
    private BootstrapAdmin bootstrapAdmin = new BootstrapAdmin();

    @Getter
    @Setter
    public static class Jwt {
        private String secret;

        @Min(60)
        private long expirationSeconds = 86400;
    }

    @Getter
    @Setter
    public static class Cors {
        private List<String> allowedOrigins = new ArrayList<>();
    }

    @Getter
    @Setter
    public static class RateLimit {
        @Min(1)
        private int loginMaxAttempts = 5;

        @Min(1)
        private int loginWindowMinutes = 15;

        @Min(1)
        private int loginIpMaxAttempts = 30;

        @Min(1)
        private int registerMaxRequests = 5;

        @Min(1)
        private int registerWindowMinutes = 60;

        @Min(1)
        private int passwordResetMaxRequests = 5;

        @Min(1)
        private int passwordResetWindowMinutes = 15;

        private boolean trustProxyHeaders = false;

        private List<String> trustedProxyCidrs = new ArrayList<>();
    }

    @Getter
    @Setter
    public static class Billing {
        @Min(1)
        @Max(28)
        private int dueDay = 15;

        private boolean startupCatchupEnabled = true;
    }

    @Getter
    @Setter
    public static class Sepay {
        private boolean enabled = false;
        private String webhookApiKey;
        private String bankCode;
        private String accountNumber;
        private String accountName;
    }

    @Getter
    @Setter
    public static class Mail {
        private boolean enabled = false;
        private String host;

        @Min(1)
        @Max(65535)
        private int port = 587;

        private String username;
        private String password;
        private String from;
    }

    @Getter
    @Setter
    public static class BootstrapAdmin {
        private String username;
        private String password;
        private String fullName;
        private String email;
        private String phone;
    }
}
