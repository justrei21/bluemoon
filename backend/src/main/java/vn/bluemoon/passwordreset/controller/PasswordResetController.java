package vn.bluemoon.passwordreset.controller;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.bluemoon.common.dto.ApiResponse;
import vn.bluemoon.passwordreset.dto.ForgotPasswordRequest;
import vn.bluemoon.passwordreset.dto.ResetPasswordRequest;
import vn.bluemoon.passwordreset.service.PasswordResetService;

/**
 * Anonymous password reset endpoints (SEC-03 exception list). Protected by RateLimitFilter and OTP rules instead of
 * roles, so there is intentionally no {@code @PreAuthorize}.
 */
@RestController
@RequestMapping("/api/auth")
public class PasswordResetController {

    static final String NEUTRAL_MESSAGE =
            "If the account exists and is active, a one-time code has been sent to its registered email.";

    private final PasswordResetService passwordResetService;

    public PasswordResetController(PasswordResetService passwordResetService) {
        this.passwordResetService = passwordResetService;
    }

    @PostMapping("/forgot-password")
    public ApiResponse<Void> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        passwordResetService.requestReset(request);
        return ApiResponse.okMessage(NEUTRAL_MESSAGE);
    }

    @PostMapping("/reset-password")
    public ApiResponse<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        passwordResetService.resetPassword(request);
        return ApiResponse.okMessage("Password has been reset. Please log in again.");
    }
}
