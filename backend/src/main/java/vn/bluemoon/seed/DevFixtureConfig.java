package vn.bluemoon.seed;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.context.annotation.PropertySource;

/**
 * Loads {@code classpath:seed/dev-fixtures.yml} only in development and test profiles.
 */
@Configuration
@Profile({"dev", "test", "test-local"})
@PropertySource(value = "classpath:seed/dev-fixtures.yml", factory = YamlPropertySourceFactory.class)
public class DevFixtureConfig {
}
