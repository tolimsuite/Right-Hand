package com.righthand.asset.service.cleanup;

import com.righthand.asset.entity.asset.AssetEntity;
import com.righthand.asset.entity.cleanup.AssetCleanupCursorEntity;
import com.righthand.asset.repository.asset.AssetRepository;
import com.righthand.asset.repository.cleanup.AssetCleanupCursorRepository;
import com.righthand.asset.service.asset.AssetContentException;
import com.righthand.asset.service.storage.AssetStorageProvider;
import com.righthand.asset.service.storage.AssetStorageRouter;
import com.righthand.asset.service.storage.StoredAssetFile;
import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class AssetCleanupService {
    private static final Logger LOG = LoggerFactory.getLogger(AssetCleanupService.class);
    private static final String DELETED_CONTENT_CURSOR = "deleted_content";

    private final AssetRepository assetRepository;
    private final AssetCleanupCursorRepository cursorRepository;
    private final AssetStorageRouter assetStorageRouter;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;
    private final int batchSize;
    private final long orphanGraceSeconds;
    private final long restoreGraceSeconds;

    public AssetCleanupService(
            AssetRepository assetRepository,
            AssetCleanupCursorRepository cursorRepository,
            AssetStorageRouter assetStorageRouter,
            PlatformTransactionManager transactionManager,
            Clock clock,
            @Value("${right-hand.asset.cleanup-batch-size:100}") int batchSize,
            @Value("${right-hand.asset.orphan-grace-seconds:86400}") long orphanGraceSeconds,
            @Value("${right-hand.asset.restore-grace-seconds:86400}") long restoreGraceSeconds) {
        if (batchSize < 1) {
            throw new IllegalArgumentException("right-hand.asset.cleanup-batch-size must be positive");
        }
        if (orphanGraceSeconds < 0) {
            throw new IllegalArgumentException("right-hand.asset.orphan-grace-seconds must not be negative");
        }
        if (restoreGraceSeconds < 0) {
            throw new IllegalArgumentException("right-hand.asset.restore-grace-seconds must not be negative");
        }
        this.assetRepository = assetRepository;
        this.cursorRepository = cursorRepository;
        this.assetStorageRouter = assetStorageRouter;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
        this.batchSize = batchSize;
        this.orphanGraceSeconds = orphanGraceSeconds;
        this.restoreGraceSeconds = restoreGraceSeconds;
    }

    public AssetCleanupResult cleanup() {
        DeletedAssetCleanupResult deletedAssetResult = cleanupDeletedAssets();
        int deletedOrphanFiles = collectOrphanFiles();
        return new AssetCleanupResult(
                deletedAssetResult.cleanedAssets(), deletedAssetResult.failedAssets(), deletedOrphanFiles);
    }

    public int collectOrphanFiles() {
        Instant cutoff = clock.instant().minusSeconds(orphanGraceSeconds);
        Set<String> referencedStorageKeys = new HashSet<>(assetRepository.findAllStorageKeys());
        int deleted = 0;
        for (AssetStorageProvider provider : assetStorageRouter.listableProviders()) {
            for (StoredAssetFile file : assetStorageRouter.listStoredFiles(provider)) {
                if (referencedStorageKeys.contains(file.storageKey())) {
                    continue;
                }
                if (!file.lastModified().isBefore(cutoff)) {
                    continue;
                }
                try {
                    assetStorageRouter.delete(provider, file.storageKey());
                    deleted++;
                } catch (AssetContentException exception) {
                    LOG.error(
                            "Orphan asset content cleanup failed storageProvider={} storageKey={}",
                            provider,
                            file.storageKey(),
                            exception);
                }
            }
        }
        return deleted;
    }

    private DeletedAssetCleanupResult cleanupDeletedAssets() {
        Instant cutoff = clock.instant().minusSeconds(restoreGraceSeconds);
        List<Long> assetIds = claimDeletedContentBatch(cutoff);
        int cleaned = 0;
        int failed = 0;
        for (long assetId : assetIds) {
            try {
                if (Boolean.TRUE.equals(
                        transactionTemplate.execute(status -> purgeDeletedAssetContent(assetId, cutoff)))) {
                    cleaned++;
                }
            } catch (AssetContentException exception) {
                failed++;
                LOG.error("Deleted asset content cleanup failed assetId={}", assetId, exception);
            }
        }
        return new DeletedAssetCleanupResult(cleaned, failed);
    }

    private List<Long> claimDeletedContentBatch(Instant cutoff) {
        try {
            return transactionTemplate.execute(status -> advanceCursorAndSelectBatch(cutoff));
        } catch (DataIntegrityViolationException exception) {
            if (!cursorRepository.existsById(DELETED_CONTENT_CURSOR)) {
                throw exception;
            }
            return transactionTemplate.execute(status -> advanceCursorAndSelectBatch(cutoff));
        }
    }

    private List<Long> advanceCursorAndSelectBatch(Instant cutoff) {
        AssetCleanupCursorEntity cursor = cursorRepository.findByCursorNameForUpdate(DELETED_CONTENT_CURSOR)
                .orElseGet(() -> cursorRepository.saveAndFlush(
                        new AssetCleanupCursorEntity(DELETED_CONTENT_CURSOR, clock.instant())));
        List<Long> assetIds = assetRepository.findDeletedAssetIdsForPurge(
                cursor.getNextId(), cutoff, PageRequest.of(0, batchSize));
        long nextId = assetIds.size() < batchSize ? 0 : assetIds.get(assetIds.size() - 1);
        cursor.moveTo(nextId, clock.instant());
        cursorRepository.save(cursor);
        return assetIds;
    }

    private boolean purgeDeletedAssetContent(long assetId, Instant cutoff) {
        AssetEntity asset = assetRepository.findByIdForUpdate(assetId).orElse(null);
        if (asset == null
                || !asset.isDeleted()
                || asset.isContentPurged()
                || !asset.getDeletedAt().isBefore(cutoff)) {
            return false;
        }
        String storageKey = asset.getStorageKey();
        if (storageKey != null) {
            assetStorageRouter.delete(asset.getStorageProvider(), storageKey);
        }
        asset.markContentPurged(clock.instant());
        assetRepository.save(asset);
        return true;
    }

    private record DeletedAssetCleanupResult(int cleanedAssets, int failedAssets) {
    }
}
