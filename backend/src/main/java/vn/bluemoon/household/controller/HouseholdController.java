package vn.bluemoon.household.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
import vn.bluemoon.common.dto.ApiResponse;
import vn.bluemoon.common.dto.PageResponse;
import vn.bluemoon.household.dto.ChangeHouseholdHeadRequest;
import vn.bluemoon.household.dto.CreateHouseholdRequest;
import vn.bluemoon.household.dto.EndHouseholdRequest;
import vn.bluemoon.household.dto.HouseholdDetailResponse;
import vn.bluemoon.household.dto.HouseholdResponse;
import vn.bluemoon.household.dto.UpdateHouseholdRequest;
import vn.bluemoon.household.entity.HouseholdStatus;
import vn.bluemoon.household.service.HouseholdService;
import vn.bluemoon.security.AuthPrincipal;

/**
 * Administrative household management endpoints protected by both
 * {@code SecurityFilterChain} and class-level {@code @PreAuthorize("hasRole('ADMIN')")}.
 */
@RestController
@RequestMapping("/api/admin/households")
@PreAuthorize("hasRole('ADMIN')")
@Validated
public class HouseholdController {

    private final HouseholdService householdService;

    public HouseholdController(HouseholdService householdService) {
        this.householdService = householdService;
    }

    @GetMapping
    public ApiResponse<PageResponse<HouseholdResponse>> listHouseholds(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) @Size(max = 100) String sort,
            @RequestParam(required = false) @Min(1) Long apartmentId,
            @RequestParam(required = false) HouseholdStatus status,
            @RequestParam(required = false) @Size(max = 100) String keyword) {
        return ApiResponse.ok(householdService.listHouseholds(
                apartmentId, status, keyword, page, size, sort));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<HouseholdDetailResponse>> createHousehold(
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody CreateHouseholdRequest request) {
        HouseholdDetailResponse created = householdService.createHousehold(principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(created, "Household created successfully"));
    }

    @GetMapping("/{id}")
    public ApiResponse<HouseholdDetailResponse> getHouseholdById(@PathVariable @Min(1) Long id) {
        return ApiResponse.ok(householdService.getHouseholdById(id));
    }

    @PutMapping("/{id}")
    public ApiResponse<HouseholdResponse> updateHousehold(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable @Min(1) Long id,
            @Valid @RequestBody UpdateHouseholdRequest request) {
        return ApiResponse.ok(
                householdService.updateHousehold(principal.userId(), id, request),
                "Household updated successfully");
    }

    @PutMapping("/{id}/head")
    public ApiResponse<HouseholdDetailResponse> changeHouseholdHead(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable @Min(1) Long id,
            @Valid @RequestBody ChangeHouseholdHeadRequest request) {
        return ApiResponse.ok(
                householdService.changeHouseholdHead(principal.userId(), id, request),
                "Household head updated successfully");
    }

    @PutMapping("/{id}/end")
    public ApiResponse<HouseholdDetailResponse> endHousehold(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable @Min(1) Long id,
            @Valid @RequestBody EndHouseholdRequest request) {
        return ApiResponse.ok(
                householdService.endHousehold(principal.userId(), id, request),
                "Household ended successfully");
    }
}
