package vn.bluemoon.contribution.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.audit.service.AuditLogService;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.common.exception.ResourceNotFoundException;
import vn.bluemoon.config.AppClockConfig;
import vn.bluemoon.contribution.dto.ContributionRecordResponse;
import vn.bluemoon.contribution.dto.RecordContributionRequest;
import vn.bluemoon.contribution.entity.Contribution;
import vn.bluemoon.contribution.entity.ContributionStatus;
import vn.bluemoon.contribution.entity.ResidentContribution;
import vn.bluemoon.contribution.entity.ResidentContributionStatus;
import vn.bluemoon.contribution.repository.ContributionRepository;
import vn.bluemoon.contribution.repository.ResidentContributionRepository;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.repository.HouseholdRepository;
import vn.bluemoon.payment.entity.Payment;
import vn.bluemoon.payment.entity.PaymentMethod;
import vn.bluemoon.payment.repository.PaymentRepository;
import vn.bluemoon.payment.service.PaymentReferenceService;
import vn.bluemoon.resident.repository.ResidentRepository;
import vn.bluemoon.user.repository.UserRepository;

@Service
public class ContributionPaymentService {

    private final ContributionRepository contributionRepo;
    private final ResidentContributionRepository rcRepo;
    private final HouseholdRepository householdRepo;
    private final ResidentRepository residentRepo;
    private final PaymentRepository paymentRepo;
    private final PaymentReferenceService referenceService;
    private final UserRepository userRepo;
    private final AuditLogService auditLogService;

    public ContributionPaymentService(
            ContributionRepository contributionRepo,
            ResidentContributionRepository rcRepo,
            HouseholdRepository householdRepo,
            ResidentRepository residentRepo,
            PaymentRepository paymentRepo,
            PaymentReferenceService referenceService,
            UserRepository userRepo,
            AuditLogService auditLogService) {
        this.contributionRepo = contributionRepo;
        this.rcRepo = rcRepo;
        this.householdRepo = householdRepo;
        this.residentRepo = residentRepo;
        this.paymentRepo = paymentRepo;
        this.referenceService = referenceService;
        this.userRepo = userRepo;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public List<ContributionRecordResponse> listRecords(Long contributionId) {
        return rcRepo.findAllByContributionIdOrderByIdDesc(contributionId)
                .stream().map(ContributionRecordResponse::from).toList();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ContributionRecordResponse record(Long contributionId, RecordContributionRequest req,
                                              Long actorId) {
        // Fast-path idempotency check before locking
        Optional<ResidentContribution> existingBeforeLock = rcRepo.findByIdempotencyKey(req.idempotencyKey());
        if (existingBeforeLock.isPresent()) {
            return verifyAndReturnExisting(existingBeforeLock.get(), contributionId);
        }

        // Lock the contribution (via Contribution.id, NOT ResidentContribution.id)
        Contribution contribution = contributionRepo.findByIdForUpdate(contributionId)
                .orElseThrow(() -> new ResourceNotFoundException("Đợt đóng góp không tồn tại: " + contributionId));

        // Re-check idempotency after acquiring PESSIMISTIC_WRITE lock (READ_COMMITTED prevents duplicate insert race)
        Optional<ResidentContribution> existingAfterLock = rcRepo.findByIdempotencyKey(req.idempotencyKey());
        if (existingAfterLock.isPresent()) {
            return verifyAndReturnExisting(existingAfterLock.get(), contributionId);
        }

        if (contribution.getStatus() != ContributionStatus.ACTIVE) {
            throw new BusinessRuleException("Đợt đóng góp không còn ACTIVE");
        }
        LocalDate today = LocalDate.now(AppClockConfig.BUSINESS_ZONE);
        if (today.isBefore(contribution.getStartDate()) || today.isAfter(contribution.getEndDate())) {
            throw new BusinessRuleException("Ngày nộp nằm ngoài thời gian đợt đóng góp");
        }

        Household household = householdRepo.findById(req.householdId())
                .orElseThrow(() -> new ResourceNotFoundException("Hộ gia đình không tồn tại: " + req.householdId()));

        // Create ResidentContribution
        ResidentContribution rc = new ResidentContribution();
        rc.setContribution(contribution);
        rc.setHousehold(household);
        if (req.residentId() != null) {
            rc.setResident(residentRepo.findById(req.residentId()).orElse(null));
        }
        rc.setAmount(req.amount());
        rc.setPayerName(req.payerName());
        rc.setStatus(ResidentContributionStatus.PENDING);
        rc.setIdempotencyKey(req.idempotencyKey());
        rc = rcRepo.save(rc);

        // Generate RF code
        String rfCode = referenceService.generateForContribution(rc);
        rc.setPaymentReferenceCode(rfCode);

        // Create Payment (CASH, recorded by admin)
        Payment payment = new Payment();
        payment.setResidentContribution(rc);
        payment.setAmount(req.amount());
        payment.setMethod(PaymentMethod.CASH);
        payment.setPayerName(req.payerName());
        payment.setPaidAt(Instant.now());
        payment.setCollectedBy(userRepo.findById(actorId).orElse(null));
        paymentRepo.save(payment);

        // Mark PAID and add to currentAmount — use Contribution locked above (same id)
        rc.setStatus(ResidentContributionStatus.PAID);
        contribution.setCurrentAmount(
                contribution.getCurrentAmount().add(req.amount()));

        auditLogService.log(userRepo.findById(actorId).orElse(null),
                "CONTRIBUTION_RECORD", "resident_contributions", rc.getId(),
                Map.of("amount", req.amount().toPlainString(), "status", "PAID"));
        return ContributionRecordResponse.from(rc);
    }

    private ContributionRecordResponse verifyAndReturnExisting(ResidentContribution rc, Long contributionId) {
        if (!rc.getContribution().getId().equals(contributionId)) {
            throw new BusinessRuleException("Idempotency key đã dùng cho đợt khác");
        }
        return ContributionRecordResponse.from(rc);
    }
}
