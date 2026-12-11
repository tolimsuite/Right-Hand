package cn.tolim.righthand.plugin.video;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.plugin.PluginErrorCode;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

public final class FfmpegExecutable {

    private static final String PATH_VARIABLE = "PATH";
    private static final char DIRECTORY_SEPARATOR = '/';

    private FfmpegExecutable() {
    }

    public static Path resolve(String configuredPath) {
        return resolve(configuredPath, System.getenv(PATH_VARIABLE));
    }

    static Path resolve(String configuredPath, String pathVariable) {
        Validate.notBlank(configuredPath, "ffmpegPath");
        if (configuredPath.indexOf(DIRECTORY_SEPARATOR) >= 0) {
            return requireExecutable(Path.of(configuredPath), configuredPath);
        }
        if (pathVariable != null) {
            for (String directory : pathVariable.split(Pattern.quote(File.pathSeparator))) {
                if (directory.isBlank()) {
                    continue;
                }
                Path candidate = Path.of(directory).resolve(configuredPath);
                if (isExecutable(candidate)) {
                    return candidate.toAbsolutePath().normalize();
                }
            }
        }
        throw new BizException(PluginErrorCode.VIDEO_COMPOSITION_EXECUTABLE_UNAVAILABLE, configuredPath);
    }

    private static Path requireExecutable(Path candidate, String configuredPath) {
        if (!isExecutable(candidate)) {
            throw new BizException(PluginErrorCode.VIDEO_COMPOSITION_EXECUTABLE_UNAVAILABLE, configuredPath);
        }
        return candidate.toAbsolutePath().normalize();
    }

    private static boolean isExecutable(Path candidate) {
        return Files.isRegularFile(candidate) && Files.isExecutable(candidate);
    }
}
