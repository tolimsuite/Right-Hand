package cn.tolim.righthand.portal.maintenance;

import cn.tolim.righthand.canvas.transfer.ChunkedUploadService;
import cn.tolim.righthand.infra.asset.AssetGcFailure;
import cn.tolim.righthand.infra.asset.AssetGcResult;
import cn.tolim.righthand.infra.asset.AssetGcService;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MaintenanceJobsTest {

    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");
    private static final Duration RETENTION = Duration.ofHours(24);

    private final AssetGcService assetGcService = mock(AssetGcService.class);
    private final ChunkedUploadService chunkedUploadService = mock(ChunkedUploadService.class);
    private final MaintenanceJobs jobs = new MaintenanceJobs(assetGcService, chunkedUploadService,
            Clock.fixed(NOW, ZoneOffset.UTC), RETENTION, 200);

    @Test
    void purgesDeletedAssetsWithTheConfiguredRetentionAndBatchSize() {
        when(assetGcService.purge(RETENTION, 200)).thenReturn(new AssetGcResult(3, List.of()));

        assertEquals(3, jobs.purgeDeletedAssets());
        verify(assetGcService).purge(RETENTION, 200);
    }

    @Test
    void reportsFailedAssetPurgesWithoutFailingTheSweep() {
        when(assetGcService.purge(RETENTION, 200)).thenReturn(new AssetGcResult(1,
                List.of(new AssetGcFailure("asset-1", "storage offline"))));

        assertEquals(1, jobs.purgeDeletedAssets());
    }

    @Test
    void cleansUpExpiredUploadSessionsAtTheCurrentInstant() {
        when(chunkedUploadService.cleanupExpired(NOW)).thenReturn(2);

        assertEquals(2, jobs.cleanupUploadSessions());
        verify(chunkedUploadService).cleanupExpired(NOW);
    }
}
