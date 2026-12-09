package vn.bluemoon.billing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vn.bluemoon.apartment.dto.ApartmentSummary;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.apartment.service.ApartmentQueryService;
import vn.bluemoon.billing.dto.UtilityBillItemRequest;
import vn.bluemoon.billing.dto.UtilityFeeTypeCode;
import vn.bluemoon.billing.entity.CollectionPeriod;
import vn.bluemoon.billing.repository.BillRepository;
import vn.bluemoon.billing.repository.CollectionPeriodRepository;
import vn.bluemoon.fee.dto.FeeTypeResponse;
import vn.bluemoon.fee.entity.FeeTypeCode;
import vn.bluemoon.fee.service.FeeRateService;
import vn.bluemoon.household.dto.HouseholdSummary;
import vn.bluemoon.household.service.HouseholdQueryService;

@ExtendWith(MockitoExtension.class)
class UtilityBillValidationServiceTest {

    private static final LocalDate CUTOFF = LocalDate.of(2028, 2, 1);
    private static final long APARTMENT_ID = 17L;

    @Mock private ApartmentQueryService apartmentQueryService;
    @Mock private HouseholdQueryService householdQueryService;
    @Mock private CollectionPeriodRepository collectionPeriodRepository;
    @Mock private BillRepository billRepository;
    @Mock private FeeRateService feeRateService;

    private UtilityBillValidationService validationService;

    @BeforeEach
    void setUp() {
        validationService = new UtilityBillValidationService(
                apartmentQueryService,
                householdQueryService,
                collectionPeriodRepository,
                billRepository,
                feeRateService);
        when(apartmentQueryService.findAllBillable()).thenReturn(List.of(
                new ApartmentSummary(
                        APARTMENT_ID,
                        "T06-01",
                        new BigDecimal("65.00"),
                        ApartmentType.STANDARD,
                        ApartmentStatus.OCCUPIED)));
        when(householdQueryService.findEffectiveAtDate(CUTOFF)).thenReturn(List.of(
                new HouseholdSummary(23L, "T06-01", APARTMENT_ID, "Test head")));
        when(feeRateService.listFeeTypes()).thenReturn(List.of(
                new FeeTypeResponse(1L, FeeTypeCode.ELECTRICITY, "Điện"),
                new FeeTypeResponse(2L, FeeTypeCode.WATER, "Nước")));
        when(collectionPeriodRepository.findByYearAndMonth((short) 2028, (byte) 2))
                .thenReturn(Optional.empty());
    }

    @Test
    void previewReportsInvalidAmountOnItsRowAndLeavesValidRowsUsable() {
        var result = validationService.preview(
                2028,
                2,
                List.of(
                        new UtilityBillItemRequest(
                                "T06-01", UtilityFeeTypeCode.ELECTRICITY, new BigDecimal("10.00"), null, null),
                        new UtilityBillItemRequest(
                                "T06-01", UtilityFeeTypeCode.WATER, BigDecimal.ZERO, null, null)));

        assertThat(result.validCount()).isEqualTo(1);
        assertThat(result.invalidCount()).isEqualTo(1);
        assertThat(result.allValid()).isFalse();
        assertThat(result.rows().get(0).errors()).isEmpty();
        assertThat(result.rows().get(1).errors()).contains("Số tiền phải lớn hơn 0");
    }

    @Test
    void previewMarksBothRowsWhenSameApartmentAndUtilityAreRepeated() {
        var item = new UtilityBillItemRequest(
                "T06-01", UtilityFeeTypeCode.WATER, new BigDecimal("10.00"), null, null);

        var result = validationService.preview(2028, 2, List.of(item, item));

        assertThat(result.validCount()).isZero();
        assertThat(result.invalidCount()).isEqualTo(2);
        assertThat(result.rows()).allSatisfy(row ->
                assertThat(row.errors()).contains("Trùng căn hộ và loại phí trong cùng lô"));
    }
}
