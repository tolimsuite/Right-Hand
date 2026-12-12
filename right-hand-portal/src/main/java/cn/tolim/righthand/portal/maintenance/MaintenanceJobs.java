package cn.tolim.righthand.portal.maintenance;

import cn.tolim.righthand.canvas.transfer.ChunkedUploadService;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.infra.asset.AssetGcResult;
import cn.tolim.righthand.infra.asset.AssetGcService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.Clock;
import java.time.Duration;

public final class MaintenanceJobs {

    private static final Logger log = LoggerFactory.getLogger(MaintenanceJobs.class);

    private final AssetGcService assetGcService;
    private final ChunkedUploadService chunkedUploadService;
    private final Clock clock;
    private final Duration assetGcRetention;
    private final int assetGcBatchSize;

    public MaintenanceJobs(AssetGcService assetGcService, ChunkedUploadService chunkedUploadService, Clock clock,
                           Duration assetGcRetention, int assetGcBatchSize) {
        this.assetGcService = Validate.notNull(assetGcService, "assetGcService");
        this.chunkedUploadService = Validate.notNull(chunkedUploadService, "chunkedUploadService");
        this.clock = Validate.notNull(clock, "clock");
        this.assetGcRetention = Validate.notNull(assetGcRetention, "assetGcRetention");
        this.assetGcBatchSize = assetGcBatchSize;
    }

    @Scheduled(fixedDelayString = "${right-hand.maintenance.asset-gc-interval:1h}",
            initialDelayString = "${right-hand.maintenance.initial-delay:5m}")
    public int purgeDeletedAssets() {
        AssetGcResult result = assetGcService.purge(assetGcRetention, assetGcBatchSize);
        if (result.complete()) {
            if (result.purged() > 0) {
                log.info("asset garbage collection purged={}", result.purged());
            }
        } else {
            log.warn("asset garbage collection kept rows purged={} failures={}", result.purged(),
                    result.failures().size());
        }
        return result.purged();
    }

    @Scheduled(fixedDelayString = "${right-hand.maintenance.upload-cleanup-interval:15m}",
            initialDelayString = "${right-hand.maintenance.initial-delay:5m}")
    public int cleanupUploadSessions() {
        int removed = chunkedUploadService.cleanupExpired(clock.instant());
        if (removed > 0) {
            log.info("upload session cleanup removed={}", removed);
        }
        return removed;
    }
}
