package vn.bluemoon.vehicle.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.bluemoon.common.dto.ApiResponse;
import vn.bluemoon.common.dto.PageResponse;
import vn.bluemoon.security.AuthPrincipal;
import vn.bluemoon.vehicle.dto.CancelVehicleRequest;
import vn.bluemoon.vehicle.dto.CreateVehicleRequest;
import vn.bluemoon.vehicle.dto.VehicleResponse;
import vn.bluemoon.vehicle.entity.VehicleStatus;
import vn.bluemoon.vehicle.entity.VehicleType;
import vn.bluemoon.vehicle.service.VehicleService;

/**
 * Administrative vehicle management endpoints protected by both
 * {@code SecurityFilterChain} and class-level {@code @PreAuthorize("hasRole('ADMIN')")}.
 */
@RestController
@RequestMapping("/api/admin/vehicles")
@PreAuthorize("hasRole('ADMIN')")
@Validated
public class VehicleController {

    private final VehicleService vehicleService;

    public VehicleController(VehicleService vehicleService) {
        this.vehicleService = vehicleService;
    }

    @GetMapping
    public ApiResponse<PageResponse<VehicleResponse>> listVehicles(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) @Size(max = 100) String sort,
            @RequestParam(required = false) @Min(1) Long householdId,
            @RequestParam(required = false) @Size(max = 20) String apartmentCode,
            @RequestParam(required = false) VehicleType type,
            @RequestParam(required = false) VehicleStatus status,
            @RequestParam(required = false) @Size(max = 20) String plate) {
        return ApiResponse.ok(vehicleService.listVehicles(
                householdId, apartmentCode, type, status, plate, page, size, sort));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<VehicleResponse>> registerVehicle(
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody CreateVehicleRequest request) {
        VehicleResponse created = vehicleService.registerVehicle(principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(created, "Vehicle registered successfully"));
    }

    @GetMapping("/{id}")
    public ApiResponse<VehicleResponse> getVehicleById(@PathVariable @Min(1) Long id) {
        return ApiResponse.ok(vehicleService.getVehicleById(id));
    }

    @PutMapping("/{id}/cancel")
    public ApiResponse<VehicleResponse> cancelVehicle(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable @Min(1) Long id,
            @Valid @RequestBody CancelVehicleRequest request) {
        return ApiResponse.ok(
                vehicleService.cancelVehicle(principal.userId(), id, request),
                "Vehicle cancelled successfully");
    }
}
