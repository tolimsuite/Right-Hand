package cn.tolim.righthand.application.core.media.provider.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.billing.util.ResolutionUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.constants.ViduConstants;
import cn.tolim.righthand.application.core.media.constants.VolcengineConstants;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.ImageProviderClient;
import cn.tolim.righthand.application.core.media.provider.ProviderResponseHelper;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.provider.ReferenceImageLimiter;
import cn.tolim.righthand.application.core.media.provider.ReferencePromptSanitizer;
import cn.tolim.righthand.application.core.media.provider.ViduCallbackSupport;
import cn.tolim.righthand.application.core.media.provider.ViduResultUrlResolver;
import cn.tolim.righthand.application.core.media.provider.ViduStatusMapper;
import cn.tolim.righthand.communal.constant.HttpConstants;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class ViduImageProviderClient implements ImageProviderClient {

    private static final int VIDU_IMAGE_REFERENCE_MAX = 7;

    @Override
    public InputDelivery inputDelivery(AiModelConfigVo config, MediaImageGenerateRequest request) {
        return cn.tolim.righthand.application.core.media.provider.ReferenceImageBase64Support.isBase64Enabled(config)
                ? InputDelivery.INLINE
                : InputDelivery.URL;
    }

    @Override
    public String protocol() {
        return ViduConstants.PROTOCOL_IMAGE;
    }

    @Override
    public Integer fallbackMaxReferenceImages(AiModelConfigVo modelConfig) {
        return VIDU_IMAGE_REFERENCE_MAX;
    }

    @Override
    public boolean supportsProviderCode(String providerCode) {
        return providerCode != null && ViduConstants.PROVIDER_CODE.equalsIgnoreCase(providerCode.trim());
    }

    @Override
    public ProviderSubmitResult submit(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
        ReferencePromptSanitizer.sanitizeInPlace(
                request, ReferenceImageLimiter.resolveMax(modelConfig, VIDU_IMAGE_REFERENCE_MAX));
        String submitUrl = buildApiUrl(modelConfig.getBaseUrl(), modelConfig.getApiSuffix());
        Map<String, Object> body = buildSubmitBody(modelConfig, request);
        String bodyJson = JSONUtil.toJsonStr(
                cn.tolim.righthand.application.core.model.definition.ModelConfiguredRequestBody.apply(
                        modelConfig, body, request));
        String raw = doPost(submitUrl, modelConfig.getApiKey(), bodyJson);
        JsonNode root = ProviderResponseHelper.readTree(raw);
        String taskId = ProviderResponseHelper.readText(
                root,
                ViduConstants.JSON_TASK_ID,
                ViduConstants.JSON_PATH_DATA_TASK_ID,
                ViduConstants.JSON_ID,
                ViduConstants.JSON_PATH_DATA_ID);
        String directUrl = ViduResultUrlResolver.resolve(root);
        return ProviderSubmitResult.builder()
                .providerTaskId(taskId)
                .directUrl(directUrl)
                .rawResponse(raw)
                .build();
    }

    @Override
    public ProviderTaskResult query(AiModelConfigVo modelConfig, String providerTaskId) {
        String queryUrl = buildTaskUrl(modelConfig.getBaseUrl(), modelConfig.getTaskQuerySuffix(), providerTaskId);
        String raw = doGet(queryUrl, modelConfig.getApiKey());
        JsonNode root = ProviderResponseHelper.readTree(raw);
        if (Objects.isNull(root)) {
            return queryAnomaly(
                    raw,
                    Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.12"),
                    null);
        }
        String status = ProviderResponseHelper.readText(
                root,
                ViduConstants.JSON_STATE,
                ViduConstants.JSON_STATUS,
                ViduConstants.JSON_PATH_DATA_STATE,
                ViduConstants.JSON_PATH_DATA_STATUS,
                ViduConstants.JSON_TASK_STATUS);
        if (!ViduStatusMapper.isKnownState(status)) {
            return queryAnomaly(
                    raw,
                    StrUtil.isBlank(status)
                            ? Messages.get("error.application_core.media.provider.impl.vidu_video_provider_client.14")
                            : Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.16")
                                    + status,
                    status);
        }
        String normalized = ViduStatusMapper.normalizeStatus(status);
        String url = ViduResultUrlResolver.resolve(root);
        String readyStatus = ViduResultUrlResolver.resolveReadyStatus(normalized, url);
        boolean resultReady = !ViduConstants.TASK_STATUS_SUCCEEDED.equals(normalized) || StrUtil.isNotBlank(url);
        if (!Objects.equals(normalized, readyStatus)) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.vidu_image_provider_client.1", providerTaskId));
        }
        normalized = readyStatus;
        String error = ProviderResponseHelper.readText(
                root,
                ViduConstants.JSON_PATH_ERROR_MESSAGE,
                ViduConstants.JSON_PATH_ERROR_MSG,
                ViduConstants.JSON_ERROR,
                ViduConstants.JSON_MESSAGE,
                ViduConstants.JSON_PATH_DATA_ERROR,
                ViduConstants.JSON_PATH_DATA_MESSAGE);
        return ProviderTaskResult.builder()
                .status(normalized)
                .resultUrl(url)
                .errorMessage(error)
                .rawResponse(raw)
                .querySuccessful(resultReady)
                .providerStatus(status)
                .terminalConfirmed(ViduStatusMapper.isTerminalState(status)
                        && !ViduConstants.TASK_STATUS_PROCESSING.equals(readyStatus))
                .build();
    }

    private ProviderTaskResult queryAnomaly(String raw, String message, String providerStatus) {
        return ProviderTaskResult.builder()
                .status(ViduConstants.TASK_STATUS_PROCESSING)
                .errorMessage(message)
                .rawResponse(raw)
                .querySuccessful(Boolean.FALSE)
                .providerStatus(providerStatus)
                .terminalConfirmed(Boolean.FALSE)
                .build();
    }

    private Map<String, Object> buildSubmitBody(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        String modelName = cn.tolim.righthand.application.core.media.provider.ModelCodeResolver.resolveUpstreamModel(
                modelConfig, request.getModelName());
        if (StrUtil.isBlank(modelName) || ViduConstants.PROTOCOL_IMAGE.equalsIgnoreCase(modelName)) {
            modelName = ViduConstants.DEFAULT_IMAGE_MODEL_CODE;
        }
        if (StrUtil.isNotBlank(modelName)) {
            body.put(ViduConstants.JSON_MODEL, modelName);
        }
        if (StrUtil.isNotBlank(request.getPrompt())) {
            body.put(ViduConstants.JSON_PROMPT, request.getPrompt());
        }
        List<String> images = resolveImages(request, modelConfig);
        if (!images.isEmpty()) {
            if (cn.tolim.righthand.application.core.media.provider.ReferenceImageBase64Support.isBase64Enabled(
                    modelConfig)) {
                images = cn.tolim.righthand.application.core.media.provider.ReferenceImageBase64Support.toDataUris(
                        images);
                log.info(Messages.get(
                        "log.application_core.media.provider.impl.vidu_image_provider_client.2", images.size()));
            }
            body.put(ViduConstants.JSON_IMAGES, images);
        }
        String ratio = resolveAspectRatio(request);
        if (StrUtil.isNotBlank(ratio)) {
            body.put(ViduConstants.JSON_ASPECT_RATIO, ratio);
        }
        String sizeTier = ResolutionUtil.parseTier(request.getSize());
        if (StrUtil.isNotBlank(sizeTier)) {
            body.put(ViduConstants.JSON_RESOLUTION, sizeTier);
        }
        mergeOptions(body, request.getOptions());
        applyCallbackUrl(body, modelConfig);
        return body;
    }

    private void applyCallbackUrl(Map<String, Object> body, AiModelConfigVo modelConfig) {
        String callbackUrl = ViduCallbackSupport.resolveCallbackUrlForSubmission(modelConfig);
        if (StrUtil.isNotBlank(callbackUrl)) {
            body.put(ViduConstants.JSON_CALLBACK_URL, callbackUrl);
        }
    }

    private List<String> resolveImages(MediaImageGenerateRequest request, AiModelConfigVo modelConfig) {
        List<String> images = new ArrayList<>();
        Map<String, Object> options = request.getOptions();
        if (options != null && options.get(ViduConstants.OPTIONS_KEY_IMAGES) instanceof List<?> rawImages) {
            for (Object item : rawImages) {
                if (item != null && StrUtil.isNotBlank(String.valueOf(item))) {
                    images.add(String.valueOf(item));
                }
            }
        }
        if (images.isEmpty()
                && options != null
                && options.get(VolcengineConstants.OPTIONS_REFERENCE_IMAGES) instanceof List<?> rawRefs) {
            for (Object item : rawRefs) {
                if (item != null && StrUtil.isNotBlank(String.valueOf(item))) {
                    images.add(String.valueOf(item));
                }
            }
        }
        if (images.isEmpty() && StrUtil.isNotBlank(request.getReferenceImageUrl())) {
            images.add(request.getReferenceImageUrl());
        }
        return ReferenceImageLimiter.limit(images, modelConfig, VIDU_IMAGE_REFERENCE_MAX, "Vidu");
    }

    private String inferAspectRatioBySize(String size) {
        if (StrUtil.isBlank(size) || !size.contains("*")) {
            return null;
        }
        String[] parts = size.split(ViduConstants.SIZE_DIMENSION_SPLIT_REGEX);
        if (parts.length != 2) {
            return null;
        }
        try {
            int w = Integer.parseInt(parts[0].trim());
            int h = Integer.parseInt(parts[1].trim());
            if (w <= 0 || h <= 0) {
                return null;
            }
            int g = gcd(w, h);
            return (w / g) + ":" + (h / g);
        } catch (Exception ignored) {
            return null;
        }
    }

    private String resolveAspectRatio(MediaImageGenerateRequest request) {
        if (Objects.isNull(request)) {
            return null;
        }
        Map<String, Object> options = request.getOptions();
        if (Objects.nonNull(options)) {
            Object ratio = options.get(ViduConstants.JSON_ASPECT_RATIO);
            if (Objects.isNull(ratio)) {
                ratio = options.get("aspectRatio");
            }
            if (Objects.nonNull(ratio) && StrUtil.isNotBlank(String.valueOf(ratio))) {
                return String.valueOf(ratio).trim();
            }
        }
        return inferAspectRatioBySize(request.getSize());
    }

    private int gcd(int a, int b) {
        while (b != 0) {
            int t = a % b;
            a = b;
            b = t;
        }
        return Math.abs(a);
    }

    private void mergeOptions(Map<String, Object> body, Map<String, Object> options) {
        if (options == null || options.isEmpty()) {
            return;
        }
        for (Map.Entry<String, Object> entry : options.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            if (cn.tolim.righthand.application.core.media.constants.MediaInternalOptionKeys.isInternal(key)) {
                continue;
            }
            if (ViduConstants.JSON_ASPECT_RATIO.equals(key) || "aspectRatio".equals(key)) {
                continue;
            }
            if (ViduConstants.OPTIONS_KEY_IMAGES.equals(key)
                    || VolcengineConstants.OPTIONS_REFERENCE_IMAGES.equals(key)) {
                continue;
            }
            if ("force_single".equals(key) || "n".equals(key) || "expectedImageCount".equals(key)) {
                continue;
            }
            if (ViduConstants.JSON_CALLBACK_URL.equals(key)) {
                continue;
            }
            body.put(key, value);
        }
    }

    static String buildApiUrl(String baseUrl, String apiSuffix) {
        return ProviderEndpointUtils.buildSubmitUrl(baseUrl, apiSuffix);
    }

    static String buildTaskUrl(String baseUrl, String taskQuerySuffix, String providerTaskId) {
        return ProviderEndpointUtils.buildTaskQueryUrl(baseUrl, taskQuerySuffix, providerTaskId);
    }

    private String doPost(String url, String apiKey, String json) {
        try (HttpResponse response = HttpRequest.post(url)
                .header(HttpConstants.HEADER_AUTHORIZATION, ViduConstants.AUTH_TOKEN_PREFIX + apiKey)
                .header(HttpConstants.HEADER_CONTENT_TYPE, HttpConstants.CONTENT_TYPE_JSON)
                .body(json)
                .timeout(ViduConstants.HTTP_TIMEOUT_MS)
                .execute()) {
            return response.body();
        }
    }

    private String doGet(String url, String apiKey) {
        try (HttpResponse response = HttpRequest.get(url)
                .header(HttpConstants.HEADER_AUTHORIZATION, ViduConstants.AUTH_TOKEN_PREFIX + apiKey)
                .header(HttpConstants.HEADER_CONTENT_TYPE, HttpConstants.CONTENT_TYPE_JSON)
                .timeout(ViduConstants.HTTP_TIMEOUT_MS)
                .execute()) {
            return response.body();
        }
    }
}
