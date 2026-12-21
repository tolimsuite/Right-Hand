package cn.tolim.righthand.application.core.media.provider.impl;

import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.constants.DashscopeConstants;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.ProviderResponseHelper;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.provider.ReferenceImageLimiter;
import cn.tolim.righthand.application.core.media.provider.ReferencePromptSanitizer;
import cn.tolim.righthand.application.core.media.provider.VideoProviderClient;
import cn.tolim.righthand.communal.constant.HttpConstants;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

@Component
public class DashscopeVideoProviderClient implements VideoProviderClient {

    private static final List<VideoDialect> DIALECTS = initDialects();

    @Override
    public String protocol() {
        return DashscopeConstants.PROTOCOL_VIDEO;
    }

    @Override
    public Integer fallbackMaxReferenceImages(AiModelConfigVo modelConfig) {
        String modelCode = cn.tolim.righthand.application.core.media.provider.ModelCodeResolver.resolveUpstreamModel(
                modelConfig, null);
        return StringUtils.defaultString(modelCode).toLowerCase().startsWith(DashscopeConstants.MODEL_HAPPYHORSE_PREFIX)
                ? DashscopeConstants.HAPPYHORSE_MAX_REFERENCE_IMAGES
                : null;
    }

    @Override
    public boolean supportsProviderCode(String providerCode) {
        return providerCode != null
                && (DashscopeConstants.PROVIDER_CODE.equalsIgnoreCase(providerCode.trim())
                        || DashscopeConstants.PROVIDER_CODE_WAN3.equalsIgnoreCase(providerCode.trim()));
    }

    @Override
    public ProviderSubmitResult submit(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        String effectiveModel = resolveEffectiveModel(modelConfig, request);
        if (!Wan3VideoRequestBuilder.supportsModelName(effectiveModel)) {
            ReferencePromptSanitizer.sanitizeInPlace(request, ReferenceImageLimiter.resolveMax(modelConfig, 0), 0);
        }
        VideoDialect dialect = resolveDialect(effectiveModel);
        String submitUrl = buildApiUrl(modelConfig.getBaseUrl(), modelConfig.getApiSuffix());
        Map<String, Object> body = dialect.buildSubmitBody(effectiveModel, request, modelConfig);
        Map<String, Object> configured =
                cn.tolim.righthand.application.core.model.definition.ModelConfiguredRequestBody.apply(
                        modelConfig, body, request);
        String raw = doPost(submitUrl, modelConfig.getApiKey(), JSONUtil.toJsonStr(configured));
        JsonNode root = ProviderResponseHelper.readTree(raw);
        String taskId = ProviderResponseHelper.readText(root, "output.task_id", "task_id", "data.task_id");
        String directUrl =
                ProviderResponseHelper.readText(root, "output.video_url", "video_url", "data.video_url", "data.url");
        if (StringUtils.isBlank(directUrl)) {
            directUrl = ProviderResponseHelper.findFirstUrl(root);
        }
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
        if (root == null) {
            return queryAnomaly(
                    raw,
                    Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.12"),
                    null);
        }
        String taskStatus = ProviderResponseHelper.readText(
                root, "output.task_status", "task_status", "data.task_status", "status");
        String normalizedStatus = normalizeStatus(taskStatus);
        if (!isAuthoritativeStatus(taskStatus)) {
            return queryAnomaly(
                    raw,
                    StringUtils.isBlank(taskStatus)
                            ? Messages.get("error.application_core.media.provider.impl.vidu_video_provider_client.14")
                            : Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.16")
                                    + taskStatus,
                    taskStatus);
        }
        String videoUrl = ProviderResponseHelper.readText(
                root,
                "output.video_url",
                "video_url",
                "data.video_url",
                "output.result.video_url",
                "output.result_url",
                "data.url");
        if (StringUtils.isBlank(videoUrl)) {
            videoUrl = ProviderResponseHelper.findFirstUrl(root);
        }
        String error = ProviderResponseHelper.readText(
                root, "output.message", "output.error_message", "message", "error.message", "error");
        Integer videoDuration = ProviderResponseHelper.readInt(
                root, "usage.output_video_duration", "usage.video_duration", "usage.duration");
        Integer inputVideoDuration =
                ProviderResponseHelper.readInt(root, "usage.input_video_duration", "usage.input_duration");
        if (DashscopeConstants.TASK_STATUS_SUCCEEDED.equals(normalizedStatus) && StringUtils.isBlank(videoUrl)) {
            return queryAnomaly(
                    raw,
                    Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.13"),
                    taskStatus);
        }
        return ProviderTaskResult.builder()
                .status(normalizedStatus)
                .resultUrl(videoUrl)
                .errorMessage(error)
                .rawResponse(raw)
                .videoDurationSeconds(videoDuration)
                .inputVideoSeconds(inputVideoDuration)
                .querySuccessful(Boolean.TRUE)
                .providerStatus(taskStatus)
                .terminalConfirmed(isTerminalStatus(taskStatus))
                .build();
    }

    private String normalizeStatus(String status) {
        if (StringUtils.isBlank(status)) {
            return DashscopeConstants.TASK_STATUS_PROCESSING;
        }
        String upper = status.trim().toUpperCase();
        if ("SUCCEEDED".equals(upper)) {
            return DashscopeConstants.TASK_STATUS_SUCCEEDED;
        }
        if ("FAILED".equals(upper) || "CANCELED".equals(upper)) {
            return DashscopeConstants.TASK_STATUS_FAILED;
        }
        return DashscopeConstants.TASK_STATUS_PROCESSING;
    }

    private boolean isAuthoritativeStatus(String status) {
        if (StringUtils.isBlank(status)) {
            return false;
        }
        String upper = status.trim().toUpperCase();
        return "PENDING".equals(upper)
                || "RUNNING".equals(upper)
                || "SUCCEEDED".equals(upper)
                || "FAILED".equals(upper)
                || "CANCELED".equals(upper);
    }

    private boolean isTerminalStatus(String status) {
        String upper = StringUtils.defaultString(status).trim().toUpperCase();
        return "SUCCEEDED".equals(upper) || "FAILED".equals(upper) || "CANCELED".equals(upper);
    }

    private ProviderTaskResult queryAnomaly(String raw, String message, String providerStatus) {
        return ProviderTaskResult.builder()
                .status(DashscopeConstants.TASK_STATUS_PROCESSING)
                .errorMessage(message)
                .rawResponse(raw)
                .querySuccessful(Boolean.FALSE)
                .providerStatus(providerStatus)
                .terminalConfirmed(Boolean.FALSE)
                .build();
    }

    static String buildApiUrl(String baseUrl, String apiSuffix) {
        return ProviderEndpointUtils.buildSubmitUrl(baseUrl, apiSuffix);
    }

    static String buildTaskUrl(String baseUrl, String taskQuerySuffix, String providerTaskId) {
        return ProviderEndpointUtils.buildTaskQueryUrl(baseUrl, taskQuerySuffix, providerTaskId);
    }

    private String doPost(String url, String apiKey, String json) {
        try (HttpResponse response = HttpRequest.post(url)
                .header(HttpConstants.HEADER_AUTHORIZATION, HttpConstants.AUTH_BEARER_PREFIX + apiKey)
                .header(HttpConstants.HEADER_CONTENT_TYPE, HttpConstants.CONTENT_TYPE_JSON)
                .header(DashscopeConstants.HEADER_ASYNC, DashscopeConstants.HEADER_ASYNC_ENABLE)
                .body(json)
                .timeout(HttpConstants.DEFAULT_TIMEOUT_MS)
                .execute()) {
            return response.body();
        }
    }

    private String doGet(String url, String apiKey) {
        try (HttpResponse response = HttpRequest.get(url)
                .header(HttpConstants.HEADER_AUTHORIZATION, HttpConstants.AUTH_BEARER_PREFIX + apiKey)
                .header(HttpConstants.HEADER_CONTENT_TYPE, HttpConstants.CONTENT_TYPE_JSON)
                .timeout(HttpConstants.DEFAULT_TIMEOUT_MS)
                .execute()) {
            return response.body();
        }
    }

    private String resolveEffectiveModel(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        String resolved = cn.tolim.righthand.application.core.media.provider.ModelCodeResolver.resolveUpstreamModel(
                modelConfig, request == null ? null : request.getModelName());
        if (StringUtils.isNotBlank(resolved)) {
            return resolved;
        }
        return "";
    }

    private VideoDialect resolveDialect(String modelName) {
        String normalized = StringUtils.defaultString(modelName).toLowerCase();
        for (VideoDialect dialect : DIALECTS) {
            if (dialect.supports(normalized)) {
                return dialect;
            }
        }
        return GeneralVideoSynthesisDialect.INSTANCE;
    }

    private static List<VideoDialect> initDialects() {
        List<VideoDialect> dialects = new ArrayList<>();
        dialects.add(LegacyImage2VideoDialect.INSTANCE);
        dialects.add(HappyHorseVideoDialect.INSTANCE);
        dialects.add(PixverseVideoDialect.INSTANCE);
        dialects.add(KlingVideoDialect.INSTANCE);
        dialects.add(WanVideoDialect.INSTANCE);
        dialects.add(GeneralVideoSynthesisDialect.INSTANCE);
        return Collections.unmodifiableList(dialects);
    }

    private interface VideoDialect {

        boolean supports(String normalizedModelName);

        Map<String, Object> buildSubmitBody(
                String modelName, MediaVideoGenerateRequest request, AiModelConfigVo modelConfig);
    }

    private abstract static class AbstractVideoDialect implements VideoDialect {

        protected Map<String, Object> buildBaseBody(String modelName, MediaVideoGenerateRequest request) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put(DashscopeConstants.JSON_MODEL, modelName);
            Map<String, Object> input = new LinkedHashMap<>();
            if (StringUtils.isNotBlank(request.getPrompt())) {
                input.put(DashscopeConstants.JSON_PROMPT, request.getPrompt());
            }
            Map<String, Object> parameters = new LinkedHashMap<>();
            mergeOptions(body, input, parameters, request);
            body.put(DashscopeConstants.JSON_INPUT, input);
            if (!parameters.isEmpty()) {
                body.put(DashscopeConstants.JSON_PARAMETERS, parameters);
            }
            return body;
        }

        @SuppressWarnings("unchecked")
        protected Map<String, Object> getOrCreateInput(Map<String, Object> body) {
            if (!(body.get(DashscopeConstants.JSON_INPUT) instanceof Map<?, ?>)) {
                Map<String, Object> input = new LinkedHashMap<>();
                body.put(DashscopeConstants.JSON_INPUT, input);
                return input;
            }
            return (Map<String, Object>) body.get(DashscopeConstants.JSON_INPUT);
        }

        @SuppressWarnings("unchecked")
        protected Map<String, Object> getOrCreateParameters(Map<String, Object> body) {
            if (!(body.get(DashscopeConstants.JSON_PARAMETERS) instanceof Map<?, ?>)) {
                Map<String, Object> parameters = new LinkedHashMap<>();
                body.put(DashscopeConstants.JSON_PARAMETERS, parameters);
                return parameters;
            }
            return (Map<String, Object>) body.get(DashscopeConstants.JSON_PARAMETERS);
        }

        private static final java.util.Set<String> ALLOWED_TOP_LEVEL_OPTIONS =
                java.util.Set.of("resources", "extra_params", "seed");

        protected void mergeOptions(
                Map<String, Object> body,
                Map<String, Object> input,
                Map<String, Object> parameters,
                MediaVideoGenerateRequest request) {
            Map<String, Object> options = request.getOptions();
            if (options == null || options.isEmpty()) {
                return;
            }
            for (Map.Entry<String, Object> entry : options.entrySet()) {
                String key = entry.getKey();
                Object value = entry.getValue();
                if (DashscopeConstants.OPTIONS_KEY_INPUT.equals(key) && value instanceof Map<?, ?> inputRaw) {
                    input.putAll(toStringObjectMap(inputRaw));
                    continue;
                }
                if (DashscopeConstants.OPTIONS_KEY_PARAMETERS.equals(key) && value instanceof Map<?, ?> paramsRaw) {
                    parameters.putAll(toStringObjectMap(paramsRaw));
                    continue;
                }
                if (ALLOWED_TOP_LEVEL_OPTIONS.contains(key)) {
                    body.put(key, value);
                }
            }
        }

        protected Map<String, Object> toStringObjectMap(Map<?, ?> raw) {
            Map<String, Object> result = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : raw.entrySet()) {
                result.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            return result;
        }
    }

    private static final class HappyHorseVideoDialect extends AbstractVideoDialect {

        private static final HappyHorseVideoDialect INSTANCE = new HappyHorseVideoDialect();

        private static final Pattern IMAGE_REF_PATTERN = Pattern.compile("图片(\\d+)");

        @Override
        public boolean supports(String normalizedModelName) {
            return normalizedModelName.startsWith(DashscopeConstants.MODEL_HAPPYHORSE_PREFIX);
        }

        @Override
        public Map<String, Object> buildSubmitBody(
                String modelName, MediaVideoGenerateRequest request, AiModelConfigVo modelConfig) {
            Map<String, Object> body = buildBaseBody(modelName, request);
            Map<String, Object> input = getOrCreateInput(body);

            input.remove(DashscopeConstants.JSON_MEDIA);
            List<String> refs = extractReferenceImages(request);
            refs = ReferenceImageLimiter.limit(
                    refs, modelConfig, DashscopeConstants.HAPPYHORSE_MAX_REFERENCE_IMAGES, "HappyHorse");
            int limit = refs.size();

            String sysPrompt =
                    ReferencePromptSanitizer.sanitize(StringUtils.defaultString(request.getPrompt()), limit, 0);
            if (StringUtils.isNotBlank(sysPrompt)) {
                input.put(
                        DashscopeConstants.JSON_PROMPT,
                        IMAGE_REF_PATTERN.matcher(sysPrompt).replaceAll("[Image $1]"));
            } else {
                input.remove(DashscopeConstants.JSON_PROMPT);
            }
            if (limit > 0) {
                List<Map<String, Object>> media = new ArrayList<>();
                for (int i = 0; i < limit; i++) {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put(DashscopeConstants.JSON_TYPE, DashscopeConstants.MEDIA_ITEM_TYPE_REFERENCE_IMAGE);
                    item.put(DashscopeConstants.JSON_URL, refs.get(i));
                    media.add(item);
                }
                input.put(DashscopeConstants.JSON_MEDIA, media);
            }

            Map<String, Object> parameters = getOrCreateParameters(body);
            parameters.put(DashscopeConstants.JSON_RESOLUTION, resolveResolution(request));
            parameters.put(DashscopeConstants.JSON_RATIO, resolveRatio(request));
            parameters.put(DashscopeConstants.JSON_DURATION, resolveDuration(request));
            if (!parameters.containsKey(DashscopeConstants.JSON_WATERMARK)) {
                parameters.put(DashscopeConstants.JSON_WATERMARK, false);
            }
            return body;
        }

        @SuppressWarnings("unchecked")
        private List<String> extractReferenceImages(MediaVideoGenerateRequest request) {
            List<String> urls = new ArrayList<>();
            if (request == null || request.getOptions() == null) {
                return urls;
            }
            Object value = request.getOptions().get("referenceImages");
            if (value instanceof List<?> list) {
                for (Object item : list) {
                    if (item instanceof String url && StringUtils.isNotBlank(url)) {
                        urls.add(url);
                    }
                }
            }
            return urls;
        }

        private String resolveResolution(MediaVideoGenerateRequest request) {
            if (request != null && request.getOptions() != null) {
                Object res = request.getOptions().get(DashscopeConstants.JSON_RESOLUTION);
                if (res != null
                        && DashscopeConstants.RESOLUTION_1080P.equalsIgnoreCase(
                                String.valueOf(res).trim())) {
                    return DashscopeConstants.RESOLUTION_1080P;
                }
            }
            return DashscopeConstants.DEFAULT_VIDEO_RESOLUTION;
        }

        private String resolveRatio(MediaVideoGenerateRequest request) {
            String ratio = request == null ? null : request.getAspectRatio();
            if (StringUtils.isNotBlank(ratio) && DashscopeConstants.HAPPYHORSE_RATIOS.contains(ratio.trim())) {
                return ratio.trim();
            }
            return DashscopeConstants.HAPPYHORSE_DEFAULT_RATIO;
        }

        private int resolveDuration(MediaVideoGenerateRequest request) {
            Integer d = request == null ? null : request.getDurationSeconds();
            if (d == null) {
                return DashscopeConstants.HAPPYHORSE_DEFAULT_DURATION;
            }
            if (d < DashscopeConstants.HAPPYHORSE_DURATION_MIN) {
                return DashscopeConstants.HAPPYHORSE_DURATION_MIN;
            }
            if (d > DashscopeConstants.HAPPYHORSE_DURATION_MAX) {
                return DashscopeConstants.HAPPYHORSE_DURATION_MAX;
            }
            return d;
        }
    }

    private static final class LegacyImage2VideoDialect extends AbstractVideoDialect {

        private static final LegacyImage2VideoDialect INSTANCE = new LegacyImage2VideoDialect();

        @Override
        public boolean supports(String normalizedModelName) {
            return normalizedModelName.contains(DashscopeConstants.MODEL_KF2V_KEYWORD);
        }

        @Override
        public Map<String, Object> buildSubmitBody(
                String modelName, MediaVideoGenerateRequest request, AiModelConfigVo modelConfig) {
            Map<String, Object> body = buildBaseBody(modelName, request);
            Map<String, Object> input = getOrCreateInput(body);
            if (!input.containsKey(DashscopeConstants.JSON_FIRST_FRAME_URL)
                    && StringUtils.isNotBlank(request.getImageUrl())) {
                input.put(DashscopeConstants.JSON_FIRST_FRAME_URL, request.getImageUrl());
            }
            if (!input.containsKey(DashscopeConstants.JSON_LAST_FRAME_URL)) {
                String endImageUrl = readEndImageUrl(request);
                if (StringUtils.isNotBlank(endImageUrl)) {
                    input.put(DashscopeConstants.JSON_LAST_FRAME_URL, endImageUrl);
                }
            }
            Map<String, Object> parameters = getOrCreateParameters(body);
            parameters.put(DashscopeConstants.JSON_DURATION, DashscopeConstants.KF2V_FIXED_DURATION_SECONDS);
            if (!parameters.containsKey(DashscopeConstants.JSON_RESOLUTION)) {
                Object resolution = request.getOptions() == null
                        ? null
                        : request.getOptions().get("resolution");
                if (resolution != null && StringUtils.isNotBlank(String.valueOf(resolution))) {
                    parameters.put(
                            DashscopeConstants.JSON_RESOLUTION,
                            String.valueOf(resolution).trim().toUpperCase());
                }
            }
            return body;
        }

        private String readEndImageUrl(MediaVideoGenerateRequest request) {
            Map<String, Object> options = request.getOptions();
            if (options == null) {
                return null;
            }
            Object camel = options.get("endImageUrl");
            if (camel != null && StringUtils.isNotBlank(String.valueOf(camel))) {
                return String.valueOf(camel).trim();
            }
            Object snake = options.get("end_image_url");
            if (snake != null && StringUtils.isNotBlank(String.valueOf(snake))) {
                return String.valueOf(snake).trim();
            }
            return null;
        }
    }

    private static final class PixverseVideoDialect extends AbstractVideoDialect {

        private static final PixverseVideoDialect INSTANCE = new PixverseVideoDialect();

        @Override
        public boolean supports(String normalizedModelName) {
            return normalizedModelName.startsWith(DashscopeConstants.MODEL_PIXVERSE_PREFIX);
        }

        @Override
        public Map<String, Object> buildSubmitBody(
                String modelName, MediaVideoGenerateRequest request, AiModelConfigVo modelConfig) {
            Map<String, Object> body = buildBaseBody(modelName, request);
            Map<String, Object> input = getOrCreateInput(body);
            if (!input.containsKey(DashscopeConstants.JSON_MEDIA) && StringUtils.isNotBlank(request.getImageUrl())) {
                List<Map<String, Object>> media = new ArrayList<>();
                Map<String, Object> mediaItem = new LinkedHashMap<>();
                mediaItem.put(DashscopeConstants.JSON_TYPE, DashscopeConstants.MEDIA_ITEM_TYPE_IMAGE_URL);
                mediaItem.put(DashscopeConstants.JSON_URL, request.getImageUrl());
                media.add(mediaItem);
                input.put(DashscopeConstants.JSON_MEDIA, media);
            }
            input.remove(DashscopeConstants.JSON_IMG_URL);
            Map<String, Object> parameters = getOrCreateParameters(body);
            if (request.getDurationSeconds() != null && !parameters.containsKey(DashscopeConstants.JSON_DURATION)) {
                parameters.put(DashscopeConstants.JSON_DURATION, request.getDurationSeconds());
            }
            return body;
        }
    }

    private static final class KlingVideoDialect extends AbstractVideoDialect {

        private static final KlingVideoDialect INSTANCE = new KlingVideoDialect();

        @Override
        public boolean supports(String normalizedModelName) {
            return normalizedModelName.startsWith(DashscopeConstants.MODEL_KLING_PREFIX);
        }

        @Override
        public Map<String, Object> buildSubmitBody(
                String modelName, MediaVideoGenerateRequest request, AiModelConfigVo modelConfig) {
            Map<String, Object> body = buildBaseBody(modelName, request);
            Map<String, Object> input = getOrCreateInput(body);
            if (!input.containsKey(DashscopeConstants.JSON_MEDIA) && StringUtils.isNotBlank(request.getImageUrl())) {
                List<Map<String, Object>> media = new ArrayList<>();
                Map<String, Object> mediaItem = new LinkedHashMap<>();
                mediaItem.put(DashscopeConstants.JSON_TYPE, DashscopeConstants.MEDIA_ITEM_TYPE_IMAGE_URL);
                mediaItem.put(DashscopeConstants.JSON_URL, request.getImageUrl());
                media.add(mediaItem);
                input.put(DashscopeConstants.JSON_MEDIA, media);
            }
            input.remove(DashscopeConstants.JSON_IMG_URL);
            Map<String, Object> parameters = getOrCreateParameters(body);
            if (request.getDurationSeconds() != null && !parameters.containsKey(DashscopeConstants.JSON_DURATION)) {
                parameters.put(DashscopeConstants.JSON_DURATION, request.getDurationSeconds());
            }
            return body;
        }
    }

    private static final class WanVideoDialect extends AbstractVideoDialect {

        private static final WanVideoDialect INSTANCE = new WanVideoDialect();

        @Override
        public boolean supports(String normalizedModelName) {
            return normalizedModelName.startsWith(DashscopeConstants.MODEL_VIDEO_WAN_PREFIX)
                    || normalizedModelName.startsWith(DashscopeConstants.MODEL_VIDEO_WANX_PREFIX);
        }

        @Override
        public Map<String, Object> buildSubmitBody(
                String modelName, MediaVideoGenerateRequest request, AiModelConfigVo modelConfig) {
            if (Wan3VideoRequestBuilder.supportsModelName(modelName)) {
                return Wan3VideoRequestBuilder.buildSubmissionBody(modelName, modelConfig, request);
            }
            Map<String, Object> body = buildBaseBody(modelName, request);
            Map<String, Object> input = getOrCreateInput(body);
            if (!input.containsKey(DashscopeConstants.JSON_IMG_URL) && StringUtils.isNotBlank(request.getImageUrl())) {
                input.put(DashscopeConstants.JSON_IMG_URL, request.getImageUrl());
            }
            Map<String, Object> parameters = getOrCreateParameters(body);
            if (request.getDurationSeconds() != null && !parameters.containsKey(DashscopeConstants.JSON_DURATION)) {
                parameters.put(DashscopeConstants.JSON_DURATION, request.getDurationSeconds());
            }
            if (!parameters.containsKey(DashscopeConstants.JSON_RESOLUTION)) {
                parameters.put(DashscopeConstants.JSON_RESOLUTION, DashscopeConstants.DEFAULT_VIDEO_RESOLUTION);
            }
            return body;
        }
    }

    private static final class GeneralVideoSynthesisDialect extends AbstractVideoDialect {

        private static final GeneralVideoSynthesisDialect INSTANCE = new GeneralVideoSynthesisDialect();

        @Override
        public boolean supports(String normalizedModelName) {
            return true;
        }

        @Override
        public Map<String, Object> buildSubmitBody(
                String modelName, MediaVideoGenerateRequest request, AiModelConfigVo modelConfig) {
            Map<String, Object> body = buildBaseBody(modelName, request);
            Map<String, Object> input = getOrCreateInput(body);
            if (!input.containsKey(DashscopeConstants.JSON_IMG_URL) && StringUtils.isNotBlank(request.getImageUrl())) {
                input.put(DashscopeConstants.JSON_IMG_URL, request.getImageUrl());
            }
            Map<String, Object> parameters = getOrCreateParameters(body);
            if (request.getDurationSeconds() != null && !parameters.containsKey(DashscopeConstants.JSON_DURATION)) {
                parameters.put(DashscopeConstants.JSON_DURATION, request.getDurationSeconds());
            }
            return body;
        }
    }
}
