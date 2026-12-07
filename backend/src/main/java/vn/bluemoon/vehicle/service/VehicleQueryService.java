package vn.bluemoon.vehicle.service;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.vehicle.dto.VehicleSummary;
import vn.bluemoon.vehicle.entity.Vehicle;
import vn.bluemoon.vehicle.repository.VehicleRepository;

/**
 * Read-only query service for resolving vehicles effective on a billing cutoff date.
 */
@Service
@Transactional(readOnly = true)
public class VehicleQueryService {

    private final VehicleRepository vehicleRepository;

    public VehicleQueryService(VehicleRepository vehicleRepository) {
        this.vehicleRepository = vehicleRepository;
    }

    /**
     * Returns all non-deleted vehicles effective on {@code cutoffDate} for the given households.
     * Does not filter by current vehicle status; safely returns empty list for null/empty inputs.
     */
    public List<VehicleSummary> findEffectiveByHouseholdIdsAtDate(
            Collection<Long> householdIds, LocalDate cutoffDate) {
        Objects.requireNonNull(cutoffDate, "cutoffDate must not be null");
        if (householdIds == null || householdIds.isEmpty()) {
            return List.of();
        }
        List<Long> distinctIds = householdIds.stream()
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (distinctIds.isEmpty()) {
            return List.of();
        }
        return vehicleRepository.findEffectiveByHouseholdIdsAtDate(distinctIds, cutoffDate)
                .stream()
                .map(VehicleQueryService::toSummary)
                .toList();
    }

    public List<VehicleSummary> findEffectiveByHouseholdIdAtDate(
            Long householdId, LocalDate cutoffDate) {
        Objects.requireNonNull(cutoffDate, "cutoffDate must not be null");
        if (householdId == null) {
            return List.of();
        }
        return vehicleRepository.findEffectiveByHouseholdIdAtDate(householdId, cutoffDate)
                .stream()
                .map(VehicleQueryService::toSummary)
                .toList();
    }

    private static VehicleSummary toSummary(Vehicle vehicle) {
        return new VehicleSummary(
                vehicle.getId(),
                vehicle.getHousehold().getId(),
                vehicle.getPlate(),
                vehicle.getType());
    }
}
