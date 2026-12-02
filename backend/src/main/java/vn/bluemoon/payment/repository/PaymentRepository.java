package vn.bluemoon.payment.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.bluemoon.payment.entity.Payment;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByInvoiceId(Long invoiceId);

    Optional<Payment> findByBillId(Long billId);

    Optional<Payment> findByResidentContributionId(Long residentContributionId);

    boolean existsByInvoiceId(Long invoiceId);

    boolean existsByBillId(Long billId);

    boolean existsByResidentContributionId(Long residentContributionId);
}
