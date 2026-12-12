package cn.tolim.righthand.plugin.video;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.plugin.PluginErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FfmpegRunnerTest {

    private static final Path SHELL = Path.of("/bin/sh");

    @TempDir
    Path tempDir;

    @Test
    void reportsTheExitCodeOfTheChildProcess() {
        FfmpegRunner runner = new FfmpegRunner(SHELL, Duration.ofSeconds(10));

        FfmpegRunner.Outcome outcome = runner.run(List.of("-c", "exit 3"), tempDir);

        assertEquals(3, outcome.exitCode());
        assertFalse(outcome.timedOut());
    }

    @Test
    void consumesBothOutputStreamsWithoutBlocking() {
        FfmpegRunner runner = new FfmpegRunner(SHELL, Duration.ofSeconds(10));

        FfmpegRunner.Outcome outcome = runner.run(
                List.of("-c", "head -c 200000 /dev/zero; head -c 200000 /dev/zero >&2"), tempDir);

        assertEquals(0, outcome.exitCode());
        assertFalse(outcome.timedOut());
    }

    @Test
    void enforcesTheTimeoutAndForcesTheChildDown() {
        FfmpegRunner runner = new FfmpegRunner(SHELL, Duration.ofMillis(200));

        FfmpegRunner.Outcome outcome = runner.run(List.of("-c", "sleep 5"), tempDir);

        assertTrue(outcome.timedOut());
        assertEquals(-1, outcome.exitCode());
    }

    @Test
    void runsInTheGivenWorkingDirectory() {
        FfmpegRunner runner = new FfmpegRunner(SHELL, Duration.ofSeconds(10));

        FfmpegRunner.Outcome outcome = runner.run(List.of("-c", "touch marker"), tempDir);

        assertEquals(0, outcome.exitCode());
        assertTrue(Files.isRegularFile(tempDir.resolve("marker")));
    }

    @Test
    void rejectsAnExecutableThatDisappearedBeforeStarting() throws IOException {
        Path executable = Files.writeString(tempDir.resolve("gone"), "#!/bin/sh\n");
        Files.setPosixFilePermissions(executable, PosixFilePermissions.fromString("rwxr-xr-x"));
        FfmpegRunner runner = new FfmpegRunner(executable, Duration.ofSeconds(10));
        Files.delete(executable);

        BizException exception = assertThrows(BizException.class, () -> runner.run(List.of(), tempDir));

        assertEquals(PluginErrorCode.VIDEO_COMPOSITION_EXECUTABLE_UNAVAILABLE, exception.errorCode());
    }

    @Test
    void rejectsANonExecutableAtConstruction() throws IOException {
        Path plain = Files.writeString(tempDir.resolve("plain"), "not a program");

        BizException exception = assertThrows(BizException.class,
                () -> new FfmpegRunner(plain, Duration.ofSeconds(10)));

        assertEquals(PluginErrorCode.VIDEO_COMPOSITION_EXECUTABLE_UNAVAILABLE, exception.errorCode());
    }

    @Test
    void rejectsANonPositiveTimeout() {
        BizException zero = assertThrows(BizException.class, () -> new FfmpegRunner(SHELL, Duration.ZERO));
        BizException negative = assertThrows(BizException.class,
                () -> new FfmpegRunner(SHELL, Duration.ofSeconds(-1)));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, zero.errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, negative.errorCode());
    }

    @Test
    void recordsTheExecutedCommandBeforeStarting() {
        List<List<String>> commands = new ArrayList<>();
        FfmpegRunner runner = new FfmpegRunner(SHELL, Duration.ofSeconds(10), commands::add);

        runner.run(List.of("-c", "exit 0"), tempDir);

        assertEquals(List.of(List.of(SHELL.toString(), "-c", "exit 0")), commands);
    }

    @Test
    void rejectsAMissingExecutableAtConstruction() {
        BizException exception = assertThrows(BizException.class,
                () -> new FfmpegRunner(tempDir.resolve("missing"), Duration.ofSeconds(1)));

        assertEquals(PluginErrorCode.VIDEO_COMPOSITION_EXECUTABLE_UNAVAILABLE, exception.errorCode());
    }

    @Test
    void resolvesADeferredExecutableOnTheFirstRun() {
        FfmpegRunner runner = FfmpegRunner.deferred(SHELL.toString(), Duration.ofSeconds(10));

        FfmpegRunner.Outcome outcome = runner.run(List.of("-c", "exit 0"), tempDir);

        assertEquals(0, outcome.exitCode());
    }

    @Test
    void reportsAMissingDeferredExecutableOnTheFirstRun() {
        FfmpegRunner runner = FfmpegRunner.deferred(tempDir.resolve("missing-ffmpeg").toString(),
                Duration.ofSeconds(1));

        BizException exception = assertThrows(BizException.class, () -> runner.run(List.of(), tempDir));

        assertEquals(PluginErrorCode.VIDEO_COMPOSITION_EXECUTABLE_UNAVAILABLE, exception.errorCode());
    }
}
