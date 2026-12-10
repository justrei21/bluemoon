package vn.bluemoon.apartment.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.entity.ApartmentType;

public record UpdateApartmentRequest(
        @NotNull(message = "area is required")
        @DecimalMin(value = "0.00", inclusive = false, message = "area must be greater than 0")
        @Digits(integer = 13, fraction = 2, message = "area must have at most 13 integer digits and 2 decimals")
        BigDecimal area,

        @NotNull(message = "type is required")
        ApartmentType type,

        @NotNull(message = "status is required")
        ApartmentStatus status) {}
