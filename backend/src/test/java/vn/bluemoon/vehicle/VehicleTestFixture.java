package vn.bluemoon.vehicle;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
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
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.repository.UserRepository;
import vn.bluemoon.vehicle.entity.Vehicle;
import vn.bluemoon.vehicle.entity.VehicleStatus;
import vn.bluemoon.vehicle.entity.VehicleType;
import vn.bluemoon.vehicle.repository.VehicleRepository;

/**
 * Isolated fixture builder and FK-safe cleanup helper for {@link VehicleManagementIT}.
 */
final class VehicleTestFixture {

    static final String USER_PREFIX = "TST-b203-";
    static final String CODE_PREFIX = "TST-B203-";
    static final String PLATE_PREFIX = "TST29-";
    static final String RAW_PASSWORD = "Secret123!";

    private final TransactionTemplate tx;
    private final UserRepository userRepository;
    private final AuditLogRepository auditLogRepository;
    private final FloorRepository floorRepository;
    private final ApartmentRepository apartmentRepository;
    private final HouseholdRepository householdRepository;
    private final VehicleRepository vehicleRepository;
    private final PasswordEncoder passwordEncoder;

    VehicleTestFixture(
            PlatformTransactionManager txManager,
            UserRepository userRepository,
            AuditLogRepository auditLogRepository,
            FloorRepository floorRepository,
            ApartmentRepository apartmentRepository,
            HouseholdRepository householdRepository,
            VehicleRepository vehicleRepository,
            PasswordEncoder passwordEncoder) {
        this.tx = new TransactionTemplate(txManager);
        this.userRepository = userRepository;
        this.auditLogRepository = auditLogRepository;
        this.floorRepository = floorRepository;
        this.apartmentRepository = apartmentRepository;
        this.householdRepository = householdRepository;
        this.vehicleRepository = vehicleRepository;
        this.passwordEncoder = passwordEncoder;
    }

    User createUser(String suffix, UserRole role, UserStatus status) {
        String username = USER_PREFIX + suffix;
        User user = new User();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(RAW_PASSWORD));
        user.setFullName("B203 Test " + suffix);
        user.setEmail(username.toLowerCase() + "@example.com");
        user.setPhone("0912345678");
        user.setRole(role);
        user.setStatus(status);
        user.setTokenVersion(0);
        return userRepository.saveAndFlush(user);
    }

    Household createHousehold(
            int floorNumber,
            String suffix,
            HouseholdStatus status,
            LocalDate startDate,
            LocalDate endDate) {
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

    Vehicle createVehicle(Household household, String plate, VehicleType type, LocalDate registeredFrom) {
        Vehicle vehicle = new Vehicle();
        vehicle.setHousehold(household);
        vehicle.setPlate(plate);
        vehicle.setType(type);
        vehicle.setRegisteredFrom(registeredFrom);
        vehicle.setRegisteredTo(null);
        vehicle.setStatus(VehicleStatus.ACTIVE);
        vehicle.setDeleted(false);
        return vehicleRepository.saveAndFlush(vehicle);
    }

    void cleanupAll() {
        tx.executeWithoutResult(status -> {
            List<User> testUsers = userRepository.findAll().stream()
                    .filter(u -> u.getUsername() != null && u.getUsername().startsWith(USER_PREFIX))
                    .toList();
            Set<Long> userIds = testUsers.stream().map(User::getId).collect(Collectors.toSet());

            List<Apartment> testApartments = apartmentRepository.findAll().stream()
                    .filter(a -> a.getCode() != null && a.getCode().startsWith(CODE_PREFIX))
                    .toList();
            Set<Long> aptIds = testApartments.stream().map(Apartment::getId).collect(Collectors.toSet());

            List<Household> testHouseholds = householdRepository.findAll().stream()
                    .filter(h -> (h.getCode() != null && h.getCode().startsWith(CODE_PREFIX))
                            || aptIds.contains(h.getApartment().getId()))
                    .toList();
            Set<Long> hhIds = testHouseholds.stream().map(Household::getId).collect(Collectors.toSet());

            List<Vehicle> testVehicles = vehicleRepository.findAll().stream()
                    .filter(v -> (v.getPlate() != null && v.getPlate().startsWith(PLATE_PREFIX))
                            || hhIds.contains(v.getHousehold().getId()))
                    .toList();
            Set<Long> vehicleIds = testVehicles.stream().map(Vehicle::getId).collect(Collectors.toSet());

            List<AuditLog> testLogs = auditLogRepository.findAll().stream()
                    .filter(log -> (log.getActorUser() != null && userIds.contains(log.getActorUser().getId()))
                            || ("VEHICLE".equals(log.getEntityType()) && vehicleIds.contains(log.getEntityId())))
                    .toList();
            if (!testLogs.isEmpty()) {
                auditLogRepository.deleteAll(testLogs);
                auditLogRepository.flush();
            }
            if (!testVehicles.isEmpty()) {
                vehicleRepository.deleteAll(testVehicles);
                vehicleRepository.flush();
            }
            if (!testHouseholds.isEmpty()) {
                householdRepository.deleteAll(testHouseholds);
                householdRepository.flush();
            }
            if (!testApartments.isEmpty()) {
                apartmentRepository.deleteAll(testApartments);
                apartmentRepository.flush();
            }
            if (!testUsers.isEmpty()) {
                userRepository.deleteAll(testUsers);
                userRepository.flush();
            }
        });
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
