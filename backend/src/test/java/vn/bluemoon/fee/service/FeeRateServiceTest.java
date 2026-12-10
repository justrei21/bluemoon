package vn.bluemoon.fee.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.audit.service.AuditLogService;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.common.exception.ConflictException;
import vn.bluemoon.fee.dto.CreateFeeRateRequest;
import vn.bluemoon.fee.entity.FeeRate;
import vn.bluemoon.fee.entity.FeeType;
import vn.bluemoon.fee.entity.FeeTypeCode;
import vn.bluemoon.fee.repository.FeeRateRepository;
import vn.bluemoon.fee.repository.FeeTypeRepository;

@ExtendWith(MockitoExtension.class)
class FeeRateServiceTest {

    @Mock FeeTypeRepository feeTypeRepository;
    @Mock FeeRateRepository feeRateRepository;
    @Mock AuditLogService auditLogService;

    @Test
    void rejectsServiceRateOutsideRange() {
        FeeRateService service = new FeeRateService(
                feeTypeRepository, feeRateRepository, auditLogService);
        FeeType feeType = feeType(FeeTypeCode.SERVICE);
        when(feeTypeRepository.findByCode(FeeTypeCode.SERVICE)).thenReturn(Optional.of(feeType));

        CreateFeeRateRequest request = new CreateFeeRateRequest(
                FeeTypeCode.SERVICE,
                ApartmentType.STANDARD,
                new BigDecimal("2499"),
                LocalDate.of(2027, 1, 1));

        assertThatThrownBy(() -> service.createFeeRate(10L, request))
                .isInstanceOf(BusinessRuleException.class);
        verify(feeRateRepository, never()).save(any(FeeRate.class));
    }

    @Test
    void createsNewRateWithoutMutatingExistingRatesAndAuditsTheChange() {
        FeeRateService service = new FeeRateService(
                feeTypeRepository, feeRateRepository, auditLogService);
        FeeType feeType = feeType(FeeTypeCode.SERVICE);
        when(feeTypeRepository.findByCode(FeeTypeCode.SERVICE)).thenReturn(Optional.of(feeType));
        when(feeRateRepository.save(any(FeeRate.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CreateFeeRateRequest request = new CreateFeeRateRequest(
                FeeTypeCode.SERVICE,
                ApartmentType.STANDARD,
                new BigDecimal("10000"),
                LocalDate.of(2027, 1, 1));

        service.createFeeRate(10L, request);

        verify(feeRateRepository, times(1)).save(any(FeeRate.class));
        verify(auditLogService).log(
                eq(10L), eq("CREATE_FEE_RATE"), eq("FeeRate"), isNull(), any());
        verify(feeRateRepository, never()).delete(any(FeeRate.class));
    }

    @Test
    void rejectsRatesWithMorePrecisionThanTheContractAllows() {
        FeeRateService service = new FeeRateService(
                feeTypeRepository, feeRateRepository, auditLogService);
        when(feeTypeRepository.findByCode(FeeTypeCode.SERVICE))
                .thenReturn(Optional.of(feeType(FeeTypeCode.SERVICE)));

        CreateFeeRateRequest request = new CreateFeeRateRequest(
                FeeTypeCode.SERVICE,
                ApartmentType.STANDARD,
                new BigDecimal("2499.999"),
                LocalDate.of(2027, 1, 1));

        assertThatThrownBy(() -> service.createFeeRate(10L, request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("two decimal places");
        verify(feeRateRepository, never()).save(any(FeeRate.class));
    }

    @Test
    void rejectsManagementRateBelowMinimum() {
        FeeRateService service = new FeeRateService(
                feeTypeRepository, feeRateRepository, auditLogService);
        when(feeTypeRepository.findByCode(FeeTypeCode.MANAGEMENT))
                .thenReturn(Optional.of(feeType(FeeTypeCode.MANAGEMENT)));

        CreateFeeRateRequest request = new CreateFeeRateRequest(
                FeeTypeCode.MANAGEMENT,
                null,
                new BigDecimal("6999"),
                LocalDate.of(2027, 1, 1));

        assertThatThrownBy(() -> service.createFeeRate(10L, request))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void rejectsParkingRateForApartmentType() {
        FeeRateService service = new FeeRateService(
                feeTypeRepository, feeRateRepository, auditLogService);
        when(feeTypeRepository.findByCode(FeeTypeCode.PARKING_MOTORBIKE))
                .thenReturn(Optional.of(feeType(FeeTypeCode.PARKING_MOTORBIKE)));

        CreateFeeRateRequest request = new CreateFeeRateRequest(
                FeeTypeCode.PARKING_MOTORBIKE,
                ApartmentType.STANDARD,
                new BigDecimal("70000"),
                LocalDate.of(2027, 1, 1));

        assertThatThrownBy(() -> service.createFeeRate(10L, request))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void rejectsEffectiveDateThatIsNotTheFirstDay() {
        FeeRateService service = new FeeRateService(
                feeTypeRepository, feeRateRepository, auditLogService);
        when(feeTypeRepository.findByCode(FeeTypeCode.ELECTRICITY))
                .thenReturn(Optional.of(feeType(FeeTypeCode.ELECTRICITY)));

        CreateFeeRateRequest request = new CreateFeeRateRequest(
                FeeTypeCode.ELECTRICITY,
                null,
                new BigDecimal("3000"),
                LocalDate.of(2027, 1, 15));

        assertThatThrownBy(() -> service.createFeeRate(10L, request))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void rejectsDuplicateMonthAndApartmentType() {
        FeeRateService service = new FeeRateService(
                feeTypeRepository, feeRateRepository, auditLogService);
        FeeType feeType = feeType(FeeTypeCode.SERVICE);
        LocalDate effectiveFrom = LocalDate.of(2027, 1, 1);
        when(feeTypeRepository.findByCode(FeeTypeCode.SERVICE)).thenReturn(Optional.of(feeType));
        when(feeRateRepository.existsByFeeTypeIdAndApartmentTypeAndEffectiveFrom(
                feeType.getId(), ApartmentType.STANDARD, effectiveFrom)).thenReturn(true);

        CreateFeeRateRequest request = new CreateFeeRateRequest(
                FeeTypeCode.SERVICE,
                ApartmentType.STANDARD,
                new BigDecimal("10000"),
                effectiveFrom);

        assertThatThrownBy(() -> service.createFeeRate(10L, request))
                .isInstanceOf(ConflictException.class);
        verify(feeRateRepository, never()).save(any(FeeRate.class));
    }

    private FeeType feeType(FeeTypeCode code) {
        FeeType feeType = new FeeType();
        feeType.setCode(code);
        feeType.setName(code.name());
        return feeType;
    }
}
