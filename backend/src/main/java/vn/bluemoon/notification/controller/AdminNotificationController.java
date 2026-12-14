package vn.bluemoon.notification.controller;

import jakarta.validation.Valid;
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
import vn.bluemoon.common.dto.ApiResponse;
import vn.bluemoon.common.dto.PageResponse;
import vn.bluemoon.notification.dto.AdminNotificationResponse;
import vn.bluemoon.notification.dto.BillingMonthlyNotificationRequest;
import vn.bluemoon.notification.dto.CreateNotificationRequest;
import vn.bluemoon.notification.entity.NotificationType;
import vn.bluemoon.notification.service.AdminNotificationService;
import vn.bluemoon.security.AuthPrincipal;

/**
 * Administrative notification management endpoints protected by SecurityConfig and class-level PreAuthorize.
 */
@RestController
@RequestMapping("/api/admin/notifications")
@PreAuthorize("hasRole('ADMIN')")
public class AdminNotificationController {

    private final AdminNotificationService adminNotificationService;

    public AdminNotificationController(AdminNotificationService adminNotificationService) {
        this.adminNotificationService = adminNotificationService;
    }

    @GetMapping
    public ApiResponse<PageResponse<AdminNotificationResponse>> listNotifications(
            @RequestParam(required = false) NotificationType type,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(adminNotificationService.listNotifications(type, page, size));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<AdminNotificationResponse>> createNotification(
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody CreateNotificationRequest request) {
        AdminNotificationResponse created =
                adminNotificationService.createGeneralNotification(request, principal.userId());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(created));
    }

    @PostMapping("/billing-monthly")
    public ResponseEntity<ApiResponse<AdminNotificationResponse>> sendBillingMonthlyNotification(
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody BillingMonthlyNotificationRequest request) {
        AdminNotificationResponse created =
                adminNotificationService.sendBillingMonthlyNotification(request, principal.userId());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(created));
    }
}
