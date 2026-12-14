package vn.bluemoon.notification.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.bluemoon.notification.entity.NotificationRecipient;

public interface NotificationRecipientRepository extends JpaRepository<NotificationRecipient, Long> {

    interface RecipientStatsProjection {
        Long getNotificationId();

        long getRecipientCount();

        long getReadCount();
    }

    @Query("""
            SELECT nr.notification.id AS notificationId,
                   COUNT(nr.id) AS recipientCount,
                   SUM(CASE WHEN nr.readAt IS NOT NULL THEN 1 ELSE 0 END) AS readCount
            FROM NotificationRecipient nr
            WHERE nr.notification.id IN :notificationIds
            GROUP BY nr.notification.id
            """)
    List<RecipientStatsProjection> findStatsByNotificationIdIn(
            @Param("notificationIds") Collection<Long> notificationIds);

    @Query(
            value = """
                    SELECT nr FROM NotificationRecipient nr
                    JOIN FETCH nr.notification n
                    WHERE nr.userId = :userId
                      AND (:unreadOnly = false OR nr.readAt IS NULL)
                    """,
            countQuery = """
                    SELECT COUNT(nr) FROM NotificationRecipient nr
                    WHERE nr.userId = :userId
                      AND (:unreadOnly = false OR nr.readAt IS NULL)
                    """)
    Page<NotificationRecipient> findPortalInbox(
            @Param("userId") Long userId,
            @Param("unreadOnly") boolean unreadOnly,
            Pageable pageable);

    @Query("""
            SELECT nr FROM NotificationRecipient nr
            JOIN FETCH nr.notification n
            WHERE nr.id = :id
              AND nr.userId = :userId
            """)
    Optional<NotificationRecipient> findWithNotificationByIdAndUserId(
            @Param("id") Long id,
            @Param("userId") Long userId);
}
