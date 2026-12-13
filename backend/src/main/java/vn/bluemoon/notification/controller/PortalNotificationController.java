package vn.bluemoon.notification.controller;

import jakarta.validation.constraints.Min;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.bluemoon.common.dto.ApiResponse;
import vn.bluemoon.common.dto.PageResponse;
import vn.bluemoon.notification.dto.PortalNotificationResponse;
import vn.bluemoon.notification.service.PortalNotificationService;
import vn.bluemoon.security.AuthPrincipal;

/**
 * Resident portal notification inbox endpoints protected by SecurityConfig and class-level PreAuthorize.
 */
@RestController
@RequestMapping("/api/portal/notifications")
@PreAuthorize("hasRole('USER')")
@Validated
public class PortalNotificationController {

    private final PortalNotificationService portalNotificationService;

    public PortalNotificationController(PortalNotificationService portalNotificationService) {
        this.portalNotificationService = portalNotificationService;
    }

    @GetMapping
    public ApiResponse<PageResponse<PortalNotificationResponse>> listMyNotifications(
            @AuthenticationPrincipal AuthPrincipal principal,
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(portalNotificationService.listMyNotifications(
                principal.userId(), unreadOnly, page, size));
    }

    @PatchMapping("/{id}/read")
    public ApiResponse<PortalNotificationResponse> markRead(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable @Min(1) Long id) {
        return ApiResponse.ok(portalNotificationService.markRead(principal.userId(), id));
    }
}
