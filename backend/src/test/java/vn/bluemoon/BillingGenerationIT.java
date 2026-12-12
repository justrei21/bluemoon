package vn.bluemoon;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import vn.bluemoon.billing.dto.BillingGenerationResultResponse;
import vn.bluemoon.billing.dto.BillResponse;
import vn.bluemoon.fee.entity.FeeTypeCode;
import vn.bluemoon.vehicle.entity.VehicleType;

class BillingGenerationIT extends AbstractBillingIntegrationTest {

    @Test
    void runningGenerationTwiceDoesNotDuplicateBillsAndKeepsExistingDueDate() {
        BillingFixture fixture = createFixture(unusedPeriod(), "65.00");
        LocalDate cutoff = fixture.period().atDay(1);
        addVehicle(fixture, VehicleType.MOTORBIKE, "MB", cutoff);
        addVehicle(fixture, VehicleType.CAR, "CAR", cutoff);
        LocalDate originalDueDate = fixture.period().atDay(20);

        BillingGenerationResultResponse first = billingGenerationService.generate(
                fixture.period().getYear(),
                fixture.period().getMonthValue(),
                originalDueDate,
                null);
        BillingGenerationResultResponse second = billingGenerationService.generate(
                fixture.period().getYear(),
                fixture.period().getMonthValue(),
                fixture.period().atDay(25),
                null);

        assertThat(first.createdCount()).isGreaterThanOrEqualTo(4);
        assertThat(second.createdCount()).isZero();
        assertThat(second.skippedCount()).isGreaterThanOrEqualTo(4);
        assertThat(second.period().dueDate()).isEqualTo(originalDueDate);

        Map<FeeTypeCode, BillResponse> billsByType = Arrays.stream(billsFor(fixture))
                .collect(Collectors.toMap(BillResponse::feeTypeCode, bill -> bill));
        assertThat(billsByType).containsKeys(
                FeeTypeCode.SERVICE,
                FeeTypeCode.MANAGEMENT,
                FeeTypeCode.PARKING_MOTORBIKE,
                FeeTypeCode.PARKING_CAR);
        assertThat(billsByType.get(FeeTypeCode.SERVICE).amount()).isEqualByComparingTo("650000.00");
        assertThat(billsByType.get(FeeTypeCode.MANAGEMENT).amount()).isEqualByComparingTo("455000.00");
        assertThat(billsByType.get(FeeTypeCode.PARKING_MOTORBIKE).vehicleCount()).isEqualTo(1);
        assertThat(billsByType.get(FeeTypeCode.PARKING_MOTORBIKE).vehiclePlates())
                .contains("MB");
        assertThat(billsByType.get(FeeTypeCode.PARKING_CAR).amount()).isEqualByComparingTo("1200000.00");
    }

    @Test
    void concurrentGenerationRequestsCreateOnlyOneSetOfBills() throws Exception {
        BillingFixture fixture = createFixture(unusedPeriod(), "75.00");
        LocalDate dueDate = fixture.period().atDay(15);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<BillingGenerationResultResponse> first = executor.submit(() -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out waiting to start first generation");
                }
                return billingGenerationService.generate(
                        fixture.period().getYear(), fixture.period().getMonthValue(), dueDate, null);
            });
            Future<BillingGenerationResultResponse> second = executor.submit(() -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out waiting to start second generation");
                }
                return billingGenerationService.generate(
                        fixture.period().getYear(), fixture.period().getMonthValue(), dueDate, null);
            });
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            BillingGenerationResultResponse firstResult = first.get(30, TimeUnit.SECONDS);
            BillingGenerationResultResponse secondResult = second.get(30, TimeUnit.SECONDS);
            assertThat(firstResult.createdCount() == 0)
                    .isNotEqualTo(secondResult.createdCount() == 0);
            assertThat(nonCancelledBillCount(fixture)).isEqualTo(2);
        } finally {
            executor.shutdownNow();
        }
    }
}
