package vn.bluemoon.billing.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.billing.dto.BillResponse;
import vn.bluemoon.billing.dto.InvoiceItemResponse;
import vn.bluemoon.billing.dto.InvoiceResponse;
import vn.bluemoon.billing.dto.PortalBillingSummaryResponse;
import vn.bluemoon.billing.entity.Bill;
import vn.bluemoon.billing.entity.BillStatus;
import vn.bluemoon.billing.entity.Invoice;
import vn.bluemoon.billing.entity.InvoiceItem;
import vn.bluemoon.billing.entity.InvoiceStatus;
import vn.bluemoon.billing.repository.BillRepository;
import vn.bluemoon.billing.repository.InvoiceItemRepository;
import vn.bluemoon.billing.repository.InvoiceRepository;
import vn.bluemoon.common.exception.ResourceNotFoundException;
import vn.bluemoon.payment.repository.PaymentRepository;
import vn.bluemoon.user.dto.PortalContext;
import vn.bluemoon.user.service.PortalContextService;

@Service
public class PortalBillingService {

    private final PortalContextService portalContextService;
    private final BillRepository billRepository;
    private final InvoiceRepository invoiceRepository;
    private final InvoiceItemRepository invoiceItemRepository;
    private final PaymentRepository paymentRepository;
    private final BillingService billingService;
    private final InvoiceService invoiceService;
    private final Clock clock;

    public PortalBillingService(
            PortalContextService portalContextService,
            BillRepository billRepository,
            InvoiceRepository invoiceRepository,
            InvoiceItemRepository invoiceItemRepository,
            PaymentRepository paymentRepository,
            BillingService billingService,
            InvoiceService invoiceService,
            Clock clock) {
        this.portalContextService = portalContextService;
        this.billRepository = billRepository;
        this.invoiceRepository = invoiceRepository;
        this.invoiceItemRepository = invoiceItemRepository;
        this.paymentRepository = paymentRepository;
        this.billingService = billingService;
        this.invoiceService = invoiceService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<BillResponse> listBills(
            Long userId, BillStatus status, Short year, Byte month, Pageable pageable) {
        PortalContext context = portalContextService.resolve(userId);
        return billingService.listBills(
                null, year, month, null, context.householdId(), null, null,
                status, false, pageable);
    }

    @Transactional(readOnly = true)
    public BillResponse getBill(Long userId, Long id) {
        PortalContext context = portalContextService.resolve(userId);
        Bill bill = billRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Bill not found: " + id));
        if (!bill.getHousehold().getId().equals(context.householdId())) {
            throw new ResourceNotFoundException("Bill not found: " + id);
        }
        return billingService.getBill(id);
    }

    @Transactional(readOnly = true)
    public List<InvoiceResponse> listInvoices(Long userId, InvoiceStatus status) {
        PortalContext context = portalContextService.resolve(userId);
        List<Invoice> invoices = status == null
                ? invoiceRepository.findAllByHouseholdIdOrderByIdDesc(context.householdId())
                : invoiceRepository.findAllByHouseholdIdAndStatusOrderByIdDesc(context.householdId(), status);
        return invoices.stream().map(this::toInvoiceResponse).toList();
    }

    @Transactional(readOnly = true)
    public InvoiceResponse getInvoice(Long userId, Long id) {
        PortalContext context = portalContextService.resolve(userId);
        Invoice invoice = invoiceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + id));
        if (!invoice.getHousehold().getId().equals(context.householdId())) {
            throw new ResourceNotFoundException("Invoice not found: " + id);
        }
        return invoiceService.getInvoice(id);
    }

    @Transactional(readOnly = true)
    public PortalBillingSummaryResponse summary(Long userId) {
        PortalContext context = portalContextService.resolve(userId);
        LocalDate today = LocalDate.now(clock);
        List<Bill> unpaidBills = billRepository
                .findAllByHouseholdIdAndStatusOrderByIdAsc(context.householdId(), BillStatus.UNPAID);
        List<Bill> standaloneUnpaid = unpaidBills.stream()
                .filter(bill -> !invoiceItemRepository.existsByBillIdAndActiveTrue(bill.getId()))
                .toList();
        List<Invoice> unpaidInvoices = invoiceRepository
                .findAllByHouseholdIdAndStatusOrderByIdDesc(context.householdId(), InvoiceStatus.UNPAID);

        BigDecimal standaloneTotal = standaloneUnpaid.stream()
                .map(Bill::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal invoiceTotal = unpaidInvoices.stream()
                .map(Invoice::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal overdueBills = standaloneUnpaid.stream()
                .filter(bill -> bill.getDueDate().isBefore(today))
                .map(Bill::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal overdueInvoices = unpaidInvoices.stream()
                .filter(invoice -> invoice.getDueDate().isBefore(today))
                .map(Invoice::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);

        ZoneId zone = clock.getZone();
        int year = LocalDate.now(clock).getYear();
        LocalDate first = LocalDate.of(year, 1, 1);
        LocalDate next = first.plusYears(1);
        BigDecimal paidThisYear = paymentRepository
                .findAllByPaidAtBetweenOrderByPaidAtDescIdDesc(
                        first.atStartOfDay(zone).toInstant(),
                        next.atStartOfDay(zone).toInstant())
                .stream()
                .filter(payment -> payment.getResidentContribution() == null)
                .filter(payment -> payment.getBill() == null
                        || payment.getBill().getHousehold().getId().equals(context.householdId()))
                .filter(payment -> payment.getInvoice() == null
                        || payment.getInvoice().getHousehold().getId().equals(context.householdId()))
                .map(vn.bluemoon.payment.entity.Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal contributed = paymentRepository.findAllByHouseholdId(context.householdId()).stream()
                .filter(payment -> payment.getResidentContribution() != null)
                .map(vn.bluemoon.payment.entity.Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new PortalBillingSummaryResponse(
                standaloneTotal.add(invoiceTotal),
                overdueBills.add(overdueInvoices),
                standaloneUnpaid.size(),
                unpaidInvoices.size(),
                paidThisYear,
                contributed);
    }

    private InvoiceResponse toInvoiceResponse(Invoice invoice) {
        List<InvoiceItem> items = invoiceItemRepository
                .findAllByInvoiceIdOrderByIdAsc(invoice.getId());
        return new InvoiceResponse(
                invoice.getId(), invoice.getHousehold().getId(), invoice.getApartment().getId(),
                invoice.getNumber(), invoice.getTotalAmount(), invoice.getStatus(),
                invoice.getDueDate(), invoice.getApartmentCode(), invoice.getHeadName(),
                invoice.getPaymentReferenceCode(), invoice.getCancelReason(),
                invoice.getCancelledAt(), invoice.getCreatedAt(), invoice.getUpdatedAt(),
                items.stream().map(item -> new InvoiceItemResponse(
                        item.getId(), item.getBill().getId(), item.getFeeTypeCode(),
                        item.getAmount(), item.getUnitPrice(), item.getArea(),
                        item.getVehicleCount(), item.isActive())).toList());
    }
}
