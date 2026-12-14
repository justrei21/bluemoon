package vn.bluemoon.contribution.controller;

import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.bluemoon.common.dto.ApiResponse;
import vn.bluemoon.contribution.dto.ContributionRecordResponse;
import vn.bluemoon.contribution.dto.ContributionResponse;
import vn.bluemoon.contribution.service.PortalContributionService;
import vn.bluemoon.security.AuthPrincipal;

@RestController
@RequestMapping("/api/portal")
@PreAuthorize("hasRole('USER')")
public class PortalContributionController {

    private final PortalContributionService service;

    public PortalContributionController(PortalContributionService service) {
        this.service = service;
    }

    @GetMapping("/contributions")
    public ApiResponse<List<ContributionResponse>> contributions(
            @AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.ok(service.listContributions(principal.userId()));
    }

    @GetMapping("/my-contributions")
    public ApiResponse<List<ContributionRecordResponse>> myContributions(
            @AuthenticationPrincipal AuthPrincipal principal) {
        return ApiResponse.ok(service.listMyContributions(principal.userId()));
    }
}
