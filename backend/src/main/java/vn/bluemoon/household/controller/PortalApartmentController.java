package vn.bluemoon.household.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.bluemoon.common.dto.ApiResponse;
import vn.bluemoon.household.dto.PortalApartmentResponse;
import vn.bluemoon.household.service.PortalHouseholdService;
import vn.bluemoon.security.AuthPrincipal;

/**
 * Resident portal apartment endpoint protected by {@code SecurityConfig} and {@code @PreAuthorize}.
 */
@RestController
@RequestMapping("/api/portal")
@PreAuthorize("hasRole('USER')")
public class PortalApartmentController {

    private final PortalHouseholdService portalHouseholdService;

    public PortalApartmentController(PortalHouseholdService portalHouseholdService) {
        this.portalHouseholdService = portalHouseholdService;
    }

    @GetMapping("/apartment")
    public ApiResponse<PortalApartmentResponse> getMyApartment(@AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.ok(portalHouseholdService.getMyApartment(principal.userId()));
    }
}
