package com.righthand.notification.service;

import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.notification.infrastructure.persistence.NotificationDeliveryEntity;
import com.righthand.notification.infrastructure.persistence.NotificationDeliveryRepository;
import com.righthand.notification.infrastructure.persistence.NotificationEntity;
import com.righthand.notification.infrastructure.persistence.NotificationRepository;
import com.righthand.notification.infrastructure.persistence.NotificationWebhookEntity;
import com.righthand.notification.infrastructure.persistence.NotificationWebhookRepository;
import com.righthand.support.error.ForbiddenException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

@Service
public class NotificationService {
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_TYPE_LENGTH = 64;
    private static final int MAX_TITLE_LENGTH = 200;
    private static final int MAX_BODY_LENGTH = 1000;
    private static final int MAX_RESOURCE_TYPE_LENGTH = 64;
    private static final int MAX_RESOURCE_ID_LENGTH = 128;
    private static final int MAX_DEDUPE_KEY_LENGTH = 160;
    private static final Set<String> DELIVERY_STATUSES = Set.of(
            NotificationDeliveryEntity.STATUS_PENDING,
            NotificationDeliveryEntity.STATUS_SUCCEEDED,
            NotificationDeliveryEntity.STATUS_FAILED);

    private final NotificationRepository notificationRepository;
    private final NotificationWebhookRepository webhookRepository;
    private final NotificationDeliveryRepository deliveryRepository;
    private final NotificationPreferenceService preferenceService;
    private final Clock clock;
    private final TransactionTemplate requiresNewTransactions;

    public NotificationService(
            NotificationRepository notificationRepository,
            NotificationWebhookRepository webhookRepository,
            NotificationDeliveryRepository deliveryRepository,
            NotificationPreferenceService preferenceService,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.notificationRepository = notificationRepository;
        this.webhookRepository = webhookRepository;
        this.deliveryRepository = deliveryRepository;
        this.preferenceService = preferenceService;
        this.clock = clock;
        this.requiresNewTransactions = new TransactionTemplate(transactionManager);
        this.requiresNewTransactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public NotificationView create(CreateNotificationCommand command) {
        NotificationDraft draft = validate(command);
        try {
            return requiresNewTransactions.execute(status -> createOrReturnExisting(draft));
        } catch (DataIntegrityViolationException exception) {
            Optional<NotificationView> existing = requiresNewTransactions.execute(status ->
                    notificationRepository.findByUserIdAndDedupeKey(draft.userId(), draft.dedupeKey())
                            .map(NotificationService::toView));
            if (existing != null && existing.isPresent()) {
                return existing.get();
            }
            throw exception;
        }
    }

    @Transactional(readOnly = true)
    public PageResult<NotificationView> list(LocalPrincipal actor, int page, int size) {
        validatePage(page, size);
        Page<NotificationEntity> result = notificationRepository
                .findByUserIdOrderByCreatedAtDescIdDesc(actor.id(), PageRequest.of(page, size));
        List<NotificationView> items = result.getContent().stream()
                .map(NotificationService::toView)
                .toList();
        return new PageResult<>(items, page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public long unreadCount(LocalPrincipal actor) {
        return notificationRepository.countByUserIdAndReadAtIsNull(actor.id());
    }

    @Transactional(readOnly = true)
    public NotificationView detail(long notificationId, LocalPrincipal actor) {
        NotificationEntity notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new NotFoundException(
                        "NOTIFICATION_NOT_FOUND", "Notification was not found."));
        if (notification.getUserId() != actor.id()) {
            throw new ForbiddenException(
                    "NOTIFICATION_ACCESS_DENIED", "You do not have access to this notification.");
        }
        return toView(notification);
    }

    @Transactional
    public MarkAllReadView markAllRead(LocalPrincipal actor) {
        int markedCount = notificationRepository.markAllReadByUserId(actor.id(), clock.instant());
        long unreadCount = notificationRepository.countByUserIdAndReadAtIsNull(actor.id());
        return new MarkAllReadView(markedCount, unreadCount);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public NotificationView createInTransaction(CreateNotificationCommand command) {
        NotificationDraft draft = validate(command);
        return createOrReturnExisting(draft);
    }

    @Transactional(readOnly = true)
    public PageResult<NotificationDeliveryView> listDeliveries(
            LocalPrincipal actor, int page, int size, String status) {
        validatePage(page, size);
        String deliveryStatus = validateDeliveryStatus(status);
        PageRequest pageRequest = PageRequest.of(page, size);
        Page<NotificationDeliveryEntity> result = deliveryStatus == null
                ? deliveryRepository.findPageByNotificationUserId(actor.id(), pageRequest)
                : deliveryRepository.findPageByNotificationUserIdAndStatus(
                        actor.id(), deliveryStatus, pageRequest);
        List<NotificationDeliveryView> items = result.getContent().stream()
                .map(NotificationService::toDeliveryView)
                .toList();
        return new PageResult<>(items, page, size, result.getTotalElements());
    }

    @Transactional
    public NotificationView markRead(long notificationId, LocalPrincipal actor) {
        NotificationEntity notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new NotFoundException(
                        "NOTIFICATION_NOT_FOUND", "Notification was not found."));
        if (notification.getUserId() != actor.id()) {
            throw new ForbiddenException(
                    "NOTIFICATION_ACCESS_DENIED", "You do not have access to this notification.");
        }
        notification.markRead(clock.instant());
        notificationRepository.save(notification);
        return toView(notification);
    }

    private NotificationView createOrReturnExisting(NotificationDraft draft) {
        Optional<NotificationEntity> existing = notificationRepository
                .findByUserIdAndDedupeKey(draft.userId(), draft.dedupeKey());
        if (existing.isPresent()) {
            return toView(existing.get());
        }
        NotificationEntity notification = notificationRepository.saveAndFlush(new NotificationEntity(
                draft.userId(),
                draft.type(),
                draft.title(),
                draft.body(),
                draft.resourceType(),
                draft.resourceId(),
                draft.dedupeKey(),
                clock.instant()));
        enqueueDeliveries(notification);
        return toView(notification);
    }

    private void enqueueDeliveries(NotificationEntity notification) {
        if (!preferenceService.isEnabled(notification.getUserId(), NotificationChannel.WEBHOOK)) {
            return;
        }
        List<NotificationWebhookEntity> webhooks = webhookRepository
                .findByUserIdAndEnabledTrueOrderByIdAsc(notification.getUserId());
        for (NotificationWebhookEntity webhook : webhooks) {
            deliveryRepository.save(new NotificationDeliveryEntity(
                    notification.getId(), webhook.getId(), notification.getCreatedAt()));
        }
    }

    private static NotificationDraft validate(CreateNotificationCommand command) {
        if (command == null) {
            throw new ValidationException("INVALID_NOTIFICATION", "Notification request is required.");
        }
        if (command.userId() <= 0) {
            throw new ValidationException(
                    "INVALID_NOTIFICATION_RECIPIENT", "Notification recipient is required.");
        }
        String type = requireText(
                command.type(), MAX_TYPE_LENGTH, "INVALID_NOTIFICATION_TYPE", "Notification type");
        String title = requireText(
                command.title(), MAX_TITLE_LENGTH, "INVALID_NOTIFICATION_TITLE", "Notification title");
        String body = requireText(
                command.body(), MAX_BODY_LENGTH, "INVALID_NOTIFICATION_BODY", "Notification body");
        String dedupeKey = requireText(
                command.dedupeKey(),
                MAX_DEDUPE_KEY_LENGTH,
                "INVALID_NOTIFICATION_DEDUPE_KEY",
                "Notification dedupeKey");
        String resourceType = normalizeOptional(
                command.resourceType(),
                MAX_RESOURCE_TYPE_LENGTH,
                "INVALID_NOTIFICATION_RESOURCE",
                "Notification resourceType");
        String resourceId = normalizeOptional(
                command.resourceId(),
                MAX_RESOURCE_ID_LENGTH,
                "INVALID_NOTIFICATION_RESOURCE",
                "Notification resourceId");
        if ((resourceType == null) != (resourceId == null)) {
            throw new ValidationException(
                    "INVALID_NOTIFICATION_RESOURCE",
                    "Notification resourceType and resourceId must be provided together.");
        }
        return new NotificationDraft(
                command.userId(), type, title, body, resourceType, resourceId, dedupeKey);
    }

    private static String requireText(String value, int maxLength, String code, String field) {
        if (!StringUtils.hasText(value)) {
            throw new ValidationException(code, field + " is required.");
        }
        String normalized = value.trim();
        if (normalized.length() > maxLength) {
            throw new ValidationException(
                    code, field + " must not exceed " + maxLength + " characters.");
        }
        return normalized;
    }

    private static String normalizeOptional(String value, int maxLength, String code, String field) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String normalized = value.trim();
        if (normalized.length() > maxLength) {
            throw new ValidationException(
                    code, field + " must not exceed " + maxLength + " characters.");
        }
        return normalized;
    }

    private static void validatePage(int page, int size) {
        if (page < 0) {
            throw new ValidationException("INVALID_PAGE", "Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationException("INVALID_PAGE_SIZE", "Page size must be between 1 and 100.");
        }
    }

    private static String validateDeliveryStatus(String status) {
        if (status == null) {
            return null;
        }
        if (!DELIVERY_STATUSES.contains(status)) {
            throw new ValidationException(
                    "INVALID_DELIVERY_STATUS",
                    "Delivery status must be one of PENDING, SUCCEEDED, FAILED.");
        }
        return status;
    }

    private static NotificationView toView(NotificationEntity notification) {
        return new NotificationView(
                notification.getId(),
                notification.getType(),
                notification.getTitle(),
                notification.getBody(),
                notification.getResourceType(),
                notification.getResourceId(),
                notification.getReadAt(),
                notification.getCreatedAt());
    }

    private static NotificationDeliveryView toDeliveryView(NotificationDeliveryEntity delivery) {
        return new NotificationDeliveryView(
                delivery.getId(),
                delivery.getNotificationId(),
                delivery.getWebhookId(),
                delivery.getStatus(),
                delivery.getAttempts(),
                delivery.getNextAttemptAt(),
                delivery.getLastError(),
                delivery.getCreatedAt(),
                delivery.getUpdatedAt());
    }

    private record NotificationDraft(
            long userId,
            String type,
            String title,
            String body,
            String resourceType,
            String resourceId,
            String dedupeKey) {
    }
}
