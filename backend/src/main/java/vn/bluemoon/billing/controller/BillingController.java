package vn.bluemoon.billing.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.bluemoon.billing.dto.BillResponse;
import vn.bluemoon.billing.dto.BillingGenerationResultResponse;
import vn.bluemoon.billing.dto.CancelBillRequest;
import vn.bluemoon.billing.dto.CollectionPeriodResponse;
import vn.bluemoon.billing.dto.GenerateBillingPeriodRequest;
import vn.bluemoon.billing.entity.BillStatus;
import vn.bluemoon.billing.service.BillingGenerationService;
import vn.bluemoon.billing.service.BillingService;
import vn.bluemoon.common.dto.ApiResponse;
import vn.bluemoon.common.dto.PageResponse;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.fee.entity.FeeTypeCode;
import vn.bluemoon.security.AuthPrincipal;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
@Validated
public class BillingController {

    private final BillingGenerationService billingGenerationService;
    private final BillingService billingService;

    public BillingController(
            BillingGenerationService billingGenerationService,
            BillingService billingService) {
        this.billingGenerationService = billingGenerationService;
        this.billingService = billingService;
    }

    @GetMapping("/collection-periods")
    public ApiResponse<PageResponse<CollectionPeriodResponse>> listCollectionPeriods(
            @RequestParam(required = false) @Min(2000) @Max(2100) Integer year,
            @RequestParam(required = false) @Min(1) @Max(12) Integer month,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "year,DESC") String sort) {
        Pageable pageable = buildPageable(page, size, sort, true);
        return ApiResponse.ok(PageResponse.from(
                billingService.listCollectionPeriods(
                        year == null ? null : year.shortValue(),
                        month == null ? null : month.byteValue(),
                        pageable)));
    }

    @PostMapping("/collection-periods/generate")
    public ApiResponse<BillingGenerationResultResponse> generateBillingPeriod(
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody GenerateBillingPeriodRequest request) {
        return ApiResponse.ok(billingGenerationService.generate(
                request.year(),
                request.month(),
                request.dueDate(),
                principal.userId()));
    }

    @GetMapping("/bills")
    public ApiResponse<PageResponse<BillResponse>> listBills(
            @RequestParam(required = false) @Min(1) Long collectionPeriodId,
            @RequestParam(required = false) @Min(2000) @Max(2100) Integer year,
            @RequestParam(required = false) @Min(1) @Max(12) Integer month,
            @RequestParam(required = false) FeeTypeCode feeTypeCode,
            @RequestParam(required = false) @Min(1) Long householdId,
            @RequestParam(required = false) @Min(1) Long apartmentId,
            @RequestParam(required = false) @Size(max = 20) String apartmentCode,
            @RequestParam(required = false) BillStatus status,
            @RequestParam(defaultValue = "false") boolean overdueOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "id,DESC") String sort) {
        Pageable pageable = buildPageable(page, size, sort, false);
        return ApiResponse.ok(PageResponse.from(billingService.listBills(
                collectionPeriodId,
                year == null ? null : year.shortValue(),
                month == null ? null : month.byteValue(),
                feeTypeCode,
                householdId,
                apartmentId,
                apartmentCode,
                status,
                overdueOnly,
                pageable)));
    }

    @GetMapping("/bills/{id}")
    public ApiResponse<BillResponse> getBill(@PathVariable @Min(1) Long id) {
        return ApiResponse.ok(billingService.getBill(id));
    }

    @PutMapping("/bills/{id}/cancel")
    public ApiResponse<BillResponse> cancelBill(
            @PathVariable @Min(1) Long id,
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody CancelBillRequest request) {
        return ApiResponse.ok(billingService.cancelBill(id, request.reason(), principal.userId()));
    }

    private Pageable buildPageable(int page, int size, String sort, boolean collectionPeriods) {
        if (page < 0 || size < 1 || size > PageResponse.MAX_SIZE) {
            throw new BusinessRuleException("Invalid pagination parameters");
        }
        String[] parts = sort.split(",", -1);
        if (parts.length > 2 || parts[0].isBlank()) {
            throw new BusinessRuleException("Invalid sort parameter");
        }

        String property = sortProperty(parts[0].trim().toLowerCase(Locale.ROOT), collectionPeriods);
        Sort.Direction direction = Sort.Direction.DESC;
        if (parts.length == 2) {
            try {
                direction = Sort.Direction.fromString(parts[1].trim());
            } catch (IllegalArgumentException exception) {
                throw new BusinessRuleException("Invalid sort direction", exception);
            }
        }
        Sort sortOrder = Sort.by(direction, property);
        if (collectionPeriods && "year".equals(property)) {
            sortOrder = sortOrder.and(Sort.by(direction, "month"));
        }
        return PageRequest.of(page, size, sortOrder);
    }

    private String sortProperty(String property, boolean collectionPeriods) {
        if (collectionPeriods) {
            return switch (property) {
                case "id" -> "id";
                case "year" -> "year";
                case "month" -> "month";
                case "duedate" -> "dueDate";
                case "createdat" -> "createdAt";
                default -> throw new BusinessRuleException("Invalid collection period sort property");
            };
        }
        return switch (property) {
            case "id" -> "id";
            case "amount" -> "amount";
            case "status" -> "status";
            case "duedate" -> "dueDate";
            case "apartmentcode" -> "apartmentCode";
            case "createdat" -> "createdAt";
            default -> throw new BusinessRuleException("Invalid bill sort property");
        };
    }
}
