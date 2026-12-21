package cn.tolim.righthand.application.core.media.provider.audio;

import cn.tolim.righthand.application.core.media.service.MediaPreparationErrorCode;
import cn.tolim.righthand.application.core.media.service.VerifiedMediaMetadataService;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class SeedAudioArkRequest {
    static final String VENDOR = "seed-ark";
    static final String PROVIDER = "volcengine_seed_audio";
    static final String MODEL = "doubao-seed-audio-1-5-261128";
    static final String PROTOCOL = "seed-ark-audio";
    private static final Set<String> AUDIO_FORMATS = Set.of("wav", "mp3");
    private static final Set<String> IMAGE_FORMATS =
            Set.of("jpg", "jpeg", "png", "webp", "bmp", "tiff", "gif", "heic", "heif");
    private static final Set<String> VIDEO_FORMATS = Set.of("mp4", "mov");
    private static final int MAX_SECONDS = 360;
    private static final long MB = 1024L * 1024;

    private SeedAudioArkRequest() {}

    static Map<String, Object> toWire(JsonNode options) {
        List<Map<String, Object>> content = new ArrayList<>();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", MODEL);
        payload.put("content", content);
        if (options.hasNonNull("prompt"))
            content.add(Map.of("type", "text", "text", options.path("prompt").asText()));
        for (JsonNode reference : options.path("reference_audio")) {
            content.add(media("audio_url", "reference_audio", reference.asText()));
        }
        if (options.hasNonNull("reference_image"))
            content.add(media(
                    "image_url",
                    "reference_image",
                    options.path("reference_image").asText()));
        if (options.hasNonNull("source_audio"))
            content.add(media(
                    "audio_url", "separate_audio", options.path("source_audio").asText()));
        boolean dubbing = options.hasNonNull("dubbing_config");
        if (options.hasNonNull("video_url")) {
            content.add(media(
                    "video_url",
                    dubbing ? "dubbing_video" : "reference_video",
                    options.path("video_url").asText()));
        }
        for (String field : List.of("output_format", "watermark", "audio_config", "include", "dubbing_config")) {
            if (options.hasNonNull(field)) payload.put(field, options.get(field));
        }
        if (options.path("dubbing_config").hasNonNull("custom_subtitle")) {
            var settings = ((com.fasterxml.jackson.databind.node.ObjectNode) options.get("dubbing_config")).deepCopy();
            String subtitle = settings.path("custom_subtitle").asText();
            settings.putObject("custom_subtitle").put("format", "srt").put("url", subtitle);
            payload.put("dubbing_config", settings);
        }
        return payload;
    }

    private static Map<String, Object> media(String type, String role, String url) {
        return Map.of("type", type, "role", role, type, Map.of("url", url));
    }

    static void validateOptions(JsonNode options) {
        int count = options.path("reference_audio").size();
        if (count > 6)
            reject(Messages.get("error.application_core.media.provider.audio.seed_audio_ark_request.1", count));
        var audio = options.path("audio_config");
        if ("ogg_opus".equals(options.path("output_format").asText())
                && audio.has("sample_rate")
                && audio.path("sample_rate").asInt() != 48000)
            reject(Messages.get("error.application_core.media.provider.audio.seed_audio_ark_request.2"));
        String prompt = options.path("prompt").asText();
        if (options.has("prompt") && prompt.isBlank())
            reject(Messages.get("error.application_core.media.provider.audio.seed_audio_ark_request.3"));
    }

    static Map<String, Object> billing(
            OfficialAudioContractRegistry.Plan plan, VerifiedMediaMetadataService metadata, boolean verify) {
        BigDecimal totalReferences = BigDecimal.ZERO;
        BigDecimal soundtrackSeconds = BigDecimal.valueOf(MAX_SECONDS);
        BigDecimal sourceVideoSeconds = BigDecimal.ZERO;
        int references = 0;
        int videos = 0;
        boolean separates = plan.operation().endsWith(".separation");
        boolean dubs = plan.operation().endsWith("dubbing");
        Object raw = plan.body().get("content");
        if (!(raw instanceof List<?> items))
            throw MediaPreparationErrorCode.MODEL_PARAMETERS_INVALID.reject(
                    Messages.get("error.application_core.media.provider.audio.seed_audio_ark_request.4"));
        for (Object value : items) {
            if (!(value instanceof Map<?, ?> item) || !(item.get("role") instanceof String role)) continue;
            String field = (String) item.get("type");
            String url = String.valueOf(((Map<?, ?>) item.get(field)).get("url"));
            boolean reference = role.equals("reference_audio");
            boolean video = field.equals("video_url");
            if (reference) references++;
            if (video) videos++;
            if (reference && isVoice(url)) continue;
            URI address = requireMediaAddress(url, video);
            if (!verify) continue;
            String kind = field.substring(0, field.length() - 4);
            VerifiedMediaMetadataService.Metadata data = metadata.inspect(url, kind);
            switch (kind) {
                case "audio" -> {
                    requireFile(
                            data,
                            AUDIO_FORMATS,
                            separates ? 90 : 15,
                            Messages.get("error.application_core.media.provider.audio.seed_audio_ark_request.5"),
                            2,
                            separates ? MAX_SECONDS : 30);
                    if (reference) totalReferences = totalReferences.add(data.durationSeconds());
                    if (separates) soundtrackSeconds = data.durationSeconds().multiply(BigDecimal.valueOf(6));
                }
                case "image" -> {
                    if (!IMAGE_FORMATS.contains(data.format()) || data.sizeBytes() > 10 * MB)
                        reject(Messages.get("error.application_core.media.provider.audio.seed_audio_ark_request.6"));
                    requireDimensions(
                            data, Messages.get("error.application_core.media.provider.audio.seed_audio_ark_request.7"));
                }
                case "video" -> {
                    requireFile(
                            data,
                            VIDEO_FORMATS,
                            "tos".equals(address.getScheme()) ? 1024 : 200,
                            Messages.get("error.application_core.media.provider.audio.seed_audio_ark_request.8"),
                            4,
                            MAX_SECONDS);
                    requireDimensions(
                            data, Messages.get("error.application_core.media.provider.audio.seed_audio_ark_request.8"));
                    long pixels = (long) data.width() * data.height();
                    if (pixels < 172800
                            || pixels > 2086876
                            || data.fps() == null
                            || data.fps().compareTo(BigDecimal.valueOf(12)) < 0
                            || data.fps().compareTo(BigDecimal.valueOf(60)) > 0)
                        reject(Messages.get("error.application_core.media.provider.audio.seed_audio_ark_request.9"));
                    sourceVideoSeconds = data.durationSeconds();
                    if (dubs) soundtrackSeconds = sourceVideoSeconds;
                }
                default ->
                    reject(Messages.get("error.application_core.media.provider.audio.seed_audio_ark_request.10"));
            }
        }
        if (plan.body().get("dubbing_config") instanceof JsonNode config && config.hasNonNull("custom_subtitle")) {
            String url = config.path("custom_subtitle").path("url").asText();
            requireMediaAddress(url, true);
            if (verify) verifySubtitles(metadata.readTrustedBytes(url, 1024 * 1024), sourceVideoSeconds);
        }
        if (totalReferences.compareTo(BigDecimal.valueOf(180)) > 0)
            reject(Messages.get("error.application_core.media.provider.audio.seed_audio_ark_request.11"));
        if (separates && !verify) soundtrackSeconds = BigDecimal.valueOf(6L * MAX_SECONDS);
        return Map.of(
                "operation",
                plan.operation(),
                "duration",
                soundtrackSeconds.setScale(0, RoundingMode.CEILING).intValueExact(),
                "singleDuration",
                soundtrackSeconds,
                "outputCount",
                1,
                "inputVideoSeconds",
                sourceVideoSeconds,
                "referenceAudioCount",
                references,
                "inputVideoCount",
                videos,
                "inputAudioSeconds",
                totalReferences);
    }

    private static final java.util.regex.Pattern CUE = java.util.regex.Pattern.compile(
            "([0-9]{2}:[0-5][0-9]:[0-5][0-9],[0-9]{3})[ \\t]+-->[ \\t]+([0-9]{2}:[0-5][0-9]:[0-5][0-9],[0-9]{3})");

    private static void verifySubtitles(byte[] bytes, BigDecimal duration) {
        String content;
        try {
            content = java.nio.charset.StandardCharsets.UTF_8
                    .newDecoder()
                    .decode(java.nio.ByteBuffer.wrap(bytes))
                    .toString();
        } catch (java.nio.charset.CharacterCodingException invalid) {
            throw MediaPreparationErrorCode.MODEL_PARAMETERS_INVALID.reject(
                    Messages.get("error.application_core.media.provider.audio.seed_audio_ark_request.12"));
        }
        content = content.replaceFirst("^\uFEFF", "").replace("\r\n", "\n").strip();
        if (content.isEmpty())
            reject(Messages.get("error.application_core.media.provider.audio.seed_audio_ark_request.13"));
        long previousEnd = 0;
        long durationMs = duration.movePointRight(3).longValue();
        for (String cue : content.split("\\n[ \\t]*\\n+")) {
            String[] lines = cue.split("\n", 3);
            if (lines.length != 3 || !lines[0].matches("[0-9]+") || lines[2].isBlank())
                reject(Messages.get("error.application_core.media.provider.audio.seed_audio_ark_request.14"));
            var times = CUE.matcher(lines[1].strip());
            if (!times.matches())
                reject(Messages.get("error.application_core.media.provider.audio.seed_audio_ark_request.15"));
            long start = milliseconds(times.group(1)), end = milliseconds(times.group(2));
            if (start < previousEnd || start >= end || end > durationMs || end - start > 15000) {
                reject(Messages.get("error.application_core.media.provider.audio.seed_audio_ark_request.16"));
            }
            previousEnd = end;
        }
    }

    private static long milliseconds(String value) {
        String[] parts = value.split("[:,]");
        return ((Long.parseLong(parts[0]) * 60 + Long.parseLong(parts[1])) * 60 + Long.parseLong(parts[2])) * 1000
                + Long.parseLong(parts[3]);
    }

    static boolean isVoice(String url) {
        return url.matches("(?:speaker|file)://[A-Za-z0-9_-]{1,160}");
    }

    private static URI requireMediaAddress(String url, boolean video) {
        try {
            URI uri = URI.create(url);
            if (uri.getHost() != null
                    && uri.getUserInfo() == null
                    && uri.getScheme() != null
                    && (Set.of("http", "https").contains(uri.getScheme()) || video && "tos".equals(uri.getScheme())))
                return uri;
        } catch (IllegalArgumentException ignored) {
        }
        throw MediaPreparationErrorCode.MODEL_PARAMETERS_INVALID.reject(
                Messages.get("error.application_core.media.provider.audio.seed_audio_ark_request.17"));
    }

    private static void requireFile(
            VerifiedMediaMetadataService.Metadata data,
            Set<String> formats,
            long maxMb,
            String subject,
            int minSeconds,
            int maxSeconds) {
        if (!formats.contains(data.format()) || data.sizeBytes() > maxMb * MB)
            reject(Messages.get(
                    "error.application_core.media.provider.audio.seed_audio_ark_request.18", subject, maxMb));
        if (data.durationSeconds() == null
                || data.durationSeconds().compareTo(BigDecimal.valueOf(minSeconds)) < 0
                || data.durationSeconds().compareTo(BigDecimal.valueOf(maxSeconds)) > 0) {
            reject(Messages.get(
                    "error.application_core.media.provider.audio.seed_audio_ark_request.19",
                    subject,
                    minSeconds,
                    maxSeconds));
        }
    }

    private static void requireDimensions(VerifiedMediaMetadataService.Metadata data, String label) {
        int w = data.width(), h = data.height();
        if (w < 300 || h < 300 || w > 6000 || h > 6000 || w * 5 < h * 2 || w * 2 > h * 5)
            reject(Messages.get("error.application_core.media.provider.audio.seed_audio_ark_request.20", label));
    }

    private static void reject(String message) {
        throw MediaPreparationErrorCode.MODEL_PARAMETERS_INVALID.reject(message);
    }
}
