package com.righthand.asset.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.righthand.asset.infrastructure.persistence.AssetCleanupCursorRepository;
import com.righthand.asset.infrastructure.persistence.AssetRepository;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

class AssetCleanupValidationTest {
    @Test
    void cleanupServiceRejectsNonPositiveBatchSize() {
        assertThatThrownBy(() -> cleanupService(0, 60, 60))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cleanup-batch-size");
    }

    @Test
    void cleanupServiceRejectsNegativeOrphanGraceSeconds() {
        assertThatThrownBy(() -> cleanupService(100, -1, 60))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("orphan-grace-seconds");
    }

    @Test
    void cleanupServiceRejectsNegativeRestoreGraceSeconds() {
        assertThatThrownBy(() -> cleanupService(100, 60, -1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("restore-grace-seconds");
    }

    @Test
    void schedulerRejectsNonPositiveDelay() {
        AssetCleanupService cleanupService = cleanupService(100, 60, 60);

        assertThatThrownBy(() -> new AssetCleanupScheduler(cleanupService, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cleanup-delay-ms");
    }

    private static AssetCleanupService cleanupService(int batchSize, long orphanGraceSeconds, long restoreGraceSeconds) {
        return new AssetCleanupService(
                mock(AssetRepository.class),
                mock(AssetCleanupCursorRepository.class),
                mock(AssetStorageRouter.class),
                mock(PlatformTransactionManager.class),
                Clock.systemUTC(),
                batchSize,
                orphanGraceSeconds,
                restoreGraceSeconds);
    }
}
