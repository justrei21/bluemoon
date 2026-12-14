package vn.bluemoon.sepay.service;

import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.billing.entity.Bill;
import vn.bluemoon.billing.entity.BillStatus;
import vn.bluemoon.billing.entity.Invoice;
import vn.bluemoon.billing.entity.InvoiceStatus;
import vn.bluemoon.billing.repository.BillRepository;
import vn.bluemoon.billing.repository.InvoiceItemRepository;
import vn.bluemoon.billing.repository.InvoiceRepository;
import vn.bluemoon.contribution.entity.Contribution;
import vn.bluemoon.contribution.entity.ContributionStatus;
import vn.bluemoon.contribution.entity.ResidentContribution;
import vn.bluemoon.contribution.entity.ResidentContributionStatus;
import vn.bluemoon.contribution.repository.ContributionRepository;
import vn.bluemoon.contribution.repository.ResidentContributionRepository;
import vn.bluemoon.payment.entity.Payment;
import vn.bluemoon.payment.entity.PaymentMethod;
import vn.bluemoon.payment.repository.PaymentRepository;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.sepay.entity.BankTransaction;

/**
 * Applies a bank transaction to a payable target under the ARCHITECTURE 3.2 lock order.
 * Each method returns {@code null} on success, or the reason the target cannot be paid
 * (nothing is modified in that case).
 */
@Component
public class SePayPaymentApplier {

    private static final int PAYER_NAME_MAX = 150;

    private final InvoiceRepository invoiceRepository;
    private final InvoiceItemRepository invoiceItemRepository;
    private final BillRepository billRepository;
    private final ContributionRepository contributionRepository;
    private final ResidentContributionRepository residentContributionRepository;
    private final PaymentRepository paymentRepository;

    public SePayPaymentApplier(
            InvoiceRepository invoiceRepository,
            InvoiceItemRepository invoiceItemRepository,
            BillRepository billRepository,
            ContributionRepository contributionRepository,
            ResidentContributionRepository residentContributionRepository,
            PaymentRepository paymentRepository) {
        this.invoiceRepository = invoiceRepository;
        this.invoiceItemRepository = invoiceItemRepository;
        this.billRepository = billRepository;
        this.contributionRepository = contributionRepository;
        this.residentContributionRepository = residentContributionRepository;
        this.paymentRepository = paymentRepository;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public String applyToInvoice(Long invoiceId, BankTransaction tx) {
        Invoice invoice = invoiceRepository.findByIdForUpdate(invoiceId).orElse(null);
        if (invoice == null) {
            return "Invoice not found: " + invoiceId;
        }
        if (invoice.getStatus() != InvoiceStatus.UNPAID) {
            return "Invoice " + invoiceId + " is " + invoice.getStatus();
        }
        if (invoice.getTotalAmount().compareTo(tx.getAmount()) != 0) {
            return "Amount mismatch for invoice " + invoiceId;
        }

        List<Long> billIds = invoiceItemRepository.findAllByInvoiceIdOrderByIdAsc(invoiceId).stream()
                .map(item -> item.getBill().getId())
                .toList();
        if (!billIds.isEmpty()) {
            for (Bill bill : billRepository.findAllByIdInForUpdateOrderByIdAsc(billIds)) {
                if (bill.getStatus() == BillStatus.UNPAID) {
                    bill.setStatus(BillStatus.PAID);
                }
            }
        }
        invoice.setStatus(InvoiceStatus.PAID);

        Payment payment = newPayment(tx, invoice.getHeadName());
        payment.setInvoice(invoice);
        paymentRepository.save(payment);
        return null;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public String applyToBill(Long billId, BankTransaction tx) {
        Bill bill = billRepository.findByIdForUpdate(billId).orElse(null);
        if (bill == null) {
            return "Bill not found: " + billId;
        }
        if (bill.getStatus() != BillStatus.UNPAID) {
            return "Bill " + billId + " is " + bill.getStatus();
        }
        if (invoiceItemRepository.existsByBillIdAndActiveTrue(billId)) {
            return "Bill " + billId + " belongs to an active invoice";
        }
        if (bill.getAmount().compareTo(tx.getAmount()) != 0) {
            return "Amount mismatch for bill " + billId;
        }

        bill.setStatus(BillStatus.PAID);

        Resident head = bill.getHousehold().getHeadResident();
        Payment payment = newPayment(tx, head != null ? head.getFullName() : bill.getApartmentCode());
        payment.setBill(bill);
        paymentRepository.save(payment);
        return null;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public String applyToContribution(Long residentContributionId, BankTransaction tx) {
        ResidentContribution unlocked = residentContributionRepository.findById(residentContributionId).orElse(null);
        if (unlocked == null) {
            return "Resident contribution not found: " + residentContributionId;
        }
        Contribution campaign = contributionRepository
                .findByIdForUpdate(unlocked.getContribution().getId())
                .orElseThrow();
        ResidentContribution rc = residentContributionRepository.findByIdForUpdate(residentContributionId)
                .orElseThrow();

        if (campaign.getStatus() != ContributionStatus.ACTIVE) {
            return "Contribution campaign " + campaign.getId() + " is " + campaign.getStatus();
        }
        if (rc.getStatus() != ResidentContributionStatus.PENDING) {
            return "Resident contribution " + residentContributionId + " is " + rc.getStatus();
        }
        if (rc.getAmount().compareTo(tx.getAmount()) != 0) {
            return "Amount mismatch for resident contribution " + residentContributionId;
        }

        rc.setStatus(ResidentContributionStatus.PAID);
        campaign.setCurrentAmount(campaign.getCurrentAmount().add(rc.getAmount()));

        Payment payment = newPayment(tx, rc.getPayerName());
        payment.setResidentContribution(rc);
        paymentRepository.save(payment);
        return null;
    }

    private static Payment newPayment(BankTransaction tx, String payerName) {
        Payment payment = new Payment();
        payment.setAmount(tx.getAmount());
        payment.setMethod(PaymentMethod.SEPAY);
        payment.setPayerName(truncate(payerName != null && !payerName.isBlank() ? payerName : "SePay"));
        payment.setPaidAt(tx.getTransactionTime() != null ? tx.getTransactionTime() : Instant.now());
        payment.setBankTransactionId(tx.getId());
        return payment;
    }

    private static String truncate(String value) {
        return value.length() <= PAYER_NAME_MAX ? value : value.substring(0, PAYER_NAME_MAX);
    }
}
