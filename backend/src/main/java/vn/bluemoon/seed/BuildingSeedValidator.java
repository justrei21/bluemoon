package vn.bluemoon.seed;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.apartment.entity.FloorType;
import vn.bluemoon.fee.entity.FeeTypeCode;
import vn.bluemoon.seed.BuildingSeedProperties.ApartmentItem;
import vn.bluemoon.seed.BuildingSeedProperties.FeeRateItem;
import vn.bluemoon.seed.BuildingSeedProperties.FeeTypeItem;
import vn.bluemoon.seed.BuildingSeedProperties.FloorItem;

/**
 * Validates all Phase 1 building and fee seed invariants prior to writing to the database.
 */
@Component
public class BuildingSeedValidator {

    private static final int EXPECTED_FLOOR_COUNT = 30;
    private static final int EXPECTED_APARTMENT_COUNT = 150;
    private static final Pattern APARTMENT_CODE_PATTERN = Pattern.compile("^T\\d{2}-\\d{2}$");

    private static final BigDecimal SERVICE_MIN_PRICE = new BigDecimal("2500");
    private static final BigDecimal SERVICE_MAX_PRICE = new BigDecimal("16500");
    private static final BigDecimal MANAGEMENT_MIN_PRICE = new BigDecimal("7000");
    private static final BigDecimal PARKING_MOTORBIKE_PRICE = new BigDecimal("70000");
    private static final BigDecimal PARKING_CAR_PRICE = new BigDecimal("1200000");

    public void validate(BuildingSeedProperties properties) {
        if (properties == null) {
            throw new IllegalStateException("Building seed configuration must not be null");
        }
        Map<Integer, FloorType> floorTypesByNumber = validateFloors(properties.getFloors());
        validateApartments(properties.getApartments(), floorTypesByNumber);
        validateEffectiveFrom(properties.getEffectiveFrom());
        validateFeeTypes(properties.getFeeTypes());
        validateFeeRates(properties.getFeeRates());
    }

    private Map<Integer, FloorType> validateFloors(List<FloorItem> floors) {
        if (floors == null || floors.size() != EXPECTED_FLOOR_COUNT) {
            int actual = (floors == null) ? 0 : floors.size();
            throw new IllegalStateException(
                    "Seed must define exactly " + EXPECTED_FLOOR_COUNT + " floors, found: " + actual);
        }
        Map<Integer, FloorType> floorTypes = new HashMap<>();
        for (FloorItem floor : floors) {
            if (floor == null || floor.getNumber() == null || floor.getType() == null) {
                throw new IllegalStateException("Floor entry must contain both number and type");
            }
            int num = floor.getNumber();
            if (num < 1 || num > EXPECTED_FLOOR_COUNT) {
                throw new IllegalStateException("Floor number out of range [1..30]: " + num);
            }
            if (floorTypes.putIfAbsent(num, floor.getType()) != null) {
                throw new IllegalStateException("Duplicate floor number in seed: " + num);
            }
        }
        return floorTypes;
    }

    private void validateApartments(
            List<ApartmentItem> apartments, Map<Integer, FloorType> floorTypesByNumber) {
        if (apartments == null || apartments.size() != EXPECTED_APARTMENT_COUNT) {
            int actual = (apartments == null) ? 0 : apartments.size();
            throw new IllegalStateException(
                    "Seed must define exactly " + EXPECTED_APARTMENT_COUNT + " apartments, found: " + actual);
        }
        Set<String> seenCodes = new HashSet<>();
        for (ApartmentItem apt : apartments) {
            if (apt == null
                    || apt.getFloorNumber() == null
                    || apt.getCode() == null
                    || apt.getCode().isBlank()
                    || apt.getArea() == null
                    || apt.getType() == null
                    || apt.getStatus() == null) {
                throw new IllegalStateException("Apartment seed entry has missing required fields");
            }
            FloorType floorType = floorTypesByNumber.get(apt.getFloorNumber());
            if (floorType == null) {
                throw new IllegalStateException(
                        "Apartment " + apt.getCode() + " references unknown floor: " + apt.getFloorNumber());
            }
            String code = apt.getCode().trim();
            String expectedPrefix = String.format("T%02d-", apt.getFloorNumber());
            if (!APARTMENT_CODE_PATTERN.matcher(code).matches() || !code.startsWith(expectedPrefix)) {
                throw new IllegalStateException(
                        "Invalid apartment code '" + code + "' for floor " + apt.getFloorNumber());
            }
            if (!seenCodes.add(code)) {
                throw new IllegalStateException("Duplicate apartment code in seed: " + code);
            }
            if (apt.getArea().compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalStateException("Apartment area must be > 0 for code: " + code);
            }
            if (apt.getStatus() != ApartmentStatus.VACANT) {
                throw new IllegalStateException(
                        "Initial seed apartment status must be VACANT for code: " + code);
            }
            validateFloorToApartmentMapping(floorType, apt.getType(), code);
        }
    }

    private void validateFloorToApartmentMapping(
            FloorType floorType, ApartmentType apartmentType, String code) {
        switch (floorType) {
            case PODIUM -> throw new IllegalStateException(
                    "PODIUM floor must not contain apartments, found: " + code);
            case KIOT -> requireApartmentType(apartmentType, ApartmentType.KIOT, floorType, code);
            case RESIDENTIAL -> requireApartmentType(apartmentType, ApartmentType.STANDARD, floorType, code);
            case PENTHOUSE -> requireApartmentType(apartmentType, ApartmentType.PENTHOUSE, floorType, code);
        }
    }

    private void requireApartmentType(
            ApartmentType actual, ApartmentType expected, FloorType floorType, String code) {
        if (actual != expected) {
            throw new IllegalStateException(
                    "Floor type " + floorType + " requires apartment type " + expected
                            + " but found " + actual + " on apartment " + code);
        }
    }

    private void validateEffectiveFrom(LocalDate effectiveFrom) {
        if (effectiveFrom == null || effectiveFrom.getDayOfMonth() != 1) {
            throw new IllegalStateException(
                    "Seed effective-from must be day 1 of the month, found: " + effectiveFrom);
        }
    }

    private void validateFeeTypes(List<FeeTypeItem> feeTypes) {
        int expectedCount = FeeTypeCode.values().length;
        if (feeTypes == null || feeTypes.size() != expectedCount) {
            int actual = (feeTypes == null) ? 0 : feeTypes.size();
            throw new IllegalStateException(
                    "Seed must define all " + expectedCount + " fee types, found: " + actual);
        }
        Set<FeeTypeCode> seenCodes = EnumSet.noneOf(FeeTypeCode.class);
        for (FeeTypeItem item : feeTypes) {
            if (item == null || item.getCode() == null || item.getName() == null || item.getName().isBlank()) {
                throw new IllegalStateException("FeeType seed entry must have non-null code and non-blank name");
            }
            if (!seenCodes.add(item.getCode())) {
                throw new IllegalStateException("Duplicate FeeType code in seed: " + item.getCode());
            }
        }
        if (!seenCodes.containsAll(EnumSet.allOf(FeeTypeCode.class))) {
            throw new IllegalStateException("Seed fee-types is missing required FeeTypeCode values");
        }
    }

    private void validateFeeRates(List<FeeRateItem> feeRates) {
        if (feeRates == null || feeRates.isEmpty()) {
            throw new IllegalStateException("Seed fee-rates must not be empty");
        }
        Set<String> seenKeys = new HashSet<>();
        Set<ApartmentType> serviceAptTypes = EnumSet.noneOf(ApartmentType.class);
        Set<ApartmentType> managementAptTypes = EnumSet.noneOf(ApartmentType.class);
        boolean hasMotorbikeRate = false;
        boolean hasCarRate = false;

        for (FeeRateItem rate : feeRates) {
            if (rate == null || rate.getFeeTypeCode() == null || rate.getUnitPrice() == null) {
                throw new IllegalStateException("FeeRate seed entry has missing required fields");
            }
            BigDecimal price = rate.getUnitPrice();
            if (price.compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalStateException("FeeRate unitPrice must be > 0 for " + rate.getFeeTypeCode());
            }
            String key = rate.getFeeTypeCode().name() + ":"
                    + (rate.getApartmentType() == null ? "ALL" : rate.getApartmentType().name());
            if (!seenKeys.add(key)) {
                throw new IllegalStateException("Duplicate FeeRate in seed for key: " + key);
            }
            switch (rate.getFeeTypeCode()) {
                case SERVICE -> {
                    requireSpecificApartmentType(rate);
                    if (price.compareTo(SERVICE_MIN_PRICE) < 0 || price.compareTo(SERVICE_MAX_PRICE) > 0) {
                        throw new IllegalStateException(
                                "SERVICE unit price must be within [2500..16500], found: " + price);
                    }
                    serviceAptTypes.add(rate.getApartmentType());
                }
                case MANAGEMENT -> {
                    requireSpecificApartmentType(rate);
                    if (price.compareTo(MANAGEMENT_MIN_PRICE) < 0) {
                        throw new IllegalStateException(
                                "MANAGEMENT unit price must be >= 7000, found: " + price);
                    }
                    managementAptTypes.add(rate.getApartmentType());
                }
                case PARKING_MOTORBIKE -> {
                    requireGeneralApartmentType(rate);
                    if (price.compareTo(PARKING_MOTORBIKE_PRICE) != 0) {
                        throw new IllegalStateException(
                                "PARKING_MOTORBIKE unit price must equal 70000, found: " + price);
                    }
                    hasMotorbikeRate = true;
                }
                case PARKING_CAR -> {
                    requireGeneralApartmentType(rate);
                    if (price.compareTo(PARKING_CAR_PRICE) != 0) {
                        throw new IllegalStateException(
                                "PARKING_CAR unit price must equal 1200000, found: " + price);
                    }
                    hasCarRate = true;
                }
                default -> throw new IllegalStateException(
                        "Unsupported fee type in default seed rates: " + rate.getFeeTypeCode());
            }
        }

        Set<ApartmentType> allAptTypes = EnumSet.allOf(ApartmentType.class);
        if (!serviceAptTypes.equals(allAptTypes)
                || !managementAptTypes.equals(allAptTypes)
                || !hasMotorbikeRate
                || !hasCarRate) {
            throw new IllegalStateException(
                    "Seed fee-rates must define SERVICE & MANAGEMENT for all 3 apartment types plus both parking rates");
        }
    }

    private void requireSpecificApartmentType(FeeRateItem rate) {
        if (rate.getApartmentType() == null) {
            throw new IllegalStateException(
                    rate.getFeeTypeCode() + " seed rate requires an explicit apartmentType");
        }
    }

    private void requireGeneralApartmentType(FeeRateItem rate) {
        if (rate.getApartmentType() != null) {
            throw new IllegalStateException(
                    rate.getFeeTypeCode() + " seed rate must have apartmentType = null");
        }
    }
}
