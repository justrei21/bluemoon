package vn.bluemoon;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.domain.PageRequest;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.apartment.entity.Floor;
import vn.bluemoon.apartment.repository.ApartmentRepository;
import vn.bluemoon.apartment.repository.FloorRepository;
import vn.bluemoon.billing.dto.BillResponse;
import vn.bluemoon.billing.repository.CollectionPeriodRepository;
import vn.bluemoon.billing.service.BillingGenerationService;
import vn.bluemoon.billing.service.BillingService;
import vn.bluemoon.fee.entity.FeeRate;
import vn.bluemoon.fee.entity.FeeTypeCode;
import vn.bluemoon.fee.repository.FeeRateRepository;
import vn.bluemoon.fee.repository.FeeTypeRepository;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;
import vn.bluemoon.household.repository.HouseholdRepository;
import vn.bluemoon.support.AbstractIntegrationTest;
import vn.bluemoon.vehicle.entity.Vehicle;
import vn.bluemoon.vehicle.entity.VehicleStatus;
import vn.bluemoon.vehicle.entity.VehicleType;
import vn.bluemoon.vehicle.repository.VehicleRepository;

abstract class AbstractBillingIntegrationTest extends AbstractIntegrationTest {

    private final List<BillingFixture> fixtures = new ArrayList<>();
    private final Set<Long> vehicleIds = new LinkedHashSet<>();
    private final Set<Long> feeRateIds = new LinkedHashSet<>();

    @Autowired protected JdbcTemplate jdbcTemplate;
    @Autowired protected FloorRepository floorRepository;
    @Autowired protected ApartmentRepository apartmentRepository;
    @Autowired protected HouseholdRepository householdRepository;
    @Autowired protected VehicleRepository vehicleRepository;
    @Autowired protected FeeTypeRepository feeTypeRepository;
    @Autowired protected FeeRateRepository feeRateRepository;
    @Autowired protected CollectionPeriodRepository collectionPeriodRepository;
    @Autowired protected BillingGenerationService billingGenerationService;
    @Autowired protected BillingService billingService;

    protected YearMonth unusedPeriod() {
        for (int attempt = 0; attempt < 100; attempt++) {
            int year = ThreadLocalRandom.current().nextInt(2027, 2100);
            int month = ThreadLocalRandom.current().nextInt(1, 13);
            if (!collectionPeriodRepository.existsByYearAndMonth((short) year, (byte) month)) {
                return YearMonth.of(year, month);
            }
        }
        throw new IllegalStateException("Could not allocate a unique test collection period");
    }

    protected BillingFixture createFixture(YearMonth period, String area) {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        Floor floor = floorRepository.findByNumber(6).orElseThrow();

        Apartment apartment = new Apartment();
        apartment.setFloor(floor);
        apartment.setCode("TST-BL-" + suffix);
        apartment.setArea(new BigDecimal(area));
        apartment.setType(ApartmentType.STANDARD);
        apartment.setStatus(ApartmentStatus.OCCUPIED);
        apartment = apartmentRepository.save(apartment);

        Household household = new Household();
        household.setApartment(apartment);
        household.setCode("TST-BL-" + suffix);
        household.setStatus(HouseholdStatus.ACTIVE);
        household.setStartDate(period.atDay(1).minusMonths(1));
        household = householdRepository.save(household);

        BillingFixture fixture = new BillingFixture(apartment.getId(), household.getId(), period, suffix);
        fixtures.add(fixture);
        return fixture;
    }

    protected void addVehicle(
            BillingFixture fixture,
            VehicleType type,
            String plateSuffix,
            LocalDate registeredFrom) {
        Household household = householdRepository.findById(fixture.householdId()).orElseThrow();
        Vehicle vehicle = new Vehicle();
        vehicle.setHousehold(household);
        vehicle.setPlate("TST-" + fixture.suffix() + "-" + plateSuffix);
        vehicle.setType(type);
        vehicle.setRegisteredFrom(registeredFrom);
        vehicle.setStatus(VehicleStatus.ACTIVE);
        vehicleIds.add(vehicleRepository.save(vehicle).getId());
    }

    protected void addRate(
            FeeTypeCode code,
            ApartmentType apartmentType,
            String unitPrice,
            LocalDate effectiveFrom) {
        FeeRate rate = new FeeRate();
        rate.setFeeType(feeTypeRepository.findByCode(code).orElseThrow());
        rate.setApartmentType(apartmentType);
        rate.setUnitPrice(new BigDecimal(unitPrice));
        rate.setEffectiveFrom(effectiveFrom);
        feeRateIds.add(feeRateRepository.save(rate).getId());
    }

    @AfterEach
    void cleanupBillingFixtures() {
        Set<Long> collectionPeriodIds = new LinkedHashSet<>();
        Set<Long> billIds = new LinkedHashSet<>();
        for (BillingFixture fixture : fixtures) {
            List<Long> periodIds = jdbcTemplate.queryForList(
                    "SELECT id FROM collection_periods WHERE year = ? AND month = ?",
                    Long.class,
                    (short) fixture.period().getYear(),
                    (byte) fixture.period().getMonthValue());
            collectionPeriodIds.addAll(periodIds);
            for (Long periodId : periodIds) {
                billIds.addAll(jdbcTemplate.queryForList(
                        "SELECT id FROM bills WHERE apartment_id = ? AND collection_period_id = ?",
                        Long.class,
                        fixture.apartmentId(),
                        periodId));
            }
        }

        for (Long periodId : collectionPeriodIds) {
            jdbcTemplate.update(
                    "DELETE FROM audit_logs WHERE entity_type = ? AND entity_id = ?",
                    "CollectionPeriod",
                    periodId);
        }
        for (Long billId : billIds) {
            jdbcTemplate.update("DELETE FROM invoice_items WHERE bill_id = ?", billId);
            jdbcTemplate.update("DELETE FROM bills WHERE id = ?", billId);
        }
        for (Long periodId : collectionPeriodIds) {
            jdbcTemplate.update(
                    "DELETE FROM collection_periods WHERE id = ? "
                            + "AND NOT EXISTS (SELECT 1 FROM bills WHERE collection_period_id = ?)",
                    periodId,
                    periodId);
        }
        for (Long vehicleId : vehicleIds) {
            jdbcTemplate.update("DELETE FROM vehicles WHERE id = ?", vehicleId);
        }
        for (BillingFixture fixture : fixtures) {
            jdbcTemplate.update("DELETE FROM households WHERE id = ?", fixture.householdId());
            jdbcTemplate.update("DELETE FROM apartments WHERE id = ?", fixture.apartmentId());
        }
        for (Long feeRateId : feeRateIds) {
            jdbcTemplate.update("DELETE FROM fee_rates WHERE id = ?", feeRateId);
        }

        fixtures.clear();
        vehicleIds.clear();
        feeRateIds.clear();
    }

    protected BillResponse[] billsFor(BillingFixture fixture) {
        return billingService.listBills(
                        null,
                        (short) fixture.period().getYear(),
                        (byte) fixture.period().getMonthValue(),
                        null,
                        fixture.householdId(),
                        fixture.apartmentId(),
                        null,
                        null,
                        false,
                        PageRequest.of(0, 100))
                .getContent()
                .toArray(BillResponse[]::new);
    }

    protected long nonCancelledBillCount(BillingFixture fixture) {
        return billsFor(fixture).length;
    }

    protected record BillingFixture(
            Long apartmentId,
            Long householdId,
            YearMonth period,
            String suffix) {
    }
}
