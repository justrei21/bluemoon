package vn.bluemoon.support;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class IntegrationTestProfilesResolverTest {

    private final IntegrationTestProfilesResolver resolver = new IntegrationTestProfilesResolver();
    private final String originalProperty = System.getProperty("spring.profiles.active");

    @AfterEach
    void restoreSystemProperty() {
        if (originalProperty == null) {
            System.clearProperty("spring.profiles.active");
        } else {
            System.setProperty("spring.profiles.active", originalProperty);
        }
    }

    @Test
    void resolve_allowsOnlyTestAndTestLocal_ignoringOtherProfilesSuchAsDev() {
        System.clearProperty("spring.profiles.active");
        // Note: if SPRING_PROFILES_ACTIVE is set in outer env without test-local, only "test" is returned
        assertThat(resolver.resolve(AbstractIntegrationTest.class)).doesNotContain("dev");

        System.setProperty("spring.profiles.active", "dev, custom");
        assertThat(resolver.resolve(AbstractIntegrationTest.class))
                .contains("test")
                .doesNotContain("dev", "custom");

        System.setProperty("spring.profiles.active", "dev, test-local, prod");
        assertThat(resolver.resolve(AbstractIntegrationTest.class))
                .containsExactly("test", "test-local");
    }
}
