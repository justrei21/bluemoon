package vn.bluemoon.billing.controller;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.bluemoon.billing.dto.InvoiceCancelRequest;
import vn.bluemoon.billing.dto.InvoiceCreateRequest;
import vn.bluemoon.billing.dto.InvoiceResponse;
import vn.bluemoon.billing.service.InvoiceService;
import vn.bluemoon.common.dto.ApiResponse;
import vn.bluemoon.security.AuthPrincipal;

@RestController
@RequestMapping("/api/invoices")
@PreAuthorize("hasRole('ADMIN')")
public class InvoiceController {

    private final InvoiceService invoiceService;

    public InvoiceController(InvoiceService invoiceService) {
        this.invoiceService = invoiceService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<InvoiceResponse>> createInvoice(
            @Valid @RequestBody InvoiceCreateRequest request,
            @AuthenticationPrincipal AuthPrincipal principal) {
        InvoiceResponse response = invoiceService.createInvoice(request, principal.userId());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(response));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<InvoiceResponse>> getInvoice(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(invoiceService.getInvoice(id)));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<InvoiceResponse>>> listByHousehold(
            @RequestParam Long householdId) {
        return ResponseEntity.ok(ApiResponse.ok(invoiceService.listByHousehold(householdId)));
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<ApiResponse<InvoiceResponse>> cancelInvoice(
            @PathVariable Long id,
            @Valid @RequestBody InvoiceCancelRequest request,
            @AuthenticationPrincipal AuthPrincipal principal) {
        InvoiceResponse response = invoiceService.cancelInvoice(id, request, principal.userId());
        return ResponseEntity.ok(ApiResponse.ok(response));
    }
}
