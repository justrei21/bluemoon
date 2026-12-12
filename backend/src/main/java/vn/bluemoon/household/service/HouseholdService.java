package vn.bluemoon.household.service;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.service.ApartmentQueryService;
import vn.bluemoon.audit.service.AuditLogService;
import vn.bluemoon.common.dto.PageResponse;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.common.exception.ConflictException;
import vn.bluemoon.common.exception.ResourceNotFoundException;
import vn.bluemoon.household.dto.ChangeHouseholdHeadRequest;
import vn.bluemoon.household.dto.CreateHouseholdRequest;
import vn.bluemoon.household.dto.CreateInitialResidentPayload;
import vn.bluemoon.household.dto.EndHouseholdRequest;
import vn.bluemoon.household.dto.HouseholdDetailResponse;
import vn.bluemoon.household.dto.HouseholdResponse;
import vn.bluemoon.household.dto.UpdateHouseholdRequest;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;
import vn.bluemoon.household.repository.HouseholdRepository;
import vn.bluemoon.resident.entity.ResidencyChangeType;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.resident.entity.ResidentStatus;
import vn.bluemoon.resident.service.ResidentHouseholdSupportService;

/**
 * Administrative household lifecycle service enforcing lock ordering
 * ({@code Apartment -> Household -> Resident (id ASC)}), single active household per apartment,
 * residency change tracking, and audit logging.
 */
@Service
public class HouseholdService {

    public static final String ENTITY_TYPE_HOUSEHOLD = "HOUSEHOLD";
    public static final String ACTION_CREATE = "HOUSEHOLD_CREATE";
    public static final String ACTION_UPDATE = "HOUSEHOLD_UPDATE";
    public static final String ACTION_CHANGE_HEAD = "HOUSEHOLD_CHANGE_HEAD";
    public static final String ACTION_END = "HOUSEHOLD_END";

    private final HouseholdRepository householdRepository;
    private final ApartmentQueryService apartmentQueryService;
    private final ResidentHouseholdSupportService residentSupportService;
    private final AuditLogService auditLogService;

    public HouseholdService(
            HouseholdRepository householdRepository,
            ApartmentQueryService apartmentQueryService,
            ResidentHouseholdSupportService residentSupportService,
            AuditLogService auditLogService) {
        this.householdRepository = householdRepository;
        this.apartmentQueryService = apartmentQueryService;
        this.residentSupportService = residentSupportService;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public PageResponse<HouseholdResponse> listHouseholds(
            Long apartmentId,
            HouseholdStatus status,
            String keyword,
            int page,
            int size,
            String sortParam) {
        String normalizedKeyword = (keyword == null || keyword.isBlank()) ? null : keyword.trim();
        Pageable pageable = PageRequest.of(page, size, HouseholdMapper.parseSort(sortParam));
        Page<Household> result = householdRepository.searchHouseholds(
                apartmentId, status, normalizedKeyword, pageable);
        return PageResponse.from(result, HouseholdMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public HouseholdDetailResponse getHouseholdById(Long householdId) {
        Objects.requireNonNull(householdId, "householdId must not be null");
        Household household = householdRepository.findWithDetailsByIdAndDeletedFalse(householdId)
                .orElseThrow(() -> new ResourceNotFoundException("Household not found"));
        List<Resident> members = residentSupportService.findAllNonDeletedByHouseholdId(household.getId());
        return HouseholdMapper.toDetailResponse(household, members);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public HouseholdDetailResponse createHousehold(Long actorUserId, CreateHouseholdRequest request) {
        Objects.requireNonNull(actorUserId, "actorUserId must not be null");
        Objects.requireNonNull(request, "request must not be null");

        Apartment apartment = apartmentQueryService.findEntityByIdForUpdate(request.apartmentId())
                .orElseThrow(() -> new ResourceNotFoundException("Apartment not found"));
        if (apartment.getStatus() == ApartmentStatus.NOT_HANDED_OVER) {
            throw new BusinessRuleException("Cannot create household for an apartment that is NOT_HANDED_OVER");
        }
        if (householdRepository.findActiveByApartmentIdForUpdate(apartment.getId()).isPresent()) {
            throw new ConflictException("Apartment already has an active household");
        }

        String normalizedCode = request.code().trim();
        if (householdRepository.existsByCodeIgnoreCase(normalizedCode)) {
            throw new ConflictException("Household code already exists");
        }

        CreateInitialResidentPayload headPayload = request.headResident();
        if (residentSupportService.existsByIdentityNumber(headPayload.identityNumber())) {
            throw new ConflictException("Resident identity number already exists");
        }

        Household household = new Household();
        household.setApartment(apartment);
        household.setHeadResident(null);
        household.setCode(normalizedCode);
        household.setStatus(HouseholdStatus.ACTIVE);
        household.setStartDate(request.startDate());
        household.setEndDate(null);
        household.setDeleted(false);
        household = householdRepository.saveAndFlush(household);

        Resident headResident = residentSupportService.createInitialHeadResident(
                household,
                headPayload.fullName(),
                headPayload.dateOfBirth(),
                headPayload.gender(),
                headPayload.identityNumber(),
                headPayload.phone(),
                headPayload.relationshipToHead(),
                headPayload.residenceType());

        household.setHeadResident(headResident);
        household = householdRepository.saveAndFlush(household);
        apartmentQueryService.updateStatus(apartment, ApartmentStatus.OCCUPIED);

        residentSupportService.recordResidencyChange(
                headResident, null, household, actorUserId,
                ResidencyChangeType.MOVE_IN, request.startDate(), null);

        logHouseholdAction(actorUserId, ACTION_CREATE, household.getId(),
                "code", household.getCode(),
                "apartmentId", apartment.getId(),
                "apartmentCode", apartment.getCode(),
                "headResidentId", headResident.getId(),
                "startDate", household.getStartDate().toString());
        return HouseholdMapper.toDetailResponse(household, List.of(headResident));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public HouseholdResponse updateHousehold(Long actorUserId, Long householdId, UpdateHouseholdRequest request) {
        Objects.requireNonNull(actorUserId, "actorUserId must not be null");
        Objects.requireNonNull(householdId, "householdId must not be null");
        Objects.requireNonNull(request, "request must not be null");

        Household household = householdRepository.findByIdForUpdate(householdId)
                .orElseThrow(() -> new ResourceNotFoundException("Household not found"));
        String normalizedCode = request.code().trim();
        if (householdRepository.existsByCodeIgnoreCaseAndIdNot(normalizedCode, householdId)) {
            throw new ConflictException("Household code already exists");
        }
        if (household.getEndDate() != null && request.startDate().isAfter(household.getEndDate())) {
            throw new BusinessRuleException("startDate must not be after endDate");
        }

        String previousCode = household.getCode();
        LocalDate previousStartDate = household.getStartDate();
        household.setCode(normalizedCode);
        household.setStartDate(request.startDate());
        Household saved = householdRepository.saveAndFlush(household);

        logHouseholdAction(actorUserId, ACTION_UPDATE, saved.getId(),
                "previousCode", previousCode,
                "newCode", saved.getCode(),
                "previousStartDate", previousStartDate.toString(),
                "newStartDate", saved.getStartDate().toString());
        return HouseholdMapper.toResponse(saved);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public HouseholdDetailResponse changeHouseholdHead(
            Long actorUserId, Long householdId, ChangeHouseholdHeadRequest request) {
        Objects.requireNonNull(actorUserId, "actorUserId must not be null");
        Objects.requireNonNull(householdId, "householdId must not be null");
        Objects.requireNonNull(request, "request must not be null");

        Household household = householdRepository.findByIdForUpdate(householdId)
                .orElseThrow(() -> new ResourceNotFoundException("Household not found"));
        if (household.getStatus() != HouseholdStatus.ACTIVE) {
            throw new ConflictException("Only ACTIVE households can change head resident");
        }
        if (request.effectiveDate().isBefore(household.getStartDate())) {
            throw new BusinessRuleException("effectiveDate must not be before household startDate");
        }

        Long oldHeadId = household.getHeadResident() != null ? household.getHeadResident().getId() : null;
        Long newHeadId = request.headResidentId();
        if (newHeadId.equals(oldHeadId)) {
            throw new BusinessRuleException("Resident is already the head of this household");
        }

        List<Resident> locked = residentSupportService.lockByIdsOrderByIdAsc(
                oldHeadId != null ? List.of(oldHeadId, newHeadId) : List.of(newHeadId));
        Resident newHead = locked.stream()
                .filter(resident -> resident.getId().equals(newHeadId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Resident not found"));

        if (!newHead.getHousehold().getId().equals(householdId)) {
            throw new BusinessRuleException("New head resident must belong to this household");
        }
        if (newHead.getStatus() != ResidentStatus.ACTIVE) {
            throw new BusinessRuleException("New head resident must be ACTIVE");
        }

        household.setHeadResident(newHead);
        household = householdRepository.saveAndFlush(household);

        String normalizedReason = normalizeOptional(request.reason());
        residentSupportService.recordResidencyChange(
                newHead, household, household, actorUserId,
                ResidencyChangeType.HEAD_CHANGE, request.effectiveDate(), normalizedReason);

        logHouseholdAction(actorUserId, ACTION_CHANGE_HEAD, household.getId(),
                "code", household.getCode(),
                "previousHeadResidentId", oldHeadId,
                "newHeadResidentId", newHead.getId(),
                "effectiveDate", request.effectiveDate().toString(),
                "reason", normalizedReason);
        List<Resident> members = residentSupportService.findAllNonDeletedByHouseholdId(household.getId());
        return HouseholdMapper.toDetailResponse(household, members);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public HouseholdDetailResponse endHousehold(
            Long actorUserId, Long householdId, EndHouseholdRequest request) {
        Objects.requireNonNull(actorUserId, "actorUserId must not be null");
        Objects.requireNonNull(householdId, "householdId must not be null");
        Objects.requireNonNull(request, "request must not be null");

        Long apartmentId = householdRepository.findApartmentIdByIdAndDeletedFalse(householdId)
                .orElseThrow(() -> new ResourceNotFoundException("Household not found"));
        Optional<Apartment> lockedApartment = apartmentQueryService.findEntityByIdForUpdate(apartmentId);
        Household household = householdRepository.findByIdForUpdate(householdId)
                .orElseThrow(() -> new ResourceNotFoundException("Household not found"));

        if (household.getStatus() != HouseholdStatus.ACTIVE) {
            throw new ConflictException("Household is already ended");
        }
        if (request.endDate().isBefore(household.getStartDate())) {
            throw new BusinessRuleException("endDate must not be before startDate");
        }
        Apartment apartment = lockedApartment
                .orElseThrow(() -> new ResourceNotFoundException("Apartment not found"));

        household.setStatus(HouseholdStatus.ENDED);
        household.setEndDate(request.endDate());
        household = householdRepository.saveAndFlush(household);
        apartmentQueryService.updateStatus(apartment, ApartmentStatus.VACANT);

        logHouseholdAction(actorUserId, ACTION_END, household.getId(),
                "code", household.getCode(),
                "apartmentId", apartment.getId(),
                "apartmentCode", apartment.getCode(),
                "endDate", request.endDate().toString(),
                "reason", normalizeOptional(request.reason()));
        List<Resident> members = residentSupportService.findAllNonDeletedByHouseholdId(household.getId());
        return HouseholdMapper.toDetailResponse(household, members);
    }

    private void logHouseholdAction(Long actorUserId, String action, Long entityId, Object... kvPairs) {
        Map<String, Object> detail = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kvPairs.length; i += 2) {
            detail.put(String.valueOf(kvPairs[i]), kvPairs[i + 1]);
        }
        auditLogService.log(actorUserId, action, ENTITY_TYPE_HOUSEHOLD, entityId, detail);
    }

    private static String normalizeOptional(String raw) {
        return (raw == null || raw.isBlank()) ? null : raw.trim();
    }
}
