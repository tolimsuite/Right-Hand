package cn.tolim.righthand.canvas.transfer;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.asset.ObjectStorage;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasDocument;
import cn.tolim.righthand.domain.canvas.CanvasDocumentRepository;
import cn.tolim.righthand.domain.canvas.CanvasEdge;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CanvasExportServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");
    private static final Id CANVAS_ID = Id.of("22222222-2222-2222-2222-222222222222");
    private static final Id NODE_ID = Id.of("33333333-3333-3333-3333-333333333333");
    private static final byte[] PNG_BYTES = "png-bytes".getBytes(StandardCharsets.UTF_8);

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Canvases canvases = new Canvases();
    private final Assets assets = new Assets();
    private final Storage storage = new Storage();
    private final CanvasExportService service = new CanvasExportService(canvases, canvases, assets, storage,
            objectMapper, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void exportBundlesTheManifestTheCanvasAndTheAssetBytes() throws IOException {
        canvases.store(new Canvas(CANVAS_ID, 7,
                List.of(new CanvasNode(NODE_ID, "text", 1, 2, 30, 40, Map.of("label", "hello"))),
                List.of()));
        canvases.store(CANVAS_ID, new CanvasDocument("Board", Map.of("x", 0, "y", 0, "zoom", 2)));
        MediaAsset asset = asset("image/png", PNG_BYTES);
        assets.save(asset);
        storage.put("memory://assets/one.png", PNG_BYTES);

        Map<String, byte[]> entries = unzip(service.export(CANVAS_ID));

        assertEquals(List.of("manifest.json", "canvas.json", "assets/" + asset.assetId().value() + ".png"),
                new ArrayList<>(entries.keySet()));
        assertArrayEquals(PNG_BYTES, entries.get("assets/" + asset.assetId().value() + ".png"));

        JsonNode manifest = objectMapper.readTree(entries.get("manifest.json"));
        assertEquals(CANVAS_ID.value(), manifest.get("canvasId").asText());
        assertEquals(7, manifest.get("version").asLong());
        assertEquals(NOW.toString(), manifest.get("exportedAt").asText());
        JsonNode manifestAsset = manifest.get("assets").get(0);
        assertEquals(asset.assetId().value(), manifestAsset.get("assetId").asText());
        assertEquals("memory://assets/one.png", manifestAsset.get("uri").asText());
        assertEquals("image/png", manifestAsset.get("mediaType").asText());
        assertEquals(9, manifestAsset.get("sizeBytes").asLong());
        assertEquals(asset.sha256(), manifestAsset.get("sha256").asText());
        assertTrue(manifestAsset.get("included").asBoolean());

        JsonNode canvas = objectMapper.readTree(entries.get("canvas.json"));
        assertEquals(7, canvas.get("version").asLong());
        assertEquals("Board", canvas.get("title").asText());
        assertEquals(2, canvas.get("viewport").get("zoom").asInt());
        assertEquals(NODE_ID.value(), canvas.get("nodes").get(0).get("id").asText());
        assertEquals("text", canvas.get("nodes").get(0).get("type").asText());
        assertEquals(0, canvas.get("edges").size());
    }

    @Test
    void exportMarksAssetsWhoseBytesAreGoneAsNotIncluded() throws IOException {
        canvases.store(new Canvas(CANVAS_ID, 1, List.of(), List.of()));
        MediaAsset asset = asset("video/mp4", new byte[]{1, 2, 3});
        assets.save(asset);

        Map<String, byte[]> entries = unzip(service.export(CANVAS_ID));

        assertFalse(entries.containsKey("assets/" + asset.assetId().value() + ".mp4"));
        JsonNode manifestAsset = objectMapper.readTree(entries.get("manifest.json")).get("assets").get(0);
        assertFalse(manifestAsset.get("included").asBoolean());
    }

    @Test
    void exportUsesTheDefaultExtensionForUnknownMediaTypes() throws IOException {
        canvases.store(new Canvas(CANVAS_ID, 1, List.of(), List.of()));
        MediaAsset asset = asset("application/pdf; charset=binary", "pdf".getBytes(StandardCharsets.UTF_8));
        assets.save(asset);
        storage.put("memory://assets/one.png", "pdf".getBytes(StandardCharsets.UTF_8));

        Map<String, byte[]> entries = unzip(service.export(CANVAS_ID));

        assertTrue(entries.containsKey("assets/" + asset.assetId().value() + ".bin"));
    }

    @Test
    void exportFallsBackToTheDefaultDocument() throws IOException {
        canvases.store(new Canvas(CANVAS_ID, 2, List.of(), List.of()));

        Map<String, byte[]> entries = unzip(service.export(CANVAS_ID));

        JsonNode canvas = objectMapper.readTree(entries.get("canvas.json"));
        assertTrue(canvas.get("title").isNull());
        assertEquals(1, canvas.get("viewport").get("zoom").asInt());
        assertEquals(2, objectMapper.readTree(entries.get("manifest.json")).get("version").asLong());
    }

    @Test
    void exportFailsForAMissingCanvas() {
        BizException exception = assertThrows(BizException.class, () -> service.export(CANVAS_ID));

        assertEquals(CommunalErrorCode.NOT_FOUND, exception.errorCode());
        assertTrue(storage.reads().isEmpty());
    }

    private static void assertArrayEquals(byte[] expected, byte[] actual) {
        assertEquals(expected.length, actual.length);
        for (int index = 0; index < expected.length; index++) {
            assertEquals(expected[index], actual[index]);
        }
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
        return entries;
    }

    private static MediaAsset asset(String mediaType, byte[] content) {
        return new MediaAsset(Id.generate(), null, CANVAS_ID, "memory://assets/one.png", mediaType,
                content.length, null, null, null, "a".repeat(64), NOW);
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
            return assets.values().stream().filter(asset -> taskId.equals(asset.taskId())).toList();
        }

        @Override
        public List<MediaAsset> findByCanvas(Id canvasId) {
            return assets.values().stream().filter(asset -> canvasId.equals(asset.canvasId())).toList();
        }

        @Override
        public void softDelete(Id assetId, Instant at) {
            assets.remove(assetId);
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

    private static final class Storage implements ObjectStorage {

        private final Map<String, byte[]> contents = new LinkedHashMap<>();
        private final List<String> reads = new ArrayList<>();

        @Override
        public String put(byte[] content, String mediaType) {
            throw new AssertionError("export must not write to storage");
        }

        @Override
        public Optional<byte[]> get(String uri) {
            reads.add(uri);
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

        void put(String uri, byte[] content) {
            contents.put(uri, content);
        }

        List<String> reads() {
            return reads;
        }
    }
}
