package vn.bluemoon.common.exception;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.apartment.entity.Floor;
import vn.bluemoon.apartment.entity.FloorType;
import vn.bluemoon.apartment.repository.ApartmentRepository;
import vn.bluemoon.apartment.repository.FloorRepository;

/**
 * Test-only transactional persistence helper used to trigger real MySQL UNIQUE/CHECK errors.
 */
@Service
class TestExceptionPersistenceHelper {

    private final FloorRepository floorRepository;
    private final ApartmentRepository apartmentRepository;

    TestExceptionPersistenceHelper(
            FloorRepository floorRepository, ApartmentRepository apartmentRepository) {
        this.floorRepository = floorRepository;
        this.apartmentRepository = apartmentRepository;
    }

    @Transactional
    public Optional<Long> ensureFloorExists(int floorNumber, FloorType type) {
        Optional<Floor> existing = floorRepository.findByNumber(floorNumber);
        if (existing.isPresent()) {
            return Optional.empty();
        }
        Floor floor = new Floor();
        floor.setNumber(floorNumber);
        floor.setType(type);
        Floor saved = floorRepository.saveAndFlush(floor);
        return Optional.of(saved.getId());
    }

    @Transactional
    public void createApartmentInNewTransaction(int floorNumber, String code, BigDecimal area) {
        Floor floor = floorRepository.findByNumber(floorNumber)
                .orElseThrow(() -> new IllegalStateException("Test floor not prepared: " + floorNumber));
        Apartment apartment = new Apartment();
        apartment.setFloor(floor);
        apartment.setCode(code);
        apartment.setArea(area);
        apartment.setType(ApartmentType.KIOT);
        apartment.setStatus(ApartmentStatus.VACANT);
        apartment.setDeleted(false);
        apartmentRepository.saveAndFlush(apartment);
    }

    @Transactional
    public void cleanupTestData(String codePrefix, Long createdFloorId) {
        List<Apartment> testApartments = apartmentRepository.findAll().stream()
                .filter(apartment -> apartment.getCode() != null && apartment.getCode().startsWith(codePrefix))
                .toList();
        if (!testApartments.isEmpty()) {
            apartmentRepository.deleteAll(testApartments);
            apartmentRepository.flush();
        }
        if (createdFloorId != null) {
            floorRepository.findById(createdFloorId).ifPresent(floor -> {
                floorRepository.delete(floor);
                floorRepository.flush();
            });
        }
    }
}
