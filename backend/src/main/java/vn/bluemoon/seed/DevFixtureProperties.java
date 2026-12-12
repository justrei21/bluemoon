package vn.bluemoon.seed;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Profile;
import org.springframework.validation.annotation.Validated;
import vn.bluemoon.resident.entity.Gender;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.vehicle.entity.VehicleType;

/**
 * Pure configuration binding for {@code seed/dev-fixtures.yml} (never loaded in production).
 */
@Getter
@Setter
@Validated
@Profile({"dev", "test", "test-local"})
@ConfigurationProperties(prefix = "seed.dev-fixtures")
public class DevFixtureProperties {

    @NotEmpty
    private List<@NotBlank String> notHandedOverApartments = new ArrayList<>();

    @Valid
    @NotEmpty
    private List<HouseholdFixture> households = new ArrayList<>();

    @Valid
    @NotEmpty
    private List<UserFixture> users = new ArrayList<>();

    @Getter
    @Setter
    public static class HouseholdFixture {
        @NotBlank
        private String code;

        @NotBlank
        private String apartmentCode;

        @NotNull
        private LocalDate startDate;

        @Valid
        @NotEmpty
        private List<ResidentFixture> residents = new ArrayList<>();

        @Valid
        private List<VehicleFixture> vehicles = new ArrayList<>();
    }

    @Getter
    @Setter
    public static class ResidentFixture {
        @NotBlank
        private String fullName;

        @NotNull
        private LocalDate dateOfBirth;

        @NotNull
        private Gender gender;

        @NotBlank
        private String identityNumber;

        private String phone;

        @NotBlank
        private String relationshipToHead;

        private boolean head;
    }

    @Getter
    @Setter
    public static class VehicleFixture {
        @NotBlank
        private String plate;

        @NotNull
        private VehicleType type;

        @NotNull
        private LocalDate registeredFrom;
    }

    @Getter
    @Setter
    public static class UserFixture {
        @NotBlank
        private String username;

        @NotBlank
        private String fullName;

        @NotBlank
        private String email;

        @NotBlank
        private String phone;

        @NotNull
        private UserStatus status;

        private String residentIdentityNumber;
    }
}
