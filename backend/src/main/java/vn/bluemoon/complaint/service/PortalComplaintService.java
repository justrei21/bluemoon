package vn.bluemoon.complaint.service;

import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.common.dto.PageResponse;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.common.exception.ResourceNotFoundException;
import vn.bluemoon.complaint.dto.ComplaintResponse;
import vn.bluemoon.complaint.dto.CreateComplaintRequest;
import vn.bluemoon.complaint.entity.Complaint;
import vn.bluemoon.complaint.entity.ComplaintStatus;
import vn.bluemoon.complaint.repository.ComplaintRepository;
import vn.bluemoon.user.dto.PortalContext;
import vn.bluemoon.user.service.PortalContextService;

/**
 * Resident complaint use cases, always scoped to the household resolved from the caller (anti-IDOR).
 */
@Service
public class PortalComplaintService {

    private final PortalContextService portalContextService;
    private final ComplaintRepository complaintRepository;
    private final ComplaintMapper complaintMapper;

    public PortalComplaintService(
            PortalContextService portalContextService,
            ComplaintRepository complaintRepository,
            ComplaintMapper complaintMapper) {
        this.portalContextService = portalContextService;
        this.complaintRepository = complaintRepository;
        this.complaintMapper = complaintMapper;
    }

    @Transactional
    public ComplaintResponse create(Long userId, CreateComplaintRequest request) {
        PortalContext context = portalContextService.resolve(userId);
        Complaint complaint = new Complaint();
        complaint.setHouseholdId(context.householdId());
        complaint.setCreatedByUserId(context.userId());
        complaint.setTitle(request.title().trim());
        complaint.setContent(request.content().trim());
        complaint.setCategory(request.category());
        complaint.setStatus(ComplaintStatus.OPEN);
        return complaintMapper.toResponse(complaintRepository.saveAndFlush(complaint));
    }

    @Transactional(readOnly = true)
    public PageResponse<ComplaintResponse> listMine(Long userId, ComplaintStatus status, int page, int size) {
        validatePage(page, size);
        PortalContext context = portalContextService.resolve(userId);
        Page<Complaint> result = complaintRepository.findByHousehold(
                context.householdId(), status, PageRequest.of(page, size, newestFirst()));
        List<ComplaintResponse> items = complaintMapper.toResponses(result.getContent());
        return new PageResponse<>(items, result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public ComplaintResponse getMine(Long userId, Long complaintId) {
        PortalContext context = portalContextService.resolve(userId);
        Complaint complaint = complaintRepository.findByIdAndHouseholdId(complaintId, context.householdId())
                .orElseThrow(() -> new ResourceNotFoundException("Complaint not found: " + complaintId));
        return complaintMapper.toResponse(complaint);
    }

    static Sort newestFirst() {
        return Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
    }

    static void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > PageResponse.MAX_SIZE) {
            throw new BusinessRuleException("Invalid pagination parameters");
        }
    }
}
