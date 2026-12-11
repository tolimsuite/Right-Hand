package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.asset.ObjectStorage;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AssetControllerTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-11T00:00:00Z");
    private static final String SHA256 = "a".repeat(64);

    private final InMemoryAssetRepository assets = new InMemoryAssetRepository();
    private final InMemoryObjectStorage storage = new InMemoryObjectStorage();
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new AssetController(assets, storage))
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

        mockMvc.perform(get("/v1/assets/tasks/{taskId}", taskId.value()))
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

        mockMvc.perform(get("/v1/assets/canvases/{canvasId}", canvasId.value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assets.length()").value(1))
                .andExpect(jsonPath("$.assets[0].assetId").value(asset.assetId().value()))
                .andExpect(jsonPath("$.assets[0].width").isEmpty())
                .andExpect(jsonPath("$.assets[0].durationMillis").isEmpty())
                .andExpect(jsonPath("$.assets[0].sha256").isEmpty());
    }

    @Test
    void canvasAssetsReturnAnEmptyListWithoutAssets() throws Exception {
        mockMvc.perform(get("/v1/assets/canvases/{canvasId}", Id.generate().value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assets.length()").value(0));
    }

    @Test
    void contentStreamsTheStoredBytesWithTheStoredMediaType() throws Exception {
        MediaAsset asset = new MediaAsset(Id.generate(), null, null, "memory://assets/a.png", "image/png",
                4L, null, null, null, null, CREATED_AT);
        assets.save(asset);
        byte[] bytes = {1, 2, 3, 4};
        storage.contents.put(asset.uri(), bytes);

        mockMvc.perform(get("/v1/assets/{assetId}/content", asset.assetId().value()))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(content().bytes(bytes));
    }

    @Test
    void contentOfAnUnknownAssetReturns404() throws Exception {
        mockMvc.perform(get("/v1/assets/{assetId}/content", Id.generate().value()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1008"));
    }

    @Test
    void contentOfAnAssetWithoutStoredBytesReturns404() throws Exception {
        MediaAsset asset = new MediaAsset(Id.generate(), null, null, "memory://assets/missing.png", "image/png",
                4L, null, null, null, null, CREATED_AT);
        assets.save(asset);

        mockMvc.perform(get("/v1/assets/{assetId}/content", asset.assetId().value()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1008"));
    }

    @Test
    void contentRejectsAnInvalidAssetId() throws Exception {
        mockMvc.perform(get("/v1/assets/{assetId}/content", "not-an-id"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    private static final class InMemoryAssetRepository implements AssetRepository {

        private final Map<Id, MediaAsset> assets = new LinkedHashMap<>();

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
    }

    private static final class InMemoryObjectStorage implements ObjectStorage {

        private final Map<String, byte[]> contents = new HashMap<>();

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
    }
}
