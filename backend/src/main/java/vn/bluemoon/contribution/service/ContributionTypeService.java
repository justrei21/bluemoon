package vn.bluemoon.contribution.service;

import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.audit.service.AuditLogService;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.common.exception.ConflictException;
import vn.bluemoon.common.exception.ResourceNotFoundException;
import vn.bluemoon.contribution.dto.ContributionTypeRequest;
import vn.bluemoon.contribution.dto.ContributionTypeResponse;
import vn.bluemoon.contribution.entity.ContributionType;
import vn.bluemoon.contribution.repository.ContributionTypeRepository;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.repository.UserRepository;

@Service
public class ContributionTypeService {

    private final ContributionTypeRepository repo;
    private final AuditLogService auditLogService;
    private final UserRepository userRepo;

    public ContributionTypeService(ContributionTypeRepository repo,
                                    AuditLogService auditLogService,
                                    UserRepository userRepo) {
        this.repo = repo;
        this.auditLogService = auditLogService;
        this.userRepo = userRepo;
    }

    @Transactional(readOnly = true)
    public List<ContributionTypeResponse> listActive() {
        return repo.findAllByActiveTrueAndDeletedFalseOrderByNameAsc()
                .stream().map(ContributionTypeResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<ContributionTypeResponse> listAll() {
        return repo.findAll().stream()
                .filter(ct -> !ct.isDeleted())
                .map(ContributionTypeResponse::from).toList();
    }

    @Transactional
    public ContributionTypeResponse create(ContributionTypeRequest req, Long actorId) {
        if (repo.existsByName(req.name())) {
            throw new ConflictException("Tên loại quỹ đã tồn tại: " + req.name());
        }
        ContributionType ct = new ContributionType();
        ct.setName(req.name());
        ct.setDescription(req.description());
        ct = repo.save(ct);
        User actor = userRepo.findById(actorId).orElse(null);
        auditLogService.log(actor, "CONTRIBUTION_TYPE_CREATE", "contribution_types", ct.getId(),
                Map.of("name", ct.getName()));
        return ContributionTypeResponse.from(ct);
    }

    @Transactional
    public ContributionTypeResponse update(Long id, ContributionTypeRequest req, Long actorId) {
        ContributionType ct = repo.findByIdAndDeletedFalse(id)
                .orElseThrow(() -> new ResourceNotFoundException("Loại quỹ không tồn tại: " + id));
        if (!ct.getName().equals(req.name()) && repo.existsByName(req.name())) {
            throw new ConflictException("Tên loại quỹ đã tồn tại: " + req.name());
        }
        String before = ct.getName();
        ct.setName(req.name());
        ct.setDescription(req.description());
        User actor = userRepo.findById(actorId).orElse(null);
        auditLogService.log(actor, "CONTRIBUTION_TYPE_UPDATE", "contribution_types", id,
                Map.of("before", before, "after", req.name()));
        return ContributionTypeResponse.from(ct);
    }

    @Transactional
    public void deactivate(Long id, Long actorId) {
        ContributionType ct = repo.findByIdAndDeletedFalse(id)
                .orElseThrow(() -> new ResourceNotFoundException("Loại quỹ không tồn tại: " + id));
        if (!ct.isActive()) {
            throw new BusinessRuleException("Loại quỹ đã bị tắt");
        }
        ct.setActive(false);
        User actor = userRepo.findById(actorId).orElse(null);
        auditLogService.log(actor, "CONTRIBUTION_TYPE_DEACTIVATE", "contribution_types", id,
                Map.of("name", ct.getName()));
    }
}
