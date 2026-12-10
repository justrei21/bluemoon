package vn.bluemoon.user.controller;

import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.bluemoon.common.dto.ApiResponse;
import vn.bluemoon.security.AuthPrincipal;
import vn.bluemoon.user.dto.ChangePasswordRequest;
import vn.bluemoon.user.dto.UpdateProfileRequest;
import vn.bluemoon.user.dto.UserProfileResponse;
import vn.bluemoon.user.service.ProfileService;

/**
 * Self-service profile and password endpoints backed strictly by {@link AuthPrincipal}.
 */
@RestController
@RequestMapping("/api/me")
@PreAuthorize("hasAnyRole('USER', 'ADMIN')")
public class ProfileController {

    private final ProfileService profileService;

    public ProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping
    public ApiResponse<UserProfileResponse> getMyProfile(@AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.ok(profileService.getMyProfile(principal.userId()));
    }

    @PutMapping
    public ApiResponse<UserProfileResponse> updateMyProfile(
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody UpdateProfileRequest request) {
        return ApiResponse.ok(
                profileService.updateMyProfile(principal.userId(), request),
                "Profile updated successfully");
    }

    @PutMapping("/password")
    public ApiResponse<Void> changeMyPassword(
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody ChangePasswordRequest request) {
        profileService.changeMyPassword(principal.userId(), request);
        return ApiResponse.okMessage("Password changed successfully. Please log in again.");
    }
}
