package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.asset.ObjectStorage;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasDocument;
import cn.tolim.righthand.domain.canvas.CanvasDocumentRepository;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.canvas.transfer.CanvasExportService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;

class ExportControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");
    private static final Id CANVAS_ID = Id.of("22222222-2222-2222-2222-222222222222");
    private static final byte[] PNG_BYTES = "png-bytes".getBytes(StandardCharsets.UTF_8);

    private final Canvases canvases = new Canvases();
    private final Assets assets = new Assets();
    private final Storage storage = new Storage();
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new ExportController(new CanvasExportService(canvases, canvases, assets, storage,
                    new ObjectMapper(), Clock.fixed(NOW, ZoneOffset.UTC))))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void exportReturnsTheZipArchiveAsAnAttachment() throws Exception {
        canvases.store(new Canvas(CANVAS_ID, 4, List.of(), List.of()));
        canvases.store(CANVAS_ID, new CanvasDocument("Board", Map.of("x", 0, "y", 0, "zoom", 1)));
        MediaAsset asset = new MediaAsset(Id.generate(), null, CANVAS_ID, "memory://assets/a.png", "image/png",
                PNG_BYTES.length, null, null, null, "b".repeat(64), NOW);
        assets.save(asset);
        storage.contents.put("memory://assets/a.png", PNG_BYTES);

        byte[] archive = mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/export", CANVAS_ID.value()))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/zip"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        startsWith("attachment; filename=\"canvas-" + CANVAS_ID.value())))
                .andReturn()
                .getResponse()
                .getContentAsByteArray();

        Map<String, byte[]> entries = unzip(archive);
        assertEquals(List.of("manifest.json", "canvas.json", "assets/" + asset.assetId().value() + ".png"),
                new ArrayList<>(entries.keySet()));
    }

    @Test
    void exportReturns404ForAMissingCanvas() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/export", CANVAS_ID.value()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.NOT_FOUND.code()));
    }

    private static Map<String, byte[]> unzip(byte[] archive) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(archive))) {
            ZipEntry entry = zip.getNextEntry();
            while (entry != null) {
                entries.put(entry.getName(), zip.readAllBytes());
                entry = zip.getNextEntry();
            }
        }
        assertTrue(entries.containsKey("manifest.json"));
        return entries;
    }

    private static final class Canvases implements CanvasRepository, CanvasDocumentRepository {

        private final Map<Id, Canvas> canvases = new LinkedHashMap<>();
        private final Map<Id, CanvasDocument> documents = new LinkedHashMap<>();

        @Override
        public Optional<Canvas> findById(Id canvasId) {
            return Optional.ofNullable(canvases.get(canvasId));
        }

        @Override
        public List<Canvas> findAll(int limit, int offset) {
            return List.copyOf(canvases.values());
        }

        @Override
        public long count() {
            return canvases.size();
        }

        @Override
        public void save(Canvas canvas, long expectedVersion) {
            canvases.put(canvas.id(), canvas);
        }

        @Override
        public void delete(Id canvasId) {
            canvases.remove(canvasId);
        }

        @Override
        public Optional<CanvasDocument> findByCanvasId(Id canvasId) {
            return Optional.ofNullable(documents.get(canvasId));
        }

        @Override
        public void save(Id canvasId, CanvasDocument document, long expectedVersion) {
            documents.put(canvasId, document);
        }

        void store(Canvas canvas) {
            canvases.put(canvas.id(), canvas);
        }

        void store(Id canvasId, CanvasDocument document) {
            documents.put(canvasId, document);
        }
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
            throw new AssertionError("export must not write to storage");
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
