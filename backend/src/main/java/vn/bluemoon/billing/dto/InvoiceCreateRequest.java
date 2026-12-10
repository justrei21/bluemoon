package vn.bluemoon.billing.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record InvoiceCreateRequest(

        @NotNull(message = "householdId is required")
        Long householdId,

        @NotEmpty(message = "billIds must not be empty")
        List<@NotNull Long> billIds
) {}
