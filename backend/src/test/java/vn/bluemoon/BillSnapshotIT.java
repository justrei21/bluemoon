package vn.bluemoon;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import vn.bluemoon.billing.dto.BillResponse;
import vn.bluemoon.fee.entity.FeeTypeCode;
import vn.bluemoon.vehicle.entity.VehicleType;

class BillSnapshotIT extends AbstractBillingIntegrationTest {

    @Test
    void laterRateAreaAndVehicleChangesDoNotAlterExistingBillSnapshots() {
        BillingFixture fixture = createFixture(unusedPeriod(), "65.01");
        LocalDate cutoff = fixture.period().atDay(1);
        addRate(FeeTypeCode.SERVICE, vn.bluemoon.apartment.entity.ApartmentType.STANDARD, "2500.50", cutoff);
        addVehicle(fixture, VehicleType.MOTORBIKE, "MB1", cutoff.minusDays(2));
        billingGenerationService.generate(
                fixture.period().getYear(), fixture.period().getMonthValue(), fixture.period().atDay(15), null);

        Map<FeeTypeCode, BillResponse> originalBills = Arrays.stream(billsFor(fixture))
                .collect(Collectors.toMap(BillResponse::feeTypeCode, bill -> bill));
        BillResponse originalService = originalBills.get(FeeTypeCode.SERVICE);
        BillResponse originalMotorbike = originalBills.get(FeeTypeCode.PARKING_MOTORBIKE);
        assertThat(originalService.amount()).isEqualByComparingTo("162558.00");
        assertThat(originalService.area()).isEqualByComparingTo("65.01");
        assertThat(originalService.unitPrice()).isEqualByComparingTo("2500.50");
        assertThat(originalMotorbike.vehicleCount()).isEqualTo(1);

        var apartment = apartmentRepository.findById(fixture.apartmentId()).orElseThrow();
        apartment.setArea(new java.math.BigDecimal("90.00"));
        apartmentRepository.save(apartment);
        addRate(
                FeeTypeCode.SERVICE,
                vn.bluemoon.apartment.entity.ApartmentType.STANDARD,
                "15000.00",
                cutoff.plusMonths(1));
        addVehicle(fixture, VehicleType.MOTORBIKE, "MB2", cutoff.minusDays(1));

        var rerun = billingGenerationService.generate(
                fixture.period().getYear(), fixture.period().getMonthValue(), fixture.period().atDay(28), null);
        Map<FeeTypeCode, BillResponse> afterRerun = Arrays.stream(billsFor(fixture))
                .collect(Collectors.toMap(BillResponse::feeTypeCode, bill -> bill));

        assertThat(rerun.createdCount()).isZero();
        assertThat(afterRerun.get(FeeTypeCode.SERVICE).amount()).isEqualByComparingTo(originalService.amount());
        assertThat(afterRerun.get(FeeTypeCode.SERVICE).area()).isEqualByComparingTo(originalService.area());
        assertThat(afterRerun.get(FeeTypeCode.SERVICE).unitPrice()).isEqualByComparingTo(originalService.unitPrice());
        assertThat(afterRerun.get(FeeTypeCode.PARKING_MOTORBIKE).vehicleCount())
                .isEqualTo(originalMotorbike.vehicleCount());
        assertThat(afterRerun.get(FeeTypeCode.PARKING_MOTORBIKE).vehiclePlates())
                .isEqualTo(originalMotorbike.vehiclePlates());
    }
}
