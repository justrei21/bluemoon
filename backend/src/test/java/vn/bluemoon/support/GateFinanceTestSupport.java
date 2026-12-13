package vn.bluemoon.support;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.apartment.entity.Floor;
import vn.bluemoon.apartment.repository.ApartmentRepository;
import vn.bluemoon.apartment.repository.FloorRepository;
import vn.bluemoon.config.AppClockConfig;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;
import vn.bluemoon.household.repository.HouseholdRepository;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.repository.UserRepository;

/**
 * Shared fixture helper for Phase 1 Gate finance integration tests.
 */
public final class GateFinanceTestSupport {

    private GateFinanceTestSupport() {
    }

    public static Household createActiveHousehold(
            FloorRepository floorRepository,
            ApartmentRepository apartmentRepository,
            HouseholdRepository householdRepository,
            String codePrefix,
            List<Long> apartmentIds,
            List<Long> householdIds) {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        Floor floor = floorRepository.findByNumber(6).orElseThrow();
        Apartment apt = new Apartment();
        apt.setFloor(floor);
        apt.setCode(codePrefix + "-" + suffix);
        apt.setArea(new BigDecimal("65.00"));
        apt.setType(ApartmentType.STANDARD);
        apt.setStatus(ApartmentStatus.OCCUPIED);
        apt = apartmentRepository.saveAndFlush(apt);
        apartmentIds.add(apt.getId());

        Household h = new Household();
        h.setApartment(apt);
        h.setCode("H-" + codePrefix + "-" + suffix);
        h.setStatus(HouseholdStatus.ACTIVE);
        h.setStartDate(LocalDate.now(AppClockConfig.BUSINESS_ZONE).minusMonths(2));
        h = householdRepository.saveAndFlush(h);
        householdIds.add(h.getId());
        return h;
    }

    public static User createActiveAdmin(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            String username,
            String phone) {
        User user = new User();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode("TestPassword123!"));
        user.setFullName("Gate Admin " + username);
        user.setEmail(username.toLowerCase() + "@example.com");
        user.setPhone(phone);
        user.setRole(UserRole.ADMIN);
        user.setStatus(UserStatus.ACTIVE);
        user.setTokenVersion(0);
        return userRepository.saveAndFlush(user);
    }

    public static void cleanupContributionFixtures(
            JdbcTemplate jdbcTemplate,
            List<Long> contributionIds,
            List<Long> typeIds,
            List<Long> householdIds,
            List<Long> apartmentIds,
            String userPrefix) {
        for (Long cid : contributionIds) {
            List<Long> rcIds = jdbcTemplate.queryForList(
                    "SELECT id FROM resident_contributions WHERE contribution_id = ?", Long.class, cid);
            for (Long rcId : rcIds) {
                jdbcTemplate.update("DELETE FROM payments WHERE resident_contribution_id = ?", rcId);
                jdbcTemplate.update("DELETE FROM payment_references WHERE resident_contribution_id = ?", rcId);
                jdbcTemplate.update(
                        "DELETE FROM audit_logs WHERE entity_type = 'resident_contributions' AND entity_id = ?", rcId);
            }
            jdbcTemplate.update("DELETE FROM resident_contributions WHERE contribution_id = ?", cid);
            jdbcTemplate.update("DELETE FROM audit_logs WHERE entity_type = 'contributions' AND entity_id = ?", cid);
            jdbcTemplate.update("DELETE FROM contributions WHERE id = ?", cid);
        }
        for (Long tid : typeIds) {
            jdbcTemplate.update("DELETE FROM audit_logs WHERE entity_type = 'contribution_types' AND entity_id = ?", tid);
            jdbcTemplate.update("DELETE FROM contribution_types WHERE id = ?", tid);
        }
        for (Long hid : householdIds) {
            jdbcTemplate.update("DELETE FROM households WHERE id = ?", hid);
        }
        for (Long aid : apartmentIds) {
            jdbcTemplate.update("DELETE FROM apartments WHERE id = ?", aid);
        }
        jdbcTemplate.update("DELETE FROM users WHERE username LIKE ?", userPrefix + "%");
        contributionIds.clear();
        typeIds.clear();
        householdIds.clear();
        apartmentIds.clear();
    }
}
