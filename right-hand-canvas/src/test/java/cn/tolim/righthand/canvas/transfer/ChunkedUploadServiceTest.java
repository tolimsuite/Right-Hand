package cn.tolim.righthand.canvas.transfer;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.asset.ObjectStorage;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import cn.tolim.righthand.canvas.error.CanvasErrorCode;

class ChunkedUploadServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");
    private static final long CHUNK_SIZE = 4;
    private static final long MAX_TOTAL = 16;

    @TempDir
    Path tempDirectory;

    private final MutableClock clock = new MutableClock(NOW);
    private final Assets assets = new Assets();
    private final Storage storage = new Storage();
    private ChunkedUploadService service;

    @BeforeEach
    void setUp() {
        service = serviceAt(tempDirectory);
    }

    @Test
    void initCreatesASessionThatReportsItsChunkLimit() {
        ChunkedUploadService.UploadSession session = service.init("image/png", 10);

        assertEquals(CHUNK_SIZE, session.chunkSizeLimit());
        Path sessionDirectory = tempDirectory.resolve(session.uploadId().value());
        assertTrue(Files.isDirectory(sessionDirectory));
        assertTrue(Files.isRegularFile(sessionDirectory.resolve("meta.json")));

        ChunkedUploadService.UploadStatus status = service.status(session.uploadId().value());
        assertEquals(session.uploadId(), status.uploadId());
        assertEquals("image/png", status.mediaType());
        assertEquals(10, status.totalSize());
        assertEquals(CHUNK_SIZE, status.chunkSizeLimit());
        assertEquals(0, status.receivedChunks());
        assertEquals(3, status.requiredChunks());
    }

    @Test
    void initRejectsATotalSizeBeyondTheConfiguredMaximum() {
        BizException exception = assertThrows(BizException.class, () -> service.init("image/png", MAX_TOTAL + 1));

        assertEquals(CanvasErrorCode.UPLOAD_TOO_LARGE, exception.errorCode());
        assertEquals(MAX_TOTAL + 1, exception.arguments().get(0));
    }

    @Test
    void initRejectsNonPositiveSizesAndBlankMediaTypes() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> service.init("image/png", 0)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> service.init(" ", 1)).errorCode());
    }

    @Test
    void constructionDoesNotTouchTheFilesystem() {
        Path missing = tempDirectory.resolve("missing");

        serviceAt(missing);

        assertFalse(Files.exists(missing));
    }

    @Test
    void putChunkRejectsIndexesOutsideTheRequiredRange() {
        ChunkedUploadService.UploadSession session = service.init("image/png", 10);
        String uploadId = session.uploadId().value();

        assertEquals(CanvasErrorCode.UPLOAD_CHUNK_INVALID,
                assertThrows(BizException.class, () -> service.putChunk(uploadId, 3, bytes("abcd"))).errorCode());
        assertEquals(CanvasErrorCode.UPLOAD_CHUNK_INVALID,
                assertThrows(BizException.class, () -> service.putChunk(uploadId, -1, bytes("abcd"))).errorCode());
    }

    @Test
    void putChunkRejectsEmptyAndOversizedChunks() {
        String uploadId = service.init("image/png", 10).uploadId().value();

        assertEquals(CanvasErrorCode.UPLOAD_CHUNK_INVALID,
                assertThrows(BizException.class, () -> service.putChunk(uploadId, 0, new byte[0])).errorCode());
        assertEquals(CanvasErrorCode.UPLOAD_TOO_LARGE,
                assertThrows(BizException.class, () -> service.putChunk(uploadId, 0, bytes("abcde"))).errorCode());
    }

    @Test
    void putChunkRejectsAChunkThatDoesNotMatchItsExpectedLength() {
        String uploadId = service.init("image/png", 10).uploadId().value();

        assertEquals(CanvasErrorCode.UPLOAD_CHUNK_INVALID,
                assertThrows(BizException.class, () -> service.putChunk(uploadId, 0, bytes("abc"))).errorCode());
        assertEquals(CanvasErrorCode.UPLOAD_CHUNK_INVALID,
                assertThrows(BizException.class, () -> service.putChunk(uploadId, 2, bytes("abc"))).errorCode());
    }

    @Test
    void putChunkOverwritesTheSameIndexOnlyWithTheSameLength() {
        String uploadId = service.init("image/png", 10).uploadId().value();

        service.putChunk(uploadId, 0, bytes("abcd"));
        service.putChunk(uploadId, 0, bytes("wxyz"));

        assertEquals(CanvasErrorCode.UPLOAD_CHUNK_INVALID,
                assertThrows(BizException.class, () -> service.putChunk(uploadId, 0, bytes("abc"))).errorCode());
        assertEquals(1, service.status(uploadId).receivedChunks());
    }

    @Test
    void putChunkRejectsUnknownOrMalformedSessionIds() {
        assertEquals(CanvasErrorCode.UPLOAD_SESSION_NOT_FOUND, assertThrows(BizException.class,
                () -> service.putChunk(Id.generate().value(), 0, bytes("abcd"))).errorCode());
        assertEquals(CanvasErrorCode.UPLOAD_SESSION_NOT_FOUND, assertThrows(BizException.class,
                () -> service.putChunk("not-a-uuid", 0, bytes("abcd"))).errorCode());
        assertEquals(CanvasErrorCode.UPLOAD_SESSION_NOT_FOUND, assertThrows(BizException.class,
                () -> service.putChunk("../../etc/passwd", 0, bytes("abcd"))).errorCode());
        assertEquals(CanvasErrorCode.UPLOAD_SESSION_NOT_FOUND, assertThrows(BizException.class,
                () -> service.putChunk(UUID.randomUUID().toString(), 0, bytes("abcd"))).errorCode());
    }

    @Test
    void putChunkAcceptsCanonicalIdsInAnyCase() {
        String uploadId = service.init("image/png", 4).uploadId().value();

        service.putChunk(uploadId.toUpperCase(java.util.Locale.ROOT), 0, bytes("abcd"));

        assertEquals(1, service.status(uploadId).receivedChunks());
    }

    @Test
    void completeRejectsMissingChunksAndNamesThem() {
        String uploadId = service.init("image/png", 10).uploadId().value();
        service.putChunk(uploadId, 0, bytes("abcd"));

        BizException exception = assertThrows(BizException.class, () -> service.complete(uploadId));

        assertEquals(CanvasErrorCode.UPLOAD_CHUNK_INVALID, exception.errorCode());
        assertEquals(List.of(1, 2), exception.arguments().get(0));
        assertTrue(Files.isDirectory(tempDirectory.resolve(uploadId)));
    }

    @Test
    void completeAssemblesChunksInOrderAndStoresTheAsset() {
        String uploadId = service.init("image/png", 10).uploadId().value();
        service.putChunk(uploadId, 2, bytes("ab"));
        service.putChunk(uploadId, 0, bytes("abcd"));
        service.putChunk(uploadId, 1, bytes("efgh"));

        MediaAsset asset = service.complete(uploadId);

        assertEquals("image/png", asset.mediaType());
        assertEquals(10, asset.sizeBytes());
        assertEquals(sha256("abcdefghab"), asset.sha256());
        assertNull(asset.taskId());
        assertNull(asset.canvasId());
        assertNull(asset.width());
        assertNull(asset.durationMillis());
        assertEquals(NOW, asset.createdAt());
        assertEquals("abcdefghab", new String(storage.get(asset.uri()).orElseThrow(), StandardCharsets.UTF_8));
        assertEquals(List.of(asset), assets.all());
        assertFalse(Files.exists(tempDirectory.resolve(uploadId)));
        assertEquals(CanvasErrorCode.UPLOAD_SESSION_NOT_FOUND,
                assertThrows(BizException.class, () -> service.status(uploadId)).errorCode());
    }

    @Test
    void completeRejectsAnAssembledSizeThatDiffersFromTheDeclaredTotal() throws IOException {
        String uploadId = service.init("image/png", 10).uploadId().value();
        service.putChunk(uploadId, 0, bytes("abcd"));
        service.putChunk(uploadId, 1, bytes("efgh"));
        Files.write(tempDirectory.resolve(uploadId).resolve("chunk-2"), bytes("a"));

        BizException exception = assertThrows(BizException.class, () -> service.complete(uploadId));

        assertEquals(CanvasErrorCode.UPLOAD_CHUNK_INVALID, exception.errorCode());
        assertEquals(9L, exception.arguments().get(0));
        assertTrue(storage.all().isEmpty());
        assertTrue(assets.all().isEmpty());
    }

    @Test
    void statusCountsOnlyChunkFilesThatExist() throws IOException {
        String uploadId = service.init("image/png", 10).uploadId().value();
        service.putChunk(uploadId, 0, bytes("abcd"));
        assertEquals(1, service.status(uploadId).receivedChunks());

        Files.delete(tempDirectory.resolve(uploadId).resolve("chunk-0"));

        assertEquals(0, service.status(uploadId).receivedChunks());
    }

    @Test
    void completeRejectsAnUnknownSession() {
        assertEquals(CanvasErrorCode.UPLOAD_SESSION_NOT_FOUND,
                assertThrows(BizException.class, () -> service.complete(Id.generate().value())).errorCode());
    }

    @Test
    void cancelDeletesTheSessionDirectory() {
        String uploadId = service.init("image/png", 4).uploadId().value();

        service.cancel(uploadId);

        assertFalse(Files.exists(tempDirectory.resolve(uploadId)));
        assertEquals(CanvasErrorCode.UPLOAD_SESSION_NOT_FOUND,
                assertThrows(BizException.class, () -> service.cancel(uploadId)).errorCode());
    }

    @Test
    void cleanupExpiredRemovesOnlySessionsOlderThanTheTtl() {
        String stale = service.init("image/png", 4).uploadId().value();
        clock.advance(Duration.ofHours(2));
        String fresh = service.init("image/png", 4).uploadId().value();

        assertEquals(1, service.cleanupExpired(clock.instant()));
        assertFalse(Files.exists(tempDirectory.resolve(stale)));
        assertTrue(Files.exists(tempDirectory.resolve(fresh)));
    }

    @Test
    void cleanupExpiredKeepsSessionsWithinTheTtlAndToleratesAMissingRoot() {
        String active = service.init("image/png", 4).uploadId().value();
        clock.advance(Duration.ofMinutes(30));

        assertEquals(0, service.cleanupExpired(clock.instant()));
        assertTrue(Files.exists(tempDirectory.resolve(active)));
        assertEquals(0, serviceAt(tempDirectory.resolve("missing")).cleanupExpired(clock.instant()));
    }

    @Test
    void cleanupExpiredRemovesASessionWhoseMetaFileIsUnreadable() throws IOException {
        String uploadId = service.init("image/png", 4).uploadId().value();
        Files.writeString(tempDirectory.resolve(uploadId).resolve("meta.json"), "{broken");

        assertEquals(1, service.cleanupExpired(clock.instant()));
        assertFalse(Files.exists(tempDirectory.resolve(uploadId)));
    }

    private ChunkedUploadService serviceAt(Path directory) {
        return new ChunkedUploadService(assets, storage, new ObjectMapper(), directory, CHUNK_SIZE,
                Duration.ofHours(1), MAX_TOTAL, clock);
    }

    private static byte[] bytes(String content) {
        return content.getBytes(StandardCharsets.UTF_8);
    }

    private static String sha256(String content) {
        try {
            return HexFormat.of().formatHex(
                    java.security.MessageDigest.getInstance("SHA-256").digest(bytes(content)));
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new AssertionError(exception);
        }
    }

    private static final class Assets implements AssetRepository {

        private final List<MediaAsset> saved = new ArrayList<>();

        @Override
        public void save(MediaAsset asset) {
            saved.add(asset);
        }

        @Override
        public Optional<MediaAsset> findById(Id assetId) {
            return saved.stream().filter(asset -> assetId.equals(asset.assetId())).findFirst();
        }

        @Override
        public List<MediaAsset> findByTask(Id taskId) {
            return List.of();
        }

        @Override
        public List<MediaAsset> findByCanvas(Id canvasId) {
            return List.of();
        }

        @Override
        public void softDelete(Id assetId, Instant at) {
            saved.removeIf(asset -> assetId.equals(asset.assetId()));
        }

        @Override
        public List<MediaAsset> findDeletedBefore(Instant cutoff, int limit) {
            return List.of();
        }

        @Override
        public void purge(Id assetId) {
            saved.removeIf(asset -> assetId.equals(asset.assetId()));
        }

        List<MediaAsset> all() {
            return saved;
        }
    }

    private static final class Storage implements ObjectStorage {

        private final Map<String, byte[]> contents = new LinkedHashMap<>();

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

        java.util.Collection<byte[]> all() {
            return contents.values();
        }
    }

    private static final class MutableClock extends Clock {

        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
