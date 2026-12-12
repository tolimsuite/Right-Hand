package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.error.CanvasErrorCode;
import cn.tolim.righthand.canvas.transfer.CanvasImportService;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.asset.ObjectStorage;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasDocument;
import cn.tolim.righthand.domain.canvas.CanvasEdge;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import cn.tolim.righthand.canvas.transfer.CanvasExportService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;

class CanvasImportControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");
    private static final Id CANVAS_ID = Id.of("22222222-2222-2222-2222-222222222222");
    private static final Id SOURCE_NODE_ID = Id.of("33333333-3333-3333-3333-333333333333");
    private static final Id TARGET_NODE_ID = Id.of("44444444-4444-4444-4444-444444444444");
    private static final Id EDGE_ID = Id.of("55555555-5555-5555-5555-555555555555");
    private static final Id ASSET_ID = Id.of("66666666-6666-6666-6666-666666666666");
    private static final String ASSET_URI = "memory://assets/source.png";
    private static final byte[] PNG_BYTES = "png-bytes".getBytes(StandardCharsets.UTF_8);
    private static final String SHA256 = sha256(PNG_BYTES);
    private static final MediaType ZIP = MediaType.parseMediaType("application/zip");

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final InMemoryCanvasFixture canvases = new InMemoryCanvasFixture();
    private final Assets assets = new Assets();
    private final Storage storage = new Storage();
    private final CanvasExportService exportService = new CanvasExportService(canvases, canvases, assets,
            storage, objectMapper, Clock.fixed(NOW, ZoneOffset.UTC));
    private final CanvasImportService importService = new CanvasImportService(canvases, canvases, assets,
            storage, objectMapper, Clock.fixed(NOW, ZoneOffset.UTC), 1_000_000, 2_000_000);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new CanvasImportController(importService),
                    new CanvasController(canvases, canvases, canvases))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @BeforeEach
    void storeSourceCanvas() {
        canvases.store(new Canvas(CANVAS_ID, 7,
                List.of(new CanvasNode(SOURCE_NODE_ID, "image", 10, 20, 640, 360,
                                Map.of("content", ASSET_URI)),
                        new CanvasNode(TARGET_NODE_ID, "text", 700, 20, 200, 100,
                                Map.of("content", "hello"))),
                List.of(new CanvasEdge(EDGE_ID, SOURCE_NODE_ID, TARGET_NODE_ID, "arrow",
                        Map.of("label", "link")))));
        canvases.store(CANVAS_ID, new CanvasDocument("Board", Map.of("x", 0, "y", 0, "zoom", 2)));
        assets.save(new MediaAsset(ASSET_ID, null, CANVAS_ID, ASSET_URI, "image/png", PNG_BYTES.length,
                null, null, null, SHA256, NOW));
        storage.put(ASSET_URI, PNG_BYTES);
    }

    @Test
    void importRoundTripsTheExportArchiveIntoANewCanvas() throws Exception {
        MvcResult result = mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/import")
                        .contentType(ZIP)
                        .content(exportService.export(CANVAS_ID)))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, startsWith("/apis/right-hand.tolim.cn/v1/canvases/")))
                .andExpect(jsonPath("$.title").value("Board"))
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.viewport.zoom").value(2))
                .andExpect(jsonPath("$.nodes.length()").value(2))
                .andExpect(jsonPath("$.nodes[0].type").value("image"))
                .andExpect(jsonPath("$.nodes[0].x").value(10.0))
                .andExpect(jsonPath("$.nodes[1].type").value("text"))
                .andExpect(jsonPath("$.edges.length()").value(1))
                .andExpect(jsonPath("$.edges[0].type").value("arrow"))
                .andReturn();

        String importedCanvasId = JsonPath.read(result.getResponse().getContentAsString(), "$.canvasId");
        assertNotEquals(CANVAS_ID.value(), importedCanvasId);
        assertEquals("/apis/right-hand.tolim.cn/v1/canvases/" + importedCanvasId, result.getResponse().getHeader(HttpHeaders.LOCATION));

        Canvas imported = canvases.findById(Id.of(importedCanvasId)).orElseThrow();
        assertEquals(0, imported.version());
        assertEquals(2, imported.nodes().size());
        assertNotEquals(SOURCE_NODE_ID, imported.nodes().getFirst().id());
        assertEquals(imported.nodes().get(0).id(), imported.edges().getFirst().sourceNodeId());
        assertEquals(imported.nodes().get(1).id(), imported.edges().getFirst().targetNodeId());
        assertEquals("Board", canvases.findByCanvasId(imported.id()).orElseThrow().title());

        List<MediaAsset> importedAssets = assets.findByCanvas(imported.id());
        assertEquals(1, importedAssets.size());
        MediaAsset reimported = importedAssets.getFirst();
        assertNotEquals(ASSET_ID, reimported.assetId());
        assertEquals("image/png", reimported.mediaType());
        assertEquals(PNG_BYTES.length, reimported.sizeBytes());
        assertEquals(SHA256, reimported.sha256());
        assertEquals(reimported.uri(), imported.nodes().getFirst().data().get("content"));
        assertEquals("png-bytes", new String(storage.contents.get(reimported.uri()), StandardCharsets.UTF_8));

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}", importedCanvasId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canvasId").value(importedCanvasId))
                .andExpect(jsonPath("$.title").value("Board"))
                .andExpect(jsonPath("$.nodes.length()").value(2))
                .andExpect(jsonPath("$.edges.length()").value(1));
    }

    @Test
    void importAcceptsNodeTypesOutsideTheCatalog() throws Exception {
        Id customCanvasId = Id.generate();
        canvases.store(new Canvas(customCanvasId, 1,
                List.of(new CanvasNode(SOURCE_NODE_ID, "plugin_custom", 1, 2, 30, 40, Map.of())), List.of()));

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/import")
                        .contentType(ZIP)
                        .content(exportService.export(customCanvasId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nodes[0].type").value("plugin_custom"));
    }

    @Test
    void importRejectsABodyThatIsNotAZipArchive() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/import")
                        .contentType(ZIP)
                        .content("plain text".getBytes(StandardCharsets.UTF_8)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CanvasErrorCode.IMPORT_ARCHIVE_INVALID.code()));
    }

    @Test
    void importRejectsUnknownArchiveEntries() throws Exception {
        Map<String, byte[]> entries = unzip(exportService.export(CANVAS_ID));
        entries.put("notes.txt", "unexpected".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/import")
                        .contentType(ZIP)
                        .content(zip(entries)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CanvasErrorCode.IMPORT_ARCHIVE_INVALID.code()));
        assertEquals(1, canvases.count());
    }

    @Test
    void importRejectsPathTraversalEntries() throws Exception {
        Map<String, byte[]> entries = unzip(exportService.export(CANVAS_ID));
        entries.put("assets/../../escape.png", PNG_BYTES);

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/import")
                        .contentType(ZIP)
                        .content(zip(entries)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CanvasErrorCode.IMPORT_ARCHIVE_INVALID.code()));
        assertEquals(1, canvases.count());
    }

    private static Map<String, byte[]> unzip(byte[] archive) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(archive))) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                entries.put(entry.getName(), zip.readAllBytes());
            }
        }
        return entries;
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static byte[] zip(Map<String, byte[]> entries) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return buffer.toByteArray();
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

        void put(String uri, byte[] content) {
            contents.put(uri, content);
        }
    }
}
