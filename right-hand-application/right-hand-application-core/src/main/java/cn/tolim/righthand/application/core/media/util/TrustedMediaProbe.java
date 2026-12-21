package cn.tolim.righthand.application.core.media.util;

import cn.tolim.righthand.application.core.compose.config.MpsConfigManager;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class TrustedMediaProbe {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int MAX_BYTES = 32 * 1024 * 1024;
    private final MpsConfigManager config;

    public Metadata audio(byte[] bytes) {
        if (bytes == null || bytes.length == 0 || bytes.length > MAX_BYTES)
            throw new ServiceException(Messages.get("error.application_core.media.util.trusted_media_probe.1"));
        Path file = null;
        Process process = null;
        try {
            file = Files.createTempFile(
                    cn.tolim.righthand.communal.config.RightHandAppConfig.getTemporaryDirectory(),
                    "right-hand-media-probe-",
                    ".bin");
            Files.write(file, bytes);
            process = new ProcessBuilder(
                            config.getMpsProperties().getFfprobePath(),
                            "-v",
                            "error",
                            "-protocol_whitelist",
                            "file,pipe",
                            "-select_streams",
                            "a:0",
                            "-show_entries",
                            "stream=codec_name,sample_rate,channels,duration:format=duration,format_name",
                            "-of",
                            "json",
                            file.toString())
                    .redirectErrorStream(true)
                    .start();
            if (!process.waitFor(8, TimeUnit.SECONDS) || process.exitValue() != 0)
                throw new ServiceException(Messages.get("error.application_core.media.util.trusted_media_probe.2"));
            byte[] output = process.getInputStream().readNBytes(65537);
            if (output.length > 65536)
                throw new ServiceException(Messages.get("error.application_core.media.util.trusted_media_probe.2"));
            JsonNode root = MAPPER.readTree(output);
            JsonNode stream = root.path("streams").path(0);
            BigDecimal seconds = positiveDuration(stream.path("duration").asText());
            if (seconds == null)
                seconds = positiveDuration(root.path("format").path("duration").asText());
            if (seconds == null)
                throw new ServiceException(Messages.get("error.application_core.media.util.trusted_media_probe.3"));
            long millis = seconds.multiply(BigDecimal.valueOf(1000))
                    .setScale(0, RoundingMode.CEILING)
                    .longValueExact();
            int sampleRate = Integer.parseInt(stream.path("sample_rate").asText());
            int channels = stream.path("channels").asInt();
            String format = root.path("format").path("format_name").asText();
            if (millis <= 0 || sampleRate <= 0 || channels <= 0 || format.isBlank())
                throw new ServiceException(Messages.get("error.application_core.media.util.trusted_media_probe.2"));
            return new Metadata(
                    millis,
                    bytes.length,
                    sampleRate,
                    channels,
                    format,
                    stream.path("codec_name").asText());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ServiceException(Messages.get("error.application_core.media.util.trusted_media_probe.4"));
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            log.info(Messages.get(
                    "log.application_core.media.util.trusted_media_probe.1",
                    ex.getClass().getSimpleName()));
            throw new ServiceException(Messages.get("error.application_core.media.util.trusted_media_probe.2"));
        } finally {
            if (process != null && process.isAlive()) process.destroyForcibly();
            if (file != null) {
                try {
                    Files.deleteIfExists(file);
                } catch (Exception ex) {
                    log.warn(Messages.get("log.application_core.media.util.trusted_media_probe.2", file));
                }
            }
        }
    }

    private static BigDecimal positiveDuration(String value) {
        try {
            BigDecimal result = new BigDecimal(value);
            return result.signum() > 0 ? result : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    public VideoMetadata video(byte[] bytes) {
        if (bytes == null || bytes.length < 12 || bytes.length > 256 * 1024 * 1024)
            throw new InvalidVideoException(Messages.get("error.application_core.media.util.trusted_media_probe.5"));
        Path file = null;
        Process process = null;
        try {
            file = Files.createTempFile(
                    cn.tolim.righthand.communal.config.RightHandAppConfig.getTemporaryDirectory(),
                    "right-hand-video-probe-",
                    ".mp4");
            Files.write(file, bytes);
            process = new ProcessBuilder(
                            config.getMpsProperties().getFfprobePath(),
                            "-v",
                            "error",
                            "-protocol_whitelist",
                            "file,pipe",
                            "-show_entries",
                            "stream=codec_type,codec_name,width,height,avg_frame_rate,duration:format=duration,format_name",
                            "-of",
                            "json",
                            file.toString())
                    .redirectErrorStream(true)
                    .start();
            if (!process.waitFor(8, TimeUnit.SECONDS))
                throw new ServiceException(Messages.get("error.application_core.media.util.trusted_media_probe.6"));
            if (process.exitValue() != 0)
                throw new InvalidVideoException(
                        Messages.get("error.application_core.media.util.trusted_media_probe.7"));
            byte[] output = process.getInputStream().readNBytes(65537);
            if (output.length > 65536)
                throw new ServiceException(Messages.get("error.application_core.media.util.trusted_media_probe.8"));
            JsonNode root = MAPPER.readTree(output);
            JsonNode video = null;
            boolean audio = false;
            for (JsonNode stream : root.path("streams")) {
                if ("video".equals(stream.path("codec_type").asText()) && video == null) video = stream;
                audio |= "audio".equals(stream.path("codec_type").asText());
            }
            if (video == null
                    || video.path("width").asInt() <= 0
                    || video.path("height").asInt() <= 0)
                throw new InvalidVideoException(
                        Messages.get("error.application_core.media.util.trusted_media_probe.9"));
            BigDecimal duration =
                    positiveDuration(root.path("format").path("duration").asText());
            if (duration == null)
                duration = positiveDuration(video.path("duration").asText());
            if (duration == null)
                throw new InvalidVideoException(
                        Messages.get("error.application_core.media.util.trusted_media_probe.10"));
            String[] rate = video.path("avg_frame_rate").asText().split("/");
            BigDecimal fps = rate.length == 2
                    ? new BigDecimal(rate[0]).divide(new BigDecimal(rate[1]), 6, RoundingMode.HALF_UP)
                    : new BigDecimal(rate[0]);
            if (fps.signum() <= 0
                    || !root.path("format").path("format_name").asText().contains("mp4"))
                throw new InvalidVideoException(
                        Messages.get("error.application_core.media.util.trusted_media_probe.11"));
            return new VideoMetadata(
                    duration.multiply(BigDecimal.valueOf(1000))
                            .setScale(0, RoundingMode.CEILING)
                            .longValueExact(),
                    bytes.length,
                    video.path("width").asInt(),
                    video.path("height").asInt(),
                    fps,
                    audio);
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            throw new ServiceException(Messages.get("error.application_core.media.util.trusted_media_probe.12"));
        } catch (InvalidVideoException failure) {
            throw failure;
        } catch (ServiceException failure) {
            throw failure;
        } catch (Exception failure) {
            throw new ServiceException(Messages.get("error.application_core.media.util.trusted_media_probe.8"));
        } finally {
            if (process != null && process.isAlive()) process.destroyForcibly();
            if (file != null)
                try {
                    Files.deleteIfExists(file);
                } catch (Exception failure) {
                    log.warn(Messages.get("log.application_core.media.util.trusted_media_probe.3", file));
                }
        }
    }

    public record VideoMetadata(
            long durationMs, long sizeBytes, int width, int height, BigDecimal fps, boolean audio) {}

    public static final class InvalidVideoException extends RuntimeException {
        public InvalidVideoException(String message) {
            super(message);
        }
    }

    public record Metadata(
            long durationMs, long sizeBytes, int sampleRate, int channels, String format, String codec) {}
}
