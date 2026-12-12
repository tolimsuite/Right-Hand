package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.error.CanvasErrorCode;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.asset.ObjectStorage;
import cn.tolim.righthand.canvas.transfer.ChunkedUploadService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;

class UploadControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");

    @TempDir
    Path tempDirectory;

    private final Assets assets = new Assets();
    private final Storage storage = new Storage();
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        ChunkedUploadService uploadService = new ChunkedUploadService(assets, storage, new ObjectMapper(),
                tempDirectory, 4, Duration.ofHours(1), 16, Clock.fixed(NOW, ZoneOffset.UTC));
        mockMvc = MockMvcBuilders
                .standaloneSetup(new UploadController(uploadService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addFilters(new RequestContextFilter())
                .build();
    }

    @Test
    void initUploadChunksAndCompleteStoresTheAsset() throws Exception {
        String uploadId = initUpload("{\"mediaType\":\"image/png\",\"totalSize\":10}");

        putChunk(uploadId, 1, "efgh").andExpect(status().isNoContent());
        putChunk(uploadId, 0, "abcd").andExpect(status().isNoContent());
        putChunk(uploadId, 2, "ab").andExpect(status().isNoContent());

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/uploads/{uploadId}", uploadId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.uploadId").value(uploadId))
                .andExpect(jsonPath("$.mediaType").value("image/png"))
                .andExpect(jsonPath("$.totalSize").value(10))
                .andExpect(jsonPath("$.chunkSizeLimit").value(4))
                .andExpect(jsonPath("$.receivedChunks").value(3))
                .andExpect(jsonPath("$.requiredChunks").value(3));

        MvcResult completed = mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/uploads/{uploadId}/complete", uploadId))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, startsWith("/apis/right-hand.tolim.cn/v1/assets/")))
                .andExpect(jsonPath("$.mediaType").value("image/png"))
                .andExpect(jsonPath("$.sizeBytes").value(10))
                .andExpect(jsonPath("$.sha256").isNotEmpty())
                .andExpect(jsonPath("$.taskId").doesNotExist())
                .andReturn();

        String assetId = JsonPath.read(completed.getResponse().getContentAsString(), "$.assetId");
        MediaAsset asset = assets.findById(Id.of(assetId)).orElseThrow();
        assertEquals("abcdefghab", new String(storage.contents.get(asset.uri()), StandardCharsets.UTF_8));
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/uploads/{uploadId}", uploadId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CanvasErrorCode.UPLOAD_SESSION_NOT_FOUND.code()));
    }

    @Test
    void initReturns201WithTheSessionAndItsChunkLimit() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/uploads")
                        .contentType(APPLICATION_JSON)
                        .content("{\"mediaType\":\"video/mp4\",\"totalSize\":16}"))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, startsWith("/apis/right-hand.tolim.cn/v1/uploads/")))
                .andExpect(jsonPath("$.uploadId").isNotEmpty())
                .andExpect(jsonPath("$.chunkSizeLimit").value(4));
    }

    @Test
    void initRejectsAMissingMediaType() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/uploads").contentType(APPLICATION_JSON).content("{\"totalSize\":10}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));
    }

    @Test
    void initRejectsATotalSizeBeyondTheConfiguredMaximum() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/uploads")
                        .contentType(APPLICATION_JSON)
                        .content("{\"mediaType\":\"image/png\",\"totalSize\":17}"))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.code").value(CanvasErrorCode.UPLOAD_TOO_LARGE.code()));
    }

    @Test
    void putChunkRejectsAnOversizedChunk() throws Exception {
        String uploadId = initUpload("{\"mediaType\":\"image/png\",\"totalSize\":10}");

        putChunk(uploadId, 0, "abcde")
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.code").value(CanvasErrorCode.UPLOAD_TOO_LARGE.code()));
    }

    @Test
    void putChunkRejectsAMalformedIndex() throws Exception {
        String uploadId = initUpload("{\"mediaType\":\"image/png\",\"totalSize\":10}");

        mockMvc.perform(put("/apis/right-hand.tolim.cn/v1/uploads/{uploadId}/chunks/{index}", uploadId, "abc")
                        .contentType(MediaType.APPLICATION_OCTET_STREAM)
                        .content("abcd"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CanvasErrorCode.UPLOAD_CHUNK_INVALID.code()));
    }

    @Test
    void putChunkRejectsAnUnknownSession() throws Exception {
        putChunk(Id.generate().value(), 0, "abcd")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CanvasErrorCode.UPLOAD_SESSION_NOT_FOUND.code()));
    }

    @Test
    void completeRejectsMissingChunks() throws Exception {
        String uploadId = initUpload("{\"mediaType\":\"image/png\",\"totalSize\":10}");
        putChunk(uploadId, 0, "abcd").andExpect(status().isNoContent());

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/uploads/{uploadId}/complete", uploadId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CanvasErrorCode.UPLOAD_CHUNK_INVALID.code()));
    }

    @Test
    void cancelReturns204AndRemovesTheSession() throws Exception {
        String uploadId = initUpload("{\"mediaType\":\"image/png\",\"totalSize\":4}");

        mockMvc.perform(delete("/apis/right-hand.tolim.cn/v1/uploads/{uploadId}", uploadId))
                .andExpect(status().isNoContent());

        mockMvc.perform(delete("/apis/right-hand.tolim.cn/v1/uploads/{uploadId}", uploadId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CanvasErrorCode.UPLOAD_SESSION_NOT_FOUND.code()));
    }

    private String initUpload(String body) throws Exception {
        MvcResult result = mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/uploads").contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.uploadId");
    }

    private org.springframework.test.web.servlet.ResultActions putChunk(String uploadId, int index, String content)
            throws Exception {
        return mockMvc.perform(put("/apis/right-hand.tolim.cn/v1/uploads/{uploadId}/chunks/{index}", uploadId, index)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .content(content));
    }

    private static final class Assets implements AssetRepository {

        private final Map<Id, MediaAsset> saved = new LinkedHashMap<>();

        @Override
        public void save(MediaAsset asset) {
            saved.put(asset.assetId(), asset);
        }

        @Override
        public Optional<MediaAsset> findById(Id assetId) {
            return Optional.ofNullable(saved.get(assetId));
        }

        @Override
        public List<MediaAsset> findByTask(Id taskId) {
            return saved.values().stream().filter(asset -> taskId.equals(asset.taskId())).toList();
        }

        @Override
        public List<MediaAsset> findByCanvas(Id canvasId) {
            return saved.values().stream().filter(asset -> canvasId.equals(asset.canvasId())).toList();
        }

        @Override
        public void softDelete(Id assetId, Instant at) {
            saved.remove(assetId);
        }

        @Override
        public List<MediaAsset> findDeletedBefore(Instant cutoff, int limit) {
            return List.of();
        }

        @Override
        public void purge(Id assetId) {
            saved.remove(assetId);
        }
    }

    private static final class Storage implements ObjectStorage {

        private final Map<String, byte[]> contents = new LinkedHashMap<>();

        @Override
        public String put(byte[] content, String mediaType) {
            String uri = "memory://assets/" + Id.generate().value();
            contents.put(uri, content);
            return uri;
        }

        @Override
        public Optional<byte[]> get(String uri) {
            return Optional.ofNullable(contents.get(uri));
        }

        @Override
        public Optional<byte[]> getRange(String uri, long offset, int length) {
            return Optional.empty();
        }

        @Override
        public boolean delete(String uri) {
            return contents.remove(uri) != null;
        }

        @Override
        public Optional<String> presign(String uri, Duration ttl) {
            return Optional.empty();
        }
    }
}
