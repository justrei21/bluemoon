package vn.bluemoon.sepay;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import vn.bluemoon.common.exception.ConflictException;
import vn.bluemoon.common.exception.ResourceNotFoundException;
import vn.bluemoon.sepay.dto.ContributionQrRequest;
import vn.bluemoon.sepay.dto.PaymentTargetType;
import vn.bluemoon.sepay.dto.QrResponse;
import vn.bluemoon.sepay.service.QrCodeService;

/** Portal QR generation: ownership, state rules, RF reuse and contribution idempotency. */
@AutoConfigureMockMvc
class PortalQrIT extends AbstractSePayIT {

    @Autowired private QrCodeService qrCodeService;
    @Autowired private MockMvc mockMvc;

    @Test
    void billQr_returnsContractFieldsAndKeepsExistingRfCode() {
        QrResponse first = qrCodeService.generateForBill(standaloneBillId, ownContext());
        QrResponse second = qrCodeService.generateForBill(standaloneBillId, ownContext());

        assertThat(first.targetType()).isEqualTo(PaymentTargetType.BILL);
        assertThat(first.targetId()).isEqualTo(standaloneBillId);
        assertThat(first.amount()).isEqualByComparingTo("70000");
        assertThat(first.paymentReferenceCode()).isEqualTo(standaloneBillRf);
        assertThat(first.bankCode()).isEqualTo("TESTBANK");
        assertThat(first.accountNumber()).isEqualTo(RECEIVING_ACCOUNT);
        assertThat(first.status()).isEqualTo("UNPAID");
        assertThat(first.qrCodeUrl())
                .startsWith("https://img.vietqr.io/image/TESTBANK-0000000000-compact.png?amount=70000&addInfo=")
                .contains(standaloneBillRf);
        assertThat(second.paymentReferenceCode()).isEqualTo(first.paymentReferenceCode());
    }

    @Test
    void billInsideActiveInvoice_returnsConflict() {
        assertThatThrownBy(() -> qrCodeService.generateForBill(billInInvoiceId, ownContext()))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void invoiceQr_reusesInvoiceRfCode_andPaidInvoiceIsConflict() {
        QrResponse qr = qrCodeService.generateForInvoice(invoiceId, ownContext());
        assertThat(qr.paymentReferenceCode()).isEqualTo(invoiceRf);
        assertThat(qr.amount()).isEqualByComparingTo("500000");

        jdbcTemplate.update("UPDATE invoices SET status = 'PAID' WHERE id = ?", invoiceId);
        assertThatThrownBy(() -> qrCodeService.generateForInvoice(invoiceId, ownContext()))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void otherHousehold_cannotGenerateQrForBillOrInvoice() {
        var stranger = otherHouseholdContext();

        assertThatThrownBy(() -> qrCodeService.generateForBill(standaloneBillId, stranger))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> qrCodeService.generateForInvoice(invoiceId, stranger))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void contributionQr_idempotencyKeyReplaysSameRecord_andMisuseIsConflict() {
        var request = new ContributionQrRequest(new BigDecimal("200000"), "Nguyen Van A", "key-1");
        QrResponse first = qrCodeService.generateForContribution(campaignId, request, ownContext());
        QrResponse replay = qrCodeService.generateForContribution(campaignId, request, ownContext());

        assertThat(first.targetType()).isEqualTo(PaymentTargetType.CONTRIBUTION);
        assertThat(first.status()).isEqualTo("PENDING");
        assertThat(replay.targetId()).isEqualTo(first.targetId());
        assertThat(replay.paymentReferenceCode()).isEqualTo(first.paymentReferenceCode());

        assertThatThrownBy(() -> qrCodeService.generateForContribution(campaignId,
                new ContributionQrRequest(new BigDecimal("300000"), null, "key-1"), ownContext()))
                .isInstanceOf(ConflictException.class);

        QrResponse withoutKey = qrCodeService.generateForContribution(campaignId,
                new ContributionQrRequest(new BigDecimal("200000"), null, null), ownContext());
        assertThat(withoutKey.targetId()).isNotEqualTo(first.targetId());
    }

    @Test
    void contributionQrOverHttp_returns201_rejectsUnknownFieldsAndTooSmallAmount() throws Exception {
        String token = portalToken(residentId);
        String url = "/api/portal/contributions/" + campaignId + "/qr";

        mockMvc.perform(post(url).header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amount\": 100000}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.targetType").value("CONTRIBUTION"))
                .andExpect(jsonPath("$.data.paymentReferenceCode").isNotEmpty());

        mockMvc.perform(post(url).header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amount\": 100000, \"householdId\": 1}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(url).header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amount\": 999}"))
                .andExpect(status().isBadRequest());
    }
}
