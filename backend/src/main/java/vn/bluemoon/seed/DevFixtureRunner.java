package vn.bluemoon.seed;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Automatically runs {@link DevFixtureSeeder} on startup exclusively in the {@code dev} profile,
 * strictly after {@link SeedOrder#CORE_SEED_RUNNER} and before {@link SeedOrder#BILLING_STARTUP_CATCHUP_RUNNER}.
 */
@Component
@Profile("dev")
@Order(SeedOrder.DEV_FIXTURE_RUNNER)
public class DevFixtureRunner implements ApplicationRunner {

    private final DevFixtureSeeder devFixtureSeeder;

    public DevFixtureRunner(DevFixtureSeeder devFixtureSeeder) {
        this.devFixtureSeeder = devFixtureSeeder;
    }

    @Override
    public void run(ApplicationArguments args) {
        devFixtureSeeder.seedDevFixtures();
    }
}
