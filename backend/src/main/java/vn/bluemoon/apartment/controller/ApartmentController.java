package vn.bluemoon.apartment.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.bluemoon.apartment.dto.ApartmentResponse;
import vn.bluemoon.apartment.dto.CreateApartmentRequest;
import vn.bluemoon.apartment.dto.FloorResponse;
import vn.bluemoon.apartment.dto.UpdateApartmentRequest;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.apartment.service.ApartmentService;
import vn.bluemoon.common.dto.ApiResponse;
import vn.bluemoon.common.dto.PageResponse;
import vn.bluemoon.security.AuthPrincipal;

/**
 * Administrative floor and apartment management endpoints protected by both
 * {@code SecurityFilterChain} and class-level {@code @PreAuthorize("hasRole('ADMIN')")}.
 */
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
@Validated
public class ApartmentController {

    private final ApartmentService apartmentService;

    public ApartmentController(ApartmentService apartmentService) {
        this.apartmentService = apartmentService;
    }

    @GetMapping("/floors")
    public ApiResponse<List<FloorResponse>> listFloors() {
        return ApiResponse.ok(apartmentService.listFloors());
    }

    @GetMapping("/apartments")
    public ApiResponse<PageResponse<ApartmentResponse>> listApartments(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) @Size(max = 100) String sort,
            @RequestParam(required = false) @Min(1) @Max(30) Integer floorNumber,
            @RequestParam(required = false) ApartmentType type,
            @RequestParam(required = false) ApartmentStatus status,
            @RequestParam(required = false) @Size(max = 50) String keyword,
            @RequestParam(defaultValue = "false") boolean includeDeleted) {
        return ApiResponse.ok(apartmentService.listApartments(
                floorNumber, type, status, keyword, includeDeleted, page, size, sort));
    }

    @PostMapping("/apartments")
    public ResponseEntity<ApiResponse<ApartmentResponse>> createApartment(
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody CreateApartmentRequest request) {
        ApartmentResponse created = apartmentService.createApartment(principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(created, "Apartment created successfully"));
    }

    @GetMapping("/apartments/{id}")
    public ApiResponse<ApartmentResponse> getApartmentById(@PathVariable @Min(1) Long id) {
        return ApiResponse.ok(apartmentService.getApartmentById(id));
    }

    @PutMapping("/apartments/{id}")
    public ApiResponse<ApartmentResponse> updateApartment(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable @Min(1) Long id,
            @Valid @RequestBody UpdateApartmentRequest request) {
        return ApiResponse.ok(
                apartmentService.updateApartment(principal.userId(), id, request),
                "Apartment updated successfully");
    }

    @DeleteMapping("/apartments/{id}")
    public ApiResponse<Void> softDeleteApartment(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable @Min(1) Long id) {
        apartmentService.softDeleteApartment(principal.userId(), id);
        return ApiResponse.okMessage("Apartment deleted successfully");
    }

    @PutMapping("/apartments/{id}/restore")
    public ApiResponse<ApartmentResponse> restoreApartment(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable @Min(1) Long id) {
        return ApiResponse.ok(
                apartmentService.restoreApartment(principal.userId(), id),
                "Apartment restored successfully");
    }
}
