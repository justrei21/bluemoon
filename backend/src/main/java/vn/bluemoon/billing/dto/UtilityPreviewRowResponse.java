package vn.bluemoon.billing.dto;

import java.math.BigDecimal;
import java.util.List;

public record UtilityPreviewRowResponse(
        int rowNumber,
        String apartmentCode,
        UtilityFeeTypeCode feeTypeCode,
        BigDecimal amount,
        boolean valid,
        List<String> errors) {

    public UtilityPreviewRowResponse {
        errors = errors == null ? List.of() : List.copyOf(errors);
    }
}
