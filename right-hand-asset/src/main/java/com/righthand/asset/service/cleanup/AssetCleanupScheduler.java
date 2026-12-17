package com.righthand.asset.service.cleanup;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        prefix = "right-hand.asset", name = "cleanup-enabled", havingValue = "true", matchIfMissing = true)
public class AssetCleanupScheduler {
    private static final Logger LOG = LoggerFactory.getLogger(AssetCleanupScheduler.class);

    private final AssetCleanupService cleanupService;

    public AssetCleanupScheduler(
            AssetCleanupService cleanupService,
            @Value("${right-hand.asset.cleanup-delay-ms:60000}") long delayMs) {
        if (delayMs <= 0) {
            throw new IllegalArgumentException("right-hand.asset.cleanup-delay-ms must be positive");
        }
        this.cleanupService = cleanupService;
    }

    @Scheduled(
            fixedDelayString = "${right-hand.asset.cleanup-delay-ms:60000}",
            initialDelayString = "${right-hand.asset.cleanup-delay-ms:60000}")
    public void cleanupAssets() {
        AssetCleanupResult result = cleanupService.cleanup();
        if (result.cleanedAssets() > 0 || result.failedAssets() > 0 || result.deletedOrphanFiles() > 0) {
            LOG.info(
                    "Asset cleanup completed cleanedAssets={} failedAssets={} deletedOrphanFiles={}",
                    result.cleanedAssets(),
                    result.failedAssets(),
                    result.deletedOrphanFiles());
        }
    }
}
