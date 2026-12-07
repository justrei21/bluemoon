package vn.bluemoon.seed;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.EncodedResource;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.fee.entity.FeeTypeCode;
import vn.bluemoon.seed.BuildingSeedProperties.ApartmentItem;
import vn.bluemoon.seed.BuildingSeedProperties.FeeRateItem;

class BuildingSeedValidatorTest {

    private final BuildingSeedValidator validator = new BuildingSeedValidator();
    private final YamlPropertySourceFactory yamlFactory = new YamlPropertySourceFactory();

    @Test
    void actualBuildingYaml_loadsAndPassesValidation() throws Exception {
        BuildingSeedProperties props = loadValidProperties();
        assertThatCode(() -> validator.validate(props)).doesNotThrowAnyException();
    }

    @Test
    void emptyYamlResource_throwsIllegalStateException() {
        EncodedResource emptyResource = new EncodedResource(
                new ByteArrayResource("   \n# comment only\n".getBytes(StandardCharsets.UTF_8)),
                StandardCharsets.UTF_8);

        assertThatThrownBy(() -> yamlFactory.createPropertySource("empty-seed", emptyResource))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("empty");
    }

    @Test
    void wrongFloorOrApartmentCount_throwsIllegalStateException() throws Exception {
        BuildingSeedProperties missingFloor = loadValidProperties();
        missingFloor.getFloors().remove(missingFloor.getFloors().size() - 1);
        assertThatThrownBy(() -> validator.validate(missingFloor))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("30 floors");

        BuildingSeedProperties missingApartment = loadValidProperties();
        missingApartment.getApartments().remove(missingApartment.getApartments().size() - 1);
        assertThatThrownBy(() -> validator.validate(missingApartment))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("150 apartments");
    }

    @Test
    void nonPositiveAreaOrDuplicateApartmentCode_throwsIllegalStateException() throws Exception {
        BuildingSeedProperties zeroArea = loadValidProperties();
        zeroArea.getApartments().get(0).setArea(BigDecimal.ZERO);
        assertThatThrownBy(() -> validator.validate(zeroArea))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("area must be > 0");

        BuildingSeedProperties duplicateCode = loadValidProperties();
        duplicateCode.getApartments().get(1).setCode(duplicateCode.getApartments().get(0).getCode());
        assertThatThrownBy(() -> validator.validate(duplicateCode))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Duplicate apartment code");
    }

    @Test
    void floorToApartmentTypeMismatchesAndPodiumApartments_throwIllegalStateException() throws Exception {
        BuildingSeedProperties kiotMismatch = loadValidProperties();
        kiotMismatch.getApartments().get(0).setType(ApartmentType.STANDARD);
        assertThatThrownBy(() -> validator.validate(kiotMismatch))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("KIOT");

        BuildingSeedProperties residentialMismatch = loadValidProperties();
        residentialMismatch.getApartments().get(4).setType(ApartmentType.KIOT);
        assertThatThrownBy(() -> validator.validate(residentialMismatch))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("RESIDENTIAL");

        BuildingSeedProperties penthouseMismatch = loadValidProperties();
        ApartmentItem lastApt = penthouseMismatch.getApartments().get(149);
        lastApt.setType(ApartmentType.STANDARD);
        assertThatThrownBy(() -> validator.validate(penthouseMismatch))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PENTHOUSE");

        BuildingSeedProperties podiumWithApartment = loadValidProperties();
        ApartmentItem movedToPodium = podiumWithApartment.getApartments().get(0);
        movedToPodium.setFloorNumber(2);
        movedToPodium.setCode("T02-01");
        movedToPodium.setType(ApartmentType.STANDARD);
        movedToPodium.setStatus(ApartmentStatus.VACANT);
        assertThatThrownBy(() -> validator.validate(podiumWithApartment))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PODIUM");
    }

    @Test
    void missingFeeTypeOrNonFirstDayEffectiveFrom_throwsIllegalStateException() throws Exception {
        BuildingSeedProperties missingFeeType = loadValidProperties();
        missingFeeType.getFeeTypes().remove(0);
        assertThatThrownBy(() -> validator.validate(missingFeeType))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("7 fee types");

        BuildingSeedProperties wrongDay = loadValidProperties();
        wrongDay.setEffectiveFrom(LocalDate.of(2026, 12, 15));
        assertThatThrownBy(() -> validator.validate(wrongDay))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("day 1");
    }

    @Test
    void invalidFeeRateRangesOrParkingOverrides_throwIllegalStateException() throws Exception {
        BuildingSeedProperties serviceTooLow = loadValidProperties();
        findRate(serviceTooLow, FeeTypeCode.SERVICE, ApartmentType.STANDARD)
                .setUnitPrice(new BigDecimal("2499.99"));
        assertThatThrownBy(() -> validator.validate(serviceTooLow))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SERVICE");

        BuildingSeedProperties serviceTooHigh = loadValidProperties();
        findRate(serviceTooHigh, FeeTypeCode.SERVICE, ApartmentType.STANDARD)
                .setUnitPrice(new BigDecimal("16500.01"));
        assertThatThrownBy(() -> validator.validate(serviceTooHigh))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SERVICE");

        BuildingSeedProperties managementTooLow = loadValidProperties();
        findRate(managementTooLow, FeeTypeCode.MANAGEMENT, ApartmentType.KIOT)
                .setUnitPrice(new BigDecimal("6999.99"));
        assertThatThrownBy(() -> validator.validate(managementTooLow))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MANAGEMENT");

        BuildingSeedProperties wrongMotorbikePrice = loadValidProperties();
        findRate(wrongMotorbikePrice, FeeTypeCode.PARKING_MOTORBIKE, null)
                .setUnitPrice(new BigDecimal("80000"));
        assertThatThrownBy(() -> validator.validate(wrongMotorbikePrice))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PARKING_MOTORBIKE");

        BuildingSeedProperties wrongCarPrice = loadValidProperties();
        findRate(wrongCarPrice, FeeTypeCode.PARKING_CAR, null)
                .setUnitPrice(new BigDecimal("1500000"));
        assertThatThrownBy(() -> validator.validate(wrongCarPrice))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PARKING_CAR");

        BuildingSeedProperties parkingWithAptType = loadValidProperties();
        findRate(parkingWithAptType, FeeTypeCode.PARKING_CAR, null)
                .setApartmentType(ApartmentType.STANDARD);
        assertThatThrownBy(() -> validator.validate(parkingWithAptType))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PARKING_CAR");
    }

    private BuildingSeedProperties loadValidProperties() throws Exception {
        EncodedResource resource = new EncodedResource(
                new ClassPathResource("seed/building.yml"), StandardCharsets.UTF_8);
        PropertySource<?> propertySource = yamlFactory.createPropertySource("buildingSeed", resource);
        StandardEnvironment env = new StandardEnvironment();
        env.getPropertySources().addFirst(propertySource);
        return Binder.get(env).bind("seed.building", BuildingSeedProperties.class)
                .orElseThrow(() -> new IllegalStateException("Failed to bind seed.building"));
    }

    private static FeeRateItem findRate(
            BuildingSeedProperties props, FeeTypeCode code, ApartmentType apartmentType) {
        return props.getFeeRates().stream()
                .filter(r -> r.getFeeTypeCode() == code && r.getApartmentType() == apartmentType)
                .findFirst()
                .orElseThrow();
    }
}
