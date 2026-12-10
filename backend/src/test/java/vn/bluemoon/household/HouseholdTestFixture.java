package vn.bluemoon.household;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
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
import vn.bluemoon.resident.entity.ResidencyChange;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.resident.entity.ResidentStatus;
import vn.bluemoon.resident.repository.ResidencyChangeRepository;
import vn.bluemoon.resident.repository.ResidentRepository;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.repository.UserRepository;

/**
 * Shared fixture builder and FK-safe cleanup helper for {@code B1-03} integration tests.
 */
public final class HouseholdTestFixture {

    public static final String USER_PREFIX = "TST-b103-";
    public static final String CODE_PREFIX = "TST-B103-";
    public static final String RAW_PASSWORD = "Secret123!";

    private final TransactionTemplate tx;
    private final UserRepository userRepository;
    private final AuditLogRepository auditLogRepository;
    private final FloorRepository floorRepository;
    private final ApartmentRepository apartmentRepository;
    private final HouseholdRepository householdRepository;
    private final ResidentRepository residentRepository;
    private final ResidencyChangeRepository residencyChangeRepository;
    private final PasswordEncoder passwordEncoder;

    public HouseholdTestFixture(
            PlatformTransactionManager txManager,
            UserRepository userRepository,
            AuditLogRepository auditLogRepository,
            FloorRepository floorRepository,
            ApartmentRepository apartmentRepository,
            HouseholdRepository householdRepository,
            ResidentRepository residentRepository,
            ResidencyChangeRepository residencyChangeRepository,
            PasswordEncoder passwordEncoder) {
        this.tx = new TransactionTemplate(txManager);
        this.userRepository = userRepository;
        this.auditLogRepository = auditLogRepository;
        this.floorRepository = floorRepository;
        this.apartmentRepository = apartmentRepository;
        this.householdRepository = householdRepository;
        this.residentRepository = residentRepository;
        this.residencyChangeRepository = residencyChangeRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public User createUser(String suffix, UserRole role, UserStatus status) {
        String username = USER_PREFIX + suffix;
        User user = new User();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(RAW_PASSWORD));
        user.setFullName("B103 Test " + suffix);
        user.setEmail(username.toLowerCase() + "@example.com");
        user.setPhone("0912345678");
        user.setRole(role);
        user.setStatus(status);
        user.setTokenVersion(0);
        return userRepository.saveAndFlush(user);
    }

    public Floor floorByNumber(int number) {
        return floorRepository.findByNumber(number).orElseThrow();
    }

    public Apartment createApartment(int floorNumber, String codeSuffix, ApartmentType type, ApartmentStatus status) {
        Floor floor = floorByNumber(floorNumber);
        Apartment apartment = new Apartment();
        apartment.setFloor(floor);
        apartment.setCode(CODE_PREFIX + codeSuffix);
        apartment.setArea(new BigDecimal("72.50"));
        apartment.setType(type);
        apartment.setStatus(status);
        apartment.setDeleted(false);
        return apartmentRepository.saveAndFlush(apartment);
    }

    public Household createActiveHousehold(Apartment apartment, String codeSuffix, LocalDate startDate) {
        Household household = new Household();
        household.setApartment(apartment);
        household.setCode(CODE_PREFIX + "H-" + codeSuffix);
        household.setStatus(HouseholdStatus.ACTIVE);
        household.setStartDate(startDate);
        household.setDeleted(false);
        return householdRepository.saveAndFlush(household);
    }

    public Resident createResident(Household household, String nameSuffix, ResidentStatus status, String identityNumber) {
        Resident resident = new Resident();
        resident.setHousehold(household);
        resident.setFullName(CODE_PREFIX + nameSuffix);
        resident.setDateOfBirth(LocalDate.of(1993, 5, 15));
        resident.setGender(Gender.FEMALE);
        resident.setIdentityNumber(identityNumber);
        resident.setPhone("0987654321");
        resident.setRelationshipToHead("Thanh vien");
        resident.setResidenceType(ResidenceType.PERMANENT);
        resident.setStatus(status);
        resident.setDeleted(false);
        return residentRepository.saveAndFlush(resident);
    }

    public void cleanupAll() {
        tx.executeWithoutResult(status -> {
            List<User> testUsers = userRepository.findAll().stream()
                    .filter(u -> u.getUsername() != null && u.getUsername().startsWith(USER_PREFIX))
                    .toList();
            Set<Long> testUserIds = testUsers.stream().map(User::getId).collect(Collectors.toSet());

            List<Apartment> testApartments = apartmentRepository.findAll().stream()
                    .filter(a -> a.getCode() != null && a.getCode().startsWith(CODE_PREFIX))
                    .toList();
            Set<Long> testApartmentIds = testApartments.stream().map(Apartment::getId).collect(Collectors.toSet());

            List<Household> testHouseholds = householdRepository.findAll().stream()
                    .filter(h -> (h.getCode() != null && h.getCode().startsWith(CODE_PREFIX))
                            || testApartmentIds.contains(h.getApartment().getId()))
                    .toList();
            Set<Long> testHouseholdIds = testHouseholds.stream().map(Household::getId).collect(Collectors.toSet());

            List<Resident> testResidents = residentRepository.findAll().stream()
                    .filter(r -> (r.getFullName() != null && r.getFullName().startsWith(CODE_PREFIX))
                            || testHouseholdIds.contains(r.getHousehold().getId()))
                    .toList();
            Set<Long> testResidentIds = testResidents.stream().map(Resident::getId).collect(Collectors.toSet());

            deleteTestAuditLogs(testUserIds, testApartmentIds, testHouseholdIds);
            deleteTestResidencyChanges(testUserIds, testHouseholdIds, testResidentIds);

            if (!testHouseholds.isEmpty()) {
                for (Household h : testHouseholds) {
                    h.setHeadResident(null);
                }
                householdRepository.saveAllAndFlush(testHouseholds);
            }
            if (!testUsers.isEmpty()) {
                userRepository.deleteAll(testUsers);
                userRepository.flush();
            }
            if (!testResidents.isEmpty()) {
                residentRepository.deleteAll(testResidents);
                residentRepository.flush();
            }
            if (!testHouseholds.isEmpty()) {
                householdRepository.deleteAll(testHouseholds);
                householdRepository.flush();
            }
            if (!testApartments.isEmpty()) {
                apartmentRepository.deleteAll(testApartments);
                apartmentRepository.flush();
            }
        });
    }

    private void deleteTestAuditLogs(Set<Long> userIds, Set<Long> apartmentIds, Set<Long> householdIds) {
        List<AuditLog> logs = auditLogRepository.findAll().stream()
                .filter(log -> (log.getActorUser() != null && userIds.contains(log.getActorUser().getId()))
                        || ("APARTMENT".equals(log.getEntityType()) && apartmentIds.contains(log.getEntityId()))
                        || ("HOUSEHOLD".equals(log.getEntityType()) && householdIds.contains(log.getEntityId())))
                .toList();
        if (!logs.isEmpty()) {
            auditLogRepository.deleteAll(logs);
            auditLogRepository.flush();
        }
    }

    private void deleteTestResidencyChanges(Set<Long> userIds, Set<Long> householdIds, Set<Long> residentIds) {
        Set<Long> hIds = new HashSet<>(householdIds);
        List<ResidencyChange> changes = residencyChangeRepository.findAll().stream()
                .filter(c -> residentIds.contains(c.getResident().getId())
                        || (c.getFromHousehold() != null && hIds.contains(c.getFromHousehold().getId()))
                        || (c.getToHousehold() != null && hIds.contains(c.getToHousehold().getId()))
                        || (c.getRecordedBy() != null && userIds.contains(c.getRecordedBy().getId())))
                .toList();
        if (!changes.isEmpty()) {
            residencyChangeRepository.deleteAll(changes);
            residencyChangeRepository.flush();
        }
    }

    public static MockHttpServletRequestBuilder bearer(MockHttpServletRequestBuilder builder, String token) {
        return builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    public static MockHttpServletRequestBuilder jsonBearer(
            MockHttpServletRequestBuilder builder, String token, String json) {
        return bearer(builder, token).contentType(MediaType.APPLICATION_JSON).content(json);
    }

    public static Map<String, Object> createHouseholdPayload(
            Long apartmentId, String code, String startDate, String identityNumber, String relationshipToHead) {
        Map<String, Object> head = new LinkedHashMap<>();
        head.put("fullName", CODE_PREFIX + "Head " + code);
        head.put("dateOfBirth", "1988-05-12");
        head.put("gender", "MALE");
        if (identityNumber != null) {
            head.put("identityNumber", identityNumber);
        }
        head.put("phone", "0912345678");
        if (relationshipToHead != null) {
            head.put("relationshipToHead", relationshipToHead);
        }
        head.put("residenceType", "PERMANENT");
        return Map.of("apartmentId", apartmentId, "code", code, "startDate", startDate, "headResident", head);
    }

    public static RequestPostProcessor remoteIp(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }
}
