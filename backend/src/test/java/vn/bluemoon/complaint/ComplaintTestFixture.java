package vn.bluemoon.complaint;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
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
import vn.bluemoon.security.JwtService;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.repository.UserRepository;

/**
 * Isolated test data for P3-01: every row uses the TST-P3C prefix and is removed by {@link #cleanup()}.
 */
final class ComplaintTestFixture {

    static final String USER_PREFIX = "TST-p3c-";
    static final String CODE_PREFIX = "TST-P3C-";

    private final JdbcTemplate jdbc;
    private final FloorRepository floorRepository;
    private final ApartmentRepository apartmentRepository;
    private final HouseholdRepository householdRepository;
    private final ResidentRepository residentRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    ComplaintTestFixture(
            JdbcTemplate jdbc,
            FloorRepository floorRepository,
            ApartmentRepository apartmentRepository,
            HouseholdRepository householdRepository,
            ResidentRepository residentRepository,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService) {
        this.jdbc = jdbc;
        this.floorRepository = floorRepository;
        this.apartmentRepository = apartmentRepository;
        this.householdRepository = householdRepository;
        this.residentRepository = residentRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    User createLinkedUser(String tag) {
        String s = tag + "-" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
        Apartment apt = new Apartment();
        apt.setFloor(floorRepository.findByNumber(7).orElseThrow());
        apt.setCode(CODE_PREFIX + s);
        apt.setArea(new BigDecimal("70.00"));
        apt.setType(ApartmentType.STANDARD);
        apt.setStatus(ApartmentStatus.OCCUPIED);
        apt = apartmentRepository.saveAndFlush(apt);

        Household hh = new Household();
        hh.setApartment(apt);
        hh.setCode(CODE_PREFIX + "H-" + s);
        hh.setStatus(HouseholdStatus.ACTIVE);
        hh.setStartDate(LocalDate.of(2026, 1, 1));
        hh = householdRepository.saveAndFlush(hh);

        Resident r = new Resident();
        r.setHousehold(hh);
        r.setFullName(CODE_PREFIX + "Res-" + s);
        r.setDateOfBirth(LocalDate.of(1991, 2, 3));
        r.setGender(Gender.MALE);
        r.setRelationshipToHead("Chu ho");
        r.setResidenceType(ResidenceType.PERMANENT);
        r.setStatus(ResidentStatus.ACTIVE);
        r = residentRepository.saveAndFlush(r);

        return createUser(s.toLowerCase(), UserRole.USER, r);
    }

    User createUser(String suffix, UserRole role, Resident resident) {
        String username = USER_PREFIX + suffix;
        User u = new User();
        u.setUsername(username);
        u.setPasswordHash(passwordEncoder.encode("TestPassword123!"));
        u.setFullName("Complaint " + suffix);
        u.setEmail(username.toLowerCase() + "@example.com");
        u.setPhone("0900000301");
        u.setRole(role);
        u.setStatus(UserStatus.ACTIVE);
        u.setTokenVersion(0);
        u.setResident(resident);
        return userRepository.saveAndFlush(u);
    }

    long householdIdOf(User user) {
        return jdbc.queryForObject(
                "SELECT r.household_id FROM users u JOIN residents r ON r.id = u.resident_id WHERE u.id = ?",
                Long.class, user.getId());
    }

    int countComplaintsBy(User user) {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM complaints WHERE created_by_user_id = ?", Integer.class, user.getId());
    }

    String token(User user) {
        return jwtService.generateToken(user.getId(), user.getRole(), user.getTokenVersion());
    }

    void cleanup() {
        String users = "(SELECT id FROM (SELECT id FROM users WHERE username LIKE ?) t)";
        jdbc.update("DELETE FROM complaints WHERE created_by_user_id IN " + users, USER_PREFIX + "%");
        jdbc.update("DELETE FROM audit_logs WHERE actor_user_id IN " + users, USER_PREFIX + "%");
        jdbc.update("DELETE FROM users WHERE username LIKE ?", USER_PREFIX + "%");
        jdbc.update("DELETE FROM residents WHERE full_name LIKE ?", CODE_PREFIX + "%");
        jdbc.update("DELETE FROM households WHERE code LIKE ?", CODE_PREFIX + "%");
        jdbc.update("DELETE FROM apartments WHERE code LIKE ?", CODE_PREFIX + "%");
    }
}
