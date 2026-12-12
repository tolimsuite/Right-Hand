package cn.tolim.righthand.request.config;

import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.ObjectStorage;
import cn.tolim.righthand.plugin.video.VideoCompositionService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class ServiceConfigurationVideoCompositionTest {

    private static final long MAX_BYTES = 268_435_456L;

    private final ServiceConfiguration configuration = new ServiceConfiguration();

    @TempDir
    Path tempDir;

    @Test
    void createsTheServiceEvenWhenFfmpegCannotBeResolvedAtStartup() {
        Path workDirectory = tempDir.resolve("video-work");

        VideoCompositionService service = configuration.videoCompositionService(
                mock(AssetRepository.class), mock(ObjectStorage.class), tempDir.resolve("missing/ffmpeg").toString(),
                Duration.ofSeconds(120), workDirectory.toString(), MAX_BYTES, MAX_BYTES);

        assertNotNull(service);
        assertTrue(Files.isDirectory(workDirectory));
    }

    @Test
    void createsTheConfiguredWorkDirectoryAtStartup() {
        Path workDirectory = tempDir.resolve("video-work");

        VideoCompositionService service = configuration.videoCompositionService(
                mock(AssetRepository.class), mock(ObjectStorage.class), currentJavaExecutable(),
                Duration.ofSeconds(120), workDirectory.toString(), MAX_BYTES, MAX_BYTES);

        assertNotNull(service);
        assertTrue(Files.isDirectory(workDirectory));
    }

    private static String currentJavaExecutable() {
        return ProcessHandle.current().info().command().orElseThrow();
    }
}
