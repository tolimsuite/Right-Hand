package cn.tolim.righthand.infra.asset;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.asset.ObjectStorage;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public final class AssetGcService {

    private static final int MAX_GC_BATCH = 1000;

    private final AssetRepository assetRepository;
    private final ObjectStorage objectStorage;
    private final Clock clock;

    public AssetGcService(AssetRepository assetRepository, ObjectStorage objectStorage, Clock clock) {
        this.assetRepository = Validate.notNull(assetRepository, "assetRepository");
        this.objectStorage = Validate.notNull(objectStorage, "objectStorage");
        this.clock = Validate.notNull(clock, "clock");
    }

    public AssetGcResult purge(Duration retention, int batchSize) {
        Validate.notNull(retention, "retention");
        Validate.isTrue(!retention.isNegative(), CommunalErrorCode.INVALID_ARGUMENT, "retention");
        return purgeBefore(clock.instant().minus(retention), batchSize);
    }

    public AssetGcResult purgeBefore(Instant cutoff, int batchSize) {
        Validate.notNull(cutoff, "cutoff");
        Validate.range(batchSize, "batchSize", 1, MAX_GC_BATCH);
        List<AssetGcFailure> failures = new ArrayList<>();
        int purged = 0;
        for (MediaAsset asset : assetRepository.findDeletedBefore(cutoff, batchSize)) {
            if (deleteObject(asset, failures) && purgeRow(asset, failures)) {
                purged++;
            }
        }
        return new AssetGcResult(purged, failures);
    }

    private boolean deleteObject(MediaAsset asset, List<AssetGcFailure> failures) {
        try {
            objectStorage.delete(asset.uri());
            return true;
        } catch (RuntimeException exception) {
            // A single unreadable object must not stop the sweep; its row stays for the next run.
            failures.add(AssetGcFailure.of(asset.assetId(), exception));
            return false;
        }
    }

    private boolean purgeRow(MediaAsset asset, List<AssetGcFailure> failures) {
        try {
            assetRepository.purge(asset.assetId());
            return true;
        } catch (RuntimeException exception) {
            failures.add(AssetGcFailure.of(asset.assetId(), exception));
            return false;
        }
    }
}
