package vn.bluemoon.resident.service;

import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.audit.service.AuditLogService;
import vn.bluemoon.common.dto.PageResponse;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.common.exception.ConflictException;
import vn.bluemoon.common.exception.ResourceNotFoundException;
import vn.bluemoon.config.AppClockConfig;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;
import vn.bluemoon.household.service.HouseholdQueryService;
import vn.bluemoon.resident.dto.CreateResidentRequest;
import vn.bluemoon.resident.dto.ResidentResponse;
import vn.bluemoon.resident.dto.UpdateResidentRequest;
import vn.bluemoon.resident.entity.ResidenceType;
import vn.bluemoon.resident.entity.ResidencyChange;
import vn.bluemoon.resident.entity.ResidencyChangeType;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.resident.entity.ResidentStatus;
import vn.bluemoon.resident.repository.ResidencyChangeRepository;
import vn.bluemoon.resident.repository.ResidentRepository;
import vn.bluemoon.user.entity.User;

/**
 * Administrative resident CRUD service enforcing identity-number uniqueness,
 * ordered {@code Household -> Resident} locking, active-head protection, and atomic audit logging.
 */
@Service
public class ResidentService {

    public static final String ENTITY_TYPE_RESIDENT = "RESIDENT";
    public static final String ACTION_CREATE = "RESIDENT_CREATE";
    public static final String ACTION_UPDATE = "RESIDENT_UPDATE";
    public static final String ACTION_DELETE = "RESIDENT_DELETE";

    private final ResidentRepository residentRepository;
    private final ResidencyChangeRepository residencyChangeRepository;
    private final HouseholdQueryService householdQueryService;
    private final AuditLogService auditLogService;
    private final EntityManager entityManager;
    private final Clock clock;

    public ResidentService(
            ResidentRepository residentRepository,
            ResidencyChangeRepository residencyChangeRepository,
            HouseholdQueryService householdQueryService,
            AuditLogService auditLogService,
            EntityManager entityManager,
            Clock clock) {
        this.residentRepository = residentRepository;
        this.residencyChangeRepository = residencyChangeRepository;
        this.householdQueryService = householdQueryService;
        this.auditLogService = auditLogService;
        this.entityManager = entityManager;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<ResidentResponse> listResidents(
            String keyword,
            String identityNumber,
            Long householdId,
            String apartmentCode,
            ResidenceType residenceType,
            ResidentStatus status,
            int page,
            int size,
            String sortParam) {
        Pageable pageable = PageRequest.of(page, size, ResidentMapper.parseResidentSort(sortParam));
        Page<Resident> result = residentRepository.searchResidents(
                ResidentMapper.normalizeOptional(keyword),
                ResidentMapper.normalizeOptional(identityNumber),
                householdId,
                ResidentMapper.normalizeOptional(apartmentCode),
                residenceType,
                status,
                pageable);
        return PageResponse.from(result, ResidentMapper::toResidentResponse);
    }

    @Transactional(readOnly = true)
    public ResidentResponse getResidentById(Long residentId) {
        Objects.requireNonNull(residentId, "residentId must not be null");
        Resident resident = residentRepository.findWithHouseholdAndApartmentByIdAndDeletedFalse(residentId)
                .orElseThrow(() -> new ResourceNotFoundException("Resident not found"));
        return ResidentMapper.toResidentResponse(resident);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ResidentResponse createResident(Long actorUserId, CreateResidentRequest request) {
        Objects.requireNonNull(actorUserId, "actorUserId must not be null");
        Objects.requireNonNull(request, "request must not be null");

        Household household = householdQueryService.findEntityByIdForUpdate(request.householdId())
                .orElseThrow(() -> new ResourceNotFoundException("Household not found"));
        if (household.getStatus() != HouseholdStatus.ACTIVE) {
            throw new ConflictException("Only ACTIVE households can add residents");
        }

        validateDateOfBirthNotInFuture(request.dateOfBirth());
        if (request.dateOfBirth().isAfter(request.effectiveDate())) {
            throw new BusinessRuleException("dateOfBirth must not be after effectiveDate");
        }
        if (request.effectiveDate().isBefore(household.getStartDate())) {
            throw new BusinessRuleException("effectiveDate must not be before household startDate");
        }

        String normalizedIdentity = ResidentMapper.normalizeOptional(request.identityNumber());
        if (normalizedIdentity != null && residentRepository.existsByIdentityNumberIgnoreCase(normalizedIdentity)) {
            throw new ConflictException("Resident identity number already exists");
        }

        Resident resident = new Resident();
        resident.setHousehold(household);
        resident.setFullName(request.fullName().trim());
        resident.setDateOfBirth(request.dateOfBirth());
        resident.setGender(request.gender());
        resident.setIdentityNumber(normalizedIdentity);
        resident.setPhone(ResidentMapper.normalizeOptional(request.phone()));
        resident.setRelationshipToHead(request.relationshipToHead().trim());
        resident.setResidenceType(request.residenceType());
        resident.setStatus(ResidentStatus.ACTIVE);
        resident.setDeleted(false);

        Resident saved = saveResidentOrConflictOnDuplicate(resident);

        ResidencyChangeType initialType = request.effectiveDate().equals(request.dateOfBirth())
                ? ResidencyChangeType.BIRTH
                : ResidencyChangeType.MOVE_IN;
        ResidencyChange change = new ResidencyChange();
        change.setResident(saved);
        change.setFromHousehold(null);
        change.setToHousehold(household);
        change.setRecordedBy(entityManager.getReference(User.class, actorUserId));
        change.setType(initialType);
        change.setEffectiveDate(request.effectiveDate());
        change.setReason(ResidentMapper.normalizeOptional(request.reason()));
        residencyChangeRepository.saveAndFlush(change);

        logResidentAction(actorUserId, ACTION_CREATE, saved.getId(),
                "householdId", household.getId(),
                "householdCode", household.getCode(),
                "apartmentCode", household.getApartment().getCode(),
                "fullName", saved.getFullName(),
                "residenceType", saved.getResidenceType().name(),
                "changeType", initialType.name(),
                "effectiveDate", request.effectiveDate().toString());
        return ResidentMapper.toResidentResponse(saved);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ResidentResponse updateResident(Long actorUserId, Long residentId, UpdateResidentRequest request) {
        Objects.requireNonNull(actorUserId, "actorUserId must not be null");
        Objects.requireNonNull(residentId, "residentId must not be null");
        Objects.requireNonNull(request, "request must not be null");

        Resident resident = residentRepository.findByIdForUpdate(residentId)
                .orElseThrow(() -> new ResourceNotFoundException("Resident not found"));

        validateDateOfBirthNotInFuture(request.dateOfBirth());
        if (residencyChangeRepository.existsByResidentIdAndEffectiveDateBefore(residentId, request.dateOfBirth())) {
            throw new BusinessRuleException("dateOfBirth must not be after existing residency change effectiveDate");
        }

        String normalizedIdentity = ResidentMapper.normalizeOptional(request.identityNumber());
        if (normalizedIdentity != null
                && residentRepository.existsByIdentityNumberIgnoreCaseAndIdNot(normalizedIdentity, residentId)) {
            throw new ConflictException("Resident identity number already exists");
        }

        resident.setFullName(request.fullName().trim());
        resident.setDateOfBirth(request.dateOfBirth());
        resident.setGender(request.gender());
        resident.setIdentityNumber(normalizedIdentity);
        resident.setPhone(ResidentMapper.normalizeOptional(request.phone()));
        resident.setRelationshipToHead(request.relationshipToHead().trim());
        resident.setResidenceType(request.residenceType());

        Resident saved = saveResidentOrConflictOnDuplicate(resident);
        Household household = saved.getHousehold();

        logResidentAction(actorUserId, ACTION_UPDATE, saved.getId(),
                "householdId", household.getId(),
                "householdCode", household.getCode(),
                "fullName", saved.getFullName(),
                "residenceType", saved.getResidenceType().name());
        return ResidentMapper.toResidentResponse(saved);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void softDeleteResident(Long actorUserId, Long residentId) {
        Objects.requireNonNull(actorUserId, "actorUserId must not be null");
        Objects.requireNonNull(residentId, "residentId must not be null");

        Long currentHouseholdId = residentRepository.findHouseholdIdByIdAndDeletedFalse(residentId)
                .orElseThrow(() -> new ResourceNotFoundException("Resident not found"));
        Household household = householdQueryService.findEntityByIdForUpdate(currentHouseholdId)
                .orElseThrow(() -> new ResourceNotFoundException("Household not found"));
        Resident resident = residentRepository.findByIdForUpdate(residentId)
                .orElseThrow(() -> new ResourceNotFoundException("Resident not found"));

        if (!resident.getHousehold().getId().equals(currentHouseholdId)) {
            throw new ConflictException("Resident household changed concurrently, please retry");
        }
        if (household.getStatus() == HouseholdStatus.ACTIVE
                && household.getHeadResident() != null
                && household.getHeadResident().getId().equals(resident.getId())) {
            throw new ConflictException("Cannot delete the head resident of an ACTIVE household");
        }

        resident.setDeleted(true);
        residentRepository.saveAndFlush(resident);

        logResidentAction(actorUserId, ACTION_DELETE, resident.getId(),
                "householdId", household.getId(),
                "householdCode", household.getCode(),
                "fullName", resident.getFullName(),
                "status", resident.getStatus().name());
    }

    private Resident saveResidentOrConflictOnDuplicate(Resident resident) {
        try {
            return residentRepository.saveAndFlush(resident);
        } catch (DataIntegrityViolationException ex) {
            if (ResidentMapper.isMysqlDuplicateKey(ex)) {
                throw new ConflictException("Resident identity number already exists");
            }
            throw ex;
        }
    }

    private void validateDateOfBirthNotInFuture(LocalDate dateOfBirth) {
        LocalDate today = LocalDate.now(clock.withZone(AppClockConfig.BUSINESS_ZONE));
        if (dateOfBirth.isAfter(today)) {
            throw new BusinessRuleException("dateOfBirth must not be in the future");
        }
    }

    private void logResidentAction(Long actorUserId, String action, Long entityId, Object... kvPairs) {
        Map<String, Object> detail = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kvPairs.length; i += 2) {
            detail.put(String.valueOf(kvPairs[i]), kvPairs[i + 1]);
        }
        auditLogService.log(actorUserId, action, ENTITY_TYPE_RESIDENT, entityId, detail);
    }
}
