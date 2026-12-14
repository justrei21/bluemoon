package vn.bluemoon.vehicle.service;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.user.dto.PortalContext;
import vn.bluemoon.user.service.PortalContextService;
import vn.bluemoon.vehicle.dto.VehicleResponse;
import vn.bluemoon.vehicle.entity.Vehicle;
import vn.bluemoon.vehicle.repository.VehicleRepository;

/**
 * Read-only resident portal service listing non-deleted vehicles of the caller's household.
 */
@Service
public class PortalVehicleService {

    private final PortalContextService portalContextService;
    private final VehicleRepository vehicleRepository;

    public PortalVehicleService(
            PortalContextService portalContextService,
            VehicleRepository vehicleRepository) {
        this.portalContextService = portalContextService;
        this.vehicleRepository = vehicleRepository;
    }

    @Transactional(readOnly = true)
    public List<VehicleResponse> listMyVehicles(Long userId) {
        PortalContext context = portalContextService.resolve(userId);
        return vehicleRepository
                .findAllWithHouseholdAndApartmentByHouseholdIdAndDeletedFalseOrderByIdAsc(context.householdId())
                .stream()
                .map(PortalVehicleService::toResponse)
                .toList();
    }

    private static VehicleResponse toResponse(Vehicle vehicle) {
        Household household = vehicle.getHousehold();
        return new VehicleResponse(
                vehicle.getId(),
                household.getId(),
                household.getCode(),
                household.getApartment().getCode(),
                vehicle.getPlate(),
                vehicle.getType(),
                vehicle.getRegisteredFrom(),
                vehicle.getRegisteredTo(),
                vehicle.getStatus(),
                vehicle.isDeleted(),
                vehicle.getCreatedAt(),
                vehicle.getUpdatedAt());
    }
}
