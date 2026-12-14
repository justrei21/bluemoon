package vn.bluemoon.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.apartment.repository.ApartmentRepository;
import vn.bluemoon.apartment.repository.FloorRepository;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;
import vn.bluemoon.household.repository.HouseholdRepository;
import vn.bluemoon.resident.entity.Gender;
import vn.bluemoon.resident.entity.ResidenceType;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.resident.entity.ResidentStatus;
import vn.bluemoon.resident.repository.ResidentRepository;
import vn.bluemoon.support.AbstractIntegrationTest;
import vn.bluemoon.user.dto.PortalContext;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.repository.UserRepository;
import vn.bluemoon.user.service.PortalContextService;

/**
 * P2-00: the anti-IDOR resolver must accept only a fully valid user -> resident -> household -> apartment chain.
 */
class PortalContextServiceIT extends AbstractIntegrationTest {

    private static final String USER_PREFIX = "TST-p200-pc-";
    private static final String CODE_PREFIX = "TST-P200-";

    @Autowired private PortalContextService portalContextService;
    @Autowired private UserRepository userRepository;
    @Autowired private ResidentRepository residentRepository;
    @Autowired private HouseholdRepository householdRepository;
    @Autowired private ApartmentRepository apartmentRepository;
    @Autowired private FloorRepository floorRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;

    private record Fixture(User user, Resident resident, Household household, Apartment apartment) {}

    @BeforeEach
    void setUp() {
        cleanup();
    }

    @AfterEach
    void tearDown() {
        cleanup();
    }

    @Test
    void validLinkResolvesAllFourIdentifiers() {
        Fixture f = createFixture();

        PortalContext context = portalContextService.resolve(f.user().getId());

        assertThat(context.userId()).isEqualTo(f.user().getId());
        assertThat(context.residentId()).isEqualTo(f.resident().getId());
        assertThat(context.householdId()).isEqualTo(f.household().getId());
        assertThat(context.apartmentId()).isEqualTo(f.apartment().getId());
    }

    @Test
    void nonActiveUserIsDenied() {
        Fixture f = createFixture();
        jdbcTemplate.update("UPDATE users SET status = 'LOCKED' WHERE id = ?", f.user().getId());

        assertDenied(f.user().getId());
    }

    @Test
    void unknownOrNullUserIsDenied() {
        assertDenied(Long.MAX_VALUE);
        assertThatThrownBy(() -> portalContextService.resolve(null)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void userWithoutLinkedResidentIsDenied() {
        User unlinked = createUser(null);

        assertDenied(unlinked.getId());
    }

    @Test
    void deletedOrInactiveResidentIsDenied() {
        Fixture deleted = createFixture();
        jdbcTemplate.update("UPDATE residents SET deleted = 1 WHERE id = ?", deleted.resident().getId());
        assertDenied(deleted.user().getId());

        Fixture movedOut = createFixture();
        jdbcTemplate.update("UPDATE residents SET status = 'MOVED_OUT' WHERE id = ?", movedOut.resident().getId());
        assertDenied(movedOut.user().getId());
    }

    @Test
    void endedOrDeletedHouseholdIsDenied() {
        Fixture ended = createFixture();
        jdbcTemplate.update(
                "UPDATE households SET status = 'ENDED', end_date = CURRENT_DATE() WHERE id = ?",
                ended.household().getId());
        assertDenied(ended.user().getId());

        Fixture deleted = createFixture();
        jdbcTemplate.update("UPDATE households SET deleted = 1 WHERE id = ?", deleted.household().getId());
        assertDenied(deleted.user().getId());
    }

    @Test
    void deletedApartmentIsDenied() {
        Fixture f = createFixture();
        jdbcTemplate.update("UPDATE apartments SET deleted = 1 WHERE id = ?", f.apartment().getId());

        assertDenied(f.user().getId());
    }

    private void assertDenied(Long userId) {
        assertThatThrownBy(() -> portalContextService.resolve(userId)).isInstanceOf(AccessDeniedException.class);
    }

    private Fixture createFixture() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        Apartment apartment = new Apartment();
        apartment.setFloor(floorRepository.findByNumber(6).orElseThrow());
        apartment.setCode(CODE_PREFIX + suffix);
        apartment.setArea(new BigDecimal("65.00"));
        apartment.setType(ApartmentType.STANDARD);
        apartment.setStatus(ApartmentStatus.OCCUPIED);
        apartment = apartmentRepository.saveAndFlush(apartment);

        Household household = new Household();
        household.setApartment(apartment);
        household.setCode(CODE_PREFIX + "H-" + suffix);
        household.setStatus(HouseholdStatus.ACTIVE);
        household.setStartDate(LocalDate.of(2026, 1, 1));
        household = householdRepository.saveAndFlush(household);

        Resident resident = new Resident();
        resident.setHousehold(household);
        resident.setFullName(CODE_PREFIX + "Resident " + suffix);
        resident.setDateOfBirth(LocalDate.of(1990, 5, 20));
        resident.setGender(Gender.MALE);
        resident.setPhone("0901112233");
        resident.setRelationshipToHead("Chu ho");
        resident.setResidenceType(ResidenceType.PERMANENT);
        resident.setStatus(ResidentStatus.ACTIVE);
        resident = residentRepository.saveAndFlush(resident);

        return new Fixture(createUser(resident), resident, household, apartment);
    }

    private User createUser(Resident resident) {
        String username = USER_PREFIX + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        User user = new User();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode("TestPassword123!"));
        user.setFullName("Portal Context " + username);
        user.setEmail(username.toLowerCase() + "@example.com");
        user.setPhone("0900000200");
        user.setRole(UserRole.USER);
        user.setStatus(UserStatus.ACTIVE);
        user.setTokenVersion(0);
        user.setResident(resident);
        return userRepository.saveAndFlush(user);
    }

    private void cleanup() {
        jdbcTemplate.update("DELETE FROM users WHERE username LIKE ?", USER_PREFIX + "%");
        jdbcTemplate.update("DELETE FROM residents WHERE full_name LIKE ?", CODE_PREFIX + "%");
        jdbcTemplate.update("DELETE FROM households WHERE code LIKE ?", CODE_PREFIX + "%");
        jdbcTemplate.update("DELETE FROM apartments WHERE code LIKE ?", CODE_PREFIX + "%");
    }
}
