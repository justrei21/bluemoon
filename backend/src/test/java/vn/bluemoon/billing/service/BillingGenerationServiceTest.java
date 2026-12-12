package vn.bluemoon.billing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import vn.bluemoon.billing.dto.BillingGenerationResultResponse;
import vn.bluemoon.billing.dto.CollectionPeriodResponse;
import vn.bluemoon.common.exception.BusinessRuleException;

@ExtendWith(MockitoExtension.class)
class BillingGenerationServiceTest {

    @Mock
    private BillingGenerationTransactionService transactionService;

    @InjectMocks
    private BillingGenerationService billingGenerationService;

    @Test
    void retriesOnlyWhenCollectionPeriodUniqueConstraintLosesRace() {
        BillingGenerationResultResponse result = new BillingGenerationResultResponse(
                new CollectionPeriodResponse(1L, 2028, 2, LocalDate.of(2028, 2, 15), null),
                0,
                4,
                0,
                List.of());
        when(transactionService.generateOnce(2028, 2, LocalDate.of(2028, 2, 15), null))
                .thenThrow(periodRace())
                .thenReturn(result);

        assertThat(billingGenerationService.generate(
                2028, 2, LocalDate.of(2028, 2, 15), null)).isEqualTo(result);

        verify(transactionService, org.mockito.Mockito.times(2))
                .generateOnce(2028, 2, LocalDate.of(2028, 2, 15), null);
    }

    @Test
    void doesNotRetryOtherDataIntegrityFailures() {
        DataIntegrityViolationException failure = new DataIntegrityViolationException("bill constraint");
        when(transactionService.generateOnce(2028, 2, LocalDate.of(2028, 2, 15), null))
                .thenThrow(failure);

        assertThatThrownBy(() -> billingGenerationService.generate(
                2028, 2, LocalDate.of(2028, 2, 15), null))
                .isSameAs(failure);

        verify(transactionService).generateOnce(2028, 2, LocalDate.of(2028, 2, 15), null);
    }

    @Test
    void rejectsInvalidPeriodBeforeStartingTransaction() {
        assertThatThrownBy(() -> billingGenerationService.generate(
                2028, 13, LocalDate.of(2028, 2, 15), null))
                .isInstanceOf(BusinessRuleException.class);

        verifyNoInteractions(transactionService);
    }

    private static DataIntegrityViolationException periodRace() {
        SQLException sqlException = new SQLException("Duplicate entry for key 'uk_periods'");
        ConstraintViolationException violation =
                new ConstraintViolationException("duplicate period", sqlException, "uk_periods");
        return new DataIntegrityViolationException("period race", violation);
    }
}
