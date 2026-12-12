package vn.bluemoon;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.apartment.dto.ApartmentSummary;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.apartment.entity.Floor;
import vn.bluemoon.apartment.repository.ApartmentRepository;
import vn.bluemoon.apartment.repository.FloorRepository;
import vn.bluemoon.apartment.service.ApartmentQueryService;
import vn.bluemoon.household.dto.HouseholdSummary;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;
import vn.bluemoon.household.repository.HouseholdRepository;
import vn.bluemoon.household.service.HouseholdQueryService;
import vn.bluemoon.resident.entity.Gender;
import vn.bluemoon.resident.entity.ResidenceType;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.resident.entity.ResidentStatus;
import vn.bluemoon.resident.repository.ResidentRepository;
import vn.bluemoon.support.AbstractIntegrationTest;
import vn.bluemoon.vehicle.dto.VehicleSummary;
import vn.bluemoon.vehicle.entity.Vehicle;
import vn.bluemoon.vehicle.entity.VehicleStatus;
import vn.bluemoon.vehicle.entity.VehicleType;
import vn.bluemoon.vehicle.repository.VehicleRepository;
import vn.bluemoon.vehicle.service.VehicleQueryService;

@Transactional
class QueryServicesIT extends AbstractIntegrationTest {

    private static final LocalDate CUTOFF = LocalDate.of(2026, 12, 1);

    @Autowired private EntityManager entityManager;
    @Autowired private FloorRepository floorRepository;
    @Autowired private ApartmentRepository apartmentRepository;
    @Autowired private HouseholdRepository householdRepository;
    @Autowired private ResidentRepository residentRepository;
    @Autowired private VehicleRepository vehicleRepository;
    @Autowired private ApartmentQueryService apartmentQueryService;
    @Autowired private HouseholdQueryService householdQueryService;
    @Autowired private VehicleQueryService vehicleQueryService;

    @Test
    void apartmentQueryService_returnsDtoAndExcludesDeletedAndNotHandedOver() {
        Floor floor = floorRepository.findByNumber(6).orElseThrow();
        Apartment occupied = saveApartment(floor, "TST-QS-A1", "65.00", ApartmentStatus.OCCUPIED, false);
        Apartment notHandedOver = saveApartment(floor, "TST-QS-A2", "75.00", ApartmentStatus.NOT_HANDED_OVER, false);
        Apartment deleted = saveApartment(floor, "TST-QS-A3", "90.00", ApartmentStatus.VACANT, true);
        flushAndClear();

        ApartmentSummary byId = apartmentQueryService.findById(occupied.getId()).orElseThrow();
        assertThat(byId.id()).isEqualTo(occupied.getId());
        assertThat(byId.code()).isEqualTo("TST-QS-A1");
        assertThat(byId.area()).isEqualByComparingTo("65.00");
        assertThat(byId.type()).isEqualTo(ApartmentType.STANDARD);
        assertThat(byId.status()).isEqualTo(ApartmentStatus.OCCUPIED);

        assertThat(apartmentQueryService.findByCode(" TST-QS-A1 ")).contains(byId);
        assertThat(apartmentQueryService.findById(deleted.getId())).isEmpty();
        assertThat(apartmentQueryService.findById(null)).isEmpty();
        assertThat(apartmentQueryService.findByCode("   ")).isEmpty();

        assertThat(apartmentQueryService.findAllActive())
                .extracting(ApartmentSummary::code)
                .contains("TST-QS-A1", "TST-QS-A2")
                .doesNotContain("TST-QS-A3");

        assertThat(apartmentQueryService.findAllBillable())
                .extracting(ApartmentSummary::code)
                .contains("TST-QS-A1")
                .doesNotContain("TST-QS-A2", "TST-QS-A3");
    }

    @Test
    void householdQueryService_enforcesCutoffBoundariesAndApartmentFilters() {
        Floor floor = floorRepository.findByNumber(7).orElseThrow();
        Apartment aStartOnD = saveApartment(floor, "TST-QS-H1", "65.00", ApartmentStatus.OCCUPIED, false);
        Apartment aStartBeforeD = saveApartment(floor, "TST-QS-H2", "65.00", ApartmentStatus.OCCUPIED, false);
        Apartment aStartAfterD = saveApartment(floor, "TST-QS-H3", "65.00", ApartmentStatus.VACANT, false);
        Apartment aEndOnD = saveApartment(floor, "TST-QS-H4", "75.00", ApartmentStatus.VACANT, false);
        Apartment aEndBeforeD = saveApartment(floor, "TST-QS-H5", "75.00", ApartmentStatus.VACANT, false);
        Apartment aEndAfterD = saveApartment(floor, "TST-QS-H6", "75.00", ApartmentStatus.VACANT, false);
        Apartment aNotHandedOver = saveApartment(floor, "TST-QS-H7", "90.00", ApartmentStatus.NOT_HANDED_OVER, false);
        Apartment aDeletedApt = saveApartment(floor, "TST-QS-H8", "90.00", ApartmentStatus.OCCUPIED, true);

        Household hStartOnD = saveHouseholdWithHead(
                aStartOnD, "TST-HO-H1", HouseholdStatus.ACTIVE, CUTOFF, null, false, "TST Chu Ho 1");
        Household hStartBeforeD = saveHouseholdWithHead(
                aStartBeforeD, "TST-HO-H2", HouseholdStatus.ACTIVE, CUTOFF.minusDays(1), null, false, "TST Chu Ho 2");
        Household hStartAfterD = saveHouseholdWithHead(
                aStartAfterD, "TST-HO-H3", HouseholdStatus.ACTIVE, CUTOFF.plusDays(1), null, false, "TST Chu Ho 3");
        Household hEndOnD = saveHouseholdWithHead(
                aEndOnD, "TST-HO-H4", HouseholdStatus.ENDED, CUTOFF.minusDays(10), CUTOFF, false, "TST Chu Ho 4");
        Household hEndBeforeD = saveHouseholdWithHead(
                aEndBeforeD, "TST-HO-H5", HouseholdStatus.ENDED, CUTOFF.minusDays(10), CUTOFF.minusDays(1), false, "TST Chu Ho 5");
        Household hEndAfterD = saveHouseholdWithHead(
                aEndAfterD, "TST-HO-H6", HouseholdStatus.ENDED, CUTOFF.minusDays(10), CUTOFF.plusDays(1), false, "TST Chu Ho 6");
        Household hNotHandedOver = saveHouseholdWithHead(
                aNotHandedOver, "TST-HO-H7", HouseholdStatus.ACTIVE, CUTOFF.minusDays(5), null, false, "TST Chu Ho 7");
        Household hDeletedApt = saveHouseholdWithHead(
                aDeletedApt, "TST-HO-H8", HouseholdStatus.ACTIVE, CUTOFF.minusDays(5), null, false, "TST Chu Ho 8");
        Household hDeletedRow = saveHouseholdWithHead(
                aStartAfterD, "TST-HO-H9", HouseholdStatus.ENDED, CUTOFF.minusDays(5), CUTOFF.plusDays(5), true, "TST Chu Ho 9");
        flushAndClear();

        Map<Long, HouseholdSummary> byId = householdQueryService.findEffectiveAtDate(CUTOFF).stream()
                .collect(Collectors.toMap(HouseholdSummary::id, Function.identity()));

        assertThat(byId.keySet())
                .contains(hStartOnD.getId(), hStartBeforeD.getId(), hEndOnD.getId(), hEndAfterD.getId())
                .doesNotContain(
                        hStartAfterD.getId(),
                        hEndBeforeD.getId(),
                        hNotHandedOver.getId(),
                        hDeletedApt.getId(),
                        hDeletedRow.getId());

        HouseholdSummary startOnDSummary = byId.get(hStartOnD.getId());
        assertThat(startOnDSummary.apartmentId()).isEqualTo(aStartOnD.getId());
        assertThat(startOnDSummary.apartmentCode()).isEqualTo("TST-QS-H1");
        assertThat(startOnDSummary.headResidentName()).isEqualTo("TST Chu Ho 1");

        assertThat(householdQueryService.findEffectiveByApartmentIdAtDate(aNotHandedOver.getId(), CUTOFF)).isEmpty();
        assertThat(householdQueryService.findEffectiveByApartmentIdAtDate(aDeletedApt.getId(), CUTOFF)).isEmpty();
        assertThat(householdQueryService.findEffectiveByApartmentIdAtDate(null, CUTOFF)).isEmpty();
        assertThat(householdQueryService.findById(hStartOnD.getId())).contains(startOnDSummary);
        assertThat(householdQueryService.findById(null)).isEmpty();
    }

    @Test
    void householdQueryService_selectsMaxStartDateThenMaxIdWhenHouseholdsOverlap() {
        Floor floor = floorRepository.findByNumber(8).orElseThrow();
        Apartment aptDiffStart = saveApartment(floor, "TST-QS-T1", "75.00", ApartmentStatus.OCCUPIED, false);
        Apartment aptSameStart = saveApartment(floor, "TST-QS-T2", "75.00", ApartmentStatus.OCCUPIED, false);

        Household olderStart = saveHouseholdWithHead(
                aptDiffStart, "TST-HO-T1A", HouseholdStatus.ENDED, CUTOFF.minusMonths(1), CUTOFF, false, "TST Old Head");
        Household newerStart = saveHouseholdWithHead(
                aptDiffStart, "TST-HO-T1B", HouseholdStatus.ACTIVE, CUTOFF, null, false, "TST New Head");

        Household smallerId = saveHouseholdWithHead(
                aptSameStart, "TST-HO-T2A", HouseholdStatus.ENDED, CUTOFF, CUTOFF, false, "TST First Head");
        Household largerId = saveHouseholdWithHead(
                aptSameStart, "TST-HO-T2B", HouseholdStatus.ACTIVE, CUTOFF, null, false, "TST Second Head");
        assertThat(largerId.getId()).isGreaterThan(smallerId.getId());
        flushAndClear();

        List<HouseholdSummary> effective = householdQueryService.findEffectiveAtDate(CUTOFF);
        assertThat(effective)
                .extracting(HouseholdSummary::id)
                .contains(newerStart.getId(), largerId.getId())
                .doesNotContain(olderStart.getId(), smallerId.getId());

        HouseholdSummary winnerDiff = householdQueryService
                .findEffectiveByApartmentIdAtDate(aptDiffStart.getId(), CUTOFF).orElseThrow();
        assertThat(winnerDiff.id()).isEqualTo(newerStart.getId());
        assertThat(winnerDiff.headResidentName()).isEqualTo("TST New Head");

        HouseholdSummary winnerSame = householdQueryService
                .findEffectiveByApartmentIdAtDate(aptSameStart.getId(), CUTOFF).orElseThrow();
        assertThat(winnerSame.id()).isEqualTo(largerId.getId());
        assertThat(winnerSame.headResidentName()).isEqualTo("TST Second Head");
    }

    @Test
    void vehicleQueryService_returnsCancelledEffectiveVehiclesAndHandlesEmptyOrNullInputs() {
        assertThat(vehicleQueryService.findEffectiveByHouseholdIdsAtDate(null, CUTOFF)).isEmpty();
        assertThat(vehicleQueryService.findEffectiveByHouseholdIdsAtDate(List.of(), CUTOFF)).isEmpty();
        assertThat(vehicleQueryService.findEffectiveByHouseholdIdsAtDate(Arrays.asList(null, null), CUTOFF)).isEmpty();
        assertThat(vehicleQueryService.findEffectiveByHouseholdIdAtDate(null, CUTOFF)).isEmpty();

        Floor floor = floorRepository.findByNumber(9).orElseThrow();
        Apartment apt1 = saveApartment(floor, "TST-QS-V1", "65.00", ApartmentStatus.OCCUPIED, false);
        Apartment apt2 = saveApartment(floor, "TST-QS-V2", "65.00", ApartmentStatus.OCCUPIED, false);
        Household h1 = saveHouseholdWithHead(apt1, "TST-HO-V1", HouseholdStatus.ACTIVE, CUTOFF.minusMonths(2), null, false, "TST V1");
        Household h2 = saveHouseholdWithHead(apt2, "TST-HO-V2", HouseholdStatus.ACTIVE, CUTOFF.minusMonths(2), null, false, "TST V2");

        Vehicle activeStartOnD = saveVehicle(h1, "TST-30A-101", VehicleType.CAR, CUTOFF, null, VehicleStatus.ACTIVE, false);
        Vehicle cancelledEndOnD = saveVehicle(h1, "TST-29B-102", VehicleType.MOTORBIKE, CUTOFF.minusDays(1), CUTOFF, VehicleStatus.CANCELLED, false);
        Vehicle cancelledEndAfterD = saveVehicle(h1, "TST-29B-103", VehicleType.MOTORBIKE, CUTOFF.minusDays(5), CUTOFF.plusDays(1), VehicleStatus.CANCELLED, false);
        Vehicle cancelledEndBeforeD = saveVehicle(h1, "TST-29B-104", VehicleType.MOTORBIKE, CUTOFF.minusDays(10), CUTOFF.minusDays(1), VehicleStatus.CANCELLED, false);
        Vehicle startAfterD = saveVehicle(h1, "TST-29B-105", VehicleType.MOTORBIKE, CUTOFF.plusDays(1), null, VehicleStatus.ACTIVE, false);
        Vehicle deletedVehicle = saveVehicle(h1, "TST-29B-106", VehicleType.MOTORBIKE, CUTOFF.minusDays(5), null, VehicleStatus.ACTIVE, true);
        Vehicle h2Vehicle = saveVehicle(h2, "TST-30A-201", VehicleType.CAR, CUTOFF.minusDays(1), null, VehicleStatus.ACTIVE, false);
        flushAndClear();

        List<VehicleSummary> batch = vehicleQueryService.findEffectiveByHouseholdIdsAtDate(
                Arrays.asList(h1.getId(), null, h1.getId(), h2.getId()), CUTOFF);

        assertThat(batch)
                .extracting(VehicleSummary::id)
                .containsExactly(
                        activeStartOnD.getId(),
                        cancelledEndOnD.getId(),
                        cancelledEndAfterD.getId(),
                        h2Vehicle.getId())
                .doesNotContain(cancelledEndBeforeD.getId(), startAfterD.getId(), deletedVehicle.getId());

        VehicleSummary cancelledDto = batch.get(1);
        assertThat(cancelledDto.householdId()).isEqualTo(h1.getId());
        assertThat(cancelledDto.plate()).isEqualTo("TST-29B-102");
        assertThat(cancelledDto.type()).isEqualTo(VehicleType.MOTORBIKE);

        assertThat(vehicleQueryService.findEffectiveByHouseholdIdAtDate(h2.getId(), CUTOFF))
                .extracting(VehicleSummary::plate)
                .containsExactly("TST-30A-201");
    }

    private Apartment saveApartment(Floor floor, String code, String area, ApartmentStatus status, boolean deleted) {
        Apartment apt = new Apartment();
        apt.setFloor(floor);
        apt.setCode(code);
        apt.setArea(new BigDecimal(area));
        apt.setType(ApartmentType.STANDARD);
        apt.setStatus(status);
        apt.setDeleted(deleted);
        return apartmentRepository.save(apt);
    }

    private Household saveHouseholdWithHead(
            Apartment apt, String code, HouseholdStatus status,
            LocalDate start, LocalDate end, boolean deleted, String headName) {
        Household h = new Household();
        h.setApartment(apt);
        h.setCode(code);
        h.setStatus(status);
        h.setStartDate(start);
        h.setEndDate(end);
        h.setDeleted(deleted);
        h = householdRepository.save(h);

        Resident head = new Resident();
        head.setHousehold(h);
        head.setFullName(headName);
        head.setDateOfBirth(LocalDate.of(1990, 1, 1));
        head.setGender(Gender.MALE);
        head.setRelationshipToHead("CHU_HO");
        head.setResidenceType(ResidenceType.PERMANENT);
        head.setStatus(ResidentStatus.ACTIVE);
        head.setDeleted(false);
        head = residentRepository.save(head);

        h.setHeadResident(head);
        return householdRepository.save(h);
    }

    private Vehicle saveVehicle(
            Household h, String plate, VehicleType type,
            LocalDate from, LocalDate to, VehicleStatus status, boolean deleted) {
        Vehicle v = new Vehicle();
        v.setHousehold(h);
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
