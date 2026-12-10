package vn.bluemoon.billing.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.bluemoon.audit.service.AuditLogService;
import vn.bluemoon.billing.repository.CollectionPeriodRepository;
import vn.bluemoon.config.AppProperties;
import vn.bluemoon.seed.BuildingSeedProperties;

@Component
public class BillingScheduler {

    private static final Logger LOGGER = LoggerFactory.getLogger(BillingScheduler.class);

    private final BillingGenerationService billingGenerationService;
    private final CollectionPeriodRepository collectionPeriodRepository;
    private final AuditLogService auditLogService;
    private final AppProperties appProperties;
    private final BuildingSeedProperties buildingSeedProperties;
    private final Clock clock;

    public BillingScheduler(
            BillingGenerationService billingGenerationService,
            CollectionPeriodRepository collectionPeriodRepository,
            AuditLogService auditLogService,
            AppProperties appProperties,
            BuildingSeedProperties buildingSeedProperties,
            Clock clock) {
        this.billingGenerationService = billingGenerationService;
        this.collectionPeriodRepository = collectionPeriodRepository;
        this.auditLogService = auditLogService;
        this.appProperties = appProperties;
        this.buildingSeedProperties = buildingSeedProperties;
        this.clock = clock;
    }

    @Scheduled(cron = "0 5 0 1 * *", zone = "Asia/Ho_Chi_Minh")
    public void generateForCurrentMonth() {
        YearMonth currentMonth = YearMonth.now(clock);
        runGeneration(currentMonth);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void catchUpCurrentMonthAfterStartup() {
        if (!appProperties.getBilling().isStartupCatchupEnabled()) {
            return;
        }

        YearMonth currentMonth = YearMonth.now(clock);
        if (currentMonth.atDay(1).isBefore(buildingSeedProperties.getEffectiveFrom())) {
            return;
        }
        short year = (short) currentMonth.getYear();
        byte month = (byte) currentMonth.getMonthValue();
        if (collectionPeriodRepository.existsByYearAndMonth(year, month)) {
            return;
        }
        runGeneration(currentMonth);
    }

    private void runGeneration(YearMonth period) {
        LocalDate dueDate = period.atDay(appProperties.getBilling().getDueDay());
        try {
            billingGenerationService.generate(
                    period.getYear(),
                    period.getMonthValue(),
                    dueDate,
                    null);
        } catch (RuntimeException exception) {
            LOGGER.error("Automatic billing generation failed for {}", period, exception);
            writeFailureAudit(period, exception);
        }
    }

    private void writeFailureAudit(YearMonth period, RuntimeException failure) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("year", period.getYear());
        details.put("month", period.getMonthValue());
        details.put("error", failure.getMessage());
        try {
            auditLogService.log(
                    (Long)null,
                    "BILLING_GENERATION_FAILED",
                    "CollectionPeriod",
                    null,
                    details);
        } catch (RuntimeException auditFailure) {
            LOGGER.error("Could not write audit record after billing generation failed for {}", period, auditFailure);
        }
    }
}
