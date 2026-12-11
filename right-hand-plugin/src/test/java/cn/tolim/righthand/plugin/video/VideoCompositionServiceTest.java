package cn.tolim.righthand.plugin.video;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.media.VideoCompositionOperation;
import cn.tolim.righthand.plugin.PluginErrorCode;
import cn.tolim.righthand.plugin.support.MemoryAssets;
import cn.tolim.righthand.plugin.support.MemoryStorage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VideoCompositionServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");
    private static final Path SHELL = Path.of("/bin/sh");
    private static final long GENEROUS_BYTES = 67_108_864L;

    private final MemoryAssets assets = new MemoryAssets();
    private final MemoryStorage storage = new MemoryStorage();
    private final FfmpegRunner runner = new FfmpegRunner(SHELL, Duration.ofSeconds(1));

    @TempDir
    Path tempDir;

    @Test
    void rejectsAnUnknownSourceAsset() {
        VideoCompositionService service = service(GENEROUS_BYTES, GENEROUS_BYTES);

        BizException exception = assertThrows(BizException.class,
                () -> service.compose(new VideoCompositionOperation.Trim(Id.generate(), 0.0, 1.0)));

        assertEquals(CommunalErrorCode.NOT_FOUND, exception.errorCode());
    }

    @Test
    void rejectsASourceThatIsNotMp4() {
        MediaAsset source = stored("audio/mpeg", new byte[]{1, 2, 3});

        BizException exception = assertThrows(BizException.class,
                () -> service(GENEROUS_BYTES, GENEROUS_BYTES)
                        .compose(new VideoCompositionOperation.Frame(source.assetId(), 0.0)));

        assertEquals(PluginErrorCode.VIDEO_COMPOSITION_MEDIA_UNSUPPORTED, exception.errorCode());
    }

    @Test
    void rejectsASourceWithoutStoredBytes() {
        MediaAsset source = recorded("video/mp4", 10L);

        BizException exception = assertThrows(BizException.class,
                () -> service(GENEROUS_BYTES, GENEROUS_BYTES)
                        .compose(new VideoCompositionOperation.Frame(source.assetId(), 0.0)));

        assertEquals(CommunalErrorCode.NOT_FOUND, exception.errorCode());
    }

    @Test
    void rejectsAConcatenationAboveTheDeclaredInputLimit() {
        MediaAsset first = recorded("video/mp4", 400L);
        MediaAsset second = recorded("video/mp4", 400L);

        BizException exception = assertThrows(BizException.class,
                () -> service(700L, GENEROUS_BYTES)
                        .compose(new VideoCompositionOperation.Concat(List.of(first.assetId(),
                                second.assetId()))));

        assertEquals(PluginErrorCode.VIDEO_COMPOSITION_SOURCE_TOO_LARGE, exception.errorCode());
    }

    @Test
    void rejectsStoredInputBytesAboveTheLimit() {
        MediaAsset source = new MediaAsset(Id.generate(), null, null, storage.store(new byte[64]), "video/mp4",
                10L, null, null, null, null, NOW);
        assets.save(source);

        BizException exception = assertThrows(BizException.class,
                () -> service(32L, GENEROUS_BYTES)
                        .compose(new VideoCompositionOperation.Trim(source.assetId(), 0.0, 1.0)));

        assertEquals(PluginErrorCode.VIDEO_COMPOSITION_SOURCE_TOO_LARGE, exception.errorCode());
    }

    @Test
    void rejectsAnAbsentOperation() {
        VideoCompositionService service = service(GENEROUS_BYTES, GENEROUS_BYTES);

        BizException exception = assertThrows(BizException.class, () -> service.compose(null));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
    }

    @Test
    void createsTheWorkRootWhenItDoesNotExist() {
        Path workRoot = tempDir.resolve("nested/video");

        service(GENEROUS_BYTES, GENEROUS_BYTES, workRoot);

        assertTrue(Files.isDirectory(workRoot));
    }

    @Test
    void rejectsNonPositiveCaps() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> service(0L, 1L)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> service(1L, 0L)).errorCode());
    }

    private VideoCompositionService service(long maxInputBytes, long maxOutputBytes) {
        return service(maxInputBytes, maxOutputBytes, tempDir.resolve("work"));
    }

    private VideoCompositionService service(long maxInputBytes, long maxOutputBytes, Path workRoot) {
        return new VideoCompositionService(assets, storage, Clock.fixed(NOW, ZoneOffset.UTC), runner, workRoot,
                maxInputBytes, maxOutputBytes);
    }

    private MediaAsset stored(String mediaType, byte[] content) {
        MediaAsset asset = new MediaAsset(Id.generate(), null, null, storage.store(content), mediaType,
                content.length, null, null, null, null, NOW);
        assets.save(asset);
        return asset;
    }

    private MediaAsset recorded(String mediaType, long sizeBytes) {
        MediaAsset asset = new MediaAsset(Id.generate(), null, null, "memory://assets/absent-" + sizeBytes,
                mediaType, sizeBytes, null, null, null, null, NOW);
        assets.save(asset);
        return asset;
    }
}
