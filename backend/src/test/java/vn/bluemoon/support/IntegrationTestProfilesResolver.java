package vn.bluemoon.support;

import java.util.Arrays;
import org.springframework.test.context.ActiveProfilesResolver;

public class IntegrationTestProfilesResolver implements ActiveProfilesResolver {

    @Override
    public String[] resolve(Class<?> testClass) {
        if (isTestLocalRequested()) {
            return new String[] {"test", "test-local"};
        }
        return new String[] {"test"};
    }

    public static boolean isTestLocalRequested() {
        return containsProfile(System.getProperty("spring.profiles.active"), "test-local")
                || containsProfile(System.getenv("SPRING_PROFILES_ACTIVE"), "test-local");
    }

    private static boolean containsProfile(String rawProfiles, String targetProfile) {
        if (rawProfiles == null || rawProfiles.isBlank()) {
            return false;
        }
        return Arrays.stream(rawProfiles.split(","))
                .map(String::trim)
                .anyMatch(targetProfile::equals);
    }
}
