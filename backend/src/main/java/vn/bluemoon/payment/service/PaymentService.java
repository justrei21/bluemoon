package vn.bluemoon.payment.service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.audit.service.AuditLogService;
import vn.bluemoon.billing.entity.Bill;
import vn.bluemoon.billing.entity.BillStatus;
import vn.bluemoon.billing.entity.Invoice;
import vn.bluemoon.billing.entity.InvoiceItem;
import vn.bluemoon.billing.entity.InvoiceStatus;
import vn.bluemoon.billing.repository.BillRepository;
import vn.bluemoon.billing.repository.InvoiceItemRepository;
import vn.bluemoon.billing.repository.InvoiceRepository;
import vn.bluemoon.common.exception.ConflictException;
import vn.bluemoon.common.exception.ResourceNotFoundException;
import vn.bluemoon.payment.dto.MarkPaidRequest;
import vn.bluemoon.payment.dto.PaymentReceiptResponse;
import vn.bluemoon.payment.entity.Payment;
import vn.bluemoon.payment.repository.PaymentRepository;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.repository.UserRepository;

@Service
public class PaymentService {

    private final InvoiceRepository invoiceRepository;
    private final InvoiceItemRepository invoiceItemRepository;
    private final BillRepository billRepository;
    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final AuditLogService auditLogService;

    public PaymentService(
            InvoiceRepository invoiceRepository,
            InvoiceItemRepository invoiceItemRepository,
            BillRepository billRepository,
            PaymentRepository paymentRepository,
            UserRepository userRepository,
            AuditLogService auditLogService) {
        this.invoiceRepository = invoiceRepository;
        this.invoiceItemRepository = invoiceItemRepository;
        this.billRepository = billRepository;
        this.paymentRepository = paymentRepository;
        this.userRepository = userRepository;
        this.auditLogService = auditLogService;
    }

    /**
     * Marks an Invoice and all its child Bills as PAID in a single transaction.
     * Locks: Invoice first, then child Bills in ascending ID order (deadlock-safe).
     */
    @Transactional
    public PaymentReceiptResponse markInvoicePaid(Long invoiceId, MarkPaidRequest request, Long actorUserId) {
        Invoice invoice = invoiceRepository.findByIdForUpdate(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + invoiceId));

        if (invoice.getStatus() == InvoiceStatus.PAID) {
            throw new ConflictException("Invoice is already PAID");
        }
        if (invoice.getStatus() == InvoiceStatus.CANCELLED) {
            throw new ConflictException("Invoice is CANCELLED and cannot be paid");
        }

        List<InvoiceItem> activeItems = invoiceItemRepository.findAllByInvoiceIdOrderByIdAsc(invoiceId)
                .stream().filter(InvoiceItem::isActive).toList();

        List<Long> billIds = activeItems.stream().map(item -> item.getBill().getId()).sorted().toList();
        List<Bill> bills = billIds.isEmpty() ? List.of() : billRepository.findAllByIdInForUpdateOrderByIdAsc(billIds);

        for (Bill bill : bills) {
            if (bill.getStatus() != BillStatus.UNPAID) {
                throw new ConflictException("Bill " + bill.getId() + " is not UNPAID (status: " + bill.getStatus() + ")");
            }
        }

        User actor = userRepository.findById(actorUserId).orElse(null);

        Payment payment = new Payment();
        payment.setInvoice(invoice);
        payment.setAmount(invoice.getTotalAmount());
        payment.setMethod(request.method());
        payment.setPayerName(request.payerName());
        payment.setPaidAt(Instant.now());
        payment.setNote(request.note());
        payment.setCollectedBy(actor);
        paymentRepository.save(payment);

        for (Bill bill : bills) {
            bill.setStatus(BillStatus.PAID);
        }
        billRepository.saveAll(bills);

        invoice.setStatus(InvoiceStatus.PAID);
        invoiceRepository.save(invoice);

        auditLogService.log(actor, "PAY_INVOICE", "Invoice", invoiceId,
                Map.of("invoiceNumber", invoice.getNumber(),
                        "amount", invoice.getTotalAmount(),
                        "method", request.method(),
                        "payerName", request.payerName()));

        return toReceipt(payment, invoiceId, null);
    }

    /**
     * Marks a standalone Bill as PAID. Rejects if the bill is inside an active Invoice.
     */
    @Transactional
    public PaymentReceiptResponse markBillPaid(Long billId, MarkPaidRequest request, Long actorUserId) {
        Bill bill = billRepository.findByIdForUpdate(billId)
                .orElseThrow(() -> new ResourceNotFoundException("Bill not found: " + billId));

        if (bill.getStatus() == BillStatus.PAID) {
            throw new ConflictException("Bill is already PAID");
        }
        if (bill.getStatus() == BillStatus.CANCELLED) {
            throw new ConflictException("Bill is CANCELLED and cannot be paid");
        }
        if (invoiceItemRepository.existsByBillIdAndActiveTrue(billId)) {
            throw new ConflictException("Bill " + billId + " is included in an active invoice; pay the invoice instead");
        }

        User actor = userRepository.findById(actorUserId).orElse(null);

        Payment payment = new Payment();
        payment.setBill(bill);
        payment.setAmount(bill.getAmount());
        payment.setMethod(request.method());
        payment.setPayerName(request.payerName());
        payment.setPaidAt(Instant.now());
        payment.setNote(request.note());
        payment.setCollectedBy(actor);
        paymentRepository.save(payment);

        bill.setStatus(BillStatus.PAID);
        billRepository.save(bill);

        auditLogService.log(actor, "PAY_BILL", "Bill", billId,
                Map.of("amount", bill.getAmount(),
                        "method", request.method(),
                        "payerName", request.payerName()));

        return toReceipt(payment, null, billId);
    }

    private PaymentReceiptResponse toReceipt(Payment payment, Long invoiceId, Long billId) {
        String collectedByName = payment.getCollectedBy() != null ? payment.getCollectedBy().getFullName() : null;
        return new PaymentReceiptResponse(
                payment.getId(),
                invoiceId,
                billId,
                payment.getPayerName(),
                payment.getMethod(),
                payment.getAmount(),
                payment.getPaidAt(),
                payment.getNote(),
                collectedByName);
    }
}
