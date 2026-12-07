package vn.bluemoon.seed;

import java.io.IOException;
import java.util.List;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.core.io.support.PropertySourceFactory;

/**
 * Loads a single-document YAML resource as a Spring {@link PropertySource}.
 */
public class YamlPropertySourceFactory implements PropertySourceFactory {

    @Override
    public PropertySource<?> createPropertySource(String name, EncodedResource encodedResource)
            throws IOException {
        String sourceName = resolveSourceName(name, encodedResource);
        List<PropertySource<?>> sources = new YamlPropertySourceLoader()
                .load(sourceName, encodedResource.getResource());
        if (sources.isEmpty()) {
            throw new IllegalStateException("Seed YAML configuration is empty: " + sourceName);
        }
        return sources.get(0);
    }

    private static String resolveSourceName(String name, EncodedResource encodedResource) {
        if (name != null && !name.isBlank()) {
            return name;
        }
        String filename = encodedResource.getResource().getFilename();
        return (filename != null && !filename.isBlank()) ? filename : "building-seed";
    }
}
