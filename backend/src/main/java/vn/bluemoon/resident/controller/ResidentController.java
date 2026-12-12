package vn.bluemoon.resident.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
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
import vn.bluemoon.resident.dto.CreateResidentRequest;
import vn.bluemoon.resident.dto.RecordResidencyChangeRequest;
import vn.bluemoon.resident.dto.ResidencyChangeResponse;
import vn.bluemoon.resident.dto.ResidentResponse;
import vn.bluemoon.resident.dto.UpdateResidentRequest;
import vn.bluemoon.resident.entity.ResidenceType;
import vn.bluemoon.resident.entity.ResidencyChangeType;
import vn.bluemoon.resident.entity.ResidentStatus;
import vn.bluemoon.resident.service.ResidencyChangeService;
import vn.bluemoon.resident.service.ResidentService;
import vn.bluemoon.security.AuthPrincipal;

/**
 * Administrative resident and residency-change endpoints protected by both
 * {@code SecurityFilterChain} and class-level {@code @PreAuthorize("hasRole('ADMIN')")}.
 */
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
@Validated
public class ResidentController {

    private final ResidentService residentService;
    private final ResidencyChangeService residencyChangeService;

    public ResidentController(
            ResidentService residentService,
            ResidencyChangeService residencyChangeService) {
        this.residentService = residentService;
        this.residencyChangeService = residencyChangeService;
    }

    @GetMapping("/residents")
    public ApiResponse<PageResponse<ResidentResponse>> listResidents(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) @Size(max = 100) String sort,
            @RequestParam(required = false) @Size(max = 150) String keyword,
            @RequestParam(required = false) @Size(max = 30) String identityNumber,
            @RequestParam(required = false) @Min(1) Long householdId,
            @RequestParam(required = false) @Size(max = 20) String apartmentCode,
            @RequestParam(required = false) ResidenceType residenceType,
            @RequestParam(required = false) ResidentStatus status) {
        return ApiResponse.ok(residentService.listResidents(
                keyword, identityNumber, householdId, apartmentCode, residenceType, status, page, size, sort));
    }

    @PostMapping("/residents")
    public ResponseEntity<ApiResponse<ResidentResponse>> createResident(
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody CreateResidentRequest request) {
        ResidentResponse created = residentService.createResident(principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(created, "Resident created successfully"));
    }

    @GetMapping("/residents/{id}")
    public ApiResponse<ResidentResponse> getResidentById(@PathVariable @Min(1) Long id) {
        return ApiResponse.ok(residentService.getResidentById(id));
    }

    @PutMapping("/residents/{id}")
    public ApiResponse<ResidentResponse> updateResident(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable @Min(1) Long id,
            @Valid @RequestBody UpdateResidentRequest request) {
        return ApiResponse.ok(
                residentService.updateResident(principal.userId(), id, request),
                "Resident updated successfully");
    }

    @DeleteMapping("/residents/{id}")
    public ApiResponse<Void> softDeleteResident(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable @Min(1) Long id) {
        residentService.softDeleteResident(principal.userId(), id);
        return ApiResponse.okMessage("Resident deleted successfully");
    }

    @GetMapping("/residency-changes")
    public ApiResponse<PageResponse<ResidencyChangeResponse>> listResidencyChanges(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) @Size(max = 100) String sort,
            @RequestParam(required = false) @Min(1) Long residentId,
            @RequestParam(required = false) @Min(1) Long householdId,
            @RequestParam(required = false) @Min(1) Long apartmentId,
            @RequestParam(required = false) ResidencyChangeType type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        return ApiResponse.ok(residencyChangeService.listResidencyChanges(
                residentId, householdId, apartmentId, type, fromDate, toDate, page, size, sort));
    }

    @PostMapping("/residency-changes")
    public ResponseEntity<ApiResponse<ResidencyChangeResponse>> recordResidencyChange(
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody RecordResidencyChangeRequest request) {
        ResidencyChangeResponse recorded = residencyChangeService.recordResidencyChange(principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(recorded, "Residency change recorded successfully"));
    }
}
