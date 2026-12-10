package vn.bluemoon.contribution.controller;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.bluemoon.common.dto.ApiResponse;
import vn.bluemoon.contribution.dto.ContributionTypeRequest;
import vn.bluemoon.contribution.dto.ContributionTypeResponse;
import vn.bluemoon.contribution.service.ContributionTypeService;
import vn.bluemoon.security.AuthPrincipal;

@RestController
@RequestMapping("/api/contribution-types")
@PreAuthorize("hasRole('ADMIN')")
public class ContributionTypeController {

    private final ContributionTypeService service;

    public ContributionTypeController(ContributionTypeService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<ContributionTypeResponse>>> list() {
        return ResponseEntity.ok(ApiResponse.ok(service.listAll()));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ContributionTypeResponse>> create(
            @Valid @RequestBody ContributionTypeRequest req,
            @AuthenticationPrincipal AuthPrincipal principal) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(service.create(req, principal.userId())));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<ContributionTypeResponse>> update(
            @PathVariable Long id,
            @Valid @RequestBody ContributionTypeRequest req,
            @AuthenticationPrincipal AuthPrincipal principal) {
        return ResponseEntity.ok(ApiResponse.ok(service.update(id, req, principal.userId())));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deactivate(
            @PathVariable Long id,
            @AuthenticationPrincipal AuthPrincipal principal) {
        service.deactivate(id, principal.userId());
        return ResponseEntity.ok(ApiResponse.ok(null));
    }
}
