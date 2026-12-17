package com.righthand.asset.service.storage;

public record StoredAsset(
        String storageKey,
        String contentType,
        long sizeBytes,
        String sha256) {
}
