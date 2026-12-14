package vn.bluemoon.notification.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.common.dto.PageResponse;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.common.exception.ResourceNotFoundException;
import vn.bluemoon.notification.dto.PortalNotificationResponse;
import vn.bluemoon.notification.entity.Notification;
import vn.bluemoon.notification.entity.NotificationRecipient;
import vn.bluemoon.notification.repository.NotificationRecipientRepository;
import vn.bluemoon.user.dto.PortalContext;
import vn.bluemoon.user.service.PortalContextService;

/**
 * Resident portal inbox service strictly scoped to the verified calling user.
 */
@Service
public class PortalNotificationService {

    private final PortalContextService portalContextService;
    private final NotificationRecipientRepository recipientRepository;
    private final Clock clock;

    public PortalNotificationService(
            PortalContextService portalContextService,
            NotificationRecipientRepository recipientRepository,
            Clock clock) {
        this.portalContextService = portalContextService;
        this.recipientRepository = recipientRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<PortalNotificationResponse> listMyNotifications(
            Long userId, boolean unreadOnly, int page, int size) {
        if (page < 0 || size < 1 || size > PageResponse.MAX_SIZE) {
            throw new BusinessRuleException("Invalid pagination parameters");
        }
        PortalContext context = portalContextService.resolve(userId);
        Pageable pageable = PageRequest.of(
                page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        Page<PortalNotificationResponse> result = recipientRepository
                .findPortalInbox(context.userId(), unreadOnly, pageable)
                .map(PortalNotificationService::toPortalResponse);
        return PageResponse.from(result);
    }

    @Transactional
    public PortalNotificationResponse markRead(Long userId, Long recipientId) {
        PortalContext context = portalContextService.resolve(userId);
        NotificationRecipient recipient = recipientRepository
                .findWithNotificationByIdAndUserId(recipientId, context.userId())
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found: " + recipientId));
        if (recipient.getReadAt() == null) {
            recipient.setReadAt(Instant.now(clock).truncatedTo(ChronoUnit.MICROS));
            recipientRepository.saveAndFlush(recipient);
        }
        return toPortalResponse(recipient);
    }

    private static PortalNotificationResponse toPortalResponse(NotificationRecipient recipient) {
        Notification notification = recipient.getNotification();
        return new PortalNotificationResponse(
                recipient.getId(),
                notification.getId(),
                notification.getTitle(),
                notification.getContent(),
                notification.getType(),
                notification.getCollectionPeriodId(),
                recipient.getReadAt() != null,
                recipient.getReadAt(),
                notification.getCreatedAt());
    }
}
