package vn.bluemoon.payment.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.bluemoon.payment.entity.PaymentReference;

public interface PaymentReferenceRepository extends JpaRepository<PaymentReference, Long> {

    Optional<PaymentReference> findByCode(String code);

    boolean existsByCode(String code);

    Optional<PaymentReference> findByInvoiceId(Long invoiceId);

    Optional<PaymentReference> findByBillId(Long billId);

    Optional<PaymentReference> findByResidentContributionId(Long residentContributionId);
}
