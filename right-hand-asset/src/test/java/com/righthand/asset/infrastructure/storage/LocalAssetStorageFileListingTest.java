package com.righthand.asset.infrastructure.storage;

import static org.assertj.core.api.Assertions.assertThat;

import com.righthand.asset.config.AssetProperties;
import com.righthand.asset.service.StoredAssetFile;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalAssetStorageFileListingTest {
    @TempDir
    Path tempDir;

    @Test
    void listsOnlyRegularUuidNamedFilesWithLastModified() throws IOException {
        Path storageRoot = Files.createDirectory(tempDir.resolve("assets"));
        String storageKey = UUID.randomUUID().toString();
        Path storedFile = storageRoot.resolve(storageKey);
        Files.writeString(storedFile, "stored-content");
        Instant lastModified = Instant.parse("2026-03-01T00:00:00Z");
        Files.setLastModifiedTime(storedFile, FileTime.from(lastModified));
        Files.writeString(storageRoot.resolve("not-a-uuid.txt"), "invalid-name");
        Files.writeString(storageRoot.resolve(storageKey + ".png"), "suffixed-name");
        Files.createDirectory(storageRoot.resolve(UUID.randomUUID().toString()));

        assertThat(storage(storageRoot).listStoredFiles())
                .containsExactly(new StoredAssetFile(storageKey, lastModified));
    }

    @Test
    void listReturnsEmptyWhenStorageRootDoesNotExist() {
        Path missingRoot = tempDir.resolve("missing");

        assertThat(storage(missingRoot).listStoredFiles()).isEmpty();
    }

    @Test
    void skipsSymbolicLinksEvenWithUuidName() throws IOException {
        Path storageRoot = Files.createDirectory(tempDir.resolve("assets"));
        Path target = tempDir.resolve("outside.txt");
        Files.writeString(target, "outside-content");
        Files.createSymbolicLink(storageRoot.resolve(UUID.randomUUID().toString()), target);

        assertThat(storage(storageRoot).listStoredFiles()).isEmpty();
    }

    private LocalAssetStorage storage(Path storageRoot) {
        AssetProperties properties = new AssetProperties();
        properties.setStorageRoot(storageRoot.toString());
        return new LocalAssetStorage(properties);
    }
}
