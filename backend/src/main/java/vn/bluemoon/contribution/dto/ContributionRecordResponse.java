package vn.bluemoon.contribution.dto;

import java.math.BigDecimal;
import java.time.Instant;
import vn.bluemoon.contribution.entity.ResidentContribution;
import vn.bluemoon.contribution.entity.ResidentContributionStatus;

public record ContributionRecordResponse(
        Long id,
        Long contributionId,
        Long householdId,
        Long residentId,
        BigDecimal amount,
        String payerName,
        ResidentContributionStatus status,
        String paymentReferenceCode,
        Instant createdAt
) {
    public static ContributionRecordResponse from(ResidentContribution rc) {
        return new ContributionRecordResponse(
                rc.getId(),
                rc.getContribution().getId(),
                rc.getHousehold().getId(),
                rc.getResident() != null ? rc.getResident().getId() : null,
                rc.getAmount(),
                rc.getPayerName(),
                rc.getStatus(),
                rc.getPaymentReferenceCode(),
                rc.getCreatedAt());
    }
}
