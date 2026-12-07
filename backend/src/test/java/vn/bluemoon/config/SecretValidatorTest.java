package vn.bluemoon.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.core.io.ClassPathResource;
import org.springframework.scheduling.annotation.EnableScheduling;
import vn.bluemoon.BlueMoonApplication;

class SecretValidatorTest {

        private static final String VALID_JWT_SECRET = Base64.getEncoder()
                        .encodeToString("0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));

        private final SecretValidator validator = new SecretValidator();

        @Test
        void datasourceSecrets_rejectBlankOrUnresolvedPlaceholder() {
                assertThatThrownBy(() -> validator.validateDatasourceSecrets(null, "user", "pass"))
                                .isInstanceOf(IllegalStateException.class)
                                .hasMessageContaining("DB_URL");

                assertThatThrownBy(() -> validator.validateDatasourceSecrets("jdbc:mysql://localhost/db", " ", "pass"))
                                .isInstanceOf(IllegalStateException.class)
                                .hasMessageContaining("DB_USERNAME");

                assertThatThrownBy(() -> validator.validateDatasourceSecrets("jdbc:mysql://localhost/db", "user", ""))
                                .isInstanceOf(IllegalStateException.class)
                                .hasMessageContaining("DB_PASSWORD");

                assertThatThrownBy(() -> validator.validateDatasourceSecrets(
                                "jdbc:mysql://localhost/db", "user", "${DB_PASSWORD}"))
                                .isInstanceOf(IllegalStateException.class)
                                .hasMessageContaining("DB_PASSWORD")
                                .hasMessageContaining("placeholder");
        }

        @Test
        void jwtSecret_rejectsBlankPlaceholderInvalidBase64AndShortKey_withoutLeakingSecret() {
                assertThatThrownBy(() -> validator.validateJwtSecret(null))
                                .isInstanceOf(IllegalStateException.class)
                                .hasMessageContaining("JWT_SECRET");

                assertThatThrownBy(() -> validator.validateJwtSecret("   "))
                                .isInstanceOf(IllegalStateException.class)
                                .hasMessageContaining("JWT_SECRET");

                assertThatThrownBy(() -> validator.validateJwtSecret("${JWT_SECRET}"))
                                .isInstanceOf(IllegalStateException.class)
                                .hasMessageContaining("JWT_SECRET");

                String invalidBase64 = "not-valid-base64!!!";
                assertThatThrownBy(() -> validator.validateJwtSecret(invalidBase64))
                                .isInstanceOf(IllegalStateException.class)
                                .hasMessageContaining("JWT_SECRET")
                                .hasMessageNotContaining(invalidBase64);

                String shortKey = Base64.getEncoder().encodeToString(new byte[31]);
                assertThatThrownBy(() -> validator.validateJwtSecret(shortKey))
                                .isInstanceOf(IllegalStateException.class)
                                .hasMessageContaining("32 bytes")
                                .hasMessageNotContaining(shortKey);

                assertThatCode(() -> validator.validateJwtSecret(VALID_JWT_SECRET))
                                .doesNotThrowAnyException();
        }

        @Test
        void corsAllowedOrigins_rejectsEmptyPlaceholderAndWildcard() {
                assertThatThrownBy(() -> validator.validateCorsAllowedOrigins(List.of()))
                                .isInstanceOf(IllegalStateException.class)
                                .hasMessageContaining("APP_CORS_ALLOWED_ORIGINS");

                assertThatThrownBy(() -> validator.validateCorsAllowedOrigins(List.of("${APP_CORS_ALLOWED_ORIGINS}")))
                                .isInstanceOf(IllegalStateException.class)
                                .hasMessageContaining("placeholder");

                assertThatThrownBy(() -> validator.validateCorsAllowedOrigins(List.of("*")))
                                .isInstanceOf(IllegalStateException.class)
                                .hasMessageContaining("Wildcard");

                assertThatThrownBy(() -> validator.validateCorsAllowedOrigins(
                                List.of("http://localhost:5173", "https://*.bluemoon.vn")))
                                .isInstanceOf(IllegalStateException.class)
                                .hasMessageContaining("Wildcard");

                assertThatThrownBy(() -> validator.validateCorsAllowedOrigins(
                                java.util.Arrays.asList("http://localhost:5173", " ")))
                                .isInstanceOf(IllegalStateException.class)
                                .hasMessageContaining("APP_CORS_ALLOWED_ORIGINS");

                assertThatCode(() -> validator.validateCorsAllowedOrigins(
                                List.of("http://localhost:5173", "http://localhost:3000")))
                                .doesNotThrowAnyException();
        }

        @Test
        void appProperties_passBeanValidationEvenWhenBootstrapAdminIsEmpty() {
                AppProperties props = validAppProperties();
                // bootstrapAdmin has blank/null fields, simulating an instance where DB already
                // has an ADMIN
                props.getBootstrapAdmin().setUsername("");
                props.getBootstrapAdmin().setEmail("");

                try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
                        Validator beanValidator = factory.getValidator();
                        Set<ConstraintViolation<AppProperties>> violations = beanValidator.validate(props);
                        assertThat(violations).isEmpty();
                }
        }

        @Test
        void validateBootstrapAdmin_checksRequiredFieldsEmailAndPasswordLength_withoutLeakingPassword() {
                AppProperties.BootstrapAdmin admin = new AppProperties.BootstrapAdmin();
                assertThatThrownBy(() -> validator.validateBootstrapAdmin(admin))
                                .isInstanceOf(IllegalStateException.class)
                                .hasMessageContaining("BOOTSTRAP_ADMIN_USERNAME");

                admin.setUsername("admin");
                admin.setPassword("short");
                admin.setFullName("Ban Quan Tri");
                admin.setEmail("admin@bluemoon.local");
                admin.setPhone("0901234567");
                assertThatThrownBy(() -> validator.validateBootstrapAdmin(admin))
                                .isInstanceOf(IllegalStateException.class)
                                .hasMessageContaining("8 characters")
                                .hasMessageNotContaining("short");

                admin.setPassword("${BOOTSTRAP_ADMIN_PASSWORD}");
                assertThatThrownBy(() -> validator.validateBootstrapAdmin(admin))
                                .isInstanceOf(IllegalStateException.class)
                                .hasMessageContaining("BOOTSTRAP_ADMIN_PASSWORD");

                admin.setPassword("StrongPass123!");
                admin.setEmail("invalid-email");
                assertThatThrownBy(() -> validator.validateBootstrapAdmin(admin))
                                .isInstanceOf(IllegalStateException.class)
                                .hasMessageContaining("BOOTSTRAP_ADMIN_EMAIL");

                admin.setEmail("admin@bluemoon.local");
                assertThatCode(() -> validator.validateBootstrapAdmin(admin))
                                .doesNotThrowAnyException();
        }

        @Test
        void appProperties_validatesBillingDueDayBounds() {
                AppProperties props = validAppProperties();
                props.getBilling().setDueDay(29);

                try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
                        Validator beanValidator = factory.getValidator();
                        Set<ConstraintViolation<AppProperties>> violations = beanValidator.validate(props);
                        assertThat(violations).isNotEmpty();
                }
        }

        @Test
        void applicationConfig_enablesSchedulingFailOnUnknownPropertiesAndUtcTimezone() {
                assertThat(BlueMoonApplication.class.isAnnotationPresent(EnableScheduling.class)).isTrue();

                YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
                yaml.setResources(new ClassPathResource("application.yml"));
                Properties props = yaml.getObject();

                assertThat(props).isNotNull();
                assertThat(props.getProperty("spring.jackson.deserialization.fail-on-unknown-properties"))
                                .isEqualTo("true");
                assertThat(props.getProperty("spring.jpa.properties.hibernate.jdbc.time_zone"))
                                .isEqualTo("UTC");
                assertThat(props.getProperty("spring.jpa.hibernate.ddl-auto"))
                                .isEqualTo("validate");
                assertThat(props.getProperty("spring.jpa.open-in-view"))
                                .isEqualTo("false");
                assertThat(props.getProperty("springdoc.api-docs.enabled"))
                                .isEqualTo("false");
                assertThat(props.getProperty("springdoc.swagger-ui.enabled"))
                                .isEqualTo("false");
                assertThat(props.getProperty("spring.datasource.password"))
                                .isEqualTo("${DB_PASSWORD}");
                assertThat(props.getProperty("app.jwt.secret"))
                                .isEqualTo("${JWT_SECRET}");
                assertThat(props.getProperty("app.cors.allowed-origins"))
                                .isEqualTo("${APP_CORS_ALLOWED_ORIGINS}");
                assertThat(props.getProperty("app.bootstrap-admin.username"))
                                .isEqualTo("${BOOTSTRAP_ADMIN_USERNAME:}");
                assertThat(props.getProperty("app.bootstrap-admin.password"))
                                .isEqualTo("${BOOTSTRAP_ADMIN_PASSWORD:}");
                assertThat(props.getProperty("app.bootstrap-admin.full-name"))
                                .isEqualTo("${BOOTSTRAP_ADMIN_FULL_NAME:}");
                assertThat(props.getProperty("app.bootstrap-admin.email"))
                                .isEqualTo("${BOOTSTRAP_ADMIN_EMAIL:}");
                assertThat(props.getProperty("app.bootstrap-admin.phone"))
                                .isEqualTo("${BOOTSTRAP_ADMIN_PHONE:}");
                assertThat(props.getProperty("spring.profiles.active")).isNull();

                YamlPropertiesFactoryBean devYaml = new YamlPropertiesFactoryBean();
                devYaml.setResources(new ClassPathResource("application-dev.yml"));
                Properties devProps = devYaml.getObject();
                assertThat(devProps).isNotNull();
                assertThat(devProps.getProperty("springdoc.api-docs.enabled")).isEqualTo("true");
                assertThat(devProps.getProperty("springdoc.swagger-ui.enabled")).isEqualTo("true");
                assertThat(devProps.getProperty("app.billing.startup-catchup-enabled")).isEqualTo("false");
                assertThat(devProps.getProperty("spring.datasource.password")).isNull();
        }

        @Test
        void startupSecretCheck_validatesAppPropertiesAndDataSourceProperties() {
                StartupSecretCheck check = new StartupSecretCheck(validator);

                AppProperties invalidApp = new AppProperties();
                assertThatThrownBy(() -> check.postProcessAfterInitialization(invalidApp, "appProperties"))
                                .isInstanceOf(IllegalStateException.class)
                                .hasMessageContaining("JWT_SECRET");

                DataSourceProperties invalidDs = new DataSourceProperties();
                invalidDs.setUrl("jdbc:mysql://localhost:3306/bluemoon");
                invalidDs.setUsername("root");
                invalidDs.setPassword("");
                assertThatThrownBy(() -> check.postProcessAfterInitialization(invalidDs, "dataSourceProperties"))
                                .isInstanceOf(IllegalStateException.class)
                                .hasMessageContaining("DB_PASSWORD");

                AppProperties validApp = validAppProperties();
                assertThat(check.postProcessAfterInitialization(validApp, "appProperties")).isSameAs(validApp);

                DataSourceProperties validDs = new DataSourceProperties();
                validDs.setUrl("jdbc:mysql://localhost:3306/bluemoon");
                validDs.setUsername("root");
                validDs.setPassword("secret");
                assertThat(check.postProcessAfterInitialization(validDs, "dataSourceProperties")).isSameAs(validDs);
        }

        private static AppProperties validAppProperties() {
                AppProperties props = new AppProperties();
                props.getJwt().setSecret(VALID_JWT_SECRET);
                props.getCors().setAllowedOrigins(List.of("http://localhost:5173"));
                return props;
        }
}