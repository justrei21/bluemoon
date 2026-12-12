package vn.bluemoon;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.bluemoon.billing.dto.UtilityBillBatchRequest;
import vn.bluemoon.billing.dto.UtilityBillItemRequest;
import vn.bluemoon.billing.dto.UtilityFeeTypeCode;
import vn.bluemoon.billing.entity.Bill;
import vn.bluemoon.billing.entity.BillStatus;
import vn.bluemoon.billing.entity.CollectionPeriod;
import vn.bluemoon.billing.repository.BillRepository;
import vn.bluemoon.billing.service.UtilityBillService;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.common.exception.ConflictException;
import vn.bluemoon.fee.entity.FeeTypeCode;

class UtilityBillBatchIT extends AbstractBillingIntegrationTest {

    @Autowired
    private UtilityBillService utilityBillService;

    @Autowired
    private BillRepository billRepository;

    @Test
    void batchWithInvalidAmountDoesNotPersistAnyBillOrCollectionPeriod() {
        BillingFixture fixture = createFixture(unusedPeriod(), "75.00");
        UtilityBillBatchRequest request = request(
                fixture,
                item(fixture, "ELECTRICITY", "120000.00"),
                item(fixture, "WATER", "0.00"));

        assertThatThrownBy(() -> utilityBillService.createBatch(request, null))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Số tiền phải lớn hơn 0");

        assertThat(collectionPeriodRepository.existsByYearAndMonth(
                (short) fixture.period().getYear(),
                (byte) fixture.period().getMonthValue())).isFalse();
    }

    @Test
    void previewReportsInvalidRowsWithoutCreatingCollectionPeriod() {
        BillingFixture fixture = createFixture(unusedPeriod(), "75.00");
        UtilityBillBatchRequest request = request(
                fixture,
                item(fixture, "ELECTRICITY", "120000.00"),
                item(fixture, "WATER", "0.00"));

        var preview = utilityBillService.preview(request);

        assertThat(preview.validCount()).isEqualTo(1);
        assertThat(preview.invalidCount()).isEqualTo(1);
        assertThat(preview.allValid()).isFalse();
        assertThat(preview.rows().get(1).errors()).contains("Số tiền phải lớn hơn 0");
        assertThat(collectionPeriodRepository.existsByYearAndMonth(
                (short) fixture.period().getYear(),
                (byte) fixture.period().getMonthValue())).isFalse();
    }

    @Test
    void validBatchCreatesAllBillsWithUtilitySnapshots() {
        BillingFixture fixture = createFixture(unusedPeriod(), "90.00");
        UtilityBillBatchRequest request = request(
                fixture,
                new UtilityBillItemRequest(
                        " " + apartmentCode(fixture) + " ",
                        UtilityFeeTypeCode.ELECTRICITY,
                        new BigDecimal("125000.00"),
                        new BigDecimal("37.50"),
                        "EVN-2028-01"),
                new UtilityBillItemRequest(
                        apartmentCode(fixture),
                        UtilityFeeTypeCode.WATER,
                        new BigDecimal("45000.00"),
                        new BigDecimal("5.25"),
                        "WATER-2028-01"));

        var saved = utilityBillService.createBatch(request, null);

        assertThat(saved).hasSize(2);
        assertThat(saved).extracting(bill -> bill.feeTypeCode().name())
                .containsExactly("ELECTRICITY", "WATER");
        assertThat(saved).allSatisfy(bill -> {
            assertThat(bill.status().name()).isEqualTo("UNPAID");
            assertThat(bill.dueDate()).isEqualTo(fixture.period().atDay(20));
            assertThat(bill.householdId()).isEqualTo(fixture.householdId());
            assertThat(bill.apartmentId()).isEqualTo(fixture.apartmentId());
            assertThat(bill.unitPrice()).isNull();
            assertThat(bill.area()).isNull();
        });
        assertThat(saved.get(0).amount()).isEqualByComparingTo("125000.00");
        assertThat(saved.get(0).usageQuantity()).isEqualByComparingTo("37.50");
        assertThat(saved.get(0).providerNoticeCode()).isEqualTo("EVN-2028-01");
        assertThat(saved.get(1).amount()).isEqualByComparingTo("45000.00");
    }

    @Test
    void duplicateWithinBatchRollsBackAllRows() {
        BillingFixture fixture = createFixture(unusedPeriod(), "65.00");
        UtilityBillBatchRequest request = request(
                fixture,
                item(fixture, "WATER", "25000.00"),
                item(fixture, "WATER", "30000.00"),
                item(fixture, "INTERNET", "50000.00"));

        assertThatThrownBy(() -> utilityBillService.createBatch(request, null))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Trùng căn hộ và loại phí");

        assertThat(collectionPeriodRepository.existsByYearAndMonth(
                (short) fixture.period().getYear(),
                (byte) fixture.period().getMonthValue())).isFalse();
    }

    @Test
    void duplicateExistingBillRollsBackAllNewRows() {
        BillingFixture fixture = createFixture(unusedPeriod(), "65.00");
        CollectionPeriod period = new CollectionPeriod();
        period.setYear((short) fixture.period().getYear());
        period.setMonth((byte) fixture.period().getMonthValue());
        period.setDueDate(fixture.period().atDay(20));
        period = collectionPeriodRepository.saveAndFlush(period);

        Bill existingBill = new Bill();
        existingBill.setHousehold(householdRepository.findById(fixture.householdId()).orElseThrow());
        existingBill.setApartment(apartmentRepository.findById(fixture.apartmentId()).orElseThrow());
        existingBill.setCollectionPeriod(period);
        existingBill.setFeeType(feeTypeRepository.findByCode(FeeTypeCode.WATER).orElseThrow());
        existingBill.setAmount(new BigDecimal("25000.00"));
        existingBill.setStatus(BillStatus.UNPAID);
        existingBill.setDueDate(period.getDueDate());
        existingBill.setApartmentCode(apartmentCode(fixture));
        billRepository.saveAndFlush(existingBill);

        UtilityBillBatchRequest request = request(
                fixture,
                item(fixture, "ELECTRICITY", "120000.00"),
                item(fixture, "WATER", "25000.00"));

        assertThatThrownBy(() -> utilityBillService.createBatch(request, null))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("đã tồn tại trong kỳ");

        assertThat(billsFor(fixture)).hasSize(1);
    }

    private UtilityBillBatchRequest request(
            BillingFixture fixture,
            UtilityBillItemRequest... items) {
        return new UtilityBillBatchRequest(
                fixture.period().getYear(),
                fixture.period().getMonthValue(),
                fixture.period().atDay(20),
                List.of(items));
    }

    private UtilityBillItemRequest item(BillingFixture fixture, String feeType, String amount) {
        return new UtilityBillItemRequest(
                apartmentCode(fixture),
                UtilityFeeTypeCode.valueOf(feeType),
                new BigDecimal(amount),
                null,
                null);
    }

    private String apartmentCode(BillingFixture fixture) {
        return apartmentRepository.findById(fixture.apartmentId()).orElseThrow().getCode();
    }
}
