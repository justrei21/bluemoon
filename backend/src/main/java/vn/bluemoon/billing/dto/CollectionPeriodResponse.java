package vn.bluemoon.billing.dto;

import java.time.Instant;
import java.time.LocalDate;

public record CollectionPeriodResponse(
        Long id,
        int year,
        int month,
        LocalDate dueDate,
        Instant createdAt) {
}
