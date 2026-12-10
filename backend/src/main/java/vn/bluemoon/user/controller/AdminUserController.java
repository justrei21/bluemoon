package vn.bluemoon.user.controller;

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
import vn.bluemoon.security.AuthPrincipal;
import vn.bluemoon.user.dto.ApproveUserRequest;
import vn.bluemoon.user.dto.CreateAdminRequest;
import vn.bluemoon.user.dto.LinkResidentRequest;
import vn.bluemoon.user.dto.OptionalReasonRequest;
import vn.bluemoon.user.dto.UserAdminResponse;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.service.AdminUserService;

/**
 * Administrative account management endpoints protected by both {@code SecurityFilterChain}
 * and class-level {@code @PreAuthorize("hasRole('ADMIN')")}.
 */
@RestController
@RequestMapping("/api/admin/users")
@PreAuthorize("hasRole('ADMIN')")
@Validated
public class AdminUserController {

    private final AdminUserService adminUserService;

    public AdminUserController(AdminUserService adminUserService) {
        this.adminUserService = adminUserService;
    }

    @GetMapping
    public ApiResponse<PageResponse<UserAdminResponse>> listUsers(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) @Size(max = 100) String sort,
            @RequestParam(required = false) UserStatus status,
            @RequestParam(required = false) UserRole role,
            @RequestParam(required = false) @Size(max = 150) String keyword) {
        return ApiResponse.ok(adminUserService.listUsers(status, role, keyword, page, size, sort));
    }

    @GetMapping("/{id}")
    public ApiResponse<UserAdminResponse> getUserById(@PathVariable @Min(1) Long id) {
        return ApiResponse.ok(adminUserService.getUserById(id));
    }

    @PostMapping("/admins")
    public ResponseEntity<ApiResponse<UserAdminResponse>> createAdminUser(
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody CreateAdminRequest request) {
        UserAdminResponse created = adminUserService.createAdminUser(principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(created, "Admin account created successfully"));
    }

    @PutMapping("/{id}/approve")
    public ApiResponse<UserAdminResponse> approveUser(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable @Min(1) Long id,
            @Valid @RequestBody(required = false) ApproveUserRequest request) {
        return ApiResponse.ok(
                adminUserService.approveUser(principal.userId(), id, request),
                "User approved successfully");
    }

    @PutMapping("/{id}/reject")
    public ApiResponse<UserAdminResponse> rejectUser(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable @Min(1) Long id,
            @Valid @RequestBody(required = false) OptionalReasonRequest request) {
        return ApiResponse.ok(
                adminUserService.rejectUser(principal.userId(), id, request),
                "User rejected successfully");
    }

    @PutMapping("/{id}/link-resident")
    public ApiResponse<UserAdminResponse> linkResident(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable @Min(1) Long id,
            @Valid @RequestBody LinkResidentRequest request) {
        return ApiResponse.ok(
                adminUserService.linkResident(principal.userId(), id, request),
                "Resident linked successfully");
    }

    @PutMapping("/{id}/lock")
    public ApiResponse<UserAdminResponse> lockUser(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable @Min(1) Long id,
            @Valid @RequestBody(required = false) OptionalReasonRequest request) {
        return ApiResponse.ok(
                adminUserService.lockUser(principal.userId(), id, request),
                "User locked successfully");
    }

    @PutMapping("/{id}/unlock")
    public ApiResponse<UserAdminResponse> unlockUser(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable @Min(1) Long id) {
        return ApiResponse.ok(
                adminUserService.unlockUser(principal.userId(), id),
                "User unlocked successfully");
    }
}
