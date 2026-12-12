package vn.bluemoon.billing.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.bluemoon.billing.dto.ActiveInvoiceRef;
import vn.bluemoon.billing.entity.InvoiceItem;

public interface InvoiceItemRepository extends JpaRepository<InvoiceItem, Long> {

    List<InvoiceItem> findAllByInvoiceIdOrderByIdAsc(Long invoiceId);

    Optional<InvoiceItem> findByBillIdAndActiveTrue(Long billId);

    @Query("""
            SELECT ii.invoice.id FROM InvoiceItem ii
            WHERE ii.bill.id = :billId AND ii.active = true
            """)
    Optional<Long> findActiveInvoiceIdByBillId(@Param("billId") Long billId);

    boolean existsByBillIdAndActiveTrue(Long billId);

    @Query("""
            SELECT new vn.bluemoon.billing.dto.ActiveInvoiceRef(ii.bill.id, ii.invoice.id)
            FROM InvoiceItem ii
            WHERE ii.bill.id IN :billIds AND ii.active = true
            """)
    List<ActiveInvoiceRef> findActiveInvoiceRefsByBillIds(@Param("billIds") List<Long> billIds);
}
