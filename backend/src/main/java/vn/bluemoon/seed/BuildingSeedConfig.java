package vn.bluemoon.seed;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.PropertySource;

/**
 * Registers {@code classpath:seed/building.yml} into the Spring Environment.
 */
@Configuration
@PropertySource(value = "classpath:seed/building.yml", factory = YamlPropertySourceFactory.class)
public class BuildingSeedConfig {
}
