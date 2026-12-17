package com.righthand.notification.service.delivery;

import com.righthand.notification.entity.NotificationDeliveryEntity;
import com.righthand.notification.entity.NotificationEntity;
import com.righthand.notification.entity.NotificationWebhookEntity;
import com.righthand.notification.repository.NotificationDeliveryRepository;
import com.righthand.notification.repository.NotificationRepository;
import com.righthand.notification.repository.NotificationWebhookRepository;
import com.righthand.notification.service.webhook.NotificationWebhookSigner;
import com.righthand.notification.service.webhook.NotificationWebhookUrlPolicy;
import com.righthand.support.error.ValidationException;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class NotificationDeliveryService {
    private static final Logger LOG = LoggerFactory.getLogger(NotificationDeliveryService.class);
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(5);
    private static final String CONTENT_TYPE_JSON = "application/json";
    private static final int MAX_INSTANCE_ID_LENGTH = 128;

    private final NotificationDeliveryRepository deliveryRepository;
    private final NotificationWebhookRepository webhookRepository;
    private final NotificationRepository notificationRepository;
    private final NotificationWebhookUrlPolicy urlPolicy;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final TransactionTemplate transactions;
    private final HttpClient httpClient;
    private final int batchSize;
    private final int maxAttempts;
    private final long retryBackoffSeconds;
    private final long leaseSeconds;
    private final String instanceId;
    private final NotificationWebhookSigner webhookSigner;

    public NotificationDeliveryService(
            NotificationDeliveryRepository deliveryRepository,
            NotificationWebhookRepository webhookRepository,
            NotificationRepository notificationRepository,
            NotificationWebhookUrlPolicy urlPolicy,
            ObjectMapper objectMapper,
            Clock clock,
            PlatformTransactionManager transactionManager,
            @Value("${right-hand.notification.delivery-batch-size:20}") int batchSize,
            @Value("${right-hand.notification.delivery-max-attempts:5}") int maxAttempts,
            @Value("${right-hand.notification.retry-backoff-seconds:30}") long retryBackoffSeconds,
            @Value("${right-hand.notification.delivery-lease-seconds:60}") long leaseSeconds,
            @Value("${right-hand.notification.instance-id:}") String configuredInstanceId,
            @Value("${right-hand.notification.webhook-signing-secret:}") String webhookSigningSecret) {
        if (batchSize < 1) {
            throw new IllegalArgumentException(
                    "right-hand.notification.delivery-batch-size must be at least 1");
        }
        if (maxAttempts < 1) {
            throw new IllegalArgumentException(
                    "right-hand.notification.delivery-max-attempts must be at least 1");
        }
        if (retryBackoffSeconds < 0) {
            throw new IllegalArgumentException(
                    "right-hand.notification.retry-backoff-seconds must not be negative");
        }
        if (leaseSeconds < 1) {
            throw new IllegalArgumentException(
                    "right-hand.notification.delivery-lease-seconds must be positive: " + leaseSeconds);
        }
        this.deliveryRepository = deliveryRepository;
        this.webhookRepository = webhookRepository;
        this.notificationRepository = notificationRepository;
        this.urlPolicy = urlPolicy;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.transactions = new TransactionTemplate(transactionManager);
        this.transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.batchSize = batchSize;
        this.maxAttempts = maxAttempts;
        this.retryBackoffSeconds = retryBackoffSeconds;
        this.leaseSeconds = leaseSeconds;
        this.instanceId = resolveInstanceId(configuredInstanceId);
        this.webhookSigner = new NotificationWebhookSigner(webhookSigningSecret);
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    public String instanceId() {
        return instanceId;
    }

    public int processDue() {
        Instant now = clock.instant();
        List<Long> claimedDeliveryIds = claimDueDeliveries(now);
        int processed = 0;
        for (Long deliveryId : claimedDeliveryIds) {
            try {
                DeliveryOutcome outcome = processClaimedDelivery(deliveryId);
                if (outcome.processed()) {
                    processed += 1;
                }
                if (outcome.interrupted()) {
                    Thread.currentThread().interrupt();
                    break;
                }
            } catch (RuntimeException exception) {
                LOG.error("Notification delivery processing failed deliveryId={}", deliveryId, exception);
            }
        }
        return processed;
    }

    private List<Long> claimDueDeliveries(Instant now) {
        List<Long> candidates = deliveryRepository.findClaimableIds(
                NotificationDeliveryEntity.STATUS_PENDING, now, PageRequest.of(0, batchSize));
        if (candidates.isEmpty()) {
            return List.of();
        }
        List<Long> claimed = transactions.execute(status -> {
            List<Long> claimedIds = new ArrayList<>();
            Instant leasedUntil = now.plusSeconds(leaseSeconds);
            for (Long deliveryId : candidates) {
                NotificationDeliveryEntity delivery = deliveryRepository.findByIdForUpdate(deliveryId)
                        .orElse(null);
                if (delivery == null
                        || !NotificationDeliveryEntity.STATUS_PENDING.equals(delivery.getStatus())
                        || delivery.getNextAttemptAt().isAfter(now)
                        || !delivery.isLeaseAvailableAt(now)) {
                    continue;
                }
                delivery.claimLease(instanceId, leasedUntil, now);
                deliveryRepository.save(delivery);
                claimedIds.add(deliveryId);
            }
            return claimedIds;
        });
        if (claimed == null) {
            throw new IllegalStateException("Notification delivery claim returned no result");
        }
        return claimed;
    }

    private DeliveryOutcome processClaimedDelivery(long deliveryId) {
        DeliverySnapshot snapshot = loadClaimedDelivery(deliveryId);
        if (snapshot == null) {
            return DeliveryOutcome.skipped();
        }
        if (!snapshot.webhookEnabled()) {
            return completeTerminalFailure(deliveryId, "WEBHOOK_DISABLED");
        }
        URI uri;
        try {
            uri = urlPolicy.parseUrl(snapshot.webhookUrl());
            urlPolicy.requireAllowedHost(uri);
        } catch (ValidationException exception) {
            return completeTerminalFailure(deliveryId, exception.code());
        }
        byte[] payload;
        try {
            payload = objectMapper.writeValueAsBytes(new WebhookPayload(
                    snapshot.notificationId(),
                    snapshot.type(),
                    snapshot.title(),
                    snapshot.body(),
                    snapshot.resourceType(),
                    snapshot.resourceId(),
                    snapshot.createdAt()));
        } catch (JacksonException exception) {
            return completeTerminalFailure(deliveryId, "PAYLOAD_SERIALIZATION_FAILED");
        }
        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder(uri)
                .timeout(REQUEST_TIMEOUT)
                .header("Content-Type", CONTENT_TYPE_JSON)
                .POST(HttpRequest.BodyPublishers.ofByteArray(payload));
        webhookSigner.applyHeaders(requestBuilder, deliveryId, payload);
        HttpResponse<Void> response;
        try {
            response = httpClient.send(requestBuilder.build(), HttpResponse.BodyHandlers.discarding());
        } catch (InterruptedException exception) {
            DeliveryOutcome outcome = completeRetryableFailure(deliveryId, "INTERRUPTED");
            return new DeliveryOutcome(outcome.processed(), true);
        } catch (IOException exception) {
            return completeRetryableFailure(deliveryId, requestFailureCode(exception));
        }
        int statusCode = response.statusCode();
        if (statusCode >= 200 && statusCode < 300) {
            return completeSuccess(deliveryId);
        }
        return completeRetryableFailure(deliveryId, "HTTP_STATUS_" + statusCode);
    }

    private DeliverySnapshot loadClaimedDelivery(long deliveryId) {
        return transactions.execute(status -> {
            NotificationDeliveryEntity delivery = deliveryRepository.findById(deliveryId)
                    .orElseThrow(() -> new IllegalStateException(
                            "Notification delivery disappeared: " + deliveryId));
            if (!instanceId.equals(delivery.getLeaseOwner())
                    || !NotificationDeliveryEntity.STATUS_PENDING.equals(delivery.getStatus())) {
                return null;
            }
            NotificationWebhookEntity webhook = webhookRepository.findById(delivery.getWebhookId())
                    .orElseThrow(() -> new IllegalStateException(
                            "Notification webhook disappeared: " + delivery.getWebhookId()));
            NotificationEntity notification = notificationRepository.findById(delivery.getNotificationId())
                    .orElseThrow(() -> new IllegalStateException(
                            "Notification disappeared: " + delivery.getNotificationId()));
            return new DeliverySnapshot(
                    webhook.isEnabled(),
                    webhook.getUrl(),
                    notification.getId(),
                    notification.getType(),
                    notification.getTitle(),
                    notification.getBody(),
                    notification.getResourceType(),
                    notification.getResourceId(),
                    notification.getCreatedAt().toString());
        });
    }

    private DeliveryOutcome completeSuccess(long deliveryId) {
        return complete(deliveryId, DeliveryResult.succeeded());
    }

    private DeliveryOutcome completeTerminalFailure(long deliveryId, String errorCode) {
        return complete(deliveryId, DeliveryResult.terminalFailure(errorCode));
    }

    private DeliveryOutcome completeRetryableFailure(long deliveryId, String errorCode) {
        return complete(deliveryId, DeliveryResult.retryableFailure(errorCode));
    }

    private DeliveryOutcome complete(long deliveryId, DeliveryResult result) {
        Boolean applied = transactions.execute(status -> {
            NotificationDeliveryEntity delivery = deliveryRepository.findByIdForUpdate(deliveryId)
                    .orElse(null);
            if (delivery == null
                    || !instanceId.equals(delivery.getLeaseOwner())
                    || !NotificationDeliveryEntity.STATUS_PENDING.equals(delivery.getStatus())) {
                return false;
            }
            Instant now = clock.instant();
            if (result.success()) {
                delivery.markSucceeded(now);
            } else if (result.terminal()) {
                delivery.markFailed(result.errorCode(), now);
            } else {
                recordFailure(delivery, result.errorCode(), now);
            }
            deliveryRepository.save(delivery);
            return true;
        });
        return Boolean.TRUE.equals(applied) ? DeliveryOutcome.handled() : DeliveryOutcome.skipped();
    }

    private void recordFailure(NotificationDeliveryEntity delivery, String errorCode, Instant now) {
        int nextAttempt = delivery.getAttempts() + 1;
        if (nextAttempt >= maxAttempts) {
            delivery.markFailed(errorCode, now);
        } else {
            delivery.markRetryScheduled(
                    now.plusSeconds(retryBackoffSeconds * nextAttempt), errorCode, now);
        }
    }

    private static String resolveInstanceId(String configuredInstanceId) {
        if (configuredInstanceId != null && !configuredInstanceId.isBlank()) {
            String trimmed = configuredInstanceId.trim();
            if (trimmed.length() > MAX_INSTANCE_ID_LENGTH) {
                throw new IllegalArgumentException(
                        "right-hand.notification.instance-id must not exceed "
                                + MAX_INSTANCE_ID_LENGTH + " characters: " + trimmed.length());
            }
            return trimmed;
        }
        return UUID.randomUUID().toString();
    }

    private static String requestFailureCode(IOException exception) {
        if (exception instanceof HttpTimeoutException) {
            return "REQUEST_TIMEOUT";
        }
        return exception.getClass().getSimpleName();
    }

    private record WebhookPayload(
            long notificationId,
            String type,
            String title,
            String body,
            String resourceType,
            String resourceId,
            String createdAt) {
    }

    private record DeliverySnapshot(
            boolean webhookEnabled,
            String webhookUrl,
            long notificationId,
            String type,
            String title,
            String body,
            String resourceType,
            String resourceId,
            String createdAt) {
    }

    private record DeliveryResult(boolean success, boolean terminal, String errorCode) {
        static DeliveryResult succeeded() {
            return new DeliveryResult(true, false, null);
        }

        static DeliveryResult terminalFailure(String errorCode) {
            return new DeliveryResult(false, true, errorCode);
        }

        static DeliveryResult retryableFailure(String errorCode) {
            return new DeliveryResult(false, false, errorCode);
        }
    }

    private record DeliveryOutcome(boolean processed, boolean interrupted) {
        static DeliveryOutcome handled() {
            return new DeliveryOutcome(true, false);
        }

        static DeliveryOutcome skipped() {
            return new DeliveryOutcome(false, false);
        }
    }
}
