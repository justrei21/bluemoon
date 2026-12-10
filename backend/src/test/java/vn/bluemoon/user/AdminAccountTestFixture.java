package vn.bluemoon.user;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpHeaders;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.apartment.entity.Floor;
import vn.bluemoon.apartment.repository.ApartmentRepository;
import vn.bluemoon.apartment.repository.FloorRepository;
import vn.bluemoon.audit.entity.AuditLog;
import vn.bluemoon.audit.repository.AuditLogRepository;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;
import vn.bluemoon.household.repository.HouseholdRepository;
import vn.bluemoon.resident.entity.Gender;
import vn.bluemoon.resident.entity.ResidenceType;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.resident.entity.ResidentStatus;
import vn.bluemoon.resident.repository.ResidentRepository;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.repository.UserRepository;

/**
 * Fixture builder and FK-safe cleanup helper for {@link AdminAccountIT}.
 */
final class AdminAccountTestFixture {

    static final String USER_PREFIX = "TST-adm-";
    static final String GRAPH_PREFIX = "TST-ADM-";
    static final String SYSTEM_AUDIT_ACTION = "TST_ADM_SYSTEM_EVENT";
    static final String RAW_PASSWORD = "Secret123!";

    private final TransactionTemplate tx;
    private final UserRepository userRepository;
    private final AuditLogRepository auditLogRepository;
    private final FloorRepository floorRepository;
    private final ApartmentRepository apartmentRepository;
    private final HouseholdRepository householdRepository;
    private final ResidentRepository residentRepository;
    private final PasswordEncoder passwordEncoder;

    AdminAccountTestFixture(
            PlatformTransactionManager txManager,
            UserRepository userRepository,
            AuditLogRepository auditLogRepository,
            FloorRepository floorRepository,
            ApartmentRepository apartmentRepository,
            HouseholdRepository householdRepository,
            ResidentRepository residentRepository,
            PasswordEncoder passwordEncoder) {
        this.tx = new TransactionTemplate(txManager);
        this.userRepository = userRepository;
        this.auditLogRepository = auditLogRepository;
        this.floorRepository = floorRepository;
        this.apartmentRepository = apartmentRepository;
        this.householdRepository = householdRepository;
        this.residentRepository = residentRepository;
        this.passwordEncoder = passwordEncoder;
    }

    User createUser(String suffix, UserRole role, UserStatus status, Resident resident) {
        String username = USER_PREFIX + suffix;
        User user = new User();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(RAW_PASSWORD));
        user.setFullName("Admin Test " + suffix);
        user.setEmail(username.toLowerCase() + "@example.com");
        user.setPhone("0912345678");
        user.setRole(role);
        user.setStatus(status);
        user.setTokenVersion(0);
        user.setResident(resident);
        return userRepository.saveAndFlush(user);
    }

    Household createHouseholdGraph(String codeSuffix) {
        Floor floor = floorRepository.findByNumber(6).orElseThrow();
        Apartment apartment = new Apartment();
        apartment.setFloor(floor);
        apartment.setCode(GRAPH_PREFIX + codeSuffix);
        apartment.setArea(new BigDecimal("75.00"));
        apartment.setType(ApartmentType.STANDARD);
        apartment.setStatus(ApartmentStatus.OCCUPIED);
        apartment = apartmentRepository.saveAndFlush(apartment);

        Household household = new Household();
        household.setApartment(apartment);
        household.setCode(GRAPH_PREFIX + "H-" + codeSuffix);
        household.setStatus(HouseholdStatus.ACTIVE);
        household.setStartDate(LocalDate.of(2026, 1, 1));
        return householdRepository.saveAndFlush(household);
    }

    Resident createResident(Household household, String nameSuffix, ResidentStatus status, boolean deleted) {
        Resident resident = new Resident();
        resident.setHousehold(household);
        resident.setFullName(GRAPH_PREFIX + nameSuffix);
        resident.setDateOfBirth(LocalDate.of(1992, 4, 10));
        resident.setGender(Gender.MALE);
        resident.setPhone("0912345678");
        resident.setRelationshipToHead("MEMBER");
        resident.setResidenceType(ResidenceType.PERMANENT);
        resident.setStatus(status);
        resident.setDeleted(deleted);
        return residentRepository.saveAndFlush(resident);
    }

    List<Long> suspendPreExistingActiveAdmins() {
        return tx.execute(status -> {
            List<User> existing = userRepository.findAll().stream()
                    .filter(u -> u.getRole() == UserRole.ADMIN
                            && u.getStatus() == UserStatus.ACTIVE
                            && (u.getUsername() == null || !u.getUsername().startsWith(USER_PREFIX)))
                    .toList();
            for (User admin : existing) {
                admin.setStatus(UserStatus.LOCKED);
            }
            userRepository.saveAllAndFlush(existing);
            return existing.stream().map(User::getId).toList();
        });
    }

    void restoreSuspendedAdmins(List<Long> suspendedIds) {
        if (suspendedIds == null || suspendedIds.isEmpty()) {
            return;
        }
        tx.executeWithoutResult(status -> {
            List<User> admins = userRepository.findAllById(suspendedIds);
            for (User admin : admins) {
                admin.setStatus(UserStatus.ACTIVE);
            }
            userRepository.saveAllAndFlush(admins);
        });
    }

    void cleanupAll() {
        tx.executeWithoutResult(status -> {
            List<User> testUsers = userRepository.findAll().stream()
                    .filter(u -> u.getUsername() != null && u.getUsername().startsWith(USER_PREFIX))
                    .toList();
            Set<Long> testUserIds = testUsers.stream().map(User::getId).collect(Collectors.toSet());

            List<AuditLog> testLogs = auditLogRepository.findAll().stream()
                    .filter(log -> isTestAuditLog(log, testUserIds))
                    .toList();
            if (!testLogs.isEmpty()) {
                auditLogRepository.deleteAll(testLogs);
                auditLogRepository.flush();
            }

            if (!testUsers.isEmpty()) {
                userRepository.deleteAll(testUsers);
                userRepository.flush();
            }

            List<Resident> residents = residentRepository.findAll().stream()
                    .filter(r -> r.getFullName() != null && r.getFullName().startsWith(GRAPH_PREFIX))
                    .toList();
            if (!residents.isEmpty()) {
                residentRepository.deleteAll(residents);
                residentRepository.flush();
            }

            List<Household> households = householdRepository.findAll().stream()
                    .filter(h -> h.getCode() != null && h.getCode().startsWith(GRAPH_PREFIX))
                    .toList();
            if (!households.isEmpty()) {
                householdRepository.deleteAll(households);
                householdRepository.flush();
            }

            List<Apartment> apartments = apartmentRepository.findAll().stream()
                    .filter(a -> a.getCode() != null && a.getCode().startsWith(GRAPH_PREFIX))
                    .toList();
            if (!apartments.isEmpty()) {
                apartmentRepository.deleteAll(apartments);
                apartmentRepository.flush();
            }
        });
    }

    private static boolean isTestAuditLog(AuditLog log, Set<Long> testUserIds) {
        if (SYSTEM_AUDIT_ACTION.equals(log.getAction())) {
            return true;
        }
        if (log.getActorUser() != null && testUserIds.contains(log.getActorUser().getId())) {
            return true;
        }
        return "USER".equals(log.getEntityType())
                && log.getEntityId() != null
                && testUserIds.contains(log.getEntityId());
    }

    static MockHttpServletRequestBuilder bearer(MockHttpServletRequestBuilder builder, String token) {
        return builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    static RequestPostProcessor remoteIp(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }
}
