package vn.bluemoon.resident.service;

import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.audit.service.AuditLogService;
import vn.bluemoon.common.dto.PageResponse;
import vn.bluemoon.common.exception.ConflictException;
import vn.bluemoon.common.exception.ResourceNotFoundException;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;
import vn.bluemoon.household.service.HouseholdQueryService;
import vn.bluemoon.resident.dto.ConvertPermanentRequest;
import vn.bluemoon.resident.dto.CreateTemporaryResidenceRequest;
import vn.bluemoon.resident.dto.TemporaryResidenceResponse;
import vn.bluemoon.resident.entity.ResidenceType;
import vn.bluemoon.resident.entity.ResidencyChange;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.resident.entity.ResidentStatus;
import vn.bluemoon.resident.entity.TemporaryResidence;
import vn.bluemoon.resident.entity.TemporaryStayStatus;
import vn.bluemoon.resident.repository.ResidencyChangeRepository;
import vn.bluemoon.resident.repository.ResidentRepository;
import vn.bluemoon.resident.repository.TemporaryResidenceRepository;
import vn.bluemoon.user.entity.User;

/**
 * Administrative service for temporary residence registration, lifecycle transitions,
 * and permanent-resident conversion with deadlock-free {@code Household -> Resident -> Stay} locking.
 */
@Service
public class TemporaryResidenceService {

    public static final String ENTITY_TYPE = "TEMPORARY_RESIDENCE";
    public static final String ACTION_CREATE = "TEMPORARY_RESIDENCE_CREATE";
    public static final String ACTION_END = "TEMPORARY_RESIDENCE_END";
    public static final String ACTION_CANCEL = "TEMPORARY_RESIDENCE_CANCEL";
    public static final String ACTION_CONVERT = "TEMPORARY_RESIDENCE_CONVERT_PERMANENT";

    private final TemporaryResidenceRepository temporaryResidenceRepository;
    private final ResidentRepository residentRepository;
    private final ResidencyChangeRepository residencyChangeRepository;
    private final HouseholdQueryService householdQueryService;
    private final AuditLogService auditLogService;
    private final EntityManager entityManager;
    private final Clock clock;

    public TemporaryResidenceService(
            TemporaryResidenceRepository temporaryResidenceRepository,
            ResidentRepository residentRepository,
            ResidencyChangeRepository residencyChangeRepository,
            HouseholdQueryService householdQueryService,
            AuditLogService auditLogService,
            EntityManager entityManager,
            Clock clock) {
        this.temporaryResidenceRepository = temporaryResidenceRepository;
        this.residentRepository = residentRepository;
        this.residencyChangeRepository = residencyChangeRepository;
        this.householdQueryService = householdQueryService;
        this.auditLogService = auditLogService;
        this.entityManager = entityManager;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<TemporaryResidenceResponse> listTemporaryResidences(
            Long residentId, Long householdId, Long apartmentId, TemporaryStayStatus status,
            LocalDate fromDate, LocalDate toDate, String keyword, int page, int size, String sortParam) {
        TemporaryStayMapper.validateDateRange(fromDate, toDate);
        Pageable pageable = PageRequest.of(page, size, TemporaryStayMapper.parseResidenceSort(sortParam));
        Page<TemporaryResidence> result = temporaryResidenceRepository.searchTemporaryResidences(
                residentId, householdId, apartmentId, status, fromDate, toDate,
                TemporaryStayMapper.normalizeOptional(keyword), pageable);
        return PageResponse.from(result, TemporaryStayMapper::toResidenceResponse);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public TemporaryResidenceResponse createTemporaryResidence(
            Long actorUserId, CreateTemporaryResidenceRequest request) {
        Objects.requireNonNull(actorUserId, "actorUserId must not be null");
        Objects.requireNonNull(request, "request must not be null");
        TemporaryStayMapper.validateDateRange(request.fromDate(), request.toDate());
        return request.residentId() == null
                ? createWithNewResident(actorUserId, request)
                : createWithExistingResident(actorUserId, request);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public TemporaryResidenceResponse endTemporaryResidence(Long actorUserId, Long id) {
        return transitionStatus(actorUserId, id, TemporaryStayStatus.ENDED, ACTION_END);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public TemporaryResidenceResponse cancelTemporaryResidence(Long actorUserId, Long id) {
        return transitionStatus(actorUserId, id, TemporaryStayStatus.CANCELLED, ACTION_CANCEL);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public TemporaryResidenceResponse convertToPermanent(
            Long actorUserId, Long id, ConvertPermanentRequest request) {
        Objects.requireNonNull(actorUserId, "actorUserId must not be null");
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(request, "request must not be null");

        TemporaryResidenceRepository.HeaderIds header = temporaryResidenceRepository.findHeaderIdsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Temporary residence not found"));
        Long currentHouseholdId = residentRepository.findHouseholdIdByIdAndDeletedFalse(header.getResidentId())
                .orElseThrow(() -> new ConflictException("Cannot convert a deleted resident to permanent"));

        Map<Long, Household> lockedHouseholds = lockHouseholds(currentHouseholdId, header.getHouseholdId(), true);
        Household currentHousehold = lockedHouseholds.get(currentHouseholdId);
        Household trHousehold = lockedHouseholds.get(header.getHouseholdId());

        Resident resident = residentRepository.findByIdForUpdate(header.getResidentId())
                .orElseThrow(() -> new ConflictException("Cannot convert a deleted resident to permanent"));
        if (!resident.getHousehold().getId().equals(currentHouseholdId)) {
            throw new ConflictException("Resident household changed concurrently, please retry");
        }
        TemporaryResidence record = temporaryResidenceRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Temporary residence not found"));
        TemporaryStayMapper.validateConvertPreconditions(record, resident, currentHousehold, trHousehold, request);

        record.setStatus(TemporaryStayStatus.ENDED);
        List<TemporaryResidence> otherActives = temporaryResidenceRepository.findAllByResidentIdAndStatusAndIdNot(
                resident.getId(), TemporaryStayStatus.ACTIVE, record.getId());
        otherActives.forEach(other -> other.setStatus(TemporaryStayStatus.ENDED));

        resident.setHousehold(trHousehold);
        resident.setResidenceType(ResidenceType.PERMANENT);
        resident.setStatus(ResidentStatus.ACTIVE);
        resident.setRelationshipToHead(request.relationshipToHead().trim());
        residentRepository.saveAndFlush(resident);
        temporaryResidenceRepository.saveAndFlush(record);
        if (!otherActives.isEmpty()) temporaryResidenceRepository.saveAllAndFlush(otherActives);

        User recorder = entityManager.getReference(User.class, actorUserId);
        ResidencyChange savedChange = residencyChangeRepository.saveAndFlush(
                TemporaryStayMapper.buildConvertMoveInChange(resident, trHousehold, recorder, request));
        auditLogService.log(actorUserId, ACTION_CONVERT, ENTITY_TYPE, record.getId(), TemporaryStayMapper.buildDetail(
                "residentId", resident.getId(), "householdId", trHousehold.getId(),
                "residencyChangeId", savedChange.getId(), "effectiveDate", request.effectiveDate().toString(),
                "relationshipToHead", resident.getRelationshipToHead()));
        return hydrateResponse(record);
    }

    private TemporaryResidenceResponse createWithNewResident(
            Long actorUserId, CreateTemporaryResidenceRequest request) {
        String normalizedName = TemporaryStayMapper.validateNewResidentInput(request, clock);
        Household targetHousehold = householdQueryService.findEntityByIdForUpdate(request.householdId())
                .orElseThrow(() -> new ResourceNotFoundException("Household not found"));
        if (targetHousehold.getStatus() != HouseholdStatus.ACTIVE) {
            throw new ConflictException("Only ACTIVE households can register temporary residence");
        }
        TemporaryStayMapper.validateEffectiveBounds(
                request.fromDate(), request.dateOfBirth(), targetHousehold.getStartDate(), "fromDate");

        String normalizedIdentity = TemporaryStayMapper.normalizeOptional(request.identityNumber());
        if (normalizedIdentity != null && residentRepository.existsByIdentityNumberIgnoreCase(normalizedIdentity)) {
            throw new ConflictException("Resident identity number already exists");
        }
        Resident resident = TemporaryStayMapper.buildNewTemporaryResident(
                request, targetHousehold, normalizedName, normalizedIdentity);
        return saveStayAndLog(actorUserId, saveResidentOrConflictOnDuplicate(resident), targetHousehold, request, true);
    }

    private TemporaryResidenceResponse createWithExistingResident(
            Long actorUserId, CreateTemporaryResidenceRequest request) {
        Long currentHouseholdId = residentRepository.findHouseholdIdByIdAndDeletedFalse(request.residentId())
                .orElseThrow(() -> new ResourceNotFoundException("Resident not found"));
        Map<Long, Household> locked = lockHouseholds(currentHouseholdId, request.householdId(), true);
        Household currentHousehold = locked.get(currentHouseholdId);
        Household targetHousehold = locked.get(request.householdId());

        Resident resident = residentRepository.findByIdForUpdate(request.residentId())
                .orElseThrow(() -> new ResourceNotFoundException("Resident not found"));
        if (!resident.getHousehold().getId().equals(currentHouseholdId)) {
            throw new ConflictException("Resident household changed concurrently, please retry");
        }
        TemporaryStayMapper.validateExistingForTempStay(resident, targetHousehold, request);
        if (temporaryResidenceRepository.existsOverlappingActive(
                resident.getId(), request.fromDate(), request.toDate(), null)) {
            throw new ConflictException("Resident already has an overlapping ACTIVE temporary residence");
        }

        boolean changingHousehold = !currentHouseholdId.equals(targetHousehold.getId());
        if (changingHousehold) {
            ResidentMapper.ensureNotHeadOfActiveHousehold(currentHousehold, resident, "move");
            resident.setHousehold(targetHousehold);
        }
        String normalizedRel = TemporaryStayMapper.normalizeOptional(request.relationshipToHead());
        if (normalizedRel != null) {
            resident.setRelationshipToHead(normalizedRel);
        } else if (changingHousehold && ResidentMapper.isHeadLabel(resident.getRelationshipToHead())) {
            resident.setRelationshipToHead(ResidentMapper.DEFAULT_MEMBER_LABEL);
        }
        resident.setStatus(ResidentStatus.ACTIVE);
        residentRepository.saveAndFlush(resident);
        return saveStayAndLog(actorUserId, resident, targetHousehold, request, false);
    }

    private TemporaryResidenceResponse saveStayAndLog(
            Long actorUserId, Resident resident, Household targetHousehold,
            CreateTemporaryResidenceRequest request, boolean createdNewResident) {
        TemporaryResidence saved = temporaryResidenceRepository.saveAndFlush(
                TemporaryStayMapper.buildActiveStay(resident, targetHousehold, request));
        auditLogService.log(actorUserId, ACTION_CREATE, ENTITY_TYPE, saved.getId(), TemporaryStayMapper.buildDetail(
                "residentId", resident.getId(), "householdId", targetHousehold.getId(),
                "createdNewResident", createdNewResident,
                "fromDate", saved.getFromDate().toString(), "toDate", saved.getToDate().toString()));
        return hydrateResponse(saved);
    }

    private TemporaryResidenceResponse transitionStatus(
            Long actorUserId, Long id, TemporaryStayStatus targetStatus, String action) {
        Objects.requireNonNull(actorUserId, "actorUserId must not be null");
        Objects.requireNonNull(id, "id must not be null");
        TemporaryResidenceRepository.HeaderIds header = temporaryResidenceRepository.findHeaderIdsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Temporary residence not found"));
        Long currentHouseholdId = residentRepository.findHouseholdIdByIdAndDeletedFalse(header.getResidentId())
                .orElse(null);
        Map<Long, Household> lockedHouseholds = lockHouseholds(currentHouseholdId, header.getHouseholdId(), false);
        Resident resident = residentRepository.findByIdForUpdate(header.getResidentId()).orElse(null);
        if (resident != null && currentHouseholdId != null
                && !resident.getHousehold().getId().equals(currentHouseholdId)) {
            throw new ConflictException("Resident household changed concurrently, please retry");
        }
        TemporaryResidence record = temporaryResidenceRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Temporary residence not found"));
        if (record.getStatus() != TemporaryStayStatus.ACTIVE) {
            String verb = targetStatus == TemporaryStayStatus.ENDED ? "ended" : "cancelled";
            throw new ConflictException("Only ACTIVE temporary residence can be " + verb);
        }

        record.setStatus(targetStatus);
        if (resident != null && resident.getResidenceType() == ResidenceType.TEMPORARY
                && resident.getStatus() == ResidentStatus.ACTIVE
                && !temporaryResidenceRepository.existsByResidentIdAndStatusAndIdNot(
                        resident.getId(), TemporaryStayStatus.ACTIVE, record.getId())) {
            Household activeHh = lockedHouseholds.get(resident.getHousehold().getId());
            if (activeHh != null) {
                String op = targetStatus == TemporaryStayStatus.ENDED
                        ? "end temporary residence for" : "cancel temporary residence for";
                ResidentMapper.ensureNotHeadOfActiveHousehold(activeHh, resident, op);
            }
            resident.setStatus(ResidentStatus.INACTIVE);
            residentRepository.saveAndFlush(resident);
        }
        temporaryResidenceRepository.saveAndFlush(record);

        auditLogService.log(actorUserId, action, ENTITY_TYPE, record.getId(), TemporaryStayMapper.buildDetail(
                "residentId", header.getResidentId(), "householdId", header.getHouseholdId(),
                "status", targetStatus.name()));
        return hydrateResponse(record);
    }

    private TemporaryResidenceResponse hydrateResponse(TemporaryResidence record) {
        return TemporaryStayMapper.toResidenceResponse(
                temporaryResidenceRepository.findWithDetailsById(record.getId()).orElse(record));
    }

    private Map<Long, Household> lockHouseholds(Long id1, Long id2, boolean required) {
        Map<Long, Household> result = new LinkedHashMap<>();
        for (Long hid : Stream.of(id1, id2).filter(Objects::nonNull).distinct().sorted().toList()) {
            if (required) {
                result.put(hid, householdQueryService.findEntityByIdForUpdate(hid)
                        .orElseThrow(() -> new ResourceNotFoundException("Household not found")));
            } else {
                householdQueryService.findEntityByIdForUpdate(hid).ifPresent(h -> result.put(hid, h));
            }
        }
        return result;
    }

    private Resident saveResidentOrConflictOnDuplicate(Resident resident) {
        try { return residentRepository.saveAndFlush(resident); }
        catch (DataIntegrityViolationException ex) {
            if (ResidentMapper.isMysqlDuplicateKey(ex)) {
                throw new ConflictException("Resident identity number already exists");
            }
            throw ex;
        }
    }
}
