package cn.tolim.righthand.plugin.video;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.plugin.PluginErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FfmpegExecutableTest {

    @TempDir
    Path tempDir;

    @Test
    void resolvesAnAbsolutePathToAnExecutableFile() {
        Path executable = executable(tempDir.resolve("ffmpeg"));

        assertEquals(executable, FfmpegExecutable.resolve(executable.toString()));
    }

    @Test
    void resolvesABareNameThroughThePathVariable() throws IOException {
        Path directory = Files.createDirectory(tempDir.resolve("bin"));
        Path executable = executable(directory.resolve("ffmpeg"));

        assertEquals(executable, FfmpegExecutable.resolve("ffmpeg", directory.toString()));
    }

    @Test
    void resolvesANameThroughAnyPathVariableEntry() throws IOException {
        Path first = Files.createDirectory(tempDir.resolve("first"));
        Path second = Files.createDirectory(tempDir.resolve("second"));
        Path executable = executable(second.resolve("ffmpeg"));

        assertEquals(executable, FfmpegExecutable.resolve("ffmpeg", first + File.pathSeparator + second));
    }

    @Test
    void rejectsABareNameMissingFromThePathVariable() {
        BizException exception = assertThrows(BizException.class,
                () -> FfmpegExecutable.resolve("ffmpeg", tempDir.toString()));

        assertEquals(PluginErrorCode.VIDEO_COMPOSITION_EXECUTABLE_UNAVAILABLE, exception.errorCode());
    }

    @Test
    void rejectsAPathThatDoesNotExist() {
        BizException exception = assertThrows(BizException.class,
                () -> FfmpegExecutable.resolve(tempDir.resolve("missing/ffmpeg").toString()));

        assertEquals(PluginErrorCode.VIDEO_COMPOSITION_EXECUTABLE_UNAVAILABLE, exception.errorCode());
    }

    @Test
    void rejectsAFileWithoutExecutePermission() throws IOException {
        Path plain = Files.writeString(tempDir.resolve("plain"), "#!/bin/sh");
        Files.setPosixFilePermissions(plain, PosixFilePermissions.fromString("rw-r--r--"));

        BizException exception = assertThrows(BizException.class,
                () -> FfmpegExecutable.resolve(plain.toString()));

        assertEquals(PluginErrorCode.VIDEO_COMPOSITION_EXECUTABLE_UNAVAILABLE, exception.errorCode());
    }

    @Test
    void rejectsABlankConfiguration() {
        BizException exception = assertThrows(BizException.class, () -> FfmpegExecutable.resolve(" "));

        assertTrue(exception.code().startsWith("COMMUNAL_"));
    }

    private static Path executable(Path file) {
        try {
            Path executable = Files.writeString(file, "#!/bin/sh\nexit 0\n");
            Files.setPosixFilePermissions(executable, PosixFilePermissions.fromString("rwxr-xr-x"));
            return executable;
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
