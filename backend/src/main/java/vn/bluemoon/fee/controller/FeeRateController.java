package vn.bluemoon.fee.controller;

import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.common.dto.ApiResponse;
import vn.bluemoon.common.dto.PageResponse;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.fee.dto.CreateFeeRateRequest;
import vn.bluemoon.fee.dto.FeeRateResponse;
import vn.bluemoon.fee.dto.FeeTypeResponse;
import vn.bluemoon.fee.entity.FeeTypeCode;
import vn.bluemoon.fee.service.FeeRateService;
import vn.bluemoon.security.AuthPrincipal;

@RestController
@RequestMapping("/api/fee-units")
@PreAuthorize("hasRole('ADMIN')")
public class FeeRateController {

    private final FeeRateService feeRateService;

    public FeeRateController(FeeRateService feeRateService) {
        this.feeRateService = feeRateService;
    }

    @GetMapping("/types")
    public ApiResponse<List<FeeTypeResponse>> listFeeTypes() {
        return ApiResponse.ok(feeRateService.listFeeTypes());
    }

    @GetMapping("/rates")
    public ApiResponse<PageResponse<FeeRateResponse>> listFeeRates(
            @RequestParam(required = false) FeeTypeCode feeTypeCode,
            @RequestParam(required = false) ApartmentType apartmentType,
            @RequestParam(required = false) LocalDate effectiveAt,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "effectiveFrom,DESC") String sort) {
        Pageable pageable = buildPageable(page, size, sort);
        return ApiResponse.ok(
                PageResponse.from(feeRateService.listFeeRates(
                        feeTypeCode, apartmentType, effectiveAt, pageable)));
    }

    @PostMapping("/rates")
    public ResponseEntity<ApiResponse<FeeRateResponse>> createFeeRate(
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody CreateFeeRateRequest request) {
        FeeRateResponse response = feeRateService.createFeeRate(principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Fee rate created successfully"));
    }

    private Pageable buildPageable(int page, int size, String sort) {
        if (page < 0 || size < 1 || size > PageResponse.MAX_SIZE) {
            throw new BusinessRuleException("Invalid pagination parameters");
        }
        String[] parts = sort.split(",", -1);
        if (parts.length > 2 || parts[0].isBlank()) {
            throw new BusinessRuleException("Invalid sort parameter");
        }
        String property = switch (parts[0].trim().toLowerCase(Locale.ROOT)) {
            case "id" -> "id";
            case "effectivefrom" -> "effectiveFrom";
            case "unitprice" -> "unitPrice";
            case "createdat" -> "createdAt";
            default -> throw new BusinessRuleException("Invalid sort property");
        };
        Sort.Direction direction = Sort.Direction.DESC;
        if (parts.length == 2) {
            try {
                direction = Sort.Direction.fromString(parts[1].trim());
            } catch (IllegalArgumentException ex) {
                throw new BusinessRuleException("Invalid sort direction");
            }
        }
        return PageRequest.of(page, size, Sort.by(direction, property));
    }
}
