package vn.bluemoon.vehicle.controller;

import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.bluemoon.common.dto.ApiResponse;
import vn.bluemoon.security.AuthPrincipal;
import vn.bluemoon.vehicle.dto.VehicleResponse;
import vn.bluemoon.vehicle.service.PortalVehicleService;

/**
 * Resident portal vehicles endpoint protected by {@code SecurityConfig} and {@code @PreAuthorize}.
 */
@RestController
@RequestMapping("/api/portal")
@PreAuthorize("hasRole('USER')")
public class PortalVehicleController {

    private final PortalVehicleService portalVehicleService;

    public PortalVehicleController(PortalVehicleService portalVehicleService) {
        this.portalVehicleService = portalVehicleService;
    }

    @GetMapping("/vehicles")
    public ApiResponse<List<VehicleResponse>> listMyVehicles(@AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.ok(portalVehicleService.listMyVehicles(principal.userId()));
    }
}
