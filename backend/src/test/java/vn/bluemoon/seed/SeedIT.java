package vn.bluemoon.seed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.apartment.repository.ApartmentRepository;
import vn.bluemoon.config.AppProperties;
import vn.bluemoon.fee.entity.FeeRate;
import vn.bluemoon.fee.entity.FeeType;
import vn.bluemoon.fee.entity.FeeTypeCode;
import vn.bluemoon.fee.repository.FeeRateRepository;
import vn.bluemoon.fee.repository.FeeTypeRepository;
import vn.bluemoon.support.AbstractIntegrationTest;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.repository.UserRepository;
import vn.bluemoon.user.service.UserService;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SeedIT extends AbstractIntegrationTest {

    private static final LocalDate SEED_EFFECTIVE_FROM = LocalDate.of(2026, 12, 1);

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private EntityManager entityManager;
    @Autowired private BuildingSeedRunner buildingSeedRunner;
    @Autowired private FloorApartmentSeeder floorApartmentSeeder;
    @Autowired private FeeTypeRateSeeder feeTypeRateSeeder;
    @Autowired private BootstrapAdminSeeder bootstrapAdminSeeder;
    @Autowired private ApartmentRepository apartmentRepository;
    @Autowired private FeeTypeRepository feeTypeRepository;
    @Autowired private FeeRateRepository feeRateRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserService userService;

    @BeforeAll
    void ensureCoreSeedPresent() {
        floorApartmentSeeder.seedFloorsAndApartments();
        feeTypeRateSeeder.seedFeeTypesAndRates();
        bootstrapAdminSeeder.seedBootstrapAdmin();
    }

    @Test
    void floorsAndApartments_matchBuildingSpecDistributionTypesAndVacantStatus() {
        assertThat(countSql("SELECT COUNT(*) FROM floors")).isEqualTo(30L);
        assertThat(countSql("SELECT COUNT(*) FROM floors WHERE number = 1 AND type = 'KIOT'")).isEqualTo(1L);
        assertThat(countSql("SELECT COUNT(*) FROM floors WHERE number BETWEEN 2 AND 5 AND type = 'PODIUM'"))
                .isEqualTo(4L);
        assertThat(countSql("SELECT COUNT(*) FROM floors WHERE number BETWEEN 6 AND 29 AND type = 'RESIDENTIAL'"))
                .isEqualTo(24L);
        assertThat(countSql("SELECT COUNT(*) FROM floors WHERE number = 30 AND type = 'PENTHOUSE'"))
                .isEqualTo(1L);

        assertThat(countSql("SELECT COUNT(*) FROM apartments WHERE code NOT LIKE 'TST-%'")).isEqualTo(150L);
        assertThat(countSql(
                "SELECT COUNT(*) FROM apartments WHERE code NOT LIKE 'TST-%' AND status = 'VACANT' AND deleted = FALSE"))
                .isEqualTo(150L);

        assertThat(countApartmentsByArea("50.00")).isEqualTo(4L);
        assertThat(countApartmentsByArea("65.00")).isEqualTo(48L);
        assertThat(countApartmentsByArea("75.00")).isEqualTo(48L);
        assertThat(countApartmentsByArea("90.00")).isEqualTo(48L);
        assertThat(countApartmentsByArea("150.00")).isEqualTo(2L);

        long podiumApartments = countSql("""
                SELECT COUNT(*)
                FROM apartments a JOIN floors f ON a.floor_id = f.id
                WHERE a.code NOT LIKE 'TST-%' AND f.type = 'PODIUM'
                """);
        assertThat(podiumApartments).isZero();

        long mismatchedTypes = countSql("""
                SELECT COUNT(*)
                FROM apartments a JOIN floors f ON a.floor_id = f.id
                WHERE a.code NOT LIKE 'TST-%'
                  AND NOT (
                    (f.type = 'KIOT' AND a.type = 'KIOT')
                    OR (f.type = 'RESIDENTIAL' AND a.type = 'STANDARD')
                    OR (f.type = 'PENTHOUSE' AND a.type = 'PENTHOUSE')
                  )
                """);
        assertThat(mismatchedTypes).isZero();
    }

    @Test
    void feeTypesFeeRatesAndBootstrapAdmin_matchPhase1Defaults() {
        assertThat(countSql("SELECT COUNT(*) FROM fee_types")).isEqualTo(7L);
        for (FeeTypeCode code : FeeTypeCode.values()) {
            assertThat(countSql("SELECT COUNT(*) FROM fee_types WHERE code = ?", code.name()))
                    .isEqualTo(1L);
        }

        Date expectedDate = Date.valueOf(SEED_EFFECTIVE_FROM);
        assertThat(countSql("SELECT COUNT(*) FROM fee_rates WHERE effective_from = ?", expectedDate))
                .isEqualTo(8L);

        for (ApartmentType aptType : ApartmentType.values()) {
            assertRateExists("SERVICE", aptType.name(), new BigDecimal("10000.00"), expectedDate);
            assertRateExists("MANAGEMENT", aptType.name(), new BigDecimal("7000.00"), expectedDate);
        }
        assertGeneralRateExists("PARKING_MOTORBIKE", new BigDecimal("70000.00"), expectedDate);
        assertGeneralRateExists("PARKING_CAR", new BigDecimal("1200000.00"), expectedDate);

        assertThat(countSql(
                "SELECT COUNT(*) FROM users WHERE username = 'testadmin' AND role = 'ADMIN' AND status = 'ACTIVE'"))
                .isEqualTo(1L);
    }

    @Test
    void rerunningSeedersSecondTime_doesNotChangeRecordCounts() {
        long floorsBefore = countSql("SELECT COUNT(*) FROM floors");
        long apartmentsBefore = countSql("SELECT COUNT(*) FROM apartments");
        long feeTypesBefore = countSql("SELECT COUNT(*) FROM fee_types");
        long feeRatesBefore = countSql("SELECT COUNT(*) FROM fee_rates");
        long adminsBefore = countSql("SELECT COUNT(*) FROM users WHERE role = 'ADMIN'");

        buildingSeedRunner.run(new DefaultApplicationArguments());

        assertThat(countSql("SELECT COUNT(*) FROM floors")).isEqualTo(floorsBefore);
        assertThat(countSql("SELECT COUNT(*) FROM apartments")).isEqualTo(apartmentsBefore);
        assertThat(countSql("SELECT COUNT(*) FROM fee_types")).isEqualTo(feeTypesBefore);
        assertThat(countSql("SELECT COUNT(*) FROM fee_rates")).isEqualTo(feeRatesBefore);
        assertThat(countSql("SELECT COUNT(*) FROM users WHERE role = 'ADMIN'")).isEqualTo(adminsBefore);
    }

    @Test
    @Transactional
    void modifiedApartmentArea_isNotOverwrittenOnReseed() {
        Apartment apartment = apartmentRepository.findByCodeAndDeletedFalse("T06-01").orElseThrow();
        apartment.setArea(new BigDecimal("68.75"));
        apartmentRepository.save(apartment);
        entityManager.flush();
        entityManager.clear();

        floorApartmentSeeder.seedFloorsAndApartments();
        entityManager.flush();
        entityManager.clear();

        BigDecimal dbArea = jdbcTemplate.queryForObject(
                "SELECT area FROM apartments WHERE code = 'T06-01'", BigDecimal.class);
        assertThat(dbArea).isEqualByComparingTo("68.75");
        assertThat(countSql("SELECT COUNT(*) FROM apartments WHERE code NOT LIKE 'TST-%'")).isEqualTo(150L);
    }

    @Test
    @Transactional
    void modifiedFeeRate_isNotOverwrittenOnReseed() {
        FeeType serviceType = feeTypeRepository.findByCode(FeeTypeCode.SERVICE).orElseThrow();
        FeeRate standardServiceRate = feeRateRepository
                .findAllByFeeTypeIdOrderByEffectiveFromDescIdDesc(serviceType.getId())
                .stream()
                .filter(r -> r.getApartmentType() == ApartmentType.STANDARD
                        && SEED_EFFECTIVE_FROM.equals(r.getEffectiveFrom()))
                .findFirst()
                .orElseThrow();

        standardServiceRate.setUnitPrice(new BigDecimal("12500.00"));
        feeRateRepository.save(standardServiceRate);
        entityManager.flush();
        entityManager.clear();

        feeTypeRateSeeder.seedFeeTypesAndRates();
        entityManager.flush();
        entityManager.clear();

        BigDecimal dbPrice = jdbcTemplate.queryForObject(
                """
                SELECT fr.unit_price
                FROM fee_rates fr JOIN fee_types ft ON fr.fee_type_id = ft.id
                WHERE ft.code = 'SERVICE'
                  AND fr.apartment_type = 'STANDARD'
                  AND fr.effective_from = ?
                """,
                BigDecimal.class,
                Date.valueOf(SEED_EFFECTIVE_FROM));
        assertThat(dbPrice).isEqualByComparingTo("12500.00");
        assertThat(countSql("SELECT COUNT(*) FROM fee_rates WHERE effective_from = ?",
                Date.valueOf(SEED_EFFECTIVE_FROM))).isEqualTo(8L);
    }

    @Test
    @Transactional
    void softDeletedApartment_isNotRecreatedOrRevivedOnReseed() {
        Apartment apartment = apartmentRepository.findByCodeAndDeletedFalse("T06-02").orElseThrow();
        apartment.setDeleted(true);
        apartmentRepository.save(apartment);
        entityManager.flush();
        entityManager.clear();

        floorApartmentSeeder.seedFloorsAndApartments();
        entityManager.flush();
        entityManager.clear();

        Boolean dbDeleted = jdbcTemplate.queryForObject(
                "SELECT deleted FROM apartments WHERE code = 'T06-02'", Boolean.class);
        assertThat(dbDeleted).isTrue();
        assertThat(countSql("SELECT COUNT(*) FROM apartments WHERE code NOT LIKE 'TST-%'")).isEqualTo(150L);
    }

    @Test
    @Transactional
    void bootstrapAdminSeeder_skipsExistingAdminWithoutReset_andFailsWhenMissingConfigWithoutAdmin() {
        User admin = userRepository.findByUsername("testadmin").orElseThrow();
        String originalHash = admin.getPasswordHash();
        admin.setFullName("TST Modified Bootstrap Name");
        userRepository.save(admin);
        entityManager.flush();
        entityManager.clear();

        bootstrapAdminSeeder.seedBootstrapAdmin();
        entityManager.flush();
        entityManager.clear();

        User reloaded = userRepository.findByUsername("testadmin").orElseThrow();
        assertThat(reloaded.getFullName()).isEqualTo("TST Modified Bootstrap Name");
        assertThat(reloaded.getPasswordHash()).isEqualTo(originalHash);

        List<User> admins = userRepository.findAll().stream()
                .filter(u -> u.getRole() == UserRole.ADMIN)
                .toList();
        userRepository.deleteAll(admins);
        entityManager.flush();
        entityManager.clear();

        BootstrapAdminSeeder emptyConfigSeeder = new BootstrapAdminSeeder(new AppProperties(), userService);
        assertThatThrownBy(emptyConfigSeeder::seedBootstrapAdmin)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("BOOTSTRAP_ADMIN_USERNAME");
    }

    private long countApartmentsByArea(String area) {
        return countSql(
                "SELECT COUNT(*) FROM apartments WHERE code NOT LIKE 'TST-%' AND area = ?",
                new BigDecimal(area));
    }

    private void assertRateExists(
            String feeCode, String apartmentType, BigDecimal expectedPrice, Date effectiveFrom) {
        long matches = countSql(
                """
                SELECT COUNT(*)
                FROM fee_rates fr JOIN fee_types ft ON fr.fee_type_id = ft.id
                WHERE ft.code = ?
                  AND fr.apartment_type = ?
                  AND fr.apartment_type_key = ?
                  AND fr.unit_price = ?
                  AND fr.effective_from = ?
                """,
                feeCode, apartmentType, apartmentType, expectedPrice, effectiveFrom);
        assertThat(matches).isEqualTo(1L);
    }

    private void assertGeneralRateExists(String feeCode, BigDecimal expectedPrice, Date effectiveFrom) {
        long matches = countSql(
                """
                SELECT COUNT(*)
                FROM fee_rates fr JOIN fee_types ft ON fr.fee_type_id = ft.id
                WHERE ft.code = ?
                  AND fr.apartment_type IS NULL
                  AND fr.apartment_type_key = 'ALL'
                  AND fr.unit_price = ?
                  AND fr.effective_from = ?
                """,
                feeCode, expectedPrice, effectiveFrom);
        assertThat(matches).isEqualTo(1L);
    }

    private long countSql(String sql, Object... args) {
        Long count = jdbcTemplate.queryForObject(sql, Long.class, args);
        return (count == null) ? 0L : count;
    }
}
