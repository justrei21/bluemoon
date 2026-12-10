package vn.bluemoon.apartment.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.apartment.dto.ApartmentResponse;
import vn.bluemoon.apartment.dto.CreateApartmentRequest;
import vn.bluemoon.apartment.dto.FloorResponse;
import vn.bluemoon.apartment.dto.UpdateApartmentRequest;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.apartment.entity.Floor;
import vn.bluemoon.apartment.entity.FloorType;
import vn.bluemoon.apartment.repository.ApartmentRepository;
import vn.bluemoon.apartment.repository.FloorRepository;
import vn.bluemoon.audit.service.AuditLogService;
import vn.bluemoon.common.dto.PageResponse;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.common.exception.ConflictException;
import vn.bluemoon.common.exception.ResourceNotFoundException;
import vn.bluemoon.household.service.HouseholdQueryService;
import vn.bluemoon.household.service.HouseholdQueryService.ActiveHouseholdRef;

/**
 * Administrative service for listing floors and managing apartments with floor-type matching,
 * active-household protection, soft delete/restore, and audit logging.
 */
@Service
public class ApartmentService {

    public static final String ENTITY_TYPE_APARTMENT = "APARTMENT";
    public static final String ACTION_CREATE = "APARTMENT_CREATE";
    public static final String ACTION_UPDATE = "APARTMENT_UPDATE";
    public static final String ACTION_DELETE = "APARTMENT_DELETE";
    public static final String ACTION_RESTORE = "APARTMENT_RESTORE";

    private static final Map<String, String> SORT_FIELD_MAP = Map.of(
            "id", "id",
            "floorNumber", "floor.number",
            "code", "code",
            "area", "area",
            "type", "type",
            "status", "status",
            "createdAt", "createdAt",
            "updatedAt", "updatedAt");

    private final FloorRepository floorRepository;
    private final ApartmentRepository apartmentRepository;
    private final HouseholdQueryService householdQueryService;
    private final AuditLogService auditLogService;

    public ApartmentService(
            FloorRepository floorRepository,
            ApartmentRepository apartmentRepository,
            HouseholdQueryService householdQueryService,
            AuditLogService auditLogService) {
        this.floorRepository = floorRepository;
        this.apartmentRepository = apartmentRepository;
        this.householdQueryService = householdQueryService;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public List<FloorResponse> listFloors() {
        return floorRepository.findAllByOrderByNumberAsc().stream()
                .map(floor -> new FloorResponse(floor.getId(), floor.getNumber(), floor.getType()))
                .toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<ApartmentResponse> listApartments(
            Integer floorNumber,
            ApartmentType type,
            ApartmentStatus status,
            String keyword,
            boolean includeDeleted,
            int page,
            int size,
            String sortParam) {
        String normalizedKeyword = (keyword == null || keyword.isBlank()) ? null : keyword.trim();
        Pageable pageable = PageRequest.of(page, size, parseSort(sortParam));
        Page<Apartment> result = apartmentRepository.searchApartments(
                floorNumber, type, status, normalizedKeyword, includeDeleted, pageable);

        List<Long> apartmentIds = result.getContent().stream().map(Apartment::getId).toList();
        Map<Long, ActiveHouseholdRef> activeHouseholds = householdQueryService.findActiveByApartmentIds(apartmentIds);
        return PageResponse.from(result, apartment -> toResponse(apartment, activeHouseholds.get(apartment.getId())));
    }

    @Transactional(readOnly = true)
    public ApartmentResponse getApartmentById(Long apartmentId) {
        Objects.requireNonNull(apartmentId, "apartmentId must not be null");
        Apartment apartment = apartmentRepository.findWithFloorById(apartmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Apartment not found"));
        ActiveHouseholdRef activeHousehold = findActiveHousehold(apartment.getId());
        return toResponse(apartment, activeHousehold);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ApartmentResponse createApartment(Long actorUserId, CreateApartmentRequest request) {
        Objects.requireNonNull(actorUserId, "actorUserId must not be null");
        Objects.requireNonNull(request, "request must not be null");

        Floor floor = floorRepository.findById(request.floorId())
                .orElseThrow(() -> new ResourceNotFoundException("Floor not found"));
        validateFloorAndType(floor.getType(), request.type());
        BigDecimal normalizedArea = normalizePositiveArea(request.area());

        String normalizedCode = request.code().trim();
        if (apartmentRepository.existsByCodeIgnoreCase(normalizedCode)) {
            throw new ConflictException("Apartment code already exists");
        }

        Apartment apartment = new Apartment();
        apartment.setFloor(floor);
        apartment.setCode(normalizedCode);
        apartment.setArea(normalizedArea);
        apartment.setType(request.type());
        apartment.setStatus(request.status());
        apartment.setDeleted(false);

        Apartment saved = apartmentRepository.saveAndFlush(apartment);
        logApartmentAction(actorUserId, ACTION_CREATE, saved.getId(),
                "code", saved.getCode(),
                "floorNumber", floor.getNumber(),
                "area", saved.getArea(),
                "type", saved.getType().name(),
                "status", saved.getStatus().name());
        return toResponse(saved, null);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ApartmentResponse updateApartment(Long actorUserId, Long apartmentId, UpdateApartmentRequest request) {
        Objects.requireNonNull(actorUserId, "actorUserId must not be null");
        Objects.requireNonNull(apartmentId, "apartmentId must not be null");
        Objects.requireNonNull(request, "request must not be null");

        Apartment apartment = apartmentRepository.findByIdForUpdate(apartmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Apartment not found"));
        Floor floor = apartment.getFloor();
        validateFloorAndType(floor.getType(), request.type());
        BigDecimal normalizedArea = normalizePositiveArea(request.area());

        ActiveHouseholdRef activeHousehold = findActiveHousehold(apartment.getId());
        if (activeHousehold != null && request.status() != ApartmentStatus.OCCUPIED) {
            throw new ConflictException("Cannot change status of an apartment with an active household");
        }

        BigDecimal previousArea = apartment.getArea();
        ApartmentType previousType = apartment.getType();
        ApartmentStatus previousStatus = apartment.getStatus();

        apartment.setArea(normalizedArea);
        apartment.setType(request.type());
        apartment.setStatus(request.status());
        Apartment saved = apartmentRepository.saveAndFlush(apartment);

        logApartmentAction(actorUserId, ACTION_UPDATE, saved.getId(),
                "code", saved.getCode(),
                "previousArea", previousArea,
                "newArea", saved.getArea(),
                "previousType", previousType.name(),
                "newType", saved.getType().name(),
                "previousStatus", previousStatus.name(),
                "newStatus", saved.getStatus().name());
        return toResponse(saved, activeHousehold);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void softDeleteApartment(Long actorUserId, Long apartmentId) {
        Objects.requireNonNull(actorUserId, "actorUserId must not be null");
        Objects.requireNonNull(apartmentId, "apartmentId must not be null");

        Apartment apartment = apartmentRepository.findByIdForUpdate(apartmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Apartment not found"));
        if (householdQueryService.hasActiveHousehold(apartment.getId())) {
            throw new ConflictException("Cannot delete an apartment with an active household");
        }

        apartment.setDeleted(true);
        apartmentRepository.saveAndFlush(apartment);
        logApartmentAction(actorUserId, ACTION_DELETE, apartment.getId(),
                "code", apartment.getCode(),
                "status", apartment.getStatus().name());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ApartmentResponse restoreApartment(Long actorUserId, Long apartmentId) {
        Objects.requireNonNull(actorUserId, "actorUserId must not be null");
        Objects.requireNonNull(apartmentId, "apartmentId must not be null");

        Apartment apartment = apartmentRepository.findByIdIncludingDeletedForUpdate(apartmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Apartment not found"));
        if (!apartment.isDeleted()) {
            throw new BusinessRuleException("Apartment is not deleted");
        }

        apartment.setDeleted(false);
        Apartment saved = apartmentRepository.saveAndFlush(apartment);
        logApartmentAction(actorUserId, ACTION_RESTORE, saved.getId(),
                "code", saved.getCode(),
                "status", saved.getStatus().name());
        return toResponse(saved, findActiveHousehold(saved.getId()));
    }

    private ActiveHouseholdRef findActiveHousehold(Long apartmentId) {
        return householdQueryService.findActiveByApartmentIds(List.of(apartmentId)).get(apartmentId);
    }

    private void logApartmentAction(Long actorUserId, String action, Long entityId, Object... kvPairs) {
        Map<String, Object> detail = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kvPairs.length; i += 2) {
            detail.put(String.valueOf(kvPairs[i]), kvPairs[i + 1]);
        }
        auditLogService.log(actorUserId, action, ENTITY_TYPE_APARTMENT, entityId, detail);
    }

    private static void validateFloorAndType(FloorType floorType, ApartmentType apartmentType) {
        if (floorType == FloorType.PODIUM) {
            throw new BusinessRuleException("Podium floors cannot contain apartments");
        }
        ApartmentType expected = switch (floorType) {
            case KIOT -> ApartmentType.KIOT;
            case RESIDENTIAL -> ApartmentType.STANDARD;
            case PENTHOUSE -> ApartmentType.PENTHOUSE;
            case PODIUM -> null;
        };
        if (apartmentType != expected) {
            throw new BusinessRuleException(
                    "Apartment type " + apartmentType + " is not compatible with floor type " + floorType);
        }
    }

    private static BigDecimal normalizePositiveArea(BigDecimal area) {
        if (area == null || area.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessRuleException("Apartment area must be greater than 0");
        }
        return area.setScale(2, RoundingMode.HALF_UP);
    }

    private static Sort parseSort(String sortParam) {
        if (sortParam == null || sortParam.isBlank()) {
            return Sort.by(Sort.Order.asc("code"), Sort.Order.asc("id"));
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
        Sort.Direction direction = parseDirection(parts.length == 2 ? parts[1].trim() : "asc");
        return "id".equals(field)
                ? Sort.by(new Sort.Order(direction, "id"))
                : Sort.by(new Sort.Order(direction, property), Sort.Order.asc("id"));
    }

    private static Sort.Direction parseDirection(String rawDir) {
        return switch (rawDir.toLowerCase(Locale.ROOT)) {
            case "asc" -> Sort.Direction.ASC;
            case "desc" -> Sort.Direction.DESC;
            default -> throw new BusinessRuleException("Unsupported sort direction: " + rawDir);
        };
    }

    private static ApartmentResponse toResponse(Apartment apartment, ActiveHouseholdRef activeHousehold) {
        Floor floor = apartment.getFloor();
        return new ApartmentResponse(
                apartment.getId(),
                floor.getId(),
                floor.getNumber(),
                apartment.getCode(),
                apartment.getArea(),
                apartment.getType(),
                apartment.getStatus(),
                apartment.isDeleted(),
                activeHousehold != null ? activeHousehold.id() : null,
                activeHousehold != null ? activeHousehold.code() : null,
                apartment.getCreatedAt(),
                apartment.getUpdatedAt());
    }
}
