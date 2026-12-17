package com.righthand.apps;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.apps.TestAuth.auth;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.asset.repository.cleanup.AssetCleanupCursorRepository;
import com.righthand.asset.service.cleanup.AssetCleanupResult;
import com.righthand.asset.service.cleanup.AssetCleanupService;
import com.righthand.asset.service.asset.AssetService;
import com.righthand.asset.service.asset.AssetView;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class AssetLifecycleV2IntegrationTest {
    private static final byte[] IMAGE_BYTES = "right-hand-generated-image-content-v2".getBytes(UTF_8);
    private static final String REMOTE_TOKEN = "asset-lifecycle-v2-remote-token-secret";
    private static final long RESTORE_GRACE_SECONDS = 3600L;
    private static final long ORPHAN_GRACE_SECONDS = 3600L;
    private static final int CLEANUP_BATCH_SIZE = 2;
    private static final Path STORAGE_ROOT = createStorageRoot();
    private static final Map<String, RemoteObject> REMOTE_OBJECTS = new ConcurrentHashMap<>();
    private static final AtomicInteger REMOTE_OBJECT_REQUESTS = new AtomicInteger();
    private static final AtomicInteger REDIRECT_TARGET_REQUESTS = new AtomicInteger();
    private static volatile int forcedObjectFailureStatus;
    private static volatile boolean redirectObjectRequests;
    private static volatile String lastRemoteAuthorizationHeader;
    private static final HttpServer IMAGE_SERVER = startImageServer();
    private static final HttpServer REMOTE_SERVER = startRemoteServer();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AssetService assetService;

    @Autowired
    private AssetCleanupService cleanupService;

    @Autowired
    private AssetCleanupCursorRepository cursorRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private Clock clock;

    @DynamicPropertySource
    static void assetProperties(DynamicPropertyRegistry registry) {
        registry.add(
                "spring.datasource.url",
                () -> "jdbc:h2:mem:right_hand_asset_lifecycle_v2;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        registry.add("right-hand.asset.download-enabled", () -> "true");
        registry.add("right-hand.asset.storage-root", () -> STORAGE_ROOT.toString());
        registry.add("right-hand.asset.storage-provider", () -> "HTTP_REMOTE");
        registry.add("right-hand.asset.remote.base-url", () -> remoteBaseUrl());
        registry.add("right-hand.asset.remote.token", () -> REMOTE_TOKEN);
        registry.add("right-hand.asset.remote.allowed-hosts", () -> "127.0.0.1");
        registry.add("right-hand.asset.cleanup-batch-size", () -> String.valueOf(CLEANUP_BATCH_SIZE));
        registry.add("right-hand.asset.orphan-grace-seconds", () -> String.valueOf(ORPHAN_GRACE_SECONDS));
        registry.add("right-hand.asset.restore-grace-seconds", () -> String.valueOf(RESTORE_GRACE_SECONDS));
    }

    @BeforeEach
    void resetState() throws Exception {
        jdbcTemplate.update("delete from rh_asset");
        jdbcTemplate.update("delete from rh_asset_cleanup_cursor");
        clearStorageRoot();
        REMOTE_OBJECTS.clear();
        REMOTE_OBJECT_REQUESTS.set(0);
        REDIRECT_TARGET_REQUESTS.set(0);
        forcedObjectFailureStatus = 0;
        redirectObjectRequests = false;
        lastRemoteAuthorizationHeader = null;
    }

    @AfterAll
    static void stopServersAndRemoveStorage() throws IOException {
        IMAGE_SERVER.stop(0);
        REMOTE_SERVER.stop(0);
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
    void newAssetIsStoredThroughHttpRemoteProviderAndServedByProviderRoute() throws Exception {
        TestActor owner = createActor("asset-v2-remote");
        AssetView asset = assetService.registerImageAsset(owner.userId(), imageUrl(), 20001L);

        Map<String, Object> row = jdbcTemplate.queryForMap(
                "select storage_provider, storage_key, content_type, size_bytes, sha256, content_purged_at"
                        + " from rh_asset where id = ?",
                asset.id());
        String storageKey = (String) row.get("storage_key");
        assertThat(row.get("storage_provider")).isEqualTo("HTTP_REMOTE");
        assertThat(storageKey).matches("[0-9a-f-]{36}");
        assertThat(row.get("content_type")).isEqualTo("image/png");
        assertThat(((Number) row.get("size_bytes")).longValue()).isEqualTo(IMAGE_BYTES.length);
        assertThat(row.get("content_purged_at")).isNull();
        assertThat(Files.exists(STORAGE_ROOT.resolve(storageKey))).isFalse();
        assertThat(REMOTE_OBJECTS.get(storageKey).bytes()).isEqualTo(IMAGE_BYTES);
        assertThat(REMOTE_OBJECTS.get(storageKey).contentType()).isEqualTo("image/png");
        assertThat(lastRemoteAuthorizationHeader).isEqualTo("Bearer " + REMOTE_TOKEN);

        MvcResult metadata = mockMvc.perform(get(API_PATH + "/assets/{assetId}", asset.id()).with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) asset.id()))
                .andExpect(jsonPath("$.contentType").value("image/png"))
                .andExpect(jsonPath("$.sizeBytes").value(IMAGE_BYTES.length))
                .andExpect(jsonPath("$.hasLocalContent").value(true))
                .andExpect(jsonPath("$.storageKey").doesNotExist())
                .andReturn();
        assertThat(metadata.getResponse().getContentAsString())
                .doesNotContain(storageKey)
                .doesNotContain(REMOTE_TOKEN);

        mockMvc.perform(get(API_PATH + "/assets/{assetId}/content", asset.id()).with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(content().bytes(IMAGE_BYTES));
    }

    @Test
    void localProviderAssetIsRoutedToLocalStorageWhenRemoteIsWriteProvider() throws Exception {
        TestActor owner = createActor("asset-v2-local-route");
        LocalAsset local = insertLocalAsset(owner.userId(), null, "local-route");

        mockMvc.perform(get(API_PATH + "/assets/{assetId}/content", local.id()).with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(content().bytes(local.content()));
        assertThat(REMOTE_OBJECT_REQUESTS.get()).isZero();

        mockMvc.perform(delete(API_PATH + "/assets/{assetId}", local.id()).with(owner.caller()))
                .andExpect(status().isNoContent());
        assertThat(Files.exists(STORAGE_ROOT.resolve(local.storageKey()))).isTrue();

        mockMvc.perform(post(API_PATH + "/assets/{assetId}/purge", local.id()).with(owner.caller()))
                .andExpect(status().isNoContent());
        assertThat(Files.exists(STORAGE_ROOT.resolve(local.storageKey()))).isFalse();
        assertThat(REMOTE_OBJECT_REQUESTS.get()).isZero();
        Map<String, Object> row = purgedRow(local.id());
        assertThat(row.get("storage_key")).isNull();
        assertThat(row.get("content_purged_at")).isNotNull();
    }

    @Test
    void purgeRequiresSoftDeletionAndIsIdempotentForRemoteContent() throws Exception {
        TestActor owner = createActor("asset-v2-purge-owner");
        TestActor other = createActor("asset-v2-purge-other");
        AssetView asset = assetService.registerImageAsset(owner.userId(), imageUrl(), 20002L);
        String storageKey = storageKey(asset.id());

        mockMvc.perform(post(API_PATH + "/assets/{assetId}/purge", asset.id()).with(owner.caller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSET_NOT_DELETED"));
        mockMvc.perform(post(API_PATH + "/assets/{assetId}/purge", asset.id()).with(other.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ASSET_ACCESS_DENIED"));
        mockMvc.perform(get(API_PATH + "/assets/{assetId}/content", asset.id()).with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(content().bytes(IMAGE_BYTES));

        mockMvc.perform(delete(API_PATH + "/assets/{assetId}", asset.id()).with(owner.caller()))
                .andExpect(status().isNoContent());
        assertThat(REMOTE_OBJECTS).containsKey(storageKey);

        mockMvc.perform(post(API_PATH + "/assets/{assetId}/purge", asset.id()).with(owner.caller()))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        assertThat(REMOTE_OBJECTS).doesNotContainKey(storageKey);
        Map<String, Object> row = purgedRow(asset.id());
        assertThat(row.get("storage_key")).isNull();
        assertThat(row.get("content_type")).isNull();
        assertThat(row.get("size_bytes")).isNull();
        assertThat(row.get("sha256")).isNull();
        assertThat(row.get("content_purged_at")).isNotNull();
        assertThat(row.get("url")).isEqualTo(asset.url());

        mockMvc.perform(post(API_PATH + "/assets/{assetId}/purge", asset.id()).with(owner.caller()))
                .andExpect(status().isNoContent());
        mockMvc.perform(post(API_PATH + "/assets/{assetId}/restore", asset.id()).with(owner.caller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSET_NOT_RESTORABLE"));
        mockMvc.perform(get(API_PATH + "/assets/{assetId}/content", asset.id()).with(owner.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSET_NOT_FOUND"));
        mockMvc.perform(get(API_PATH + "/assets/{assetId}", asset.id()).with(owner.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSET_NOT_FOUND"));
        assertThat(assetService.getAsset(asset.id()).url()).isEqualTo(asset.url());
        assertThat(assetService.getAsset(asset.id()).hasLocalContent()).isFalse();

        mockMvc.perform(post(API_PATH + "/assets/{assetId}/purge", Long.MAX_VALUE).with(owner.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSET_NOT_FOUND"));
        mockMvc.perform(post(API_PATH + "/assets/{assetId}/purge", asset.id()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mockMvc.perform(post(API_PATH + "/assets/{assetId}/restore", asset.id()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void restoreWithinGraceRestoresRemoteContentAndIsIdempotent() throws Exception {
        TestActor owner = createActor("asset-v2-restore-owner");
        TestActor other = createActor("asset-v2-restore-other");
        AssetView asset = assetService.registerImageAsset(owner.userId(), imageUrl(), 20003L);

        mockMvc.perform(post(API_PATH + "/assets/{assetId}/restore", asset.id()).with(other.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ASSET_ACCESS_DENIED"));
        mockMvc.perform(post(API_PATH + "/assets/{assetId}/restore", asset.id()).with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) asset.id()))
                .andExpect(jsonPath("$.hasLocalContent").value(true));

        mockMvc.perform(delete(API_PATH + "/assets/{assetId}", asset.id()).with(owner.caller()))
                .andExpect(status().isNoContent());
        mockMvc.perform(post(API_PATH + "/assets/{assetId}/restore", asset.id()).with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) asset.id()))
                .andExpect(jsonPath("$.contentType").value("image/png"))
                .andExpect(jsonPath("$.sizeBytes").value(IMAGE_BYTES.length))
                .andExpect(jsonPath("$.hasLocalContent").value(true));
        assertThat(deletedAtValue(asset.id())).isNull();
        assertThat(contentPurgedAtValue(asset.id())).isNull();
        mockMvc.perform(get(API_PATH + "/assets/{assetId}/content", asset.id()).with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(content().bytes(IMAGE_BYTES));
    }

    @Test
    void cleanupOnlyPurgesRemoteContentAfterRestoreGraceAndTombstoneCannotBeRestored() throws Exception {
        TestActor owner = createActor("asset-v2-grace");
        AssetView asset = assetService.registerImageAsset(owner.userId(), imageUrl(), 20004L);
        String storageKey = storageKey(asset.id());
        mockMvc.perform(delete(API_PATH + "/assets/{assetId}", asset.id()).with(owner.caller()))
                .andExpect(status().isNoContent());

        AssetCleanupResult withinGrace = cleanupService.cleanup();

        assertThat(withinGrace.cleanedAssets()).isZero();
        assertThat(REMOTE_OBJECTS).containsKey(storageKey);
        assertThat(storageKey(asset.id())).isEqualTo(storageKey);
        assertThat(contentPurgedAtValue(asset.id())).isNull();
        assertThat(cursorNextId()).isZero();

        jdbcTemplate.update(
                "update rh_asset set deleted_at = ? where id = ?",
                toDbTime(clock.instant().minusSeconds(RESTORE_GRACE_SECONDS + 60)),
                asset.id());
        AssetCleanupResult afterGrace = cleanupService.cleanup();

        assertThat(afterGrace.cleanedAssets()).isEqualTo(1);
        assertThat(afterGrace.failedAssets()).isZero();
        assertThat(REMOTE_OBJECTS).doesNotContainKey(storageKey);
        Map<String, Object> row = purgedRow(asset.id());
        assertThat(row.get("storage_key")).isNull();
        assertThat(row.get("content_type")).isNull();
        assertThat(row.get("size_bytes")).isNull();
        assertThat(row.get("sha256")).isNull();
        assertThat(row.get("content_purged_at")).isNotNull();
        assertThat(row.get("url")).isEqualTo(asset.url());
        mockMvc.perform(post(API_PATH + "/assets/{assetId}/restore", asset.id()).with(owner.caller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSET_NOT_RESTORABLE"));
        assertThat(cleanupService.cleanup().cleanedAssets()).isZero();
    }

    @Test
    void managerCanRestoreAndPurgeAnotherOwnersAsset() throws Exception {
        TestActor owner = createActor("asset-v2-mgt-owner");
        TestActor mgt = createActorForSubject("mgt-subject");
        AssetView asset = assetService.registerImageAsset(owner.userId(), imageUrl(), 20005L);

        mockMvc.perform(delete(API_PATH + "/assets/{assetId}", asset.id()).with(owner.caller()))
                .andExpect(status().isNoContent());
        mockMvc.perform(post(API_PATH + "/assets/{assetId}/restore", asset.id()).with(mgt.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) asset.id()));
        mockMvc.perform(delete(API_PATH + "/assets/{assetId}", asset.id()).with(owner.caller()))
                .andExpect(status().isNoContent());
        mockMvc.perform(post(API_PATH + "/assets/{assetId}/purge", asset.id()).with(mgt.caller()))
                .andExpect(status().isNoContent());
        assertThat(purgedRow(asset.id()).get("content_purged_at")).isNotNull();
    }

    @Test
    void cleanupCursorAdvancesPerBatchWrapsToZeroAndIsIdempotent() throws Exception {
        TestActor owner = createActor("asset-v2-cursor");
        List<LocalAsset> assets = new ArrayList<>();
        for (int index = 0; index < 5; index++) {
            assets.add(insertLocalAsset(
                    owner.userId(), expiredDeletedAt(7200 - index * 600L), "cursor-" + index));
        }
        List<Long> ids = assets.stream().map(LocalAsset::id).sorted().toList();

        AssetCleanupResult first = cleanupService.cleanup();
        assertThat(first.cleanedAssets()).isEqualTo(CLEANUP_BATCH_SIZE);
        assertThat(cursorNextId()).isEqualTo(ids.get(1));
        assertThat(remainingUnpurgedCount()).isEqualTo(3);

        AssetCleanupResult second = cleanupService.cleanup();
        assertThat(second.cleanedAssets()).isEqualTo(CLEANUP_BATCH_SIZE);
        assertThat(cursorNextId()).isEqualTo(ids.get(3));
        assertThat(remainingUnpurgedCount()).isEqualTo(1);

        AssetCleanupResult third = cleanupService.cleanup();
        assertThat(third.cleanedAssets()).isEqualTo(1);
        assertThat(cursorNextId()).isZero();
        assertThat(remainingUnpurgedCount()).isZero();

        AssetCleanupResult fourth = cleanupService.cleanup();
        assertThat(fourth.cleanedAssets()).isZero();
        assertThat(fourth.failedAssets()).isZero();
        assertThat(cursorNextId()).isZero();

        for (LocalAsset asset : assets) {
            assertThat(Files.exists(STORAGE_ROOT.resolve(asset.storageKey()))).isFalse();
            Map<String, Object> row = purgedRow(asset.id());
            assertThat(row.get("storage_key")).isNull();
            assertThat(row.get("content_purged_at")).isNotNull();
        }
        assertThat(cleanupService.cleanup().cleanedAssets()).isZero();
    }

    @Test
    void concurrentCleanupClaimsDisjointBatchesThroughCursorRowLock() throws Exception {
        TestActor owner = createActor("asset-v2-concurrent");
        for (int index = 0; index < 4; index++) {
            insertLocalAsset(owner.userId(), expiredDeletedAt(7200 - index * 600L), "concurrent-" + index);
        }
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Callable<AssetCleanupResult> task = () -> {
                start.await();
                return cleanupService.cleanup();
            };
            Future<AssetCleanupResult> first = executor.submit(task);
            Future<AssetCleanupResult> second = executor.submit(task);
            start.countDown();
            AssetCleanupResult firstResult = first.get(15, TimeUnit.SECONDS);
            AssetCleanupResult secondResult = second.get(15, TimeUnit.SECONDS);

            assertThat(firstResult.failedAssets()).isZero();
            assertThat(secondResult.failedAssets()).isZero();
            assertThat(firstResult.cleanedAssets() + secondResult.cleanedAssets()).isEqualTo(4);
            assertThat(remainingUnpurgedCount()).isZero();
        } finally {
            executor.shutdownNow();
            executor.awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    @Test
    void batchClaimBlocksWhileAnotherTransactionHoldsCursorRowLock() throws Exception {
        TestActor owner = createActor("asset-v2-lock");
        insertLocalAsset(owner.userId(), expiredDeletedAt(7200), "lock-first");
        insertLocalAsset(owner.userId(), expiredDeletedAt(6600), "lock-second");
        jdbcTemplate.update(
                "insert into rh_asset_cleanup_cursor (cursor_name, next_id, updated_at)"
                        + " values ('deleted_content', 0, current_timestamp)");

        ExecutorService holderExecutor = Executors.newSingleThreadExecutor();
        ExecutorService cleanupExecutor = Executors.newSingleThreadExecutor();
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try {
            Future<?> holder = holderExecutor.submit(() -> new TransactionTemplate(transactionManager)
                    .executeWithoutResult(status -> {
                        cursorRepository.findByCursorNameForUpdate("deleted_content").orElseThrow();
                        locked.countDown();
                        try {
                            release.await(10, TimeUnit.SECONDS);
                        } catch (InterruptedException exception) {
                            Thread.currentThread().interrupt();
                            throw new IllegalStateException("Cursor lock holder was interrupted.", exception);
                        }
                    }));
            assertThat(locked.await(5, TimeUnit.SECONDS)).isTrue();
            Future<AssetCleanupResult> cleanup = cleanupExecutor.submit(() -> cleanupService.cleanup());
            assertThatThrownBy(() -> cleanup.get(300, TimeUnit.MILLISECONDS))
                    .isInstanceOf(TimeoutException.class);
            release.countDown();
            holder.get(10, TimeUnit.SECONDS);
            AssetCleanupResult result = cleanup.get(10, TimeUnit.SECONDS);
            assertThat(result.cleanedAssets()).isEqualTo(2);
            assertThat(result.failedAssets()).isZero();
            assertThat(remainingUnpurgedCount()).isZero();
        } finally {
            release.countDown();
            holderExecutor.shutdownNow();
            cleanupExecutor.shutdownNow();
            holderExecutor.awaitTermination(5, TimeUnit.SECONDS);
            cleanupExecutor.awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    @Test
    void remoteRedirectIsRejectedWithoutFollowingAndTokenIsNotLeaked(CapturedOutput output) throws Exception {
        TestActor owner = createActor("asset-v2-token");
        AssetView asset = assetService.registerImageAsset(owner.userId(), imageUrl(), 20006L);
        String storageKey = storageKey(asset.id());
        String tokenUsedByServer = REMOTE_TOKEN;
        assertThat(lastRemoteAuthorizationHeader).isEqualTo("Bearer " + tokenUsedByServer);

        redirectObjectRequests = true;
        MvcResult redirect = mockMvc.perform(get(API_PATH + "/assets/{assetId}/content", asset.id()).with(owner.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ASSET_STORAGE_REDIRECT_NOT_ALLOWED"))
                .andReturn();
        assertThat(REDIRECT_TARGET_REQUESTS.get()).isZero();
        assertThat(redirect.getResponse().getContentAsString()).doesNotContain(tokenUsedByServer);
        redirectObjectRequests = false;

        forcedObjectFailureStatus = 500;
        MvcResult readFailure = mockMvc.perform(
                        get(API_PATH + "/assets/{assetId}/content", asset.id()).with(owner.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ASSET_STORAGE_READ_FAILED"))
                .andReturn();
        assertThat(readFailure.getResponse().getContentAsString()).doesNotContain(tokenUsedByServer);
        assertThat(output.getAll()).doesNotContain(tokenUsedByServer);
        forcedObjectFailureStatus = 0;

        mockMvc.perform(get(API_PATH + "/assets/{assetId}/content", asset.id()).with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(content().bytes(IMAGE_BYTES));

        mockMvc.perform(delete(API_PATH + "/assets/{assetId}", asset.id()).with(owner.caller()))
                .andExpect(status().isNoContent());
        forcedObjectFailureStatus = 500;
        MvcResult purgeFailure = mockMvc.perform(
                        post(API_PATH + "/assets/{assetId}/purge", asset.id()).with(owner.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ASSET_STORAGE_DELETE_FAILED"))
                .andReturn();
        assertThat(purgeFailure.getResponse().getContentAsString()).doesNotContain(tokenUsedByServer);
        assertThat(output.getAll()).doesNotContain(tokenUsedByServer);
        assertThat(storageKey(asset.id())).isEqualTo(storageKey);
        assertThat(contentPurgedAtValue(asset.id())).isNull();
        assertThat(REMOTE_OBJECTS).containsKey(storageKey);
        forcedObjectFailureStatus = 0;

        mockMvc.perform(post(API_PATH + "/assets/{assetId}/purge", asset.id()).with(owner.caller()))
                .andExpect(status().isNoContent());
        assertThat(REMOTE_OBJECTS).doesNotContainKey(storageKey);
    }

    private LocalAsset insertLocalAsset(long ownerUserId, Instant deletedAt, String label) throws IOException {
        String storageKey = UUID.randomUUID().toString();
        byte[] content = ("local-content-" + storageKey).getBytes(UTF_8);
        Files.write(STORAGE_ROOT.resolve(storageKey), content);
        String url = "https://cdn.example.test/" + label + "/" + UUID.randomUUID() + ".png";
        jdbcTemplate.update(
                "insert into rh_asset (owner_user_id, kind, url, source_task_id, created_at, storage_key,"
                        + " content_type, size_bytes, sha256, source_url, deleted_at, storage_provider)"
                        + " values (?, 'IMAGE', ?, null, ?, ?, 'image/png', ?, ?, ?, ?, 'LOCAL')",
                ownerUserId,
                url,
                toDbTime(clock.instant()),
                storageKey,
                (long) content.length,
                "local-test-sha256",
                url,
                deletedAt == null ? null : toDbTime(deletedAt));
        Long id = jdbcTemplate.queryForObject("select id from rh_asset where url = ?", Long.class, url);
        return new LocalAsset(id, storageKey, content);
    }

    private Instant expiredDeletedAt(long extraSeconds) {
        return clock.instant().minusSeconds(RESTORE_GRACE_SECONDS + extraSeconds);
    }

    private long remainingUnpurgedCount() {
        return jdbcTemplate.queryForObject(
                "select count(*) from rh_asset where content_purged_at is null", Long.class);
    }

    private String storageKey(long assetId) {
        return jdbcTemplate.queryForObject("select storage_key from rh_asset where id = ?", String.class, assetId);
    }

    private Object deletedAtValue(long assetId) {
        return jdbcTemplate.queryForObject("select deleted_at from rh_asset where id = ?", Object.class, assetId);
    }

    private Object contentPurgedAtValue(long assetId) {
        return jdbcTemplate.queryForObject(
                "select content_purged_at from rh_asset where id = ?", Object.class, assetId);
    }

    private Map<String, Object> purgedRow(long assetId) {
        return jdbcTemplate.queryForMap(
                "select storage_key, content_type, size_bytes, sha256, url, deleted_at, content_purged_at"
                        + " from rh_asset where id = ?",
                assetId);
    }

    private long cursorNextId() {
        return jdbcTemplate.queryForObject(
                "select next_id from rh_asset_cleanup_cursor where cursor_name = 'deleted_content'", Long.class);
    }

    private TestActor createActor(String prefix) throws Exception {
        return createActorForSubject(prefix + "-" + UUID.randomUUID());
    }

    private TestActor createActorForSubject(String subject) throws Exception {
        RequestPostProcessor caller = auth(subject);
        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        Number userId = JsonPath.read(me.getResponse().getContentAsString(), "$.id");
        return new TestActor(caller, userId.longValue());
    }

    private static OffsetDateTime toDbTime(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private static String imageUrl() {
        return "http://127.0.0.1:" + IMAGE_SERVER.getAddress().getPort() + "/images/generated.png";
    }

    private static String remoteBaseUrl() {
        return "http://127.0.0.1:" + REMOTE_SERVER.getAddress().getPort() + "/objects";
    }

    private static HttpServer startImageServer() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/images/generated.png", exchange -> {
                exchange.getResponseHeaders().set("Content-Type", "image/png");
                exchange.sendResponseHeaders(200, IMAGE_BYTES.length);
                try (OutputStream body = exchange.getResponseBody()) {
                    body.write(IMAGE_BYTES);
                }
            });
            server.start();
            return server;
        } catch (IOException exception) {
            throw new IllegalStateException("Test image server could not be started.", exception);
        }
    }

    private static HttpServer startRemoteServer() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/objects", AssetLifecycleV2IntegrationTest::handleRemoteObject);
            server.createContext("/redirect-target", exchange -> {
                REDIRECT_TARGET_REQUESTS.incrementAndGet();
                respond(exchange, 200, "text/plain", "redirected".getBytes(UTF_8));
            });
            server.start();
            return server;
        } catch (IOException exception) {
            throw new IllegalStateException("Test remote storage server could not be started.", exception);
        }
    }

    private static void handleRemoteObject(HttpExchange exchange) throws IOException {
        try {
            lastRemoteAuthorizationHeader = exchange.getRequestHeaders().getFirst("Authorization");
            if (!("Bearer " + REMOTE_TOKEN).equals(lastRemoteAuthorizationHeader)) {
                respond(exchange, 401, "text/plain", "unauthorized".getBytes(UTF_8));
                return;
            }
            String path = exchange.getRequestURI().getPath();
            if (path.equals("/objects") || path.equals("/objects/")) {
                respondListing(exchange);
                return;
            }
            REMOTE_OBJECT_REQUESTS.incrementAndGet();
            if (redirectObjectRequests) {
                exchange.getResponseHeaders().set("Location", "/redirect-target");
                exchange.sendResponseHeaders(302, -1);
                return;
            }
            if (forcedObjectFailureStatus != 0) {
                respond(exchange, forcedObjectFailureStatus, "text/plain", "failure".getBytes(UTF_8));
                return;
            }
            String key = path.substring("/objects/".length());
            switch (exchange.getRequestMethod()) {
                case "PUT" -> {
                    byte[] content = exchange.getRequestBody().readAllBytes();
                    String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
                    REMOTE_OBJECTS.put(key, new RemoteObject(content, contentType, Instant.now()));
                    exchange.sendResponseHeaders(201, -1);
                }
                case "GET" -> {
                    RemoteObject stored = REMOTE_OBJECTS.get(key);
                    if (stored == null) {
                        exchange.sendResponseHeaders(404, -1);
                    } else {
                        respond(exchange, 200, stored.contentType(), stored.bytes());
                    }
                }
                case "DELETE" -> exchange.sendResponseHeaders(REMOTE_OBJECTS.remove(key) == null ? 404 : 204, -1);
                default -> respond(exchange, 405, "text/plain", "method not allowed".getBytes(UTF_8));
            }
        } finally {
            exchange.close();
        }
    }

    private static void respondListing(HttpExchange exchange) throws IOException {
        String payload = REMOTE_OBJECTS.entrySet().stream()
                .map(entry -> "{\"key\":\"" + entry.getKey() + "\",\"lastModified\":\""
                        + entry.getValue().lastModified() + "\"}")
                .collect(Collectors.joining(",", "[", "]"));
        respond(exchange, 200, "application/json", payload.getBytes(UTF_8));
    }

    private static void respond(HttpExchange exchange, int status, String contentType, byte[] body)
            throws IOException {
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(status, body.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(body);
        }
    }

    private static Path createStorageRoot() {
        try {
            return Files.createTempDirectory("right-hand-asset-lifecycle-v2-storage-");
        } catch (IOException exception) {
            throw new IllegalStateException("Temporary asset storage directory could not be created.", exception);
        }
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

    private record TestActor(RequestPostProcessor caller, long userId) {
    }

    private record LocalAsset(long id, String storageKey, byte[] content) {
    }

    private record RemoteObject(byte[] bytes, String contentType, Instant lastModified) {
    }
}
