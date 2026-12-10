package vn.bluemoon.billing.service;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vn.bluemoon.audit.service.AuditLogService;
import vn.bluemoon.billing.repository.CollectionPeriodRepository;
import vn.bluemoon.config.AppProperties;
import vn.bluemoon.seed.BuildingSeedProperties;

@ExtendWith(MockitoExtension.class)
class BillingSchedulerTest {

    @Mock
    private BillingGenerationService billingGenerationService;

    @Mock
    private CollectionPeriodRepository collectionPeriodRepository;

    @Mock
    private AuditLogService auditLogService;

    @Test
    void startupCatchupDoesNotRerunWhenCurrentPeriodAlreadyExists() {
        AppProperties appProperties = new AppProperties();
        appProperties.getBilling().setStartupCatchupEnabled(true);
        BuildingSeedProperties seedProperties = new BuildingSeedProperties();
        seedProperties.setEffectiveFrom(LocalDate.of(2026, 12, 1));
        Clock clock = Clock.fixed(
                Instant.parse("2028-02-05T05:00:00Z"),
                ZoneId.of("Asia/Ho_Chi_Minh"));
        when(collectionPeriodRepository.existsByYearAndMonth((short) 2028, (byte) 2)).thenReturn(true);

        BillingScheduler scheduler = new BillingScheduler(
                billingGenerationService,
                collectionPeriodRepository,
                auditLogService,
                appProperties,
                seedProperties,
                clock);

        scheduler.catchUpCurrentMonthAfterStartup();

        verify(billingGenerationService, never()).generate(
                org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void startupCatchupSkipsMonthsBeforeSeedEffectiveDate() {
        AppProperties appProperties = new AppProperties();
        appProperties.getBilling().setStartupCatchupEnabled(true);
        BuildingSeedProperties seedProperties = new BuildingSeedProperties();
        seedProperties.setEffectiveFrom(LocalDate.of(2026, 12, 1));
        Clock clock = Clock.fixed(
                Instant.parse("2026-11-30T16:59:59Z"),
                ZoneId.of("Asia/Ho_Chi_Minh"));

        BillingScheduler scheduler = new BillingScheduler(
                billingGenerationService,
                collectionPeriodRepository,
                auditLogService,
                appProperties,
                seedProperties,
                clock);

        scheduler.catchUpCurrentMonthAfterStartup();

        verify(collectionPeriodRepository, never()).existsByYearAndMonth(
                org.mockito.ArgumentMatchers.anyShort(),
                org.mockito.ArgumentMatchers.anyByte());
        verify(billingGenerationService, never()).generate(
                org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }
}
