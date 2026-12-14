package vn.bluemoon.complaint.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
import vn.bluemoon.complaint.dto.ComplaintResponse;
import vn.bluemoon.complaint.dto.CreateComplaintRequest;
import vn.bluemoon.complaint.entity.ComplaintStatus;
import vn.bluemoon.complaint.service.PortalComplaintService;
import vn.bluemoon.security.AuthPrincipal;

/**
 * Resident complaint endpoints (P3-01), protected by SecurityConfig and class-level PreAuthorize.
 */
@RestController
@RequestMapping("/api/portal/complaints")
@PreAuthorize("hasRole('USER')")
@Validated
public class PortalComplaintController {

    private final PortalComplaintService portalComplaintService;

    public PortalComplaintController(PortalComplaintService portalComplaintService) {
        this.portalComplaintService = portalComplaintService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ComplaintResponse>> create(
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody CreateComplaintRequest request) {
        ComplaintResponse created = portalComplaintService.create(principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(created));
    }

    @GetMapping
    public ApiResponse<PageResponse<ComplaintResponse>> listMine(
            @AuthenticationPrincipal AuthPrincipal principal,
            @RequestParam(required = false) ComplaintStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(portalComplaintService.listMine(principal.userId(), status, page, size));
    }

    @GetMapping("/{id}")
    public ApiResponse<ComplaintResponse> getMine(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable @Min(1) Long id) {
        return ApiResponse.ok(portalComplaintService.getMine(principal.userId(), id));
    }
}
