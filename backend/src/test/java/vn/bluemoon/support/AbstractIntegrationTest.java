package vn.bluemoon.support;

import java.security.SecureRandom;
import java.util.Base64;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;

@SpringBootTest
@ActiveProfiles(resolver = IntegrationTestProfilesResolver.class)
public abstract class AbstractIntegrationTest {

    private static final String TEST_JWT_SECRET = generateJwtSecret();

    private static volatile MySQLContainer<?> mysqlContainer;

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("app.jwt.secret", () -> TEST_JWT_SECRET);
        registry.add("app.cors.allowed-origins", () -> "http://localhost:5173");
        registry.add("app.billing.startup-catchup-enabled", () -> "false");
        registry.add("app.bootstrap-admin.username", () -> "testadmin");
        registry.add("app.bootstrap-admin.password", () -> "TestAdmin123!");
        registry.add("app.bootstrap-admin.full-name", () -> "Test Bootstrap Admin");
        registry.add("app.bootstrap-admin.email", () -> "test-admin@bluemoon.local");
        registry.add("app.bootstrap-admin.phone", () -> "0900000001");

        if (!IntegrationTestProfilesResolver.isTestLocalRequested()) {
            MySQLContainer<?> container = getOrStartContainer();
            registry.add("spring.datasource.url", container::getJdbcUrl);
            registry.add("spring.datasource.username", container::getUsername);
            registry.add("spring.datasource.password", container::getPassword);
        }
    }

    private static MySQLContainer<?> getOrStartContainer() {
        MySQLContainer<?> instance = mysqlContainer;
        if (instance == null) {
            synchronized (AbstractIntegrationTest.class) {
                instance = mysqlContainer;
                if (instance == null) {
                    instance = new MySQLContainer<>("mysql:8.4")
                            .withDatabaseName("bluemoon_test")
                            .withUsername("bluemoon")
                            .withPassword("bluemoon_test_pass")
                            .withUrlParam("serverTimezone", "UTC")
                            .withUrlParam("useUnicode", "true")
                            .withUrlParam("characterEncoding", "utf8");
                    instance.start();
                    mysqlContainer = instance;
                }
            }
        }
        return instance;
    }

    private static String generateJwtSecret() {
        byte[] key = new byte[48];
        new SecureRandom().nextBytes(key);
        return Base64.getEncoder().encodeToString(key);
    }
}
