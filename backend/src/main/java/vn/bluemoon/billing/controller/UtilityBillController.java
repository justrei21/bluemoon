package vn.bluemoon.billing.controller;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.bluemoon.billing.dto.BillResponse;
import vn.bluemoon.billing.dto.UtilityBatchPreviewResponse;
import vn.bluemoon.billing.dto.UtilityBillBatchRequest;
import vn.bluemoon.billing.dto.UtilityBillSingleRequest;
import vn.bluemoon.billing.service.UtilityBillService;
import vn.bluemoon.common.dto.ApiResponse;
import vn.bluemoon.security.AuthPrincipal;

@RestController
@RequestMapping("/api/utility-bills")
@PreAuthorize("hasRole('ADMIN')")
public class UtilityBillController {

    private final UtilityBillService utilityBillService;

    public UtilityBillController(UtilityBillService utilityBillService) {
        this.utilityBillService = utilityBillService;
    }

    @PostMapping("/preview")
    public ApiResponse<UtilityBatchPreviewResponse> previewBatch(
            @Valid @RequestBody UtilityBillBatchRequest request) {
        return ApiResponse.ok(utilityBillService.preview(request));
    }

    @PostMapping("/batch")
    public ResponseEntity<ApiResponse<java.util.List<BillResponse>>> createBatch(
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody UtilityBillBatchRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(utilityBillService.createBatch(request, principal.userId())));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<BillResponse>> createSingle(
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody UtilityBillSingleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(utilityBillService.createSingle(request, principal.userId())));
    }
}
