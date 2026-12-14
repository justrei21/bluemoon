package vn.bluemoon.sepay.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.audit.service.AuditLogService;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.common.exception.ConflictException;
import vn.bluemoon.common.exception.ResourceNotFoundException;
import vn.bluemoon.sepay.dto.BankTransactionResponse;
import vn.bluemoon.sepay.dto.IgnoreRequest;
import vn.bluemoon.sepay.dto.ResolveRequest;
import vn.bluemoon.sepay.entity.BankTransaction;
import vn.bluemoon.sepay.entity.BankTransactionStatus;
import vn.bluemoon.sepay.repository.BankTransactionRepository;
import vn.bluemoon.user.repository.UserRepository;

@Service
public class ReconciliationService {

    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final BankTransactionRepository bankTransactionRepository;
    private final SePayPaymentApplier paymentApplier;
    private final AuditLogService auditLogService;
    private final UserRepository userRepository;

    public ReconciliationService(
            BankTransactionRepository bankTransactionRepository,
            SePayPaymentApplier paymentApplier,
            AuditLogService auditLogService,
            UserRepository userRepository) {
        this.bankTransactionRepository = bankTransactionRepository;
        this.paymentApplier = paymentApplier;
        this.auditLogService = auditLogService;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public Page<BankTransactionResponse> listTransactions(
            BankTransactionStatus status, LocalDate fromDate, LocalDate toDate, Pageable pageable) {
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new BusinessRuleException("fromDate must not be after toDate");
        }
        Instant from = fromDate == null ? null : fromDate.atStartOfDay(VN_ZONE).toInstant();
        Instant toExclusive = toDate == null ? null : toDate.plusDays(1).atStartOfDay(VN_ZONE).toInstant();
        return bankTransactionRepository.search(status, from, toExclusive, pageable)
                .map(BankTransactionResponse::from);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public BankTransactionResponse resolve(Long txId, Long adminUserId, ResolveRequest request) {
        BankTransaction tx = lockNeedsReview(txId);
        if (!"in".equalsIgnoreCase(tx.getTransferType())) {
            throw new ConflictException("Only inbound transfers can be applied to a payment");
        }

        String reason = switch (request.targetType()) {
            case INVOICE -> paymentApplier.applyToInvoice(request.targetId(), tx);
            case BILL -> paymentApplier.applyToBill(request.targetId(), tx);
            case CONTRIBUTION -> paymentApplier.applyToContribution(request.targetId(), tx);
        };
        if (reason != null) {
            if (reason.contains("not found")) {
                throw new ResourceNotFoundException(reason);
            }
            throw new ConflictException(reason);
        }

        markReviewed(tx, BankTransactionStatus.RESOLVED, adminUserId, request.reviewNote());
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("targetType", request.targetType().name());
        detail.put("targetId", request.targetId());
        detail.put("amount", tx.getAmount());
        detail.put("reviewNote", request.reviewNote());
        auditLogService.log(adminUserId, "RESOLVE_BANK_TRANSACTION", "BankTransaction", txId, detail);
        return BankTransactionResponse.from(tx);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public BankTransactionResponse ignore(Long txId, Long adminUserId, IgnoreRequest request) {
        BankTransaction tx = lockNeedsReview(txId);
        markReviewed(tx, BankTransactionStatus.IGNORED, adminUserId, request.reviewNote());
        auditLogService.log(adminUserId, "IGNORE_BANK_TRANSACTION", "BankTransaction", txId,
                Map.of("reviewNote", request.reviewNote()));
        return BankTransactionResponse.from(tx);
    }

    private BankTransaction lockNeedsReview(Long txId) {
        BankTransaction tx = bankTransactionRepository.findByIdForUpdate(txId)
                .orElseThrow(() -> new ResourceNotFoundException("Bank transaction not found: " + txId));
        if (tx.getStatus() != BankTransactionStatus.NEEDS_REVIEW) {
            throw new ConflictException("Bank transaction is already " + tx.getStatus());
        }
        return tx;
    }

    private void markReviewed(BankTransaction tx, BankTransactionStatus status, Long adminUserId, String note) {
        tx.setStatus(status);
        tx.setReviewNote(note.trim());
        tx.setResolvedBy(userRepository.getReferenceById(adminUserId));
        tx.setResolvedAt(Instant.now());
    }
}
