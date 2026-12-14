package vn.bluemoon.sepay;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import vn.bluemoon.billing.entity.BillStatus;
import vn.bluemoon.billing.entity.InvoiceStatus;
import vn.bluemoon.billing.repository.BillRepository;
import vn.bluemoon.billing.repository.InvoiceRepository;
import vn.bluemoon.common.exception.ConflictException;
import vn.bluemoon.common.exception.ResourceNotFoundException;
import vn.bluemoon.payment.entity.Payment;
import vn.bluemoon.payment.entity.PaymentMethod;
import vn.bluemoon.payment.repository.PaymentRepository;
import vn.bluemoon.sepay.dto.BankTransactionResponse;
import vn.bluemoon.sepay.dto.IgnoreRequest;
import vn.bluemoon.sepay.dto.PaymentTargetType;
import vn.bluemoon.sepay.dto.ResolveRequest;
import vn.bluemoon.sepay.entity.BankTransactionStatus;
import vn.bluemoon.sepay.repository.BankTransactionRepository;
import vn.bluemoon.sepay.service.ReconciliationService;
import vn.bluemoon.sepay.service.SePayWebhookService;

/** Admin reconciliation of NEEDS_REVIEW bank transactions, plus portal/admin access rules. */
@AutoConfigureMockMvc
class ReconciliationIT extends AbstractSePayIT {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired private MockMvc mockMvc;
    @Autowired private SePayWebhookService webhookService;
    @Autowired private ReconciliationService reconciliationService;
    @Autowired private BankTransactionRepository bankTransactionRepository;
    @Autowired private InvoiceRepository invoiceRepository;
    @Autowired private BillRepository billRepository;
    @Autowired private PaymentRepository paymentRepository;

    @Test
    void resolveToInvoice_createsSepayPaymentAndMarksInvoiceAndBillsPaid() {
        Long txId = needsReview(1, "500000", "chuyen khoan quen ghi ma");

        BankTransactionResponse result = reconciliationService.resolve(txId, adminUserId,
                new ResolveRequest(PaymentTargetType.INVOICE, invoiceId, "Cu dan xac nhan qua dien thoai"));

        assertThat(result.status()).isEqualTo(BankTransactionStatus.RESOLVED);
        assertThat(result.resolvedByUserId()).isEqualTo(adminUserId);
        assertThat(result.resolvedAt()).isNotNull();
        assertThat(invoiceRepository.findById(invoiceId).orElseThrow().getStatus()).isEqualTo(InvoiceStatus.PAID);
        assertThat(billRepository.findById(billInInvoiceId).orElseThrow().getStatus()).isEqualTo(BillStatus.PAID);

        Payment payment = paymentRepository.findByInvoiceId(invoiceId).orElseThrow();
        assertThat(payment.getMethod()).isEqualTo(PaymentMethod.SEPAY);
        assertThat(payment.getBankTransactionId()).isEqualTo(txId);
        assertThat(auditCount("RESOLVE_BANK_TRANSACTION", txId)).isEqualTo(1L);
    }

    @Test
    void resolveWithAmountMismatch_returnsConflictAndChangesNothing() {
        Long txId = needsReview(2, "100000", "thieu tien");

        assertThatThrownBy(() -> reconciliationService.resolve(txId, adminUserId,
                new ResolveRequest(PaymentTargetType.INVOICE, invoiceId, "note")))
                .isInstanceOf(ConflictException.class);

        assertThat(txStatus(txId)).isEqualTo(BankTransactionStatus.NEEDS_REVIEW);
        assertThat(invoiceRepository.findById(invoiceId).orElseThrow().getStatus()).isEqualTo(InvoiceStatus.UNPAID);
        assertThat(paymentRepository.findByInvoiceId(invoiceId)).isEmpty();
    }

    @Test
    void resolveToUnknownTarget_returnsNotFound() {
        Long txId = needsReview(3, "500000", "no code");

        assertThatThrownBy(() -> reconciliationService.resolve(txId, adminUserId,
                new ResolveRequest(PaymentTargetType.BILL, 999_999_999L, "note")))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void resolveOrIgnoreNonReviewTransaction_returnsConflict() {
        webhookService.processWebhook(inbound(4, "500000", invoiceRf));
        Long matchedId = txId(4);

        assertThatThrownBy(() -> reconciliationService.resolve(matchedId, adminUserId,
                new ResolveRequest(PaymentTargetType.INVOICE, invoiceId, "note")))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> reconciliationService.ignore(matchedId, adminUserId, new IgnoreRequest("note")))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void ignore_setsIgnoredWithNoteAndAudit_andCannotBeIgnoredTwice() {
        Long txId = needsReview(5, "123000", "chuyen nham");

        BankTransactionResponse result = reconciliationService.ignore(txId, adminUserId,
                new IgnoreRequest("Giao dich khong lien quan thu phi"));

        assertThat(result.status()).isEqualTo(BankTransactionStatus.IGNORED);
        assertThat(result.reviewNote()).isEqualTo("Giao dich khong lien quan thu phi");
        assertThat(auditCount("IGNORE_BANK_TRANSACTION", txId)).isEqualTo(1L);
        assertThatThrownBy(() -> reconciliationService.ignore(txId, adminUserId, new IgnoreRequest("again")))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void userToken_isForbiddenOnAllReconciliationEndpoints() throws Exception {
        Long txId = needsReview(8, "500000", "no code");
        String userToken = portalToken(residentId);

        mockMvc.perform(get("/api/admin/reconciliation/transactions").header(AUTH, "Bearer " + userToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/reconciliation/transactions/" + txId + "/resolve")
                        .header(AUTH, "Bearer " + userToken).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetType\":\"INVOICE\",\"targetId\":" + invoiceId + ",\"reviewNote\":\"x\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/reconciliation/transactions/" + txId + "/ignore")
                        .header(AUTH, "Bearer " + userToken).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reviewNote\":\"x\"}"))
                .andExpect(status().isForbidden());

        assertThat(txStatus(txId)).isEqualTo(BankTransactionStatus.NEEDS_REVIEW);
    }

    @Test
    void userOfAnotherHousehold_creatingQrForThisHousehold_getsNotFound() throws Exception {
        String strangerToken = portalToken(otherHouseholdContext().residentId());

        mockMvc.perform(post("/api/portal/bills/" + standaloneBillId + "/qr").header(AUTH, "Bearer " + strangerToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/portal/invoices/" + invoiceId + "/qr").header(AUTH, "Bearer " + strangerToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void unknownTransaction_returnsNotFound() {
        assertThatThrownBy(() -> reconciliationService.ignore(999_999_999L, adminUserId, new IgnoreRequest("x")))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void list_filtersByStatusAndTransactionDate() {
        Long reviewId = needsReview(6, "10000", "x");
        webhookService.processWebhook(inbound(7, "500000", invoiceRf));

        var needsReview = reconciliationService.listTransactions(
                BankTransactionStatus.NEEDS_REVIEW, null, null, PageRequest.of(0, 100)).getContent();
        assertThat(needsReview).allMatch(r -> r.status() == BankTransactionStatus.NEEDS_REVIEW);
        assertThat(needsReview).extracting(BankTransactionResponse::id).contains(reviewId);

        // Fixture transactions are dated 2026-12-01 (Asia/Ho_Chi_Minh).
        var onDay = reconciliationService.listTransactions(
                null, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 1), PageRequest.of(0, 100)).getContent();
        assertThat(onDay).extracting(BankTransactionResponse::id).contains(reviewId, txId(7));

        var dayAfter = reconciliationService.listTransactions(
                null, LocalDate.of(2026, 12, 2), null, PageRequest.of(0, 100)).getContent();
        assertThat(dayAfter).extracting(BankTransactionResponse::id).doesNotContain(reviewId);
    }

    private Long needsReview(long idOffset, String amount, String content) {
        webhookService.processWebhook(inbound(idOffset, amount, content));
        Long id = txId(idOffset);
        assertThat(txStatus(id)).isEqualTo(BankTransactionStatus.NEEDS_REVIEW);
        return id;
    }

    private Long txId(long idOffset) {
        return bankTransactionRepository
                .findByProviderAndProviderTransactionId("SEPAY", String.valueOf(TX_ID_BASE + idOffset))
                .orElseThrow().getId();
    }

    private BankTransactionStatus txStatus(Long txId) {
        return bankTransactionRepository.findById(txId).orElseThrow().getStatus();
    }

    private Long auditCount(String action, Long txId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_logs WHERE action = ? AND entity_id = ?", Long.class, action, txId);
    }
}
