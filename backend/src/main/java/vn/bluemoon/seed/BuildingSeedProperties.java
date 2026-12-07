package vn.bluemoon.seed;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.apartment.entity.FloorType;
import vn.bluemoon.fee.entity.FeeTypeCode;

/**
 * Pure configuration binding for {@code seed/building.yml}.
 * Domain invariants are checked separately by {@link BuildingSeedValidator}.
 */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "seed.building")
public class BuildingSeedProperties {

    @NotNull
    private LocalDate effectiveFrom;

    @Valid
    @NotEmpty
    private List<FloorItem> floors = new ArrayList<>();

    @Valid
    @NotEmpty
    private List<ApartmentItem> apartments = new ArrayList<>();

    @Valid
    @NotEmpty
    private List<FeeTypeItem> feeTypes = new ArrayList<>();

    @Valid
    @NotEmpty
    private List<FeeRateItem> feeRates = new ArrayList<>();

    @Getter
    @Setter
    public static class FloorItem {
        @NotNull
        private Integer number;

        @NotNull
        private FloorType type;
    }

    @Getter
    @Setter
    public static class ApartmentItem {
        @NotNull
        private Integer floorNumber;

        @NotBlank
        private String code;

        @NotNull
        private BigDecimal area;

        @NotNull
        private ApartmentType type;

        @NotNull
        private ApartmentStatus status;
    }

    @Getter
    @Setter
    public static class FeeTypeItem {
        @NotNull
        private FeeTypeCode code;

        @NotBlank
        private String name;
    }

    @Getter
    @Setter
    public static class FeeRateItem {
        @NotNull
        private FeeTypeCode feeTypeCode;

        private ApartmentType apartmentType;

        @NotNull
        private BigDecimal unitPrice;
    }
}
