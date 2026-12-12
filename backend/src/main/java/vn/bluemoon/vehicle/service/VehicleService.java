package vn.bluemoon.vehicle.service;

import java.sql.SQLException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.audit.service.AuditLogService;
import vn.bluemoon.common.dto.PageResponse;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.common.exception.ConflictException;
import vn.bluemoon.common.exception.ResourceNotFoundException;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;
import vn.bluemoon.household.service.HouseholdQueryService;
import vn.bluemoon.vehicle.dto.CancelVehicleRequest;
import vn.bluemoon.vehicle.dto.CreateVehicleRequest;
import vn.bluemoon.vehicle.dto.VehicleResponse;
import vn.bluemoon.vehicle.entity.Vehicle;
import vn.bluemoon.vehicle.entity.VehicleStatus;
import vn.bluemoon.vehicle.entity.VehicleType;
import vn.bluemoon.vehicle.repository.VehicleRepository;

/**
 * Administrative vehicle lifecycle service enforcing plate normalization,
 * single-direction {@code Household -> Vehicle} locking, active-plate uniqueness,
 * cancellation history retention, and atomic audit logging.
 */
@Service
public class VehicleService {

    public static final String ENTITY_TYPE_VEHICLE = "VEHICLE";
    public static final String ACTION_REGISTER = "VEHICLE_REGISTER";
    public static final String ACTION_CANCEL = "VEHICLE_CANCEL";

    private static final int MIN_PLATE_LENGTH = 3;
    private static final int MAX_PLATE_LENGTH = 20;
    private static final int MYSQL_DUPLICATE_KEY_ERROR_CODE = 1062;
    private static final int MAX_CAUSE_DEPTH = 32;

    private static final Map<String, String> SORT_FIELD_MAP = Map.of(
            "id", "id",
            "plate", "plate",
            "type", "type",
            "status", "status",
            "registeredFrom", "registeredFrom",
            "registeredTo", "registeredTo",
            "createdAt", "createdAt",
            "updatedAt", "updatedAt",
            "apartmentCode", "household.apartment.code",
            "householdCode", "household.code");

    private final VehicleRepository vehicleRepository;
    private final HouseholdQueryService householdQueryService;
    private final AuditLogService auditLogService;

    public VehicleService(
            VehicleRepository vehicleRepository,
            HouseholdQueryService householdQueryService,
            AuditLogService auditLogService) {
        this.vehicleRepository = vehicleRepository;
        this.householdQueryService = householdQueryService;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public PageResponse<VehicleResponse> listVehicles(
            Long householdId,
            String apartmentCode,
            VehicleType type,
            VehicleStatus status,
            String plate,
            int page,
            int size,
            String sortParam) {
        String normalizedApt = normalizeOptionalText(apartmentCode);
        String normalizedPlateFilter = normalizePlateFilter(plate);
        Pageable pageable = PageRequest.of(page, size, parseSort(sortParam));
        Page<Vehicle> result = vehicleRepository.searchVehicles(
                householdId, normalizedApt, type, status, normalizedPlateFilter, pageable);
        return PageResponse.from(result, VehicleService::toResponse);
    }

    @Transactional(readOnly = true)
    public VehicleResponse getVehicleById(Long vehicleId) {
        Objects.requireNonNull(vehicleId, "vehicleId must not be null");
        Vehicle vehicle = vehicleRepository.findWithHouseholdAndApartmentByIdAndDeletedFalse(vehicleId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found"));
        return toResponse(vehicle);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public VehicleResponse registerVehicle(Long actorUserId, CreateVehicleRequest request) {
        Objects.requireNonNull(actorUserId, "actorUserId must not be null");
        Objects.requireNonNull(request, "request must not be null");

        Household household = householdQueryService.findEntityByIdForUpdate(request.householdId())
                .orElseThrow(() -> new ResourceNotFoundException("Household not found"));
        if (household.getStatus() != HouseholdStatus.ACTIVE) {
            throw new ConflictException("Only ACTIVE households can register vehicles");
        }

        String normalizedPlate = normalizePlate(request.plate());
        if (request.registeredFrom().isBefore(household.getStartDate())) {
            throw new BusinessRuleException("registeredFrom must not be before household startDate");
        }
        if (vehicleRepository.existsByPlateAndStatusAndDeletedFalse(normalizedPlate, VehicleStatus.ACTIVE)) {
            throw new ConflictException("Vehicle plate is already registered as ACTIVE");
        }

        Vehicle vehicle = new Vehicle();
        vehicle.setHousehold(household);
        vehicle.setPlate(normalizedPlate);
        vehicle.setType(request.type());
        vehicle.setRegisteredFrom(request.registeredFrom());
        vehicle.setRegisteredTo(null);
        vehicle.setStatus(VehicleStatus.ACTIVE);
        vehicle.setDeleted(false);

        Vehicle saved;
        try {
            saved = vehicleRepository.saveAndFlush(vehicle);
        } catch (DataIntegrityViolationException ex) {
            if (isMysqlDuplicateKey(ex)) {
                throw new ConflictException("Vehicle plate is already registered as ACTIVE");
            }
            throw ex;
        }

        logVehicleAction(actorUserId, ACTION_REGISTER, saved.getId(),
                "householdId", household.getId(),
                "householdCode", household.getCode(),
                "apartmentCode", household.getApartment().getCode(),
                "plate", saved.getPlate(),
                "type", saved.getType().name(),
                "registeredFrom", saved.getRegisteredFrom().toString());
        return toResponse(saved);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public VehicleResponse cancelVehicle(Long actorUserId, Long vehicleId, CancelVehicleRequest request) {
        Objects.requireNonNull(actorUserId, "actorUserId must not be null");
        Objects.requireNonNull(vehicleId, "vehicleId must not be null");
        Objects.requireNonNull(request, "request must not be null");

        Long householdId = vehicleRepository.findHouseholdIdByIdAndDeletedFalse(vehicleId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found"));
        Household household = householdQueryService.findEntityByIdForUpdate(householdId)
                .orElseThrow(() -> new ResourceNotFoundException("Household not found"));
        Vehicle vehicle = vehicleRepository.findByIdForUpdate(vehicleId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found"));

        if (vehicle.getStatus() != VehicleStatus.ACTIVE) {
            throw new ConflictException("Vehicle is already cancelled");
        }
        if (request.registeredTo().isBefore(vehicle.getRegisteredFrom())) {
            throw new BusinessRuleException("registeredTo must not be before registeredFrom");
        }

        vehicle.setStatus(VehicleStatus.CANCELLED);
        vehicle.setRegisteredTo(request.registeredTo());
        Vehicle saved = vehicleRepository.saveAndFlush(vehicle);

        logVehicleAction(actorUserId, ACTION_CANCEL, saved.getId(),
                "householdId", household.getId(),
                "householdCode", household.getCode(),
                "apartmentCode", household.getApartment().getCode(),
                "plate", saved.getPlate(),
                "type", saved.getType().name(),
                "registeredFrom", saved.getRegisteredFrom().toString(),
                "registeredTo", saved.getRegisteredTo().toString());
        return toResponse(saved);
    }

    private void logVehicleAction(Long actorUserId, String action, Long entityId, Object... kvPairs) {
        Map<String, Object> detail = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kvPairs.length; i += 2) {
            detail.put(String.valueOf(kvPairs[i]), kvPairs[i + 1]);
        }
        auditLogService.log(actorUserId, action, ENTITY_TYPE_VEHICLE, entityId, detail);
    }

    static String normalizePlate(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BusinessRuleException("Vehicle plate must not be blank");
        }
        String normalized = raw.trim().replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
        if (normalized.length() < MIN_PLATE_LENGTH || normalized.length() > MAX_PLATE_LENGTH) {
            throw new BusinessRuleException("Normalized vehicle plate must be between 3 and 20 characters");
        }
        return normalized;
    }

    private static String normalizePlateFilter(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String normalized = raw.trim().replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
        return normalized.isEmpty() ? null : normalized;
    }

    private static String normalizeOptionalText(String raw) {
        return (raw == null || raw.isBlank()) ? null : raw.trim();
    }

    private static Sort parseSort(String sortParam) {
        if (sortParam == null || sortParam.isBlank()) {
            return Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
        }
        String[] parts = sortParam.split(",", -1);
        if (parts.length > 2) {
            throw new BusinessRuleException("Invalid sort format. Expected 'field,asc' or 'field,desc'");
        }
        String field = parts[0].trim();
        String property = SORT_FIELD_MAP.get(field);
        if (property == null) {
            throw new BusinessRuleException("Unsupported sort field: " + field);
        }
        Sort.Direction direction = switch (parts.length == 2 ? parts[1].trim().toLowerCase(Locale.ROOT) : "asc") {
            case "asc" -> Sort.Direction.ASC;
            case "desc" -> Sort.Direction.DESC;
            default -> throw new BusinessRuleException("Unsupported sort direction: " + parts[1].trim());
        };
        return "id".equals(field)
                ? Sort.by(new Sort.Order(direction, "id"))
                : Sort.by(new Sort.Order(direction, property), Sort.Order.desc("id"));
    }

    private static boolean isMysqlDuplicateKey(Throwable root) {
        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        Throwable current = root;
        int depth = 0;
        while (current != null && depth < MAX_CAUSE_DEPTH && visited.add(current)) {
            if (current instanceof SQLException sqlEx
                    && sqlEx.getErrorCode() == MYSQL_DUPLICATE_KEY_ERROR_CODE) {
                return true;
            }
            current = current.getCause();
            depth++;
        }
        return false;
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
