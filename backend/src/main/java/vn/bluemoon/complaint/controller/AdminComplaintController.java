package vn.bluemoon.complaint.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.bluemoon.common.dto.ApiResponse;
import vn.bluemoon.common.dto.PageResponse;
import vn.bluemoon.complaint.dto.ComplaintResponse;
import vn.bluemoon.complaint.dto.UpdateComplaintRequest;
import vn.bluemoon.complaint.entity.ComplaintStatus;
import vn.bluemoon.complaint.service.AdminComplaintService;
import vn.bluemoon.security.AuthPrincipal;

/**
 * Administrative complaint endpoints (P3-01), protected by SecurityConfig and class-level PreAuthorize.
 */
@RestController
@RequestMapping("/api/admin/complaints")
@PreAuthorize("hasRole('ADMIN')")
@Validated
public class AdminComplaintController {

    private final AdminComplaintService adminComplaintService;

    public AdminComplaintController(AdminComplaintService adminComplaintService) {
        this.adminComplaintService = adminComplaintService;
    }

    @GetMapping
    public ApiResponse<PageResponse<ComplaintResponse>> list(
            @RequestParam(required = false) ComplaintStatus status,
            @RequestParam(required = false) @Size(max = 100) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(adminComplaintService.list(status, keyword, page, size));
    }

    @GetMapping("/{id}")
    public ApiResponse<ComplaintResponse> get(@PathVariable @Min(1) Long id) {
        return ApiResponse.ok(adminComplaintService.get(id));
    }

    @PatchMapping("/{id}")
    public ApiResponse<ComplaintResponse> update(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable @Min(1) Long id,
            @Valid @RequestBody UpdateComplaintRequest request) {
        return ApiResponse.ok(adminComplaintService.update(principal.userId(), id, request));
    }
}
