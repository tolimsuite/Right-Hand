package com.righthand.notification.service;

import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.notification.infrastructure.persistence.NotificationCampaignEntity;
import com.righthand.notification.infrastructure.persistence.NotificationCampaignQueryRepository;
import com.righthand.notification.infrastructure.persistence.NotificationCampaignRecipientEntity;
import com.righthand.notification.infrastructure.persistence.NotificationCampaignRecipientRepository;
import com.righthand.notification.infrastructure.persistence.NotificationCampaignRepository;
import com.righthand.notification.infrastructure.persistence.NotificationDeliveryRepository;
import com.righthand.notification.infrastructure.persistence.NotificationRepository;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

@Service
public class NotificationCampaignService {
    private static final Logger LOG = LoggerFactory.getLogger(NotificationCampaignService.class);
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_KEYWORD_LENGTH = 100;
    private static final int SCHEDULE_BATCH_SIZE = 100;
    private static final String ANNOUNCEMENT_TYPE = "ANNOUNCEMENT";
    private static final String ANNOUNCEMENT_RESOURCE_TYPE = "NOTIFICATION_CAMPAIGN";
    private static final String DEDUPE_PREFIX = "announcement:";
    private static final String ACTIVE_USER_STATUS = "ACTIVE";
    private static final Set<String> CAMPAIGN_STATUSES = Set.of(
            NotificationCampaignEntity.STATUS_DRAFT,
            NotificationCampaignEntity.STATUS_SCHEDULED,
            NotificationCampaignEntity.STATUS_PUBLISHED,
            NotificationCampaignEntity.STATUS_WITHDRAWN);

    private final NotificationCampaignRepository campaignRepository;
    private final NotificationCampaignRecipientRepository recipientRepository;
    private final NotificationCampaignQueryRepository queryRepository;
    private final NotificationRecipientDirectory recipientDirectory;
    private final NotificationService notificationService;
    private final NotificationRepository notificationRepository;
    private final NotificationDeliveryRepository deliveryRepository;
    private final Clock clock;
    private final TransactionTemplate transactions;

    public NotificationCampaignService(
            NotificationCampaignRepository campaignRepository,
            NotificationCampaignRecipientRepository recipientRepository,
            NotificationCampaignQueryRepository queryRepository,
            NotificationRecipientDirectory recipientDirectory,
            NotificationService notificationService,
            NotificationRepository notificationRepository,
            NotificationDeliveryRepository deliveryRepository,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.campaignRepository = campaignRepository;
        this.recipientRepository = recipientRepository;
        this.queryRepository = queryRepository;
        this.recipientDirectory = recipientDirectory;
        this.notificationService = notificationService;
        this.notificationRepository = notificationRepository;
        this.deliveryRepository = deliveryRepository;
        this.clock = clock;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    @Transactional(readOnly = true)
    public PageResult<NotificationCampaignView> list(
            String status, String keyword, int page, int size) {
        validatePage(page, size);
        String normalizedStatus = normalizeStatusFilter(status);
        String normalizedKeyword = normalizeKeyword(keyword);
        Page<NotificationCampaignEntity> result = queryRepository.search(
                normalizedStatus, normalizedKeyword, PageRequest.of(page, size));
        Map<Long, List<Long>> recipientIds = loadRecipientIds(result.getContent());
        List<NotificationCampaignView> items = result.getContent().stream()
                .map(campaign -> toView(
                        campaign, recipientIds.getOrDefault(campaign.getId(), List.of())))
                .toList();
        return new PageResult<>(items, page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public NotificationCampaignView detail(long campaignId) {
        NotificationCampaignEntity campaign = campaignRepository.findById(campaignId)
                .orElseThrow(NotificationCampaignService::campaignNotFound);
        return toView(campaign, recipientsFor(campaign));
    }

    @Transactional
    public NotificationCampaignView create(LocalPrincipal actor, NotificationCampaignDraft draft) {
        Instant now = clock.instant();
        String recipientType = normalizeRecipientType(draft.recipientType());
        List<Long> recipientUserIds = recipientType.equals(NotificationCampaignEntity.RECIPIENT_USERS)
                ? requireRecipients(draft.recipientUserIds())
                : List.of();
        validateRecipients(recipientUserIds);
        NotificationCampaignEntity campaign = new NotificationCampaignEntity(
                actor.id(),
                draft.title().trim(),
                draft.content().trim(),
                recipientType,
                draft.scheduledAt(),
                now);
        campaign.updateRecipientCount(recipientCountFor(recipientType, recipientUserIds));
        campaignRepository.saveAndFlush(campaign);
        insertRecipients(campaign.getId(), recipientUserIds, now);
        return toView(campaign, recipientUserIds);
    }

    @Transactional
    public NotificationCampaignView update(
            LocalPrincipal actor,
            long campaignId,
            long expectedVersion,
            NotificationCampaignDraft draft) {
        NotificationCampaignEntity campaign = requireLocked(campaignId);
        requireExpectedVersion(campaign, expectedVersion);
        requireStatus(campaign, NotificationCampaignEntity.STATUS_DRAFT);
        String recipientType = normalizeRecipientType(draft.recipientType());
        List<Long> recipientUserIds = recipientType.equals(NotificationCampaignEntity.RECIPIENT_USERS)
                ? requireRecipients(draft.recipientUserIds())
                : List.of();
        validateRecipients(recipientUserIds);
        Instant now = clock.instant();
        campaign.updateDraft(
                draft.title().trim(),
                draft.content().trim(),
                recipientType,
                draft.scheduledAt(),
                actor.id(),
                now);
        campaign.updateRecipientCount(recipientCountFor(recipientType, recipientUserIds));
        recipientRepository.deleteByCampaignId(campaignId);
        insertRecipients(campaignId, recipientUserIds, now);
        campaignRepository.save(campaign);
        return toView(campaign, recipientUserIds);
    }

    @Transactional
    public NotificationCampaignView publish(
            LocalPrincipal actor,
            long campaignId,
            long expectedVersion,
            Instant requestedScheduledAt) {
        NotificationCampaignEntity campaign = requireLocked(campaignId);
        requireExpectedVersion(campaign, expectedVersion);
        requireStatus(campaign, NotificationCampaignEntity.STATUS_DRAFT);
        Instant now = clock.instant();
        if (requestedScheduledAt != null) {
            campaign.setScheduledAt(requestedScheduledAt);
        }
        Instant effectiveScheduledAt = campaign.getScheduledAt();
        if (effectiveScheduledAt != null && effectiveScheduledAt.isAfter(now)) {
            campaign.markScheduled(actor.id(), now);
            campaignRepository.save(campaign);
            return toView(campaign, recipientsFor(campaign));
        }
        publishNow(campaign, actor.id(), now);
        campaignRepository.save(campaign);
        return toView(campaign, recipientsFor(campaign));
    }

    @Transactional
    public NotificationCampaignView withdraw(
            LocalPrincipal actor, long campaignId, long expectedVersion) {
        NotificationCampaignEntity campaign = requireLocked(campaignId);
        requireExpectedVersion(campaign, expectedVersion);
        requireStatus(campaign, NotificationCampaignEntity.STATUS_PUBLISHED);
        List<Long> notificationIds =
                notificationRepository.findIdsByDedupeKeyPrefix(DEDUPE_PREFIX + campaignId + ":");
        if (!notificationIds.isEmpty()) {
            deliveryRepository.deleteByNotificationIdIn(notificationIds);
            notificationRepository.deleteByIdIn(notificationIds);
        }
        campaign.markWithdrawn(actor.id(), clock.instant());
        campaignRepository.save(campaign);
        return toView(campaign, recipientsFor(campaign));
    }

    @Transactional
    public NotificationCampaignView cancelSchedule(
            LocalPrincipal actor, long campaignId, long expectedVersion) {
        NotificationCampaignEntity campaign = requireLocked(campaignId);
        requireExpectedVersion(campaign, expectedVersion);
        requireStatus(campaign, NotificationCampaignEntity.STATUS_SCHEDULED);
        campaign.cancelSchedule(actor.id(), clock.instant());
        campaignRepository.save(campaign);
        return toView(campaign, recipientsFor(campaign));
    }

    public int publishDue() {
        Instant now = clock.instant();
        List<Long> dueIds = campaignRepository.findDueIds(
                NotificationCampaignEntity.STATUS_SCHEDULED, now, PageRequest.of(0, SCHEDULE_BATCH_SIZE));
        int published = 0;
        for (Long campaignId : dueIds) {
            try {
                Boolean result = transactions.execute(status -> publishScheduled(campaignId, now));
                if (Boolean.TRUE.equals(result)) {
                    published += 1;
                }
            } catch (RuntimeException exception) {
                LOG.error("Scheduled notification campaign publish failed campaignId={}", campaignId, exception);
            }
        }
        return published;
    }

    private boolean publishScheduled(long campaignId, Instant now) {
        NotificationCampaignEntity campaign = campaignRepository.findByIdForUpdate(campaignId).orElse(null);
        if (campaign == null
                || !NotificationCampaignEntity.STATUS_SCHEDULED.equals(campaign.getStatus())
                || campaign.getScheduledAt() == null
                || campaign.getScheduledAt().isAfter(now)) {
            return false;
        }
        publishNow(campaign, campaign.getUpdatedBy(), now);
        campaignRepository.save(campaign);
        return true;
    }

    private void publishNow(NotificationCampaignEntity campaign, long actorUserId, Instant now) {
        List<Long> recipientUserIds = NotificationCampaignEntity.RECIPIENT_USERS.equals(
                        campaign.getRecipientType())
                ? recipientRepository.findUserIdsByCampaignId(campaign.getId())
                : recipientDirectory.listActiveUserIds();
        for (Long userId : recipientUserIds) {
            notificationService.createInTransaction(new CreateNotificationCommand(
                    userId,
                    ANNOUNCEMENT_TYPE,
                    campaign.getTitle(),
                    campaign.getContent(),
                    ANNOUNCEMENT_RESOURCE_TYPE,
                    Long.toString(campaign.getId()),
                    DEDUPE_PREFIX + campaign.getId() + ":" + userId));
        }
        campaign.markPublished(recipientUserIds.size(), actorUserId, now);
    }

    private List<Long> requireRecipients(List<Long> recipientUserIds) {
        List<Long> distinct = new ArrayList<>(new LinkedHashSet<>(recipientUserIds));
        if (distinct.isEmpty()) {
            throw new ValidationException(
                    "RECIPIENTS_REQUIRED",
                    "At least one recipient is required for recipientType USERS.");
        }
        return distinct;
    }

    private void validateRecipients(List<Long> recipientUserIds) {
        if (recipientUserIds.isEmpty()) {
            return;
        }
        Map<Long, String> statuses = recipientDirectory.findStatuses(recipientUserIds);
        for (Long userId : recipientUserIds) {
            String status = statuses.get(userId);
            if (status == null) {
                throw new ValidationException(
                        "INVALID_RECIPIENT", "One or more notification recipients were not found.");
            }
            if (!ACTIVE_USER_STATUS.equals(status)) {
                throw new ValidationException(
                        "RECIPIENT_INACTIVE", "Notification recipients must be active users.");
            }
        }
    }

    private long recipientCountFor(String recipientType, List<Long> recipientUserIds) {
        if (NotificationCampaignEntity.RECIPIENT_USERS.equals(recipientType)) {
            return recipientUserIds.size();
        }
        return recipientDirectory.countActiveUsers();
    }

    private void insertRecipients(long campaignId, List<Long> recipientUserIds, Instant now) {
        if (recipientUserIds.isEmpty()) {
            return;
        }
        List<NotificationCampaignRecipientEntity> rows = recipientUserIds.stream()
                .map(userId -> new NotificationCampaignRecipientEntity(campaignId, userId, now))
                .toList();
        recipientRepository.saveAll(rows);
    }

    private List<Long> recipientsFor(NotificationCampaignEntity campaign) {
        if (!NotificationCampaignEntity.RECIPIENT_USERS.equals(campaign.getRecipientType())) {
            return List.of();
        }
        return recipientRepository.findUserIdsByCampaignId(campaign.getId());
    }

    private Map<Long, List<Long>> loadRecipientIds(List<NotificationCampaignEntity> campaigns) {
        List<Long> campaignIds = campaigns.stream()
                .filter(campaign -> NotificationCampaignEntity.RECIPIENT_USERS.equals(
                        campaign.getRecipientType()))
                .map(NotificationCampaignEntity::getId)
                .toList();
        if (campaignIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<Long>> grouped = new HashMap<>();
        for (NotificationCampaignRecipientEntity recipient
                : recipientRepository.findByCampaignIdInOrderByCampaignIdAscUserIdAsc(campaignIds)) {
            grouped.computeIfAbsent(recipient.getCampaignId(), key -> new ArrayList<>())
                    .add(recipient.getUserId());
        }
        return grouped;
    }

    private NotificationCampaignEntity requireLocked(long campaignId) {
        return campaignRepository.findByIdForUpdate(campaignId)
                .orElseThrow(NotificationCampaignService::campaignNotFound);
    }

    private static void requireExpectedVersion(NotificationCampaignEntity campaign, long expectedVersion) {
        if (campaign.getVersion() != expectedVersion) {
            throw new ConflictException(
                    "NOTIFICATION_CAMPAIGN_VERSION_CONFLICT",
                    "Notification campaign version does not match expectedVersion.");
        }
    }

    private static void requireStatus(NotificationCampaignEntity campaign, String requiredStatus) {
        if (!requiredStatus.equals(campaign.getStatus())) {
            throw new ConflictException(
                    "NOTIFICATION_CAMPAIGN_STATE_CONFLICT",
                    "Notification campaign must be in " + requiredStatus + " state.");
        }
    }

    private static String normalizeRecipientType(String recipientType) {
        if (recipientType != null) {
            String normalized = recipientType.trim().toUpperCase(Locale.ROOT);
            if (NotificationCampaignEntity.RECIPIENT_ALL.equals(normalized)
                    || NotificationCampaignEntity.RECIPIENT_USERS.equals(normalized)) {
                return normalized;
            }
        }
        throw new ValidationException(
                "INVALID_RECIPIENT_TYPE", "recipientType must be one of ALL, USERS.");
    }

    private static String normalizeStatusFilter(String status) {
        if (!StringUtils.hasText(status)) {
            return null;
        }
        String normalized = status.trim().toUpperCase(Locale.ROOT);
        if (!CAMPAIGN_STATUSES.contains(normalized)) {
            throw new ValidationException(
                    "INVALID_NOTIFICATION_STATUS",
                    "Notification status must be one of DRAFT, SCHEDULED, PUBLISHED, WITHDRAWN.");
        }
        return normalized;
    }

    private static String normalizeKeyword(String keyword) {
        if (!StringUtils.hasText(keyword)) {
            return null;
        }
        String trimmed = keyword.trim();
        if (trimmed.length() > MAX_KEYWORD_LENGTH) {
            throw new ValidationException(
                    "INVALID_KEYWORD", "Keyword must not exceed " + MAX_KEYWORD_LENGTH + " characters.");
        }
        return trimmed;
    }

    private static void validatePage(int page, int size) {
        if (page < 0) {
            throw new ValidationException("INVALID_PAGE", "Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationException("INVALID_PAGE_SIZE", "Page size must be between 1 and 100.");
        }
    }

    private static NotificationCampaignView toView(
            NotificationCampaignEntity campaign, List<Long> recipientUserIds) {
        return new NotificationCampaignView(
                campaign.getId(),
                campaign.getTitle(),
                campaign.getContent(),
                campaign.getRecipientType(),
                campaign.getStatus(),
                campaign.getRecipientCount(),
                recipientUserIds,
                campaign.getScheduledAt(),
                campaign.getPublishedAt(),
                campaign.getWithdrawnAt(),
                campaign.getCreatedBy(),
                campaign.getUpdatedBy(),
                campaign.getCreatedAt(),
                campaign.getUpdatedAt(),
                campaign.getVersion());
    }

    private static NotFoundException campaignNotFound() {
        return new NotFoundException(
                "NOTIFICATION_CAMPAIGN_NOT_FOUND", "Notification campaign was not found.");
    }
}
