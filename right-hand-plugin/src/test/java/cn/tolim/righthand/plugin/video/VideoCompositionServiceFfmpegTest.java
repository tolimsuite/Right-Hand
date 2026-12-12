package cn.tolim.righthand.plugin.video;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.media.VideoCompositionOperation;
import cn.tolim.righthand.domain.media.VideoSubtitles;
import cn.tolim.righthand.plugin.PluginErrorCode;
import cn.tolim.righthand.plugin.support.MemoryAssets;
import cn.tolim.righthand.plugin.support.MemoryStorage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.opentest4j.TestAbortedException;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class VideoCompositionServiceFfmpegTest {

    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");
    private static final long GENEROUS_BYTES = 67_108_864L;
    private static final String CONFIGURED_FFMPEG = System.getenv().getOrDefault("FFMPEG_PATH", "ffmpeg");
    private static final int FRAME_SIZE = 64;
    private static final Id TASK_ID = Id.of("11111111-1111-1111-1111-111111111111");
    private static final Id CANVAS_ID = Id.of("22222222-2222-2222-2222-222222222222");

    private final MemoryAssets assets = new MemoryAssets();
    private final MemoryStorage storage = new MemoryStorage();

    @TempDir
    Path tempDir;

    private Path ffmpegPath;
    private FfmpegRunner runner;

    @BeforeEach
    void resolveFfmpeg() {
        try {
            ffmpegPath = FfmpegExecutable.resolve(CONFIGURED_FFMPEG);
        } catch (BizException unavailable) {
            throw new TestAbortedException("FFmpeg is not available: " + CONFIGURED_FFMPEG, unavailable);
        }
        runner = new FfmpegRunner(ffmpegPath, Duration.ofSeconds(60));
    }

    @Test
    void concatStreamCopiesTwoCompatibleClipsIntoOneLinkedMp4() {
        byte[] video = sampleVideo();
        MediaAsset first = store(video, TASK_ID, CANVAS_ID);
        MediaAsset second = store(video, null, null);
        List<List<String>> commands = new ArrayList<>();

        MediaAsset composed = recordingService(commands, Duration.ofSeconds(60)).compose(
                new VideoCompositionOperation.Concat(List.of(first.assetId(), second.assetId())));

        assertEquals(1, commands.size());
        assertTrue(commands.getFirst().containsAll(List.of("-f", "concat", "-i", "concat.txt", "-c", "copy")),
                commands.getFirst().toString());
        assertEquals("video/mp4", composed.mediaType());
        assertEquals(TASK_ID, composed.taskId());
        assertEquals(CANVAS_ID, composed.canvasId());
        assertNull(composed.width());
        assertNull(composed.height());
        assertNull(composed.durationMillis());
        byte[] content = storage.bytes(composed.uri());
        assertPlausibleMp4(content);
        assertEquals(content.length, composed.sizeBytes());
        assertEquals(sha256Hex(content), composed.sha256());
        assertEquals(NOW, composed.createdAt());
        assertEquals(Optional.of(composed), assets.findById(composed.assetId()));
    }

    @Test
    void concatFallsBackToReencodeWhenStreamCopyIsRejected() {
        byte[] clip = ffv1Clip();
        MediaAsset first = store(clip, TASK_ID, CANVAS_ID);
        MediaAsset second = store(clip, null, null);
        List<List<String>> commands = new ArrayList<>();

        MediaAsset composed = recordingService(commands, Duration.ofSeconds(60)).compose(
                new VideoCompositionOperation.Concat(List.of(first.assetId(), second.assetId())));

        assertEquals(2, commands.size());
        assertTrue(commands.getFirst().contains("copy"), commands.getFirst().toString());
        assertFalse(commands.getFirst().contains("libx264"), commands.getFirst().toString());
        assertTrue(commands.getLast().containsAll(List.of("-c:v", "libx264", "-preset", "veryfast")),
                commands.getLast().toString());
        assertEquals("video/mp4", composed.mediaType());
        assertEquals(TASK_ID, composed.taskId());
        assertPlausibleMp4(storage.bytes(composed.uri()));
    }

    @Test
    void surfacesAStreamCopyTimeoutWithoutFallingBack() {
        byte[] video = sampleVideo();
        MediaAsset first = store(video, TASK_ID, null);
        MediaAsset second = store(video, null, null);
        List<List<String>> commands = new ArrayList<>();

        BizException exception = assertThrows(BizException.class,
                () -> recordingService(commands, Duration.ofMillis(1)).compose(
                        new VideoCompositionOperation.Concat(List.of(first.assetId(), second.assetId()))));

        assertEquals(PluginErrorCode.VIDEO_COMPOSITION_TIMEOUT, exception.errorCode());
        assertEquals(1, commands.size());
        assertTrue(commands.getFirst().contains("copy"), commands.getFirst().toString());
    }

    @Test
    void trimReencodesTheRequestedRange() {
        MediaAsset source = store(sampleVideo(), TASK_ID, null);

        MediaAsset composed = service(GENEROUS_BYTES).compose(
                new VideoCompositionOperation.Trim(source.assetId(), 0.2, 0.7));

        assertEquals("video/mp4", composed.mediaType());
        assertEquals(TASK_ID, composed.taskId());
        assertPlausibleMp4(storage.bytes(composed.uri()));
    }

    @Test
    void frameExtractsOnePngAtTheRequestedTime() throws IOException {
        MediaAsset source = store(sampleVideo(), TASK_ID, CANVAS_ID);

        MediaAsset frame = service(GENEROUS_BYTES).compose(
                new VideoCompositionOperation.Frame(source.assetId(), 0.5));

        assertEquals("image/png", frame.mediaType());
        assertEquals(FRAME_SIZE, frame.width());
        assertEquals(FRAME_SIZE, frame.height());
        assertNull(frame.durationMillis());
        byte[] content = storage.bytes(frame.uri());
        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(content));
        assertNotNull(decoded);
        assertEquals(FRAME_SIZE, decoded.getWidth());
        assertEquals(FRAME_SIZE, decoded.getHeight());
    }

    @Test
    void burnsSubtitlesIntoTheTrimmedClip() {
        assumeTrue(hasSubtitlesFilter(), "the configured ffmpeg build has no subtitles filter");
        MediaAsset source = store(sampleVideo(), TASK_ID, null);
        List<List<String>> commands = new ArrayList<>();

        MediaAsset composed = recordingService(commands, Duration.ofSeconds(60)).compose(
                new VideoCompositionOperation.Trim(source.assetId(), 0.1, 0.9, new VideoSubtitles(List.of(
                        new VideoSubtitles.Cue(0L, 700L, "Burn in")))));

        assertEquals(1, commands.size());
        assertTrue(commands.getFirst().contains("subtitles=subtitles.srt"), commands.getFirst().toString());
        assertEquals("video/mp4", composed.mediaType());
        assertPlausibleMp4(storage.bytes(composed.uri()));
    }

    @Test
    void removesTheWorkspaceEvenOnSuccess() {
        MediaAsset source = store(sampleVideo(), null, null);
        VideoCompositionService service = service(GENEROUS_BYTES);

        service.compose(new VideoCompositionOperation.Frame(source.assetId(), 0.0));

        try (Stream<Path> leftovers = Files.list(tempDir.resolve("work"))) {
            assertEquals(0, leftovers.count());
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    @Test
    void rejectsAnOutputAboveTheOutputLimit() {
        MediaAsset source = store(sampleVideo(), null, null);

        BizException exception = assertThrows(BizException.class,
                () -> service(16L).compose(new VideoCompositionOperation.Trim(source.assetId(), 0.0, 0.5)));

        assertEquals(PluginErrorCode.VIDEO_COMPOSITION_OUTPUT_TOO_LARGE, exception.errorCode());
    }

    @Test
    void reportsABrokenInputAsAProcessFailure() {
        MediaAsset broken = store("not a video".getBytes(StandardCharsets.UTF_8), null, null);

        BizException exception = assertThrows(BizException.class,
                () -> service(GENEROUS_BYTES).compose(
                        new VideoCompositionOperation.Frame(broken.assetId(), 0.0)));

        assertEquals(PluginErrorCode.VIDEO_COMPOSITION_PROCESS_FAILED, exception.errorCode());
    }

    @Test
    void enforcesTheConfiguredTimeout() {
        MediaAsset source = store(sampleVideo(), null, null);
        FfmpegRunner rushed = new FfmpegRunner(ffmpegPath, Duration.ofMillis(1));
        VideoCompositionService service = new VideoCompositionService(assets, storage,
                Clock.fixed(NOW, ZoneOffset.UTC), rushed, tempDir.resolve("work"), GENEROUS_BYTES, GENEROUS_BYTES);

        BizException exception = assertThrows(BizException.class,
                () -> service.compose(new VideoCompositionOperation.Trim(source.assetId(), 0.0, 1.0)));

        assertEquals(PluginErrorCode.VIDEO_COMPOSITION_TIMEOUT, exception.errorCode());
    }

    private VideoCompositionService service(long maxOutputBytes) {
        return new VideoCompositionService(assets, storage, Clock.fixed(NOW, ZoneOffset.UTC), runner,
                tempDir.resolve("work"), GENEROUS_BYTES, maxOutputBytes);
    }

    private VideoCompositionService recordingService(List<List<String>> commands, Duration timeout) {
        FfmpegRunner recording = new FfmpegRunner(ffmpegPath, timeout, commands::add);
        return new VideoCompositionService(assets, storage, Clock.fixed(NOW, ZoneOffset.UTC), recording,
                tempDir.resolve("work"), GENEROUS_BYTES, GENEROUS_BYTES);
    }

    private byte[] sampleVideo() {
        return encodeFixture("sample.mp4", List.of("-c:v", "libx264", "-preset", "ultrafast", "-pix_fmt", "yuv420p"));
    }

    private byte[] ffv1Clip() {
        return encodeFixture("clip.mkv", List.of("-c:v", "ffv1"));
    }

    private byte[] encodeFixture(String fileName, List<String> encoderArguments) {
        Path directory;
        try {
            directory = Files.createTempDirectory(tempDir, "fixture-");
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        List<String> arguments = new ArrayList<>(List.of(
                "-y", "-hide_banner", "-loglevel", "error",
                "-f", "lavfi", "-i", "testsrc=size=" + FRAME_SIZE + "x" + FRAME_SIZE + ":rate=10:duration=1"));
        arguments.addAll(encoderArguments);
        arguments.add(fileName);
        FfmpegRunner.Outcome outcome = runner.run(arguments, directory);
        assertEquals(0, outcome.exitCode(), "ffmpeg fixture generation failed");
        try {
            return Files.readAllBytes(directory.resolve(fileName));
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private MediaAsset store(byte[] content, Id taskId, Id canvasId) {
        MediaAsset asset = new MediaAsset(Id.generate(), taskId, canvasId, storage.store(content), "video/mp4",
                content.length, null, null, null, null, NOW);
        assets.save(asset);
        return asset;
    }

    private static void assertPlausibleMp4(byte[] content) {
        assertTrue(content.length > 1_000, "expected more than 1 KB of MP4 data but was " + content.length);
        assertEquals("ftyp", new String(content, 4, 4, StandardCharsets.US_ASCII));
    }

    private boolean hasSubtitlesFilter() {
        Process process;
        try {
            process = new ProcessBuilder(ffmpegPath.toString(), "-hide_banner", "-filters").start();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        String filters;
        try (InputStream stdout = process.getInputStream()) {
            filters = new String(stdout.readAllBytes(), StandardCharsets.UTF_8);
            process.waitFor();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interrupted);
        }
        return filters.contains(" subtitles ");
    }

    private static String sha256Hex(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
