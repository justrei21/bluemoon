package vn.bluemoon.resident.service;

import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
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
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;
import vn.bluemoon.household.service.HouseholdQueryService;
import vn.bluemoon.resident.dto.RecordResidencyChangeRequest;
import vn.bluemoon.resident.dto.ResidencyChangeResponse;
import vn.bluemoon.resident.entity.ResidencyChange;
import vn.bluemoon.resident.entity.ResidencyChangeType;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.resident.entity.ResidentStatus;
import vn.bluemoon.resident.repository.ResidencyChangeRepository;
import vn.bluemoon.resident.repository.ResidentRepository;
import vn.bluemoon.user.entity.User;

/**
 * Append-only residency change service handling all 7 {@link ResidencyChangeType} events
 * with deadlock-free {@code Household (id ASC) -> Resident (id ASC)} locking and audit logging.
 */
@Service
public class ResidencyChangeService {

    public static final String ENTITY_TYPE_RESIDENCY_CHANGE = "RESIDENCY_CHANGE";
    public static final String ACTION_RECORD_CHANGE = "RESIDENCY_CHANGE_RECORD";

    private record ChangeTransition(Household fromHousehold, Household toHousehold) {}

    private final ResidentRepository residentRepository;
    private final ResidencyChangeRepository residencyChangeRepository;
    private final HouseholdQueryService householdQueryService;
    private final AuditLogService auditLogService;
    private final EntityManager entityManager;

    public ResidencyChangeService(
            ResidentRepository residentRepository,
            ResidencyChangeRepository residencyChangeRepository,
            HouseholdQueryService householdQueryService,
            AuditLogService auditLogService,
            EntityManager entityManager) {
        this.residentRepository = residentRepository;
        this.residencyChangeRepository = residencyChangeRepository;
        this.householdQueryService = householdQueryService;
        this.auditLogService = auditLogService;
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public PageResponse<ResidencyChangeResponse> listResidencyChanges(
            Long residentId, Long householdId, Long apartmentId, ResidencyChangeType type,
            LocalDate fromDate, LocalDate toDate, int page, int size, String sortParam) {
        if (fromDate != null && toDate != null && toDate.isBefore(fromDate)) {
            throw new BusinessRuleException("toDate must not be before fromDate");
        }
        Pageable pageable = PageRequest.of(page, size, ResidentMapper.parseChangeSort(sortParam));
        Page<ResidencyChange> result = residencyChangeRepository.searchResidencyChanges(
                residentId, householdId, apartmentId, type, fromDate, toDate, pageable);
        return PageResponse.from(result, ResidentMapper::toChangeResponse);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ResidencyChangeResponse recordResidencyChange(Long actorUserId, RecordResidencyChangeRequest request) {
        Objects.requireNonNull(actorUserId, "actorUserId must not be null");
        Objects.requireNonNull(request, "request must not be null");

        ResidencyChangeType type = request.type();
        ResidentMapper.validateTargetPresence(type, request.toHouseholdId());

        Long currentHouseholdId = residentRepository.findHouseholdIdByIdAndDeletedFalse(request.residentId())
                .orElseThrow(() -> new ResourceNotFoundException("Resident not found"));
        ResidentMapper.validateTargetRelation(type, currentHouseholdId, request.toHouseholdId());

        Map<Long, Household> lockedHouseholds = lockHouseholdsOrdered(currentHouseholdId, request.toHouseholdId());
        Household currentHousehold = lockedHouseholds.get(currentHouseholdId);
        Household targetHousehold = request.toHouseholdId() != null
                ? lockedHouseholds.get(request.toHouseholdId())
                : null;

        Long oldHeadId = currentHousehold.getHeadResident() != null
                ? currentHousehold.getHeadResident().getId()
                : null;
        Resident resident;
        Resident oldHead = null;
        if (type == ResidencyChangeType.HEAD_CHANGE) {
            List<Long> residentIds = Stream.of(oldHeadId, request.residentId())
                    .filter(Objects::nonNull).distinct().sorted().toList();
            List<Resident> locked = residentRepository.findAllByIdInForUpdateOrderByIdAsc(residentIds);
            resident = locked.stream().filter(r -> r.getId().equals(request.residentId())).findFirst()
                    .orElseThrow(() -> new ResourceNotFoundException("Resident not found"));
            if (oldHeadId != null) {
                oldHead = locked.stream().filter(r -> r.getId().equals(oldHeadId)).findFirst().orElse(null);
            }
        } else {
            resident = residentRepository.findByIdForUpdate(request.residentId())
                    .orElseThrow(() -> new ResourceNotFoundException("Resident not found"));
        }

        if (!resident.getHousehold().getId().equals(currentHouseholdId)) {
            throw new ConflictException("Resident household changed concurrently, please retry");
        }
        if (request.effectiveDate().isBefore(resident.getDateOfBirth())) {
            throw new BusinessRuleException("effectiveDate must not be before resident dateOfBirth");
        }

        String normalizedRel = ResidentMapper.normalizeOptional(request.relationshipToHead());
        String normalizedReason = ResidentMapper.normalizeOptional(request.reason());
        ChangeTransition transition = applyTransition(
                type, resident, currentHousehold, targetHousehold, oldHead, request.effectiveDate(), normalizedRel);

        residentRepository.saveAndFlush(resident);
        entityManager.flush();

        ResidencyChange change = new ResidencyChange();
        change.setResident(resident);
        change.setFromHousehold(transition.fromHousehold());
        change.setToHousehold(transition.toHousehold());
        change.setRecordedBy(entityManager.getReference(User.class, actorUserId));
        change.setType(type);
        change.setEffectiveDate(request.effectiveDate());
        change.setReason(normalizedReason);
        ResidencyChange saved = residencyChangeRepository.saveAndFlush(change);

        logChangeAction(actorUserId, saved.getId(), resident.getId(), type, transition,
                request.effectiveDate(), normalizedReason);
        ResidencyChange hydrated = residencyChangeRepository.findWithDetailsById(saved.getId()).orElse(saved);
        return ResidentMapper.toChangeResponse(hydrated);
    }

    private Map<Long, Household> lockHouseholdsOrdered(Long currentHouseholdId, Long toHouseholdId) {
        List<Long> sortedIds = Stream.of(currentHouseholdId, toHouseholdId)
                .filter(Objects::nonNull).distinct().sorted().toList();
        Map<Long, Household> result = new LinkedHashMap<>();
        for (Long id : sortedIds) {
            Household household = householdQueryService.findEntityByIdForUpdate(id)
                    .orElseThrow(() -> new ResourceNotFoundException("Household not found"));
            result.put(id, household);
        }
        return result;
    }

    private ChangeTransition applyTransition(
            ResidencyChangeType type, Resident resident, Household currentHousehold,
            Household targetHousehold, Resident oldHead, LocalDate effectiveDate, String normalizedRel) {
        return switch (type) {
            case MOVE_IN -> applyMoveIn(resident, targetHousehold, effectiveDate, normalizedRel);
            case TRANSFER -> applyTransfer(resident, currentHousehold, targetHousehold, effectiveDate, normalizedRel);
            case MOVE_OUT -> applyMoveOut(resident, currentHousehold, effectiveDate);
            case DEATH -> applyDeath(resident, currentHousehold);
            case BIRTH -> applyBirth(resident, currentHousehold, effectiveDate, normalizedRel);
            case HEAD_CHANGE -> applyHeadChange(resident, currentHousehold, oldHead, effectiveDate, normalizedRel);
            case CORRECTION -> applyCorrection(resident, currentHousehold, normalizedRel);
        };
    }

    private ChangeTransition applyMoveIn(
            Resident resident, Household targetHousehold, LocalDate effectiveDate, String normalizedRel) {
        if (resident.getStatus() == ResidentStatus.DECEASED) {
            throw new ConflictException("Deceased resident cannot move in");
        }
        if (resident.getStatus() == ResidentStatus.ACTIVE) {
            throw new ConflictException("Resident is already ACTIVE; use TRANSFER to move between households");
        }
        ResidentMapper.requireActiveTargetHousehold(targetHousehold, effectiveDate);
        resident.setHousehold(targetHousehold);
        resident.setStatus(ResidentStatus.ACTIVE);
        ResidentMapper.applyMoveOrTransferRelationship(resident, normalizedRel);
        return new ChangeTransition(null, targetHousehold);
    }

    private ChangeTransition applyTransfer(
            Resident resident, Household currentHousehold, Household targetHousehold,
            LocalDate effectiveDate, String normalizedRel) {
        if (resident.getStatus() == ResidentStatus.DECEASED) {
            throw new ConflictException("Cannot transfer a DECEASED resident");
        }
        if (resident.getStatus() != ResidentStatus.ACTIVE) {
            throw new ConflictException("Only ACTIVE residents can be transferred");
        }
        ResidentMapper.ensureNotHeadOfActiveHousehold(currentHousehold, resident, "transfer");
        ResidentMapper.requireActiveTargetHousehold(targetHousehold, effectiveDate);
        resident.setHousehold(targetHousehold);
        resident.setStatus(ResidentStatus.ACTIVE);
        ResidentMapper.applyMoveOrTransferRelationship(resident, normalizedRel);
        return new ChangeTransition(currentHousehold, targetHousehold);
    }

    private ChangeTransition applyMoveOut(Resident resident, Household currentHousehold, LocalDate effectiveDate) {
        if (resident.getStatus() != ResidentStatus.ACTIVE) {
            throw new ConflictException("Only ACTIVE residents can move out");
        }
        ResidentMapper.ensureNotHeadOfActiveHousehold(currentHousehold, resident, "move out");
        if (effectiveDate.isBefore(currentHousehold.getStartDate())) {
            throw new BusinessRuleException("effectiveDate must not be before household startDate");
        }
        resident.setStatus(ResidentStatus.MOVED_OUT);
        return new ChangeTransition(currentHousehold, null);
    }

    private ChangeTransition applyDeath(Resident resident, Household currentHousehold) {
        if (resident.getStatus() == ResidentStatus.DECEASED) {
            throw new ConflictException("Resident is already recorded as DECEASED");
        }
        ResidentMapper.ensureNotHeadOfActiveHousehold(currentHousehold, resident, "record DEATH for");
        resident.setStatus(ResidentStatus.DECEASED);
        return new ChangeTransition(currentHousehold, null);
    }

    private ChangeTransition applyBirth(
            Resident resident, Household currentHousehold, LocalDate effectiveDate, String normalizedRel) {
        if (currentHousehold.getStatus() != HouseholdStatus.ACTIVE) {
            throw new ConflictException("Household must be ACTIVE to record BIRTH");
        }
        if (resident.getStatus() != ResidentStatus.ACTIVE) {
            throw new ConflictException("Only ACTIVE residents can record BIRTH");
        }
        if (effectiveDate.isBefore(currentHousehold.getStartDate())) {
            throw new BusinessRuleException("effectiveDate must not be before household startDate");
        }
        if (normalizedRel != null) {
            resident.setRelationshipToHead(normalizedRel);
        }
        return new ChangeTransition(null, currentHousehold);
    }

    private ChangeTransition applyHeadChange(
            Resident resident, Household currentHousehold, Resident oldHead,
            LocalDate effectiveDate, String normalizedRel) {
        if (currentHousehold.getStatus() != HouseholdStatus.ACTIVE) {
            throw new ConflictException("Only ACTIVE households can change head resident");
        }
        if (effectiveDate.isBefore(currentHousehold.getStartDate())) {
            throw new BusinessRuleException("effectiveDate must not be before household startDate");
        }
        if (currentHousehold.getHeadResident() != null
                && currentHousehold.getHeadResident().getId().equals(resident.getId())) {
            throw new BusinessRuleException("Resident is already the head of this household");
        }
        if (resident.getStatus() != ResidentStatus.ACTIVE) {
            throw new BusinessRuleException("New head resident must be ACTIVE");
        }
        currentHousehold.setHeadResident(resident);
        if (oldHead != null && ResidentMapper.isHeadLabel(oldHead.getRelationshipToHead())) {
            oldHead.setRelationshipToHead(ResidentMapper.DEFAULT_MEMBER_LABEL);
        }
        resident.setRelationshipToHead(normalizedRel != null ? normalizedRel : ResidentMapper.DEFAULT_HEAD_LABEL);
        return new ChangeTransition(currentHousehold, currentHousehold);
    }

    private ChangeTransition applyCorrection(Resident resident, Household currentHousehold, String normalizedRel) {
        if (normalizedRel != null) {
            resident.setRelationshipToHead(normalizedRel);
        }
        return new ChangeTransition(currentHousehold, currentHousehold);
    }

    private void logChangeAction(
            Long actorUserId, Long changeId, Long residentId, ResidencyChangeType type,
            ChangeTransition transition, LocalDate effectiveDate, String reason) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("residentId", residentId);
        detail.put("type", type.name());
        detail.put("fromHouseholdId", transition.fromHousehold() != null ? transition.fromHousehold().getId() : null);
        detail.put("toHouseholdId", transition.toHousehold() != null ? transition.toHousehold().getId() : null);
        detail.put("effectiveDate", effectiveDate.toString());
        detail.put("reason", reason);
        auditLogService.log(actorUserId, ACTION_RECORD_CHANGE, ENTITY_TYPE_RESIDENCY_CHANGE, changeId, detail);
    }
}
