package com.righthand.sandbox.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        prefix = "right-hand.sandbox", name = "cleanup-enabled", havingValue = "true", matchIfMissing = true)
public class SandboxCleanupScheduler {
    private static final Logger LOG = LoggerFactory.getLogger(SandboxCleanupScheduler.class);

    private final SandboxService sandboxService;

    public SandboxCleanupScheduler(SandboxService sandboxService) {
        this.sandboxService = sandboxService;
    }

    @Scheduled(
            fixedDelayString = "${right-hand.sandbox.cleanup-delay-ms:60000}",
            initialDelayString = "${right-hand.sandbox.cleanup-delay-ms:60000}")
    public void cleanupExpiredSessions() {
        SandboxCleanupResult result = sandboxService.cleanupExpiredSessions();
        if (result.cleanedSessions() > 0 || result.failedSessions() > 0) {
            LOG.info(
                    "Sandbox cleanup completed cleanedSessions={} failedSessions={}",
                    result.cleanedSessions(),
                    result.failedSessions());
        }
    }
}
