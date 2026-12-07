package vn.bluemoon.security;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.bluemoon.common.dto.ApiResponse;

/**
 * Test-only endpoints matching Phase 1 SecurityConfig URL rules for SecurityAccessIT.
 */
@RestController
class TestSecurityFixtureController {

    @GetMapping("/api/admin/security-test/ping")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<AuthPrincipal> adminPing(@AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.ok(principal);
    }

    @GetMapping("/api/fee-units/security-test/ping")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<AuthPrincipal> feeUnitsPing(@AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.ok(principal);
    }

    @PostMapping("/api/utility-bills/security-test/ping")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<AuthPrincipal> utilityBillsPing(@AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.ok(principal);
    }

    @GetMapping("/api/me")
    public ApiResponse<AuthPrincipal> getMe(@AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.ok(principal);
    }

    @PutMapping("/api/me")
    public ApiResponse<AuthPrincipal> updateMe(@AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.ok(principal);
    }

    @PutMapping("/api/me/password")
    public ApiResponse<AuthPrincipal> updatePassword(@AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.ok(principal);
    }
}
