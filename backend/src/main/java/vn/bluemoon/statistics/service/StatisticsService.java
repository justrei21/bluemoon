package vn.bluemoon.statistics.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.billing.repository.CollectionPeriodRepository;
import vn.bluemoon.common.exception.ResourceNotFoundException;
import vn.bluemoon.config.AppClockConfig;
import vn.bluemoon.contribution.entity.Contribution;
import vn.bluemoon.contribution.repository.ContributionRepository;
import vn.bluemoon.contribution.repository.ResidentContributionRepository;
import vn.bluemoon.statistics.dto.BillingStatisticsResponse;
import vn.bluemoon.statistics.dto.ContributionStatisticsResponse;
import vn.bluemoon.statistics.repository.StatisticsRepository;

@Service
public class StatisticsService {

    private final StatisticsRepository statsRepo;
    private final CollectionPeriodRepository periodRepo;
    private final ContributionRepository contributionRepo;
    private final ResidentContributionRepository rcRepo;

    public StatisticsService(StatisticsRepository statsRepo,
                              CollectionPeriodRepository periodRepo,
                              ContributionRepository contributionRepo,
                              ResidentContributionRepository rcRepo) {
        this.statsRepo = statsRepo;
        this.periodRepo = periodRepo;
        this.contributionRepo = contributionRepo;
        this.rcRepo = rcRepo;
    }

    @Transactional(readOnly = true)
    public BillingStatisticsResponse billingStats(Short year, Byte month) {
        Long periodId = periodRepo.findByYearAndMonth(year, month)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Chưa có kỳ thu cho " + year + "/" + String.format("%02d", month)))
                .getId();

        BigDecimal due = statsRepo.sumDueByPeriod(periodId);
        BigDecimal paid = statsRepo.sumPaidByPeriod(periodId);
        BigDecimal unpaid = statsRepo.sumUnpaidByPeriod(periodId);
        BigDecimal overdue = statsRepo.sumOverdueByPeriod(
                periodId, LocalDate.now(AppClockConfig.BUSINESS_ZONE));

        double rate = due.signum() == 0 ? 0.0
                : paid.divide(due, 4, RoundingMode.HALF_UP).doubleValue() * 100;

        return new BillingStatisticsResponse(due, paid, unpaid, overdue,
                Math.round(rate * 10.0) / 10.0);
    }

    @Transactional(readOnly = true)
    public List<ContributionStatisticsResponse> contributionStats() {
        return contributionRepo.findAll().stream().map(this::buildContributionStat).toList();
    }

    @Transactional(readOnly = true)
    public ContributionStatisticsResponse contributionStatById(Long id) {
        Contribution c = contributionRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Đợt đóng góp không tồn tại: " + id));
        return buildContributionStat(c);
    }

    private ContributionStatisticsResponse buildContributionStat(Contribution c) {
        long paidCount = rcRepo.countPaidByContribution(c.getId());
        long uniqueHouseholds = rcRepo.countDistinctHouseholdsByContribution(c.getId());
        double progress = 0.0;
        if (c.getTargetAmount() != null && c.getTargetAmount().signum() > 0) {
            progress = c.getCurrentAmount()
                    .divide(c.getTargetAmount(), 4, RoundingMode.HALF_UP)
                    .doubleValue() * 100;
            progress = Math.round(progress * 10.0) / 10.0;
        }
        return new ContributionStatisticsResponse(
                c.getId(), c.getTitle(), c.getTargetAmount(),
                c.getCurrentAmount(), paidCount, uniqueHouseholds, progress);
    }
}
