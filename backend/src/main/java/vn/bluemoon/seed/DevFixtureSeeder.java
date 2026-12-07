package vn.bluemoon.seed;

import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.repository.ApartmentRepository;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;
import vn.bluemoon.household.repository.HouseholdRepository;
import vn.bluemoon.resident.entity.ResidenceType;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.resident.entity.ResidentStatus;
import vn.bluemoon.resident.repository.ResidentRepository;
import vn.bluemoon.seed.DevFixtureProperties.HouseholdFixture;
import vn.bluemoon.seed.DevFixtureProperties.ResidentFixture;
import vn.bluemoon.seed.DevFixtureProperties.UserFixture;
import vn.bluemoon.seed.DevFixtureProperties.VehicleFixture;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.repository.UserRepository;
import vn.bluemoon.vehicle.entity.Vehicle;
import vn.bluemoon.vehicle.entity.VehicleStatus;
import vn.bluemoon.vehicle.repository.VehicleRepository;

/**
 * Idempotently seeds fake development fixtures (households, residents, vehicles, sample USERs).
 * Restricted to {@code dev}, {@code test}, and {@code test-local} profiles; never loaded in {@code prod}.
 */
@Component
@Profile({"dev", "test", "test-local"})
public class DevFixtureSeeder {

    static final String DEV_FIXTURE_PASSWORD_ENV = "DEV_FIXTURE_USER_PASSWORD";
    static final String DEFAULT_DEV_FIXTURE_PASSWORD = "DevFixtureUser#2026";
    private static final int MIN_PASSWORD_LENGTH = 8;

    private final DevFixtureProperties properties;
    private final ApartmentRepository apartmentRepository;
    private final HouseholdRepository householdRepository;
    private final ResidentRepository residentRepository;
    private final VehicleRepository vehicleRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final Environment environment;

    public DevFixtureSeeder(
            DevFixtureProperties properties,
            ApartmentRepository apartmentRepository,
            HouseholdRepository householdRepository,
            ResidentRepository residentRepository,
            VehicleRepository vehicleRepository,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            Environment environment) {
        this.properties = properties;
        this.apartmentRepository = apartmentRepository;
        this.householdRepository = householdRepository;
        this.residentRepository = residentRepository;
        this.vehicleRepository = vehicleRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.environment = environment;
    }

    @Transactional
    public void seedDevFixtures() {
        boolean firstFixtureRun = properties.getHouseholds().stream()
                .noneMatch(h -> householdRepository.existsByCode(h.getCode().trim()));

        if (firstFixtureRun) {
            seedNotHandedOverApartments();
        }

        for (HouseholdFixture hFixture : properties.getHouseholds()) {
            seedHouseholdGraph(hFixture);
        }

        seedSampleUsers();
    }

    private void seedNotHandedOverApartments() {
        for (String rawCode : properties.getNotHandedOverApartments()) {
            apartmentRepository.findByCodeAndDeletedFalse(rawCode.trim()).ifPresent(apartment -> {
                if (apartment.getStatus() == ApartmentStatus.VACANT) {
                    apartment.setStatus(ApartmentStatus.NOT_HANDED_OVER);
                    apartmentRepository.save(apartment);
                }
            });
        }
    }

    private void seedHouseholdGraph(HouseholdFixture hFixture) {
        String code = hFixture.getCode().trim();
        boolean householdExisted = householdRepository.existsByCode(code);

        Household household;
        if (!householdExisted) {
            Optional<Apartment> aptOpt = apartmentRepository
                    .findByCodeAndDeletedFalse(hFixture.getApartmentCode().trim());
            if (aptOpt.isEmpty()) {
                return;
            }
            Apartment apartment = aptOpt.get();
            if (householdRepository.findByApartmentIdAndStatusAndDeletedFalse(
                    apartment.getId(), HouseholdStatus.ACTIVE).isPresent()) {
                return;
            }

            Household created = new Household();
            created.setApartment(apartment);
            created.setHeadResident(null);
            created.setCode(code);
            created.setStatus(HouseholdStatus.ACTIVE);
            created.setStartDate(hFixture.getStartDate());
            created.setEndDate(null);
            created.setDeleted(false);
            household = householdRepository.save(created);

            if (apartment.getStatus() == ApartmentStatus.VACANT) {
                apartment.setStatus(ApartmentStatus.OCCUPIED);
                apartmentRepository.save(apartment);
            }
        } else {
            Optional<Household> existingActive = householdRepository.findByCodeAndDeletedFalse(code);
            if (existingActive.isEmpty()) {
                return;
            }
            household = existingActive.get();
        }

        Resident newlyCreatedHead = seedResidents(household, hFixture);
        if (!householdExisted && newlyCreatedHead != null) {
            household.setHeadResident(newlyCreatedHead);
            householdRepository.save(household);
        }

        seedVehicles(household, hFixture);
    }

    private Resident seedResidents(Household household, HouseholdFixture hFixture) {
        Resident headCandidate = null;
        for (ResidentFixture rFixture : hFixture.getResidents()) {
            String idNumber = rFixture.getIdentityNumber().trim();
            if (!residentRepository.existsByIdentityNumber(idNumber)) {
                Resident resident = new Resident();
                resident.setHousehold(household);
                resident.setFullName(rFixture.getFullName().trim());
                resident.setDateOfBirth(rFixture.getDateOfBirth());
                resident.setGender(rFixture.getGender());
                resident.setIdentityNumber(idNumber);
                resident.setPhone(rFixture.getPhone() != null ? rFixture.getPhone().trim() : null);
                resident.setRelationshipToHead(rFixture.getRelationshipToHead().trim());
                resident.setResidenceType(ResidenceType.PERMANENT);
                resident.setStatus(ResidentStatus.ACTIVE);
                resident.setDeleted(false);
                Resident saved = residentRepository.save(resident);
                if (rFixture.isHead()) {
                    headCandidate = saved;
                }
            } else if (rFixture.isHead()) {
                headCandidate = residentRepository.findByIdentityNumberAndDeletedFalse(idNumber).orElse(null);
            }
        }
        return headCandidate;
    }

    private void seedVehicles(Household household, HouseholdFixture hFixture) {
        if (hFixture.getVehicles() == null) {
            return;
        }
        for (VehicleFixture vFixture : hFixture.getVehicles()) {
            String plate = vFixture.getPlate().trim();
            if (!vehicleRepository.existsByPlate(plate)) {
                Vehicle vehicle = new Vehicle();
                vehicle.setHousehold(household);
                vehicle.setPlate(plate);
                vehicle.setType(vFixture.getType());
                vehicle.setRegisteredFrom(vFixture.getRegisteredFrom());
                vehicle.setRegisteredTo(null);
                vehicle.setStatus(VehicleStatus.ACTIVE);
                vehicle.setDeleted(false);
                vehicleRepository.save(vehicle);
            }
        }
    }

    private void seedSampleUsers() {
        String cachedPasswordHash = null;
        for (UserFixture uFixture : properties.getUsers()) {
            String username = uFixture.getUsername().trim();
            String email = uFixture.getEmail().trim();
            if (userRepository.existsByUsername(username) || userRepository.existsByEmail(email)) {
                continue;
            }

            Resident linkedResident = null;
            if (uFixture.getResidentIdentityNumber() != null
                    && !uFixture.getResidentIdentityNumber().isBlank()) {
                linkedResident = residentRepository
                        .findByIdentityNumberAndDeletedFalse(uFixture.getResidentIdentityNumber().trim())
                        .orElse(null);
                if (linkedResident == null || userRepository.existsByResidentId(linkedResident.getId())) {
                    continue;
                }
            }

            if (cachedPasswordHash == null) {
                cachedPasswordHash = passwordEncoder.encode(resolveDevFixtureRawPassword());
            }

            User user = new User();
            user.setUsername(username);
            user.setPasswordHash(cachedPasswordHash);
            user.setFullName(uFixture.getFullName().trim());
            user.setEmail(email);
            user.setPhone(uFixture.getPhone().trim());
            user.setRole(UserRole.USER);
            user.setStatus(uFixture.getStatus());
            user.setTokenVersion(0);
            user.setResident(linkedResident);
            userRepository.save(user);
        }
    }

    private String resolveDevFixtureRawPassword() {
        String configured = environment.getProperty(DEV_FIXTURE_PASSWORD_ENV);
        if (configured == null || configured.isBlank()) {
            return DEFAULT_DEV_FIXTURE_PASSWORD;
        }
        if (configured.contains("${") || configured.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException(
                    DEV_FIXTURE_PASSWORD_ENV + " must be resolved and at least 8 characters long");
        }
        return configured;
    }
}
