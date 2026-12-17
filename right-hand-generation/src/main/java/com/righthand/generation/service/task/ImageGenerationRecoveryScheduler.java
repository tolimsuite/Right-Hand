package com.righthand.generation.service.task;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "right-hand.generation", name = "scheduling-enabled", havingValue = "true", matchIfMissing = true)
public class ImageGenerationRecoveryScheduler {
    private static final Logger LOG = LoggerFactory.getLogger(ImageGenerationRecoveryScheduler.class);

    private final ImageGenerationRecoveryService recoveryService;

    public ImageGenerationRecoveryScheduler(ImageGenerationRecoveryService recoveryService) {
        this.recoveryService = recoveryService;
    }

    @Scheduled(
            fixedDelayString = "${right-hand.generation.recovery-delay-ms:30000}",
            initialDelayString = "${right-hand.generation.recovery-delay-ms:30000}")
    public void recoverStuckTasks() {
        int recovered = recoveryService.recoverStuckTasks();
        if (recovered > 0) {
            LOG.info("Recovered stuck image generation tasks count={}", recovered);
        }
    }
}
