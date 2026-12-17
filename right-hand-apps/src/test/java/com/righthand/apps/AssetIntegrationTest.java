package com.righthand.apps;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.apps.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.asset.service.asset.AssetContentException;
import com.righthand.asset.service.asset.AssetService;
import com.righthand.asset.service.asset.AssetView;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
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
class AssetIntegrationTest {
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

    @DynamicPropertySource
    static void assetProperties(DynamicPropertyRegistry registry) {
        registry.add("right-hand.asset.download-enabled", () -> "true");
        registry.add("right-hand.asset.storage-root", () -> STORAGE_ROOT.toString());
    }

    @BeforeAll
    static void startImageServer() throws IOException {
        imageServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        imageServer.createContext("/images/generated.png", exchange -> {
            exchange.getResponseHeaders().set("Content-Type", "image/png");
            exchange.sendResponseHeaders(200, IMAGE_BYTES.length);
            try (OutputStream body = exchange.getResponseBody()) {
                body.write(IMAGE_BYTES);
            }
        });
        imageServer.createContext("/images/missing.png", exchange -> {
            exchange.sendResponseHeaders(404, -1);
            exchange.close();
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
    void generatedImageAssetIsStoredAndServedToOwner() throws Exception {
        TestActor owner = createActor("asset-owner");
        String url = imageUrl("/images/generated.png");

        AssetView asset = assetService.registerImageAsset(owner.userId(), url, 7001L);

        String expectedSha256 = sha256(IMAGE_BYTES);
        assertThat(asset.url()).isEqualTo(url);
        assertThat(asset.contentType()).isEqualTo("image/png");
        assertThat(asset.sizeBytes()).isEqualTo(IMAGE_BYTES.length);
        assertThat(asset.sha256()).isEqualTo(expectedSha256);
        assertThat(asset.sourceUrl()).isEqualTo(url);
        assertThat(asset.hasLocalContent()).isTrue();

        Map<String, Object> row = jdbcTemplate.queryForMap(
                "select storage_key, content_type, size_bytes, sha256, source_url from rh_asset where id = ?",
                asset.id());
        String storageKey = (String) row.get("storage_key");
        assertThat(storageKey).isNotBlank();
        assertThat(row.get("content_type")).isEqualTo("image/png");
        assertThat(((Number) row.get("size_bytes")).longValue()).isEqualTo(IMAGE_BYTES.length);
        assertThat(row.get("sha256")).isEqualTo(expectedSha256);
        assertThat(row.get("source_url")).isEqualTo(url);
        assertThat(Files.readAllBytes(STORAGE_ROOT.resolve(storageKey))).isEqualTo(IMAGE_BYTES);

        mockMvc.perform(get(API_PATH + "/assets/{assetId}", asset.id()).with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) asset.id()))
                .andExpect(jsonPath("$.ownerUserId").value((int) owner.userId()))
                .andExpect(jsonPath("$.kind").value("IMAGE"))
                .andExpect(jsonPath("$.url").value(url))
                .andExpect(jsonPath("$.sourceTaskId").value(7001))
                .andExpect(jsonPath("$.contentType").value("image/png"))
                .andExpect(jsonPath("$.sizeBytes").value(IMAGE_BYTES.length))
                .andExpect(jsonPath("$.sha256").value(expectedSha256))
                .andExpect(jsonPath("$.hasLocalContent").value(true))
                .andExpect(jsonPath("$.storageKey").doesNotExist())
                .andExpect(jsonPath("$.storage_key").doesNotExist());

        mockMvc.perform(get(API_PATH + "/assets/{assetId}/content", asset.id()).with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(header().string("Content-Length", String.valueOf(IMAGE_BYTES.length)))
                .andExpect(content().bytes(IMAGE_BYTES));
    }

    @Test
    void managerCanReadAnotherOwnersAsset() throws Exception {
        TestActor owner = createActor("asset-mgt-owner");
        TestActor mgt = createActorForSubject("mgt-subject");
        AssetView asset = assetService.registerImageAsset(owner.userId(), imageUrl("/images/generated.png"), 7002L);

        mockMvc.perform(get(API_PATH + "/assets/{assetId}", asset.id()).with(mgt.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) asset.id()));
        mockMvc.perform(get(API_PATH + "/assets/{assetId}/content", asset.id()).with(mgt.caller()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(content().bytes(IMAGE_BYTES));
    }

    @Test
    void nonOwnerIsForbiddenFromMetadataAndContent() throws Exception {
        TestActor owner = createActor("asset-forbidden-owner");
        TestActor other = createActor("asset-forbidden-other");
        AssetView asset = assetService.registerImageAsset(owner.userId(), imageUrl("/images/generated.png"), 7003L);

        mockMvc.perform(get(API_PATH + "/assets/{assetId}", asset.id()).with(other.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ASSET_ACCESS_DENIED"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
        mockMvc.perform(get(API_PATH + "/assets/{assetId}/content", asset.id()).with(other.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ASSET_ACCESS_DENIED"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    @Test
    void unauthenticatedRequestsAreRejected() throws Exception {
        TestActor owner = createActor("asset-unauthenticated-owner");
        AssetView asset = assetService.registerImageAsset(owner.userId(), imageUrl("/images/generated.png"), 7004L);

        mockMvc.perform(get(API_PATH + "/assets/{assetId}", asset.id()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mockMvc.perform(get(API_PATH + "/assets/{assetId}/content", asset.id()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void metadataOnlyAssetWithoutLocalContentReturnsNotFound() throws Exception {
        TestActor owner = createActor("asset-no-content");
        String url = "https://cdn.example.test/metadata-only.png";
        jdbcTemplate.update(
                "insert into rh_asset (owner_user_id, kind, url, source_task_id, created_at)"
                        + " values (?, 'IMAGE', ?, ?, current_timestamp)",
                owner.userId(),
                url,
                7005L);
        Long assetId = jdbcTemplate.queryForObject(
                "select id from rh_asset where owner_user_id = ? and url = ?",
                Long.class,
                owner.userId(),
                url);

        mockMvc.perform(get(API_PATH + "/assets/{assetId}", assetId).with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasLocalContent").value(false))
                .andExpect(jsonPath("$.sizeBytes").doesNotExist());
        mockMvc.perform(get(API_PATH + "/assets/{assetId}/content", assetId).with(owner.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSET_CONTENT_NOT_FOUND"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    @Test
    void missingStoredFileReturnsNotFound() throws Exception {
        TestActor owner = createActor("asset-missing-file");
        AssetView asset = assetService.registerImageAsset(owner.userId(), imageUrl("/images/generated.png"), 7006L);
        String storageKey = jdbcTemplate.queryForObject(
                "select storage_key from rh_asset where id = ?", String.class, asset.id());
        Files.delete(STORAGE_ROOT.resolve(storageKey));

        mockMvc.perform(get(API_PATH + "/assets/{assetId}/content", asset.id()).with(owner.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSET_CONTENT_NOT_FOUND"));
    }

    @Test
    void downloadFailureThrowsDomainExceptionAndLeavesNoAsset() throws Exception {
        TestActor owner = createActor("asset-download-failure");
        String url = imageUrl("/images/missing.png");

        assertThatThrownBy(() -> assetService.registerImageAsset(owner.userId(), url, 7007L))
                .isInstanceOfSatisfying(AssetContentException.class, exception ->
                        assertThat(exception.code()).isEqualTo("ASSET_DOWNLOAD_FAILED"))
                .hasMessageContaining("404");

        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from rh_asset where owner_user_id = ?", Integer.class, owner.userId());
        assertThat(count).isZero();
    }

    @Test
    void nonHttpUrlIsRejectedWithoutStoring() throws Exception {
        TestActor owner = createActor("asset-invalid-scheme");

        assertThatThrownBy(() -> assetService.registerImageAsset(owner.userId(), "file:///etc/hosts", 7008L))
                .isInstanceOfSatisfying(AssetContentException.class, exception ->
                        assertThat(exception.code()).isEqualTo("INVALID_ASSET_URL"))
                .hasMessageContaining("http");

        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from rh_asset where owner_user_id = ?", Integer.class, owner.userId());
        assertThat(count).isZero();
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

    private static String imageUrl(String path) {
        return "http://127.0.0.1:" + imageServer.getAddress().getPort() + path;
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 digest is not available.", exception);
        }
    }

    private static Path createStorageRoot() {
        try {
            return Files.createTempDirectory("right-hand-asset-storage-");
        } catch (IOException exception) {
            throw new IllegalStateException("Temporary asset storage directory could not be created.", exception);
        }
    }

    private record TestActor(RequestPostProcessor caller, long userId) {
    }
}
