package cn.tolim.righthand.application.core.media.provider.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.AudioProviderClient;
import cn.tolim.righthand.application.core.media.provider.ProviderErrorSanitizer;
import cn.tolim.righthand.application.core.media.provider.ProviderResponseHelper;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.tokendance.security.TokenDancePublicMediaDownloader;
import cn.tolim.righthand.communal.oss.factory.OssFactory;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class MinimaxMusicProviderClient implements AudioProviderClient {

    @Override
    public boolean usesSynchronousExecution(AiModelConfigVo config, MediaAudioGenerateRequest request) {
        return cn.tolim.righthand.application.core.media.provider.audio.OfficialAudioContractRegistry
                .hasExplicitOperation(config);
    }

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.media.provider.audio.OfficialAudioProtocolSupport officialAudio;

    @Override
    public void validate(AiModelConfigVo config, MediaAudioGenerateRequest request, boolean metadata) {
        if (cn.tolim.righthand.application.core.media.provider.audio.OfficialAudioContractRegistry.hasExplicitOperation(
                config)) officialAudio.validate("minimax", config, request, metadata);
        else buildBody(config, request);
    }

    public static final String PROTOCOL = "minimax-music";
    private static final Set<String> MODELS = Set.of("music-3.0", "music-2.6", "music-cover");
    private static final int MAX_AUDIO_BYTES = 50 * 1024 * 1024;

    @Override
    public String protocol() {
        return PROTOCOL;
    }

    @Override
    public boolean supportsProviderCode(String providerCode) {
        return "minimax".equalsIgnoreCase(StrUtil.trim(providerCode));
    }

    @Override
    public boolean supportsModel(String modelName) {
        return MODELS.contains(StrUtil.trim(modelName));
    }

    @Override
    public ProviderSubmitResult submit(AiModelConfigVo config, MediaAudioGenerateRequest request) {
        if (cn.tolim.righthand.application.core.media.provider.audio.OfficialAudioContractRegistry.hasExplicitOperation(
                config)) return officialAudio.submit("minimax", config, request);
        Map<String, Object> body = buildBody(config, request);
        if (StrUtil.isBlank(config.getApiKey())) {
            throw cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.notSent(
                    Messages.get("error.application_core.media.provider.impl.minimax_h3_video_provider_client.11"));
        }
        final String url;
        try {
            String baseUrl = "https://api.minimaxi.com".equalsIgnoreCase(StrUtil.trim(config.getBaseUrl()))
                    ? "https://api.minimax.cn"
                    : config.getBaseUrl();
            url = ProviderEndpointUtils.buildSubmitUrl(baseUrl, config.getApiSuffix());
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.minimax_h3_video_provider_client.4"));
        }
        String raw;
        int status;
        try (HttpResponse response = HttpRequest.post(url)
                .header("Authorization", "Bearer " + config.getApiKey().trim())
                .header("Content-Type", "application/json")
                .body(JSONUtil.toJsonStr(
                        cn.tolim.righthand.application.core.model.definition.ModelConfiguredRequestBody.apply(
                                config, body, request)))
                .timeout(300_000)
                .execute()) {
            status = response.getStatus();
            raw = response.body();
        } catch (Exception ex) {
            log.warn(
                    "MiniMax Music submit outcome unknown, modelCode={}, error={}",
                    config.getModelCode(),
                    ex.getClass().getSimpleName());
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.minimax_music_provider_client.1"));
        }
        if (status < 200 || status >= 300) {
            return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.httpResponse(
                    status, raw, config.getModelCode());
        }
        JsonNode root = ProviderResponseHelper.readTree(raw);
        JsonNode base = root == null ? null : root.path("base_resp");
        if (base != null
                && base.path("status_code").canConvertToInt()
                && base.path("status_code").asInt() > 0
                && StrUtil.isBlank(ProviderResponseHelper.findFirstUrl(root))
                && StrUtil.isBlank(ProviderResponseHelper.readText(root, "task_id", "data.task_id", "data.id"))) {
            return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.reportedFailure(
                    base.path("status_msg").asText("上游明确拒绝音乐生成"), config.getModelCode());
        }
        if (base == null || base.path("status_code").asInt(-1) != 0) {
            return ProviderSubmitResult.builder()
                    .rawResponse(ProviderErrorSanitizer.safeMessage(
                            raw,
                            Messages.get(
                                    "error.application_core.media.provider.impl.minimax_music_provider_client.14")))
                    .build();
        }
        JsonNode data = root.path("data");
        if (data.path("status").asInt(-1) != 2) {
            return ProviderSubmitResult.builder()
                    .rawResponse(
                            Messages.get("error.application_core.media.provider.impl.minimax_music_provider_client.15"))
                    .build();
        }
        String resultUrl = data.path("audio").asText(null);
        if (!isHttpUrl(resultUrl)) {
            return ProviderSubmitResult.builder()
                    .rawResponse(
                            Messages.get("error.application_core.media.provider.impl.minimax_music_provider_client.16"))
                    .build();
        }
        byte[] bytes = TokenDancePublicMediaDownloader.download(resultUrl, 10_000, 180_000);
        if (bytes.length == 0 || bytes.length > MAX_AUDIO_BYTES) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.minimax_music_provider_client.2"));
        }
        String format = request.getAudioFormat() == null ? "mp3" : request.getAudioFormat();
        String contentType = "mp3".equals(format) ? "audio/mpeg" : "audio/" + format;
        String ossUrl;
        try {
            ossUrl = OssFactory.instance()
                    .uploadSuffix(bytes, "." + format, contentType)
                    .getUrl();
        } catch (IOException ex) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.minimax_music_provider_client.3"));
        }
        if (StrUtil.isBlank(ossUrl)) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.minimax_music_provider_client.3"));
        }
        long durationMs = root.path("extra_info").path("music_duration").asLong(0);
        return ProviderSubmitResult.builder()
                .ossUrl(ossUrl)
                .audioDurationMs(durationMs > 0 ? durationMs : null)
                .rawResponse("{\"music_status\":2}")
                .build();
    }

    @Override
    public ProviderTaskResult query(AiModelConfigVo config, String taskId) {
        return ProviderTaskResult.builder()
                .status("PROCESSING")
                .querySuccessful(Boolean.FALSE)
                .terminalConfirmed(Boolean.FALSE)
                .errorMessage(
                        Messages.get("error.application_core.media.provider.impl.minimax_music_provider_client.17"))
                .build();
    }

    public static Map<String, Object> buildBody(AiModelConfigVo config, MediaAudioGenerateRequest request) {
        if (config == null || request == null || request.isPreviewMode()) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.minimax_music_provider_client.4"));
        }
        String model = StrUtil.trim(config.getRealModelCode());
        if (!MODELS.contains(model)) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.minimax_music_provider_client.5"));
        }
        Map<String, Object> options = request.getOptions() == null ? Map.of() : request.getOptions();
        String prompt = stringOption(options, "prompt");
        if (!options.containsKey("prompt")) {
            prompt = StrUtil.trimToEmpty(request.getTtsText());
        }
        String lyrics = stringOption(options, "lyrics");
        boolean cover = "music-cover".equals(model);
        boolean instrumental = booleanOption(options, "isInstrumental", false);
        boolean optimizer = booleanOption(options, "lyricsOptimizer", false);
        String audioUrl = stringOption(options, "audioUrl");
        String featureId = stringOption(options, "coverFeatureId");
        if (options.containsKey("audioBase64")) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.minimax_music_provider_client.6"));
        }
        if (cover) {
            if (prompt.length() < 10
                    || prompt.length() > 300
                    || instrumental
                    || optimizer
                    || (StrUtil.isNotBlank(audioUrl) == StrUtil.isNotBlank(featureId))
                    || (StrUtil.isNotBlank(featureId) && (lyrics.length() < 10 || lyrics.length() > 1000))
                    || (StrUtil.isNotBlank(lyrics) && (lyrics.length() < 10 || lyrics.length() > 1000))) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.impl.minimax_music_provider_client.7"));
            }
            if (StrUtil.isNotBlank(audioUrl) && !isHttpUrl(audioUrl)) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.impl.minimax_music_provider_client.8"));
            }
        } else if (prompt.length() > 2000
                || (instrumental && prompt.isBlank())
                || lyrics.length() > 3500
                || (!instrumental && lyrics.isBlank() && (!optimizer || prompt.isBlank()))
                || StrUtil.isNotBlank(audioUrl)
                || StrUtil.isNotBlank(featureId)) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.minimax_music_provider_client.9"));
        }
        String format = StrUtil.blankToDefault(request.getAudioFormat(), "mp3");
        if (!Set.of("mp3", "wav", "pcm").contains(format)) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.minimax_music_provider_client.10"));
        }
        int sampleRate = request.getSampleRate() == null ? 44100 : request.getSampleRate();
        if (!Set.of(16000, 24000, 32000, 44100).contains(sampleRate)) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.minimax_music_provider_client.11"));
        }
        int bitrate = intOption(options, "bitrate", 256000);
        if (!Set.of(32000, 64000, 128000, 256000).contains(bitrate)) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.minimax_music_provider_client.12"));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        if (!prompt.isBlank()) body.put("prompt", prompt);
        if (!lyrics.isBlank()) body.put("lyrics", lyrics);
        body.put("stream", false);
        body.put("output_format", "url");
        body.put("audio_setting", Map.of("sample_rate", sampleRate, "bitrate", bitrate, "format", format));
        if (cover) {
            if (StrUtil.isNotBlank(audioUrl)) body.put("audio_url", audioUrl);
            else body.put("cover_feature_id", featureId);
        } else {
            body.put("is_instrumental", instrumental);
            body.put("lyrics_optimizer", optimizer);
        }
        if (options.containsKey("aigcWatermark")) {
            body.put("aigc_watermark", booleanOption(options, "aigcWatermark", false));
        }
        return body;
    }

    private static String stringOption(Map<String, Object> options, String key) {
        Object value = options.get(key);
        if (value == null) return "";
        if (!(value instanceof String text))
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.minimax_music_provider_client.13"));
        return text.trim();
    }

    private static boolean booleanOption(Map<String, Object> options, String key, boolean fallback) {
        Object value = options.get(key);
        if (value == null) return fallback;
        if (!(value instanceof Boolean result))
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.minimax_music_provider_client.13"));
        return result;
    }

    private static int intOption(Map<String, Object> options, String key, int fallback) {
        Object value = options.get(key);
        if (value == null) return fallback;
        if (!(value instanceof Number number) || number.doubleValue() != number.intValue()) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.minimax_music_provider_client.13"));
        }
        return number.intValue();
    }

    private static boolean isHttpUrl(String raw) {
        try {
            URI uri = URI.create(StrUtil.trimToEmpty(raw));
            return Set.of("http", "https").contains(uri.getScheme())
                    && StrUtil.isNotBlank(uri.getHost())
                    && uri.getUserInfo() == null;
        } catch (RuntimeException ex) {
            return false;
        }
    }
}
