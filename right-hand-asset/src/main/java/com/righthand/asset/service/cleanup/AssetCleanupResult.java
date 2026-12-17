package com.righthand.asset.service.cleanup;

public record AssetCleanupResult(
        int cleanedAssets,
        int failedAssets,
        int deletedOrphanFiles) {
}
