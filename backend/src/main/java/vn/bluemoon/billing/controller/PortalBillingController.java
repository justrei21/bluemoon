package vn.bluemoon.billing.controller;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.bluemoon.billing.dto.BillResponse;
import vn.bluemoon.billing.dto.InvoiceResponse;
import vn.bluemoon.billing.dto.PortalBillingSummaryResponse;
import vn.bluemoon.billing.entity.BillStatus;
import vn.bluemoon.billing.entity.InvoiceStatus;
import vn.bluemoon.billing.service.PortalBillingService;
import vn.bluemoon.common.dto.ApiResponse;
import vn.bluemoon.common.dto.PageResponse;
import vn.bluemoon.security.AuthPrincipal;

@RestController
@RequestMapping("/api/portal")
@PreAuthorize("hasRole('USER')")
public class PortalBillingController {

    private final PortalBillingService service;

    public PortalBillingController(PortalBillingService service) {
        this.service = service;
    }

    @GetMapping("/billing-summary")
    public ApiResponse<PortalBillingSummaryResponse> summary(
            @AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.ok(service.summary(principal.userId()));
    }

    @GetMapping("/bills")
    public ApiResponse<PageResponse<BillResponse>> bills(
            @AuthenticationPrincipal AuthPrincipal principal,
            @RequestParam(required = false) BillStatus status,
            @RequestParam(required = false) Short year,
            @RequestParam(required = false) Byte month,
            @PageableDefault(size = 20) Pageable pageable) {
        Page<BillResponse> page = service.listBills(principal.userId(), status, year, month, pageable);
        return ApiResponse.ok(PageResponse.from(page));
    }

    @GetMapping("/bills/{id}")
    public ApiResponse<BillResponse> bill(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable Long id) {
        return ApiResponse.ok(service.getBill(principal.userId(), id));
    }

    @GetMapping("/invoices")
    public ApiResponse<Object> invoices(
            @AuthenticationPrincipal AuthPrincipal principal,
            @RequestParam(required = false) InvoiceStatus status) {
        return ApiResponse.ok(service.listInvoices(principal.userId(), status));
    }

    @GetMapping("/invoices/{id}")
    public ApiResponse<InvoiceResponse> invoice(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable Long id) {
        return ApiResponse.ok(service.getInvoice(principal.userId(), id));
    }
}
