package com.righthand.asset.infrastructure.storage;

import com.righthand.asset.service.AssetContentException;
import java.util.UUID;
import java.util.regex.Pattern;

final class AssetStorageKey {
    private static final Pattern PATTERN =
            Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    private AssetStorageKey() {
    }

    static String generate() {
        return UUID.randomUUID().toString();
    }

    static String requireValid(String storageKey) {
        if (!isValid(storageKey)) {
            throw new AssetContentException("ASSET_STORAGE_KEY_INVALID", "Asset storage key is invalid.");
        }
        return storageKey;
    }

    static boolean isValid(String storageKey) {
        return storageKey != null && PATTERN.matcher(storageKey).matches();
    }
}
