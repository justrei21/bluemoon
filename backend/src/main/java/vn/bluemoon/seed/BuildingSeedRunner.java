package vn.bluemoon.seed;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Orchestrates seed validation and the three core seeders on application startup.
 */
@Component
@Order(SeedOrder.CORE_SEED_RUNNER)
public class BuildingSeedRunner implements ApplicationRunner {

    private final BuildingSeedProperties properties;
    private final BuildingSeedValidator validator;
    private final FloorApartmentSeeder floorApartmentSeeder;
    private final FeeTypeRateSeeder feeTypeRateSeeder;
    private final BootstrapAdminSeeder bootstrapAdminSeeder;

    public BuildingSeedRunner(
            BuildingSeedProperties properties,
            BuildingSeedValidator validator,
            FloorApartmentSeeder floorApartmentSeeder,
            FeeTypeRateSeeder feeTypeRateSeeder,
            BootstrapAdminSeeder bootstrapAdminSeeder) {
        this.properties = properties;
        this.validator = validator;
        this.floorApartmentSeeder = floorApartmentSeeder;
        this.feeTypeRateSeeder = feeTypeRateSeeder;
        this.bootstrapAdminSeeder = bootstrapAdminSeeder;
    }

    @Override
    public void run(ApplicationArguments args) {
        validator.validate(properties);
        floorApartmentSeeder.seedFloorsAndApartments();
        feeTypeRateSeeder.seedFeeTypesAndRates();
        bootstrapAdminSeeder.seedBootstrapAdmin();
    }
}
