package cn.tolim.righthand.application.core.canvas.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.compose.config.MpsConfigManager;
import cn.tolim.righthand.application.core.compose.config.MpsProperties;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** Runs the configured local FFmpeg binaries for deterministic canvas media operations. */
@Slf4j
@Component
@RequiredArgsConstructor
public class CanvasFfmpegSupport {
    private static final Pattern DURATION = Pattern.compile("Duration:\\s*(\\d+):(\\d{2}):(\\d{2}(?:\\.\\d+)?)");
    private static final int MAX_LOG_CHARS = 2000;

    private static final List<String> FONT_CANDIDATES = List.of(
            "C:/Windows/Fonts/msyh.ttc",
            "C:/Windows/Fonts/msyhbd.ttc",
            "C:/Windows/Fonts/simhei.ttf",
            "C:/Windows/Fonts/arial.ttf",
            "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",
            "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf");

    private final MpsConfigManager mpsConfigManager;

    public record MediaProbe(double durationSeconds, boolean hasAudio) {}

    public String executable() {
        MpsProperties properties = mpsConfigManager.getMpsProperties();
        String configured = properties == null ? null : properties.getFfmpegPath();
        if (StrUtil.isBlank(configured)) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_ffmpeg_support.1"));
        }
        try {
            Path path = Path.of(configured.trim());
            if (Files.isRegularFile(path)) return path.toString();
        } catch (RuntimeException ignored) {
            // Fall through to the explicit configuration error below.
        }
        throw new ServiceException(Messages.get("error.application_core.canvas.service.impl.canvas_ffmpeg_support.1"));
    }

    public String fontFile() {
        MpsProperties properties = mpsConfigManager.getMpsProperties();
        String configured = properties == null ? null : properties.getFfmpegFontFile();
        if (isRegular(configured)) return configured.trim();
        for (String candidate : FONT_CANDIDATES) {
            if (isRegular(candidate)) return candidate;
        }
        return null;
    }

    private static boolean isRegular(String value) {
        if (StrUtil.isBlank(value)) return false;
        try {
            return Files.isRegularFile(Path.of(value.trim()));
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    public MediaProbe probe(Path media) {
        Path output = null;
        try {
            output = Files.createTempFile("right-hand-ffmpeg-probe-", ".log");
            ProcessBuilder builder =
                    new ProcessBuilder(executable(), "-hide_banner", "-nostdin", "-i", media.toString());
            builder.redirectErrorStream(true);
            builder.redirectOutput(output.toFile());
            Process process = builder.start();
            boolean finished = process.waitFor(30, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.service.impl.canvas_ffmpeg_support.3"));
            }
            String text = Files.readString(output, StandardCharsets.UTF_8);
            Matcher matcher = DURATION.matcher(text);
            if (!matcher.find()) {
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.service.impl.canvas_ffmpeg_support.4"));
            }
            double duration = Integer.parseInt(matcher.group(1)) * 3600d
                    + Integer.parseInt(matcher.group(2)) * 60d
                    + Double.parseDouble(matcher.group(3));
            boolean audio = text.lines().anyMatch(line -> {
                String lower = line.toLowerCase(Locale.ROOT);
                return lower.contains("stream #") && lower.contains("audio:");
            });
            return new MediaProbe(duration, audio);
        } catch (ServiceException error) {
            throw error;
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_ffmpeg_support.6"));
        } catch (IOException | RuntimeException error) {
            log.error(Messages.get("log.application_core.canvas.service.impl.canvas_ffmpeg_support.2"), error);
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_ffmpeg_support.4"));
        } finally {
            if (output != null) {
                try {
                    Files.deleteIfExists(output);
                } catch (IOException ignored) {
                    // The probe log is a temporary file, cleanup failure is not actionable.
                }
            }
        }
    }

    /** Runs FFmpeg with the executable prepended to the supplied arguments. */
    public void run(Path workDir, long timeoutSeconds, List<String> arguments) {
        List<String> command = new ArrayList<>();
        command.add(executable());
        command.add("-hide_banner");
        command.add("-nostdin");
        command.add("-y");
        command.addAll(arguments);
        Path output = workDir.resolve("ffmpeg-process.log");
        try {
            ProcessBuilder builder = new ProcessBuilder(command);
            builder.directory(workDir.toFile());
            builder.redirectErrorStream(true);
            builder.redirectOutput(output.toFile());
            Process process = builder.start();
            boolean finished = process.waitFor(Math.max(1, timeoutSeconds), TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                process.waitFor(5, TimeUnit.SECONDS);
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.service.impl.canvas_ffmpeg_support.3"));
            }
            if (process.exitValue() != 0) {
                String detail = tail(output);
                log.error(Messages.get(
                        "log.application_core.canvas.service.impl.canvas_ffmpeg_support.1",
                        process.exitValue(),
                        detail));
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.service.impl.canvas_ffmpeg_support.2"));
            }
        } catch (ServiceException error) {
            throw error;
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_ffmpeg_support.6"));
        } catch (IOException error) {
            log.error(Messages.get("log.application_core.canvas.service.impl.canvas_ffmpeg_support.3"), error);
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_ffmpeg_support.2"));
        }
    }

    private static String tail(Path output) {
        try {
            String text = Files.readString(output, StandardCharsets.UTF_8);
            return text.length() <= MAX_LOG_CHARS ? text : text.substring(text.length() - MAX_LOG_CHARS);
        } catch (IOException error) {
            return "";
        }
    }
}
