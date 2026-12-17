package com.righthand.generation.service.task;

import com.righthand.billing.service.account.BillingService;
import com.righthand.communal.event.ImageGenerationFailedEvent;
import com.righthand.generation.entity.ImageGenerationTaskEntity;
import com.righthand.generation.repository.ImageGenerationTaskRepository;
import com.righthand.generation.service.event.GenerationEventService;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class ImageGenerationRecoveryService {
    public static final String TIMEOUT_ERROR_CODE = "GENERATION_TIMEOUT";
    private static final String TIMEOUT_ERROR_MESSAGE = "Image generation timed out before completion.";
    private static final Logger LOG = LoggerFactory.getLogger(ImageGenerationRecoveryService.class);
    private static final int MAX_BATCH_SIZE = 100;

    private final ImageGenerationTaskRepository taskRepository;
    private final BillingService billingService;
    private final GenerationEventService eventService;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;
    private final TransactionTemplate transactions;
    private final long timeoutSeconds;
    private final int batchSize;

    public ImageGenerationRecoveryService(
            ImageGenerationTaskRepository taskRepository,
            BillingService billingService,
            GenerationEventService eventService,
            ApplicationEventPublisher eventPublisher,
            Clock clock,
            PlatformTransactionManager transactionManager,
            @Value("${right-hand.generation.recovery-timeout-seconds:300}") long timeoutSeconds,
            @Value("${right-hand.generation.recovery-batch-size:50}") int batchSize) {
        if (timeoutSeconds < 1) {
            throw new IllegalArgumentException("recovery-timeout-seconds must be at least 1");
        }
        if (batchSize < 1 || batchSize > MAX_BATCH_SIZE) {
            throw new IllegalArgumentException("recovery-batch-size must be between 1 and " + MAX_BATCH_SIZE);
        }
        this.taskRepository = taskRepository;
        this.billingService = billingService;
        this.eventService = eventService;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
        this.transactions = new TransactionTemplate(transactionManager);
        this.timeoutSeconds = timeoutSeconds;
        this.batchSize = batchSize;
    }

    public int recoverStuckTasks() {
        Instant cutoff = clock.instant().minusSeconds(timeoutSeconds);
        List<Long> taskIds = taskRepository.findRecoverableTaskIds(cutoff, PageRequest.of(0, batchSize));
        int recovered = 0;
        for (Long taskId : taskIds) {
            try {
                if (recoverTask(taskId)) {
                    recovered += 1;
                }
            } catch (RuntimeException exception) {
                LOG.error("Image generation recovery failed taskId={}", taskId, exception);
            }
        }
        return recovered;
    }

    public boolean recoverTask(long taskId) {
        return Boolean.TRUE.equals(transactions.execute(status -> recoverLocked(taskId)));
    }

    private boolean recoverLocked(long taskId) {
        ImageGenerationTaskEntity task = taskRepository.findByIdForUpdate(taskId)
                .orElseThrow(() -> new IllegalStateException("Image generation task disappeared: " + taskId));
        Instant now = clock.instant();
        boolean timedOut = "PROCESSING".equals(task.getStatus())
                && task.getUpdatedAt().isBefore(now.minusSeconds(timeoutSeconds));
        boolean failedWithFrozenHold = "FAILED".equals(task.getStatus())
                && "FROZEN".equals(task.getBillingStatus());
        if (!timedOut && !failedWithFrozenHold) {
            return false;
        }
        if (timedOut) {
            task.markFailed(TIMEOUT_ERROR_CODE, TIMEOUT_ERROR_MESSAGE, now);
        }
        if ("FROZEN".equals(task.getBillingStatus())) {
            if (task.getFrozenAmount().signum() > 0) {
                billingService.refund(
                        task.getOwnerUserId(),
                        task.getId(),
                        task.getBillingTraceId(),
                        task.getFrozenAmount());
            }
            task.markRefunded(now);
        }
        taskRepository.save(task);
        if (timedOut) {
            eventService.append(task.getId(), "FAILED", now);
            eventPublisher.publishEvent(new ImageGenerationFailedEvent(
                    task.getId(),
                    task.getOwnerUserId(),
                    TIMEOUT_ERROR_CODE,
                    TIMEOUT_ERROR_MESSAGE,
                    now));
        }
        return true;
    }
}
