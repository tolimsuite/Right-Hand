package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.transfer.AssetContentAccessService;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.canvas.CanvasShare;
import cn.tolim.righthand.domain.canvas.CanvasShareField;
import cn.tolim.righthand.domain.canvas.ShareRepository;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.asset.ObjectStorage;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;

class AssetControllerTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-11T00:00:00Z");
    private static final Instant DELETED_AT = Instant.parse("2027-01-01T00:00:00Z");
    private static final String SHA256 = "a".repeat(64);
    private static final byte[] CONTENT = "0123".getBytes(StandardCharsets.UTF_8);
    private static final Principal ALICE = () -> "alice";

    private final InMemoryAssetRepository assets = new InMemoryAssetRepository();
    private final InMemoryObjectStorage storage = new InMemoryObjectStorage();
    private final InMemoryShares shares = new InMemoryShares();
    private final AssetContentAccessService contentAccess = new AssetContentAccessService(shares,
            Clock.fixed(DELETED_AT, ZoneOffset.UTC));
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new AssetController(assets, storage, contentAccess,
                    Clock.fixed(DELETED_AT, ZoneOffset.UTC)))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void taskAssetsReturnTheStoredRepresentation() throws Exception {
        Id taskId = Id.generate();
        Id canvasId = Id.generate();
        MediaAsset asset = new MediaAsset(Id.generate(), taskId, canvasId, "memory://assets/v.mp4", "video/mp4",
                2048L, 640, 480, 1500L, SHA256, CREATED_AT);
        assets.save(asset);

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/assets/tasks/{taskId}", taskId.value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assets.length()").value(1))
                .andExpect(jsonPath("$.assets[0].assetId").value(asset.assetId().value()))
                .andExpect(jsonPath("$.assets[0].uri").value("memory://assets/v.mp4"))
                .andExpect(jsonPath("$.assets[0].mediaType").value("video/mp4"))
                .andExpect(jsonPath("$.assets[0].sizeBytes").value(2048))
                .andExpect(jsonPath("$.assets[0].width").value(640))
                .andExpect(jsonPath("$.assets[0].height").value(480))
                .andExpect(jsonPath("$.assets[0].durationMillis").value(1500))
                .andExpect(jsonPath("$.assets[0].sha256").value(SHA256))
                .andExpect(jsonPath("$.assets[0].createdAt").value("2026-12-11T00:00:00Z"));
    }

    @Test
    void canvasAssetsReturnOnlyAssetsOfThatCanvas() throws Exception {
        Id canvasId = Id.generate();
        MediaAsset asset = new MediaAsset(Id.generate(), null, canvasId, "memory://assets/a.png", "image/png",
                10L, null, null, null, null, CREATED_AT);
        assets.save(asset);
        assets.save(new MediaAsset(Id.generate(), null, Id.generate(), "memory://assets/b.png", "image/png",
                10L, null, null, null, null, CREATED_AT));

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/assets/canvases/{canvasId}", canvasId.value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assets.length()").value(1))
                .andExpect(jsonPath("$.assets[0].assetId").value(asset.assetId().value()))
                .andExpect(jsonPath("$.assets[0].width").isEmpty())
                .andExpect(jsonPath("$.assets[0].durationMillis").isEmpty())
                .andExpect(jsonPath("$.assets[0].sha256").isEmpty());
    }

    @Test
    void canvasAssetsReturnAnEmptyListWithoutAssets() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/assets/canvases/{canvasId}", Id.generate().value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assets.length()").value(0));
    }

    @Test
    void contentStreamsTheStoredBytesWithTheStoredMediaType() throws Exception {
        MediaAsset asset = storedAsset("memory://assets/a.png", CONTENT);

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/assets/{assetId}/content", asset.assetId().value())
                        .principal(ALICE))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(header().string(HttpHeaders.ACCEPT_RANGES, "bytes"))
                .andExpect(content().bytes(CONTENT));
    }

    @Test
    void contentReturnsTheRequestedByteRange() throws Exception {
        MediaAsset asset = storedAsset("memory://assets/a.png", CONTENT);

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/assets/{assetId}/content", asset.assetId().value())
                        .principal(ALICE)
                        .header(HttpHeaders.RANGE, "bytes=1-2"))
                .andExpect(status().isPartialContent())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(header().string(HttpHeaders.ACCEPT_RANGES, "bytes"))
                .andExpect(header().string(HttpHeaders.CONTENT_RANGE, "bytes 1-2/4"))
                .andExpect(content().bytes("12".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void contentSupportsSuffixAndOpenEndedRanges() throws Exception {
        MediaAsset asset = storedAsset("memory://assets/a.png", CONTENT);

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/assets/{assetId}/content", asset.assetId().value())
                        .principal(ALICE)
                        .header(HttpHeaders.RANGE, "bytes=-2"))
                .andExpect(status().isPartialContent())
                .andExpect(header().string(HttpHeaders.CONTENT_RANGE, "bytes 2-3/4"))
                .andExpect(content().bytes("23".getBytes(StandardCharsets.UTF_8)));

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/assets/{assetId}/content", asset.assetId().value())
                        .principal(ALICE)
                        .header(HttpHeaders.RANGE, "bytes=2-"))
                .andExpect(status().isPartialContent())
                .andExpect(header().string(HttpHeaders.CONTENT_RANGE, "bytes 2-3/4"))
                .andExpect(content().bytes("23".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void contentTruncatesARangeBeyondASingleResponseBody() throws Exception {
        MediaAsset asset = new MediaAsset(Id.generate(), null, null, "memory://assets/large.mp4", "video/mp4",
                5_000_000_000L, null, null, null, null, CREATED_AT);
        assets.save(asset);
        storage.contents.put("memory://assets/large.mp4", CONTENT);

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/assets/{assetId}/content", asset.assetId().value())
                        .principal(ALICE)
                        .header(HttpHeaders.RANGE, "bytes=0-"))
                .andExpect(status().isPartialContent())
                .andExpect(header().string(HttpHeaders.CONTENT_RANGE,
                        "bytes 0-" + (Integer.MAX_VALUE - 1) + "/5000000000"));
    }

    @Test
    void contentRejectsARangeOutsideTheStoredContent() throws Exception {
        MediaAsset asset = storedAsset("memory://assets/a.png", CONTENT);

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/assets/{assetId}/content", asset.assetId().value())
                        .principal(ALICE)
                        .header(HttpHeaders.RANGE, "bytes=10-20"))
                .andExpect(status().isRequestedRangeNotSatisfiable())
                .andExpect(jsonPath("$.code").value("RANGE_NOT_SATISFIABLE"));
    }

    @Test
    void contentRejectsAMalformedOrMultiPartRange() throws Exception {
        MediaAsset asset = storedAsset("memory://assets/a.png", CONTENT);

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/assets/{assetId}/content", asset.assetId().value())
                        .principal(ALICE)
                        .header(HttpHeaders.RANGE, "bytes=abc"))
                .andExpect(status().isRequestedRangeNotSatisfiable());
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/assets/{assetId}/content", asset.assetId().value())
                        .principal(ALICE)
                        .header(HttpHeaders.RANGE, "bytes=0-1,3-4"))
                .andExpect(status().isRequestedRangeNotSatisfiable());
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/assets/{assetId}/content", asset.assetId().value())
                        .principal(ALICE)
                        .header(HttpHeaders.RANGE, "items=0-1"))
                .andExpect(status().isRequestedRangeNotSatisfiable());
    }

    @Test
    void headReportsTheStoredLengthWithoutABody() throws Exception {
        MediaAsset asset = storedAsset("memory://assets/a.png", CONTENT);

        mockMvc.perform(head("/apis/right-hand.tolim.cn/v1/assets/{assetId}/content", asset.assetId().value())
                        .principal(ALICE))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(header().string(HttpHeaders.CONTENT_LENGTH, "4"))
                .andExpect(header().string(HttpHeaders.ACCEPT_RANGES, "bytes"))
                .andExpect(content().string(""));
    }

    @Test
    void headOfAnUnknownAssetReturns404() throws Exception {
        mockMvc.perform(head("/apis/right-hand.tolim.cn/v1/assets/{assetId}/content", Id.generate().value())
                        .principal(ALICE))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteSoftDeletesTheAssetAndReturnsNoContent() throws Exception {
        MediaAsset asset = storedAsset("memory://assets/a.png", CONTENT);

        mockMvc.perform(delete("/apis/right-hand.tolim.cn/v1/assets/{assetId}", asset.assetId().value()))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        assertEquals(asset.assetId(), assets.softDeletedId);
        assertEquals(DELETED_AT, assets.softDeletedAt);
    }

    @Test
    void deleteRejectsAnInvalidAssetId() throws Exception {
        mockMvc.perform(delete("/apis/right-hand.tolim.cn/v1/assets/{assetId}", "not-an-id"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void presignReturnsTheAdapterUrlWithTheDefaultTtl() throws Exception {
        MediaAsset asset = storedAsset("memory://assets/a.png", CONTENT);
        storage.presignedUrl = "https://canvas-assets.example/a.png?sig=abc";

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/{assetId}/presign", asset.assetId().value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value("https://canvas-assets.example/a.png?sig=abc"));

        assertEquals(List.of(Duration.ofMinutes(5)), storage.requestedTtls);
    }

    @Test
    void presignUsesTheRequestedTtl() throws Exception {
        MediaAsset asset = storedAsset("memory://assets/a.png", CONTENT);
        storage.presignedUrl = "https://canvas-assets.example/a.png?sig=abc";

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/{assetId}/presign", asset.assetId().value())
                        .contentType(APPLICATION_JSON)
                        .content("{\"ttlSeconds\":60}"))
                .andExpect(status().isOk());

        assertEquals(List.of(Duration.ofSeconds(60)), storage.requestedTtls);
    }

    @Test
    void presignRejectsAnOutOfRangeTtl() throws Exception {
        MediaAsset asset = storedAsset("memory://assets/a.png", CONTENT);

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/{assetId}/presign", asset.assetId().value())
                        .contentType(APPLICATION_JSON)
                        .content("{\"ttlSeconds\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void presignOfAnAdapterWithoutSignedUrlsReturnsServiceUnavailable() throws Exception {
        MediaAsset asset = storedAsset("memory://assets/a.png", CONTENT);

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/{assetId}/presign", asset.assetId().value()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1012"));
    }

    @Test
    void presignOfAnUnknownAssetReturns404() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/{assetId}/presign", Id.generate().value()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1008"));
    }

    @Test
    void contentOfAnUnknownAssetReturns404() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/assets/{assetId}/content", Id.generate().value())
                        .principal(ALICE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1008"));
    }

    @Test
    void contentOfAnAssetWithoutStoredBytesReturns404() throws Exception {
        MediaAsset asset = new MediaAsset(Id.generate(), null, null, "memory://assets/missing.png", "image/png",
                4L, null, null, null, null, CREATED_AT);
        assets.save(asset);

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/assets/{assetId}/content", asset.assetId().value())
                        .principal(ALICE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1008"));
    }

    @Test
    void contentRejectsAnInvalidAssetId() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/assets/{assetId}/content", "not-an-id")
                        .principal(ALICE))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void anonymousContentWithoutAShareTokenIsRejected() throws Exception {
        MediaAsset asset = storedAsset("memory://assets/a.png", CONTENT);

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/assets/{assetId}/content", asset.assetId().value()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1006"));
    }

    @Test
    void anonymousContentWithAShareOfItsCanvasIsReadable() throws Exception {
        Id canvasId = Id.generate();
        MediaAsset asset = storedAsset(canvasId, "memory://assets/a.png", CONTENT);
        String token = shares.store(canvasId, CanvasShareField.all(), null);

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/assets/{assetId}/content", asset.assetId().value())
                        .param("share", token))
                .andExpect(status().isOk())
                .andExpect(content().bytes(CONTENT));
    }

    @Test
    void anonymousContentWithAShareOfAnotherCanvasIsForbidden() throws Exception {
        MediaAsset asset = storedAsset(Id.generate(), "memory://assets/a.png", CONTENT);
        String token = shares.store(Id.generate(), CanvasShareField.all(), null);

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/assets/{assetId}/content", asset.assetId().value())
                        .param("share", token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1007"));
    }

    @Test
    void anonymousAuthenticationTokensStillNeedAShareToken() throws Exception {
        MediaAsset asset = storedAsset("memory://assets/a.png", CONTENT);
        AnonymousAuthenticationToken anonymous = new AnonymousAuthenticationToken("key", "anonymousUser",
                List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS")));

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/assets/{assetId}/content", asset.assetId().value())
                        .principal(anonymous))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1006"));
    }

    @Test
    void anonymousContentWithAnUnknownShareTokenIsRejected() throws Exception {
        MediaAsset asset = storedAsset(Id.generate(), "memory://assets/a.png", CONTENT);

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/assets/{assetId}/content", asset.assetId().value())
                        .param("share", "b".repeat(43)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1006"));
    }

    @Test
    void anonymousContentWithAnExpiredShareIsRejected() throws Exception {
        Id canvasId = Id.generate();
        MediaAsset asset = storedAsset(canvasId, "memory://assets/a.png", CONTENT);
        String token = shares.store(canvasId, CanvasShareField.all(), DELETED_AT);

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/assets/{assetId}/content", asset.assetId().value())
                        .param("share", token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1006"));
    }

    @Test
    void aShareWithoutTheNodeFieldDoesNotExposeAssets() throws Exception {
        Id canvasId = Id.generate();
        MediaAsset asset = storedAsset(canvasId, "memory://assets/a.png", CONTENT);
        String token = shares.store(canvasId, Set.of(CanvasShareField.TITLE), null);

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/assets/{assetId}/content", asset.assetId().value())
                        .param("share", token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1007"));
    }

    @Test
    void anonymousHeadAlsoRequiresAShareForItsCanvas() throws Exception {
        Id canvasId = Id.generate();
        MediaAsset asset = storedAsset(canvasId, "memory://assets/a.png", CONTENT);
        String token = shares.store(canvasId, CanvasShareField.all(), null);

        mockMvc.perform(head("/apis/right-hand.tolim.cn/v1/assets/{assetId}/content", asset.assetId().value()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(head("/apis/right-hand.tolim.cn/v1/assets/{assetId}/content", asset.assetId().value())
                        .param("share", token))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_LENGTH, "4"));
    }

    private MediaAsset storedAsset(String uri, byte[] content) {
        MediaAsset asset = new MediaAsset(Id.generate(), null, null, uri, "image/png", content.length,
                null, null, null, null, CREATED_AT);
        assets.save(asset);
        storage.contents.put(uri, content);
        return asset;
    }

    private MediaAsset storedAsset(Id canvasId, String uri, byte[] content) {
        MediaAsset asset = new MediaAsset(Id.generate(), null, canvasId, uri, "image/png", content.length,
                null, null, null, null, CREATED_AT);
        assets.save(asset);
        storage.contents.put(uri, content);
        return asset;
    }

    private static final class InMemoryAssetRepository implements AssetRepository {

        private final Map<Id, MediaAsset> assets = new LinkedHashMap<>();
        private Id softDeletedId;
        private Instant softDeletedAt;

        @Override
        public void save(MediaAsset asset) {
            assets.put(asset.assetId(), asset);
        }

        @Override
        public Optional<MediaAsset> findById(Id assetId) {
            return Optional.ofNullable(assets.get(assetId));
        }

        @Override
        public List<MediaAsset> findByTask(Id taskId) {
            return assets.values().stream()
                    .filter(asset -> taskId.equals(asset.taskId()))
                    .toList();
        }

        @Override
        public List<MediaAsset> findByCanvas(Id canvasId) {
            return assets.values().stream()
                    .filter(asset -> canvasId.equals(asset.canvasId()))
                    .toList();
        }

        @Override
        public void softDelete(Id assetId, Instant at) {
            softDeletedId = assetId;
            softDeletedAt = at;
        }

        @Override
        public List<MediaAsset> findDeletedBefore(Instant cutoff, int limit) {
            return List.of();
        }

        @Override
        public void purge(Id assetId) {
            assets.remove(assetId);
        }
    }

    private static final class InMemoryShares implements ShareRepository {

        private final Map<String, CanvasShare> byToken = new LinkedHashMap<>();
        private int counter;

        String store(Id canvasId, Set<CanvasShareField> fields, Instant expiresAt) {
            byte[] seed = new byte[32];
            seed[0] = (byte) counter++;
            String token = Base64.getUrlEncoder().withoutPadding().encodeToString(seed);
            save(new CanvasShare(Id.generate(), canvasId, token, CREATED_AT, expiresAt, fields));
            return token;
        }

        @Override
        public void save(CanvasShare share) {
            byToken.put(share.token(), share);
        }

        @Override
        public Optional<CanvasShare> findByToken(String token) {
            return Optional.ofNullable(byToken.get(token));
        }

        @Override
        public List<CanvasShare> findByCanvas(Id canvasId) {
            return byToken.values().stream().filter(share -> canvasId.equals(share.canvasId())).toList();
        }

        @Override
        public boolean revoke(Id shareId) {
            return byToken.values().removeIf(share -> shareId.equals(share.shareId()));
        }
    }

    private static final class InMemoryObjectStorage implements ObjectStorage {

        private final Map<String, byte[]> contents = new HashMap<>();
        private final List<Duration> requestedTtls = new ArrayList<>();
        private String presignedUrl;

        @Override
        public String put(byte[] content, String mediaType) {
            String uri = "memory://assets/" + UUID.randomUUID();
            contents.put(uri, content);
            return uri;
        }

        @Override
        public Optional<byte[]> get(String uri) {
            return Optional.ofNullable(contents.get(uri));
        }

        @Override
        public Optional<byte[]> getRange(String uri, long offset, int length) {
            byte[] content = contents.get(uri);
            if (content == null || offset >= content.length) {
                return Optional.empty();
            }
            int end = (int) Math.min(content.length, offset + length);
            return Optional.of(Arrays.copyOfRange(content, (int) offset, end));
        }

        @Override
        public boolean delete(String uri) {
            return contents.remove(uri) != null;
        }

        @Override
        public Optional<String> presign(String uri, Duration ttl) {
            requestedTtls.add(ttl);
            return Optional.ofNullable(presignedUrl);
        }
    }
}
