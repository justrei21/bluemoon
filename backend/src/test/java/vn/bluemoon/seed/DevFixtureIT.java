package vn.bluemoon.seed;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.repository.ApartmentRepository;
import vn.bluemoon.household.dto.HouseholdSummary;
import vn.bluemoon.household.service.HouseholdQueryService;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.resident.repository.ResidentRepository;
import vn.bluemoon.support.AbstractIntegrationTest;
import vn.bluemoon.vehicle.dto.VehicleSummary;
import vn.bluemoon.vehicle.entity.Vehicle;
import vn.bluemoon.vehicle.entity.VehicleStatus;
import vn.bluemoon.vehicle.repository.VehicleRepository;
import vn.bluemoon.vehicle.service.VehicleQueryService;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class DevFixtureIT extends AbstractIntegrationTest {

    private static final LocalDate BILLING_CUTOFF = LocalDate.of(2026, 12, 1);

    @Autowired private ApplicationContext applicationContext;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private EntityManager entityManager;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private FloorApartmentSeeder floorApartmentSeeder;
    @Autowired private FeeTypeRateSeeder feeTypeRateSeeder;
    @Autowired private BootstrapAdminSeeder bootstrapAdminSeeder;
    @Autowired private DevFixtureSeeder devFixtureSeeder;
    @Autowired private ApartmentRepository apartmentRepository;
    @Autowired private ResidentRepository residentRepository;
    @Autowired private VehicleRepository vehicleRepository;
    @Autowired private HouseholdQueryService householdQueryService;
    @Autowired private VehicleQueryService vehicleQueryService;

    @BeforeAll
    void ensureCoreSeedPresent() {
        floorApartmentSeeder.seedFloorsAndApartments();
        feeTypeRateSeeder.seedFeeTypesAndRates();
        bootstrapAdminSeeder.seedBootstrapAdmin();
    }

    @Test
    void profileIsolation_runnerAbsentInTestAndProd_and150ApartmentsStayVacantBeforeManualCall() {
        assertThat(applicationContext.getBeansOfType(DevFixtureRunner.class)).isEmpty();

        new ApplicationContextRunner()
                .withPropertyValues("spring.profiles.active=prod")
                .withUserConfiguration(DevFixtureConfig.class, DevFixtureSeeder.class, DevFixtureRunner.class)
                .run(ctx -> {
                    assertThat(ctx).doesNotHaveBean(DevFixtureRunner.class);
                    assertThat(ctx).doesNotHaveBean(DevFixtureSeeder.class);
                });

        long vacantSeeded = countSql(
                "SELECT COUNT(*) FROM apartments WHERE code NOT LIKE 'TST-%' AND status = 'VACANT' AND deleted = FALSE");
        assertThat(vacantSeeded).isEqualTo(150L);
        assertThat(countSql("SELECT COUNT(*) FROM households WHERE code IN ('HO-T0101','HO-T0601','HO-T3001')"))
                .isZero();
    }

    @Test
    @Transactional
    void firstRunSeedsExpectedGraph_matchesQueryServicesAt20261201_andSecondRunIsIdempotent() {
        long adminsBefore = countSql("SELECT COUNT(*) FROM users WHERE role = 'ADMIN'");

        devFixtureSeeder.seedDevFixtures();
        flushAndClear();

        assertThat(countSql(
                "SELECT COUNT(*) FROM apartments WHERE code IN ('T01-01','T06-01','T30-01') AND status = 'OCCUPIED'"))
                .isEqualTo(3L);
        assertThat(countSql(
                "SELECT COUNT(*) FROM apartments WHERE code = 'T06-02' AND status = 'NOT_HANDED_OVER'"))
                .isEqualTo(1L);
        assertThat(countSql(
                "SELECT COUNT(*) FROM apartments WHERE code = 'T06-03' AND status = 'VACANT'"))
                .isEqualTo(1L);
        assertThat(countSql(
                "SELECT COUNT(*) FROM apartments WHERE code NOT LIKE 'TST-%' AND status = 'VACANT' AND deleted = FALSE"))
                .isEqualTo(146L);

        assertThat(countSql("""
                SELECT COUNT(*)
                FROM households h
                JOIN residents head ON h.head_resident_id = head.id
                WHERE h.code IN ('HO-T0101','HO-T0601','HO-T3001')
                  AND h.status = 'ACTIVE'
                  AND head.household_id = h.id
                """)).isEqualTo(3L);

        assertThat(countResidentsInHousehold("HO-T0101")).isEqualTo(2L);
        assertThat(countResidentsInHousehold("HO-T0601")).isEqualTo(3L);
        assertThat(countResidentsInHousehold("HO-T3001")).isEqualTo(2L);

        assertThat(countVehiclesInHousehold("HO-T0101", "MOTORBIKE")).isEqualTo(1L);
        assertThat(countVehiclesInHousehold("HO-T0601", "MOTORBIKE")).isEqualTo(2L);
        assertThat(countVehiclesInHousehold("HO-T0601", "CAR")).isEqualTo(1L);
        assertThat(countVehiclesInHousehold("HO-T3001", "CAR")).isEqualTo(2L);

        Map<String, Object> activeUser = jdbcTemplate.queryForMap(
                "SELECT password_hash, role, status, token_version, resident_id FROM users WHERE username = 'cu_dan_test'");
        Long headT0601Id = jdbcTemplate.queryForObject(
                "SELECT head_resident_id FROM households WHERE code = 'HO-T0601'", Long.class);
        assertThat(activeUser.get("role")).isEqualTo("USER");
        assertThat(activeUser.get("status")).isEqualTo("ACTIVE");
        assertThat(((Number) activeUser.get("token_version")).intValue()).isZero();
        assertThat(((Number) activeUser.get("resident_id")).longValue()).isEqualTo(headT0601Id);
        assertThat(passwordEncoder.matches(
                DevFixtureSeeder.DEFAULT_DEV_FIXTURE_PASSWORD, (String) activeUser.get("password_hash")))
                .isTrue();

        Map<String, Object> pendingUser = jdbcTemplate.queryForMap(
                "SELECT role, status, resident_id FROM users WHERE username = 'cu_dan_cho_duyet'");
        assertThat(pendingUser.get("role")).isEqualTo("USER");
        assertThat(pendingUser.get("status")).isEqualTo("PENDING");
        assertThat(pendingUser.get("resident_id")).isNull();
        assertThat(countSql("SELECT COUNT(*) FROM users WHERE role = 'ADMIN'")).isEqualTo(adminsBefore);

        List<HouseholdSummary> effectiveHouseholds = householdQueryService.findEffectiveAtDate(BILLING_CUTOFF);
        assertThat(effectiveHouseholds)
                .extracting(HouseholdSummary::apartmentCode)
                .containsExactlyInAnyOrder("T01-01", "T06-01", "T30-01");
        assertThat(effectiveHouseholds)
                .extracting(HouseholdSummary::headResidentName)
                .containsExactlyInAnyOrder("Nguyễn Văn An", "Lê Minh Châu", "Hoàng Quốc Khánh");

        List<Long> householdIds = effectiveHouseholds.stream().map(HouseholdSummary::id).toList();
        List<VehicleSummary> effectiveVehicles = vehicleQueryService
                .findEffectiveByHouseholdIdsAtDate(householdIds, BILLING_CUTOFF);
        assertThat(effectiveVehicles)
                .hasSize(6)
                .extracting(VehicleSummary::plate)
                .containsExactlyInAnyOrder(
                        "29A1-11111", "29B1-06011", "29B1-06012", "30K-12345", "30H-30001", "30H-30002");

        long householdsAfterFirst = countSql("SELECT COUNT(*) FROM households");
        long residentsAfterFirst = countSql("SELECT COUNT(*) FROM residents");
        long vehiclesAfterFirst = countSql("SELECT COUNT(*) FROM vehicles");
        long usersAfterFirst = countSql("SELECT COUNT(*) FROM users");

        devFixtureSeeder.seedDevFixtures();
        flushAndClear();

        assertThat(countSql("SELECT COUNT(*) FROM households")).isEqualTo(householdsAfterFirst);
        assertThat(countSql("SELECT COUNT(*) FROM residents")).isEqualTo(residentsAfterFirst);
        assertThat(countSql("SELECT COUNT(*) FROM vehicles")).isEqualTo(vehiclesAfterFirst);
        assertThat(countSql("SELECT COUNT(*) FROM users")).isEqualTo(usersAfterFirst);
    }

    @Test
    @Transactional
    void manualEditsToApartmentResidentAndCancelledVehicle_areNotOverwrittenOnSecondRun() {
        devFixtureSeeder.seedDevFixtures();
        flushAndClear();

        Apartment t0602 = apartmentRepository.findByCodeAndDeletedFalse("T06-02").orElseThrow();
        t0602.setStatus(ApartmentStatus.VACANT);
        apartmentRepository.save(t0602);

        Resident headT0601 = residentRepository.findByIdentityNumberAndDeletedFalse("001082060101").orElseThrow();
        headT0601.setFullName("TST Lê Minh Châu Sửa Tay");
        residentRepository.save(headT0601);

        Vehicle motorbike = vehicleRepository.findAll().stream()
                .filter(v -> "29A1-11111".equals(v.getPlate()))
                .findFirst()
                .orElseThrow();
        motorbike.setStatus(VehicleStatus.CANCELLED);
        motorbike.setRegisteredTo(LocalDate.of(2026, 11, 20));
        vehicleRepository.save(motorbike);
        flushAndClear();

        devFixtureSeeder.seedDevFixtures();
        flushAndClear();

        String t0602Status = jdbcTemplate.queryForObject(
                "SELECT status FROM apartments WHERE code = 'T06-02'", String.class);
        assertThat(t0602Status).isEqualTo("VACANT");

        String residentName = jdbcTemplate.queryForObject(
                "SELECT full_name FROM residents WHERE identity_number = '001082060101'", String.class);
        assertThat(residentName).isEqualTo("TST Lê Minh Châu Sửa Tay");

        assertThat(countSql("SELECT COUNT(*) FROM vehicles WHERE plate = '29A1-11111'")).isEqualTo(1L);
        String vehicleStatus = jdbcTemplate.queryForObject(
                "SELECT status FROM vehicles WHERE plate = '29A1-11111'", String.class);
        assertThat(vehicleStatus).isEqualTo("CANCELLED");
    }

    private long countResidentsInHousehold(String householdCode) {
        return countSql("""
                SELECT COUNT(*)
                FROM residents r JOIN households h ON r.household_id = h.id
                WHERE h.code = ?
                """, householdCode);
    }

    private long countVehiclesInHousehold(String householdCode, String vehicleType) {
        return countSql("""
                SELECT COUNT(*)
                FROM vehicles v JOIN households h ON v.household_id = h.id
                WHERE h.code = ? AND v.type = ?
                """, householdCode, vehicleType);
    }

    private long countSql(String sql, Object... args) {
        Long count = jdbcTemplate.queryForObject(sql, Long.class, args);
        return (count == null) ? 0L : count;
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
