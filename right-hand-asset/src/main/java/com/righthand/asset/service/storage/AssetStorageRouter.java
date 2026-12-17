package com.righthand.asset.service.storage;

import com.righthand.asset.configuration.AssetProperties;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class AssetStorageRouter {
    private final Map<AssetStorageProvider, AssetStorage> storages;
    private final AssetStorageProvider configuredProvider;

    public AssetStorageRouter(List<AssetStorage> storages, AssetProperties properties) {
        Map<AssetStorageProvider, AssetStorage> registered = new EnumMap<>(AssetStorageProvider.class);
        for (AssetStorage storage : storages) {
            AssetStorage previous = registered.put(storage.provider(), storage);
            if (previous != null) {
                throw new IllegalStateException(
                        "Duplicate asset storage for provider: " + storage.provider());
            }
        }
        this.configuredProvider = properties.getStorageProvider();
        AssetStorage writeStorage = registered.get(configuredProvider);
        if (writeStorage == null) {
            throw new IllegalStateException("Asset storage provider is not available: " + configuredProvider);
        }
        if (!writeStorage.isConfigured()) {
            throw new IllegalStateException(
                    "Asset storage provider " + configuredProvider
                            + " requires configuration under right-hand.asset.remote.");
        }
        this.storages = Collections.unmodifiableMap(registered);
    }

    public AssetStorageProvider configuredProvider() {
        return configuredProvider;
    }

    public StoredAsset store(byte[] content, String contentType) {
        return requireConfigured(configuredProvider).store(content, contentType);
    }

    public Optional<byte[]> load(AssetStorageProvider provider, String storageKey) {
        return requireConfigured(provider).load(storageKey);
    }

    public void delete(AssetStorageProvider provider, String storageKey) {
        requireConfigured(provider).delete(storageKey);
    }

    public List<StoredAssetFile> listStoredFiles(AssetStorageProvider provider) {
        return requireConfigured(provider).listStoredFiles();
    }

    public List<AssetStorageProvider> listableProviders() {
        return storages.entrySet().stream()
                .filter(entry -> entry.getValue().isConfigured())
                .map(Map.Entry::getKey)
                .toList();
    }

    private AssetStorage requireConfigured(AssetStorageProvider provider) {
        AssetStorage storage = storages.get(provider);
        if (storage == null) {
            throw new IllegalStateException("No asset storage registered for provider: " + provider);
        }
        if (!storage.isConfigured()) {
            throw new IllegalStateException("Asset storage provider is not configured: " + provider);
        }
        return storage;
    }
}
