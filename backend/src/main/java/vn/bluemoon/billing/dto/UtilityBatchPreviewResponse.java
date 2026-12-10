package vn.bluemoon.billing.dto;

import java.util.List;

public record UtilityBatchPreviewResponse(
        int validCount,
        int invalidCount,
        boolean allValid,
        List<UtilityPreviewRowResponse> rows) {

    public UtilityBatchPreviewResponse {
        rows = rows == null ? List.of() : List.copyOf(rows);
    }
}
