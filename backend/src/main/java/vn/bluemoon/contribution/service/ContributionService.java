package vn.bluemoon.contribution.service;

import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.audit.service.AuditLogService;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.common.exception.ResourceNotFoundException;
import vn.bluemoon.contribution.dto.ContributionCreateRequest;
import vn.bluemoon.contribution.dto.ContributionResponse;
import vn.bluemoon.contribution.entity.Contribution;
import vn.bluemoon.contribution.entity.ContributionStatus;
import vn.bluemoon.contribution.entity.ContributionType;
import vn.bluemoon.contribution.repository.ContributionRepository;
import vn.bluemoon.contribution.repository.ContributionTypeRepository;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.repository.UserRepository;

@Service
public class ContributionService {

    private final ContributionRepository contributionRepo;
    private final ContributionTypeRepository typeRepo;
    private final AuditLogService auditLogService;
    private final UserRepository userRepo;

    public ContributionService(ContributionRepository contributionRepo,
                               ContributionTypeRepository typeRepo,
                               AuditLogService auditLogService,
                               UserRepository userRepo) {
        this.contributionRepo = contributionRepo;
        this.typeRepo = typeRepo;
        this.auditLogService = auditLogService;
        this.userRepo = userRepo;
    }

    @Transactional(readOnly = true)
    public List<ContributionResponse> listByStatus(ContributionStatus status) {
        if (status != null) {
            return contributionRepo.findAllByStatusOrderByStartDateDescIdDesc(status)
                    .stream().map(ContributionResponse::from).toList();
        }
        return contributionRepo.findAll().stream().map(ContributionResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public ContributionResponse get(Long id) {
        return ContributionResponse.from(findOrThrow(id));
    }

    @Transactional
    public ContributionResponse create(ContributionCreateRequest req, Long actorId) {
        if (req.endDate().isBefore(req.startDate())) {
            throw new BusinessRuleException("Ngày kết thúc phải sau ngày bắt đầu");
        }
        ContributionType type = typeRepo.findByIdAndDeletedFalse(req.contributionTypeId())
                .orElseThrow(() -> new ResourceNotFoundException("Loại quỹ không tồn tại: " + req.contributionTypeId()));
        if (!type.isActive()) {
            throw new BusinessRuleException("Loại quỹ không còn hoạt động");
        }
        Contribution c = new Contribution();
        c.setContributionType(type);
        c.setTitle(req.title());
        c.setStartDate(req.startDate());
        c.setEndDate(req.endDate());
        c.setTargetAmount(req.targetAmount());
        c.setStatus(ContributionStatus.ACTIVE);
        c = contributionRepo.save(c);
        User actor = userRepo.findById(actorId).orElse(null);
        auditLogService.log(actor, "CONTRIBUTION_CREATE", "contributions", c.getId(),
                Map.of("title", c.getTitle()));
        return ContributionResponse.from(c);
    }

    @Transactional
    public ContributionResponse close(Long id, Long actorId) {
        Contribution c = contributionRepo.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Đợt đóng góp không tồn tại: " + id));
        if (c.getStatus() != ContributionStatus.ACTIVE) {
            throw new BusinessRuleException("Chỉ có thể đóng đợt đang ACTIVE");
        }
        c.setStatus(ContributionStatus.CLOSED);
        User actor = userRepo.findById(actorId).orElse(null);
        auditLogService.log(actor, "CONTRIBUTION_CLOSE", "contributions", id,
                Map.of("status", "CLOSED"));
        return ContributionResponse.from(c);
    }

    @Transactional
    public ContributionResponse cancel(Long id, Long actorId) {
        Contribution c = contributionRepo.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Đợt đóng góp không tồn tại: " + id));
        if (c.getStatus() != ContributionStatus.ACTIVE) {
            throw new BusinessRuleException("Chỉ có thể hủy đợt đang ACTIVE");
        }
        if (c.getCurrentAmount().signum() > 0) {
            throw new BusinessRuleException("Không thể hủy đợt đã có tiền thu");
        }
        c.setStatus(ContributionStatus.CANCELLED);
        User actor = userRepo.findById(actorId).orElse(null);
        auditLogService.log(actor, "CONTRIBUTION_CANCEL", "contributions", id,
                Map.of("status", "CANCELLED"));
        return ContributionResponse.from(c);
    }

    private Contribution findOrThrow(Long id) {
        return contributionRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Đợt đóng góp không tồn tại: " + id));
    }
}
