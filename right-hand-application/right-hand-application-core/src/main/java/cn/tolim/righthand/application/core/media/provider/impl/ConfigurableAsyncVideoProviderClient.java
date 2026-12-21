package cn.tolim.righthand.application.core.media.provider.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.common.error.TaskErrorPresentation;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.constants.ConfigurableAsyncMediaConstants;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.ReferenceAudioInput;
import cn.tolim.righthand.application.core.media.provider.ModelCodeResolver;
import cn.tolim.righthand.application.core.media.provider.ProviderErrorSanitizer;
import cn.tolim.righthand.application.core.media.provider.ProviderResponseHelper;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.provider.ReferenceAudioLimiter;
import cn.tolim.righthand.application.core.media.provider.ReferenceImageLimiter;
import cn.tolim.righthand.application.core.media.provider.ReferencePromptSanitizer;
import cn.tolim.righthand.application.core.media.provider.VideoProviderClient;
import cn.tolim.righthand.application.core.media.util.ModelCapabilityResolver;
import cn.tolim.righthand.communal.constant.HttpConstants;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class ConfigurableAsyncVideoProviderClient implements VideoProviderClient {

    @Override
    public String protocol() {
        return ConfigurableAsyncMediaConstants.PROTOCOL_VIDEO;
    }

    @Override
    public Integer fallbackMaxReferenceImages(AiModelConfigVo modelConfig) {
        return 1;
    }

    @Override
    public Integer fallbackMaxReferenceVideos(AiModelConfigVo modelConfig) {
        return 0;
    }

    @Override
    public void validateRequest(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        requireConfig(modelConfig);
    }

    @Override
    public ProviderSubmitResult submit(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        requireConfig(modelConfig);
        validateFullRequest(modelConfig, request);
        List<String> images = referenceImages(modelConfig, request);
        List<String> videos = referenceVideos(modelConfig, request);
        List<ReferenceAudioInput> audios = referenceAudios(modelConfig, request);
        ReferencePromptSanitizer.sanitizeInPlaceForIndexedMedia(request, images.size(), videos.size(), audios.size());

        Map<String, Object> body = new LinkedHashMap<>();
        String upstreamModel =
                ModelCodeResolver.resolveUpstreamModel(modelConfig, request == null ? null : request.getModelName());
        body.put("model", upstreamModel);
        body.put("prompt", request == null ? "" : StrUtil.nullToEmpty(request.getPrompt()));
        if (request != null && request.getDurationSeconds() != null) {
            body.put("duration", request.getDurationSeconds());
        }
        String ratio = ModelCapabilityResolver.resolveVideoAspectRatio(
                modelConfig, request == null ? null : request.getAspectRatio());
        if (StrUtil.isNotBlank(ratio)) {
            body.put("ratio", ratio);
        }
        String resolution = resolveResolution(modelConfig, request);
        if (StrUtil.isNotBlank(resolution)) {
            body.put("resolution", resolution);
        }
        if (!images.isEmpty()) {
            body.put("referenceImages", images);
        }
        if (!videos.isEmpty()) {
            body.put("referenceVideos", videos);
        }
        List<String> audioUrls = audios.stream()
                .map(ReferenceAudioInput::getSampleUrl)
                .filter(StrUtil::isNotBlank)
                .toList();
        if (!audioUrls.isEmpty()) {
            body.put("referenceAudios", audioUrls);
        }
        appendGenerateAudio(body, modelConfig, request);

        HttpResult response = executePost(
                buildSubmitUrl(modelConfig),
                modelConfig,
                JSONUtil.toJsonStr(
                        cn.tolim.righthand.application.core.model.definition.ModelConfiguredRequestBody.apply(
                                modelConfig, body, request)));
        if (!isSuccess(response.statusCode())) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.configurable_async_video_provider_client.1",
                    modelConfig.getModelCode(),
                    upstreamModel,
                    ProviderErrorSanitizer.fromHttp(response.statusCode(), response.body())));
            return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.httpResponse(
                    response.statusCode(), response.body(), modelConfig.getModelCode());
        }
        JsonNode root = ProviderResponseHelper.readTree(response.body());
        String taskId = ProviderResponseHelper.readText(root, "task_id", "id", "data.task_id", "data.id");
        if (StrUtil.isBlank(taskId)) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.configurable_async_video_provider_client.2",
                    modelConfig.getModelCode(),
                    upstreamModel,
                    StrUtil.length(response.body())));
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.configurable_async_image_provider_client.1"));
        }
        return ProviderSubmitResult.builder()
                .providerTaskId(taskId)
                .rawResponse(response.body())
                .build();
    }

    @Override
    public ProviderTaskResult query(AiModelConfigVo modelConfig, String providerTaskId) {
        requireConfig(modelConfig);
        if (StrUtil.isBlank(providerTaskId)) {
            return queryAnomaly(
                    null,
                    null,
                    Messages.get(
                            "error.application_core.media.provider.impl.configurable_async_image_provider_client.8"));
        }
        HttpResult response;
        try {
            response = executeGet(buildQueryUrl(modelConfig, providerTaskId), modelConfig);
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.configurable_async_video_provider_client.3",
                    providerTaskId,
                    ex.getClass().getSimpleName()));
            return queryAnomaly(
                    null,
                    null,
                    Messages.get(
                            "error.application_core.media.provider.impl.configurable_async_image_provider_client.9"));
        }
        if (!isSuccess(response.statusCode())) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.configurable_async_video_provider_client.4",
                    providerTaskId,
                    response.statusCode(),
                    StrUtil.length(response.body())));
            return queryAnomaly(
                    response.body(),
                    null,
                    Messages.get(
                            "error.application_core.media.provider.impl.configurable_async_image_provider_client.9"));
        }
        JsonNode root = ProviderResponseHelper.readTree(response.body());
        String providerStatus = ProviderResponseHelper.readText(root, "status", "data.status");
        String normalizedStatus = normalizeStatus(providerStatus);
        if (normalizedStatus == null) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.configurable_async_video_provider_client.5",
                    providerTaskId,
                    providerStatus));
            return queryAnomaly(
                    response.body(),
                    providerStatus,
                    Messages.get(
                            "error.application_core.media.provider.impl.configurable_async_image_provider_client.10"));
        }
        if (ConfigurableAsyncMediaConstants.STATUS_PROCESSING.equals(normalizedStatus)) {
            return ProviderTaskResult.builder()
                    .status(normalizedStatus)
                    .progress(readInteger(root, "progress", "data.progress"))
                    .rawResponse(response.body())
                    .querySuccessful(Boolean.TRUE)
                    .providerStatus(providerStatus)
                    .terminalConfirmed(Boolean.FALSE)
                    .build();
        }
        if (ConfigurableAsyncMediaConstants.STATUS_FAILED.equals(normalizedStatus)) {
            String rawError = ProviderResponseHelper.readText(
                    root, "error.message", "message", "detail", "error", "data.error.message", "data.message");
            return ProviderTaskResult.builder()
                    .status(normalizedStatus)
                    .errorMessage(Messages.get(
                            "error.application_core.media.provider.impl.configurable_async_image_provider_client.11"))
                    .rawErrorMessage(
                            ProviderErrorSanitizer.safeMessage(
                                    rawError,
                                    Messages.get(
                                            "error.application_core.media.provider.impl.configurable_async_image_provider_client.11")))
                    .rawResponse(response.body())
                    .querySuccessful(Boolean.TRUE)
                    .providerStatus(providerStatus)
                    .terminalConfirmed(Boolean.TRUE)
                    .build();
        }
        String resultUrl = ProviderResponseHelper.readText(root, "url", "data.url");
        if (StrUtil.isBlank(resultUrl)) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.configurable_async_video_provider_client.6",
                    providerTaskId));
            return queryAnomaly(
                    response.body(),
                    providerStatus,
                    Messages.get(
                            "error.application_core.media.provider.impl.configurable_async_image_provider_client.12"));
        }
        return ProviderTaskResult.builder()
                .status(normalizedStatus)
                .resultUrl(resolveResultUrl(modelConfig, resultUrl))
                .videoDurationSeconds(readPositiveSeconds(root, "seconds", "data.seconds"))
                .progress(readInteger(root, "progress", "data.progress"))
                .rawResponse(response.body())
                .querySuccessful(Boolean.TRUE)
                .providerStatus(providerStatus)
                .terminalConfirmed(Boolean.TRUE)
                .build();
    }

    public static void validateFullRequest(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        int maxPromptLength =
                capabilityInteger(modelConfig, ConfigurableAsyncMediaConstants.CAPABILITY_MAX_PROMPT_CHARACTERS, -1);
        String prompt = request == null ? null : request.getPrompt();
        if (maxPromptLength >= 0 && StrUtil.length(prompt) > maxPromptLength) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.configurable_async_video_provider_client.7",
                    modelConfig == null ? null : modelConfig.getModelCode(),
                    maxPromptLength,
                    StrUtil.length(prompt)));
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_TOO_LONG,
                    Messages.get("error.application_core.common.error.error_normalizer.1"));
        }
    }

    static String buildSubmitUrl(AiModelConfigVo modelConfig) {
        return ProviderEndpointUtils.buildSubmitUrl(modelConfig.getBaseUrl(), modelConfig.getApiSuffix());
    }

    static String buildQueryUrl(AiModelConfigVo modelConfig, String providerTaskId) {
        return ProviderEndpointUtils.buildTaskQueryUrl(
                modelConfig.getBaseUrl(), modelConfig.getTaskQuerySuffix(), providerTaskId);
    }

    private static List<String> referenceImages(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        List<String> result = new ArrayList<>();
        if (request == null) {
            return result;
        }
        addUrl(result, request.getImageUrl());
        addUrls(result, option(request, "referenceImages"));
        addUrls(result, option(request, "images"));
        return ReferenceImageLimiter.limit(result, modelConfig, 1, "可配置异步视频");
    }

    private static List<String> referenceVideos(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        List<String> result = new ArrayList<>();
        if (request == null) {
            return result;
        }
        addUrl(result, stringOption(request, "referenceVideoUrl", "featureVideoUrl"));
        addUrl(result, stringOption(request, "baseVideoUrl", "inputVideoUrl"));
        addUrl(result, stringOption(request, "videoUrl", "video_url"));
        addUrls(result, option(request, "referenceVideos"));
        addUrls(result, option(request, "videos"));
        int max = capabilityInteger(modelConfig, ConfigurableAsyncMediaConstants.CAPABILITY_MAX_REFERENCE_VIDEOS, 0);
        if (max == 0) {
            if (!result.isEmpty()) {
                log.info(Messages.get(
                        "log.application_core.media.provider.impl.configurable_async_video_provider_client.8",
                        modelConfig.getModelCode(),
                        result.size()));
                throw new ServiceException(Messages.get(
                        "error.application_core.media.provider.impl.configurable_async_video_provider_client.1"));
            }
            return result;
        }
        if (max > 0 && result.size() > max) {
            log.info(Messages.get(
                    "log.application_core.media.provider.impl.configurable_async_video_provider_client.9",
                    modelConfig.getModelCode(),
                    max,
                    result.size()));
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.configurable_async_video_provider_client.2"));
        }
        return result;
    }

    private static List<ReferenceAudioInput> referenceAudios(
            AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        ReferenceAudioLimiter.ReferenceAudioCapability capability = ReferenceAudioLimiter.readCapability(modelConfig);
        if (!capability.isUsable()) {
            if (request != null
                    && request.getReferenceAudios() != null
                    && !request.getReferenceAudios().isEmpty()) {
                log.info(Messages.get(
                        "log.application_core.media.provider.impl.configurable_async_video_provider_client.10",
                        modelConfig.getModelCode(),
                        request.getReferenceAudios().size()));
                throw new ServiceException(
                        capability.isIncomplete()
                                ? Messages.get(
                                        "error.application_core.media.provider.impl.configurable_async_video_provider_client.3")
                                : Messages.get("error.application_core.media.service.verified_media_input_service.4"));
            }
            return new ArrayList<>();
        }
        return ReferenceAudioLimiter.limit(
                        request == null ? null : request.getReferenceAudios(), modelConfig, "可配置异步视频")
                .stream()
                .filter(audio -> audio != null && StrUtil.isNotBlank(audio.getSampleUrl()))
                .toList();
    }

    private static String resolveResolution(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        String configured = capabilityText(modelConfig, ConfigurableAsyncMediaConstants.CAPABILITY_UPSTREAM_RESOLUTION);
        if (StrUtil.isNotBlank(configured)) {
            return configured;
        }
        String requested = stringOption(request, "resolution", "size");
        String resolved = ModelCapabilityResolver.resolveSize(modelConfig, requested);
        if (StrUtil.isBlank(resolved)) {
            return null;
        }
        String mapped = capabilityMappedText(
                modelConfig, ConfigurableAsyncMediaConstants.CAPABILITY_UPSTREAM_RESOLUTION_MAP, resolved);
        if (StrUtil.isNotBlank(mapped)) {
            return mapped;
        }
        String normalized = resolved.trim().toLowerCase(Locale.ROOT);
        return "2k".equals(normalized) ? "1440p" : normalized;
    }

    private static String capabilityMappedText(AiModelConfigVo modelConfig, String key, String source) {
        JsonNode capability = ModelCapabilityResolver.parseCapability(modelConfig.getCapabilityJson());
        JsonNode mapping = capability == null ? null : capability.get(key);
        if (mapping == null || mapping.isNull()) {
            return null;
        }
        if (!mapping.isObject()) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.configurable_async_video_provider_client.11",
                    modelConfig.getModelCode(),
                    key));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.4"));
        }
        var fields = mapping.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> entry = fields.next();
            if (!entry.getKey().equalsIgnoreCase(source.trim())) {
                continue;
            }
            String target =
                    entry.getValue().isTextual() ? StrUtil.trim(entry.getValue().asText()) : null;
            if (StrUtil.isBlank(target)) {
                log.error(Messages.get(
                        "log.application_core.media.provider.impl.configurable_async_video_provider_client.12",
                        modelConfig.getModelCode(),
                        key,
                        source));
                throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.4"));
            }
            return target;
        }
        return null;
    }

    private static void appendGenerateAudio(
            Map<String, Object> body, AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        boolean forceGenerateAudio =
                capabilityBoolean(modelConfig, ConfigurableAsyncMediaConstants.CAPABILITY_FORCE_GENERATE_AUDIO);
        boolean supportsAudio =
                capabilityBoolean(modelConfig, ConfigurableAsyncMediaConstants.CAPABILITY_SUPPORTS_AUDIO);
        if (!forceGenerateAudio && !supportsAudio) {
            return;
        }
        String upstreamAudioField = resolveUpstreamAudioField(modelConfig);
        if (ConfigurableAsyncMediaConstants.UPSTREAM_AUDIO_FIELD_NONE.equals(upstreamAudioField)) {
            return;
        }
        if (forceGenerateAudio) {
            body.put(upstreamAudioField, true);
            return;
        }
        Boolean requested = request == null ? null : request.getAudio();
        if (requested == null) {
            requested = booleanOption(request, "generate_audio");
        }
        if (requested != null) {
            body.put(upstreamAudioField, requested);
        }
    }

    private static String resolveUpstreamAudioField(AiModelConfigVo modelConfig) {
        String configured = StrUtil.blankToDefault(
                        capabilityText(modelConfig, ConfigurableAsyncMediaConstants.CAPABILITY_UPSTREAM_AUDIO_FIELD),
                        "generate_audio")
                .trim();
        if ("audio".equals(configured)
                || "generate_audio".equals(configured)
                || ConfigurableAsyncMediaConstants.UPSTREAM_AUDIO_FIELD_NONE.equals(configured)) {
            return configured;
        }
        log.error(Messages.get(
                "log.application_core.media.provider.impl.configurable_async_video_provider_client.13",
                modelConfig == null ? null : modelConfig.getModelCode(),
                configured));
        throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.4"));
    }

    private static Boolean booleanOption(MediaVideoGenerateRequest request, String key) {
        Object value = option(request, key);
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value instanceof Number number) {
            return number.intValue() != 0;
        }
        if (value != null) {
            String text = String.valueOf(value).trim();
            if ("true".equalsIgnoreCase(text) || "1".equals(text)) {
                return Boolean.TRUE;
            }
            if ("false".equalsIgnoreCase(text) || "0".equals(text)) {
                return Boolean.FALSE;
            }
        }
        return null;
    }

    private static Object option(MediaVideoGenerateRequest request, String key) {
        return request == null || request.getOptions() == null
                ? null
                : request.getOptions().get(key);
    }

    private static String stringOption(MediaVideoGenerateRequest request, String... keys) {
        if (request == null || request.getOptions() == null) {
            return null;
        }
        for (String key : keys) {
            Object value = request.getOptions().get(key);
            if (value != null && StrUtil.isNotBlank(String.valueOf(value))) {
                return String.valueOf(value);
            }
        }
        return null;
    }

    private static void addUrls(List<String> target, Object raw) {
        if (!(raw instanceof List<?> values)) {
            return;
        }
        for (Object value : values) {
            addUrl(target, value == null ? null : String.valueOf(value));
        }
    }

    private static void addUrl(List<String> target, String value) {
        String url = StrUtil.trimToNull(value);
        if (url != null && !target.contains(url)) {
            target.add(url);
        }
    }

    private static String normalizeStatus(String raw) {
        if (StrUtil.isBlank(raw)) {
            return null;
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        if (ConfigurableAsyncMediaConstants.PROCESSING_STATES.contains(normalized)) {
            return ConfigurableAsyncMediaConstants.STATUS_PROCESSING;
        }
        if (ConfigurableAsyncMediaConstants.SUCCEEDED_STATES.contains(normalized)) {
            return ConfigurableAsyncMediaConstants.STATUS_SUCCEEDED;
        }
        if (ConfigurableAsyncMediaConstants.FAILED_STATES.contains(normalized)) {
            return ConfigurableAsyncMediaConstants.STATUS_FAILED;
        }
        return null;
    }

    private static ProviderTaskResult queryAnomaly(String raw, String providerStatus, String message) {
        return ProviderTaskResult.builder()
                .status(ConfigurableAsyncMediaConstants.STATUS_PROCESSING)
                .errorMessage(message)
                .rawResponse(raw)
                .querySuccessful(Boolean.FALSE)
                .providerStatus(providerStatus)
                .terminalConfirmed(Boolean.FALSE)
                .build();
    }

    private static Integer readInteger(JsonNode root, String... paths) {
        for (String path : paths) {
            JsonNode node = ProviderResponseHelper.nodeByPath(root, path);
            Integer value = parseInteger(node, false);
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    private static Integer readPositiveSeconds(JsonNode root, String... paths) {
        for (String path : paths) {
            Integer value = parseInteger(ProviderResponseHelper.nodeByPath(root, path), true);
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    private static Integer parseInteger(JsonNode node, boolean positive) {
        if (node == null || node.isNull() || (!node.isNumber() && !node.isTextual())) {
            return null;
        }
        try {
            int value = new BigDecimal(node.asText())
                    .setScale(0, RoundingMode.CEILING)
                    .intValueExact();
            return positive ? (value > 0 ? value : null) : (value >= 0 ? value : null);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String resolveResultUrl(AiModelConfigVo modelConfig, String rawUrl) {
        String value = rawUrl.trim();
        if (value.startsWith("http://") || value.startsWith("https://")) {
            return value;
        }
        return ProviderEndpointUtils.buildSubmitUrl(modelConfig.getBaseUrl(), value);
    }

    private static boolean capabilityBoolean(AiModelConfigVo modelConfig, String key) {
        JsonNode capability = ModelCapabilityResolver.parseCapability(modelConfig.getCapabilityJson());
        return capability != null && capability.path(key).asBoolean(false);
    }

    private static int capabilityInteger(AiModelConfigVo modelConfig, String key, int defaultValue) {
        JsonNode capability = ModelCapabilityResolver.parseCapability(modelConfig.getCapabilityJson());
        return capability == null ? defaultValue : capability.path(key).asInt(defaultValue);
    }

    private static String capabilityText(AiModelConfigVo modelConfig, String key) {
        return ModelCapabilityResolver.readText(
                ModelCapabilityResolver.parseCapability(modelConfig.getCapabilityJson()), key);
    }

    private static HttpResult executePost(String url, AiModelConfigVo modelConfig, String body) {
        try (HttpResponse response = applyAuth(HttpRequest.post(url), modelConfig)
                .header(HttpConstants.HEADER_CONTENT_TYPE, HttpConstants.CONTENT_TYPE_JSON, true)
                .body(body)
                .timeout(ConfigurableAsyncMediaConstants.HTTP_TIMEOUT_MS)
                .execute()) {
            return new HttpResult(response.getStatus(), response.body());
        } catch (Exception ex) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.configurable_async_video_provider_client.14",
                    modelConfig.getModelCode(),
                    ex.getClass().getSimpleName()));
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.configurable_async_image_provider_client.1"));
        }
    }

    private static HttpResult executeGet(String url, AiModelConfigVo modelConfig) {
        try (HttpResponse response = applyAuth(HttpRequest.get(url), modelConfig)
                .header(HttpConstants.HEADER_CONTENT_TYPE, HttpConstants.CONTENT_TYPE_JSON, true)
                .timeout(ConfigurableAsyncMediaConstants.HTTP_TIMEOUT_MS)
                .execute()) {
            return new HttpResult(response.getStatus(), response.body());
        }
    }

    private static HttpRequest applyAuth(HttpRequest request, AiModelConfigVo modelConfig) {
        String header = StrUtil.blankToDefault(modelConfig.getAuthHeader(), HttpConstants.HEADER_AUTHORIZATION);
        String prefix =
                modelConfig.getAuthPrefix() == null ? HttpConstants.AUTH_BEARER_PREFIX : modelConfig.getAuthPrefix();
        return request.header(header, prefix + modelConfig.getApiKey(), true);
    }

    private static void requireConfig(AiModelConfigVo modelConfig) {
        if (modelConfig == null
                || StrUtil.isBlank(modelConfig.getBaseUrl())
                || StrUtil.isBlank(modelConfig.getApiKey())) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.configurable_async_video_provider_client.15",
                    modelConfig == null ? null : modelConfig.getModelCode()));
            throw cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.notSent(Messages.get(
                    "error.application_core.media.provider.impl.configurable_async_image_provider_client.14"));
        }
    }

    private static boolean isSuccess(int status) {
        return status >= 200 && status < 300;
    }

    private record HttpResult(int statusCode, String body) {}
}
