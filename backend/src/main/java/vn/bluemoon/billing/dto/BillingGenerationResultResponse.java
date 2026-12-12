package vn.bluemoon.billing.dto;

import java.util.List;

public record BillingGenerationResultResponse(
        CollectionPeriodResponse period,
        int createdCount,
        int skippedCount,
        int errorCount,
        List<String> errors) {

    public BillingGenerationResultResponse {
        errors = errors == null ? List.of() : List.copyOf(errors);
    }
}
