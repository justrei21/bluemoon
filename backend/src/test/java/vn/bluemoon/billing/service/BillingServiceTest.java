package vn.bluemoon.billing.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vn.bluemoon.audit.service.AuditLogService;
import vn.bluemoon.billing.entity.Bill;
import vn.bluemoon.billing.entity.BillStatus;
import vn.bluemoon.billing.repository.BillRepository;
import vn.bluemoon.billing.repository.CollectionPeriodRepository;
import vn.bluemoon.billing.repository.InvoiceItemRepository;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.common.exception.ConflictException;

@ExtendWith(MockitoExtension.class)
class BillingServiceTest {

    @Mock
    private CollectionPeriodRepository collectionPeriodRepository;

    @Mock
    private BillRepository billRepository;

    @Mock
    private InvoiceItemRepository invoiceItemRepository;

    @Mock
    private AuditLogService auditLogService;

    private BillingService billingService;

    @BeforeEach
    void setUp() {
        billingService = new BillingService(
                collectionPeriodRepository,
                billRepository,
                invoiceItemRepository,
                auditLogService,
                Clock.fixed(Instant.parse("2028-02-01T00:00:00Z"), ZoneId.of("UTC")));
    }

    @Test
    void cancellationRejectsBillLinkedToAnActiveInvoice() {
        Bill bill = new Bill();
        bill.setStatus(BillStatus.UNPAID);
        when(billRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(bill));
        when(invoiceItemRepository.existsByBillIdAndActiveTrue(9L)).thenReturn(true);

        assertThatThrownBy(() -> billingService.cancelBill(9L, "Duplicate", 3L))
                .isInstanceOf(ConflictException.class);

        verify(billRepository, never()).flush();
        verify(auditLogService, never()).log(
                org.mockito.ArgumentMatchers.<Long>any(),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyMap());
    }

    @Test
    void cancellationRequiresNonBlankReason() {
        assertThatThrownBy(() -> billingService.cancelBill(9L, "  ", 3L))
                .isInstanceOf(BusinessRuleException.class);

        verify(billRepository, never()).findByIdForUpdate(9L);
    }
}
