package com.righthand.notification.service.webhook;

import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.notification.entity.NotificationDeliveryEntity;
import com.righthand.notification.entity.NotificationWebhookEntity;
import com.righthand.notification.repository.NotificationDeliveryRepository;
import com.righthand.notification.repository.NotificationWebhookRepository;
import com.righthand.support.error.ForbiddenException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import com.righthand.support.pagination.PageValidator;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationWebhookService {

    private final NotificationWebhookRepository webhookRepository;
    private final NotificationDeliveryRepository deliveryRepository;
    private final NotificationWebhookUrlPolicy urlPolicy;
    private final Clock clock;

    public NotificationWebhookService(
            NotificationWebhookRepository webhookRepository,
            NotificationDeliveryRepository deliveryRepository,
            NotificationWebhookUrlPolicy urlPolicy,
            Clock clock) {
        this.webhookRepository = webhookRepository;
        this.deliveryRepository = deliveryRepository;
        this.urlPolicy = urlPolicy;
        this.clock = clock;
    }

    @Transactional
    public NotificationWebhookView createWebhook(LocalPrincipal actor, String url) {
        String normalizedUrl = url.trim();
        URI uri = urlPolicy.parseUrl(normalizedUrl);
        urlPolicy.requireAllowedHost(uri);
        Optional<NotificationWebhookEntity> existing =
                webhookRepository.findByUserIdAndUrl(actor.id(), normalizedUrl);
        if (existing.isPresent()) {
            NotificationWebhookEntity webhook = existing.get();
            if (!webhook.isEnabled()) {
                webhook.enable();
                webhookRepository.save(webhook);
            }
            return toView(webhook);
        }
        NotificationWebhookEntity webhook = webhookRepository.save(
                new NotificationWebhookEntity(actor.id(), normalizedUrl, clock.instant()));
        return toView(webhook);
    }

    @Transactional(readOnly = true)
    public PageResult<NotificationWebhookView> listWebhooks(LocalPrincipal actor, int page, int size) {
        validatePage(page, size);
        Page<NotificationWebhookEntity> result = webhookRepository
                .findByUserIdOrderByCreatedAtDescIdDesc(actor.id(), PageRequest.of(page, size));
        List<NotificationWebhookView> items = result.getContent().stream()
                .map(NotificationWebhookService::toView)
                .toList();
        return new PageResult<>(items, page, size, result.getTotalElements());
    }

    @Transactional
    public void disableWebhook(LocalPrincipal actor, long webhookId) {
        NotificationWebhookEntity webhook = webhookRepository.findById(webhookId)
                .orElseThrow(() -> new NotFoundException(
                        "NOTIFICATION_WEBHOOK_NOT_FOUND", "Notification webhook was not found."));
        if (webhook.getUserId() != actor.id()) {
            throw new ForbiddenException(
                    "NOTIFICATION_WEBHOOK_ACCESS_DENIED",
                    "You do not have access to this notification webhook.");
        }
        if (webhook.isEnabled()) {
            webhook.disable();
            webhookRepository.save(webhook);
            Instant now = clock.instant();
            List<NotificationDeliveryEntity> pendingDeliveries = deliveryRepository
                    .findByWebhookIdAndStatus(webhookId, NotificationDeliveryEntity.STATUS_PENDING);
            for (NotificationDeliveryEntity delivery : pendingDeliveries) {
                delivery.markFailed("WEBHOOK_DISABLED", now);
                deliveryRepository.save(delivery);
            }
        }
    }

    private static void validatePage(int page, int size) {
        PageValidator.validate(page, size);
    }

    private static NotificationWebhookView toView(NotificationWebhookEntity webhook) {
        return new NotificationWebhookView(
                webhook.getId(),
                webhook.getUrl(),
                webhook.isEnabled(),
                webhook.getCreatedAt());
    }
}
