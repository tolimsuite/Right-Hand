package com.righthand.asset.storage;

import com.righthand.asset.configuration.AssetProperties;
import com.righthand.asset.service.asset.AssetContentException;
import com.righthand.asset.service.storage.AssetStorage;
import com.righthand.asset.service.storage.AssetStorageProvider;
import com.righthand.asset.service.storage.StoredAsset;
import com.righthand.asset.service.storage.StoredAssetFile;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class LocalAssetStorage implements AssetStorage {
    private final Path storageRoot;

    public LocalAssetStorage(AssetProperties properties) {
        if (!StringUtils.hasText(properties.getStorageRoot())) {
            throw new IllegalStateException("right-hand.asset.storage-root must be configured.");
        }
        this.storageRoot = Path.of(properties.getStorageRoot()).toAbsolutePath().normalize();
    }

    @Override
    public AssetStorageProvider provider() {
        return AssetStorageProvider.LOCAL;
    }

    @Override
    public boolean isConfigured() {
        return true;
    }

    @Override
    public StoredAsset store(byte[] content, String contentType) {
        String storageKey = AssetStorageKey.generate();
        try {
            Files.createDirectories(storageRoot);
            Files.write(resolveKey(storageKey), content, StandardOpenOption.CREATE_NEW);
        } catch (IOException exception) {
            throw new AssetContentException("ASSET_STORAGE_FAILED", "Asset content could not be stored.", exception);
        }
        return new StoredAsset(storageKey, contentType, content.length, AssetContentDigest.sha256(content));
    }

    @Override
    public Optional<byte[]> load(String storageKey) {
        Path path = resolveKey(storageKey);
        if (!Files.isRegularFile(path)) {
            return Optional.empty();
        }
        try {
            return Optional.of(Files.readAllBytes(path));
        } catch (IOException exception) {
            throw new AssetContentException("ASSET_CONTENT_READ_FAILED", "Asset content could not be read.", exception);
        }
    }

    @Override
    public void delete(String storageKey) {
        Path path = resolveKey(storageKey);
        try {
            Files.deleteIfExists(path);
        } catch (IOException exception) {
            throw new AssetContentException("ASSET_STORAGE_DELETE_FAILED", "Asset content could not be deleted.", exception);
        }
    }

    @Override
    public List<StoredAssetFile> listStoredFiles() {
        if (Files.notExists(storageRoot)) {
            return List.of();
        }
        List<StoredAssetFile> files = new ArrayList<>();
        try (Stream<Path> entries = Files.list(storageRoot)) {
            for (Path entry : entries.toList()) {
                String fileName = entry.getFileName().toString();
                if (!AssetStorageKey.isValid(fileName)) {
                    continue;
                }
                BasicFileAttributes attributes;
                try {
                    attributes = Files.readAttributes(entry, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                } catch (NoSuchFileException exception) {
                    continue;
                }
                if (!attributes.isRegularFile()) {
                    continue;
                }
                files.add(new StoredAssetFile(fileName, attributes.lastModifiedTime().toInstant()));
            }
        } catch (IOException exception) {
            throw new AssetContentException(
                    "ASSET_STORAGE_LIST_FAILED", "Asset content could not be listed.", exception);
        }
        files.sort(Comparator.comparing(StoredAssetFile::storageKey));
        return List.copyOf(files);
    }

    private Path resolveKey(String storageKey) {
        return storageRoot.resolve(AssetStorageKey.requireValid(storageKey));
    }
}
