package vn.bluemoon.billing.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.audit.service.AuditLogService;
import vn.bluemoon.billing.dto.BillResponse;
import vn.bluemoon.billing.dto.InvoiceCancelRequest;
import vn.bluemoon.billing.dto.InvoiceCreateRequest;
import vn.bluemoon.billing.dto.InvoiceItemResponse;
import vn.bluemoon.billing.dto.InvoiceResponse;
import vn.bluemoon.billing.entity.Bill;
import vn.bluemoon.billing.entity.BillStatus;
import vn.bluemoon.billing.entity.Invoice;
import vn.bluemoon.billing.entity.InvoiceItem;
import vn.bluemoon.billing.entity.InvoiceStatus;
import vn.bluemoon.billing.repository.BillRepository;
import vn.bluemoon.billing.repository.InvoiceItemRepository;
import vn.bluemoon.billing.repository.InvoiceRepository;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.common.exception.ConflictException;
import vn.bluemoon.common.exception.ResourceNotFoundException;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;
import vn.bluemoon.household.repository.HouseholdRepository;
import vn.bluemoon.payment.service.PaymentReferenceService;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.repository.UserRepository;

@Service
public class InvoiceService {

    private final InvoiceRepository invoiceRepository;
    private final InvoiceItemRepository invoiceItemRepository;
    private final BillRepository billRepository;
    private final HouseholdRepository householdRepository;
    private final UserRepository userRepository;
    private final PaymentReferenceService paymentReferenceService;
    private final AuditLogService auditLogService;

    public InvoiceService(
            InvoiceRepository invoiceRepository,
            InvoiceItemRepository invoiceItemRepository,
            BillRepository billRepository,
            HouseholdRepository householdRepository,
            UserRepository userRepository,
            PaymentReferenceService paymentReferenceService,
            AuditLogService auditLogService) {
        this.invoiceRepository = invoiceRepository;
        this.invoiceItemRepository = invoiceItemRepository;
        this.billRepository = billRepository;
        this.householdRepository = householdRepository;
        this.userRepository = userRepository;
        this.paymentReferenceService = paymentReferenceService;
        this.auditLogService = auditLogService;
    }

    /**
     * Creates an Invoice grouping selected UNPAID bills for a household.
     * Bills are locked in ascending ID order to avoid deadlocks.
     */
    @Transactional
    public InvoiceResponse createInvoice(InvoiceCreateRequest request, Long actorUserId) {
        Household household = householdRepository.findByIdAndDeletedFalse(request.householdId())
                .orElseThrow(() -> new ResourceNotFoundException("Household not found: " + request.householdId()));

        if (household.getStatus() != HouseholdStatus.ACTIVE) {
            throw new BusinessRuleException("Household is not ACTIVE");
        }

        if (request.billIds().isEmpty()) {
            throw new BusinessRuleException("At least one bill ID must be provided");
        }

        List<Long> sortedIds = request.billIds().stream().distinct().sorted().toList();
        List<Bill> bills = billRepository.findAllByIdInForUpdateOrderByIdAsc(sortedIds);

        if (bills.size() != sortedIds.size()) {
            throw new ResourceNotFoundException("One or more bills not found");
        }

        for (Bill bill : bills) {
            if (!bill.getHousehold().getId().equals(request.householdId())) {
                throw new BusinessRuleException("Bill " + bill.getId() + " does not belong to household " + request.householdId());
            }
            if (bill.getStatus() != BillStatus.UNPAID) {
                throw new BusinessRuleException("Bill " + bill.getId() + " is not UNPAID (status: " + bill.getStatus() + ")");
            }
            if (invoiceItemRepository.existsByBillIdAndActiveTrue(bill.getId())) {
                throw new ConflictException("Bill " + bill.getId() + " is already included in an active invoice");
            }
        }

        BigDecimal totalAmount = bills.stream()
                .map(Bill::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        Bill firstBill = bills.get(0);
        String invoiceNumber = generateInvoiceNumber();

        Invoice invoice = new Invoice();
        invoice.setHousehold(household);
        invoice.setApartment(household.getApartment());
        invoice.setNumber(invoiceNumber);
        invoice.setTotalAmount(totalAmount);
        invoice.setStatus(InvoiceStatus.UNPAID);
        invoice.setDueDate(firstBill.getDueDate());
        invoice.setApartmentCode(household.getApartment().getCode());
        invoice.setHeadName(household.getHeadResident() != null ? household.getHeadResident().getFullName() : "");
        invoiceRepository.save(invoice);

        String refCode = paymentReferenceService.generateForInvoice(invoice);
        invoice.setPaymentReferenceCode(refCode);
        invoiceRepository.save(invoice);

        List<InvoiceItem> items = new ArrayList<>();
        for (Bill bill : bills) {
            InvoiceItem item = new InvoiceItem();
            item.setInvoice(invoice);
            item.setBill(bill);
            item.setFeeTypeCode(bill.getFeeType().getCode());
            item.setAmount(bill.getAmount());
            item.setUnitPrice(bill.getUnitPrice());
            item.setArea(bill.getArea());
            item.setVehicleCount(bill.getVehicleCount());
            item.setActive(true);
            items.add(item);
        }
        invoiceItemRepository.saveAll(items);

        User actor = userRepository.findById(actorUserId).orElse(null);
        auditLogService.log(actor, "CREATE_INVOICE", "Invoice", invoice.getId(),
                Map.of("invoiceNumber", invoiceNumber, "householdId", request.householdId(),
                        "totalAmount", totalAmount, "billCount", bills.size()));

        return toResponse(invoice, items);
    }

    @Transactional(readOnly = true)
    public InvoiceResponse getInvoice(Long id) {
        Invoice invoice = invoiceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + id));
        List<InvoiceItem> items = invoiceItemRepository.findAllByInvoiceIdOrderByIdAsc(id);
        return toResponse(invoice, items);
    }

    @Transactional(readOnly = true)
    public List<InvoiceResponse> listByHousehold(Long householdId) {
        return invoiceRepository.findAllByHouseholdIdOrderByIdDesc(householdId).stream()
                .map(inv -> toResponse(inv, invoiceItemRepository.findAllByInvoiceIdOrderByIdAsc(inv.getId())))
                .toList();
    }

    /**
     * Cancels an UNPAID invoice: sets active=false on all InvoiceItems (freeing bills for re-grouping),
     * and marks the invoice CANCELLED with reason and timestamp.
     */
    @Transactional
    public InvoiceResponse cancelInvoice(Long id, InvoiceCancelRequest request, Long actorUserId) {
        Invoice invoice = invoiceRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + id));

        if (invoice.getStatus() != InvoiceStatus.UNPAID) {
            throw new BusinessRuleException("Only UNPAID invoices can be cancelled (current status: " + invoice.getStatus() + ")");
        }

        List<InvoiceItem> items = invoiceItemRepository.findAllByInvoiceIdOrderByIdAsc(id);
        for (InvoiceItem item : items) {
            item.setActive(false);
        }
        invoiceItemRepository.saveAll(items);

        invoice.setStatus(InvoiceStatus.CANCELLED);
        invoice.setCancelReason(request.cancelReason());
        invoice.setCancelledAt(Instant.now());
        invoiceRepository.save(invoice);

        User actor = userRepository.findById(actorUserId).orElse(null);
        auditLogService.log(actor, "CANCEL_INVOICE", "Invoice", invoice.getId(),
                Map.of("reason", request.cancelReason(), "invoiceNumber", invoice.getNumber()));

        return toResponse(invoice, items);
    }

    @Transactional(readOnly = true)
    public List<BillResponse> listUnpaidBillsByHousehold(Long householdId) {
        List<Bill> bills = billRepository.findAllByHouseholdIdAndStatusOrderByIdAsc(householdId, BillStatus.UNPAID);
        return bills.stream().map(this::toBillResponse).toList();
    }

    private BillResponse toBillResponse(Bill bill) {
        Long activeInvoiceId = invoiceItemRepository.findActiveInvoiceIdByBillId(bill.getId())
                .orElse(null);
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

    private InvoiceResponse toResponse(Invoice invoice, List<InvoiceItem> items) {
        List<InvoiceItemResponse> itemResponses = items.stream()
                .map(item -> new InvoiceItemResponse(
                        item.getId(),
                        item.getBill().getId(),
                        item.getFeeTypeCode(),
                        item.getAmount(),
                        item.getUnitPrice(),
                        item.getArea(),
                        item.getVehicleCount(),
                        item.isActive()))
                .toList();

        return new InvoiceResponse(
                invoice.getId(),
                invoice.getHousehold().getId(),
                invoice.getApartment().getId(),
                invoice.getNumber(),
                invoice.getTotalAmount(),
                invoice.getStatus(),
                invoice.getDueDate(),
                invoice.getApartmentCode(),
                invoice.getHeadName(),
                invoice.getPaymentReferenceCode(),
                invoice.getCancelReason(),
                invoice.getCancelledAt(),
                invoice.getCreatedAt(),
                invoice.getUpdatedAt(),
                itemResponses);
    }

    private String generateInvoiceNumber() {
        String ts = String.valueOf(System.currentTimeMillis());
        int rand = (int) (Math.random() * 9000) + 1000;
        return "INV-" + ts + "-" + rand;
    }
}
