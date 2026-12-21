package cn.tolim.righthand.application.core.media.provider.impl;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.common.error.ErrorNormalizer;
import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.common.error.TaskErrorResult;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.constants.VolcengineTtsConstants;
import cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.AudioProviderClient;
import cn.tolim.righthand.application.core.media.provider.ProviderErrorSanitizer;
import cn.tolim.righthand.application.core.media.provider.ProviderResponseHelper;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.util.AudioDurationProber;
import cn.tolim.righthand.application.core.media.util.WavAudioSupport;
import cn.tolim.righthand.application.core.voice.util.VoiceEmotionCapability;
import cn.tolim.righthand.communal.constant.HttpConstants;
import cn.tolim.righthand.communal.oss.entity.UploadResult;
import cn.tolim.righthand.communal.oss.factory.OssFactory;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class VolcengineTtsProviderClient implements AudioProviderClient {

    @Override
    public String protocol() {
        return VolcengineTtsConstants.PROTOCOL_TTS;
    }

    @Override
    public boolean supportsProviderCode(String providerCode) {
        if (providerCode == null || providerCode.isBlank()) {
            return false;
        }
        String trimmed = providerCode.trim().toLowerCase();
        return "volcengine_tts".equals(trimmed) || "volcengine".equals(trimmed) || "doubao".equals(trimmed);
    }

    @Override
    public boolean supportsModel(String modelName) {
        if (AudioProviderClient.super.supportsModel(modelName)) {
            return true;
        }
        String normalized = StringUtils.defaultString(modelName).toLowerCase();
        return normalized.contains(VolcengineTtsConstants.MODEL_HINT_SEED_TTS)
                || normalized.contains(VolcengineTtsConstants.MODEL_HINT_SEED_ICL);
    }

    @Override
    public ProviderSubmitResult submit(AiModelConfigVo modelConfig, MediaAudioGenerateRequest request) {
        validateAuth(modelConfig);
        validateRequest(request);

        String requestId = IdUtil.fastSimpleUUID();
        Map<String, Object> body = buildRequestBody(modelConfig, request);
        String json = JSONUtil.toJsonStr(
                cn.tolim.righthand.application.core.model.definition.ModelConfiguredRequestBody.apply(
                        modelConfig, body, request));
        String url = buildSubmitUrl(modelConfig);
        String resourceId = resolveResourceId(modelConfig);
        String format = StrUtil.isNotBlank(request.getAudioFormat())
                ? request.getAudioFormat()
                : VolcengineTtsConstants.DEFAULT_AUDIO_FORMAT;

        log.info(Messages.get(
                "log.application_core.media.provider.impl.volcengine_tts_provider_client.1",
                modelConfig.getModelCode(),
                request.getVoiceCode(),
                StrUtil.length(request.getTtsText()),
                resourceId,
                requestId));

        String raw;
        try {
            raw = doStream(url, modelConfig, resourceId, json, requestId);
        } catch (Exception ex) {
            log.error(
                    Messages.get(
                            "log.application_core.media.provider.impl.volcengine_tts_provider_client.2",
                            modelConfig.getModelCode(),
                            request.getVoiceCode()),
                    ex);
            return ProviderSubmitResult.builder().rawResponse(ex.getMessage()).build();
        }

        StreamParseResult parsed = parseStream(raw);
        if (StrUtil.isNotBlank(parsed.errorLine)) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.volcengine_tts_provider_client.3",
                    parsed.errorCode,
                    parsed.errorMessage,
                    modelConfig.getModelCode(),
                    resourceId));
            return errorResult(parsed);
        }
        if (Objects.isNull(parsed.audio) || parsed.audio.length == 0) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.volcengine_tts_provider_client.4",
                    modelConfig.getModelCode(),
                    StrUtil.length(raw)));
            return ProviderSubmitResult.builder()
                    .rawResponse(VolcengineTtsConstants.ERR_TTS_NO_AUDIO)
                    .build();
        }

        byte[] audioBytes = wrapWavIfNeeded(parsed.audio, format, resolveSampleRate(request));
        if (Objects.isNull(audioBytes)) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.volcengine_tts_provider_client.5",
                    modelConfig.getModelCode(),
                    parsed.audio.length));
            return ProviderSubmitResult.builder()
                    .rawResponse(VolcengineTtsConstants.ERR_TTS_STREAM)
                    .build();
        }

        Long audioDurationMs = resolveAudioDurationMs(audioBytes);

        if (request.isPreviewMode()) {
            String audioBase64 = Base64.getEncoder().encodeToString(audioBytes);
            log.info(Messages.get(
                    "log.application_core.media.provider.impl.volcengine_tts_provider_client.6",
                    modelConfig.getModelCode(),
                    audioBytes.length,
                    audioDurationMs));
            return ProviderSubmitResult.builder()
                    .audioBase64(audioBase64)
                    .audioDurationMs(audioDurationMs)
                    .build();
        }

        String ossUrl = uploadAudioToOss(audioBytes, format);
        if (StrUtil.isBlank(ossUrl)) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.volcengine_tts_provider_client.7",
                    modelConfig.getModelCode(),
                    audioBytes.length));
            return ProviderSubmitResult.builder()
                    .rawResponse(VolcengineTtsConstants.ERR_TTS_STREAM)
                    .build();
        }
        log.info(Messages.get(
                "log.application_core.media.provider.impl.volcengine_tts_provider_client.8",
                modelConfig.getModelCode(),
                audioBytes.length,
                audioDurationMs));
        return ProviderSubmitResult.builder()
                .ossUrl(ossUrl)
                .audioDurationMs(audioDurationMs)
                .build();
    }

    @Override
    public ProviderTaskResult query(AiModelConfigVo modelConfig, String providerTaskId) {
        log.error(Messages.get(
                "log.application_core.media.provider.impl.volcengine_tts_provider_client.9", providerTaskId));
        return ProviderTaskResult.builder()
                .status("PROCESSING")
                .errorMessage(VolcengineTtsConstants.ERR_TTS_QUERY)
                .querySuccessful(Boolean.FALSE)
                .terminalConfirmed(Boolean.FALSE)
                .build();
    }

    private Map<String, Object> buildRequestBody(AiModelConfigVo modelConfig, MediaAudioGenerateRequest request) {
        Map<String, Object> reqParams = new LinkedHashMap<>();

        String ssml = MapUtil.getStr(request.getOptions(), VolcengineTtsConstants.OPTIONS_SSML);
        if (StrUtil.isNotBlank(ssml)) {
            reqParams.put(VolcengineTtsConstants.FIELD_SSML, ssml);
        } else {
            reqParams.put(VolcengineTtsConstants.FIELD_TEXT, request.getTtsText());
        }

        String subModel = resolveSubModel(modelConfig, request);
        if (StrUtil.isNotBlank(subModel)) {
            reqParams.put(VolcengineTtsConstants.FIELD_MODEL, subModel);
        }

        reqParams.put(VolcengineTtsConstants.FIELD_SPEAKER, request.getVoiceCode());

        reqParams.put(VolcengineTtsConstants.FIELD_AUDIO_PARAMS, buildAudioParams(request));

        applyEmotionInstruction(reqParams, modelConfig, request);

        Integer silence = MapUtil.getInt(request.getOptions(), VolcengineTtsConstants.OPTIONS_SILENCE_DURATION_MS);
        if (Objects.nonNull(silence) && silence > 0) {
            reqParams.put(
                    VolcengineTtsConstants.FIELD_ADDITIONS_SILENCE_DURATION,
                    Math.min(silence, VolcengineTtsConstants.SILENCE_DURATION_MAX));
        }

        if (Objects.nonNull(request.getPitch())) {
            int pitch = clamp(request.getPitch(), VolcengineTtsConstants.PITCH_MIN, VolcengineTtsConstants.PITCH_MAX);
            if (pitch != 0) {
                Map<String, Object> postProcess = new LinkedHashMap<>();
                postProcess.put(VolcengineTtsConstants.FIELD_ADDITIONS_POST_PROCESS_PITCH, pitch);
                reqParams.put(VolcengineTtsConstants.FIELD_ADDITIONS_POST_PROCESS, postProcess);
            }
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put(VolcengineTtsConstants.FIELD_REQ_PARAMS, reqParams);
        return body;
    }

    private Map<String, Object> buildAudioParams(MediaAudioGenerateRequest request) {
        Map<String, Object> audio = new LinkedHashMap<>();
        audio.put(VolcengineTtsConstants.FIELD_FORMAT, resolveUpstreamFormat(request.getAudioFormat()));
        audio.put(VolcengineTtsConstants.FIELD_SAMPLE_RATE, resolveSampleRate(request));

        if (Objects.nonNull(request.getSpeechRate())) {
            audio.put(
                    VolcengineTtsConstants.FIELD_SPEECH_RATE,
                    clamp(
                            request.getSpeechRate(),
                            VolcengineTtsConstants.SPEECH_RATE_MIN,
                            VolcengineTtsConstants.SPEECH_RATE_MAX));
        }
        if (Objects.nonNull(request.getLoudnessRate())) {
            audio.put(
                    VolcengineTtsConstants.FIELD_LOUDNESS_RATE,
                    clamp(
                            request.getLoudnessRate(),
                            VolcengineTtsConstants.LOUDNESS_RATE_MIN,
                            VolcengineTtsConstants.LOUDNESS_RATE_MAX));
        }
        if (Boolean.TRUE.equals(request.getEnableTimestamp())) {
            audio.put(VolcengineTtsConstants.FIELD_ENABLE_SUBTITLE, Boolean.TRUE);
        }
        if (StrUtil.isNotBlank(request.getEmotion())) {
            audio.put(VolcengineTtsConstants.FIELD_EMOTION, request.getEmotion().trim());
            int emotionScale = Objects.nonNull(request.getEmotionScale())
                    ? clamp(
                            request.getEmotionScale(),
                            VolcengineTtsConstants.EMOTION_SCALE_MIN,
                            VolcengineTtsConstants.EMOTION_SCALE_MAX)
                    : VolcengineTtsConstants.DEFAULT_EMOTION_SCALE;
            audio.put(VolcengineTtsConstants.FIELD_EMOTION_SCALE, emotionScale);
        }
        return audio;
    }

    private void applyEmotionInstruction(
            Map<String, Object> reqParams, AiModelConfigVo modelConfig, MediaAudioGenerateRequest request) {
        if (StrUtil.isBlank(request.getEmotion())) {
            return;
        }
        String resourceId = resolveResourceId(modelConfig);
        if (!VolcengineTtsConstants.RESOURCE_ID_SEED_TTS_2_0.equalsIgnoreCase(resourceId)) {
            return;
        }
        String label = VoiceEmotionCapability.labelOf(request.getEmotion());
        String instruction = String.format(VolcengineTtsConstants.EMOTION_INSTRUCTION_TEMPLATE, label);
        reqParams.put(VolcengineTtsConstants.FIELD_CONTEXT_TEXTS, List.of(instruction));
    }

    static StreamParseResult parseStream(String body) {
        StreamParseResult result = new StreamParseResult();
        if (StrUtil.isBlank(body)) {
            return result;
        }
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        for (String rawLine : body.split("\n")) {
            String line = rawLine.trim();
            if (line.isEmpty()) {
                continue;
            }
            JsonNode node;
            try {
                node = ProviderResponseHelper.readTree(line);
            } catch (Exception ignored) {
                continue;
            }
            if (Objects.isNull(node)) {
                continue;
            }
            Integer code = ProviderResponseHelper.readInt(node, VolcengineTtsConstants.RESP_CODE);
            JsonNode header = node.path("header");
            if (Objects.isNull(code) && header.isObject()) {
                code = ProviderResponseHelper.readInt(header, VolcengineTtsConstants.RESP_CODE);
            }
            if (Objects.isNull(code) && header.isObject()) {
                code = ProviderResponseHelper.readInt(header, "status_code");
            }
            if (Objects.isNull(code)) {
                continue;
            }
            if (code == VolcengineTtsConstants.STREAM_CODE_CHUNK) {
                String data = ProviderResponseHelper.readText(node, VolcengineTtsConstants.RESP_DATA);
                if (StrUtil.isBlank(data)) {
                    data = ProviderResponseHelper.readText(node, "payload");
                }
                if (StrUtil.isNotBlank(data)) {
                    try {
                        buffer.write(Base64.getDecoder().decode(data));
                    } catch (Exception e) {
                        log.warn(Messages.get(
                                "log.application_core.media.provider.impl.volcengine_tts_provider_client.10",
                                StrUtil.length(data)));
                    }
                }
            } else if (code == VolcengineTtsConstants.STREAM_CODE_END) {
                break;
            } else {
                result.errorCode = code;
                result.errorMessage = ProviderResponseHelper.readText(node, VolcengineTtsConstants.RESP_MESSAGE);
                if (StrUtil.isBlank(result.errorMessage) && header.isObject()) {
                    result.errorMessage = ProviderResponseHelper.readText(header, VolcengineTtsConstants.RESP_MESSAGE);
                }
                result.errorLine = line;
                break;
            }
        }
        result.audio = buffer.toByteArray();
        return result;
    }

    static final class StreamParseResult {
        private byte[] audio;
        private Integer errorCode;
        private String errorMessage;
        private String errorLine;

        byte[] audio() {
            return audio;
        }

        Integer errorCode() {
            return errorCode;
        }

        String errorMessage() {
            return errorMessage;
        }

        String errorLine() {
            return errorLine;
        }

        String errorText() {
            String message = ProviderErrorSanitizer.safeMessage(
                    errorMessage,
                    Messages.get("error.application_core.media.provider.impl.volcengine_tts_provider_client.1"));
            return errorCode == null ? message : "code=" + errorCode + ", message=" + message;
        }
    }

    static ProviderSubmitResult errorResult(StreamParseResult parsed) {
        String errorSource = StrUtil.blankToDefault(parsed.errorLine, parsed.errorMessage);
        String normalized = StrUtil.trimToEmpty(errorSource).toLowerCase(java.util.Locale.ROOT);
        TaskErrorResult error =
                normalized.contains("requested resource not granted") || normalized.contains("resource not granted")
                        ? TaskErrorResult.of(TaskErrorCode.UPSTREAM_SERVICE_NOT_OPEN, errorSource)
                        : ErrorNormalizer.classifyByMessage(errorSource);
        return ProviderSubmitResult.builder()
                .rawResponse(parsed.errorText())
                .errorDetailJson(TaskErrorSnapshot.write(error))
                .build();
    }

    private String resolveUpstreamFormat(String audioFormat) {
        if (StrUtil.isBlank(audioFormat)) {
            return VolcengineTtsConstants.DEFAULT_AUDIO_FORMAT;
        }
        if (VolcengineTtsConstants.AUDIO_FORMAT_WAV.equalsIgnoreCase(audioFormat.trim())) {
            return VolcengineTtsConstants.AUDIO_FORMAT_PCM;
        }
        return audioFormat;
    }

    private int resolveSampleRate(MediaAudioGenerateRequest request) {
        return Objects.nonNull(request.getSampleRate())
                ? request.getSampleRate()
                : VolcengineTtsConstants.DEFAULT_SAMPLE_RATE;
    }

    private byte[] wrapWavIfNeeded(byte[] audioBytes, String audioFormat, int sampleRate) {
        if (StrUtil.isBlank(audioFormat)
                || !VolcengineTtsConstants.AUDIO_FORMAT_WAV.equalsIgnoreCase(audioFormat.trim())) {
            return audioBytes;
        }
        return WavAudioSupport.fromPcm(
                audioBytes,
                sampleRate,
                VolcengineTtsConstants.PCM_CHANNELS,
                VolcengineTtsConstants.PCM_BITS_PER_SAMPLE);
    }

    private Long resolveAudioDurationMs(byte[] audioBytes) {
        Integer durationMs = AudioDurationProber.probeDurationMs(audioBytes);
        if (Objects.isNull(durationMs) || durationMs <= 0) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.volcengine_tts_provider_client.11", audioBytes.length));
            return null;
        }
        return durationMs.longValue();
    }

    private String uploadAudioToOss(byte[] audioBytes, String format) {
        try {
            String fmt = StrUtil.isNotBlank(format)
                    ? format.trim().toLowerCase()
                    : VolcengineTtsConstants.DEFAULT_AUDIO_FORMAT;
            String suffix;
            String contentType;
            switch (fmt) {
                case "wav":
                    suffix = VolcengineTtsConstants.AUDIO_SUFFIX_WAV;
                    contentType = VolcengineTtsConstants.AUDIO_CONTENT_TYPE_WAV;
                    break;
                case "ogg":
                case "ogg_opus":
                    suffix = VolcengineTtsConstants.AUDIO_SUFFIX_OGG;
                    contentType = VolcengineTtsConstants.AUDIO_CONTENT_TYPE_OGG;
                    break;
                case "pcm":
                    suffix = VolcengineTtsConstants.AUDIO_SUFFIX_PCM;
                    contentType = VolcengineTtsConstants.AUDIO_CONTENT_TYPE_PCM;
                    break;
                default:
                    suffix = VolcengineTtsConstants.AUDIO_SUFFIX_MP3;
                    contentType = VolcengineTtsConstants.AUDIO_CONTENT_TYPE_MP3;
            }
            UploadResult uploadResult = OssFactory.instance().uploadSuffix(audioBytes, suffix, contentType);
            return uploadResult.getUrl();
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.media.provider.impl.volcengine_tts_provider_client.12",
                            e.getMessage()),
                    e);
            return null;
        }
    }

    private String resolveResourceId(AiModelConfigVo modelConfig) {
        if (Objects.nonNull(modelConfig) && StrUtil.isNotBlank(modelConfig.getCapabilityJson())) {
            try {
                JsonNode node = ProviderResponseHelper.readTree(modelConfig.getCapabilityJson());
                String fromCapability =
                        ProviderResponseHelper.readText(node, VolcengineTtsConstants.CAPABILITY_KEY_RESOURCE_ID);
                if (StrUtil.isNotBlank(fromCapability)) {
                    return fromCapability;
                }
            } catch (Exception ignored) {
            }
        }
        String code = Objects.nonNull(modelConfig)
                ? StringUtils.defaultString(
                        cn.tolim.righthand.application.core.media.provider.ModelCodeResolver.resolveUpstreamModel(
                                modelConfig, null))
                : "";
        String lower = code.toLowerCase();
        if (lower.startsWith(VolcengineTtsConstants.RESOURCE_ID_SEED_ICL_2_0)) {
            return VolcengineTtsConstants.RESOURCE_ID_SEED_ICL_2_0;
        }
        if (lower.startsWith(VolcengineTtsConstants.RESOURCE_ID_SEED_ICL_1_0)) {
            return VolcengineTtsConstants.RESOURCE_ID_SEED_ICL_1_0;
        }
        if (lower.startsWith(VolcengineTtsConstants.RESOURCE_ID_SEED_TTS_1_0)) {
            return VolcengineTtsConstants.RESOURCE_ID_SEED_TTS_1_0;
        }
        if (lower.startsWith(VolcengineTtsConstants.RESOURCE_ID_SEED_TTS_2_0)) {
            return VolcengineTtsConstants.RESOURCE_ID_SEED_TTS_2_0;
        }
        return VolcengineTtsConstants.RESOURCE_ID_SEED_TTS_2_0;
    }

    private String resolveSubModel(AiModelConfigVo modelConfig, MediaAudioGenerateRequest request) {
        String resourceId = resolveResourceId(modelConfig);
        if (!VolcengineTtsConstants.RESOURCE_ID_SEED_ICL_2_0.equalsIgnoreCase(resourceId)) {
            return null;
        }
        String fromOptions = MapUtil.getStr(request.getOptions(), VolcengineTtsConstants.OPTIONS_SUB_MODEL);
        if (StrUtil.isNotBlank(fromOptions)) {
            return fromOptions;
        }
        if (Objects.nonNull(modelConfig) && StrUtil.isNotBlank(modelConfig.getCapabilityJson())) {
            try {
                JsonNode node = ProviderResponseHelper.readTree(modelConfig.getCapabilityJson());
                return ProviderResponseHelper.readText(node, VolcengineTtsConstants.CAPABILITY_KEY_DEFAULT_SUB_MODEL);
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private String doStream(String url, AiModelConfigVo modelConfig, String resourceId, String json, String requestId) {
        try (HttpResponse response = HttpRequest.post(url)
                .header(HttpConstants.HEADER_CONTENT_TYPE, HttpConstants.CONTENT_TYPE_JSON)
                .header(VolcengineTtsConstants.HEADER_API_KEY, modelConfig.getApiKey())
                .header(VolcengineTtsConstants.HEADER_RESOURCE_ID, resourceId)
                .header(VolcengineTtsConstants.HEADER_REQUEST_ID, requestId)
                .body(json)
                .timeout(VolcengineTtsConstants.STREAM_HTTP_TIMEOUT_MS)
                .execute()) {
            String body = response.body();
            return body;
        }
    }

    static String buildSubmitUrl(AiModelConfigVo modelConfig) {
        return ProviderEndpointUtils.buildSubmitUrl(modelConfig.getBaseUrl(), modelConfig.getApiSuffix());
    }

    private void validateAuth(AiModelConfigVo modelConfig) {
        if (Objects.isNull(modelConfig) || StrUtil.isBlank(modelConfig.getApiKey())) {
            throw new IllegalStateException(VolcengineTtsConstants.ERR_APP_ID_EMPTY);
        }
        if (StrUtil.isBlank(modelConfig.getBaseUrl())) {
            throw new IllegalStateException(VolcengineTtsConstants.ERR_APP_ID_EMPTY);
        }
    }

    private void validateRequest(MediaAudioGenerateRequest request) {
        if (Objects.isNull(request) || StrUtil.isBlank(request.getTtsText())) {
            throw new IllegalArgumentException(VolcengineTtsConstants.ERR_TEXT_EMPTY);
        }
        if (StrUtil.isBlank(request.getVoiceCode())) {
            throw new IllegalArgumentException(VolcengineTtsConstants.ERR_VOICE_EMPTY);
        }
    }

    private int clamp(int value, int min, int max) {
        if (value < min) {
            return min;
        }
        return Math.min(value, max);
    }
}
