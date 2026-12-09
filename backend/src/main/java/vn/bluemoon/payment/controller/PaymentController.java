package vn.bluemoon.payment.controller;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.bluemoon.common.dto.ApiResponse;
import vn.bluemoon.payment.dto.MarkPaidRequest;
import vn.bluemoon.payment.dto.PaymentReceiptResponse;
import vn.bluemoon.payment.service.PaymentService;
import vn.bluemoon.security.AuthPrincipal;

@RestController
@RequestMapping("/api/payments")
@PreAuthorize("hasRole('ADMIN')")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/invoices/{id}/mark-paid")
    public ResponseEntity<ApiResponse<PaymentReceiptResponse>> markInvoicePaid(
            @PathVariable Long id,
            @Valid @RequestBody MarkPaidRequest request,
            @AuthenticationPrincipal AuthPrincipal principal) {
        PaymentReceiptResponse receipt = paymentService.markInvoicePaid(id, request, principal.userId());
        return ResponseEntity.ok(ApiResponse.ok(receipt, "Invoice paid successfully"));
    }

    @PostMapping("/bills/{id}/mark-paid")
    public ResponseEntity<ApiResponse<PaymentReceiptResponse>> markBillPaid(
            @PathVariable Long id,
            @Valid @RequestBody MarkPaidRequest request,
            @AuthenticationPrincipal AuthPrincipal principal) {
        PaymentReceiptResponse receipt = paymentService.markBillPaid(id, request, principal.userId());
        return ResponseEntity.ok(ApiResponse.ok(receipt, "Bill paid successfully"));
    }
}
