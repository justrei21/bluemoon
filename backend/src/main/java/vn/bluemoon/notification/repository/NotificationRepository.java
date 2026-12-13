package vn.bluemoon.notification.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.bluemoon.notification.entity.Notification;
import vn.bluemoon.notification.entity.NotificationType;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    @Query("""
            SELECT n FROM Notification n
            WHERE (:type IS NULL OR n.type = :type)
            """)
    Page<Notification> searchByType(@Param("type") NotificationType type, Pageable pageable);
}
