package com.righthand.assistant.service.run;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        prefix = "right-hand.assistant", name = "recovery-enabled", havingValue = "true", matchIfMissing = true)
public class AssistantRunRecoveryScheduler {
    private static final Logger LOG = LoggerFactory.getLogger(AssistantRunRecoveryScheduler.class);

    private final AssistantRunRecoveryService recoveryService;

    public AssistantRunRecoveryScheduler(
            AssistantRunRecoveryService recoveryService,
            @Value("${right-hand.assistant.recovery-delay-ms:30000}") long delayMs) {
        if (delayMs < 0) {
            throw new IllegalArgumentException("recovery-delay-ms must not be negative");
        }
        this.recoveryService = recoveryService;
    }

    @Scheduled(
            fixedDelayString = "${right-hand.assistant.recovery-delay-ms:30000}",
            initialDelayString = "${right-hand.assistant.recovery-delay-ms:30000}")
    public void recoverStuckRuns() {
        int recovered = recoveryService.recoverStuckRuns();
        if (recovered > 0) {
            LOG.info("Recovered stuck assistant runs count={}", recovered);
        }
    }
}
