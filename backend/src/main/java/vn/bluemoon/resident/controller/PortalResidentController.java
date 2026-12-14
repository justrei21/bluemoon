package vn.bluemoon.resident.controller;

import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.bluemoon.common.dto.ApiResponse;
import vn.bluemoon.resident.dto.PortalTemporaryStaysResponse;
import vn.bluemoon.resident.dto.ResidentResponse;
import vn.bluemoon.resident.service.PortalResidentService;
import vn.bluemoon.security.AuthPrincipal;

/**
 * Resident portal endpoints for household members and temporary stays.
 */
@RestController
@RequestMapping("/api/portal")
@PreAuthorize("hasRole('USER')")
public class PortalResidentController {

    private final PortalResidentService portalResidentService;

    public PortalResidentController(PortalResidentService portalResidentService) {
        this.portalResidentService = portalResidentService;
    }

    @GetMapping("/residents")
    public ApiResponse<List<ResidentResponse>> listMyResidents(@AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.ok(portalResidentService.listMyResidents(principal.userId()));
    }

    @GetMapping("/temporary-stays")
    public ApiResponse<PortalTemporaryStaysResponse> listMyTemporaryStays(
            @AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.ok(portalResidentService.listMyTemporaryStays(principal.userId()));
    }
}
