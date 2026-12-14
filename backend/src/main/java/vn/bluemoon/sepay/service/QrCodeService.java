package vn.bluemoon.sepay.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.billing.entity.Bill;
import vn.bluemoon.billing.entity.BillStatus;
import vn.bluemoon.billing.entity.Invoice;
import vn.bluemoon.billing.entity.InvoiceStatus;
import vn.bluemoon.billing.repository.BillRepository;
import vn.bluemoon.billing.repository.InvoiceItemRepository;
import vn.bluemoon.billing.repository.InvoiceRepository;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.common.exception.ConflictException;
import vn.bluemoon.common.exception.ResourceNotFoundException;
import vn.bluemoon.config.AppProperties;
import vn.bluemoon.contribution.entity.Contribution;
import vn.bluemoon.contribution.entity.ContributionStatus;
import vn.bluemoon.contribution.entity.ResidentContribution;
import vn.bluemoon.contribution.entity.ResidentContributionStatus;
import vn.bluemoon.contribution.repository.ContributionRepository;
import vn.bluemoon.contribution.repository.ResidentContributionRepository;
import vn.bluemoon.payment.service.PaymentReferenceService;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.resident.service.ResidentQueryService;
import vn.bluemoon.sepay.dto.ContributionQrRequest;
import vn.bluemoon.sepay.dto.PaymentTargetType;
import vn.bluemoon.sepay.dto.QrResponse;
import vn.bluemoon.user.dto.PortalContext;

@Service
public class QrCodeService {

    private static final String VIETQR_BASE = "https://img.vietqr.io/image/%s-%s-compact.png";

    private final AppProperties appProperties;
    private final BillRepository billRepository;
    private final InvoiceRepository invoiceRepository;
    private final InvoiceItemRepository invoiceItemRepository;
    private final ContributionRepository contributionRepository;
    private final ResidentContributionRepository residentContributionRepository;
    private final ResidentQueryService residentQueryService;
    private final PaymentReferenceService paymentReferenceService;

    public QrCodeService(
            AppProperties appProperties,
            BillRepository billRepository,
            InvoiceRepository invoiceRepository,
            InvoiceItemRepository invoiceItemRepository,
            ContributionRepository contributionRepository,
            ResidentContributionRepository residentContributionRepository,
            ResidentQueryService residentQueryService,
            PaymentReferenceService paymentReferenceService) {
        this.appProperties = appProperties;
        this.billRepository = billRepository;
        this.invoiceRepository = invoiceRepository;
        this.invoiceItemRepository = invoiceItemRepository;
        this.contributionRepository = contributionRepository;
        this.residentContributionRepository = residentContributionRepository;
        this.residentQueryService = residentQueryService;
        this.paymentReferenceService = paymentReferenceService;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public QrResponse generateForBill(Long billId, PortalContext ctx) {
        AppProperties.Sepay cfg = requireSepayConfig();
        // Another household's bill is reported as not found so its existence is not revealed.
        Bill bill = billRepository.findByIdForUpdate(billId)
                .filter(b -> b.getHousehold().getId().equals(ctx.householdId()))
                .orElseThrow(() -> new ResourceNotFoundException("Bill not found: " + billId));
        if (bill.getStatus() != BillStatus.UNPAID) {
            throw new ConflictException("Bill is " + bill.getStatus());
        }
        if (invoiceItemRepository.existsByBillIdAndActiveTrue(billId)) {
            throw new ConflictException("Bill is included in an active invoice; pay the invoice instead");
        }
        if (bill.getPaymentReferenceCode() == null) {
            bill.setPaymentReferenceCode(paymentReferenceService.generateForBill(bill));
        }
        bill.setQrCodeUrl(buildQrUrl(cfg, bill.getAmount(), bill.getPaymentReferenceCode()));
        return toResponse(cfg, PaymentTargetType.BILL, bill.getId(), bill.getAmount(),
                bill.getPaymentReferenceCode(), bill.getQrCodeUrl(), bill.getStatus().name());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public QrResponse generateForInvoice(Long invoiceId, PortalContext ctx) {
        AppProperties.Sepay cfg = requireSepayConfig();
        Invoice invoice = invoiceRepository.findByIdForUpdate(invoiceId)
                .filter(i -> i.getHousehold().getId().equals(ctx.householdId()))
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + invoiceId));
        if (invoice.getStatus() != InvoiceStatus.UNPAID) {
            throw new ConflictException("Invoice is " + invoice.getStatus());
        }
        if (invoice.getPaymentReferenceCode() == null) {
            invoice.setPaymentReferenceCode(paymentReferenceService.generateForInvoice(invoice));
        }
        invoice.setQrCodeUrl(buildQrUrl(cfg, invoice.getTotalAmount(), invoice.getPaymentReferenceCode()));
        return toResponse(cfg, PaymentTargetType.INVOICE, invoice.getId(), invoice.getTotalAmount(),
                invoice.getPaymentReferenceCode(), invoice.getQrCodeUrl(), invoice.getStatus().name());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public QrResponse generateForContribution(Long campaignId, ContributionQrRequest request, PortalContext ctx) {
        AppProperties.Sepay cfg = requireSepayConfig();
        Contribution campaign = contributionRepository.findByIdForUpdate(campaignId)
                .orElseThrow(() -> new ResourceNotFoundException("Contribution campaign not found: " + campaignId));
        if (campaign.getStatus() != ContributionStatus.ACTIVE) {
            throw new BusinessRuleException("Contribution campaign is not active");
        }
        // Rounded to whole dong so the QR amount and the stored amount can match exactly.
        BigDecimal amount = request.amount().setScale(0, RoundingMode.HALF_UP).setScale(2);
        String storedKey = request.idempotencyKey() == null || request.idempotencyKey().isBlank()
                ? null
                : hashKey(ctx.householdId(), request.idempotencyKey().trim());

        ResidentContribution rc = storedKey == null
                ? null
                : residentContributionRepository.findByIdempotencyKey(storedKey).orElse(null);
        if (rc != null) {
            assertReplayMatches(rc, campaignId, amount);
        } else {
            rc = createPending(campaign, ctx, amount, request.payerName(), storedKey);
        }

        if (rc.getPaymentReferenceCode() == null) {
            rc.setPaymentReferenceCode(paymentReferenceService.generateForContribution(rc));
        }
        rc.setQrCodeUrl(buildQrUrl(cfg, rc.getAmount(), rc.getPaymentReferenceCode()));
        return toResponse(cfg, PaymentTargetType.CONTRIBUTION, rc.getId(), rc.getAmount(),
                rc.getPaymentReferenceCode(), rc.getQrCodeUrl(), rc.getStatus().name());
    }

    private ResidentContribution createPending(
            Contribution campaign, PortalContext ctx, BigDecimal amount, String payerName, String storedKey) {
        Resident resident = residentQueryService.findNonDeletedById(ctx.residentId())
                .orElseThrow(() -> new AccessDeniedException("Account is not linked to an active household"));
        ResidentContribution rc = new ResidentContribution();
        rc.setContribution(campaign);
        rc.setHousehold(resident.getHousehold());
        rc.setResident(resident);
        rc.setAmount(amount);
        rc.setPayerName(payerName != null && !payerName.isBlank() ? payerName.trim() : resident.getFullName());
        rc.setStatus(ResidentContributionStatus.PENDING);
        rc.setIdempotencyKey(storedKey);
        return residentContributionRepository.save(rc);
    }

    private static void assertReplayMatches(ResidentContribution rc, Long campaignId, BigDecimal amount) {
        if (!rc.getContribution().getId().equals(campaignId) || rc.getAmount().compareTo(amount) != 0) {
            throw new ConflictException("idempotencyKey was already used for a different request");
        }
        if (rc.getStatus() != ResidentContributionStatus.PENDING) {
            throw new ConflictException("Contribution is already " + rc.getStatus());
        }
    }

    private AppProperties.Sepay requireSepayConfig() {
        AppProperties.Sepay cfg = appProperties.getSepay();
        if (cfg == null || !cfg.isEnabled() || isBlank(cfg.getBankCode()) || isBlank(cfg.getAccountNumber())) {
            throw new BusinessRuleException("SePay QR payment is not configured");
        }
        return cfg;
    }

    private static QrResponse toResponse(AppProperties.Sepay cfg, PaymentTargetType type, Long id,
            BigDecimal amount, String rfCode, String qrUrl, String status) {
        return new QrResponse(type, id, amount, rfCode, qrUrl,
                cfg.getBankCode(), cfg.getAccountNumber(), cfg.getAccountName(), status);
    }

    private static String buildQrUrl(AppProperties.Sepay cfg, BigDecimal amount, String rfCode) {
        StringBuilder url = new StringBuilder(VIETQR_BASE.formatted(
                URLEncoder.encode(cfg.getBankCode().trim(), StandardCharsets.UTF_8),
                URLEncoder.encode(cfg.getAccountNumber().trim(), StandardCharsets.UTF_8)));
        url.append("?amount=").append(amount.setScale(0, RoundingMode.HALF_UP).toPlainString());
        url.append("&addInfo=").append(URLEncoder.encode(rfCode, StandardCharsets.UTF_8));
        if (!isBlank(cfg.getAccountName())) {
            url.append("&accountName=").append(URLEncoder.encode(cfg.getAccountName().trim(), StandardCharsets.UTF_8));
        }
        return url.toString();
    }

    private static String hashKey(Long householdId, String clientKey) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(("portal:" + householdId + ":" + clientKey).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
