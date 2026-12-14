package vn.bluemoon.complaint.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.audit.service.AuditLogService;
import vn.bluemoon.common.dto.PageResponse;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.common.exception.ConflictException;
import vn.bluemoon.common.exception.ResourceNotFoundException;
import vn.bluemoon.complaint.dto.ComplaintResponse;
import vn.bluemoon.complaint.dto.UpdateComplaintRequest;
import vn.bluemoon.complaint.entity.Complaint;
import vn.bluemoon.complaint.entity.ComplaintStatus;
import vn.bluemoon.complaint.repository.ComplaintRepository;

/**
 * Administrative complaint handling. Updates lock the row and write an AuditLog in the same transaction.
 */
@Service
public class AdminComplaintService {

    static final String AUDIT_ACTION = "COMPLAINT_UPDATE";

    private final ComplaintRepository complaintRepository;
    private final ComplaintMapper complaintMapper;
    private final AuditLogService auditLogService;
    private final Clock clock;

    public AdminComplaintService(
            ComplaintRepository complaintRepository,
            ComplaintMapper complaintMapper,
            AuditLogService auditLogService,
            Clock clock) {
        this.complaintRepository = complaintRepository;
        this.complaintMapper = complaintMapper;
        this.auditLogService = auditLogService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<ComplaintResponse> list(ComplaintStatus status, String keyword, int page, int size) {
        PortalComplaintService.validatePage(page, size);
        String pattern = keyword == null || keyword.isBlank()
                ? null
                : "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
        Page<Complaint> result = complaintRepository.search(
                status, pattern, PageRequest.of(page, size, PortalComplaintService.newestFirst()));
        List<ComplaintResponse> items = complaintMapper.toResponses(result.getContent());
        return new PageResponse<>(items, result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public ComplaintResponse get(Long complaintId) {
        return complaintMapper.toResponse(findOrThrow(complaintId));
    }

    @Transactional
    public ComplaintResponse update(Long adminUserId, Long complaintId, UpdateComplaintRequest request) {
        Complaint complaint = complaintRepository.findByIdForUpdate(complaintId)
                .orElseThrow(() -> notFound(complaintId));
        ComplaintStatus from = complaint.getStatus();
        ComplaintStatus to = request.status();
        if (from == ComplaintStatus.CLOSED) {
            throw new ConflictException("Complaint is already closed");
        }
        if (to == ComplaintStatus.OPEN) {
            throw new BusinessRuleException("A handled complaint cannot be moved back to OPEN");
        }
        String response = normalize(request.adminResponse());
        if (response != null) {
            complaint.setAdminResponse(response);
        }
        if ((to == ComplaintStatus.RESOLVED || to == ComplaintStatus.CLOSED)
                && complaint.getAdminResponse() == null) {
            throw new BusinessRuleException("adminResponse is required to resolve or close a complaint");
        }
        complaint.setStatus(to);
        complaint.setHandledByUserId(adminUserId);
        complaint.setHandledAt(Instant.now(clock).truncatedTo(ChronoUnit.MICROS));
        Complaint saved = complaintRepository.saveAndFlush(complaint);

        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("fromStatus", from.name());
        detail.put("toStatus", to.name());
        detail.put("householdId", saved.getHouseholdId());
        detail.put("responseUpdated", response != null);
        auditLogService.log(adminUserId, AUDIT_ACTION, "Complaint", saved.getId(), detail);
        return complaintMapper.toResponse(saved);
    }

    private Complaint findOrThrow(Long complaintId) {
        return complaintRepository.findById(complaintId).orElseThrow(() -> notFound(complaintId));
    }

    private static ResourceNotFoundException notFound(Long complaintId) {
        return new ResourceNotFoundException("Complaint not found: " + complaintId);
    }

    private static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
