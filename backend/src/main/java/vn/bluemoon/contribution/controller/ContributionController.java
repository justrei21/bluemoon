package vn.bluemoon.contribution.controller;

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
import vn.bluemoon.common.dto.ApiResponse;
import vn.bluemoon.contribution.dto.ContributionCreateRequest;
import vn.bluemoon.contribution.dto.ContributionResponse;
import vn.bluemoon.contribution.entity.ContributionStatus;
import vn.bluemoon.contribution.dto.ContributionRecordResponse;
import vn.bluemoon.contribution.dto.RecordContributionRequest;
import vn.bluemoon.contribution.service.ContributionPaymentService;
import vn.bluemoon.contribution.service.ContributionService;
import vn.bluemoon.security.AuthPrincipal;

@RestController
@RequestMapping("/api/contributions")
@PreAuthorize("hasRole('ADMIN')")
public class ContributionController {

    private final ContributionService service;
    private final ContributionPaymentService paymentService;

    public ContributionController(ContributionService service,
                                   ContributionPaymentService paymentService) {
        this.service = service;
        this.paymentService = paymentService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<ContributionResponse>>> list(
            @RequestParam(required = false) ContributionStatus status) {
        return ResponseEntity.ok(ApiResponse.ok(service.listByStatus(status)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ContributionResponse>> get(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(service.get(id)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ContributionResponse>> create(
            @Valid @RequestBody ContributionCreateRequest req,
            @AuthenticationPrincipal AuthPrincipal principal) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(service.create(req, principal.userId())));
    }

    @PostMapping("/{id}/close")
    public ResponseEntity<ApiResponse<ContributionResponse>> close(
            @PathVariable Long id,
            @AuthenticationPrincipal AuthPrincipal principal) {
        return ResponseEntity.ok(ApiResponse.ok(service.close(id, principal.userId())));
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<ApiResponse<ContributionResponse>> cancel(
            @PathVariable Long id,
            @AuthenticationPrincipal AuthPrincipal principal) {
        return ResponseEntity.ok(ApiResponse.ok(service.cancel(id, principal.userId())));
    }

    @GetMapping("/{id}/records")
    public ResponseEntity<ApiResponse<List<ContributionRecordResponse>>> listRecords(
            @PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(paymentService.listRecords(id)));
    }

    @PostMapping("/{id}/record-payment")
    public ResponseEntity<ApiResponse<ContributionRecordResponse>> recordPayment(
            @PathVariable Long id,
            @Valid @RequestBody RecordContributionRequest req,
            @AuthenticationPrincipal AuthPrincipal principal) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(paymentService.record(id, req, principal.userId())));
    }
}
