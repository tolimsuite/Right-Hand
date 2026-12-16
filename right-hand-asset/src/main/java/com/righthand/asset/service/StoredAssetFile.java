package com.righthand.asset.service;

import java.time.Instant;

public record StoredAssetFile(
        String storageKey,
        Instant lastModified) {
}
