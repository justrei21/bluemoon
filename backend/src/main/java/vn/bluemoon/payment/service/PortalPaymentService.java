package vn.bluemoon.payment.service;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.payment.dto.PaymentReceiptResponse;
import vn.bluemoon.payment.entity.Payment;
import vn.bluemoon.payment.repository.PaymentRepository;
import vn.bluemoon.user.dto.PortalContext;
import vn.bluemoon.user.service.PortalContextService;

@Service
public class PortalPaymentService {

    private final PortalContextService portalContextService;
    private final PaymentRepository paymentRepository;

    public PortalPaymentService(
            PortalContextService portalContextService,
            PaymentRepository paymentRepository) {
        this.portalContextService = portalContextService;
        this.paymentRepository = paymentRepository;
    }

    @Transactional(readOnly = true)
    public List<PaymentReceiptResponse> list(Long userId) {
        PortalContext context = portalContextService.resolve(userId);
        return paymentRepository.findAllByHouseholdId(context.householdId()).stream()
                .map(this::toResponse)
                .toList();
    }

    private PaymentReceiptResponse toResponse(Payment payment) {
        Long invoiceId = payment.getInvoice() != null ? payment.getInvoice().getId() : null;
        Long billId = payment.getBill() != null ? payment.getBill().getId() : null;
        String collectedByName = payment.getCollectedBy() != null
                ? payment.getCollectedBy().getFullName()
                : null;
        return new PaymentReceiptResponse(
                payment.getId(), invoiceId, billId, payment.getPayerName(),
                payment.getMethod(), payment.getAmount(), payment.getPaidAt(),
                payment.getNote(), collectedByName);
    }
}
