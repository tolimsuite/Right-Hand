package com.righthand.asset.storage;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.righthand.asset.configuration.AssetProperties;
import com.righthand.asset.service.asset.AssetContentException;
import com.righthand.asset.service.storage.StoredAsset;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalAssetStorageTest {
    @TempDir
    Path storageRoot;

    @Test
    void deleteRemovesStoredContent() {
        LocalAssetStorage storage = storage();
        StoredAsset stored = storage.store("asset-content".getBytes(UTF_8), "image/png");

        storage.delete(stored.storageKey());

        assertThat(storage.load(stored.storageKey())).isEmpty();
        assertThat(Files.exists(storageRoot.resolve(stored.storageKey()))).isFalse();
    }

    @Test
    void deleteIgnoresMissingContent() {
        LocalAssetStorage storage = storage();

        assertThatCode(() -> storage.delete(UUID.randomUUID().toString())).doesNotThrowAnyException();
    }

    @Test
    void deleteRejectsInvalidStorageKey() {
        LocalAssetStorage storage = storage();

        assertThatThrownBy(() -> storage.delete("../escape"))
                .isInstanceOfSatisfying(AssetContentException.class, exception ->
                        assertThat(exception.code()).isEqualTo("ASSET_STORAGE_KEY_INVALID"));
    }

    private LocalAssetStorage storage() {
        AssetProperties properties = new AssetProperties();
        properties.setStorageRoot(storageRoot.toString());
        return new LocalAssetStorage(properties);
    }
}
