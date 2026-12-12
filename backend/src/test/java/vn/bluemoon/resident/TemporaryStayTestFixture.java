package vn.bluemoon.resident;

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
import vn.bluemoon.resident.entity.TemporaryAbsence;
import vn.bluemoon.resident.entity.TemporaryResidence;
import vn.bluemoon.resident.repository.ResidencyChangeRepository;
import vn.bluemoon.resident.repository.ResidentRepository;
import vn.bluemoon.resident.repository.TemporaryAbsenceRepository;
import vn.bluemoon.resident.repository.TemporaryResidenceRepository;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.repository.UserRepository;

/**
 * Isolated fixture builder and FK-safe cleanup helper for {@code B2-02} integration tests.
 */
final class TemporaryStayTestFixture {

    static final String USER_PREFIX = "TST-b202-";
    static final String CODE_PREFIX = "TST-B202-";
    static final String IDENTITY_PREFIX = "TSTID202-";
    static final String RAW_PASSWORD = "Secret123!";

    private final TransactionTemplate tx;
    private final UserRepository userRepository;
    private final AuditLogRepository auditLogRepository;
    private final FloorRepository floorRepository;
    private final ApartmentRepository apartmentRepository;
    private final HouseholdRepository householdRepository;
    private final ResidentRepository residentRepository;
    private final ResidencyChangeRepository residencyChangeRepository;
    private final TemporaryResidenceRepository temporaryResidenceRepository;
    private final TemporaryAbsenceRepository temporaryAbsenceRepository;
    private final PasswordEncoder passwordEncoder;

    TemporaryStayTestFixture(
            PlatformTransactionManager txManager,
            UserRepository userRepository,
            AuditLogRepository auditLogRepository,
            FloorRepository floorRepository,
            ApartmentRepository apartmentRepository,
            HouseholdRepository householdRepository,
            ResidentRepository residentRepository,
            ResidencyChangeRepository residencyChangeRepository,
            TemporaryResidenceRepository temporaryResidenceRepository,
            TemporaryAbsenceRepository temporaryAbsenceRepository,
            PasswordEncoder passwordEncoder) {
        this.tx = new TransactionTemplate(txManager);
        this.userRepository = userRepository;
        this.auditLogRepository = auditLogRepository;
        this.floorRepository = floorRepository;
        this.apartmentRepository = apartmentRepository;
        this.householdRepository = householdRepository;
        this.residentRepository = residentRepository;
        this.residencyChangeRepository = residencyChangeRepository;
        this.temporaryResidenceRepository = temporaryResidenceRepository;
        this.temporaryAbsenceRepository = temporaryAbsenceRepository;
        this.passwordEncoder = passwordEncoder;
    }

    User createUser(String suffix, UserRole role, UserStatus status) {
        String username = USER_PREFIX + suffix;
        User user = new User();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(RAW_PASSWORD));
        user.setFullName("B202 Test " + suffix);
        user.setEmail(username.toLowerCase() + "@example.com");
        user.setPhone("0912345678");
        user.setRole(role);
        user.setStatus(status);
        user.setTokenVersion(0);
        return userRepository.saveAndFlush(user);
    }

    Household createHousehold(
            int floorNumber, String suffix, HouseholdStatus status, LocalDate startDate, LocalDate endDate) {
        Floor floor = floorRepository.findByNumber(floorNumber).orElseThrow();
        Apartment apartment = new Apartment();
        apartment.setFloor(floor);
        apartment.setCode(CODE_PREFIX + suffix);
        apartment.setArea(new BigDecimal("75.00"));
        apartment.setType(ApartmentType.STANDARD);
        apartment.setStatus(status == HouseholdStatus.ACTIVE ? ApartmentStatus.OCCUPIED : ApartmentStatus.VACANT);
        apartment.setDeleted(false);
        apartment = apartmentRepository.saveAndFlush(apartment);

        Household household = new Household();
        household.setApartment(apartment);
        household.setCode(CODE_PREFIX + "H-" + suffix);
        household.setStatus(status);
        household.setStartDate(startDate);
        household.setEndDate(endDate);
        household.setDeleted(false);
        return householdRepository.saveAndFlush(household);
    }

    Resident createResident(
            Household household, String nameSuffix, LocalDate dob, String identityNumber,
            String relationshipToHead, ResidenceType residenceType, ResidentStatus status) {
        Resident resident = new Resident();
        resident.setHousehold(household);
        resident.setFullName(CODE_PREFIX + nameSuffix);
        resident.setDateOfBirth(dob);
        resident.setGender(Gender.MALE);
        resident.setIdentityNumber(identityNumber);
        resident.setPhone("0901112233");
        resident.setRelationshipToHead(relationshipToHead);
        resident.setResidenceType(residenceType);
        resident.setStatus(status);
        resident.setDeleted(false);
        return residentRepository.saveAndFlush(resident);
    }

    void setHead(Household household, Resident head) {
        household.setHeadResident(head);
        householdRepository.saveAndFlush(household);
    }

    void softDeleteResidentDirect(Long residentId) {
        tx.executeWithoutResult(status -> {
            Resident resident = residentRepository.findById(residentId).orElseThrow();
            resident.setDeleted(true);
            residentRepository.saveAndFlush(resident);
        });
    }

    void cleanupAll() {
        tx.executeWithoutResult(status -> {
            List<User> testUsers = userRepository.findAll().stream()
                    .filter(u -> u.getUsername() != null && u.getUsername().startsWith(USER_PREFIX)).toList();
            Set<Long> userIds = testUsers.stream().map(User::getId).collect(Collectors.toSet());

            List<Apartment> testApartments = apartmentRepository.findAll().stream()
                    .filter(a -> a.getCode() != null && a.getCode().startsWith(CODE_PREFIX)).toList();
            Set<Long> aptIds = testApartments.stream().map(Apartment::getId).collect(Collectors.toSet());

            List<Household> testHouseholds = householdRepository.findAll().stream()
                    .filter(h -> (h.getCode() != null && h.getCode().startsWith(CODE_PREFIX))
                            || aptIds.contains(h.getApartment().getId())).toList();
            Set<Long> hhIds = new HashSet<>(testHouseholds.stream().map(Household::getId).toList());

            List<Resident> testResidents = residentRepository.findAll().stream()
                    .filter(r -> (r.getFullName() != null && r.getFullName().startsWith(CODE_PREFIX))
                            || (r.getIdentityNumber() != null && r.getIdentityNumber().startsWith(IDENTITY_PREFIX))
                            || hhIds.contains(r.getHousehold().getId())).toList();
            Set<Long> residentIds = testResidents.stream().map(Resident::getId).collect(Collectors.toSet());

            List<TemporaryAbsence> testAbsences = temporaryAbsenceRepository.findAll().stream()
                    .filter(ta -> residentIds.contains(ta.getResident().getId())).toList();
            Set<Long> taIds = testAbsences.stream().map(TemporaryAbsence::getId).collect(Collectors.toSet());

            List<TemporaryResidence> testResidences = temporaryResidenceRepository.findAll().stream()
                    .filter(tr -> residentIds.contains(tr.getResident().getId())
                            || hhIds.contains(tr.getHousehold().getId())).toList();
            Set<Long> trIds = testResidences.stream().map(TemporaryResidence::getId).collect(Collectors.toSet());

            List<ResidencyChange> testChanges = residencyChangeRepository.findAll().stream()
                    .filter(c -> residentIds.contains(c.getResident().getId())
                            || (c.getFromHousehold() != null && hhIds.contains(c.getFromHousehold().getId()))
                            || (c.getToHousehold() != null && hhIds.contains(c.getToHousehold().getId()))
                            || (c.getRecordedBy() != null && userIds.contains(c.getRecordedBy().getId()))).toList();

            List<AuditLog> testLogs = auditLogRepository.findAll().stream()
                    .filter(log -> (log.getActorUser() != null && userIds.contains(log.getActorUser().getId()))
                            || ("TEMPORARY_RESIDENCE".equals(log.getEntityType()) && trIds.contains(log.getEntityId()))
                            || ("TEMPORARY_ABSENCE".equals(log.getEntityType()) && taIds.contains(log.getEntityId())))
                    .toList();

            if (!testLogs.isEmpty()) { auditLogRepository.deleteAll(testLogs); auditLogRepository.flush(); }
            if (!testAbsences.isEmpty()) { temporaryAbsenceRepository.deleteAll(testAbsences); temporaryAbsenceRepository.flush(); }
            if (!testResidences.isEmpty()) { temporaryResidenceRepository.deleteAll(testResidences); temporaryResidenceRepository.flush(); }
            if (!testChanges.isEmpty()) { residencyChangeRepository.deleteAll(testChanges); residencyChangeRepository.flush(); }
            if (!testHouseholds.isEmpty()) {
                testHouseholds.forEach(h -> h.setHeadResident(null));
                householdRepository.saveAllAndFlush(testHouseholds);
            }
            if (!testResidents.isEmpty()) { residentRepository.deleteAll(testResidents); residentRepository.flush(); }
            if (!testHouseholds.isEmpty()) { householdRepository.deleteAll(testHouseholds); householdRepository.flush(); }
            if (!testApartments.isEmpty()) { apartmentRepository.deleteAll(testApartments); apartmentRepository.flush(); }
            if (!testUsers.isEmpty()) { userRepository.deleteAll(testUsers); userRepository.flush(); }
        });
    }

    static Map<String, Object> residencePayload(
            Long residentId, Long householdId, String fullName, String dob, String gender,
            String identityNumber, String relationshipToHead, String fromDate, String toDate,
            String permanentAddress, String reason) {
        Map<String, Object> map = new LinkedHashMap<>();
        if (residentId != null) map.put("residentId", residentId);
        map.put("householdId", householdId);
        if (fullName != null) map.put("fullName", fullName);
        if (dob != null) map.put("dateOfBirth", dob);
        if (gender != null) map.put("gender", gender);
        if (identityNumber != null) map.put("identityNumber", identityNumber);
        if (relationshipToHead != null) map.put("relationshipToHead", relationshipToHead);
        map.put("fromDate", fromDate);
        map.put("toDate", toDate);
        map.put("permanentAddress", permanentAddress);
        map.put("reason", reason);
        return map;
    }

    static Map<String, Object> absencePayload(
            Long residentId, String fromDate, String toDate, String destination, String reason) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("residentId", residentId);
        map.put("fromDate", fromDate);
        map.put("toDate", toDate);
        map.put("destination", destination);
        map.put("reason", reason);
        return map;
    }

    static MockHttpServletRequestBuilder bearer(MockHttpServletRequestBuilder builder, String token) {
        return builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    static MockHttpServletRequestBuilder jsonBearer(
            MockHttpServletRequestBuilder builder, String token, String json) {
        return bearer(builder, token).contentType(MediaType.APPLICATION_JSON).content(json);
    }

    static RequestPostProcessor remoteIp(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }
}
