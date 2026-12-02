package vn.bluemoon;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.apartment.entity.Floor;
import vn.bluemoon.apartment.entity.FloorType;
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
import vn.bluemoon.resident.entity.ResidencyChangeType;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.resident.entity.ResidentStatus;
import vn.bluemoon.resident.entity.TemporaryAbsence;
import vn.bluemoon.resident.entity.TemporaryResidence;
import vn.bluemoon.resident.entity.TemporaryStayStatus;
import vn.bluemoon.resident.repository.ResidencyChangeRepository;
import vn.bluemoon.resident.repository.ResidentRepository;
import vn.bluemoon.resident.repository.TemporaryAbsenceRepository;
import vn.bluemoon.resident.repository.TemporaryResidenceRepository;
import vn.bluemoon.support.AbstractIntegrationTest;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.repository.UserRepository;
import vn.bluemoon.vehicle.entity.Vehicle;
import vn.bluemoon.vehicle.entity.VehicleStatus;
import vn.bluemoon.vehicle.entity.VehicleType;
import vn.bluemoon.vehicle.repository.VehicleRepository;

@Transactional
class GroupBSchemaAndRepositoryIT extends AbstractIntegrationTest {

    private static final LocalDate CUTOFF = LocalDate.of(2026, 12, 1);

    @Autowired private EntityManager entityManager;
    @Autowired private FloorRepository floorRepository;
    @Autowired private ApartmentRepository apartmentRepository;
    @Autowired private HouseholdRepository householdRepository;
    @Autowired private ResidentRepository residentRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private ResidencyChangeRepository residencyChangeRepository;
    @Autowired private TemporaryResidenceRepository temporaryResidenceRepository;
    @Autowired private TemporaryAbsenceRepository temporaryAbsenceRepository;
    @Autowired private VehicleRepository vehicleRepository;
    @Autowired private AuditLogRepository auditLogRepository;

    @Test
    void all10GroupBEntitiesPersistAndValidate_includingAuditLogJsonDetail() {
        Floor floor = getOrCreateFloor(6, FloorType.RESIDENTIAL);
        Apartment apt = saveApartment(floor, "TST-06-01", ApartmentType.STANDARD, ApartmentStatus.OCCUPIED, false);
        Household household = saveHousehold(apt, "TST-HO-01", HouseholdStatus.ACTIVE, CUTOFF.minusMonths(1), null, false);
        Resident resident = saveResident(household, "TST-Nguyen Van A", "TST-001001");
        household.setHeadResident(resident);
        householdRepository.save(household);

        User actor = saveUser("TST-admin", "TST-admin@bluemoon.local", UserRole.ADMIN, UserStatus.ACTIVE, resident);

        ResidencyChange change = new ResidencyChange();
        change.setResident(resident);
        change.setToHousehold(household);
        change.setRecordedBy(actor);
        change.setType(ResidencyChangeType.MOVE_IN);
        change.setEffectiveDate(CUTOFF.minusMonths(1));
        change.setReason("TST initial move in");
        residencyChangeRepository.save(change);

        TemporaryResidence tempRes = saveTemporaryResidence(resident, household, CUTOFF, CUTOFF.plusDays(10));
        TemporaryAbsence tempAbs = saveTemporaryAbsence(resident, CUTOFF, CUTOFF.plusDays(5));

        AuditLog withDetail = new AuditLog();
        withDetail.setActorUser(actor);
        withDetail.setAction("TST_CREATE_HOUSEHOLD");
        withDetail.setEntityType("HOUSEHOLD");
        withDetail.setEntityId(household.getId());
        withDetail.setDetail(Map.of("code", "TST-HO-01", "area", 75.5));
        auditLogRepository.save(withDetail);

        AuditLog systemLog = new AuditLog();
        systemLog.setAction("TST_SYSTEM_EVENT");
        systemLog.setEntityType("SYSTEM");
        auditLogRepository.save(systemLog);

        flushAndClear();

        AuditLog loaded = auditLogRepository.findById(withDetail.getId()).orElseThrow();
        assertThat(loaded.getCreatedAt()).isNotNull();
        assertThat(loaded.getUpdatedAt()).isNotNull();
        assertThat(loaded.getDetail()).containsEntry("code", "TST-HO-01");
        assertThat(auditLogRepository.findAllByEntityTypeAndEntityIdOrderByCreatedAtDescIdDesc(
                "HOUSEHOLD", household.getId(), PageRequest.of(0, 10)).getContent())
                .hasSize(1);
        assertThat(residencyChangeRepository.findAllByResidentIdOrderByEffectiveDateDescIdDesc(resident.getId()))
                .hasSize(1);
        assertThat(temporaryResidenceRepository.existsOverlappingActive(
                resident.getId(), CUTOFF.plusDays(2), CUTOFF.plusDays(4), null)).isTrue();
        assertThat(temporaryResidenceRepository.existsOverlappingActive(
                resident.getId(), CUTOFF.plusDays(2), CUTOFF.plusDays(4), tempRes.getId())).isFalse();
        assertThat(temporaryAbsenceRepository.existsOverlappingActive(
                resident.getId(), CUTOFF.plusDays(2), CUTOFF.plusDays(4), null)).isTrue();
        assertThat(temporaryAbsenceRepository.existsOverlappingActive(
                resident.getId(), CUTOFF.plusDays(2), CUTOFF.plusDays(4), tempAbs.getId())).isFalse();
    }

    @Test
    void existsBy_includesFloorsAndSoftDeletedApartments() {
        Floor floor = getOrCreateFloor(28, FloorType.RESIDENTIAL);
        saveApartment(floor, "TST-28-01", ApartmentType.STANDARD, ApartmentStatus.VACANT, true);

        flushAndClear();

        assertThat(floorRepository.existsByNumber(28)).isTrue();
        assertThat(apartmentRepository.existsByCode("TST-28-01")).isTrue();
        assertThat(apartmentRepository.findByCodeAndDeletedFalse("TST-28-01")).isEmpty();
    }

    @Test
    void householdEffectiveAtDate_checksCutoffBoundariesOrderingAndGeneratedColumn() {
        Floor floor = getOrCreateFloor(7, FloorType.RESIDENTIAL);
        Apartment aptOverlap = saveApartment(floor, "TST-07-01", ApartmentType.STANDARD, ApartmentStatus.OCCUPIED, false);
        Apartment aptExcluded = saveApartment(floor, "TST-07-02", ApartmentType.STANDARD, ApartmentStatus.VACANT, false);
        Apartment aptFuture = saveApartment(floor, "TST-07-03", ApartmentType.STANDARD, ApartmentStatus.VACANT, false);
        Apartment aptNotHandedOver = saveApartment(
                floor, "TST-07-04", ApartmentType.STANDARD, ApartmentStatus.NOT_HANDED_OVER, false);

        Household endedOnD = saveHousehold(
                aptOverlap, "TST-HO-END-D", HouseholdStatus.ENDED, CUTOFF.minusMonths(2), CUTOFF, false);
        Household startedOnD = saveHousehold(
                aptOverlap, "TST-HO-START-D", HouseholdStatus.ACTIVE, CUTOFF, null, false);

        saveHousehold(
                aptExcluded, "TST-HO-END-PREV", HouseholdStatus.ENDED, CUTOFF.minusMonths(2), CUTOFF.minusDays(1), false);
        saveHousehold(
                aptFuture, "TST-HO-FUTURE", HouseholdStatus.ACTIVE, CUTOFF.plusDays(1), null, false);
        saveHousehold(
                aptFuture, "TST-HO-DEL", HouseholdStatus.ENDED, CUTOFF.minusMonths(1), CUTOFF.plusDays(5), true);
        Household notHandedOverEffective = saveHousehold(
                aptNotHandedOver, "TST-HO-NHO", HouseholdStatus.ACTIVE, CUTOFF.minusDays(1), null, false);

        flushAndClear();

        Household reloadedEnded = householdRepository.findById(endedOnD.getId()).orElseThrow();
        Household reloadedActive = householdRepository.findById(startedOnD.getId()).orElseThrow();
        assertThat(reloadedEnded.getActiveApartmentId()).isNull();
        assertThat(reloadedActive.getActiveApartmentId()).isEqualTo(aptOverlap.getId());

        List<Household> effectiveForOverlap = householdRepository.findEffectiveByApartmentIdAtDate(
                aptOverlap.getId(), CUTOFF);
        assertThat(effectiveForOverlap)
                .extracting(Household::getCode)
                .containsExactly("TST-HO-START-D", "TST-HO-END-D");

        assertThat(householdRepository.findEffectiveByApartmentIdAtDate(aptExcluded.getId(), CUTOFF)).isEmpty();
        assertThat(householdRepository.findEffectiveByApartmentIdAtDate(aptFuture.getId(), CUTOFF)).isEmpty();

        List<Household> allEffective = householdRepository.findAllEffectiveAtDate(CUTOFF);
        assertThat(allEffective)
                .extracting(Household::getId)
                .contains(reloadedActive.getId(), reloadedEnded.getId(), notHandedOverEffective.getId())
                .doesNotHaveDuplicates();
    }

    @Test
    void vehicleEffectiveAtDate_checksBoundariesCancelledDeletedBatchAndGeneratedColumn() {
        Floor floor = getOrCreateFloor(8, FloorType.RESIDENTIAL);
        Apartment apt1 = saveApartment(floor, "TST-08-01", ApartmentType.STANDARD, ApartmentStatus.OCCUPIED, false);
        Apartment apt2 = saveApartment(floor, "TST-08-02", ApartmentType.STANDARD, ApartmentStatus.OCCUPIED, false);
        Household h1 = saveHousehold(apt1, "TST-HO-V1", HouseholdStatus.ACTIVE, CUTOFF.minusMonths(2), null, false);
        Household h2 = saveHousehold(apt2, "TST-HO-V2", HouseholdStatus.ACTIVE, CUTOFF.minusMonths(2), null, false);

        Vehicle vActiveOnD = saveVehicle(h1, "TST-30A-001", VehicleType.CAR, CUTOFF, null, VehicleStatus.ACTIVE, false);
        Vehicle vCancelledOnD = saveVehicle(
                h1, "TST-29B-002", VehicleType.MOTORBIKE, CUTOFF.minusMonths(1), CUTOFF, VehicleStatus.CANCELLED, false);
        saveVehicle(
                h1, "TST-29B-003", VehicleType.MOTORBIKE, CUTOFF.minusMonths(1), CUTOFF.minusDays(1), VehicleStatus.CANCELLED, false);
        saveVehicle(
                h1, "TST-29B-004", VehicleType.MOTORBIKE, CUTOFF.plusDays(1), null, VehicleStatus.ACTIVE, false);
        Vehicle vDeleted = saveVehicle(
                h1, "TST-29B-005", VehicleType.MOTORBIKE, CUTOFF.minusMonths(1), null, VehicleStatus.ACTIVE, true);
        Vehicle vOtherHousehold = saveVehicle(
                h2, "TST-30A-006", VehicleType.CAR, CUTOFF.minusDays(10), null, VehicleStatus.ACTIVE, false);

        flushAndClear();

        assertThat(vehicleRepository.findById(vActiveOnD.getId()).orElseThrow().getActivePlate())
                .isEqualTo("TST-30A-001");
        assertThat(vehicleRepository.findById(vCancelledOnD.getId()).orElseThrow().getActivePlate())
                .isNull();
        assertThat(vehicleRepository.findById(vDeleted.getId()).orElseThrow().getActivePlate())
                .isNull();

        List<Vehicle> effectiveH1 = vehicleRepository.findEffectiveByHouseholdIdAtDate(h1.getId(), CUTOFF);
        assertThat(effectiveH1)
                .extracting(Vehicle::getPlate)
                .containsExactly("TST-30A-001", "TST-29B-002");

        List<Vehicle> effectiveBatch = vehicleRepository.findEffectiveByHouseholdIdsAtDate(
                List.of(h1.getId(), h2.getId()), CUTOFF);
        assertThat(effectiveBatch)
                .extracting(Vehicle::getId)
                .containsExactly(vActiveOnD.getId(), vCancelledOnD.getId(), vOtherHousehold.getId());

        assertThat(apartmentRepository.findByIdForUpdate(apt1.getId())).isPresent();
        assertThat(householdRepository.findByIdForUpdate(h1.getId())).isPresent();
        assertThat(userRepository.findAllByRoleAndStatusForUpdateOrderByIdAsc(UserRole.ADMIN, UserStatus.ACTIVE))
                .isNotNull();
    }

    private Floor getOrCreateFloor(int number, FloorType type) {
        return floorRepository.findByNumber(number).orElseGet(() -> {
            Floor f = new Floor();
            f.setNumber(number);
            f.setType(type);
            return floorRepository.save(f);
        });
    }

    private Apartment saveApartment(
            Floor floor, String code, ApartmentType type, ApartmentStatus status, boolean deleted) {
        Apartment apt = new Apartment();
        apt.setFloor(floor);
        apt.setCode(code);
        apt.setArea(new BigDecimal("75.50"));
        apt.setType(type);
        apt.setStatus(status);
        apt.setDeleted(deleted);
        return apartmentRepository.save(apt);
    }

    private Household saveHousehold(
            Apartment apt, String code, HouseholdStatus status, LocalDate start, LocalDate end, boolean deleted) {
        Household h = new Household();
        h.setApartment(apt);
        h.setCode(code);
        h.setStatus(status);
        h.setStartDate(start);
        h.setEndDate(end);
        h.setDeleted(deleted);
        return householdRepository.save(h);
    }

    private Resident saveResident(Household household, String fullName, String identityNumber) {
        Resident r = new Resident();
        r.setHousehold(household);
        r.setFullName(fullName);
        r.setDateOfBirth(LocalDate.of(1995, 5, 20));
        r.setGender(Gender.MALE);
        r.setIdentityNumber(identityNumber);
        r.setPhone("0900000009");
        r.setRelationshipToHead("CHU_HO");
        r.setResidenceType(ResidenceType.PERMANENT);
        r.setStatus(ResidentStatus.ACTIVE);
        r.setDeleted(false);
        return residentRepository.save(r);
    }

    private User saveUser(
            String username, String email, UserRole role, UserStatus status, Resident resident) {
        User u = new User();
        u.setUsername(username);
        u.setPasswordHash("$2a$10$dummyhashfortestingonly000000000000000000000000000000");
        u.setFullName("TST User");
        u.setEmail(email);
        u.setPhone("0900000008");
        u.setRole(role);
        u.setStatus(status);
        u.setTokenVersion(0);
        u.setResident(resident);
        return userRepository.save(u);
    }

    private TemporaryResidence saveTemporaryResidence(
            Resident resident, Household household, LocalDate from, LocalDate to) {
        TemporaryResidence tr = new TemporaryResidence();
        tr.setResident(resident);
        tr.setHousehold(household);
        tr.setFromDate(from);
        tr.setToDate(to);
        tr.setPermanentAddress("TST Ha Noi");
        tr.setReason("TST Work");
        tr.setStatus(TemporaryStayStatus.ACTIVE);
        return temporaryResidenceRepository.save(tr);
    }

    private TemporaryAbsence saveTemporaryAbsence(Resident resident, LocalDate from, LocalDate to) {
        TemporaryAbsence ta = new TemporaryAbsence();
        ta.setResident(resident);
        ta.setFromDate(from);
        ta.setToDate(to);
        ta.setDestination("TST Da Nang");
        ta.setReason("TST Travel");
        ta.setStatus(TemporaryStayStatus.ACTIVE);
        return temporaryAbsenceRepository.save(ta);
    }

    private Vehicle saveVehicle(
            Household household,
            String plate,
            VehicleType type,
            LocalDate from,
            LocalDate to,
            VehicleStatus status,
            boolean deleted) {
        Vehicle v = new Vehicle();
        v.setHousehold(household);
        v.setPlate(plate);
        v.setType(type);
        v.setRegisteredFrom(from);
        v.setRegisteredTo(to);
        v.setStatus(status);
        v.setDeleted(deleted);
        return vehicleRepository.save(v);
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
