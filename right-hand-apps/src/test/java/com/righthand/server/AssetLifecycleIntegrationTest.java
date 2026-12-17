package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.asset.service.AssetService;
import com.righthand.asset.service.AssetView;
import com.righthand.generation.service.ImageGenerationDispatcher;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderEntity;
import com.righthand.model.infrastructure.persistence.ModelProviderRepository;
import com.righthand.provider.core.image.ImageProviderClient;
import com.righthand.provider.core.image.ImageProviderRequest;
import com.righthand.provider.core.image.ImageProviderResult;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(AssetLifecycleIntegrationTest.TestProviderConfiguration.class)
class AssetLifecycleIntegrationTest {
    private static final String TEST_PROVIDER_PROTOCOL = "test-image-lifecycle";
    private static final String GENERATED_IMAGE_PATH = "/images/generated.png";
    private static final byte[] IMAGE_BYTES =
            "right-hand-generated-image-content".getBytes(StandardCharsets.UTF_8);
    private static final Path STORAGE_ROOT = createStorageRoot();
    private static HttpServer imageServer;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AssetService assetService;

    @Autowired
    private ImageGenerationDispatcher generationDispatcher;

    @Autowired
    private ModelProviderRepository providerRepository;

    @Autowired
    private AiModelRepository modelRepository;

    @DynamicPropertySource
    static void assetProperties(DynamicPropertyRegistry registry) {
        registry.add("right-hand.asset.download-enabled", () -> "true");
        registry.add("right-hand.asset.storage-root", () -> STORAGE_ROOT.toString());
    }

    @BeforeAll
    static void startImageServer() throws IOException {
        imageServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        imageServer.createContext(GENERATED_IMAGE_PATH, exchange -> {
            exchange.getResponseHeaders().set("Content-Type", "image/png");
            exchange.sendResponseHeaders(200, IMAGE_BYTES.length);
            try (OutputStream body = exchange.getResponseBody()) {
                body.write(IMAGE_BYTES);
            }
        });
        imageServer.start();
    }

    @AfterAll
    static void stopImageServer() throws IOException {
        if (imageServer != null) {
            imageServer.stop(0);
        }
        try (Stream<Path> paths = Files.walk(STORAGE_ROOT)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }

    @Test
    void listReturnsOnlyCallersUndeletedAssetsOrderedByCreatedAtThenId() throws Exception {
        TestActor owner = createActor("asset-life-list-owner");
        TestActor other = createActor("asset-life-list-other");
        AssetView first = registerStoredAsset(owner, 14101L);
        AssetView deleted = registerStoredAsset(owner, 14102L);
        AssetView oldest = registerStoredAsset(owner, 14103L);
        AssetView newestTie = registerStoredAsset(owner, 14104L);
        AssetView otherAsset = registerStoredAsset(other, 14105L);

        setCreatedAt(first.id(), Instant.parse("2026-01-03T00:00:00Z"));
        setCreatedAt(deleted.id(), Instant.parse("2026-01-04T00:00:00Z"));
        setCreatedAt(oldest.id(), Instant.parse("2026-01-01T00:00:00Z"));
        setCreatedAt(newestTie.id(), Instant.parse("2026-01-03T00:00:00Z"));

        mockMvc.perform(delete(API_PATH + "/assets/{assetId}", deleted.id()).with(owner.caller()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get(API_PATH + "/assets").with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.items[0].id").value((int) newestTie.id()))
                .andExpect(jsonPath("$.items[1].id").value((int) first.id()))
                .andExpect(jsonPath("$.items[2].id").value((int) oldest.id()));

        mockMvc.perform(get(API_PATH + "/assets").param("page", "0").param("size", "2").with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].id").value((int) newestTie.id()))
                .andExpect(jsonPath("$.items[1].id").value((int) first.id()));

        mockMvc.perform(get(API_PATH + "/assets").param("page", "1").param("size", "2").with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) oldest.id()));

        mockMvc.perform(get(API_PATH + "/assets").with(other.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) otherAsset.id()));
    }

    @Test
    void listRejectsInvalidPagination() throws Exception {
        TestActor actor = createActor("asset-life-pagination");

        mockMvc.perform(get(API_PATH + "/assets").param("page", "-1").param("size", "20").with(actor.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
        mockMvc.perform(get(API_PATH + "/assets").param("page", "0").param("size", "0").with(actor.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
        mockMvc.perform(get(API_PATH + "/assets").param("page", "0").param("size", "101").with(actor.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
        mockMvc.perform(get(API_PATH + "/assets").param("page", "0").param("size", "100").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100));
    }

    @Test
    void softDeleteHidesAssetFromOwnerReadsAndListAndRepeatedDeleteIsIdempotent() throws Exception {
        TestActor owner = createActor("asset-life-delete");
        AssetView asset = registerStoredAsset(owner, 14201L);

        mockMvc.perform(get(API_PATH + "/assets/{assetId}", asset.id()).with(owner.caller()))
                .andExpect(status().isOk());
        mockMvc.perform(get(API_PATH + "/assets/{assetId}/content", asset.id()).with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(content().bytes(IMAGE_BYTES));

        mockMvc.perform(delete(API_PATH + "/assets/{assetId}", asset.id()).with(owner.caller()))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        Object deletedAt = deletedAtValue(asset.id());
        assertThat(deletedAt).isNotNull();

        mockMvc.perform(get(API_PATH + "/assets/{assetId}", asset.id()).with(owner.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSET_NOT_FOUND"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
        mockMvc.perform(get(API_PATH + "/assets/{assetId}/content", asset.id()).with(owner.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSET_NOT_FOUND"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
        mockMvc.perform(get(API_PATH + "/assets").with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.items.length()").value(0));

        mockMvc.perform(delete(API_PATH + "/assets/{assetId}", asset.id()).with(owner.caller()))
                .andExpect(status().isNoContent());
        assertThat(deletedAtValue(asset.id())).isEqualTo(deletedAt);
        assertThat(assetRowCount(asset.id())).isEqualTo(1);
    }

    @Test
    void nonOwnerDeleteIsForbiddenAndLeavesAssetUnchanged() throws Exception {
        TestActor owner = createActor("asset-life-forbidden-owner");
        TestActor other = createActor("asset-life-forbidden-other");
        AssetView asset = registerStoredAsset(owner, 14301L);
        Path storedPath = STORAGE_ROOT.resolve(storageKey(asset.id()));

        mockMvc.perform(delete(API_PATH + "/assets/{assetId}", asset.id()).with(other.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ASSET_ACCESS_DENIED"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());

        assertThat(isSoftDeleted(asset.id())).isFalse();
        assertThat(Files.exists(storedPath)).isTrue();
        mockMvc.perform(get(API_PATH + "/assets/{assetId}", asset.id()).with(owner.caller()))
                .andExpect(status().isOk());
        mockMvc.perform(get(API_PATH + "/assets/{assetId}/content", asset.id()).with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(content().bytes(IMAGE_BYTES));
    }

    @Test
    void deletingMissingAssetReturnsNotFound() throws Exception {
        TestActor owner = createActor("asset-life-missing");

        mockMvc.perform(delete(API_PATH + "/assets/{assetId}", Long.MAX_VALUE).with(owner.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSET_NOT_FOUND"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    @Test
    void listAndDeleteRequireAuthentication() throws Exception {
        TestActor owner = createActor("asset-life-unauthenticated");
        AssetView asset = registerStoredAsset(owner, 14302L);

        mockMvc.perform(get(API_PATH + "/assets"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mockMvc.perform(delete(API_PATH + "/assets/{assetId}", asset.id()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        assertThat(isSoftDeleted(asset.id())).isFalse();
        mockMvc.perform(get(API_PATH + "/assets/{assetId}", asset.id()).with(owner.caller()))
                .andExpect(status().isOk());
    }

    @Test
    void managerCanDeleteAnotherOwnersAssetAndStillListsOnlyOwnAssets() throws Exception {
        TestActor owner = createActor("asset-life-mgt-owner");
        TestActor mgt = createActorForSubject("mgt-subject");
        AssetView asset = registerStoredAsset(owner, 14401L);

        MvcResult mgtList = mockMvc.perform(get(API_PATH + "/assets").with(mgt.caller()))
                .andExpect(status().isOk())
                .andReturn();
        String mgtListBody = mgtList.getResponse().getContentAsString();
        List<Number> listedIds = JsonPath.read(mgtListBody, "$.items[*].id");
        assertThat(listedIds.stream().map(Number::longValue).toList()).doesNotContain(asset.id());
        List<Number> listedOwners = JsonPath.read(mgtListBody, "$.items[*].ownerUserId");
        assertThat(listedOwners.stream().map(Number::longValue).toList())
                .allMatch(ownerId -> ownerId == mgt.userId());

        mockMvc.perform(delete(API_PATH + "/assets/{assetId}", asset.id()).with(mgt.caller()))
                .andExpect(status().isNoContent());
        assertThat(isSoftDeleted(asset.id())).isTrue();

        mockMvc.perform(get(API_PATH + "/assets/{assetId}", asset.id()).with(owner.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSET_NOT_FOUND"));
        mockMvc.perform(get(API_PATH + "/assets/{assetId}", asset.id()).with(mgt.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSET_NOT_FOUND"));
    }

    @Test
    void deleteRetainsStoredLocalContentDuringRestoreGrace() throws Exception {
        TestActor owner = createActor("asset-life-cleanup");
        AssetView asset = registerStoredAsset(owner, 14501L);
        String storageKey = storageKey(asset.id());
        Path storedPath = STORAGE_ROOT.resolve(storageKey);
        assertThat(Files.readAllBytes(storedPath)).isEqualTo(IMAGE_BYTES);

        mockMvc.perform(delete(API_PATH + "/assets/{assetId}", asset.id()).with(owner.caller()))
                .andExpect(status().isNoContent());

        assertThat(Files.exists(storedPath)).isTrue();
        assertThat(Files.readAllBytes(storedPath)).isEqualTo(IMAGE_BYTES);
        assertThat(isSoftDeleted(asset.id())).isTrue();
        assertThat(storageKey(asset.id())).isEqualTo(storageKey);
        assertThat(contentPurgedAtValue(asset.id())).isNull();
        assertThat(assetService.getAsset(asset.id()).url()).isEqualTo(asset.url());
    }

    @Test
    void restoreWithinGraceReturnsAssetAndKeepsStoredContentReadable() throws Exception {
        TestActor owner = createActor("asset-life-restore");
        AssetView asset = registerStoredAsset(owner, 14601L);

        mockMvc.perform(delete(API_PATH + "/assets/{assetId}", asset.id()).with(owner.caller()))
                .andExpect(status().isNoContent());
        assertThat(isSoftDeleted(asset.id())).isTrue();

        mockMvc.perform(post(API_PATH + "/assets/{assetId}/restore", asset.id()).with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) asset.id()))
                .andExpect(jsonPath("$.url").value(asset.url()))
                .andExpect(jsonPath("$.contentType").value("image/png"))
                .andExpect(jsonPath("$.hasLocalContent").value(true));
        assertThat(isSoftDeleted(asset.id())).isFalse();
        assertThat(contentPurgedAtValue(asset.id())).isNull();
        mockMvc.perform(get(API_PATH + "/assets/{assetId}/content", asset.id()).with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(content().bytes(IMAGE_BYTES));
        mockMvc.perform(post(API_PATH + "/assets/{assetId}/restore", asset.id()).with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) asset.id()))
                .andExpect(jsonPath("$.hasLocalContent").value(true));
    }

    @Test
    void deletedAssetStillResolvesGenerationResultUrl() throws Exception {
        TestActor actor = createActor(
                "asset-life-generation", "billing:read", "generation:submit", "generation:read");
        mockMvc.perform(get(API_PATH + "/billing/account").with(actor.caller()))
                .andExpect(status().isOk());
        jdbcTemplate.update(
                "update rh_billing_account set available_balance = ?, frozen_balance = 0 where user_id = ?",
                new BigDecimal("100.0000"),
                actor.userId());
        String modelCode = createImageModel("10.0000");
        String idempotencyKey = "asset-life-" + UUID.randomUUID();
        String body = "{\"modelCode\":\"" + modelCode + "\",\"prompt\":\"A lighthouse\","
                + "\"size\":\"1024x1024\",\"idempotencyKey\":\"" + idempotencyKey + "\"}";
        MvcResult created = mockMvc.perform(post(API_PATH + "/image-generations")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        long taskId = ((Number) JsonPath.read(created.getResponse().getContentAsString(), "$.id")).longValue();

        assertThat(generationDispatcher.dispatchTask(taskId)).isTrue();

        String expectedUrl = imageUrl();
        MvcResult completed = mockMvc.perform(get(API_PATH + "/image-generations/{taskId}", taskId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.resultUrl").value(expectedUrl))
                .andExpect(jsonPath("$.resultAssetId").isNumber())
                .andReturn();
        long assetId = ((Number) JsonPath.read(completed.getResponse().getContentAsString(), "$.resultAssetId"))
                .longValue();
        Path storedPath = STORAGE_ROOT.resolve(storageKey(assetId));
        assertThat(Files.exists(storedPath)).isTrue();

        mockMvc.perform(delete(API_PATH + "/assets/{assetId}", assetId).with(actor.caller()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get(API_PATH + "/image-generations/{taskId}", taskId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.resultUrl").value(expectedUrl))
                .andExpect(jsonPath("$.resultAssetId").value((int) assetId));
        mockMvc.perform(get(API_PATH + "/assets/{assetId}", assetId).with(actor.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSET_NOT_FOUND"));
        mockMvc.perform(get(API_PATH + "/assets").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
        assertThat(Files.exists(storedPath)).isTrue();
    }

    private AssetView registerStoredAsset(TestActor owner, long sourceTaskId) {
        return assetService.registerImageAsset(owner.userId(), imageUrl(), sourceTaskId);
    }

    private TestActor createActor(String prefix, String... permissions) throws Exception {
        return createActorForSubject(prefix + "-" + UUID.randomUUID(), permissions);
    }

    private TestActor createActorForSubject(String subject, String... permissions) throws Exception {
        RequestPostProcessor caller = auth(subject, permissions);
        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        Number userId = JsonPath.read(me.getResponse().getContentAsString(), "$.id");
        return new TestActor(caller, userId.longValue());
    }

    private String createImageModel(String unitCost) {
        Instant now = Instant.now();
        String suffix = UUID.randomUUID().toString().replace("-", "");
        ModelProviderEntity provider = providerRepository.save(new ModelProviderEntity(
                "provider-" + suffix,
                "Test provider",
                TEST_PROVIDER_PROTOCOL,
                "http://provider.invalid",
                null,
                true,
                now));
        AiModelEntity model = modelRepository.save(new AiModelEntity(
                provider.getId(),
                "model-" + suffix,
                "Test image model",
                "IMAGE",
                new BigDecimal(unitCost),
                true,
                now));
        return model.getModelCode();
    }

    private void setCreatedAt(long assetId, Instant createdAt) {
        jdbcTemplate.update(
                "update rh_asset set created_at = ? where id = ?",
                OffsetDateTime.ofInstant(createdAt, ZoneOffset.UTC),
                assetId);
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

    private boolean isSoftDeleted(long assetId) {
        int count = jdbcTemplate.queryForObject(
                "select count(*) from rh_asset where id = ? and deleted_at is not null",
                Integer.class,
                assetId);
        return count == 1;
    }

    private int assetRowCount(long assetId) {
        int count = jdbcTemplate.queryForObject(
                "select count(*) from rh_asset where id = ?", Integer.class, assetId);
        return count;
    }

    private static String imageUrl() {
        return "http://127.0.0.1:" + imageServer.getAddress().getPort() + GENERATED_IMAGE_PATH;
    }

    private static Path createStorageRoot() {
        try {
            return Files.createTempDirectory("right-hand-asset-lifecycle-storage-");
        } catch (IOException exception) {
            throw new IllegalStateException("Temporary asset storage directory could not be created.", exception);
        }
    }

    private record TestActor(RequestPostProcessor caller, long userId) {
    }

    @TestConfiguration
    static class TestProviderConfiguration {
        @Bean
        ImageProviderClient lifecycleTestImageProviderClient() {
            return new ImageProviderClient() {
                @Override
                public String protocol() {
                    return TEST_PROVIDER_PROTOCOL;
                }

                @Override
                public ImageProviderResult generate(ImageProviderRequest request) {
                    return new ImageProviderResult(imageUrl());
                }
            };
        }
    }
}
