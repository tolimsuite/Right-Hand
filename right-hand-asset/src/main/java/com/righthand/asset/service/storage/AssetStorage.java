package com.righthand.asset.service.storage;

import java.util.List;
import java.util.Optional;

public interface AssetStorage {
    AssetStorageProvider provider();

    boolean isConfigured();

    StoredAsset store(byte[] content, String contentType);

    Optional<byte[]> load(String storageKey);

    void delete(String storageKey);

    List<StoredAssetFile> listStoredFiles();
}
