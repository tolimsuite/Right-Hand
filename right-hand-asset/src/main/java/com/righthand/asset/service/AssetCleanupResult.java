package com.righthand.asset.service;

public record AssetCleanupResult(
        int cleanedAssets,
        int failedAssets,
        int deletedOrphanFiles) {
}
