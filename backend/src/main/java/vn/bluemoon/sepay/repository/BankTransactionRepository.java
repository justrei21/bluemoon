package vn.bluemoon.sepay.repository;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.bluemoon.sepay.entity.BankTransaction;
import vn.bluemoon.sepay.entity.BankTransactionStatus;

public interface BankTransactionRepository extends JpaRepository<BankTransaction, Long> {

    boolean existsByProviderAndProviderTransactionId(String provider, String providerTransactionId);

    Optional<BankTransaction> findByProviderAndProviderTransactionId(String provider, String providerTransactionId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT bt FROM BankTransaction bt WHERE bt.id = :id")
    Optional<BankTransaction> findByIdForUpdate(@Param("id") Long id);

    @Query("""
            SELECT bt FROM BankTransaction bt
            WHERE (:status IS NULL OR bt.status = :status)
              AND (:from IS NULL OR bt.transactionTime >= :from)
              AND (:toExclusive IS NULL OR bt.transactionTime < :toExclusive)
            ORDER BY bt.transactionTime DESC, bt.id DESC
            """)
    Page<BankTransaction> search(
            @Param("status") BankTransactionStatus status,
            @Param("from") Instant from,
            @Param("toExclusive") Instant toExclusive,
            Pageable pageable);
}
