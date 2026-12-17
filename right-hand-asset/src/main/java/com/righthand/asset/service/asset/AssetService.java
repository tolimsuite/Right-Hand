package com.righthand.asset.service.asset;

import com.righthand.asset.configuration.AssetProperties;
import com.righthand.asset.entity.asset.AssetEntity;
import com.righthand.asset.entity.asset.AssetTagEntity;
import com.righthand.asset.entity.category.AssetCategoryEntity;
import com.righthand.asset.repository.asset.AssetRepository;
import com.righthand.asset.repository.asset.AssetTagRepository;
import com.righthand.asset.repository.category.AssetCategoryRepository;
import com.righthand.asset.service.storage.AssetDownloader;
import com.righthand.asset.service.storage.AssetStorageConfigService;
import com.righthand.asset.service.storage.AssetStorageProvider;
import com.righthand.asset.service.storage.AssetStorageRouter;
import com.righthand.asset.service.storage.DownloadedContent;
import com.righthand.asset.service.storage.StoredAsset;
import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.support.ApiPaths;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.ForbiddenException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import com.righthand.support.pagination.PageValidator;
import com.righthand.support.text.TextValidator;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

@Service
public class AssetService {
    private static final Logger LOG = LoggerFactory.getLogger(AssetService.class);
    private static final int MAX_TAGS = 20;
    private static final int MAX_TAG_LENGTH = 64;
    private static final Map<String, Set<String>> CONTENT_TYPES_BY_KIND = Map.of(
            "IMAGE", Set.of("image/png", "image/jpeg", "image/webp", "image/gif"),
            "VIDEO", Set.of("video/mp4", "video/webm", "video/quicktime"),
            "AUDIO", Set.of(
                    "audio/mpeg", "audio/wav", "audio/x-wav", "audio/mp4",
                    "audio/ogg", "audio/aac", "audio/flac", "audio/webm"),
            "DOCUMENT", Set.of("application/pdf", "text/plain", "text/markdown", "application/json"),
            "FILE", Set.of("application/zip", "application/octet-stream"));
    private static final List<String> KIND_INFERENCE_ORDER =
            List.of("IMAGE", "VIDEO", "AUDIO", "DOCUMENT", "FILE");

    private final AssetRepository assetRepository;
    private final AssetStorageRouter assetStorageRouter;
    private final AssetDownloader assetDownloader;
    private final AssetProperties properties;
    private final Clock clock;
    private final AssetTagRepository assetTagRepository;
    private final AssetCategoryRepository assetCategoryRepository;
    private final AssetStorageConfigService storageConfigService;

    public AssetService(
            AssetRepository assetRepository,
            AssetStorageRouter assetStorageRouter,
            AssetDownloader assetDownloader,
            AssetProperties properties,
            Clock clock,
            AssetTagRepository assetTagRepository,
            AssetCategoryRepository assetCategoryRepository,
            AssetStorageConfigService storageConfigService) {
        this.assetRepository = assetRepository;
        this.assetStorageRouter = assetStorageRouter;
        this.assetDownloader = assetDownloader;
        this.properties = properties;
        this.clock = clock;
        this.assetTagRepository = assetTagRepository;
        this.assetCategoryRepository = assetCategoryRepository;
        this.storageConfigService = storageConfigService;
    }

    @Transactional
    public AssetView registerImageAsset(long ownerUserId, String url, long sourceTaskId) {
        if (!StringUtils.hasText(url) || url.length() > 2048) {
            throw new ValidationException("INVALID_ASSET_URL", "Asset URL is invalid.");
        }
        Instant now = clock.instant();
        AssetStorageProvider storageProvider = assetStorageRouter.configuredProvider();
        AssetEntity asset;
        String storedStorageKey = null;
        if (properties.isDownloadEnabled()) {
            DownloadedContent downloaded = assetDownloader.download(url);
            StoredAsset stored = assetStorageRouter.store(downloaded.bytes(), downloaded.contentType());
            storedStorageKey = stored.storageKey();
            asset = new AssetEntity(
                    ownerUserId,
                    "IMAGE",
                    url,
                    sourceTaskId,
                    now,
                    storageProvider,
                    stored.storageKey(),
                    stored.contentType(),
                    stored.sizeBytes(),
                    stored.sha256(),
                    url);
            registerRollbackCleanup(storageProvider, storedStorageKey);
        } else {
            asset = new AssetEntity(ownerUserId, "IMAGE", url, sourceTaskId, now, storageProvider);
        }
        try {
            asset = assetRepository.save(asset);
        } catch (RuntimeException exception) {
            if (storedStorageKey != null) {
                deleteStoredContent(storageProvider, storedStorageKey);
            }
            throw exception;
        }
        return toView(asset);
    }

    @Transactional
    public AssetView uploadAsset(LocalPrincipal actor, UploadAssetCommand command) {
        if (command == null || command.content() == null || command.content().length == 0) {
            throw new ValidationException("ASSET_UPLOAD_EMPTY", "Uploaded asset content must not be empty.");
        }
        long maxUploadBytes = storageConfigService.maxUploadBytes();
        if (command.content().length > maxUploadBytes) {
            throw new ValidationException(
                    "ASSET_UPLOAD_TOO_LARGE",
                    "Uploaded asset exceeds the maximum size of " + maxUploadBytes + " bytes.");
        }
        String contentType = normalizeContentType(command.contentType());
        String kind = resolveKind(command.kind(), contentType);
        List<String> configuredTypes = storageConfigService.allowedContentTypes();
        if (!configuredTypes.isEmpty() && !configuredTypes.contains(contentType)) {
            throw new ValidationException(
                    "UNSUPPORTED_ASSET_CONTENT_TYPE", "Asset content type is not allowed by storage configuration.");
        }
        String originalFileName = normalizeOriginalFileName(command.originalFileName());
        String description = normalizeDescription(command.description());
        Long categoryId = command.categoryId() == null
                ? null
                : validateCategoryForAssignment(command.categoryId(), actor);
        List<String> tags = normalizeTags(command.tags());
        Instant now = clock.instant();
        AssetStorageProvider storageProvider = assetStorageRouter.configuredProvider();
        StoredAsset stored = assetStorageRouter.store(command.content(), contentType);
        registerRollbackCleanup(storageProvider, stored.storageKey());
        AssetEntity asset = new AssetEntity(
                actor.id(),
                kind,
                "pending",
                null,
                now,
                storageProvider,
                stored.storageKey(),
                stored.contentType(),
                stored.sizeBytes(),
                stored.sha256(),
                null);
        asset.updateMetadata(categoryId, originalFileName, description, now);
        asset = assetRepository.save(asset);
        asset.assignUrl(ApiPaths.API_PATH + "/assets/" + asset.getId() + "/content", now);
        replaceTags(asset.getId(), tags, now);
        asset = assetRepository.save(asset);
        return toView(asset, tags, categoryName(categoryId));
    }

    @Transactional
    public AssetView updateAssetMetadata(long assetId, LocalPrincipal actor, AssetMetadataCommand command) {
        if (command == null) {
            throw new ValidationException("INVALID_ASSET_METADATA", "Asset metadata request is required.");
        }
        AssetEntity asset = requireAssetForUpdate(assetId);
        assertCanAccess(asset, actor);
        if (asset.isDeleted()) {
            throw new NotFoundException("ASSET_NOT_FOUND", "Asset was not found.");
        }
        if (Boolean.TRUE.equals(command.clearCategory()) && command.categoryId() != null) {
            throw new ValidationException(
                    "INVALID_ASSET_CATEGORY_UPDATE", "categoryId and clearCategory cannot be combined.");
        }
        Instant now = clock.instant();
        String kind = command.kind() == null ? asset.getKind() : normalizeKind(command.kind());
        if (command.kind() != null
                && asset.getContentType() != null
                && !CONTENT_TYPES_BY_KIND.getOrDefault(kind, Set.of()).contains(asset.getContentType())) {
            throw new ValidationException(
                    "ASSET_KIND_CONTENT_TYPE_MISMATCH", "Asset content type is not valid for the requested kind.");
        }
        Long categoryId = asset.getCategoryId();
        if (Boolean.TRUE.equals(command.clearCategory())) {
            categoryId = null;
        } else if (command.categoryId() != null) {
            categoryId = validateCategoryForAssignment(command.categoryId(), actor);
        }
        String originalFileName = command.originalFileName() == null
                ? asset.getOriginalFileName()
                : normalizeOriginalFileName(command.originalFileName());
        String description = command.description() == null
                ? asset.getDescription()
                : normalizeDescription(command.description());
        asset.changeKind(kind, now);
        asset.updateMetadata(categoryId, originalFileName, description, now);
        if (command.tags() != null) {
            replaceTags(assetId, normalizeTags(command.tags()), now);
        }
        asset = assetRepository.save(asset);
        List<String> tags = assetTagRepository.findByAssetIdOrderByTagAsc(assetId).stream()
                .map(AssetTagEntity::getTag)
                .toList();
        return toView(asset, tags, categoryName(categoryId));
    }

    @Transactional(readOnly = true)
    public PageResult<AssetView> searchAssets(
            LocalPrincipal actor, int page, int size, AssetFilter filter) {
        validatePage(page, size);
        AssetFilter effective = filter == null ? new AssetFilter(null, null, null, null) : filter;
        String kind = normalizeOptionalKind(effective.kind());
        String keyword = trimToNull(effective.keyword());
        String tag = trimToNull(effective.tag());
        Page<AssetEntity> assets = assetRepository.searchOwned(
                actor.id(),
                kind,
                effective.categoryId(),
                keyword,
                tag,
                PageRequest.of(page, size));
        return new PageResult<>(toViews(assets.getContent()), page, size, assets.getTotalElements());
    }

    private void registerRollbackCleanup(AssetStorageProvider storageProvider, String storageKey) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != TransactionSynchronization.STATUS_COMMITTED) {
                    deleteStoredContent(storageProvider, storageKey);
                }
            }
        });
    }

    private void deleteStoredContent(AssetStorageProvider storageProvider, String storageKey) {
        try {
            assetStorageRouter.delete(storageProvider, storageKey);
        } catch (AssetContentException exception) {
            LOG.error(
                    "Asset content cleanup failed after transaction rollback storageProvider={} storageKey={}",
                    storageProvider,
                    storageKey,
                    exception);
        }
    }

    @Transactional(readOnly = true)
    public AssetView getAsset(long assetId) {
        // Deleted assets stay readable here so generation task views can still resolve resultUrl.
        return toView(requireAsset(assetId));
    }

    @Transactional(readOnly = true)
    public PageResult<AssetView> listAssets(LocalPrincipal actor, int page, int size) {
        return searchAssets(actor, page, size, null);
    }

    @Transactional
    public void deleteAsset(long assetId, LocalPrincipal actor) {
        AssetEntity asset = requireAssetForUpdate(assetId);
        assertCanAccess(asset, actor);
        if (asset.isDeleted()) {
            return;
        }
        asset.markDeleted(clock.instant());
        assetRepository.save(asset);
    }

    @Transactional
    public AssetView restoreAsset(long assetId, LocalPrincipal actor) {
        AssetEntity asset = requireAssetForUpdate(assetId);
        assertCanAccess(asset, actor);
        if (asset.isContentPurged()) {
            throw new ConflictException(
                    "ASSET_NOT_RESTORABLE", "Asset content was permanently purged and cannot be restored.");
        }
        if (!asset.isDeleted()) {
            return toView(asset);
        }
        asset.restore();
        assetRepository.save(asset);
        return toView(asset);
    }

    @Transactional
    public void purgeAsset(long assetId, LocalPrincipal actor) {
        AssetEntity asset = requireAssetForUpdate(assetId);
        assertCanAccess(asset, actor);
        if (!asset.isDeleted()) {
            throw new ConflictException("ASSET_NOT_DELETED", "Asset must be deleted before it can be purged.");
        }
        if (asset.isContentPurged()) {
            return;
        }
        String storageKey = asset.getStorageKey();
        if (storageKey != null) {
            assetStorageRouter.delete(asset.getStorageProvider(), storageKey);
        }
        asset.markContentPurged(clock.instant());
        assetRepository.save(asset);
    }

    @Transactional(readOnly = true)
    public AssetView getAsset(long assetId, LocalPrincipal actor) {
        AssetEntity asset = requireActiveAsset(assetId);
        assertCanAccess(asset, actor);
        return toView(asset);
    }

    @Transactional(readOnly = true)
    public AssetContent getAssetContent(long assetId, LocalPrincipal actor) {
        AssetEntity asset = requireActiveAsset(assetId);
        assertCanAccess(asset, actor);
        String storageKey = asset.getStorageKey();
        if (storageKey == null) {
            throw new NotFoundException("ASSET_CONTENT_NOT_FOUND", "Asset content was not found.");
        }
        byte[] bytes = assetStorageRouter.load(asset.getStorageProvider(), storageKey)
                .orElseThrow(() -> new NotFoundException("ASSET_CONTENT_NOT_FOUND", "Asset content was not found."));
        return new AssetContent(bytes, asset.getContentType());
    }

    private void replaceTags(long assetId, List<String> tags, Instant now) {
        List<AssetTagEntity> existing = assetTagRepository.findByAssetIdOrderByTagAsc(assetId);
        if (!existing.isEmpty()) {
            assetTagRepository.deleteAll(existing);
            assetTagRepository.flush();
        }
        if (!tags.isEmpty()) {
            assetTagRepository.saveAll(tags.stream()
                    .map(tag -> new AssetTagEntity(assetId, tag, now))
                    .toList());
        }
    }

    private Long validateCategoryForAssignment(long categoryId, LocalPrincipal actor) {
        AssetCategoryEntity category = assetCategoryRepository.findById(categoryId)
                .orElseThrow(() -> new NotFoundException(
                        "ASSET_CATEGORY_NOT_FOUND", "Asset category was not found."));
        if (!actor.isMgt() && category.getOwnerUserId() != 0 && category.getOwnerUserId() != actor.id()) {
            throw new ForbiddenException(
                    "ASSET_CATEGORY_ACCESS_DENIED", "You do not have access to this asset category.");
        }
        if (!"ASSET".equals(category.getCategoryType())) {
            throw new ValidationException(
                    "ASSET_CATEGORY_TYPE_MISMATCH", "Only ASSET categories can be assigned to assets.");
        }
        return categoryId;
    }

    private String categoryName(Long categoryId) {
        if (categoryId == null) {
            return null;
        }
        return assetCategoryRepository.findById(categoryId).map(AssetCategoryEntity::getName).orElse(null);
    }

    private List<AssetView> toViews(List<AssetEntity> assets) {
        if (assets.isEmpty()) {
            return List.of();
        }
        List<Long> assetIds = assets.stream().map(AssetEntity::getId).toList();
        Map<Long, List<String>> tagsByAsset = new HashMap<>();
        for (AssetTagEntity tag : assetTagRepository.findByAssetIdInOrderByAssetIdAscTagAsc(assetIds)) {
            tagsByAsset.computeIfAbsent(tag.getAssetId(), ignored -> new ArrayList<>()).add(tag.getTag());
        }
        Set<Long> categoryIds = assets.stream()
                .map(AssetEntity::getCategoryId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> categoryNames = new HashMap<>();
        if (!categoryIds.isEmpty()) {
            for (AssetCategoryEntity category : assetCategoryRepository.findAllById(categoryIds)) {
                categoryNames.put(category.getId(), category.getName());
            }
        }
        List<AssetView> views = new ArrayList<>();
        for (AssetEntity asset : assets) {
            views.add(toView(
                    asset,
                    tagsByAsset.getOrDefault(asset.getId(), List.of()),
                    categoryNames.get(asset.getCategoryId())));
        }
        return views;
    }

    private AssetView toView(AssetEntity asset) {
        List<String> tags = assetTagRepository.findByAssetIdOrderByTagAsc(asset.getId()).stream()
                .map(AssetTagEntity::getTag)
                .toList();
        return toView(asset, tags, categoryName(asset.getCategoryId()));
    }

    private static AssetView toView(AssetEntity asset, List<String> tags, String categoryName) {
        return new AssetView(
                asset.getId(),
                asset.getOwnerUserId(),
                asset.getKind(),
                asset.getUrl(),
                asset.getSourceTaskId(),
                asset.getCreatedAt(),
                asset.getContentType(),
                asset.getSizeBytes(),
                asset.getSha256(),
                asset.getSourceUrl(),
                asset.getStorageKey() != null,
                asset.getCategoryId(),
                categoryName,
                tags,
                asset.getOriginalFileName(),
                asset.getDescription(),
                asset.getUpdatedAt(),
                asset.getSource());
    }

    private AssetEntity requireAsset(long assetId) {
        return assetRepository.findById(assetId)
                .orElseThrow(() -> new NotFoundException("ASSET_NOT_FOUND", "Asset was not found."));
    }

    private AssetEntity requireAssetForUpdate(long assetId) {
        return assetRepository.findByIdForUpdate(assetId)
                .orElseThrow(() -> new NotFoundException("ASSET_NOT_FOUND", "Asset was not found."));
    }

    private AssetEntity requireActiveAsset(long assetId) {
        AssetEntity asset = requireAsset(assetId);
        if (asset.isDeleted()) {
            throw new NotFoundException("ASSET_NOT_FOUND", "Asset was not found.");
        }
        return asset;
    }

    private static void assertCanAccess(AssetEntity asset, LocalPrincipal actor) {
        if (!actor.isMgt() && asset.getOwnerUserId() != actor.id()) {
            throw new ForbiddenException("ASSET_ACCESS_DENIED", "You do not have access to this asset.");
        }
    }

    private static void validatePage(int page, int size) {
        PageValidator.validate(page, size);
    }

    private static String normalizeContentType(String value) {
        if (!StringUtils.hasText(value)) {
            throw new ValidationException("ASSET_CONTENT_TYPE_REQUIRED", "Asset content type is required.");
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        int separator = normalized.indexOf(';');
        if (separator >= 0) {
            normalized = normalized.substring(0, separator).trim();
        }
        if (normalized.isEmpty() || normalized.length() > 128) {
            throw new ValidationException("INVALID_ASSET_CONTENT_TYPE", "Asset content type is invalid.");
        }
        return normalized;
    }

    private static String resolveKind(String requestedKind, String contentType) {
        if (requestedKind != null) {
            String kind = normalizeKind(requestedKind);
            if (!CONTENT_TYPES_BY_KIND.get(kind).contains(contentType)) {
                throw new ValidationException(
                        "ASSET_KIND_CONTENT_TYPE_MISMATCH",
                        "Asset content type is not valid for the requested kind.");
            }
            return kind;
        }
        for (String kind : KIND_INFERENCE_ORDER) {
            if (CONTENT_TYPES_BY_KIND.get(kind).contains(contentType)) {
                return kind;
            }
        }
        throw new ValidationException(
                "UNSUPPORTED_ASSET_CONTENT_TYPE", "Asset content type is not supported.");
    }

    private static String normalizeKind(String value) {
        if (!StringUtils.hasText(value)) {
            throw new ValidationException("INVALID_ASSET_KIND", "Asset kind is required.");
        }
        String kind = value.trim().toUpperCase(Locale.ROOT);
        if (!CONTENT_TYPES_BY_KIND.containsKey(kind)) {
            throw new ValidationException("INVALID_ASSET_KIND", "Asset kind is not supported.");
        }
        return kind;
    }

    private static String normalizeOptionalKind(String value) {
        return StringUtils.hasText(value) ? normalizeKind(value) : null;
    }

    private static String normalizeOriginalFileName(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String name = value.trim();
        if (name.length() > 255) {
            throw new ValidationException(
                    "INVALID_ASSET_FILE_NAME", "Original file name must not exceed 255 characters.");
        }
        return name;
    }

    private static String normalizeDescription(String value) {
        if (value == null) {
            return null;
        }
        if (value.length() > 1000) {
            throw new ValidationException(
                    "INVALID_ASSET_DESCRIPTION", "Asset description must not exceed 1000 characters.");
        }
        return value;
    }

    private static List<String> normalizeTags(List<String> tags) {
        if (tags == null) {
            return List.of();
        }
        LinkedHashSet<String> normalized = new LinkedHashSet<>();
        for (String tag : tags) {
            if (tag == null || tag.trim().isEmpty()) {
                throw new ValidationException("INVALID_ASSET_TAG", "Asset tags must not be blank.");
            }
            String candidate = tag.trim();
            if (candidate.length() > MAX_TAG_LENGTH) {
                throw new ValidationException(
                        "INVALID_ASSET_TAG", "Asset tags must not exceed 64 characters.");
            }
            normalized.add(candidate);
        }
        if (normalized.size() > MAX_TAGS) {
            throw new ValidationException("INVALID_ASSET_TAG", "An asset may have at most 20 tags.");
        }
        return List.copyOf(normalized);
    }

    private static String trimToNull(String value) {
        return TextValidator.trimToNull(value);
    }

    public record UploadAssetCommand(
            String kind,
            String originalFileName,
            String contentType,
            byte[] content,
            Long categoryId,
            List<String> tags,
            String description) {
    }

    public record AssetMetadataCommand(
            String kind,
            Long categoryId,
            Boolean clearCategory,
            List<String> tags,
            String originalFileName,
            String description) {
    }

    public record AssetFilter(String kind, Long categoryId, String tag, String keyword) {
    }
}
