package com.righthand.asset.service;

import com.righthand.asset.config.AssetProperties;
import com.righthand.asset.infrastructure.persistence.AssetStorageConfigEntity;
import com.righthand.asset.infrastructure.persistence.AssetStorageConfigRepository;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.support.error.ValidationException;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class AssetStorageConfigService {
    private static final long SINGLETON_ID = 1L;
    private static final long MAX_UPLOAD_LIMIT = 1024L * 1024 * 1024;
    private static final Pattern MEDIA_TYPE =
            Pattern.compile("[a-z0-9!#$&^_.+-]+/[a-z0-9!#$&^_.+-]+");
    private static final Pattern HOST = Pattern.compile("[A-Za-z0-9.-]{1,255}");

    private final AssetStorageConfigRepository repository;
    private final AssetProperties properties;
    private final AssetStorageRouter storageRouter;
    private final Clock clock;

    public AssetStorageConfigService(
            AssetStorageConfigRepository repository,
            AssetProperties properties,
            AssetStorageRouter storageRouter,
            Clock clock) {
        this.repository = repository;
        this.properties = properties;
        this.storageRouter = storageRouter;
        this.clock = clock;
    }

    @Transactional
    public AssetStorageConfigView get() {
        return toView(current());
    }

    @Transactional
    public AssetStorageConfigView update(AssetStorageConfigCommand command, LocalPrincipal actor) {
        AssetStorageConfigEntity current = current();
        String provider = command.provider() == null
                ? current.getProvider()
                : normalizeProvider(command.provider());
        String localRoot = command.localRoot() == null
                ? current.getLocalRoot()
                : normalizeLocalRoot(command.localRoot());
        String remoteBaseUrl = command.remoteBaseUrl() == null
                ? current.getRemoteBaseUrl()
                : normalizeRemoteBaseUrl(command.remoteBaseUrl());
        String remoteToken = command.remoteToken() == null
                ? current.getRemoteToken()
                : blankToNull(command.remoteToken());
        String remoteAllowedHosts = command.remoteAllowedHosts() == null
                ? current.getRemoteAllowedHosts()
                : joinOrNull(normalizeAllowedHosts(command.remoteAllowedHosts()));
        long maxUploadBytes = command.maxUploadBytes() == null
                ? current.getMaxUploadBytes()
                : validateMaxUploadBytes(command.maxUploadBytes());
        String allowedContentTypes = command.allowedContentTypes() == null
                ? current.getAllowedContentTypes()
                : joinOrNull(normalizeContentTypes(command.allowedContentTypes()));
        boolean downloadEnabled = command.downloadEnabled() == null
                ? current.isDownloadEnabled()
                : command.downloadEnabled();
        AssetStorageConfigEntity updated = new AssetStorageConfigEntity(
                SINGLETON_ID,
                provider,
                localRoot,
                remoteBaseUrl,
                remoteToken,
                remoteAllowedHosts,
                maxUploadBytes,
                allowedContentTypes,
                downloadEnabled,
                actor.id(),
                clock.instant());
        repository.save(updated);
        return toView(updated);
    }

    @Transactional
    public AssetStorageConfigView updateLocalRoot(String localRoot, LocalPrincipal actor) {
        return update(new AssetStorageConfigCommand(
                null, localRoot, null, null, null, null, null, null), actor);
    }

    public long maxUploadBytes() {
        return current().getMaxUploadBytes();
    }

    public List<String> allowedContentTypes() {
        return splitCsv(current().getAllowedContentTypes());
    }

    private AssetStorageConfigEntity current() {
        return repository.findById(SINGLETON_ID).orElseGet(this::defaults);
    }

    private AssetStorageConfigEntity defaults() {
        return new AssetStorageConfigEntity(
                SINGLETON_ID,
                properties.getStorageProvider().name(),
                properties.getStorageRoot(),
                properties.getRemote().getBaseUrl(),
                properties.getRemote().getToken(),
                String.join(",", properties.getRemote().getAllowedHosts()),
                properties.getMaxUploadBytes(),
                null,
                properties.isDownloadEnabled(),
                0L,
                clock.instant());
    }

    private AssetStorageConfigView toView(AssetStorageConfigEntity entity) {
        boolean restartRequired = !entity.getProvider().equals(storageRouter.configuredProvider().name())
                || !entity.getLocalRoot().equals(properties.getStorageRoot());
        return new AssetStorageConfigView(
                entity.getProvider(),
                entity.getLocalRoot(),
                entity.getRemoteBaseUrl(),
                splitCsv(entity.getRemoteAllowedHosts()),
                entity.getMaxUploadBytes(),
                splitCsv(entity.getAllowedContentTypes()),
                entity.isDownloadEnabled(),
                StringUtils.hasText(entity.getRemoteToken()),
                entity.getUpdatedByUserId(),
                entity.getUpdatedAt(),
                storageRouter.configuredProvider().name(),
                properties.getStorageRoot(),
                restartRequired);
    }

    private static String normalizeProvider(String value) {
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!Set.of("LOCAL", "HTTP_REMOTE").contains(normalized)) {
            throw new ValidationException("INVALID_STORAGE_PROVIDER", "Storage provider must be LOCAL or HTTP_REMOTE.");
        }
        return normalized;
    }

    private static String normalizeLocalRoot(String value) {
        String normalized = value.trim();
        if (normalized.isEmpty() || normalized.length() > 512) {
            throw new ValidationException("INVALID_LOCAL_STORAGE_ROOT", "Local storage root must be 1 to 512 characters.");
        }
        return normalized;
    }

    private static String normalizeRemoteBaseUrl(String value) {
        String normalized = value.trim();
        if (normalized.isEmpty()) {
            return null;
        }
        if (normalized.length() > 1024) {
            throw new ValidationException("INVALID_REMOTE_BASE_URL", "Remote base URL must not exceed 1024 characters.");
        }
        URI uri;
        try {
            uri = URI.create(normalized);
        } catch (IllegalArgumentException exception) {
            throw new ValidationException("INVALID_REMOTE_BASE_URL", "Remote base URL is not a valid URL.");
        }
        if (uri.getHost() == null || !Set.of("http", "https").contains(uri.getScheme())) {
            throw new ValidationException("INVALID_REMOTE_BASE_URL", "Remote base URL must use http or https.");
        }
        return normalized;
    }

    private static List<String> normalizeAllowedHosts(List<String> hosts) {
        List<String> normalized = new ArrayList<>();
        for (String host : hosts) {
            if (!StringUtils.hasText(host)) {
                throw new ValidationException("INVALID_ALLOWED_HOST", "Allowed hosts must not contain blank values.");
            }
            String candidate = host.trim();
            if (!HOST.matcher(candidate).matches()) {
                throw new ValidationException("INVALID_ALLOWED_HOST", "Allowed host entries must be host names only.");
            }
            normalized.add(candidate);
        }
        if (normalized.size() > 50) {
            throw new ValidationException("INVALID_ALLOWED_HOST", "At most 50 allowed hosts may be configured.");
        }
        return normalized;
    }

    private static List<String> normalizeContentTypes(List<String> types) {
        List<String> normalized = new ArrayList<>();
        for (String type : types) {
            if (!StringUtils.hasText(type)) {
                throw new ValidationException(
                        "INVALID_ALLOWED_CONTENT_TYPE", "Allowed content types must not contain blank values.");
            }
            String candidate = type.trim().toLowerCase(Locale.ROOT);
            if (!MEDIA_TYPE.matcher(candidate).matches()) {
                throw new ValidationException("INVALID_ALLOWED_CONTENT_TYPE", "Allowed content types must be media types.");
            }
            normalized.add(candidate);
        }
        if (normalized.size() > 50) {
            throw new ValidationException(
                    "INVALID_ALLOWED_CONTENT_TYPE", "At most 50 allowed content types may be configured.");
        }
        return normalized;
    }

    private static long validateMaxUploadBytes(long value) {
        if (value < 1 || value > MAX_UPLOAD_LIMIT) {
            throw new ValidationException(
                    "INVALID_MAX_UPLOAD_BYTES", "maxUploadBytes must be between 1 and 1073741824.");
        }
        return value;
    }

    private static String blankToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private static String joinOrNull(List<String> values) {
        return values.isEmpty() ? null : String.join(",", values);
    }

    private static List<String> splitCsv(String value) {
        if (!StringUtils.hasText(value)) {
            return List.of();
        }
        return Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(part -> !part.isEmpty())
                .toList();
    }

    public record AssetStorageConfigView(
            String provider,
            String localRoot,
            String remoteBaseUrl,
            List<String> remoteAllowedHosts,
            long maxUploadBytes,
            List<String> allowedContentTypes,
            boolean downloadEnabled,
            boolean tokenConfigured,
            long updatedByUserId,
            Instant updatedAt,
            String effectiveProvider,
            String effectiveLocalRoot,
            boolean restartRequired) {
    }

    public record AssetStorageConfigCommand(
            String provider,
            String localRoot,
            String remoteBaseUrl,
            String remoteToken,
            List<String> remoteAllowedHosts,
            Long maxUploadBytes,
            List<String> allowedContentTypes,
            Boolean downloadEnabled) {
    }
}
