package vn.bluemoon.sepay.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDate;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.bluemoon.common.dto.ApiResponse;
import vn.bluemoon.common.dto.PageResponse;
import vn.bluemoon.security.AuthPrincipal;
import vn.bluemoon.sepay.dto.BankTransactionResponse;
import vn.bluemoon.sepay.dto.IgnoreRequest;
import vn.bluemoon.sepay.dto.ResolveRequest;
import vn.bluemoon.sepay.entity.BankTransactionStatus;
import vn.bluemoon.sepay.service.ReconciliationService;

@RestController
@RequestMapping("/api/admin/reconciliation")
@PreAuthorize("hasRole('ADMIN')")
@Validated
public class AdminReconciliationController {

    private final ReconciliationService reconciliationService;

    public AdminReconciliationController(ReconciliationService reconciliationService) {
        this.reconciliationService = reconciliationService;
    }

    @GetMapping("/transactions")
    public ApiResponse<PageResponse<BankTransactionResponse>> listTransactions(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) BankTransactionStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        return ApiResponse.ok(PageResponse.from(
                reconciliationService.listTransactions(status, fromDate, toDate, PageRequest.of(page, size))));
    }

    @PostMapping("/transactions/{id}/resolve")
    public ApiResponse<BankTransactionResponse> resolveTransaction(
            @PathVariable @Min(1) Long id,
            @RequestBody @Valid ResolveRequest request,
            @AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.ok(reconciliationService.resolve(id, principal.userId(), request));
    }

    @PostMapping("/transactions/{id}/ignore")
    public ApiResponse<BankTransactionResponse> ignoreTransaction(
            @PathVariable @Min(1) Long id,
            @RequestBody @Valid IgnoreRequest request,
            @AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.ok(reconciliationService.ignore(id, principal.userId(), request));
    }
}
