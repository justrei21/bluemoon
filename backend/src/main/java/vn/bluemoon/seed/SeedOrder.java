package vn.bluemoon.seed;

/**
 * Startup execution order constants for {@link org.springframework.boot.ApplicationRunner} tasks.
 * Lower values execute earlier, guaranteeing core building/fee/admin seed completes before
 * dev fixtures and startup billing catch-up.
 */
public final class SeedOrder {

    public static final int CORE_SEED_RUNNER = 100;
    public static final int DEV_FIXTURE_RUNNER = 200;
    public static final int BILLING_STARTUP_CATCHUP_RUNNER = 300;

    private SeedOrder() {
    }
}
