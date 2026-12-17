package com.righthand.asset.service.storage;

import java.time.Instant;

public record StoredAssetFile(
        String storageKey,
        Instant lastModified) {
}
