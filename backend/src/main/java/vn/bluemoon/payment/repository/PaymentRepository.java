package vn.bluemoon.payment.repository;

import java.util.Optional;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.bluemoon.payment.entity.Payment;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByInvoiceId(Long invoiceId);

    Optional<Payment> findByBillId(Long billId);

    Optional<Payment> findByResidentContributionId(Long residentContributionId);

    boolean existsByInvoiceId(Long invoiceId);

    boolean existsByBillId(Long billId);

    boolean existsByResidentContributionId(Long residentContributionId);

    @Query("""
            SELECT p FROM Payment p
            LEFT JOIN FETCH p.invoice i
            LEFT JOIN FETCH p.bill b
            LEFT JOIN FETCH p.residentContribution rc
            WHERE i.household.id = :householdId
               OR b.household.id = :householdId
               OR rc.household.id = :householdId
            ORDER BY p.paidAt DESC, p.id DESC
            """)
    List<Payment> findAllByHouseholdId(@Param("householdId") Long householdId);

    List<Payment> findAllByPaidAtBetweenOrderByPaidAtDescIdDesc(
            Instant from, Instant to);
}
