package vn.bluemoon.seed;

import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.apartment.entity.Floor;
import vn.bluemoon.apartment.repository.ApartmentRepository;
import vn.bluemoon.apartment.repository.FloorRepository;
import vn.bluemoon.seed.BuildingSeedProperties.ApartmentItem;
import vn.bluemoon.seed.BuildingSeedProperties.FloorItem;

/**
 * Idempotently seeds the 30 floors and 150 apartments without overwriting or reviving deleted rows.
 */
@Component
public class FloorApartmentSeeder {

    private final BuildingSeedProperties properties;
    private final FloorRepository floorRepository;
    private final ApartmentRepository apartmentRepository;

    public FloorApartmentSeeder(
            BuildingSeedProperties properties,
            FloorRepository floorRepository,
            ApartmentRepository apartmentRepository) {
        this.properties = properties;
        this.floorRepository = floorRepository;
        this.apartmentRepository = apartmentRepository;
    }

    @Transactional
    public void seedFloorsAndApartments() {
        Map<Integer, Floor> floorsByNumber = new HashMap<>();

        for (FloorItem item : properties.getFloors()) {
            if (!floorRepository.existsByNumber(item.getNumber())) {
                Floor floor = new Floor();
                floor.setNumber(item.getNumber());
                floor.setType(item.getType());
                Floor saved = floorRepository.save(floor);
                floorsByNumber.put(saved.getNumber(), saved);
            }
        }

        for (ApartmentItem item : properties.getApartments()) {
            String code = item.getCode().trim();
            if (!apartmentRepository.existsByCode(code)) {
                Floor floor = floorsByNumber.computeIfAbsent(
                        item.getFloorNumber(),
                        num -> floorRepository.findByNumber(num)
                                .orElseThrow(() -> new IllegalStateException(
                                        "Floor not found while seeding apartment " + code + ": " + num)));

                Apartment apartment = new Apartment();
                apartment.setFloor(floor);
                apartment.setCode(code);
                apartment.setArea(item.getArea());
                apartment.setType(item.getType());
                apartment.setStatus(item.getStatus());
                apartment.setDeleted(false);
                apartmentRepository.save(apartment);
            }
        }
    }
}
