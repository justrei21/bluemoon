package vn.bluemoon.notification.service;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.audit.service.AuditLogService;
import vn.bluemoon.billing.service.BillingService;
import vn.bluemoon.billing.service.BillingService.BilledPeriodHouseholds;
import vn.bluemoon.common.dto.PageResponse;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.notification.dto.AdminNotificationResponse;
import vn.bluemoon.notification.dto.BillingMonthlyNotificationRequest;
import vn.bluemoon.notification.dto.CreateNotificationRequest;
import vn.bluemoon.notification.entity.Notification;
import vn.bluemoon.notification.entity.NotificationRecipient;
import vn.bluemoon.notification.entity.NotificationType;
import vn.bluemoon.notification.repository.NotificationRecipientRepository;
import vn.bluemoon.notification.repository.NotificationRecipientRepository.RecipientStatsProjection;
import vn.bluemoon.notification.repository.NotificationRepository;
import vn.bluemoon.user.service.UserService;

/**
 * Administrative notification service for general announcements and monthly billing notices.
 */
@Service
public class AdminNotificationService {

    public static final String ENTITY_TYPE_NOTIFICATION = "Notification";
    public static final String ACTION_SEND_GENERAL = "NOTIFICATION_SEND";
    public static final String ACTION_SEND_BILLING_MONTHLY = "NOTIFICATION_BILLING_MONTHLY";

    private final NotificationRepository notificationRepository;
    private final NotificationRecipientRepository recipientRepository;
    private final UserService userService;
    private final BillingService billingService;
    private final AuditLogService auditLogService;

    public AdminNotificationService(
            NotificationRepository notificationRepository,
            NotificationRecipientRepository recipientRepository,
            UserService userService,
            BillingService billingService,
            AuditLogService auditLogService) {
        this.notificationRepository = notificationRepository;
        this.recipientRepository = recipientRepository;
        this.userService = userService;
        this.billingService = billingService;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminNotificationResponse> listNotifications(
            NotificationType type, int page, int size) {
        validatePagination(page, size);
        Pageable pageable = PageRequest.of(
                page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        Page<Notification> notificationPage = notificationRepository.searchByType(type, pageable);
        List<Long> ids = notificationPage.getContent().stream().map(Notification::getId).toList();
        Map<Long, RecipientStatsProjection> statsMap = ids.isEmpty()
                ? Map.of()
                : recipientRepository.findStatsByNotificationIdIn(ids).stream()
                        .collect(Collectors.toMap(RecipientStatsProjection::getNotificationId, s -> s));

        Page<AdminNotificationResponse> mapped = notificationPage.map(n -> {
            RecipientStatsProjection stats = statsMap.get(n.getId());
            long total = stats != null ? stats.getRecipientCount() : 0L;
            long read = stats != null ? stats.getReadCount() : 0L;
            return toAdminResponse(n, total, read);
        });
        return PageResponse.from(mapped);
    }

    @Transactional
    public AdminNotificationResponse createGeneralNotification(
            CreateNotificationRequest request, Long actorUserId) {
        List<Long> recipientUserIds = resolveGeneralRecipients(request.targetUserIds());
        Notification notification = persistNotification(
                request.title().trim(),
                request.content().trim(),
                NotificationType.GENERAL,
                null,
                actorUserId,
                recipientUserIds);

        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("type", NotificationType.GENERAL.name());
        detail.put("title", notification.getTitle());
        detail.put("recipientCount", recipientUserIds.size());
        auditLogService.log(actorUserId, ACTION_SEND_GENERAL, ENTITY_TYPE_NOTIFICATION, notification.getId(), detail);

        return toAdminResponse(notification, recipientUserIds.size(), 0L);
    }

    @Transactional
    public AdminNotificationResponse sendBillingMonthlyNotification(
            BillingMonthlyNotificationRequest request, Long actorUserId) {
        BilledPeriodHouseholds periodInfo = billingService.findBilledPeriodHouseholds(
                request.year().shortValue(), request.month().byteValue());
        List<Long> recipientUserIds = userService.findActivePortalUserIdsByHouseholdIds(periodInfo.householdIds());

        String title = normalizeOrDefault(
                request.title(),
                String.format("Thông báo thu phí tháng %02d/%d", periodInfo.month(), periodInfo.year()));
        String content = normalizeOrDefault(
                request.content(),
                String.format(
                        "Ban quản trị thông báo kỳ thu phí tháng %02d/%d đã được phát hành. "
                                + "Hạn thanh toán: %s. Vui lòng kiểm tra mục Hóa đơn & Đóng góp.",
                        periodInfo.month(), periodInfo.year(), periodInfo.dueDate()));

        Notification notification = persistNotification(
                title,
                content,
                NotificationType.BILLING_MONTHLY,
                periodInfo.collectionPeriodId(),
                actorUserId,
                recipientUserIds);

        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("type", NotificationType.BILLING_MONTHLY.name());
        detail.put("year", periodInfo.year());
        detail.put("month", periodInfo.month());
        detail.put("collectionPeriodId", periodInfo.collectionPeriodId());
        detail.put("recipientCount", recipientUserIds.size());
        auditLogService.log(
                actorUserId, ACTION_SEND_BILLING_MONTHLY, ENTITY_TYPE_NOTIFICATION, notification.getId(), detail);

        return toAdminResponse(notification, recipientUserIds.size(), 0L);
    }

    private List<Long> resolveGeneralRecipients(List<Long> targetUserIds) {
        if (targetUserIds == null || targetUserIds.isEmpty()) {
            return userService.findActiveLinkedPortalUserIds();
        }
        Set<Long> uniqueTargets = new LinkedHashSet<>(targetUserIds);
        List<Long> validUserIds = userService.findActiveUserIdsByIds(uniqueTargets);
        if (validUserIds.size() != uniqueTargets.size()) {
            throw new BusinessRuleException("One or more targetUserIds do not belong to ACTIVE USER accounts");
        }
        return validUserIds;
    }

    private Notification persistNotification(
            String title,
            String content,
            NotificationType type,
            Long collectionPeriodId,
            Long actorUserId,
            List<Long> recipientUserIds) {
        Notification notification = new Notification();
        notification.setTitle(title);
        notification.setContent(content);
        notification.setType(type);
        notification.setCollectionPeriodId(collectionPeriodId);
        notification.setCreatedByUserId(actorUserId);
        notification = notificationRepository.saveAndFlush(notification);

        if (!recipientUserIds.isEmpty()) {
            final Notification saved = notification;
            List<NotificationRecipient> recipients = recipientUserIds.stream()
                    .map(uid -> {
                        NotificationRecipient nr = new NotificationRecipient();
                        nr.setNotification(saved);
                        nr.setUserId(uid);
                        nr.setReadAt(null);
                        return nr;
                    })
                    .toList();
            recipientRepository.saveAll(recipients);
            recipientRepository.flush();
        }
        return notification;
    }

    private static AdminNotificationResponse toAdminResponse(
            Notification notification, long recipientCount, long readCount) {
        return new AdminNotificationResponse(
                notification.getId(),
                notification.getTitle(),
                notification.getContent(),
                notification.getType(),
                notification.getCollectionPeriodId(),
                recipientCount,
                readCount,
                notification.getCreatedByUserId(),
                notification.getCreatedAt());
    }

    private static String normalizeOrDefault(String raw, String fallback) {
        return raw == null || raw.isBlank() ? fallback : raw.trim();
    }

    private static void validatePagination(int page, int size) {
        if (page < 0 || size < 1 || size > PageResponse.MAX_SIZE) {
            throw new BusinessRuleException("Invalid pagination parameters");
        }
    }
}
