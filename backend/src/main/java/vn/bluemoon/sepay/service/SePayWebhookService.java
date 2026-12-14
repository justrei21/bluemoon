package vn.bluemoon.sepay.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.config.AppProperties;
import vn.bluemoon.payment.entity.PaymentReference;
import vn.bluemoon.payment.repository.PaymentReferenceRepository;
import vn.bluemoon.sepay.dto.SePayWebhookRequest;
import vn.bluemoon.sepay.entity.BankTransaction;
import vn.bluemoon.sepay.entity.BankTransactionStatus;
import vn.bluemoon.sepay.repository.BankTransactionRepository;

/**
 * SPEC 2.4: every authenticated delivery is stored once; it is auto-matched only for an inbound
 * transfer to the configured account whose RF code and amount exactly match an unpaid target.
 */
@Service
public class SePayWebhookService {

    private static final Logger log = LoggerFactory.getLogger(SePayWebhookService.class);
    private static final Pattern RF_PATTERN = Pattern.compile("RF[A-Z0-9]{20}");
    private static final DateTimeFormatter SEPAY_DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String PROVIDER = "SEPAY";
    private static final int CONTENT_MAX = 1000;

    private final BankTransactionRepository bankTransactionRepository;
    private final PaymentReferenceRepository paymentReferenceRepository;
    private final SePayPaymentApplier paymentApplier;
    private final AppProperties appProperties;
    private final ObjectMapper objectMapper;

    public SePayWebhookService(
            BankTransactionRepository bankTransactionRepository,
            PaymentReferenceRepository paymentReferenceRepository,
            SePayPaymentApplier paymentApplier,
            AppProperties appProperties,
            ObjectMapper objectMapper) {
        this.bankTransactionRepository = bankTransactionRepository;
        this.paymentReferenceRepository = paymentReferenceRepository;
        this.paymentApplier = paymentApplier;
        this.appProperties = appProperties;
        this.objectMapper = objectMapper;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void processWebhook(SePayWebhookRequest req) {
        String providerTxId = String.valueOf(req.id());
        if (bankTransactionRepository.existsByProviderAndProviderTransactionId(PROVIDER, providerTxId)) {
            log.debug("Duplicate SePay webhook ignored: id={}", providerTxId);
            return;
        }

        BankTransaction tx = bankTransactionRepository.save(toEntity(req, providerTxId));

        String reason = tryMatch(req, tx);
        if (reason == null) {
            tx.setStatus(BankTransactionStatus.MATCHED);
            log.info("SePay tx {} MATCHED {}", providerTxId, tx.getMatchedReferenceCode());
        } else {
            log.info("SePay tx {} NEEDS_REVIEW: {}", providerTxId, reason);
        }
    }

    @Transactional(readOnly = true)
    public boolean isRecorded(Long providerTransactionId) {
        return bankTransactionRepository.existsByProviderAndProviderTransactionId(
                PROVIDER, String.valueOf(providerTransactionId));
    }

    private String tryMatch(SePayWebhookRequest req, BankTransaction tx) {
        if (!"in".equalsIgnoreCase(req.transferType())) {
            return "not an inbound transfer";
        }
        String configuredAccount = appProperties.getSepay() == null ? null : appProperties.getSepay().getAccountNumber();
        if (configuredAccount == null || configuredAccount.isBlank()
                || !configuredAccount.trim().equals(req.accountNumber().trim())) {
            return "receiving account does not match";
        }
        String rfCode = extractRfCode(req.content());
        if (rfCode == null) {
            return "no RF code in content";
        }
        tx.setMatchedReferenceCode(rfCode);

        PaymentReference ref = paymentReferenceRepository.findByCode(rfCode).orElse(null);
        if (ref == null) {
            return "unknown RF code " + rfCode;
        }
        if (ref.getInvoice() != null) {
            return paymentApplier.applyToInvoice(ref.getInvoice().getId(), tx);
        }
        if (ref.getBill() != null) {
            return paymentApplier.applyToBill(ref.getBill().getId(), tx);
        }
        if (ref.getResidentContribution() != null) {
            return paymentApplier.applyToContribution(ref.getResidentContribution().getId(), tx);
        }
        return "RF code " + rfCode + " has no target";
    }

    private BankTransaction toEntity(SePayWebhookRequest req, String providerTxId) {
        BankTransaction tx = new BankTransaction();
        tx.setProvider(PROVIDER);
        tx.setProviderTransactionId(providerTxId);
        tx.setBankReferenceCode(req.referenceCode());
        tx.setAccountNumber(req.accountNumber());
        tx.setTransferType(req.transferType());
        tx.setAmount(req.transferAmount().setScale(2, RoundingMode.HALF_UP));
        tx.setContent(truncate(req.content()));
        tx.setTransactionTime(parseTransactionTime(req.transactionDate()));
        tx.setStatus(BankTransactionStatus.NEEDS_REVIEW);
        tx.setRawPayload(toJson(req));
        return tx;
    }

    private String toJson(SePayWebhookRequest req) {
        try {
            return objectMapper.writeValueAsString(req);
        } catch (JsonProcessingException e) {
            return "{}";
        }
    }

    private static String truncate(String content) {
        if (content == null) {
            return null;
        }
        return content.length() <= CONTENT_MAX ? content : content.substring(0, CONTENT_MAX);
    }

    private static String extractRfCode(String content) {
        if (content == null) {
            return null;
        }
        Matcher m = RF_PATTERN.matcher(content.toUpperCase());
        return m.find() ? m.group() : null;
    }

    private static Instant parseTransactionTime(String dateStr) {
        if (dateStr == null || dateStr.isBlank()) {
            return Instant.now();
        }
        try {
            return LocalDateTime.parse(dateStr.trim(), SEPAY_DATE_FMT).atZone(VN_ZONE).toInstant();
        } catch (DateTimeParseException e) {
            log.warn("Could not parse SePay transaction date '{}', using now", dateStr);
            return Instant.now();
        }
    }
}
