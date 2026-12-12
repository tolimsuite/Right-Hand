package cn.tolim.righthand.plugin.video;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.asset.ObjectStorage;
import cn.tolim.righthand.domain.media.VideoCompositionOperation;
import cn.tolim.righthand.domain.media.VideoSubtitles;
import cn.tolim.righthand.plugin.PluginErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

public final class VideoCompositionService {

    private static final String VIDEO_MEDIA_TYPE = "video/mp4";
    private static final String FRAME_MEDIA_TYPE = "image/png";
    private static final String WORKSPACE_PREFIX = "right-hand-video-";
    private static final String SHA256 = "SHA-256";
    private static final Logger log = LoggerFactory.getLogger(VideoCompositionService.class);

    private final AssetRepository assetRepository;
    private final ObjectStorage objectStorage;
    private final Clock clock;
    private final FfmpegRunner ffmpegRunner;
    private final Path workRoot;
    private final long maxInputBytes;
    private final long maxOutputBytes;

    public VideoCompositionService(AssetRepository assetRepository, ObjectStorage objectStorage, Clock clock,
                                   FfmpegRunner ffmpegRunner, Path workRoot, long maxInputBytes, long maxOutputBytes) {
        this.assetRepository = Validate.notNull(assetRepository, "assetRepository");
        this.objectStorage = Validate.notNull(objectStorage, "objectStorage");
        this.clock = Validate.notNull(clock, "clock");
        this.ffmpegRunner = Validate.notNull(ffmpegRunner, "ffmpegRunner");
        this.maxInputBytes = Validate.range(maxInputBytes, "maxInputBytes", 1, Long.MAX_VALUE);
        this.maxOutputBytes = Validate.range(maxOutputBytes, "maxOutputBytes", 1, Long.MAX_VALUE);
        this.workRoot = Validate.notNull(workRoot, "workRoot").toAbsolutePath().normalize();
        createWorkRoot();
    }

    public MediaAsset compose(VideoCompositionOperation operation) {
        Validate.notNull(operation, "operation");
        List<MediaAsset> sources = resolveSources(operation.inputAssetIds());
        List<byte[]> inputs = downloadInputs(sources);
        Path workspace = createWorkspace();
        try {
            writeInputs(workspace, inputs);
            byte[] produced = runComposition(operation, workspace);
            return store(produced, operation, sources.getFirst());
        } finally {
            deleteWorkspace(workspace);
        }
    }

    private List<MediaAsset> resolveSources(List<Id> assetIds) {
        List<MediaAsset> sources = new ArrayList<>(assetIds.size());
        for (Id assetId : assetIds) {
            sources.add(assetRepository.findById(assetId)
                    .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, assetId.value())));
        }
        return sources;
    }

    private List<byte[]> downloadInputs(List<MediaAsset> sources) {
        long declaredTotal = 0;
        for (MediaAsset source : sources) {
            Validate.isTrue(VIDEO_MEDIA_TYPE.equals(source.mediaType()),
                    PluginErrorCode.VIDEO_COMPOSITION_MEDIA_UNSUPPORTED, source.mediaType());
            declaredTotal = addBytes(declaredTotal, source.sizeBytes());
        }
        Validate.isTrue(declaredTotal <= maxInputBytes, PluginErrorCode.VIDEO_COMPOSITION_SOURCE_TOO_LARGE,
                declaredTotal);
        List<byte[]> inputs = new ArrayList<>(sources.size());
        long actualTotal = 0;
        for (MediaAsset source : sources) {
            byte[] content = objectStorage.get(source.uri())
                    .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, source.assetId().value()));
            actualTotal = addBytes(actualTotal, content.length);
            Validate.isTrue(actualTotal <= maxInputBytes, PluginErrorCode.VIDEO_COMPOSITION_SOURCE_TOO_LARGE,
                    actualTotal);
            inputs.add(content);
        }
        return inputs;
    }

    private byte[] runComposition(VideoCompositionOperation operation, Path workspace) {
        Path output = switch (operation) {
            case VideoCompositionOperation.Concat concat -> runConcat(concat, workspace);
            case VideoCompositionOperation.Trim trim -> runTrim(trim, workspace);
            case VideoCompositionOperation.Frame frame -> run(
                    VideoCompositionCommands.frame(frame.frameAtSeconds()), workspace,
                    workspace.resolve(VideoCompositionCommands.OUTPUT_FRAME_NAME));
        };
        return readOutput(output);
    }

    private Path runConcat(VideoCompositionOperation.Concat concat, Path workspace) {
        writeConcatList(workspace, concat.assetIds().size());
        if (concat.subtitles().isEmpty()) {
            return concatWithStreamCopyFallback(workspace);
        }
        writeSubtitles(workspace, concat.subtitles(), 0L);
        return run(VideoCompositionCommands.concat(concat.subtitles()), workspace, outputVideo(workspace));
    }

    private Path runTrim(VideoCompositionOperation.Trim trim, Path workspace) {
        if (trim.subtitles().isEmpty()) {
            return run(VideoCompositionCommands.trim(trim.startSeconds(), trim.endSeconds()), workspace,
                    outputVideo(workspace));
        }
        // Output-side seeking keeps decoded frames on the source timeline, so the burn-in copy is shifted.
        writeSubtitles(workspace, trim.subtitles(), Math.round(trim.startSeconds() * 1000.0));
        return run(VideoCompositionCommands.trim(trim.startSeconds(), trim.endSeconds(), trim.subtitles()), workspace,
                outputVideo(workspace));
    }

    private static Path outputVideo(Path workspace) {
        return workspace.resolve(VideoCompositionCommands.OUTPUT_VIDEO_NAME);
    }

    private Path concatWithStreamCopyFallback(Path workspace) {
        Path output = workspace.resolve(VideoCompositionCommands.OUTPUT_VIDEO_NAME);
        FfmpegRunner.Outcome copy = execute(VideoCompositionCommands.concatCopy(), workspace);
        if (copy.exitCode() != 0 || !isUsableOutput(output)) {
            log.warn("video composition concat stream copy produced no usable output operation=concat exitCode={}",
                    copy.exitCode());
            return run(VideoCompositionCommands.concat(), workspace, output);
        }
        return output;
    }

    private static boolean isUsableOutput(Path output) {
        try {
            return Files.isRegularFile(output) && Files.size(output) > 0;
        } catch (IOException unreadable) {
            return false;
        }
    }

    private Path run(List<String> arguments, Path workspace, Path output) {
        FfmpegRunner.Outcome outcome = execute(arguments, workspace);
        Validate.isTrue(outcome.exitCode() == 0, PluginErrorCode.VIDEO_COMPOSITION_PROCESS_FAILED,
                "exit:" + outcome.exitCode());
        Validate.isTrue(Files.isRegularFile(output), PluginErrorCode.VIDEO_COMPOSITION_PROCESS_FAILED, "output");
        return output;
    }

    private FfmpegRunner.Outcome execute(List<String> arguments, Path workspace) {
        FfmpegRunner.Outcome outcome = ffmpegRunner.run(arguments, workspace);
        Validate.isTrue(!outcome.timedOut(), PluginErrorCode.VIDEO_COMPOSITION_TIMEOUT,
                ffmpegRunner.timeout().toSeconds() + "s");
        return outcome;
    }

    private MediaAsset store(byte[] content, VideoCompositionOperation operation, MediaAsset linkage) {
        if (operation instanceof VideoCompositionOperation.Frame) {
            BufferedImage frame = decodeFrame(content);
            return save(content, FRAME_MEDIA_TYPE, frame.getWidth(), frame.getHeight(), linkage);
        }
        return save(content, VIDEO_MEDIA_TYPE, null, null, linkage);
    }

    private MediaAsset save(byte[] content, String mediaType, Integer width, Integer height, MediaAsset linkage) {
        MediaAsset composed = new MediaAsset(Id.generate(), linkage.taskId(), linkage.canvasId(),
                objectStorage.put(content, mediaType), mediaType, content.length, width, height, null,
                sha256(content), clock.instant());
        assetRepository.save(composed);
        return composed;
    }

    private void createWorkRoot() {
        try {
            Files.createDirectories(workRoot);
        } catch (IOException exception) {
            throw new BizException(PluginErrorCode.VIDEO_COMPOSITION_IO_FAILED, exception);
        }
    }

    private Path createWorkspace() {
        try {
            return Files.createTempDirectory(workRoot, WORKSPACE_PREFIX);
        } catch (IOException exception) {
            throw new BizException(PluginErrorCode.VIDEO_COMPOSITION_IO_FAILED, exception);
        }
    }

    private void writeInputs(Path workspace, List<byte[]> inputs) {
        try {
            for (int index = 0; index < inputs.size(); index++) {
                Files.write(workspace.resolve(VideoCompositionCommands.inputName(index)), inputs.get(index));
            }
        } catch (IOException exception) {
            throw new BizException(PluginErrorCode.VIDEO_COMPOSITION_IO_FAILED, exception);
        }
    }

    private void writeConcatList(Path workspace, int inputCount) {
        try {
            Files.writeString(workspace.resolve(VideoCompositionCommands.CONCAT_LIST_NAME),
                    VideoCompositionCommands.concatList(inputCount), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new BizException(PluginErrorCode.VIDEO_COMPOSITION_IO_FAILED, exception);
        }
    }

    private void writeSubtitles(Path workspace, VideoSubtitles subtitles, long offsetMillis) {
        try {
            Files.writeString(workspace.resolve(SrtSubtitles.FILE_NAME), SrtSubtitles.render(subtitles, offsetMillis),
                    StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new BizException(PluginErrorCode.VIDEO_COMPOSITION_IO_FAILED, exception);
        }
    }

    private byte[] readOutput(Path output) {
        try {
            long size = Files.size(output);
            Validate.isTrue(size > 0, PluginErrorCode.VIDEO_COMPOSITION_PROCESS_FAILED, "output-empty");
            Validate.isTrue(size <= maxOutputBytes, PluginErrorCode.VIDEO_COMPOSITION_OUTPUT_TOO_LARGE, size);
            return Files.readAllBytes(output);
        } catch (IOException exception) {
            throw new BizException(PluginErrorCode.VIDEO_COMPOSITION_PROCESS_FAILED, exception, "output");
        }
    }

    private static BufferedImage decodeFrame(byte[] content) {
        try {
            BufferedImage frame = ImageIO.read(new ByteArrayInputStream(content));
            Validate.isTrue(frame != null, PluginErrorCode.VIDEO_COMPOSITION_PROCESS_FAILED, "frame");
            return frame;
        } catch (IOException exception) {
            throw new BizException(PluginErrorCode.VIDEO_COMPOSITION_PROCESS_FAILED, exception, "frame");
        }
    }

    private static long addBytes(long total, long addition) {
        try {
            return Math.addExact(total, addition);
        } catch (ArithmeticException overflow) {
            throw new BizException(PluginErrorCode.VIDEO_COMPOSITION_SOURCE_TOO_LARGE, "overflow");
        }
    }

    private static void deleteWorkspace(Path workspace) {
        try {
            Files.walkFileTree(workspace, new SimpleFileVisitor<>() {

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                    Files.deleteIfExists(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path directory, IOException failure) throws IOException {
                    Files.deleteIfExists(directory);
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException exception) {
            log.warn("video composition workspace cleanup failed dir={}", workspace, exception);
        }
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance(SHA256).digest(content));
        } catch (NoSuchAlgorithmException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }
}
