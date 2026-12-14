package vn.bluemoon.sepay.controller;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.bluemoon.common.dto.ApiResponse;
import vn.bluemoon.security.AuthPrincipal;
import vn.bluemoon.sepay.dto.ContributionQrRequest;
import vn.bluemoon.sepay.dto.QrResponse;
import vn.bluemoon.sepay.service.QrCodeService;
import vn.bluemoon.user.dto.PortalContext;
import vn.bluemoon.user.service.PortalContextService;

@RestController
@RequestMapping("/api/portal")
@PreAuthorize("hasRole('USER')")
public class PortalQrController {

    private final QrCodeService qrCodeService;
    private final PortalContextService portalContextService;

    public PortalQrController(QrCodeService qrCodeService, PortalContextService portalContextService) {
        this.qrCodeService = qrCodeService;
        this.portalContextService = portalContextService;
    }

    @PostMapping("/bills/{id}/qr")
    public ResponseEntity<ApiResponse<QrResponse>> generateBillQr(
            @PathVariable Long id,
            @AuthenticationPrincipal AuthPrincipal principal) {
        PortalContext ctx = portalContextService.resolve(principal.userId());
        QrResponse result = qrCodeService.generateForBill(id, ctx);
        return ResponseEntity.ok(ApiResponse.ok(result));
    }

    @PostMapping("/invoices/{id}/qr")
    public ResponseEntity<ApiResponse<QrResponse>> generateInvoiceQr(
            @PathVariable Long id,
            @AuthenticationPrincipal AuthPrincipal principal) {
        PortalContext ctx = portalContextService.resolve(principal.userId());
        QrResponse result = qrCodeService.generateForInvoice(id, ctx);
        return ResponseEntity.ok(ApiResponse.ok(result));
    }

    @PostMapping("/contributions/{id}/qr")
    public ResponseEntity<ApiResponse<QrResponse>> generateContributionQr(
            @PathVariable Long id,
            @RequestBody @Valid ContributionQrRequest request,
            @AuthenticationPrincipal AuthPrincipal principal) {
        PortalContext ctx = portalContextService.resolve(principal.userId());
        QrResponse result = qrCodeService.generateForContribution(id, request, ctx);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(result));
    }
}
