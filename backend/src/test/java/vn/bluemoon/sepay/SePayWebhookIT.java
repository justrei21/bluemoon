package vn.bluemoon.sepay;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import vn.bluemoon.sepay.controller.SePayWebhookController;
import vn.bluemoon.billing.entity.BillStatus;
import vn.bluemoon.billing.entity.InvoiceStatus;
import vn.bluemoon.billing.repository.BillRepository;
import vn.bluemoon.billing.repository.InvoiceRepository;
import vn.bluemoon.contribution.entity.ResidentContributionStatus;
import vn.bluemoon.contribution.repository.ContributionRepository;
import vn.bluemoon.contribution.repository.ResidentContributionRepository;
import vn.bluemoon.payment.entity.Payment;
import vn.bluemoon.payment.entity.PaymentMethod;
import vn.bluemoon.payment.repository.PaymentRepository;
import vn.bluemoon.sepay.dto.ContributionQrRequest;
import vn.bluemoon.sepay.dto.QrResponse;
import vn.bluemoon.sepay.entity.BankTransaction;
import vn.bluemoon.sepay.entity.BankTransactionStatus;
import vn.bluemoon.sepay.repository.BankTransactionRepository;
import vn.bluemoon.sepay.service.QrCodeService;
import vn.bluemoon.sepay.service.SePayWebhookService;

/** SPEC 2.4 auto-matching rules for the SePay webhook. */
class SePayWebhookIT extends AbstractSePayIT {

    @Autowired private SePayWebhookService webhookService;
    @Autowired private SePayWebhookController webhookController;
    @Autowired private QrCodeService qrCodeService;
    @Autowired private BankTransactionRepository bankTransactionRepository;
    @Autowired private InvoiceRepository invoiceRepository;
    @Autowired private BillRepository billRepository;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private ResidentContributionRepository residentContributionRepository;
    @Autowired private ContributionRepository contributionRepository;

    @Test
    void exactInvoiceTransfer_marksInvoiceAndAllChildBillsPaid() {
        webhookService.processWebhook(inbound(1, "500000", "BLUEMOON " + invoiceRf + " thanh toan"));

        BankTransaction tx = tx(1);
        assertThat(tx.getStatus()).isEqualTo(BankTransactionStatus.MATCHED);
        assertThat(tx.getMatchedReferenceCode()).isEqualTo(invoiceRf);
        assertThat(invoiceRepository.findById(invoiceId).orElseThrow().getStatus()).isEqualTo(InvoiceStatus.PAID);
        assertThat(billRepository.findById(billInInvoiceId).orElseThrow().getStatus()).isEqualTo(BillStatus.PAID);

        Payment payment = paymentRepository.findByInvoiceId(invoiceId).orElseThrow();
        assertThat(payment.getMethod()).isEqualTo(PaymentMethod.SEPAY);
        assertThat(payment.getAmount()).isEqualByComparingTo("500000");
        assertThat(payment.getBankTransactionId()).isEqualTo(tx.getId());
    }

    @Test
    void lowercaseRfCodeInContent_stillMatches() {
        webhookService.processWebhook(inbound(2, "70000", "ck " + standaloneBillRf.toLowerCase()));

        assertThat(tx(2).getStatus()).isEqualTo(BankTransactionStatus.MATCHED);
        assertThat(billRepository.findById(standaloneBillId).orElseThrow().getStatus()).isEqualTo(BillStatus.PAID);
        assertThat(paymentRepository.findByBillId(standaloneBillId)).isPresent();
    }

    @Test
    void contributionTransfer_marksPaidAndAddsToCampaignOnce() {
        QrResponse qr = qrCodeService.generateForContribution(
                campaignId, new ContributionQrRequest(new BigDecimal("150000"), null, "k-1"), ownContext());

        webhookService.processWebhook(inbound(3, "150000", qr.paymentReferenceCode()));
        webhookService.processWebhook(inbound(3, "150000", qr.paymentReferenceCode()));

        assertThat(tx(3).getStatus()).isEqualTo(BankTransactionStatus.MATCHED);
        assertThat(residentContributionRepository.findById(qr.targetId()).orElseThrow().getStatus())
                .isEqualTo(ResidentContributionStatus.PAID);
        assertThat(contributionRepository.findById(campaignId).orElseThrow().getCurrentAmount())
                .isEqualByComparingTo("150000");
    }

    @Test
    void wrongAmount_needsReviewAndNothingPaid() {
        webhookService.processWebhook(inbound(4, "100000", invoiceRf));

        assertThat(tx(4).getStatus()).isEqualTo(BankTransactionStatus.NEEDS_REVIEW);
        assertThat(invoiceRepository.findById(invoiceId).orElseThrow().getStatus()).isEqualTo(InvoiceStatus.UNPAID);
        assertThat(paymentRepository.findByInvoiceId(invoiceId)).isEmpty();
    }

    @Test
    void wrongReceivingAccount_needsReview() {
        webhookService.processWebhook(webhook(5, "in", "1111111111", "500000", invoiceRf));

        assertThat(tx(5).getStatus()).isEqualTo(BankTransactionStatus.NEEDS_REVIEW);
        assertThat(invoiceRepository.findById(invoiceId).orElseThrow().getStatus()).isEqualTo(InvoiceStatus.UNPAID);
    }

    @Test
    void outboundTransfer_isStoredAsNeedsReview() {
        webhookService.processWebhook(webhook(6, "out", RECEIVING_ACCOUNT, "500000", invoiceRf));

        assertThat(tx(6).getStatus()).isEqualTo(BankTransactionStatus.NEEDS_REVIEW);
        assertThat(invoiceRepository.findById(invoiceId).orElseThrow().getStatus()).isEqualTo(InvoiceStatus.UNPAID);
    }

    @Test
    void missingOrUnknownRfCode_needsReview() {
        webhookService.processWebhook(inbound(7, "500000", "chuyen tien phi thang 12"));
        webhookService.processWebhook(inbound(8, "500000", "RF" + "Z".repeat(20)));

        assertThat(tx(7).getStatus()).isEqualTo(BankTransactionStatus.NEEDS_REVIEW);
        assertThat(tx(8).getStatus()).isEqualTo(BankTransactionStatus.NEEDS_REVIEW);
    }

    @Test
    void secondPaymentForSameInvoice_needsReview() {
        webhookService.processWebhook(inbound(9, "500000", invoiceRf));
        webhookService.processWebhook(inbound(10, "500000", invoiceRf));

        assertThat(tx(9).getStatus()).isEqualTo(BankTransactionStatus.MATCHED);
        assertThat(tx(10).getStatus()).isEqualTo(BankTransactionStatus.NEEDS_REVIEW);
    }

    @Test
    void billRfWhileBillIsInActiveInvoice_needsReview() {
        webhookService.processWebhook(inbound(11, "300000", billInInvoiceRf));

        assertThat(tx(11).getStatus()).isEqualTo(BankTransactionStatus.NEEDS_REVIEW);
        assertThat(billRepository.findById(billInInvoiceId).orElseThrow().getStatus()).isEqualTo(BillStatus.UNPAID);
    }

    @Test
    void contributionTransferAfterCampaignClosed_needsReview() {
        QrResponse qr = qrCodeService.generateForContribution(
                campaignId, new ContributionQrRequest(new BigDecimal("50000"), null, null), ownContext());
        jdbcTemplate.update("UPDATE contributions SET status = 'CLOSED' WHERE id = ?", campaignId);

        webhookService.processWebhook(inbound(12, "50000", qr.paymentReferenceCode()));

        assertThat(tx(12).getStatus()).isEqualTo(BankTransactionStatus.NEEDS_REVIEW);
        assertThat(residentContributionRepository.findById(qr.targetId()).orElseThrow().getStatus())
                .isEqualTo(ResidentContributionStatus.PENDING);
    }

    @Test
    void duplicateDelivery_isStoredOnceAndPaysOnce() {
        webhookService.processWebhook(inbound(13, "500000", invoiceRf));
        webhookService.processWebhook(inbound(13, "500000", invoiceRf));

        Long rows = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM bank_transactions WHERE provider = 'SEPAY' AND provider_transaction_id = ?",
                Long.class, String.valueOf(TX_ID_BASE + 13));
        Long payments = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM payments WHERE invoice_id = ?", Long.class, invoiceId);
        assertThat(rows).isEqualTo(1L);
        assertThat(payments).isEqualTo(1L);
    }

    @Test
    void concurrentDeliveriesOfSameTransaction_createExactlyOneBankTransactionAndOnePayment() throws Exception {
        int threads = 5;
        var request = inbound(14, "500000", invoiceRf);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<ResponseEntity<Map<String, Object>>>> results = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                results.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return webhookController.receiveWebhook(request);
                }));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            for (Future<ResponseEntity<Map<String, Object>>> result : results) {
                ResponseEntity<Map<String, Object>> response = result.get(30, TimeUnit.SECONDS);
                assertThat(response.getStatusCode().value()).isEqualTo(200);
                assertThat(response.getBody()).containsEntry("success", true);
            }
        } finally {
            pool.shutdownNow();
        }

        Long rows = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM bank_transactions WHERE provider = 'SEPAY' AND provider_transaction_id = ?",
                Long.class, String.valueOf(TX_ID_BASE + 14));
        Long payments = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM payments WHERE invoice_id = ?", Long.class, invoiceId);
        assertThat(rows).isEqualTo(1L);
        assertThat(payments).isEqualTo(1L);
        assertThat(tx(14).getStatus()).isEqualTo(BankTransactionStatus.MATCHED);
        assertThat(invoiceRepository.findById(invoiceId).orElseThrow().getStatus()).isEqualTo(InvoiceStatus.PAID);
    }

    private BankTransaction tx(long idOffset) {
        return bankTransactionRepository
                .findByProviderAndProviderTransactionId("SEPAY", String.valueOf(TX_ID_BASE + idOffset))
                .orElseThrow();
    }
}
