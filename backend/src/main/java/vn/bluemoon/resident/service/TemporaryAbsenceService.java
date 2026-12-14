package vn.bluemoon.resident.service;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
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
import vn.bluemoon.resident.dto.CreateTemporaryAbsenceRequest;
import vn.bluemoon.resident.dto.TemporaryAbsenceResponse;
import vn.bluemoon.resident.entity.ResidenceType;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.resident.entity.ResidentStatus;
import vn.bluemoon.resident.entity.TemporaryAbsence;
import vn.bluemoon.resident.entity.TemporaryStayStatus;
import vn.bluemoon.resident.repository.ResidentRepository;
import vn.bluemoon.resident.repository.TemporaryAbsenceRepository;

/**
 * Administrative service for temporary absence registration and lifecycle transitions
 * for active permanent residents without affecting billing or resident status.
 */
@Service
public class TemporaryAbsenceService {

    public static final String ENTITY_TYPE = "TEMPORARY_ABSENCE";
    public static final String ACTION_CREATE = "TEMPORARY_ABSENCE_CREATE";
    public static final String ACTION_END = "TEMPORARY_ABSENCE_END";
    public static final String ACTION_CANCEL = "TEMPORARY_ABSENCE_CANCEL";

    private final TemporaryAbsenceRepository temporaryAbsenceRepository;
    private final ResidentRepository residentRepository;
    private final HouseholdQueryService householdQueryService;
    private final AuditLogService auditLogService;

    public TemporaryAbsenceService(
            TemporaryAbsenceRepository temporaryAbsenceRepository,
            ResidentRepository residentRepository,
            HouseholdQueryService householdQueryService,
            AuditLogService auditLogService) {
        this.temporaryAbsenceRepository = temporaryAbsenceRepository;
        this.residentRepository = residentRepository;
        this.householdQueryService = householdQueryService;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public PageResponse<TemporaryAbsenceResponse> listTemporaryAbsences(
            Long residentId, Long householdId, Long apartmentId, TemporaryStayStatus status,
            LocalDate fromDate, LocalDate toDate, String keyword, int page, int size, String sortParam) {
        TemporaryStayMapper.validateDateRange(fromDate, toDate);
        Pageable pageable = PageRequest.of(page, size, TemporaryStayMapper.parseAbsenceSort(sortParam));
        Page<TemporaryAbsence> result = temporaryAbsenceRepository.searchTemporaryAbsences(
                residentId, householdId, apartmentId, status, fromDate, toDate,
                TemporaryStayMapper.normalizeOptional(keyword), pageable);
        return PageResponse.from(result, TemporaryStayMapper::toAbsenceResponse);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public TemporaryAbsenceResponse createTemporaryAbsence(
            Long actorUserId, CreateTemporaryAbsenceRequest request) {
        Objects.requireNonNull(actorUserId, "actorUserId must not be null");
        Objects.requireNonNull(request, "request must not be null");
        TemporaryStayMapper.validateDateRange(request.fromDate(), request.toDate());

        Long currentHouseholdId = residentRepository.findHouseholdIdByIdAndDeletedFalse(request.residentId())
                .orElseThrow(() -> new ResourceNotFoundException("Resident not found"));
        Household household = householdQueryService.findEntityByIdForUpdate(currentHouseholdId)
                .orElseThrow(() -> new ResourceNotFoundException("Household not found"));
        Resident resident = residentRepository.findByIdForUpdate(request.residentId())
                .orElseThrow(() -> new ResourceNotFoundException("Resident not found"));
        if (!resident.getHousehold().getId().equals(currentHouseholdId)) {
            throw new ConflictException("Resident household changed concurrently, please retry");
        }

        if (household.getStatus() != HouseholdStatus.ACTIVE) {
            throw new ConflictException("Resident household must be ACTIVE to register temporary absence");
        }
        if (resident.getResidenceType() != ResidenceType.PERMANENT) {
            throw new ConflictException("Only PERMANENT residents can register temporary absence");
        }
        if (resident.getStatus() != ResidentStatus.ACTIVE) {
            throw new ConflictException("Only ACTIVE residents can register temporary absence");
        }
        if (request.fromDate().isBefore(resident.getDateOfBirth())) {
            throw new BusinessRuleException("fromDate must not be before resident dateOfBirth");
        }
        if (request.fromDate().isBefore(household.getStartDate())) {
            throw new BusinessRuleException("fromDate must not be before household startDate");
        }
        if (temporaryAbsenceRepository.existsOverlappingActive(
                resident.getId(), request.fromDate(), request.toDate(), null)) {
            throw new ConflictException("Resident already has an overlapping ACTIVE temporary absence");
        }

        TemporaryAbsence record = new TemporaryAbsence();
        record.setResident(resident);
        record.setFromDate(request.fromDate());
        record.setToDate(request.toDate());
        record.setDestination(request.destination().trim());
        record.setReason(request.reason().trim());
        record.setStatus(TemporaryStayStatus.ACTIVE);
        TemporaryAbsence saved = temporaryAbsenceRepository.saveAndFlush(record);

        logAction(actorUserId, ACTION_CREATE, saved.getId(),
                "residentId", resident.getId(),
                "householdId", household.getId(),
                "fromDate", saved.getFromDate().toString(),
                "toDate", saved.getToDate().toString(),
                "destination", saved.getDestination());
        return TemporaryStayMapper.toAbsenceResponse(
                temporaryAbsenceRepository.findWithDetailsById(saved.getId()).orElse(saved));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public TemporaryAbsenceResponse endTemporaryAbsence(Long actorUserId, Long id) {
        return transitionStatus(actorUserId, id, TemporaryStayStatus.ENDED, ACTION_END);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public TemporaryAbsenceResponse cancelTemporaryAbsence(Long actorUserId, Long id) {
        return transitionStatus(actorUserId, id, TemporaryStayStatus.CANCELLED, ACTION_CANCEL);
    }

    private TemporaryAbsenceResponse transitionStatus(
            Long actorUserId, Long id, TemporaryStayStatus targetStatus, String action) {
        Objects.requireNonNull(actorUserId, "actorUserId must not be null");
        Objects.requireNonNull(id, "id must not be null");

        Long residentId = temporaryAbsenceRepository.findResidentIdById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Temporary absence not found"));
        residentRepository.findByIdForUpdate(residentId);

        TemporaryAbsence record = temporaryAbsenceRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Temporary absence not found"));
        if (record.getStatus() != TemporaryStayStatus.ACTIVE) {
            String verb = targetStatus == TemporaryStayStatus.ENDED ? "ended" : "cancelled";
            throw new ConflictException("Only ACTIVE temporary absence can be " + verb);
        }

        record.setStatus(targetStatus);
        temporaryAbsenceRepository.saveAndFlush(record);

        logAction(actorUserId, action, record.getId(),
                "residentId", residentId,
                "status", targetStatus.name());
        return TemporaryStayMapper.toAbsenceResponse(
                temporaryAbsenceRepository.findWithDetailsById(record.getId()).orElse(record));
    }

    private void logAction(Long actorUserId, String action, Long entityId, Object... kvPairs) {
        Map<String, Object> detail = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kvPairs.length; i += 2) {
            detail.put(String.valueOf(kvPairs[i]), kvPairs[i + 1]);
        }
        auditLogService.log(actorUserId, action, ENTITY_TYPE, entityId, detail);
    }
}
