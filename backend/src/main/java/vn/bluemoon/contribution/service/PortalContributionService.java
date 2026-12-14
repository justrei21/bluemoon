package vn.bluemoon.contribution.service;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.contribution.dto.ContributionRecordResponse;
import vn.bluemoon.contribution.dto.ContributionResponse;
import vn.bluemoon.contribution.entity.ContributionStatus;
import vn.bluemoon.contribution.repository.ContributionRepository;
import vn.bluemoon.contribution.repository.ResidentContributionRepository;
import vn.bluemoon.user.dto.PortalContext;
import vn.bluemoon.user.service.PortalContextService;

@Service
public class PortalContributionService {

    private final PortalContextService portalContextService;
    private final ContributionRepository contributionRepository;
    private final ResidentContributionRepository residentContributionRepository;

    public PortalContributionService(
            PortalContextService portalContextService,
            ContributionRepository contributionRepository,
            ResidentContributionRepository residentContributionRepository) {
        this.portalContextService = portalContextService;
        this.contributionRepository = contributionRepository;
        this.residentContributionRepository = residentContributionRepository;
    }

    @Transactional(readOnly = true)
    public List<ContributionResponse> listContributions(Long userId) {
        portalContextService.resolve(userId);
        return contributionRepository.findAllByStatusInOrderByStartDateDescIdDesc(
                        List.of(ContributionStatus.ACTIVE, ContributionStatus.CLOSED))
                .stream().map(ContributionResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<ContributionRecordResponse> listMyContributions(Long userId) {
        PortalContext context = portalContextService.resolve(userId);
        return residentContributionRepository
                .findAllByHouseholdIdOrderByIdDesc(context.householdId())
                .stream().map(ContributionRecordResponse::from).toList();
    }
}
