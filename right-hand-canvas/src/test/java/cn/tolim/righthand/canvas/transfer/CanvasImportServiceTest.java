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
import cn.tolim.righthand.domain.canvas.CanvasNode;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import cn.tolim.righthand.canvas.error.CanvasErrorCode;

class CanvasImportServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");
    private static final Id SOURCE_CANVAS_ID = Id.of("11111111-1111-1111-1111-111111111111");
    private static final Id SOURCE_NODE_ID = Id.of("33333333-3333-3333-3333-333333333333");
    private static final Id TARGET_NODE_ID = Id.of("44444444-4444-4444-4444-444444444444");
    private static final Id SOURCE_EDGE_ID = Id.of("55555555-5555-5555-5555-555555555555");
    private static final Id SOURCE_ASSET_ID = Id.of("66666666-6666-6666-6666-666666666666");
    private static final String SOURCE_URI = "file:///old/assets/one.png";
    private static final byte[] PNG_BYTES = "png-bytes".getBytes(StandardCharsets.UTF_8);

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Canvases canvases = new Canvases();
    private final Assets assets = new Assets();
    private final Storage storage = new Storage();

    private CanvasImportService service(long maxEntryBytes, long maxTotalBytes) {
        return new CanvasImportService(canvases, canvases, assets, storage, objectMapper,
                Clock.fixed(NOW, ZoneOffset.UTC), maxEntryBytes, maxTotalBytes);
    }

    @Test
    void importsTheArchiveAsANewCanvasWithRewrittenAssetReferences() throws IOException {
        CanvasImportService.ImportedCanvas imported = service(1_000_000, 2_000_000)
                .importArchive(archive(manifest(true), canvasPayload()));

        Canvas canvas = imported.canvas();
        assertFalse(SOURCE_CANVAS_ID.equals(canvas.id()));
        assertEquals(0, canvas.version());
        assertEquals(List.of(-1L, -1L), canvases.savedVersions);
        assertEquals(canvas, canvases.findById(canvas.id()).orElseThrow());
        assertEquals("Board", canvases.findByCanvasId(canvas.id()).orElseThrow().title());
        assertEquals(2, canvases.findByCanvasId(canvas.id()).orElseThrow().viewport().get("zoom"));

        assertEquals(1, assets.saved.size());
        MediaAsset asset = assets.saved.values().iterator().next();
        assertEquals(canvas.id(), asset.canvasId());
        assertEquals("image/png", asset.mediaType());
        assertEquals(PNG_BYTES.length, asset.sizeBytes());
        assertEquals(sha256(PNG_BYTES), asset.sha256());
        assertEquals(NOW, asset.createdAt());
        assertEquals("png-bytes", new String(storage.contents.get(asset.uri()), StandardCharsets.UTF_8));

        assertEquals(2, canvas.nodes().size());
        CanvasNode node = canvas.nodes().getFirst();
        assertFalse(SOURCE_NODE_ID.equals(node.id()));
        assertEquals("image", node.type());
        assertEquals(20, node.x());
        assertEquals(30, node.y());
        assertEquals(640, node.width());
        assertEquals(360, node.height());
        assertEquals(asset.uri(), node.data().get("content"));
        assertEquals(asset.assetId().value(), node.data().get("assetId"));
        assertEquals(SOURCE_NODE_ID.value(), node.data().get("label"));

        assertEquals(1, canvas.edges().size());
        assertEquals(canvas.nodes().get(0).id(), canvas.edges().getFirst().sourceNodeId());
        assertEquals(canvas.nodes().get(1).id(), canvas.edges().getFirst().targetNodeId());
        assertFalse(SOURCE_EDGE_ID.equals(canvas.edges().getFirst().id()));
        assertEquals("link", canvas.edges().getFirst().data().get("label"));
    }

    @Test
    void rewritesNestedAssetReferences() throws IOException {
        CanvasImportService.ImportedCanvas imported = service(1_000_000, 2_000_000)
                .importArchive(archive(manifest(true), canvasPayload()));

        MediaAsset asset = assets.saved.values().iterator().next();
        List<?> references = (List<?>) imported.canvas().nodes().getFirst().data().get("references");
        assertEquals(List.of(asset.uri()), references);
    }

    @Test
    void importsAnArchiveWhoseAssetsAreNotIncluded() throws IOException {
        Map<String, byte[]> entries = entries(manifest(false), canvasPayload());
        entries.keySet().removeIf(name -> name.startsWith("assets/"));

        CanvasImportService.ImportedCanvas imported = service(1_000_000, 2_000_000)
                .importArchive(zip(entries));

        assertTrue(assets.saved.isEmpty());
        assertTrue(storage.contents.isEmpty());
        assertEquals(SOURCE_URI, imported.canvas().nodes().getFirst().data().get("content"));
    }

    @Test
    void rejectsAnArchiveWithoutTheManifestEntry() throws IOException {
        Map<String, byte[]> entries = entries(manifest(true), canvasPayload());
        entries.remove(CanvasImportService.MANIFEST_ENTRY);

        assertInvalid(entries, CanvasErrorCode.IMPORT_ARCHIVE_INVALID);
    }

    @Test
    void rejectsAnArchiveWithoutTheCanvasEntry() throws IOException {
        Map<String, byte[]> entries = entries(manifest(true), canvasPayload());
        entries.remove(CanvasImportService.CANVAS_ENTRY);

        assertInvalid(entries, CanvasErrorCode.IMPORT_ARCHIVE_INVALID);
    }

    @Test
    void rejectsAnEmptyArchive() throws IOException {
        assertInvalid(new LinkedHashMap<>(), CanvasErrorCode.IMPORT_ARCHIVE_INVALID);
    }

    @Test
    void rejectsUnknownEntries() throws IOException {
        Map<String, byte[]> entries = entries(manifest(true), canvasPayload());
        entries.put("readme.txt", "hi".getBytes(StandardCharsets.UTF_8));

        assertInvalid(entries, CanvasErrorCode.IMPORT_ARCHIVE_INVALID);
    }

    @Test
    void rejectsPathTraversalEntries() throws IOException {
        Map<String, byte[]> entries = entries(manifest(true), canvasPayload());
        entries.put("assets/../../evil.png", "hi".getBytes(StandardCharsets.UTF_8));

        assertInvalid(entries, CanvasErrorCode.IMPORT_ARCHIVE_INVALID);
    }

    @Test
    void rejectsMalformedJson() throws IOException {
        Map<String, byte[]> entries = entries(manifest(true), canvasPayload());
        entries.put(CanvasImportService.CANVAS_ENTRY, "{not-json".getBytes(StandardCharsets.UTF_8));

        assertInvalid(entries, CanvasErrorCode.IMPORT_ARCHIVE_INVALID);
    }

    @Test
    void rejectsAnAssetWhoseBytesAreMissing() throws IOException {
        Map<String, byte[]> entries = entries(manifest(true), canvasPayload());
        entries.keySet().removeIf(name -> name.startsWith("assets/"));

        assertInvalid(entries, CanvasErrorCode.IMPORT_ARCHIVE_INVALID);
    }

    @Test
    void rejectsAnUnlistedAssetEntry() throws IOException {
        Map<String, byte[]> entries = entries(manifest(false), canvasPayload());
        entries.put("assets/" + Id.generate().value() + ".png", PNG_BYTES);

        assertInvalid(entries, CanvasErrorCode.IMPORT_ARCHIVE_INVALID);
    }

    @Test
    void rejectsAnAssetWhoseDigestDoesNotMatchTheManifest() throws IOException {
        Map<String, Object> manifest = manifest(true);
        manifest.put("assets", List.of(assetEntry("f".repeat(64))));

        assertInvalid(entries(manifest, canvasPayload()), CanvasErrorCode.IMPORT_ARCHIVE_INVALID);
    }

    @Test
    void rejectsAnAssetWhoseSizeDoesNotMatchTheManifest() throws IOException {
        Map<String, Object> manifest = manifest(true);
        Map<String, Object> asset = new LinkedHashMap<>(assetEntry(sha256(PNG_BYTES)));
        asset.put("sizeBytes", PNG_BYTES.length + 1);
        manifest.put("assets", List.of(asset));

        assertInvalid(entries(manifest, canvasPayload()), CanvasErrorCode.IMPORT_ARCHIVE_INVALID);
    }

    @Test
    void rejectsAnArchiveWhosePayloadVersionDiffersFromTheManifest() throws IOException {
        Map<String, Object> payload = canvasPayload();
        payload.put("version", 8);

        assertInvalid(entries(manifest(true), payload), CanvasErrorCode.IMPORT_ARCHIVE_INVALID);
    }

    @Test
    void rejectsAnEdgeThatReferencesAnUnknownNode() throws IOException {
        Map<String, Object> payload = canvasPayload();
        Map<String, Object> edge = new LinkedHashMap<>(edge());
        edge.put("targetNodeId", Id.generate().value());
        payload.put("edges", List.of(edge));

        assertInvalid(entries(manifest(true), payload), CanvasErrorCode.IMPORT_ARCHIVE_INVALID);
    }

    @Test
    void rejectsAnEntryBeyondThePerEntryLimit() throws IOException {
        Map<String, byte[]> entries = entries(manifest(true), canvasPayload());

        assertInvalid(entries, CanvasErrorCode.IMPORT_ARCHIVE_TOO_LARGE, 8, 1_000_000);
    }

    @Test
    void rejectsAnArchiveBeyondTheTotalLimit() throws IOException {
        Map<String, byte[]> entries = entries(manifest(true), canvasPayload());

        assertInvalid(entries, CanvasErrorCode.IMPORT_ARCHIVE_TOO_LARGE, 1_000_000, 16);
    }

    @Test
    void rejectsMoreEntriesThanTheEntryCountLimit() throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        for (int index = 0; index <= CanvasImportService.MAX_ENTRIES; index++) {
            entries.put("assets/" + Id.generate().value() + ".bin", new byte[0]);
        }

        assertInvalid(entries, CanvasErrorCode.IMPORT_ARCHIVE_TOO_LARGE);
    }

    @Test
    void rejectsAMissingArchive() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> service(10, 10).importArchive(null)).errorCode());
    }

    private void assertInvalid(Map<String, byte[]> entries, CanvasErrorCode expected) throws IOException {
        assertInvalid(entries, expected, 1_000_000, 2_000_000);
    }

    private void assertInvalid(Map<String, byte[]> entries, CanvasErrorCode expected,
                               long maxEntryBytes, long maxTotalBytes) throws IOException {
        BizException exception = assertThrows(BizException.class,
                () -> service(maxEntryBytes, maxTotalBytes).importArchive(zip(entries)));

        assertEquals(expected, exception.errorCode());
        assertTrue(canvases.savedVersions.isEmpty());
        assertTrue(assets.saved.isEmpty());
        assertTrue(storage.contents.isEmpty());
    }

    private Map<String, Object> manifest(boolean included) {
        return new LinkedHashMap<>(Map.of(
                "canvasId", SOURCE_CANVAS_ID.value(),
                "version", 7,
                "exportedAt", NOW.toString(),
                "assets", List.of(assetEntry(sha256(PNG_BYTES), included))));
    }

    private static Map<String, Object> assetEntry(String sha256) {
        return assetEntry(sha256, true);
    }

    private static Map<String, Object> assetEntry(String sha256, boolean included) {
        return Map.of(
                "assetId", SOURCE_ASSET_ID.value(),
                "uri", SOURCE_URI,
                "mediaType", "image/png",
                "sizeBytes", PNG_BYTES.length,
                "sha256", sha256,
                "included", included);
    }

    private Map<String, Object> canvasPayload() {
        return new LinkedHashMap<>(Map.of(
                "version", 7,
                "title", "Board",
                "viewport", Map.of("x", 0, "y", 0, "zoom", 2),
                "nodes", List.of(sourceNode(), targetNode()),
                "edges", List.of(edge())));
    }

    private static Map<String, Object> sourceNode() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("content", SOURCE_URI);
        data.put("assetId", SOURCE_ASSET_ID.value());
        data.put("label", SOURCE_NODE_ID.value());
        data.put("references", List.of(SOURCE_URI));
        return Map.of(
                "id", SOURCE_NODE_ID.value(),
                "type", "image",
                "x", 20,
                "y", 30,
                "width", 640,
                "height", 360,
                "data", data);
    }

    private static Map<String, Object> targetNode() {
        return Map.of(
                "id", TARGET_NODE_ID.value(),
                "type", "text",
                "x", 700,
                "y", 30,
                "width", 200,
                "height", 100,
                "data", Map.of("content", "hello"));
    }

    private Map<String, Object> edge() {
        return Map.of(
                "id", SOURCE_EDGE_ID.value(),
                "sourceNodeId", SOURCE_NODE_ID.value(),
                "targetNodeId", TARGET_NODE_ID.value(),
                "type", "arrow",
                "data", Map.of("label", "link"));
    }

    private Map<String, byte[]> entries(Map<String, Object> manifest, Map<String, Object> payload)
            throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(CanvasImportService.MANIFEST_ENTRY, objectMapper.writeValueAsBytes(manifest));
        entries.put(CanvasImportService.CANVAS_ENTRY, objectMapper.writeValueAsBytes(payload));
        entries.put("assets/" + SOURCE_ASSET_ID.value() + ".png", PNG_BYTES);
        return entries;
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

    private static byte[] archive(Map<String, Object> manifest, Map<String, Object> payload)
            throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(CanvasImportService.MANIFEST_ENTRY, mapper.writeValueAsBytes(manifest));
        entries.put(CanvasImportService.CANVAS_ENTRY, mapper.writeValueAsBytes(payload));
        entries.put("assets/" + SOURCE_ASSET_ID.value() + ".png", PNG_BYTES);
        return zip(entries);
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static final class Canvases implements CanvasRepository, CanvasDocumentRepository {

        private final Map<Id, Canvas> canvases = new LinkedHashMap<>();
        private final Map<Id, CanvasDocument> documents = new LinkedHashMap<>();
        private final List<Long> savedVersions = new ArrayList<>();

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
            savedVersions.add(expectedVersion);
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
            savedVersions.add(expectedVersion);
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
            return List.of();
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
            assertNotNull(mediaType);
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
