package vn.bluemoon.billing.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.bluemoon.billing.entity.InvoiceItem;

public interface InvoiceItemRepository extends JpaRepository<InvoiceItem, Long> {

    List<InvoiceItem> findAllByInvoiceIdOrderByIdAsc(Long invoiceId);

    Optional<InvoiceItem> findByBillIdAndActiveTrue(Long billId);

    boolean existsByBillIdAndActiveTrue(Long billId);
}
