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
import vn.bluemoon.resident.dto.ConvertPermanentRequest;
import vn.bluemoon.resident.dto.CreateTemporaryAbsenceRequest;
import vn.bluemoon.resident.dto.CreateTemporaryResidenceRequest;
import vn.bluemoon.resident.dto.TemporaryAbsenceResponse;
import vn.bluemoon.resident.dto.TemporaryResidenceResponse;
import vn.bluemoon.resident.entity.TemporaryStayStatus;
import vn.bluemoon.resident.service.TemporaryAbsenceService;
import vn.bluemoon.resident.service.TemporaryResidenceService;
import vn.bluemoon.security.AuthPrincipal;

/**
 * Administrative temporary residence and temporary absence endpoints protected by both
 * {@code SecurityFilterChain} and class-level {@code @PreAuthorize("hasRole('ADMIN')")}.
 */
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
@Validated
public class TemporaryStayController {

    private final TemporaryResidenceService temporaryResidenceService;
    private final TemporaryAbsenceService temporaryAbsenceService;

    public TemporaryStayController(
            TemporaryResidenceService temporaryResidenceService,
            TemporaryAbsenceService temporaryAbsenceService) {
        this.temporaryResidenceService = temporaryResidenceService;
        this.temporaryAbsenceService = temporaryAbsenceService;
    }

    @GetMapping("/temporary-residences")
    public ApiResponse<PageResponse<TemporaryResidenceResponse>> listTemporaryResidences(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) @Size(max = 100) String sort,
            @RequestParam(required = false) @Min(1) Long residentId,
            @RequestParam(required = false) @Min(1) Long householdId,
            @RequestParam(required = false) @Min(1) Long apartmentId,
            @RequestParam(required = false) TemporaryStayStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) @Size(max = 150) String keyword) {
        return ApiResponse.ok(temporaryResidenceService.listTemporaryResidences(
                residentId, householdId, apartmentId, status, fromDate, toDate, keyword, page, size, sort));
    }

    @PostMapping("/temporary-residences")
    public ResponseEntity<ApiResponse<TemporaryResidenceResponse>> createTemporaryResidence(
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody CreateTemporaryResidenceRequest request) {
        TemporaryResidenceResponse created =
                temporaryResidenceService.createTemporaryResidence(principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(created, "Temporary residence registered successfully"));
    }

    @PutMapping("/temporary-residences/{id}/end")
    public ApiResponse<TemporaryResidenceResponse> endTemporaryResidence(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable @Min(1) Long id) {
        return ApiResponse.ok(
                temporaryResidenceService.endTemporaryResidence(principal.userId(), id),
                "Temporary residence ended successfully");
    }

    @PutMapping("/temporary-residences/{id}/cancel")
    public ApiResponse<TemporaryResidenceResponse> cancelTemporaryResidence(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable @Min(1) Long id) {
        return ApiResponse.ok(
                temporaryResidenceService.cancelTemporaryResidence(principal.userId(), id),
                "Temporary residence cancelled successfully");
    }

    @PostMapping("/temporary-residences/{id}/convert-permanent")
    public ApiResponse<TemporaryResidenceResponse> convertTemporaryResidenceToPermanent(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable @Min(1) Long id,
            @Valid @RequestBody ConvertPermanentRequest request) {
        return ApiResponse.ok(
                temporaryResidenceService.convertToPermanent(principal.userId(), id, request),
                "Resident converted to permanent successfully");
    }

    @GetMapping("/temporary-absences")
    public ApiResponse<PageResponse<TemporaryAbsenceResponse>> listTemporaryAbsences(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) @Size(max = 100) String sort,
            @RequestParam(required = false) @Min(1) Long residentId,
            @RequestParam(required = false) @Min(1) Long householdId,
            @RequestParam(required = false) @Min(1) Long apartmentId,
            @RequestParam(required = false) TemporaryStayStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) @Size(max = 150) String keyword) {
        return ApiResponse.ok(temporaryAbsenceService.listTemporaryAbsences(
                residentId, householdId, apartmentId, status, fromDate, toDate, keyword, page, size, sort));
    }

    @PostMapping("/temporary-absences")
    public ResponseEntity<ApiResponse<TemporaryAbsenceResponse>> createTemporaryAbsence(
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody CreateTemporaryAbsenceRequest request) {
        TemporaryAbsenceResponse created =
                temporaryAbsenceService.createTemporaryAbsence(principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(created, "Temporary absence registered successfully"));
    }

    @PutMapping("/temporary-absences/{id}/end")
    public ApiResponse<TemporaryAbsenceResponse> endTemporaryAbsence(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable @Min(1) Long id) {
        return ApiResponse.ok(
                temporaryAbsenceService.endTemporaryAbsence(principal.userId(), id),
                "Temporary absence ended successfully");
    }

    @PutMapping("/temporary-absences/{id}/cancel")
    public ApiResponse<TemporaryAbsenceResponse> cancelTemporaryAbsence(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable @Min(1) Long id) {
        return ApiResponse.ok(
                temporaryAbsenceService.cancelTemporaryAbsence(principal.userId(), id),
                "Temporary absence cancelled successfully");
    }
}
