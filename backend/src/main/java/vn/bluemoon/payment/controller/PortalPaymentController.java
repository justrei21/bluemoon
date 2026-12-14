package vn.bluemoon.payment.controller;

import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.bluemoon.common.dto.ApiResponse;
import vn.bluemoon.payment.dto.PaymentReceiptResponse;
import vn.bluemoon.payment.service.PortalPaymentService;
import vn.bluemoon.security.AuthPrincipal;

@RestController
@RequestMapping("/api/portal/payments")
@PreAuthorize("hasRole('USER')")
public class PortalPaymentController {

    private final PortalPaymentService service;

    public PortalPaymentController(PortalPaymentService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<List<PaymentReceiptResponse>> list(
            @AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.ok(service.list(principal.userId()));
    }
}
