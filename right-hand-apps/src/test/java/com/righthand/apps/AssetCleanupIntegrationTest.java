package com.righthand.apps;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.apps.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.asset.service.cleanup.AssetCleanupResult;
import com.righthand.asset.service.cleanup.AssetCleanupScheduler;
import com.righthand.asset.service.cleanup.AssetCleanupService;
import com.righthand.asset.service.asset.AssetService;
import com.righthand.asset.service.asset.AssetView;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AssetCleanupIntegrationTest {
    private static final long ORPHAN_GRACE_SECONDS = 3600L;
    private static final long RESTORE_GRACE_SECONDS = 3600L;
    private static final int CLEANUP_BATCH_SIZE = 2;
    private static final Path STORAGE_ROOT = createStorageRoot();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AssetService assetService;

    @Autowired
    private AssetCleanupService cleanupService;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private Clock clock;

    private long ownerUserId;

    @DynamicPropertySource
    static void assetProperties(DynamicPropertyRegistry registry) {
        registry.add(
                "spring.datasource.url",
                () -> "jdbc:h2:mem:right_hand_asset_cleanup;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        registry.add("right-hand.asset.storage-root", () -> STORAGE_ROOT.toString());
        registry.add("right-hand.asset.cleanup-batch-size", () -> String.valueOf(CLEANUP_BATCH_SIZE));
        registry.add("right-hand.asset.orphan-grace-seconds", () -> String.valueOf(ORPHAN_GRACE_SECONDS));
        registry.add("right-hand.asset.restore-grace-seconds", () -> String.valueOf(RESTORE_GRACE_SECONDS));
    }

    @BeforeEach
    void resetState() throws Exception {
        jdbcTemplate.update("delete from rh_asset");
        jdbcTemplate.update("delete from rh_asset_cleanup_cursor");
        clearStorageRoot();
        ownerUserId = createOwnerId();
    }

    @AfterAll
    static void removeStorageRoot() throws IOException {
        if (!Files.exists(STORAGE_ROOT)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(STORAGE_ROOT)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }

    @Test
    void softDeletedAssetWithResidualStorageKeyIsCleanedAndKeepsResultMetadata() throws Exception {
        String storageKey = UUID.randomUUID().toString();
        String url = uniqueUrl("cleaned");
        Instant deletedAt = expiredDeletedAt(3600);
        long assetId = insertAsset(url, storageKey, deletedAt);
        writeStoredFile(storageKey, "stored-content");
        Object deletedAtBefore = deletedAtValue(assetId);

        AssetCleanupResult result = cleanupService.cleanup();

        assertThat(result.cleanedAssets()).isEqualTo(1);
        assertThat(result.failedAssets()).isZero();
        assertThat(result.deletedOrphanFiles()).isZero();
        assertThat(Files.exists(storedPath(storageKey))).isFalse();
        Map<String, Object> row = assetRow(assetId);
        assertThat(row.get("storage_key")).isNull();
        assertThat(row.get("content_type")).isNull();
        assertThat(row.get("size_bytes")).isNull();
        assertThat(row.get("sha256")).isNull();
        assertThat(row.get("url")).isEqualTo(url);
        assertThat(row.get("content_purged_at")).isNotNull();
        assertThat(deletedAtValue(assetId)).isEqualTo(deletedAtBefore);
        assertThat(cursorNextId()).isZero();

        AssetView view = assetService.getAsset(assetId);
        assertThat(view.url()).isEqualTo(url);
        assertThat(view.hasLocalContent()).isFalse();
        assertThat(view.contentType()).isNull();
        assertThat(view.sizeBytes()).isNull();
        assertThat(view.sha256()).isNull();

        AssetCleanupResult secondRun = cleanupService.cleanup();
        assertThat(secondRun.cleanedAssets()).isZero();
        assertThat(secondRun.failedAssets()).isZero();
    }

    @Test
    void failedStoredContentDeletionRetainsStorageKeyAndIsRetriedAfterCursorWraps() throws Exception {
        String blockedKey = UUID.randomUUID().toString();
        String retryableKey = UUID.randomUUID().toString();
        long blockedAssetId = insertAsset(
                uniqueUrl("blocked"), blockedKey, expiredDeletedAt(7200));
        long retryableAssetId = insertAsset(
                uniqueUrl("retryable"), retryableKey, expiredDeletedAt(3600));
        Path blockedPath = storedPath(blockedKey);
        Files.createDirectories(blockedPath);
        Files.writeString(blockedPath.resolve("blocker.txt"), "block deletion");
        writeStoredFile(retryableKey, "retryable-content");
        Object blockedDeletedAt = deletedAtValue(blockedAssetId);

        AssetCleanupResult firstRun = cleanupService.cleanup();

        assertThat(firstRun.cleanedAssets()).isEqualTo(1);
        assertThat(firstRun.failedAssets()).isEqualTo(1);
        assertThat(firstRun.deletedOrphanFiles()).isZero();
        assertThat(storageKeyOf(retryableAssetId)).isNull();
        assertThat(Files.exists(storedPath(retryableKey))).isFalse();
        assertThat(Files.isDirectory(blockedPath)).isTrue();
        assertThat(storageKeyOf(blockedAssetId)).isEqualTo(blockedKey);
        assertThat(assetRow(blockedAssetId).get("content_type")).isEqualTo("image/png");
        assertThat(assetRow(blockedAssetId).get("content_purged_at")).isNull();
        assertThat(deletedAtValue(blockedAssetId)).isEqualTo(blockedDeletedAt);
        assertThat(cursorNextId()).isEqualTo(retryableAssetId);

        Files.delete(blockedPath.resolve("blocker.txt"));
        Files.delete(blockedPath);
        AssetCleanupResult wrapRun = cleanupService.cleanup();

        assertThat(wrapRun.cleanedAssets()).isZero();
        assertThat(wrapRun.failedAssets()).isZero();
        assertThat(cursorNextId()).isZero();
        assertThat(storageKeyOf(blockedAssetId)).isEqualTo(blockedKey);

        AssetCleanupResult retryRun = cleanupService.cleanup();

        assertThat(retryRun.cleanedAssets()).isEqualTo(1);
        assertThat(retryRun.failedAssets()).isZero();
        assertThat(storageKeyOf(blockedAssetId)).isNull();
        assertThat(assetRow(blockedAssetId).get("content_type")).isNull();
        assertThat(assetRow(blockedAssetId).get("size_bytes")).isNull();
        assertThat(assetRow(blockedAssetId).get("content_purged_at")).isNotNull();
        assertThat(deletedAtValue(blockedAssetId)).isEqualTo(blockedDeletedAt);
    }

    @Test
    void orphanCollectionDeletesOnlyUnreferencedFilesOlderThanGrace() throws Exception {
        Instant now = clock.instant();
        Instant oldTimestamp = now.minusSeconds(ORPHAN_GRACE_SECONDS + 60);
        Instant withinGraceTimestamp = now.minusSeconds(ORPHAN_GRACE_SECONDS - 60);
        String oldOrphanKey = UUID.randomUUID().toString();
        String newOrphanKey = UUID.randomUUID().toString();
        String activeReferenceKey = UUID.randomUUID().toString();
        String deletedReferenceKey = UUID.randomUUID().toString();
        writeStoredFile(oldOrphanKey, "old-orphan");
        writeStoredFile(newOrphanKey, "new-orphan");
        writeStoredFile(activeReferenceKey, "active-reference");
        writeStoredFile(deletedReferenceKey, "deleted-reference");
        setLastModified(oldOrphanKey, oldTimestamp);
        setLastModified(newOrphanKey, withinGraceTimestamp);
        setLastModified(activeReferenceKey, oldTimestamp);
        setLastModified(deletedReferenceKey, oldTimestamp);
        insertAsset(uniqueUrl("active-reference"), activeReferenceKey, null);
        insertAsset(uniqueUrl("deleted-reference"), deletedReferenceKey, now);
        String invalidName = "not-a-uuid.txt";
        String suffixedName = UUID.randomUUID() + ".png";
        Files.writeString(STORAGE_ROOT.resolve(invalidName), "keep-invalid");
        Files.writeString(STORAGE_ROOT.resolve(suffixedName), "keep-suffixed");
        Files.setLastModifiedTime(STORAGE_ROOT.resolve(invalidName), FileTime.from(oldTimestamp));
        Files.setLastModifiedTime(STORAGE_ROOT.resolve(suffixedName), FileTime.from(oldTimestamp));
        Path directoryNamedLikeKey = STORAGE_ROOT.resolve(UUID.randomUUID().toString());
        Files.createDirectories(directoryNamedLikeKey);
        Files.writeString(directoryNamedLikeKey.resolve("keep.txt"), "keep-directory-content");

        int deleted = cleanupService.collectOrphanFiles();

        assertThat(deleted).isEqualTo(1);
        assertThat(Files.exists(storedPath(oldOrphanKey))).isFalse();
        assertThat(Files.exists(storedPath(newOrphanKey))).isTrue();
        assertThat(Files.exists(storedPath(activeReferenceKey))).isTrue();
        assertThat(Files.exists(storedPath(deletedReferenceKey))).isTrue();
        assertThat(Files.exists(STORAGE_ROOT.resolve(invalidName))).isTrue();
        assertThat(Files.exists(STORAGE_ROOT.resolve(suffixedName))).isTrue();
        assertThat(Files.exists(directoryNamedLikeKey.resolve("keep.txt"))).isTrue();

        assertThat(cleanupService.collectOrphanFiles()).isZero();
        assertThat(Files.exists(storedPath(newOrphanKey))).isTrue();
        assertThat(Files.exists(storedPath(activeReferenceKey))).isTrue();
        assertThat(Files.exists(storedPath(deletedReferenceKey))).isTrue();
    }

    @Test
    void deletedAssetCleanupProcessesAtMostOneBatchPerRunAndWrapsAfterLastBatch() throws Exception {
        String firstKey = UUID.randomUUID().toString();
        String secondKey = UUID.randomUUID().toString();
        String thirdKey = UUID.randomUUID().toString();
        long firstAssetId = insertAsset(uniqueUrl("batch-first"), firstKey, expiredDeletedAt(10800));
        long secondAssetId = insertAsset(uniqueUrl("batch-second"), secondKey, expiredDeletedAt(7200));
        long thirdAssetId = insertAsset(uniqueUrl("batch-third"), thirdKey, expiredDeletedAt(3600));
        writeStoredFile(firstKey, "first");
        writeStoredFile(secondKey, "second");
        writeStoredFile(thirdKey, "third");
        Object thirdDeletedAt = deletedAtValue(thirdAssetId);

        AssetCleanupResult firstRun = cleanupService.cleanup();

        assertThat(firstRun.cleanedAssets()).isEqualTo(CLEANUP_BATCH_SIZE);
        assertThat(storageKeyOf(firstAssetId)).isNull();
        assertThat(storageKeyOf(secondAssetId)).isNull();
        assertThat(storageKeyOf(thirdAssetId)).isEqualTo(thirdKey);
        assertThat(Files.exists(storedPath(thirdKey))).isTrue();
        assertThat(cursorNextId()).isEqualTo(secondAssetId);

        AssetCleanupResult secondRun = cleanupService.cleanup();

        assertThat(secondRun.cleanedAssets()).isEqualTo(1);
        assertThat(storageKeyOf(thirdAssetId)).isNull();
        assertThat(Files.exists(storedPath(thirdKey))).isFalse();
        assertThat(deletedAtValue(thirdAssetId)).isEqualTo(thirdDeletedAt);
        assertThat(cursorNextId()).isZero();
    }

    @Test
    void deletedAssetsWithinRestoreGraceAreNotCleaned() throws Exception {
        String storageKey = UUID.randomUUID().toString();
        long assetId = insertAsset(
                uniqueUrl("within-grace"), storageKey, clock.instant().minusSeconds(RESTORE_GRACE_SECONDS - 60));
        writeStoredFile(storageKey, "still-restorable");
        Object deletedAt = deletedAtValue(assetId);

        AssetCleanupResult result = cleanupService.cleanup();

        assertThat(result.cleanedAssets()).isZero();
        assertThat(result.failedAssets()).isZero();
        assertThat(storageKeyOf(assetId)).isEqualTo(storageKey);
        assertThat(Files.exists(storedPath(storageKey))).isTrue();
        assertThat(assetRow(assetId).get("content_purged_at")).isNull();
        assertThat(deletedAtValue(assetId)).isEqualTo(deletedAt);
        assertThat(cursorNextId()).isZero();
    }

    @Test
    void deletedAssetsWithoutStorageKeyAreMarkedPurgedAfterRestoreGrace() throws Exception {
        long assetId = insertAsset(uniqueUrl("without-key"), null, expiredDeletedAt(3600));
        jdbcTemplate.update(
                "update rh_asset set content_type = 'image/png', size_bytes = 5, sha256 = 'stale' where id = ?",
                assetId);
        Object deletedAtBefore = deletedAtValue(assetId);

        AssetCleanupResult result = cleanupService.cleanup();

        assertThat(result.cleanedAssets()).isEqualTo(1);
        assertThat(result.failedAssets()).isZero();
        assertThat(storageKeyOf(assetId)).isNull();
        assertThat(assetRow(assetId).get("content_type")).isNull();
        assertThat(assetRow(assetId).get("size_bytes")).isNull();
        assertThat(assetRow(assetId).get("sha256")).isNull();
        assertThat(assetRow(assetId).get("content_purged_at")).isNotNull();
        assertThat(deletedAtValue(assetId)).isEqualTo(deletedAtBefore);
    }

    @Test
    void cleanupSchedulerBeanIsDisabledInTestProfile() {
        assertThat(applicationContext.getBeanNamesForType(AssetCleanupScheduler.class)).isEmpty();
        assertThat(applicationContext.getBeansOfType(AssetCleanupService.class)).hasSize(1);
    }

    private Instant expiredDeletedAt(long extraSeconds) {
        return clock.instant().minusSeconds(RESTORE_GRACE_SECONDS + extraSeconds);
    }

    private long insertAsset(String url, String storageKey, Instant deletedAt) {
        jdbcTemplate.update(
                "insert into rh_asset (owner_user_id, kind, url, source_task_id, created_at, storage_key,"
                        + " content_type, size_bytes, sha256, source_url, deleted_at, storage_provider)"
                        + " values (?, 'IMAGE', ?, null, ?, ?, ?, ?, ?, ?, ?, 'LOCAL')",
                ownerUserId,
                url,
                OffsetDateTime.ofInstant(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC),
                storageKey,
                storageKey == null ? null : "image/png",
                storageKey == null ? null : 14L,
                storageKey == null ? null : "test-sha256",
                storageKey == null ? null : url,
                deletedAt == null ? null : OffsetDateTime.ofInstant(deletedAt, ZoneOffset.UTC));
        return jdbcTemplate.queryForObject("select id from rh_asset where url = ?", Long.class, url);
    }

    private Map<String, Object> assetRow(long assetId) {
        return jdbcTemplate.queryForMap(
                "select storage_key, content_type, size_bytes, sha256, url, deleted_at, content_purged_at"
                        + " from rh_asset where id = ?",
                assetId);
    }

    private String storageKeyOf(long assetId) {
        return jdbcTemplate.queryForObject("select storage_key from rh_asset where id = ?", String.class, assetId);
    }

    private Object deletedAtValue(long assetId) {
        return jdbcTemplate.queryForObject("select deleted_at from rh_asset where id = ?", Object.class, assetId);
    }

    private long cursorNextId() {
        return jdbcTemplate.queryForObject(
                "select next_id from rh_asset_cleanup_cursor where cursor_name = 'deleted_content'", Long.class);
    }

    private void writeStoredFile(String storageKey, String content) throws IOException {
        Files.writeString(storedPath(storageKey), content);
    }

    private void setLastModified(String storageKey, Instant lastModified) throws IOException {
        Files.setLastModifiedTime(storedPath(storageKey), FileTime.from(lastModified));
    }

    private static Path storedPath(String storageKey) {
        return STORAGE_ROOT.resolve(storageKey);
    }

    private static String uniqueUrl(String label) {
        return "https://cdn.example.test/" + label + "/" + UUID.randomUUID() + ".png";
    }

    private long createOwnerId() throws Exception {
        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me").with(auth("asset-cleanup-owner")))
                .andExpect(status().isOk())
                .andReturn();
        Number userId = JsonPath.read(me.getResponse().getContentAsString(), "$.id");
        return userId.longValue();
    }

    private static void clearStorageRoot() throws IOException {
        Files.createDirectories(STORAGE_ROOT);
        try (Stream<Path> paths = Files.walk(STORAGE_ROOT)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
        Files.createDirectories(STORAGE_ROOT);
    }

    private static Path createStorageRoot() {
        try {
            return Files.createTempDirectory("right-hand-asset-cleanup-storage-");
        } catch (IOException exception) {
            throw new IllegalStateException("Temporary asset storage directory could not be created.", exception);
        }
    }
}
