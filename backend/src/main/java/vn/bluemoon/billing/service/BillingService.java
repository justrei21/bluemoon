package vn.bluemoon.billing.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.audit.service.AuditLogService;
import vn.bluemoon.billing.dto.ActiveInvoiceRef;
import vn.bluemoon.billing.dto.BillResponse;
import vn.bluemoon.billing.dto.CollectionPeriodResponse;
import vn.bluemoon.billing.entity.Bill;
import vn.bluemoon.billing.entity.BillStatus;
import vn.bluemoon.billing.entity.CollectionPeriod;
import vn.bluemoon.billing.repository.BillRepository;
import vn.bluemoon.billing.repository.CollectionPeriodRepository;
import vn.bluemoon.billing.repository.InvoiceItemRepository;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.common.exception.ConflictException;
import vn.bluemoon.common.exception.ResourceNotFoundException;
import vn.bluemoon.fee.entity.FeeTypeCode;

@Service
public class BillingService {

    private final CollectionPeriodRepository collectionPeriodRepository;
    private final BillRepository billRepository;
    private final InvoiceItemRepository invoiceItemRepository;
    private final AuditLogService auditLogService;
    private final Clock clock;

    public BillingService(
            CollectionPeriodRepository collectionPeriodRepository,
            BillRepository billRepository,
            InvoiceItemRepository invoiceItemRepository,
            AuditLogService auditLogService,
            Clock clock) {
        this.collectionPeriodRepository = collectionPeriodRepository;
        this.billRepository = billRepository;
        this.invoiceItemRepository = invoiceItemRepository;
        this.auditLogService = auditLogService;
        this.clock = clock;
    }

    public record BilledPeriodHouseholds(
            Long collectionPeriodId,
            int year,
            int month,
            LocalDate dueDate,
            List<Long> householdIds) {
    }

    @Transactional(readOnly = true)
    public BilledPeriodHouseholds findBilledPeriodHouseholds(short year, byte month) {
        CollectionPeriod period = collectionPeriodRepository.findByYearAndMonth(year, month)
                .orElseThrow(() -> new ResourceNotFoundException(
                        String.format("Collection period %02d/%d not found", month, year)));
        List<Long> householdIds = billRepository.findDistinctHouseholdIdsByCollectionPeriodIdAndStatusNot(
                period.getId(), BillStatus.CANCELLED);
        return new BilledPeriodHouseholds(
                period.getId(),
                period.getYear().intValue(),
                period.getMonth().intValue(),
                period.getDueDate(),
                householdIds);
    }

    @Transactional(readOnly = true)
    public Page<CollectionPeriodResponse> listCollectionPeriods(
            Short year,
            Byte month,
            Pageable pageable) {
        return collectionPeriodRepository.search(year, month, pageable)
                .map(BillingService::toCollectionPeriodResponse);
    }

    @Transactional(readOnly = true)
    public Page<BillResponse> listBills(
            Long collectionPeriodId,
            Short year,
            Byte month,
            FeeTypeCode feeTypeCode,
            Long householdId,
            Long apartmentId,
            String apartmentCode,
            BillStatus status,
            boolean overdueOnly,
            Pageable pageable) {
        Page<Bill> page = billRepository.search(
                collectionPeriodId,
                year,
                month,
                feeTypeCode,
                householdId,
                apartmentId,
                normalize(apartmentCode),
                status,
                overdueOnly,
                java.time.LocalDate.now(clock),
                pageable);
        return mapBills(page);
    }

    @Transactional(readOnly = true)
    public BillResponse getBill(Long id) {
        Bill bill = billRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Bill not found: " + id));
        return mapBills(List.of(bill)).get(0);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public BillResponse cancelBill(Long id, String reason, Long actorUserId) {
        if (reason == null || reason.isBlank() || reason.length() > 500) {
            throw new BusinessRuleException("Cancellation reason must contain 1 to 500 characters");
        }
        Bill bill = billRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Bill not found: " + id));
        if (bill.getStatus() != BillStatus.UNPAID) {
            throw new ConflictException("Only unpaid bills can be cancelled");
        }
        if (invoiceItemRepository.existsByBillIdAndActiveTrue(id)) {
            throw new ConflictException("A bill in an active invoice cannot be cancelled");
        }

        String normalizedReason = reason.trim();
        bill.setStatus(BillStatus.CANCELLED);
        bill.setCancelReason(normalizedReason);
        bill.setCancelledAt(Instant.now(clock));
        billRepository.flush();

        auditLogService.log(
                actorUserId,
                "CANCEL_BILL",
                "Bill",
                bill.getId(),
                Map.of("reason", normalizedReason, "amount", bill.getAmount()));
        return mapBills(List.of(bill)).get(0);
    }

    private Page<BillResponse> mapBills(Page<Bill> page) {
        Map<Long, BillResponse> responsesById = mapBills(page.getContent()).stream()
                .collect(Collectors.toMap(BillResponse::id, response -> response));
        return page.map(bill -> responsesById.get(bill.getId()));
    }

    private List<BillResponse> mapBills(List<Bill> bills) {
        if (bills.isEmpty()) {
            return List.of();
        }
        List<Long> billIds = bills.stream().map(Bill::getId).toList();
        Map<Long, Long> invoiceIdsByBillId = invoiceItemRepository
                .findActiveInvoiceRefsByBillIds(billIds)
                .stream()
                .collect(Collectors.toMap(ActiveInvoiceRef::billId, ActiveInvoiceRef::invoiceId));
        return bills.stream()
                .map(bill -> toBillResponse(bill, invoiceIdsByBillId.get(bill.getId())))
                .toList();
    }

    private static CollectionPeriodResponse toCollectionPeriodResponse(CollectionPeriod period) {
        return new CollectionPeriodResponse(
                period.getId(),
                period.getYear().intValue(),
                period.getMonth().intValue(),
                period.getDueDate(),
                period.getCreatedAt());
    }

    private static BillResponse toBillResponse(Bill bill, Long activeInvoiceId) {
        return new BillResponse(
                bill.getId(),
                bill.getHousehold().getId(),
                bill.getApartment().getId(),
                bill.getCollectionPeriod().getId(),
                bill.getCollectionPeriod().getYear().intValue(),
                bill.getCollectionPeriod().getMonth().intValue(),
                bill.getFeeType().getCode(),
                bill.getFeeType().getName(),
                bill.getFeeRate() == null ? null : bill.getFeeRate().getId(),
                bill.getAmount(),
                bill.getStatus(),
                bill.getDueDate(),
                bill.getApartmentCode(),
                bill.getUnitPrice(),
                bill.getArea(),
                bill.getVehicleCount(),
                bill.getVehiclePlates(),
                bill.getUsageQuantity(),
                bill.getProviderNoticeCode(),
                activeInvoiceId,
                bill.getPaymentReferenceCode(),
                bill.getQrCodeUrl(),
                bill.getCancelReason(),
                bill.getCancelledAt(),
                bill.getCreatedAt(),
                bill.getUpdatedAt());
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
