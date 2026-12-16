package com.righthand.asset.service;

public record StoredAsset(
        String storageKey,
        String contentType,
        long sizeBytes,
        String sha256) {
}
