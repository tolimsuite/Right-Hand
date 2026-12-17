package com.righthand.generation.service.task;

import com.righthand.asset.service.asset.AssetService;
import com.righthand.asset.service.asset.AssetView;
import com.righthand.billing.service.account.BillingService;
import com.righthand.communal.event.ImageGenerationCompletedEvent;
import com.righthand.communal.event.ImageGenerationFailedEvent;
import com.righthand.generation.entity.ImageGenerationTaskEntity;
import com.righthand.generation.repository.ImageGenerationTaskRepository;
import com.righthand.generation.service.event.GenerationEventService;
import com.righthand.model.service.model.ImageModelSpec;
import com.righthand.model.service.model.ModelCatalogService;
import com.righthand.provider.core.image.ImageProviderClient;
import com.righthand.provider.core.image.ImageProviderException;
import com.righthand.provider.core.image.ImageProviderRequest;
import com.righthand.provider.core.image.ImageProviderResult;
import com.righthand.support.error.DomainException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.env.Environment;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

@Service
public class ImageGenerationDispatcher {
    private static final Logger LOG = LoggerFactory.getLogger(ImageGenerationDispatcher.class);
    private static final int MAX_BATCH_SIZE = 100;

    private final ImageGenerationTaskRepository taskRepository;
    private final ModelCatalogService modelCatalogService;
    private final BillingService billingService;
    private final AssetService assetService;
    private final GenerationEventService eventService;
    private final ApplicationEventPublisher eventPublisher;
    private final List<ImageProviderClient> providerClients;
    private final Environment environment;
    private final Clock clock;
    private final TransactionTemplate transactions;
    private final int maxAttempts;
    private final long retryBackoffSeconds;

    public ImageGenerationDispatcher(
            ImageGenerationTaskRepository taskRepository,
            ModelCatalogService modelCatalogService,
            BillingService billingService,
            AssetService assetService,
            GenerationEventService eventService,
            ApplicationEventPublisher eventPublisher,
            List<ImageProviderClient> providerClients,
            Environment environment,
            Clock clock,
            PlatformTransactionManager transactionManager,
            @Value("${right-hand.generation.max-attempts:3}") int maxAttempts,
            @Value("${right-hand.generation.retry-backoff-seconds:30}") long retryBackoffSeconds) {
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("max-attempts must be at least 1");
        }
        if (retryBackoffSeconds < 0) {
            throw new IllegalArgumentException("retry-backoff-seconds must not be negative");
        }
        this.taskRepository = taskRepository;
        this.modelCatalogService = modelCatalogService;
        this.billingService = billingService;
        this.assetService = assetService;
        this.eventService = eventService;
        this.eventPublisher = eventPublisher;
        this.providerClients = providerClients;
        this.environment = environment;
        this.clock = clock;
        this.transactions = new TransactionTemplate(transactionManager);
        this.maxAttempts = maxAttempts;
        this.retryBackoffSeconds = retryBackoffSeconds;
    }

    public int dispatchPending(int limit) {
        if (limit < 1 || limit > MAX_BATCH_SIZE) {
            throw new IllegalArgumentException("limit must be between 1 and 100");
        }
        Instant now = clock.instant();
        List<Long> taskIds = taskRepository
                .findByStatusAndNextAttemptAtLessThanEqualOrderByIdAsc("PENDING", now, PageRequest.of(0, limit))
                .stream()
                .map(ImageGenerationTaskEntity::getId)
                .toList();
        int handled = 0;
        for (Long taskId : taskIds) {
            try {
                if (dispatchTask(taskId)) {
                    handled += 1;
                }
            } catch (RuntimeException exception) {
                LOG.error("Image generation dispatch failed taskId={}", taskId, exception);
            }
        }
        return handled;
    }

    public boolean dispatchTask(long taskId) {
        ClaimedTask claim = transactions.execute(status -> claim(taskId));
        if (claim == null) {
            return false;
        }
        try {
            ImageModelSpec model = modelCatalogService.requireImageModel(claim.modelCode());
            ImageProviderClient client = providerClients.stream()
                    .filter(candidate -> candidate.protocol().equals(model.protocol()))
                    .findFirst()
                    .orElseThrow(() -> new ImageProviderException(
                            "PROVIDER_NOT_FOUND",
                            "No image provider adapter supports this protocol."));
            String apiKey = resolveApiKey(model.apiKeyEnv());
            ImageProviderResult result = client.generate(new ImageProviderRequest(
                    model.providerCode(),
                    model.baseUrl(),
                    apiKey,
                    model.modelCode(),
                    claim.prompt(),
                    claim.size(),
                    java.util.List.of(),
                    "generate",
                    java.util.Map.of(),
                    model.protocolDefinitionJson()));
            if (result == null || !StringUtils.hasText(result.imageUrl())) {
                throw new ImageProviderException("PROVIDER_EMPTY_RESULT", "Image provider returned no image.");
            }
            transactions.executeWithoutResult(status -> completeSuccess(claim, result.imageUrl()));
        } catch (RuntimeException exception) {
            String errorCode = errorCode(exception);
            String errorMessage = safeErrorMessage(exception);
            boolean retryable = isRetryable(exception);
            boolean retryScheduled = Boolean.TRUE.equals(
                    transactions.execute(status -> completeFailure(taskId, errorCode, errorMessage, retryable)));
            if (retryScheduled) {
                LOG.warn(
                        "Image generation retry scheduled taskId={} attemptCount={} errorCode={}",
                        taskId,
                        claim.attemptCount(),
                        errorCode);
            } else if (exception instanceof ImageProviderException) {
                LOG.error(
                        "Image generation task failed taskId={} errorCode={} errorType={}",
                        taskId,
                        errorCode,
                        exception.getClass().getSimpleName());
            } else {
                LOG.error("Image generation task failed taskId={} errorCode={}", taskId, errorCode, exception);
            }
        }
        return true;
    }

    private ClaimedTask claim(long taskId) {
        ImageGenerationTaskEntity task = taskRepository.findByIdForUpdate(taskId)
                .orElseThrow(() -> new IllegalStateException("Image generation task disappeared: " + taskId));
        if (!"PENDING".equals(task.getStatus())) {
            return null;
        }
        Instant now = clock.instant();
        task.markProcessing(now);
        taskRepository.save(task);
        eventService.append(taskId, "PROCESSING", now);
        return new ClaimedTask(
                taskId,
                task.getModelCode(),
                task.getPrompt(),
                task.getSize(),
                task.getAttemptCount());
    }

    private void completeSuccess(ClaimedTask claim, String imageUrl) {
        ImageGenerationTaskEntity task = taskRepository.findByIdForUpdate(claim.taskId())
                .orElseThrow(() -> new IllegalStateException("Image generation task disappeared: " + claim.taskId()));
        if (!"PROCESSING".equals(task.getStatus())) {
            return;
        }
        Instant now = clock.instant();
        AssetView asset = assetService.registerImageAsset(task.getOwnerUserId(), imageUrl, task.getId());
        BigDecimal actualCost = task.getUnitCost();
        if (task.getFrozenAmount().signum() > 0) {
            billingService.settle(
                    task.getOwnerUserId(),
                    task.getId(),
                    task.getBillingTraceId(),
                    task.getFrozenAmount(),
                    actualCost);
        }
        task.markSucceeded(asset.id(), actualCost, now);
        taskRepository.save(task);
        eventService.append(task.getId(), "SUCCEEDED", now);
        eventPublisher.publishEvent(new ImageGenerationCompletedEvent(
                task.getId(),
                task.getOwnerUserId(),
                task.getWorkspaceId(),
                task.getNodeId(),
                asset.id(),
                imageUrl));
    }

    private boolean completeFailure(long taskId, String errorCode, String errorMessage, boolean retryable) {
        ImageGenerationTaskEntity task = taskRepository.findByIdForUpdate(taskId)
                .orElseThrow(() -> new IllegalStateException("Image generation task disappeared: " + taskId));
        if (!"PROCESSING".equals(task.getStatus())) {
            return false;
        }
        Instant now = clock.instant();
        if (retryable && task.getAttemptCount() < maxAttempts) {
            task.markRetryScheduled(now.plusSeconds(retryBackoffSeconds), now);
            taskRepository.save(task);
            eventService.append(task.getId(), "RETRY_SCHEDULED", now);
            return true;
        }
        if ("FROZEN".equals(task.getBillingStatus()) && task.getFrozenAmount().signum() > 0) {
            billingService.refund(
                    task.getOwnerUserId(),
                    task.getId(),
                    task.getBillingTraceId(),
                    task.getFrozenAmount());
        }
        task.markRefunded(now);
        task.markFailed(errorCode, errorMessage, now);
        taskRepository.save(task);
        eventService.append(task.getId(), "FAILED", now);
        eventPublisher.publishEvent(new ImageGenerationFailedEvent(
                task.getId(),
                task.getOwnerUserId(),
                errorCode,
                errorMessage,
                now));
        return false;
    }

    private String resolveApiKey(String envName) {
        if (!StringUtils.hasText(envName)) {
            return null;
        }
        return environment.getProperty(envName.trim());
    }

    private static String errorCode(RuntimeException exception) {
        if (exception instanceof ImageProviderException providerException) {
            return providerException.code();
        }
        if (exception instanceof DomainException domainException) {
            return domainException.code();
        }
        return "GENERATION_FAILED";
    }

    private static boolean isRetryable(RuntimeException exception) {
        return exception instanceof ImageProviderException providerException && providerException.retryable();
    }

    private static String safeErrorMessage(RuntimeException exception) {
        if (exception instanceof DomainException || exception instanceof ImageProviderException) {
            String message = exception.getMessage();
            if (StringUtils.hasText(message)) {
                return message.length() > 500 ? message.substring(0, 500) : message;
            }
        }
        return "Image generation failed.";
    }

    private record ClaimedTask(
            long taskId,
            String modelCode,
            String prompt,
            String size,
            int attemptCount) {
    }
}
