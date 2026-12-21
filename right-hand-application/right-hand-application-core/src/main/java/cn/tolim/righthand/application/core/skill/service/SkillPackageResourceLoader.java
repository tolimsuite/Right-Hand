package cn.tolim.righthand.application.core.skill.service;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkill;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillRelation;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillResource;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillVersion;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillRelationMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillResourceMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillVersionMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
@RequiredArgsConstructor
@Slf4j
public class SkillPackageResourceLoader {
    private static final int MAX_SELECTED_RESOURCES = 4;
    private static final int MAX_DATABASE_PACKAGES = 64;
    private static final long MAX_DATABASE_PACKAGE_BYTES = 8L * 1024L * 1024L;
    private static final int MAX_DATABASE_VERSIONS = 64;
    private static final long MAX_DATABASE_VERSION_BYTES = 8L * 1024L * 1024L;
    private static final int STARTUP_PAGE_SIZE = 16;
    private static final int VERSION_BATCH_SIZE = 100;
    private static final int MAX_STARTUP_SCANNED_SKILLS = MAX_DATABASE_VERSIONS * 4;
    private static final int MAX_VERSION_LOAD_ATTEMPTS = 3;
    private static final int DATABASE_LOCK_STRIPES = 64;
    private static final String NORMAL = "0";
    private static final String DATABASE_SOURCE = "DATABASE";
    private static final Set<String> PUBLISHED_STATUSES = Set.of("PRIVATE", "PUBLISHED");
    private static final String STANDARD_ROOT = "skills/";
    private static final String ARCHIVE_ROOT = "skills-archive/";
    private static final Pattern SHA256 = Pattern.compile("^[0-9a-f]{64}$");
    private static final Pattern ARCHIVE_MANIFEST_URL =
            Pattern.compile(".*/skills-archive/([0-9a-f]{64})/right-hand-skill\\.json$");
    private final RightHandSkillMapper skillMapper;
    private final RightHandSkillVersionMapper versionMapper;
    private final RightHandSkillResourceMapper resourceMapper;
    private final RightHandSkillRelationMapper relationMapper;
    private final SkillPackageDiskMirror diskMirror;
    private final Map<String, ClasspathPackage> classpathPackageCache = new ConcurrentHashMap<>();
    private final Object archiveCatalogLock = new Object();
    private volatile ArchiveCatalog archiveCatalog;
    private final ReentrantLock[] databaseLoadLocks = createDatabaseLoadLocks();
    private final Object databaseCacheLock = new Object();
    private final Map<Long, DatabasePackage> databaseCache = new LinkedHashMap<>(16, 0.75F, true);
    private final Map<Long, CachedVersion> versionCache = new LinkedHashMap<>(16, 0.75F, true);
    private long databasePackageBytes;
    private long databaseVersionBytes;
    private long databaseCacheGeneration;

    public RightHandSkillVersion loadVersion(Long versionId) {
        if (versionId == null || versionId <= 0) {
            return null;
        }
        boolean cacheAllowed = false;
        boolean authoritativeMissing = !TransactionSynchronizationManager.isActualTransactionActive();
        for (int attempt = 0; attempt < MAX_VERSION_LOAD_ATTEMPTS; attempt++) {
            long observedGeneration = cacheGeneration();
            VersionMetadata metadata = selectVersionMetadata(versionId);
            if (metadata == null) {
                if (authoritativeMissing) {
                    invalidateCaches(null, versionId);
                }
                return null;
            }
            cacheAllowed = cacheAccessAllowed() && sharedCacheAllowed(metadata.skillId());
            ReentrantLock loadLock = databaseLoadLocks[databaseLoadLockIndex(versionId)];
            loadLock.lock();
            try {
                synchronized (databaseCacheLock) {
                    CachedVersion cached = cacheAllowed ? versionCache.get(versionId) : null;
                    if (cacheAllowed && cached != null && Objects.equals(cached.metadata(), metadata)) {
                        return copyVersion(cached.version());
                    }
                }
                RightHandSkillVersion loaded = versionMapper.selectById(versionId);
                if (loaded == null) {
                    if (authoritativeMissing) {
                        invalidateCaches(null, versionId);
                    }
                    return null;
                }
                VersionMetadata loadedMetadata = VersionMetadata.from(loaded);
                if (!Objects.equals(metadata, loadedMetadata)) {
                    continue;
                }
                CachedVersion snapshot =
                        new CachedVersion(loadedMetadata, copyVersion(loaded), versionSizeBytes(loaded));
                synchronized (databaseCacheLock) {
                    if (observedGeneration != databaseCacheGeneration || !cacheAllowed) {
                        return copyVersion(snapshot.version());
                    }
                    putCachedVersion(versionId, snapshot);
                }
                return copyVersion(snapshot.version());
            } finally {
                loadLock.unlock();
            }
        }
        log.warn(Messages.get("log.application_core.skill.service.skill_package_resource_loader.1", versionId));
        throw new ServiceException(Messages.get("error.application_core.runtime.tool.skill_runtime_tool_provider.2"));
    }

    public Map<Long, RightHandSkillVersion> loadVersions(Set<Long> versionIds) {
        if (versionIds == null || versionIds.isEmpty()) {
            return Map.of();
        }
        List<Long> sortedIds = versionIds.stream()
                .filter(Objects::nonNull)
                .filter(versionId -> versionId > 0)
                .distinct()
                .sorted()
                .toList();
        if (sortedIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, RightHandSkillVersion> result = new LinkedHashMap<>();
        for (int offset = 0; offset < sortedIds.size(); offset += VERSION_BATCH_SIZE) {
            int end = Math.min(sortedIds.size(), offset + VERSION_BATCH_SIZE);
            result.putAll(loadVersionBatch(sortedIds.subList(offset, end)));
        }
        return Map.copyOf(result);
    }

    public AuthorizedPackage loadAuthorizedVersion(
            String skillCode, Long versionId, Long requesterUserId, boolean admittedRun) {
        return loadAuthorizedVersion(selectIdentityByCode(skillCode), versionId, requesterUserId, admittedRun);
    }

    public AuthorizedPackage loadAuthorizedVersion(
            RightHandSkill identity, Long versionId, Long requesterUserId, boolean admittedRun) {
        if (identity == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_package_resource_loader.1"));
        }
        Long resolvedVersionId = versionId == null ? identity.getCurrentVersionId() : versionId;
        if (resolvedVersionId == null)
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_package_resource_loader.2"));
        if (!admittedRun) {
            if (!NORMAL.equals(identity.getStatus()) || !NORMAL.equals(identity.getDelFlag())) {
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.skill_package_resource_loader.1"));
            }
            if (!Objects.equals(resolvedVersionId, identity.getCurrentVersionId())) {
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.skill_package_resource_loader.3"));
            }
            if ("USER".equals(identity.getOwnerType())) {
                if ("PRIVATE".equals(identity.getVisibility())) {
                    if (!Objects.equals(identity.getOwnerUserId(), requesterUserId)) {
                        throw new ServiceException(
                                Messages.get("error.application_core.skill.service.skill_package_resource_loader.4"));
                    }
                } else if (!"PUBLIC".equals(identity.getVisibility())) {
                    throw new ServiceException(
                            Messages.get("error.application_core.skill.service.skill_package_resource_loader.5"));
                }
            } else if ("PLATFORM".equals(identity.getOwnerType())) {
                if (!"PUBLIC".equals(identity.getVisibility())) {
                    throw new ServiceException(
                            Messages.get("error.application_core.skill.service.skill_package_resource_loader.4"));
                }
            } else {
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.skill_package_resource_loader.6"));
            }
        } else if (!Set.of("PLATFORM", "USER").contains(identity.getOwnerType())) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_package_resource_loader.6"));
        }
        RightHandSkillVersion version = loadVersion(resolvedVersionId);
        if (version == null
                || !Objects.equals(version.getSkillId(), identity.getId())
                || !PUBLISHED_STATUSES.contains(version.getPublishStatus())
                || (!admittedRun
                        && "PLATFORM".equals(identity.getOwnerType())
                        && (!"PUBLIC".equals(version.getVisibility())
                                || !"PUBLISHED".equals(version.getPublishStatus())))
                || (!admittedRun
                        && (!Objects.equals(version.getInvocationScope(), identity.getInvocationScope())
                                || !NORMAL.equals(version.getStatus())
                                || !NORMAL.equals(version.getDelFlag())))) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_package_resource_loader.7"));
        }
        verifyVersionCached(identity.getSkillCode(), version);
        return new AuthorizedPackage(copySkill(identity), copyVersion(version));
    }

    public AuthorizedPackage loadAuthorizedFixedPublicPlatformVersion(String skillCode, Long versionId) {
        if (StrUtil.isBlank(skillCode) || versionId == null || versionId <= 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_package_resource_loader.8"));
        }
        RightHandSkill identity = selectIdentityByCode(skillCode);
        if (identity == null
                || !"PLATFORM".equals(identity.getOwnerType())
                || !"PUBLIC".equals(identity.getVisibility())
                || !NORMAL.equals(identity.getStatus())
                || !NORMAL.equals(identity.getDelFlag())) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_package_resource_loader.1"));
        }
        RightHandSkillVersion version = loadVersion(versionId);
        if (version == null
                || !Objects.equals(version.getSkillId(), identity.getId())
                || !"PUBLIC".equals(version.getVisibility())
                || !"PUBLISHED".equals(version.getPublishStatus())
                || !NORMAL.equals(version.getStatus())
                || !NORMAL.equals(version.getDelFlag())) {
            throw new ServiceException(
                    Messages.get("error.application_core.previz.config.previz_business_entrypoint_provider.7"));
        }
        verifyVersionCached(identity.getSkillCode(), version);
        return new AuthorizedPackage(copySkill(identity), copyVersion(version));
    }

    public String readAuthorizedResource(
            String skillCode, Long versionId, String relativePath, Long requesterUserId, boolean admittedRun) {
        if (!safeRelativePath(relativePath))
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_package_disk_mirror.3"));
        AuthorizedPackage authorized = loadAuthorizedVersion(skillCode, versionId, requesterUserId, admittedRun);
        RightHandSkill skill = authorized.skill();
        RightHandSkillVersion version = authorized.version();
        if ("system_prompt.md".equals(relativePath)) {
            return verifiedMirrorOrValue(skill, version, relativePath, version.getSystemPrompt());
        }
        if ("right-hand-skill.json".equals(relativePath)) {
            return verifiedMirrorOrValue(skill, version, relativePath, version.getManifestJson());
        }
        boolean database = isDatabasePackage(version);
        DatabasePackage databaseContent = database ? databasePackage(skillCode, version) : null;
        ClasspathPackage classpathContent = database ? null : classpathPackage(skillCode, version);
        if ("SKILL.md".equals(relativePath)) {
            String master = database ? databaseContent.skillMarkdown() : classpathContent.skillMarkdown();
            if (master == null)
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.skill_package_resource_loader.9"));
            return database ? verifiedMirrorOrValue(skill, version, relativePath, master) : master;
        }
        List<RoutedResource> pathMatches = (database ? databaseContent.routes() : classpathContent.routes())
                .stream()
                        .filter(resource ->
                                Objects.equals(relativePath, resource.route().getPath()))
                        .toList();
        if (pathMatches.size() != 1)
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_package_resource_loader.10"));
        SelectedResource matched = pathMatches.get(0).resource();
        String databaseValue = matched.content();
        String mirrored = diskMirror.read(skill, version, relativePath).orElse(null);
        if (mirrored != null && Objects.equals(SecureUtil.sha256(mirrored), matched.digest())) {
            return mirrored;
        }
        return databaseValue;
    }

    private Map<Long, RightHandSkillVersion> loadVersionBatch(List<Long> versionIds) {
        long observedGeneration = cacheGeneration();
        Map<Long, VersionMetadata> metadataById = selectVersionMetadata(versionIds);
        boolean transactionActive = TransactionSynchronizationManager.isActualTransactionActive();
        if (!transactionActive && metadataById.size() < versionIds.size()) {
            Set<Long> missing = versionIds.stream()
                    .filter(id -> !metadataById.containsKey(id))
                    .collect(Collectors.toSet());
            invalidateVersions(missing);
        }
        if (metadataById.isEmpty()) {
            return Map.of();
        }
        Set<Long> cacheableSkillIds = sharedCacheAllowedSkillIds(
                metadataById.values().stream().map(VersionMetadata::skillId).collect(Collectors.toSet()));
        Set<Long> cacheableVersionIds = metadataById.entrySet().stream()
                .filter(entry -> cacheableSkillIds.contains(entry.getValue().skillId()))
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());
        boolean cacheAllowed = cacheAccessAllowed();
        List<ReentrantLock> loadLocks = metadataById.keySet().stream()
                .map(this::databaseLoadLockIndex)
                .distinct()
                .sorted()
                .map(index -> databaseLoadLocks[index])
                .toList();
        loadLocks.forEach(ReentrantLock::lock);
        Map<Long, RightHandSkillVersion> result = new LinkedHashMap<>();
        List<Long> retryIds = new ArrayList<>();
        try {
            List<Long> misses = new ArrayList<>();
            synchronized (databaseCacheLock) {
                for (Long versionId : versionIds) {
                    VersionMetadata metadata = metadataById.get(versionId);
                    if (metadata == null) {
                        continue;
                    }
                    boolean versionCacheAllowed = cacheAllowed && cacheableVersionIds.contains(versionId);
                    CachedVersion cached = versionCacheAllowed ? versionCache.get(versionId) : null;
                    if (versionCacheAllowed && cached != null && Objects.equals(cached.metadata(), metadata)) {
                        result.put(versionId, copyVersion(cached.version()));
                    } else {
                        misses.add(versionId);
                    }
                }
            }
            if (misses.isEmpty()) {
                return result;
            }
            Map<Long, RightHandSkillVersion> loadedById = versionMapper.selectBatchIds(misses).stream()
                    .collect(Collectors.toMap(RightHandSkillVersion::getId, version -> version));
            Map<Long, CachedVersion> snapshots = new LinkedHashMap<>();
            for (Long versionId : misses) {
                RightHandSkillVersion loaded = loadedById.get(versionId);
                VersionMetadata metadata = metadataById.get(versionId);
                if (loaded == null || !Objects.equals(metadata, VersionMetadata.from(loaded))) {
                    retryIds.add(versionId);
                    continue;
                }
                RightHandSkillVersion snapshot = copyVersion(loaded);
                result.put(versionId, copyVersion(snapshot));
                if (cacheableVersionIds.contains(versionId)) {
                    snapshots.put(versionId, new CachedVersion(metadata, snapshot, versionSizeBytes(loaded)));
                }
            }
            synchronized (databaseCacheLock) {
                if (cacheAllowed && observedGeneration == databaseCacheGeneration) {
                    snapshots.forEach(this::putCachedVersion);
                }
            }
        } finally {
            for (int index = loadLocks.size() - 1; index >= 0; index--) {
                loadLocks.get(index).unlock();
            }
        }
        for (Long retryId : retryIds) {
            RightHandSkillVersion retried = loadVersion(retryId);
            if (retried != null) {
                result.put(retryId, retried);
            }
        }
        return result;
    }

    public void refreshAfterCommit(Long skillId, Long versionId) {
        if (skillId == null && versionId == null) {
            return;
        }
        Runnable refresh = () -> {
            try {
                invalidateCaches(skillId, versionId);
                if (skillId != null) {
                    RightHandSkill identity = skillMapper.selectById(skillId);
                    if (identity != null) diskMirror.evictSkill(identity);
                }
            } catch (RuntimeException error) {
                log.error(
                        Messages.get(
                                "log.application_core.skill.service.skill_package_resource_loader.2",
                                skillId,
                                versionId),
                        error);
            }
        };
        try {
            if (TransactionSynchronizationManager.isActualTransactionActive()) {
                if (!TransactionSynchronizationManager.isSynchronizationActive()) {
                    log.warn(Messages.get(
                            "log.application_core.skill.service.skill_package_resource_loader.3", skillId, versionId));
                    return;
                }
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        refresh.run();
                    }
                });
                return;
            }
            refresh.run();
        } catch (RuntimeException error) {
            log.error(
                    Messages.get(
                            "log.application_core.skill.service.skill_package_resource_loader.4", skillId, versionId),
                    error);
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void warmCurrentVersions() {
        diskMirror.resetAtStartup();
        int scanned = 0;
        int skipped = 0;
        int failed = 0;
        long lastSkillId = 0L;
        Map<String, RightHandSkillVersion> packages = new LinkedHashMap<>();
        Map<String, RightHandSkill> identities = new LinkedHashMap<>();
        while (packages.size() < MAX_DATABASE_VERSIONS && scanned < MAX_STARTUP_SCANNED_SKILLS) {
            int limit = Math.min(STARTUP_PAGE_SIZE, MAX_STARTUP_SCANNED_SKILLS - scanned);
            List<RightHandSkill> page;
            try {
                page = skillMapper.selectList(Wrappers.<RightHandSkill>lambdaQuery()
                        .select(
                                RightHandSkill::getId,
                                RightHandSkill::getSkillCode,
                                RightHandSkill::getCurrentVersionId,
                                RightHandSkill::getOwnerType,
                                RightHandSkill::getOwnerUserId,
                                RightHandSkill::getVisibility,
                                RightHandSkill::getCacheToDisk)
                        .gt(RightHandSkill::getId, lastSkillId)
                        .isNotNull(RightHandSkill::getCurrentVersionId)
                        .eq(RightHandSkill::getStatus, NORMAL)
                        .eq(RightHandSkill::getDelFlag, NORMAL)
                        .orderByAsc(RightHandSkill::getId)
                        .last("limit " + limit));
            } catch (RuntimeException error) {
                failed++;
                log.warn(Messages.get(
                        "log.application_core.skill.service.skill_package_resource_loader.5",
                        lastSkillId,
                        error.getClass().getSimpleName()));
                break;
            }
            if (page.isEmpty()) {
                break;
            }
            lastSkillId = page.get(page.size() - 1).getId();
            scanned += page.size();
            List<RightHandSkill> warmable = new ArrayList<>();
            for (RightHandSkill skill : page) {
                if ("USER".equals(skill.getOwnerType()) && "PRIVATE".equals(skill.getVisibility())) {
                    skipped++;
                    invalidateCaches(skill.getId(), skill.getCurrentVersionId());
                    diskMirror.evictSkill(skill);
                } else {
                    warmable.add(skill);
                }
            }
            Set<Long> pageVersionIds = warmable.stream()
                    .map(RightHandSkill::getCurrentVersionId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());
            Map<Long, RightHandSkillVersion> loaded;
            try {
                loaded = loadVersions(pageVersionIds);
            } catch (RuntimeException batchError) {
                log.warn(Messages.get(
                        "log.application_core.skill.service.skill_package_resource_loader.6",
                        lastSkillId,
                        batchError.getClass().getSimpleName()));
                loaded = new LinkedHashMap<>();
                for (Long versionId : pageVersionIds) {
                    try {
                        RightHandSkillVersion version = loadVersion(versionId);
                        if (version != null) {
                            loaded.put(versionId, version);
                        }
                    } catch (RuntimeException error) {
                        failed++;
                        log.warn(Messages.get(
                                "log.application_core.skill.service.skill_package_resource_loader.7",
                                versionId,
                                error.getClass().getSimpleName()));
                    }
                }
            }
            for (RightHandSkill skill : warmable) {
                if (packages.size() >= MAX_DATABASE_VERSIONS) {
                    break;
                }
                RightHandSkillVersion version = loaded.get(skill.getCurrentVersionId());
                if (version == null
                        || !Objects.equals(version.getSkillId(), skill.getId())
                        || !PUBLISHED_STATUSES.contains(version.getPublishStatus())
                        || !NORMAL.equals(version.getStatus())
                        || !NORMAL.equals(version.getDelFlag())
                        || packages.containsKey(skill.getSkillCode())) {
                    skipped++;
                    invalidateCaches(skill.getId(), skill.getCurrentVersionId());
                    continue;
                }
                packages.put(skill.getSkillCode(), version);
                identities.put(skill.getSkillCode(), skill);
            }
            if (page.size() < limit) {
                break;
            }
        }
        int warmed = 0;
        if (!packages.isEmpty()) {
            try {
                verifyVersions(packages);
                warmed = packages.size();
            } catch (RuntimeException batchError) {
                log.warn(Messages.get(
                        "log.application_core.skill.service.skill_package_resource_loader.8",
                        packages.size(),
                        batchError.getClass().getSimpleName()));
                for (Map.Entry<String, RightHandSkillVersion> entry : packages.entrySet()) {
                    try {
                        verifyVersionCached(entry.getKey(), entry.getValue());
                        warmed++;
                    } catch (RuntimeException error) {
                        failed++;
                        RightHandSkill skill = identities.get(entry.getKey());
                        invalidateCaches(
                                skill == null ? null : skill.getId(),
                                entry.getValue().getId());
                        log.warn(Messages.get(
                                "log.application_core.skill.service.skill_package_resource_loader.9",
                                entry.getKey(),
                                entry.getValue().getId(),
                                error.getClass().getSimpleName()));
                    }
                }
            }
        }
        log.info(Messages.get(
                "log.application_core.skill.service.skill_package_resource_loader.10",
                warmed,
                skipped,
                failed,
                scanned));
    }

    private VersionMetadata selectVersionMetadata(Long versionId) {
        RightHandSkillVersion metadata = versionMapper
                .selectList(Wrappers.<RightHandSkillVersion>lambdaQuery()
                        .select(
                                RightHandSkillVersion::getId, RightHandSkillVersion::getSkillId,
                                RightHandSkillVersion::getVersionCode, RightHandSkillVersion::getPublishStatus,
                                RightHandSkillVersion::getPackageDigest, RightHandSkillVersion::getStatus,
                                RightHandSkillVersion::getDelFlag, RightHandSkillVersion::getUpdateTime)
                        .eq(RightHandSkillVersion::getId, versionId)
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        return metadata == null ? null : VersionMetadata.from(metadata);
    }

    private Map<Long, VersionMetadata> selectVersionMetadata(List<Long> versionIds) {
        return versionMapper
                .selectList(Wrappers.<RightHandSkillVersion>lambdaQuery()
                        .select(
                                RightHandSkillVersion::getId, RightHandSkillVersion::getSkillId,
                                RightHandSkillVersion::getVersionCode, RightHandSkillVersion::getPublishStatus,
                                RightHandSkillVersion::getPackageDigest, RightHandSkillVersion::getStatus,
                                RightHandSkillVersion::getDelFlag, RightHandSkillVersion::getUpdateTime)
                        .in(RightHandSkillVersion::getId, versionIds))
                .stream()
                .collect(Collectors.toMap(RightHandSkillVersion::getId, VersionMetadata::from));
    }

    private void invalidateVersions(Set<Long> versionIds) {
        if (versionIds == null || versionIds.isEmpty()) {
            return;
        }
        synchronized (databaseCacheLock) {
            databaseCacheGeneration++;
            for (Long versionId : versionIds) {
                CachedVersion version = versionCache.remove(versionId);
                if (version != null) {
                    databaseVersionBytes -= version.sizeBytes();
                }
                DatabasePackage databasePackage = databaseCache.remove(versionId);
                if (databasePackage != null) {
                    databasePackageBytes -= databasePackage.sizeBytes();
                }
            }
        }
    }

    private void invalidateCaches(Long skillId, Long versionId) {
        synchronized (databaseCacheLock) {
            databaseCacheGeneration++;
            Iterator<Map.Entry<Long, CachedVersion>> versions =
                    versionCache.entrySet().iterator();
            while (versions.hasNext()) {
                Map.Entry<Long, CachedVersion> entry = versions.next();
                if (matchesInvalidation(
                        entry.getKey(), entry.getValue().metadata().skillId(), skillId, versionId)) {
                    databaseVersionBytes -= entry.getValue().sizeBytes();
                    versions.remove();
                }
            }
            Iterator<Map.Entry<Long, DatabasePackage>> packages =
                    databaseCache.entrySet().iterator();
            while (packages.hasNext()) {
                Map.Entry<Long, DatabasePackage> entry = packages.next();
                if (matchesInvalidation(entry.getKey(), entry.getValue().skillId(), skillId, versionId)) {
                    databasePackageBytes -= entry.getValue().sizeBytes();
                    packages.remove();
                }
            }
        }
    }

    private boolean matchesInvalidation(Long cachedVersionId, Long cachedSkillId, Long skillId, Long versionId) {
        return (versionId != null && Objects.equals(versionId, cachedVersionId))
                || (skillId != null && Objects.equals(skillId, cachedSkillId));
    }

    private boolean cacheAccessAllowed() {
        return !TransactionSynchronizationManager.isActualTransactionActive()
                || TransactionSynchronizationManager.isCurrentTransactionReadOnly();
    }

    private long cacheGeneration() {
        synchronized (databaseCacheLock) {
            return databaseCacheGeneration;
        }
    }

    private void putCachedVersion(Long versionId, CachedVersion cached) {
        CachedVersion previous = versionCache.remove(versionId);
        if (previous != null) {
            databaseVersionBytes -= previous.sizeBytes();
        }
        if (cached.sizeBytes() > MAX_DATABASE_VERSION_BYTES) {
            return;
        }
        versionCache.put(versionId, cached);
        databaseVersionBytes += cached.sizeBytes();
        Iterator<Map.Entry<Long, CachedVersion>> entries =
                versionCache.entrySet().iterator();
        while ((versionCache.size() > MAX_DATABASE_VERSIONS || databaseVersionBytes > MAX_DATABASE_VERSION_BYTES)
                && entries.hasNext()) {
            Map.Entry<Long, CachedVersion> eldest = entries.next();
            databaseVersionBytes -= eldest.getValue().sizeBytes();
            entries.remove();
        }
    }

    private void putDatabasePackage(Long versionId, DatabasePackage databasePackage) {
        DatabasePackage previous = databaseCache.remove(versionId);
        if (previous != null) {
            databasePackageBytes -= previous.sizeBytes();
        }
        if (databasePackage.sizeBytes() > MAX_DATABASE_PACKAGE_BYTES) {
            return;
        }
        databaseCache.put(versionId, databasePackage);
        databasePackageBytes += databasePackage.sizeBytes();
        Iterator<Map.Entry<Long, DatabasePackage>> entries =
                databaseCache.entrySet().iterator();
        while ((databaseCache.size() > MAX_DATABASE_PACKAGES || databasePackageBytes > MAX_DATABASE_PACKAGE_BYTES)
                && entries.hasNext()) {
            Map.Entry<Long, DatabasePackage> eldest = entries.next();
            databasePackageBytes -= eldest.getValue().sizeBytes();
            entries.remove();
        }
    }

    private long versionSizeBytes(RightHandSkillVersion version) {
        return utf8Size(version.getVersionCode())
                + utf8Size(version.getVisibility())
                + utf8Size(version.getInvocationScope())
                + utf8Size(version.getPublishStatus())
                + utf8Size(version.getExecutorType())
                + utf8Size(version.getModelCode())
                + utf8Size(version.getModelConfigJson())
                + utf8Size(version.getPackageDigest())
                + utf8Size(version.getManifestJson())
                + utf8Size(version.getInputSchemaJson())
                + utf8Size(version.getOutputSchemaJson())
                + utf8Size(version.getSystemPrompt())
                + utf8Size(version.getDefinitionJson())
                + utf8Size(version.getStatus())
                + utf8Size(version.getDelFlag())
                + utf8Size(version.getCreateBy())
                + utf8Size(version.getUpdateBy())
                + utf8Size(version.getRemark());
    }

    private long databasePackageSizeBytes(
            String packageDigest, String versionFingerprint, List<RoutedResource> routes) {
        long bytes = utf8Size(packageDigest) + utf8Size(versionFingerprint);
        for (RoutedResource routed : routes) {
            bytes += utf8Size(JSON.toJSONString(routed.route()))
                    + utf8Size(routed.resource().resourceKey())
                    + utf8Size(routed.resource().digest())
                    + utf8Size(routed.resource().content());
        }
        return bytes;
    }

    private long utf8Size(String value) {
        return value == null ? 0L : value.getBytes(StandardCharsets.UTF_8).length;
    }

    private RightHandSkillVersion copyVersion(RightHandSkillVersion source) {
        RightHandSkillVersion copy = new RightHandSkillVersion();
        copy.setId(source.getId());
        copy.setSkillId(source.getSkillId());
        copy.setVersionCode(source.getVersionCode());
        copy.setVisibility(source.getVisibility());
        copy.setInvocationScope(source.getInvocationScope());
        copy.setPublishStatus(source.getPublishStatus());
        copy.setExecutorType(source.getExecutorType());
        copy.setModelCode(source.getModelCode());
        copy.setModelConfigJson(source.getModelConfigJson());
        copy.setPackageDigest(source.getPackageDigest());
        copy.setManifestJson(source.getManifestJson());
        copy.setInputSchemaJson(source.getInputSchemaJson());
        copy.setOutputSchemaJson(source.getOutputSchemaJson());
        copy.setSystemPrompt(source.getSystemPrompt());
        copy.setDefinitionJson(source.getDefinitionJson());
        copy.setMaxOutputTokens(source.getMaxOutputTokens());
        copy.setContextWindowTokens(source.getContextWindowTokens());
        copy.setSafetyMarginTokens(source.getSafetyMarginTokens());
        copy.setStatus(source.getStatus());
        copy.setDelFlag(source.getDelFlag());
        copy.setCreateBy(source.getCreateBy());
        copy.setCreateTime(copyDate(source.getCreateTime()));
        copy.setUpdateBy(source.getUpdateBy());
        copy.setUpdateTime(copyDate(source.getUpdateTime()));
        copy.setRemark(source.getRemark());
        return copy;
    }

    private Date copyDate(Date value) {
        return value == null ? null : new Date(value.getTime());
    }

    public List<SelectedResource> select(
            String skillCode, RightHandSkillVersion version, String operation, String intent) {
        if (isDatabasePackage(version)) {
            DatabasePackage databasePackage = databasePackage(skillCode, version);
            return select(databasePackage.routes(), operation, intent);
        }
        return select(classpathPackage(skillCode, version).routes(), operation, intent);
    }

    private List<SelectedResource> select(List<RoutedResource> routes, String operation, String intent) {
        String routeText = (StrUtil.blankToDefault(operation, "") + " " + StrUtil.blankToDefault(intent, ""))
                .toLowerCase(Locale.ROOT);
        List<SelectedResource> selected = new ArrayList<>();
        for (RoutedResource routed : routes) {
            if (!matches(routed.route(), operation, routeText)) {
                continue;
            }
            selected.add(routed.resource());
            if (selected.size() >= MAX_SELECTED_RESOURCES) {
                break;
            }
        }
        return List.copyOf(selected);
    }

    public void verifyVersion(String skillCode, RightHandSkillVersion version) {
        if (isDatabasePackage(version)) {
            verifyDatabasePackage(skillCode, version);
            return;
        }
        classpathPackage(skillCode, version);
    }

    public String readPublishedSkillMarkdown(String skillCode, RightHandSkillVersion version) {
        if (isDatabasePackage(version))
            return databasePackage(skillCode, version).skillMarkdown();
        return classpathPackage(skillCode, version).skillMarkdown();
    }

    public String readVerifiedDraftUpgradeSkillMarkdown(String skillCode, RightHandSkillVersion version) {
        if (!isDatabasePackage(version)) {
            return classpathPackage(skillCode, version).skillMarkdown();
        }
        return loadDatabasePackageForDraftUpgrade(skillCode, version).skillMarkdown();
    }

    public void verifyVersionCached(String skillCode, RightHandSkillVersion version) {
        if (isDatabasePackage(version)) {
            databasePackage(skillCode, version);
            return;
        }
        verifyVersion(skillCode, version);
    }

    public void verifyVersionsCached(Map<String, RightHandSkillVersion> versionsBySkillCode) {
        if (versionsBySkillCode == null || versionsBySkillCode.isEmpty()) {
            return;
        }
        versionsBySkillCode.forEach(this::verifyVersionCached);
    }

    public void verifyVersions(Map<String, RightHandSkillVersion> versionsBySkillCode) {
        if (versionsBySkillCode == null || versionsBySkillCode.isEmpty()) {
            return;
        }
        Map<String, RightHandSkillVersion> databaseVersions = new LinkedHashMap<>();
        for (Map.Entry<String, RightHandSkillVersion> entry : versionsBySkillCode.entrySet()) {
            if (!isDatabasePackage(entry.getValue())) {
                verifyVersion(entry.getKey(), entry.getValue());
                continue;
            }
            databaseVersions.put(entry.getKey(), entry.getValue());
        }
        if (databaseVersions.isEmpty()) {
            return;
        }
        long observedGeneration = cacheGeneration();
        Set<Long> versionSkillIds = databaseVersions.values().stream()
                .map(RightHandSkillVersion::getSkillId)
                .collect(Collectors.toSet());
        boolean cacheAllowed = cacheAccessAllowed()
                && sharedCacheAllowedSkillIds(versionSkillIds).containsAll(versionSkillIds);
        Map<Long, DatabasePackage> observedCache = new LinkedHashMap<>();
        if (cacheAllowed) {
            synchronized (databaseCacheLock) {
                databaseVersions.values().stream()
                        .map(RightHandSkillVersion::getId)
                        .distinct()
                        .forEach(versionId -> observedCache.put(versionId, databaseCache.get(versionId)));
            }
        }
        List<ReentrantLock> loadLocks = databaseVersions.values().stream()
                .map(RightHandSkillVersion::getId)
                .map(this::databaseLoadLockIndex)
                .distinct()
                .sorted()
                .map(index -> databaseLoadLocks[index])
                .toList();
        loadLocks.forEach(ReentrantLock::lock);
        try {
            Map<String, RightHandSkillVersion> pending = new LinkedHashMap<>();
            for (Map.Entry<String, RightHandSkillVersion> entry : databaseVersions.entrySet()) {
                if (cacheAllowed) {
                    synchronized (databaseCacheLock) {
                        DatabasePackage cached =
                                databaseCache.get(entry.getValue().getId());
                        if (cached != null
                                && cached != observedCache.get(entry.getValue().getId())) {
                            requireMatchingCache(entry.getKey(), entry.getValue(), cached);
                            continue;
                        }
                    }
                }
                pending.put(entry.getKey(), entry.getValue());
            }
            if (pending.isEmpty()) {
                return;
            }
            Set<Long> versionIds =
                    pending.values().stream().map(RightHandSkillVersion::getId).collect(Collectors.toSet());
            Map<Long, List<RightHandSkillResource>> resourcesByVersion = resourceMapper
                    .selectList(Wrappers.<RightHandSkillResource>lambdaQuery()
                            .select(
                                    RightHandSkillResource::getId, RightHandSkillResource::getSkillVersionId,
                                    RightHandSkillResource::getResourceKey, RightHandSkillResource::getResourceType,
                                    RightHandSkillResource::getObjectKey, RightHandSkillResource::getContentDigest,
                                    RightHandSkillResource::getMimeType, RightHandSkillResource::getSizeBytes,
                                    RightHandSkillResource::getRouteJson, RightHandSkillResource::getContentText,
                                    RightHandSkillResource::getStatus, RightHandSkillResource::getDelFlag)
                            .in(RightHandSkillResource::getSkillVersionId, versionIds)
                            .eq(RightHandSkillResource::getStatus, NORMAL)
                            .eq(RightHandSkillResource::getDelFlag, NORMAL)
                            .orderByAsc(RightHandSkillResource::getSkillVersionId)
                            .orderByAsc(RightHandSkillResource::getId))
                    .stream()
                    .collect(Collectors.groupingBy(RightHandSkillResource::getSkillVersionId));
            Map<Long, List<RightHandSkillRelation>> relationsByVersion = relationMapper
                    .selectList(Wrappers.<RightHandSkillRelation>lambdaQuery()
                            .in(RightHandSkillRelation::getParentVersionId, versionIds)
                            .eq(RightHandSkillRelation::getDelFlag, NORMAL)
                            .orderByAsc(RightHandSkillRelation::getParentVersionId)
                            .orderByAsc(RightHandSkillRelation::getId))
                    .stream()
                    .collect(Collectors.groupingBy(RightHandSkillRelation::getParentVersionId));
            Map<Long, DatabasePackage> loadedPackages = new LinkedHashMap<>();
            for (Map.Entry<String, RightHandSkillVersion> entry : pending.entrySet()) {
                RightHandSkillVersion version = entry.getValue();
                DatabasePackage loaded = buildDatabasePackage(
                        entry.getKey(),
                        version,
                        resourcesByVersion.getOrDefault(version.getId(), List.of()),
                        relationsByVersion.getOrDefault(version.getId(), List.of()),
                        observedGeneration);
                loadedPackages.put(version.getId(), loaded);
            }
            synchronized (databaseCacheLock) {
                if (observedGeneration == databaseCacheGeneration && cacheAllowed) {
                    loadedPackages.forEach(this::putDatabasePackage);
                }
            }
        } finally {
            for (int index = loadLocks.size() - 1; index >= 0; index--) {
                loadLocks.get(index).unlock();
            }
        }
    }

    private DatabasePackage databasePackage(String skillCode, RightHandSkillVersion version) {
        long observedGeneration = cacheGeneration();
        ReentrantLock loadLock = databaseLoadLocks[databaseLoadLockIndex(version.getId())];
        loadLock.lock();
        try {
            boolean cacheAllowed = cacheAccessAllowed() && sharedCacheAllowed(version.getSkillId());
            synchronized (databaseCacheLock) {
                DatabasePackage cached = cacheAllowed ? databaseCache.get(version.getId()) : null;
                if (cacheAllowed && cached != null) {
                    return requireMatchingCache(skillCode, version, cached);
                }
            }
            DatabasePackage loaded = loadDatabasePackage(skillCode, version, observedGeneration);
            synchronized (databaseCacheLock) {
                if (observedGeneration == databaseCacheGeneration && cacheAllowed) {
                    putDatabasePackage(version.getId(), loaded);
                }
            }
            return loaded;
        } finally {
            loadLock.unlock();
        }
    }

    private DatabasePackage verifyDatabasePackage(String skillCode, RightHandSkillVersion version) {
        long observedGeneration = cacheGeneration();
        boolean cacheAllowed = cacheAccessAllowed() && sharedCacheAllowed(version.getSkillId());
        DatabasePackage observed;
        synchronized (databaseCacheLock) {
            observed = cacheAllowed ? databaseCache.get(version.getId()) : null;
        }
        ReentrantLock loadLock = databaseLoadLocks[databaseLoadLockIndex(version.getId())];
        loadLock.lock();
        try {
            synchronized (databaseCacheLock) {
                DatabasePackage refreshed = cacheAllowed ? databaseCache.get(version.getId()) : null;
                if (cacheAllowed && refreshed != null && refreshed != observed) {
                    return requireMatchingCache(skillCode, version, refreshed);
                }
            }
            DatabasePackage loaded = loadDatabasePackage(skillCode, version, observedGeneration);
            synchronized (databaseCacheLock) {
                if (observedGeneration == databaseCacheGeneration && cacheAllowed) {
                    putDatabasePackage(version.getId(), loaded);
                }
            }
            return loaded;
        } finally {
            loadLock.unlock();
        }
    }

    private static ReentrantLock[] createDatabaseLoadLocks() {
        ReentrantLock[] locks = new ReentrantLock[DATABASE_LOCK_STRIPES];
        for (int index = 0; index < locks.length; index++) {
            locks[index] = new ReentrantLock();
        }
        return locks;
    }

    private int databaseLoadLockIndex(Long versionId) {
        return Math.floorMod(Long.hashCode(versionId), DATABASE_LOCK_STRIPES);
    }

    private DatabasePackage requireMatchingCache(
            String skillCode, RightHandSkillVersion version, DatabasePackage cached) {
        if (!Objects.equals(cached.skillId(), version.getSkillId())
                || !Objects.equals(cached.packageDigest(), version.getPackageDigest())
                || !Objects.equals(cached.versionFingerprint(), versionFingerprint(skillCode, version))) {
            log.error(Messages.get(
                    "log.application_core.skill.service.skill_package_resource_loader.11", skillCode, version.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_package_resource_loader.11"));
        }
        return cached;
    }

    public String readPublishedResource(
            String skillCode, RightHandSkillVersion version, RightHandSkillResource resource) {
        if (version == null
                || version.getId() == null
                || resource == null
                || !Objects.equals(version.getId(), resource.getSkillVersionId())) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_package_resource_loader.12"));
        }
        if (isDatabasePackage(version)) {
            return verifiedDatabaseContent(resource);
        }
        ClasspathPackage packageContent = classpathPackage(skillCode, version);
        List<RoutedResource> matches = packageContent.routes().stream()
                .filter(value -> Objects.equals(value.route().getKey(), resource.getResourceKey()))
                .toList();
        if (matches.size() != 1) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_package_resource_loader.13"));
        }
        RoutedResource matched = matches.get(0);
        String expectedObjectKey = "classpath:" + packageContent.logicalBasePath()
                + matched.route().getPath();
        if (!Objects.equals(expectedObjectKey, resource.getObjectKey())
                || !Objects.equals(matched.resource().digest(), resource.getContentDigest())) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_package_resource_loader.14"));
        }
        verifyResourceDigest(resource, matched.resource().content());
        return matched.resource().content();
    }

    private DatabasePackage loadDatabasePackage(
            String skillCode, RightHandSkillVersion version, long observedGeneration) {
        List<RightHandSkillResource> resources =
                resourceMapper.selectList(Wrappers.<RightHandSkillResource>lambdaQuery()
                        .select(
                                RightHandSkillResource::getId, RightHandSkillResource::getSkillVersionId,
                                RightHandSkillResource::getResourceKey, RightHandSkillResource::getResourceType,
                                RightHandSkillResource::getObjectKey, RightHandSkillResource::getContentDigest,
                                RightHandSkillResource::getMimeType, RightHandSkillResource::getSizeBytes,
                                RightHandSkillResource::getRouteJson, RightHandSkillResource::getContentText,
                                RightHandSkillResource::getStatus, RightHandSkillResource::getDelFlag)
                        .eq(RightHandSkillResource::getSkillVersionId, version.getId())
                        .eq(RightHandSkillResource::getStatus, NORMAL)
                        .eq(RightHandSkillResource::getDelFlag, NORMAL)
                        .orderByAsc(RightHandSkillResource::getId));
        List<RightHandSkillRelation> relations =
                relationMapper.selectList(Wrappers.<RightHandSkillRelation>lambdaQuery()
                        .eq(RightHandSkillRelation::getParentVersionId, version.getId())
                        .eq(RightHandSkillRelation::getDelFlag, NORMAL)
                        .orderByAsc(RightHandSkillRelation::getId));
        return buildDatabasePackage(skillCode, version, resources, relations, observedGeneration);
    }

    private DatabasePackage loadDatabasePackageForDraftUpgrade(String skillCode, RightHandSkillVersion version) {
        List<RightHandSkillResource> resources =
                resourceMapper.selectList(Wrappers.<RightHandSkillResource>lambdaQuery()
                        .select(
                                RightHandSkillResource::getId, RightHandSkillResource::getSkillVersionId,
                                RightHandSkillResource::getResourceKey, RightHandSkillResource::getResourceType,
                                RightHandSkillResource::getObjectKey, RightHandSkillResource::getContentDigest,
                                RightHandSkillResource::getMimeType, RightHandSkillResource::getSizeBytes,
                                RightHandSkillResource::getRouteJson, RightHandSkillResource::getContentText,
                                RightHandSkillResource::getStatus, RightHandSkillResource::getDelFlag)
                        .eq(RightHandSkillResource::getSkillVersionId, version.getId())
                        .eq(RightHandSkillResource::getStatus, NORMAL)
                        .eq(RightHandSkillResource::getDelFlag, NORMAL)
                        .orderByAsc(RightHandSkillResource::getId));
        List<RightHandSkillRelation> relations =
                relationMapper.selectList(Wrappers.<RightHandSkillRelation>lambdaQuery()
                        .eq(RightHandSkillRelation::getParentVersionId, version.getId())
                        .eq(RightHandSkillRelation::getDelFlag, NORMAL)
                        .orderByAsc(RightHandSkillRelation::getId));
        return buildDatabasePackage(skillCode, version, resources, relations, cacheGeneration(), true, false);
    }

    private DatabasePackage buildDatabasePackage(
            String skillCode,
            RightHandSkillVersion version,
            List<RightHandSkillResource> resources,
            List<RightHandSkillRelation> relations,
            long observedGeneration) {
        return buildDatabasePackage(skillCode, version, resources, relations, observedGeneration, false, true);
    }

    private DatabasePackage buildDatabasePackage(
            String skillCode,
            RightHandSkillVersion version,
            List<RightHandSkillResource> resources,
            List<RightHandSkillRelation> relations,
            long observedGeneration,
            boolean allowLegacyMissingMaster,
            boolean materializeMirror) {
        String calculated;
        try {
            calculated = SkillPackageDigestCalculator.calculate(skillCode, version, resources, relations);
        } catch (RuntimeException error) {
            log.error(
                    Messages.get(
                            "log.application_core.skill.service.skill_package_resource_loader.12",
                            skillCode,
                            version.getId()),
                    error);
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_package_resource_loader.15"));
        }
        if (!Objects.equals(calculated, version.getPackageDigest())) {
            log.error(Messages.get(
                    "log.application_core.skill.service.skill_package_resource_loader.13",
                    skillCode,
                    version.getId(),
                    version.getPackageDigest(),
                    calculated));
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_package_resource_loader.11"));
        }
        List<RightHandSkillResource> masters = resources.stream()
                .filter(resource -> "__skill_md".equals(resource.getResourceKey()))
                .toList();
        if (masters.size() > 1)
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_package_resource_loader.16"));
        String skillMarkdown = masters.isEmpty()
                ? legacyDatabaseSkillMarkdownOrNull(skillCode, version, resources)
                : verifiedDatabaseContent(masters.get(0));
        if (skillMarkdown == null) {
            JSONObject manifest;
            try {
                manifest = JSON.parseObject(version.getManifestJson());
            } catch (RuntimeException invalid) {
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.skill_package_resource_loader.17"));
            }
            if (manifest != null
                    && SkillPackageDigestCalculator.ALGORITHM_V3.equals(manifest.getString("digestAlgorithm"))
                    && (!allowLegacyMissingMaster
                            || !legacyV3DatabasePackageWithoutMaster(skillCode, version, manifest))) {
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.skill_package_resource_loader.18"));
            }
        }
        Set<String> logicalPaths = new HashSet<>();
        List<RoutedResource> routes = new ArrayList<>();
        for (RightHandSkillResource resource : resources) {
            if ("__skill_md".equals(resource.getResourceKey())) continue;
            ResourceRoute route;
            try {
                route = StrUtil.isBlank(resource.getRouteJson())
                        ? new ResourceRoute()
                        : JSON.parseObject(resource.getRouteJson(), ResourceRoute.class);
            } catch (RuntimeException error) {
                log.error(
                        Messages.get(
                                "log.application_core.skill.service.skill_package_resource_loader.14",
                                version.getId(),
                                resource.getResourceKey()),
                        error);
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.skill_package_resource_loader.19"));
            }
            if (route == null) {
                route = new ResourceRoute();
            }
            route.setKey(resource.getResourceKey());
            route.setDigest(resource.getContentDigest());
            String logicalPath = logicalPath(resource);
            if (!logicalPaths.add(logicalPath)) {
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.skill_package_resource_loader.20"));
            }
            route.setPath(logicalPath);
            String content = verifiedDatabaseContent(resource);
            routes.add(new RoutedResource(
                    route, new SelectedResource(resource.getResourceKey(), resource.getContentDigest(), content)));
        }
        List<RoutedResource> immutableRoutes = List.copyOf(routes);
        String fingerprint = versionFingerprint(skillCode, version);
        RightHandSkill identity = materializeMirror ? selectIdentityById(version.getSkillId()) : null;
        if (identity != null && Objects.equals(identity.getSkillCode(), skillCode)) {
            Map<String, String> files = new LinkedHashMap<>();
            files.put("right-hand-skill.json", version.getManifestJson());
            files.put("system_prompt.md", version.getSystemPrompt());
            for (RoutedResource routed : immutableRoutes) {
                files.put(routed.route().getPath(), routed.resource().content());
            }
            if (skillMarkdown != null) files.putIfAbsent("SKILL.md", skillMarkdown);
            diskMirror.materialize(identity, version, Map.copyOf(files), () -> cacheGeneration() == observedGeneration);
        }
        return new DatabasePackage(
                version.getSkillId(),
                version.getPackageDigest(),
                fingerprint,
                skillMarkdown,
                immutableRoutes,
                databasePackageSizeBytes(version.getPackageDigest(), fingerprint, immutableRoutes)
                        + utf8Size(skillMarkdown));
    }

    private boolean legacyV3DatabasePackageWithoutMaster(
            String skillCode, RightHandSkillVersion version, JSONObject manifest) {
        return "2".equals(manifest.getString("formatVersion"))
                && DATABASE_SOURCE.equalsIgnoreCase(manifest.getString("source"))
                && SkillPackageDigestCalculator.ALGORITHM_V3.equals(manifest.getString("digestAlgorithm"))
                && Objects.equals(skillCode, manifest.getString("code"))
                && Objects.equals(version.getVersionCode(), manifest.getString("version"))
                && Objects.equals(version.getInvocationScope(), manifest.getString("invocationScope"))
                && manifest.getJSONArray("resources") != null
                && !manifest.containsKey("files");
    }

    private String versionFingerprint(String skillCode, RightHandSkillVersion version) {
        Map<String, Object> basis = new LinkedHashMap<>();
        basis.put("skillCode", skillCode);
        basis.put("versionCode", version.getVersionCode());
        basis.put("visibility", version.getVisibility());
        basis.put("invocationScope", version.getInvocationScope());
        basis.put("executorType", version.getExecutorType());
        basis.put("modelCode", version.getModelCode());
        basis.put("modelConfigJson", value(version.getModelConfigJson()));
        basis.put("packageDigest", version.getPackageDigest());
        basis.put("manifestDigest", SecureUtil.sha256(value(version.getManifestJson())));
        basis.put("skillId", version.getSkillId());
        basis.put("publishStatus", version.getPublishStatus());
        basis.put("status", version.getStatus());
        basis.put("delFlag", version.getDelFlag());
        basis.put("systemPromptDigest", SecureUtil.sha256(value(version.getSystemPrompt())));
        basis.put("inputSchemaDigest", SecureUtil.sha256(value(version.getInputSchemaJson())));
        basis.put("outputSchemaDigest", SecureUtil.sha256(value(version.getOutputSchemaJson())));
        basis.put("definitionDigest", SecureUtil.sha256(value(version.getDefinitionJson())));
        basis.put("maxOutputTokens", version.getMaxOutputTokens());
        basis.put("contextWindowTokens", version.getContextWindowTokens());
        basis.put("safetyMarginTokens", version.getSafetyMarginTokens());
        return SecureUtil.sha256(JSON.toJSONString(basis));
    }

    private String value(String source) {
        return source == null ? "" : source;
    }

    private String verifiedDatabaseContent(RightHandSkillResource resource) {
        if (StrUtil.isBlank(resource.getObjectKey())) {
            log.error(Messages.get(
                    "log.application_core.skill.service.skill_package_resource_loader.15",
                    resource.getSkillVersionId(),
                    resource.getResourceKey()));
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_package_resource_loader.21"));
        }
        String content = resource.getContentText();
        if (content == null && inheritedScreenplayClasspathResource(resource.getObjectKey())) {
            content = inheritedArchiveContent(resource);
            if (content == null) {
                try {
                    content = read(resource.getObjectKey().substring("classpath:".length()));
                } catch (IOException error) {
                    log.error(
                            "Skill inherited resource is missing, versionId={}, resourceKey={}",
                            resource.getSkillVersionId(),
                            resource.getResourceKey(),
                            error);
                    throw new ServiceException(
                            Messages.get("error.application_core.skill.service.skill_package_resource_loader.22"));
                }
            }
        }
        if (content != null
                && !resource.getObjectKey().startsWith("database:")
                && !resource.getObjectKey().startsWith("classpath:")) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_package_resource_loader.21"));
        }
        if (content == null) {
            log.error(Messages.get(
                    "log.application_core.skill.service.skill_package_resource_loader.16",
                    resource.getSkillVersionId(),
                    resource.getResourceKey()));
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_package_resource_loader.22"));
        }
        verifyResourceDigest(resource, content);
        return content;
    }

    private boolean inheritedScreenplayClasspathResource(String objectKey) {
        return objectKey != null
                && objectKey.matches("classpath:skills/(?:screenplay|screenplay_write|screenplay_review)/"
                        + "[0-9]+\\.[0-9]+\\.[0-9]+/references/[a-z0-9-]+\\.md");
    }

    private void verifyResourceDigest(RightHandSkillResource resource, String content) {
        String digest = SecureUtil.sha256(content);
        if (!Objects.equals(digest, resource.getContentDigest())
                || !Objects.equals((long) content.getBytes(StandardCharsets.UTF_8).length, resource.getSizeBytes())) {
            log.error(Messages.get(
                    "log.application_core.skill.service.skill_package_resource_loader.17",
                    resource.getSkillVersionId(),
                    resource.getResourceKey()));
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_package_resource_loader.23"));
        }
    }

    public boolean isDatabasePackage(RightHandSkillVersion version) {
        if (version == null || version.getId() == null || StrUtil.isBlank(version.getManifestJson())) {
            return false;
        }
        try {
            return DATABASE_SOURCE.equalsIgnoreCase(
                    JSON.parseObject(version.getManifestJson()).getString("source"));
        } catch (RuntimeException error) {
            log.error(
                    Messages.get(
                            "log.application_core.skill.service.skill_package_resource_loader.18",
                            version.getId(),
                            version.getManifestJson().length()),
                    error);
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_package_resource_loader.17"));
        }
    }

    private boolean matches(ResourceRoute route, String operation, String routeText) {
        if (Boolean.TRUE.equals(route.getAlways())) {
            return true;
        }
        if (route.getOperations() != null
                && route.getOperations().stream()
                        .anyMatch(value -> value.equalsIgnoreCase(StrUtil.blankToDefault(operation, "")))) {
            return true;
        }
        return route.getKeywords() != null
                && route.getKeywords().stream()
                        .map(value -> value.toLowerCase(Locale.ROOT))
                        .anyMatch(routeText::contains);
    }

    private ClasspathPackage classpathPackage(String skillCode, RightHandSkillVersion version) {
        if (version == null || StrUtil.isBlank(version.getVersionCode())) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_package_resource_loader.24"));
        }
        validateIdentitySegment(skillCode, "Skill编码无效");
        validateIdentitySegment(version.getVersionCode(), "Skill版本无效");
        String packageDigest = version.getPackageDigest();
        if (StrUtil.isBlank(packageDigest) || !SHA256.matcher(packageDigest).matches()) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_package_resource_loader.25"));
        }
        ClasspathPackage packageContent =
                classpathPackageCache.computeIfAbsent(packageDigest, ignored -> loadVersionPackage(skillCode, version));
        if (!Objects.equals(packageContent.packageDigest(), packageDigest)
                || !Objects.equals(packageContent.manifest().getCode(), skillCode)
                || !Objects.equals(packageContent.manifest().getVersion(), version.getVersionCode())
                || !Objects.equals(packageContent.manifest().getSystemPrompt(), version.getSystemPrompt())
                || !Objects.equals(
                        packageContent.logicalBasePath(), standardBase(skillCode, version.getVersionCode()))) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_package_resource_loader.26"));
        }
        return packageContent;
    }

    private ClasspathPackage loadVersionPackage(String skillCode, RightHandSkillVersion version) {
        String digest = version.getPackageDigest();
        String logicalBasePath = standardBase(skillCode, version.getVersionCode());
        Resource archiveManifest = new ClassPathResource(ARCHIVE_ROOT + digest + "/right-hand-skill.json");
        Resource manifest = archiveManifest.exists()
                ? archiveManifest
                : new ClassPathResource(logicalBasePath + "right-hand-skill.json");
        return loadCompletePackage(manifest, digest, logicalBasePath);
    }

    private ClasspathPackage loadCompletePackage(
            Resource manifestResource, String expectedDigest, String logicalBasePath) {
        try {
            String manifestContent = read(manifestResource);
            PackageManifest manifest = JSON.parseObject(manifestContent, PackageManifest.class);
            if (manifest == null
                    || StrUtil.isBlank(manifest.getCode())
                    || StrUtil.isBlank(manifest.getVersion())
                    || manifest.getResources() == null) {
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.skill_package_resource_loader.17"));
            }
            validateIdentitySegment(manifest.getCode(), "Skill包编码无效");
            validateIdentitySegment(manifest.getVersion(), "Skill包版本无效");
            String effectiveLogicalBase =
                    logicalBasePath == null ? standardBase(manifest.getCode(), manifest.getVersion()) : logicalBasePath;
            if (!Objects.equals(effectiveLogicalBase, standardBase(manifest.getCode(), manifest.getVersion()))) {
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.skill_package_resource_loader.27"));
            }

            Set<String> keys = new HashSet<>();
            Set<String> paths = new HashSet<>();
            paths.add("right-hand-skill.json");
            paths.add("SKILL.md");
            List<RoutedResource> routes = new ArrayList<>();
            for (ResourceRoute route : manifest.getResources()) {
                if (route == null
                        || StrUtil.isBlank(route.getKey())
                        || StrUtil.isBlank(route.getDigest())
                        || !keys.add(route.getKey())
                        || !safeRelativePath(route.getPath())
                        || !paths.add(route.getPath())) {
                    throw new ServiceException(
                            Messages.get("error.application_core.skill.service.skill_package_resource_loader.28"));
                }
                String content = read(manifestResource.createRelative(route.getPath()));
                String digest = SecureUtil.sha256(content);
                if (!route.getDigest().equalsIgnoreCase(digest)) {
                    throw new ServiceException(
                            Messages.get("error.application_core.skill.service.skill_package_resource_loader.23"));
                }
                routes.add(new RoutedResource(route, new SelectedResource(route.getKey(), digest, content)));
            }

            String skillMarkdown = read(manifestResource.createRelative("SKILL.md"));
            String skillDigest = SecureUtil.sha256(skillMarkdown);
            String manifestDigest = SecureUtil.sha256(manifestContent);
            String resourceLock = manifest.getResources().stream()
                    .sorted(Comparator.comparing(ResourceRoute::getKey))
                    .map(value -> value.getKey() + ":" + value.getDigest())
                    .collect(Collectors.joining(","));
            String basis = "right-hand-package-v1|" + manifest.getCode() + "|" + manifest.getVersion() + "|skill="
                    + skillDigest + "|manifest=" + manifestDigest + "|resources=" + resourceLock;
            String calculated = SecureUtil.sha256(basis);
            if (!Objects.equals(calculated, expectedDigest)) {
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.skill_package_resource_loader.11"));
            }
            manifest.setCalculatedPackageDigest(calculated);
            return new ClasspathPackage(calculated, effectiveLogicalBase, manifest, skillMarkdown, List.copyOf(routes));
        } catch (IOException | RuntimeException error) {
            log.error("Skill classpath package loading failed, resource={}", manifestResource.getDescription(), error);
            if (error instanceof ServiceException serviceException) {
                throw serviceException;
            }
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_package_resource_loader.29"));
        }
    }

    private String inheritedArchiveContent(RightHandSkillResource resource) {
        if (StrUtil.isBlank(resource.getResourceKey())
                || StrUtil.isBlank(resource.getContentDigest())
                || !SHA256.matcher(resource.getContentDigest()).matches()
                || resource.getSizeBytes() == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_package_resource_loader.30"));
        }
        InheritedResourceIdentity identity = new InheritedResourceIdentity(
                resource.getObjectKey(),
                resource.getResourceKey(),
                resource.getContentDigest(),
                resource.getSizeBytes());
        List<ArchiveResource> matches = archiveCatalog().inheritedResources().getOrDefault(identity, List.of());
        if (matches.isEmpty()) return null;
        String content = matches.get(0).resource().content();
        for (int index = 1; index < matches.size(); index++) {
            if (!Objects.equals(content, matches.get(index).resource().content())) {
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.skill_package_resource_loader.31"));
            }
        }
        return content;
    }

    private ArchiveCatalog archiveCatalog() {
        ArchiveCatalog cached = archiveCatalog;
        if (cached != null) {
            return cached;
        }
        synchronized (archiveCatalogLock) {
            if (archiveCatalog == null) {
                archiveCatalog = loadArchiveCatalog();
            }
            return archiveCatalog;
        }
    }

    private ArchiveCatalog loadArchiveCatalog() {
        try {
            Resource[] manifests = new PathMatchingResourcePatternResolver()
                    .getResources("classpath*:" + ARCHIVE_ROOT + "*/right-hand-skill.json");
            Map<InheritedResourceIdentity, List<ArchiveResource>> inherited = new HashMap<>();
            Set<String> locations = new HashSet<>();
            Set<String> packageDigests = new HashSet<>();
            for (Resource manifestResource : manifests) {
                String location = manifestResource.getURL().toExternalForm();
                if (!locations.add(location)) {
                    continue;
                }
                String packageDigest = archiveDigest(location);
                if (!packageDigests.add(packageDigest)) {
                    throw new ServiceException(
                            Messages.get("error.application_core.skill.service.skill_package_resource_loader.32"));
                }
                ClasspathPackage packageContent = loadCompletePackage(manifestResource, packageDigest, null);
                ClasspathPackage existing = classpathPackageCache.putIfAbsent(packageDigest, packageContent);
                if (existing != null
                        && (!Objects.equals(
                                        existing.manifest().getCode(),
                                        packageContent.manifest().getCode())
                                || !Objects.equals(
                                        existing.manifest().getVersion(),
                                        packageContent.manifest().getVersion()))) {
                    throw new ServiceException(
                            Messages.get("error.application_core.skill.service.skill_package_resource_loader.33"));
                }
                for (RoutedResource routed : packageContent.routes()) {
                    String objectKey = "classpath:" + packageContent.logicalBasePath()
                            + routed.route().getPath();
                    long size = routed.resource().content().getBytes(StandardCharsets.UTF_8).length;
                    InheritedResourceIdentity identity = new InheritedResourceIdentity(
                            objectKey,
                            routed.resource().resourceKey(),
                            routed.resource().digest(),
                            size);
                    inherited
                            .computeIfAbsent(identity, ignored -> new ArrayList<>())
                            .add(new ArchiveResource(packageDigest, routed.resource()));
                }
            }
            Map<InheritedResourceIdentity, List<ArchiveResource>> immutable = new HashMap<>();
            inherited.forEach((key, value) -> immutable.put(key, List.copyOf(value)));
            return new ArchiveCatalog(Map.copyOf(immutable));
        } catch (IOException | RuntimeException error) {
            log.error("Skill archive catalog loading failed", error);
            if (error instanceof ServiceException serviceException) {
                throw serviceException;
            }
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_package_resource_loader.34"));
        }
    }

    private String archiveDigest(String location) {
        Matcher matcher = ARCHIVE_MANIFEST_URL.matcher(location.replace('\\', '/'));
        if (!matcher.matches()) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_package_resource_loader.35"));
        }
        return matcher.group(1);
    }

    private boolean safeRelativePath(String path) {
        if (StrUtil.isBlank(path) || path.startsWith("/") || path.contains("\\")) {
            return false;
        }
        String[] segments = path.split("/", -1);
        for (String segment : segments) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) {
                return false;
            }
        }
        return path.chars().noneMatch(value -> value < 0x20 || value == 0x7f);
    }

    private String legacyDatabaseSkillMarkdownOrNull(
            String skillCode, RightHandSkillVersion version, List<RightHandSkillResource> resources) {
        Set<String> roots = resources.stream()
                .map(RightHandSkillResource::getObjectKey)
                .filter(Objects::nonNull)
                .filter(key -> key.startsWith("classpath:skills/" + skillCode + "/"))
                .map(key -> {
                    int references = key.indexOf("references/");
                    return references < 0 ? null : key.substring("classpath:".length(), references);
                })
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (roots.size() == 1) {
            try {
                return read(roots.iterator().next() + "SKILL.md");
            } catch (IOException error) {
                log.warn(Messages.get(
                        "log.application_core.skill.service.skill_package_resource_loader.19",
                        skillCode,
                        version.getId()));
            }
        }
        return null;
    }

    private boolean sharedCacheAllowed(Long skillId) {
        RightHandSkill identity = selectIdentityById(skillId);
        return identity != null
                && ("PLATFORM".equals(identity.getOwnerType())
                        || ("USER".equals(identity.getOwnerType()) && "PUBLIC".equals(identity.getVisibility())));
    }

    private Set<Long> sharedCacheAllowedSkillIds(Set<Long> skillIds) {
        if (skillIds == null || skillIds.isEmpty()) return Set.of();
        return skillMapper
                .selectList(Wrappers.<RightHandSkill>lambdaQuery()
                        .select(RightHandSkill::getId, RightHandSkill::getOwnerType, RightHandSkill::getVisibility)
                        .in(RightHandSkill::getId, skillIds))
                .stream()
                .filter(identity -> "PLATFORM".equals(identity.getOwnerType())
                        || ("USER".equals(identity.getOwnerType()) && "PUBLIC".equals(identity.getVisibility())))
                .map(RightHandSkill::getId)
                .collect(Collectors.toSet());
    }

    private RightHandSkill selectIdentityById(Long skillId) {
        if (skillId == null) return null;
        return skillMapper
                .selectList(
                        identityProjection().eq(RightHandSkill::getId, skillId).last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
    }

    private RightHandSkill selectIdentityByCode(String skillCode) {
        if (StrUtil.isBlank(skillCode)) return null;
        return skillMapper
                .selectList(identityProjection()
                        .eq(RightHandSkill::getSkillCode, skillCode)
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
    }

    private LambdaQueryWrapper<RightHandSkill> identityProjection() {
        return Wrappers.<RightHandSkill>lambdaQuery()
                .select(
                        RightHandSkill::getId,
                        RightHandSkill::getSkillCode,
                        RightHandSkill::getOwnerType,
                        RightHandSkill::getOwnerUserId,
                        RightHandSkill::getVisibility,
                        RightHandSkill::getCacheToDisk,
                        RightHandSkill::getInvocationScope,
                        RightHandSkill::getCurrentVersionId,
                        RightHandSkill::getExecutorType,
                        RightHandSkill::getStatus,
                        RightHandSkill::getDelFlag);
    }

    private String logicalPath(RightHandSkillResource resource) {
        if ("__skill_md".equals(resource.getResourceKey())) return "SKILL.md";
        String objectKey = resource.getObjectKey();
        int index = objectKey == null ? -1 : objectKey.indexOf("references/");
        String path;
        if (index < 0) {
            String key = resource.getResourceKey();
            if (StrUtil.isBlank(key))
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.skill_package_disk_mirror.3"));
            path = "references/" + key + (key.contains(".") ? "" : ".md");
        } else {
            path = objectKey.substring(index);
        }
        if (!safeRelativePath(path))
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_package_disk_mirror.3"));
        return path;
    }

    private String verifiedMirrorOrValue(
            RightHandSkill skill, RightHandSkillVersion version, String path, String databaseValue) {
        String mirrorValue = diskMirror.read(skill, version, path).orElse(null);
        return mirrorValue != null
                        && Objects.equals(SecureUtil.sha256(mirrorValue), SecureUtil.sha256(value(databaseValue)))
                ? mirrorValue
                : databaseValue;
    }

    private RightHandSkill copySkill(RightHandSkill source) {
        RightHandSkill copy = new RightHandSkill();
        copy.setId(source.getId());
        copy.setSkillCode(source.getSkillCode());
        copy.setOwnerType(source.getOwnerType());
        copy.setOwnerUserId(source.getOwnerUserId());
        copy.setVisibility(source.getVisibility());
        copy.setCacheToDisk(source.getCacheToDisk());
        copy.setInvocationScope(source.getInvocationScope());
        copy.setCurrentVersionId(source.getCurrentVersionId());
        copy.setExecutorType(source.getExecutorType());
        copy.setStatus(source.getStatus());
        copy.setDelFlag(source.getDelFlag());
        return copy;
    }

    private void validateIdentitySegment(String value, String message) {
        if (StrUtil.isBlank(value)
                || value.contains("/")
                || value.contains("\\")
                || ".".equals(value)
                || "..".equals(value)
                || value.contains("@")) {
            throw new ServiceException(message);
        }
    }

    private String standardBase(String skillCode, String versionCode) {
        return STANDARD_ROOT + skillCode + "/" + versionCode + "/";
    }

    private String read(String path) throws IOException {
        return read(new ClassPathResource(path));
    }

    private String read(Resource resource) throws IOException {
        try (InputStream input = resource.getInputStream()) {
            byte[] bytes = input.readAllBytes();
            return StandardCharsets.UTF_8
                    .newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        }
    }

    public record SelectedResource(String resourceKey, String digest, String content) {}

    public record AuthorizedPackage(RightHandSkill skill, RightHandSkillVersion version) {}

    @Data
    private static class PackageManifest {
        private String code;
        private String version;
        private String systemPrompt;
        private String calculatedPackageDigest;
        private List<ResourceRoute> resources;
    }

    @Data
    private static class ResourceRoute {
        private String key;
        private String path;
        private String digest;
        private Boolean always;
        private List<String> operations;
        private List<String> keywords;
    }

    private record RoutedResource(ResourceRoute route, SelectedResource resource) {}

    private record ClasspathPackage(
            String packageDigest,
            String logicalBasePath,
            PackageManifest manifest,
            String skillMarkdown,
            List<RoutedResource> routes) {}

    private record InheritedResourceIdentity(
            String objectKey, String resourceKey, String contentDigest, long sizeBytes) {}

    private record ArchiveResource(String packageDigest, SelectedResource resource) {}

    private record ArchiveCatalog(Map<InheritedResourceIdentity, List<ArchiveResource>> inheritedResources) {}

    private record VersionMetadata(
            Long id,
            Long skillId,
            String versionCode,
            String publishStatus,
            String packageDigest,
            String status,
            String delFlag,
            Long updateTimeMillis) {
        private static VersionMetadata from(RightHandSkillVersion version) {
            return new VersionMetadata(
                    version.getId(),
                    version.getSkillId(),
                    version.getVersionCode(),
                    version.getPublishStatus(),
                    version.getPackageDigest(),
                    version.getStatus(),
                    version.getDelFlag(),
                    version.getUpdateTime() == null
                            ? null
                            : version.getUpdateTime().getTime());
        }
    }

    private record CachedVersion(VersionMetadata metadata, RightHandSkillVersion version, long sizeBytes) {}

    private record DatabasePackage(
            Long skillId,
            String packageDigest,
            String versionFingerprint,
            String skillMarkdown,
            List<RoutedResource> routes,
            long sizeBytes) {}
}
