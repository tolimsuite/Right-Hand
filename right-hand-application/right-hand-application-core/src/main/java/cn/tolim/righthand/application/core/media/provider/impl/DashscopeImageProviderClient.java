package cn.tolim.righthand.application.core.media.provider.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.constants.DashscopeConstants;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.ImageEditAssetSupport;
import cn.tolim.righthand.application.core.media.provider.ImageProviderClient;
import cn.tolim.righthand.application.core.media.provider.ProviderResponseHelper;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.provider.ReferenceImageLimiter;
import cn.tolim.righthand.application.core.media.provider.ReferencePromptSanitizer;
import cn.tolim.righthand.application.core.media.service.ModelResourceUrlSigner;
import cn.tolim.righthand.communal.constant.HttpConstants;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class DashscopeImageProviderClient implements ImageProviderClient {

    private final ModelResourceUrlSigner resourceUrlSigner;

    DashscopeImageProviderClient() {
        this(null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public DashscopeImageProviderClient(ModelResourceUrlSigner resourceUrlSigner) {
        this.resourceUrlSigner = resourceUrlSigner;
    }

    private static final List<ImageDialect> DIALECTS = initDialects();

    @Override
    public String protocol() {
        return DashscopeConstants.PROTOCOL_IMAGE;
    }

    @Override
    public boolean supportsProviderCode(String providerCode) {
        return providerCode != null && DashscopeConstants.PROVIDER_CODE.equalsIgnoreCase(providerCode.trim());
    }

    @Override
    public ProviderSubmitResult submit(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
        ReferencePromptSanitizer.sanitizeInPlace(request, ReferenceImageLimiter.resolveMax(modelConfig, 0));
        String effectiveModel = resolveEffectiveModel(modelConfig, request);
        ImageDialect dialect = resolveDialect(effectiveModel);
        if (dialect == WanxImageEditAsyncDialect.INSTANCE && ImageEditAssetSupport.isInpainting(request)) {
            if (resourceUrlSigner == null) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.impl.dashscope_image_provider_client.1"));
            }
            String normalizedMask = ImageEditAssetSupport.toWanMaskUrl(request);
            request.setMaskImageUrl(resourceUrlSigner.signImageUrl(normalizedMask));
        }
        String submitUrl = buildSubmitUrl(modelConfig);
        Map<String, Object> body = dialect.buildSubmitBody(effectiveModel, request, modelConfig);
        String raw = doPost(
                submitUrl,
                modelConfig.getApiKey(),
                JSONUtil.toJsonStr(
                        cn.tolim.righthand.application.core.model.definition.ModelConfiguredRequestBody.apply(
                                modelConfig, body, request)),
                dialect.extraHeaders());
        JsonNode root = ProviderResponseHelper.readTree(raw);
        String taskId = ProviderResponseHelper.readText(root, "output.task_id", "task_id", "data.task_id");
        String directUrl = dialect.extractDirectUrl(root);
        if (StrUtil.isBlank(directUrl)) {
            directUrl = ProviderResponseHelper.findFirstUrl(root);
        }
        List<String> resultUrls = readAllImageUrls(root);
        if (resultUrls.isEmpty() && StrUtil.isNotBlank(directUrl)) {
            resultUrls = Collections.singletonList(directUrl);
        }
        return ProviderSubmitResult.builder()
                .providerTaskId(taskId)
                .directUrl(directUrl)
                .resultUrls(resultUrls)
                .resultCount(resultUrls.isEmpty() ? null : resultUrls.size())
                .rawResponse(raw)
                .build();
    }

    private static boolean isQwenImageAsyncModel(String modelName) {
        if (StrUtil.isBlank(modelName)) {
            return false;
        }
        String n = modelName.trim().toLowerCase(Locale.ROOT);
        return DashscopeConstants.MODEL_QWEN_IMAGE.equals(n) || DashscopeConstants.MODEL_QWEN_IMAGE_PLUS.equals(n);
    }

    private static String canonicalizeQwenImageAsyncModel(String modelName) {
        String normalized = StringUtils.defaultString(modelName).trim().toLowerCase(Locale.ROOT);
        if (DashscopeConstants.MODEL_QWEN_IMAGE.equals(normalized)) {
            return DashscopeConstants.MODEL_QWEN_IMAGE;
        }
        if (DashscopeConstants.MODEL_QWEN_IMAGE_PLUS.equals(normalized)) {
            return DashscopeConstants.MODEL_QWEN_IMAGE_PLUS;
        }
        return modelName;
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
        String taskStatus =
                ProviderResponseHelper.readText(root, "output.task_status", "task_status", "data.status", "status");
        String normalized = normalizeStatus(taskStatus);
        if (!isAuthoritativeStatus(taskStatus)) {
            return queryAnomaly(
                    raw,
                    StrUtil.isBlank(taskStatus)
                            ? Messages.get("error.application_core.media.provider.impl.vidu_video_provider_client.14")
                            : Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.16")
                                    + taskStatus,
                    taskStatus);
        }
        String url = ProviderResponseHelper.readText(
                root,
                "output.choices.0.message.content.0.image",
                "output.results.0.url",
                "output.video_url",
                "output.url",
                "data.url");
        if (StrUtil.isBlank(url)) {
            url = ProviderResponseHelper.findFirstUrl(root);
        }
        String error = ProviderResponseHelper.readText(root, "output.message", "message", "error.message", "error");
        List<String> resultUrls = readAllImageUrls(root);
        if (resultUrls.isEmpty() && StrUtil.isNotBlank(url)) {
            resultUrls = Collections.singletonList(url);
        }
        if (DashscopeConstants.TASK_STATUS_SUCCEEDED.equals(normalized) && resultUrls.isEmpty()) {
            return queryAnomaly(
                    raw,
                    Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.13"),
                    taskStatus);
        }
        return ProviderTaskResult.builder()
                .status(normalized)
                .resultUrl(url)
                .resultUrls(resultUrls)
                .resultCount(resultUrls.isEmpty() ? null : resultUrls.size())
                .errorMessage(error)
                .rawResponse(raw)
                .querySuccessful(Boolean.TRUE)
                .providerStatus(taskStatus)
                .terminalConfirmed(isTerminalStatus(taskStatus))
                .build();
    }

    private List<String> readAllImageUrls(JsonNode root) {
        if (root == null) {
            return Collections.emptyList();
        }
        List<String> out = new ArrayList<>();
        JsonNode results = ProviderResponseHelper.nodeByPath(root, "output.results");
        collectUrlsFromArray(results, "url", out);
        JsonNode choices = ProviderResponseHelper.nodeByPath(root, "output.choices");
        if (choices != null && choices.isArray()) {
            for (JsonNode choice : choices) {
                if (choice == null) {
                    continue;
                }
                collectUrlsFromArray(choice.path("message").path("content"), "image", out);
            }
        }
        JsonNode imageUrls = ProviderResponseHelper.nodeByPath(root, "output.data.image_urls");
        if (imageUrls != null && imageUrls.isArray()) {
            for (JsonNode n : imageUrls) {
                if (n != null && n.isTextual()) {
                    String v = n.asText();
                    if (StrUtil.isNotBlank(v)) {
                        out.add(v);
                    }
                }
            }
        }
        return out;
    }

    private void collectUrlsFromArray(JsonNode arr, String field, List<String> out) {
        if (arr == null || !arr.isArray()) {
            return;
        }
        for (JsonNode node : arr) {
            if (node == null) {
                continue;
            }
            JsonNode v = node.get(field);
            if (v != null && v.isTextual()) {
                String s = v.asText();
                if (StrUtil.isNotBlank(s)) {
                    out.add(s);
                }
            }
        }
    }

    private String normalizeStatus(String status) {
        if (StrUtil.isBlank(status)) {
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
        if (StrUtil.isBlank(status)) {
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
        String upper = StrUtil.blankToDefault(status, "").trim().toUpperCase();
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

    static String buildSubmitUrl(AiModelConfigVo modelConfig) {
        return buildApiUrl(modelConfig.getBaseUrl(), modelConfig.getApiSuffix());
    }

    static String buildTaskUrl(String baseUrl, String taskQuerySuffix, String providerTaskId) {
        return ProviderEndpointUtils.buildTaskQueryUrl(baseUrl, taskQuerySuffix, providerTaskId);
    }

    private String doPost(String url, String apiKey, String json, Map<String, String> extraHeaders) {
        HttpRequest post = HttpRequest.post(url)
                .header(HttpConstants.HEADER_AUTHORIZATION, HttpConstants.AUTH_BEARER_PREFIX + apiKey)
                .header(HttpConstants.HEADER_CONTENT_TYPE, HttpConstants.CONTENT_TYPE_JSON)
                .body(json)
                .timeout(HttpConstants.DEFAULT_TIMEOUT_MS);
        if (extraHeaders != null && !extraHeaders.isEmpty()) {
            for (Map.Entry<String, String> entry : extraHeaders.entrySet()) {
                post.header(entry.getKey(), entry.getValue());
            }
        }
        try (HttpResponse response = post.execute()) {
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

    private String resolveEffectiveModel(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
        String resolved = cn.tolim.righthand.application.core.media.provider.ModelCodeResolver.resolveUpstreamModel(
                modelConfig, request == null ? null : request.getModelName());
        if (StrUtil.isNotBlank(resolved)) {
            return resolved;
        }
        return "";
    }

    private ImageDialect resolveDialect(String modelName) {
        String normalized = StringUtils.defaultString(modelName).trim().toLowerCase(Locale.ROOT);
        for (ImageDialect dialect : DIALECTS) {
            if (dialect.supports(normalized)) {
                return dialect;
            }
        }
        return LegacyText2ImageAsyncDialect.INSTANCE;
    }

    private static List<ImageDialect> initDialects() {
        List<ImageDialect> dialects = new ArrayList<>();

        dialects.add(KlingImageGenerationAsyncDialect.INSTANCE);
        dialects.add(Wan26ImageGenerationAsyncDialect.INSTANCE);
        dialects.add(QwenImageAsyncDialect.INSTANCE);
        dialects.add(QwenSyncMultimodalDialect.INSTANCE);
        dialects.add(WanxImageEditAsyncDialect.INSTANCE);
        dialects.add(WanLegacyAsyncDialect.INSTANCE);
        dialects.add(LegacyText2ImageAsyncDialect.INSTANCE);
        return Collections.unmodifiableList(dialects);
    }

    private interface ImageDialect {

        boolean supports(String normalizedModelName);

        Map<String, Object> buildSubmitBody(String modelName, MediaImageGenerateRequest request);

        default Map<String, Object> buildSubmitBody(
                String modelName, MediaImageGenerateRequest request, AiModelConfigVo modelConfig) {
            return buildSubmitBody(modelName, request);
        }

        Map<String, String> extraHeaders();

        String extractDirectUrl(JsonNode root);
    }

    private abstract static class AbstractImageDialect implements ImageDialect {

        protected Map<String, Object> buildParameters(MediaImageGenerateRequest request) {
            Map<String, Object> parameters = new LinkedHashMap<>();
            parameters.put(
                    DashscopeConstants.JSON_SIZE,
                    StringUtils.defaultIfBlank(request.getSize(), DashscopeConstants.DEFAULT_IMAGE_SIZE));
            if (StrUtil.isNotBlank(request.getNegativePrompt())) {
                parameters.put(DashscopeConstants.JSON_NEGATIVE_PROMPT, request.getNegativePrompt());
            }
            Map<String, Object> options = request.getOptions();
            if (options != null
                    && options.get(DashscopeConstants.OPTIONS_KEY_PARAMETERS) instanceof Map<?, ?> optionParamsRaw) {
                Map<String, Object> optionParams = toStringObjectMap(optionParamsRaw);
                optionParams.keySet().removeIf(this::isPlatformBillingOnlyKey);
                parameters.putAll(optionParams);
            }
            return parameters;
        }

        protected void mergeOptions(
                Map<String, Object> body,
                Map<String, Object> input,
                Map<String, Object> parameters,
                MediaImageGenerateRequest request) {
            Map<String, Object> options = request.getOptions();
            if (options == null || options.isEmpty()) {
                return;
            }
            for (Map.Entry<String, Object> entry : options.entrySet()) {
                String key = entry.getKey();
                Object value = entry.getValue();
                if (DashscopeConstants.OPTIONS_KEY_PARAMETERS.equals(key)) {
                    continue;
                }
                if (isPlatformBillingOnlyKey(key)) {
                    continue;
                }
                if (DashscopeConstants.OPTIONS_KEY_INPUT.equals(key) && value instanceof Map<?, ?> inputRaw) {
                    Map<String, Object> inputMap = toStringObjectMap(inputRaw);
                    inputMap.keySet().removeIf(this::isPlatformBillingOnlyKey);
                    input.putAll(inputMap);
                    continue;
                }
                body.put(key, value);
            }
        }

        protected boolean isPlatformBillingOnlyKey(String key) {
            return cn.tolim.righthand.application.core.media.constants.MediaInternalOptionKeys.isInternal(key)
                    || "n".equals(key)
                    || "aspect_ratio".equals(key)
                    || "aspectRatio".equals(key);
        }

        protected Map<String, Object> toStringObjectMap(Map<?, ?> raw) {
            Map<String, Object> result = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : raw.entrySet()) {
                result.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            return result;
        }

        @Override
        public String extractDirectUrl(JsonNode root) {
            String url = ProviderResponseHelper.readText(
                    root, "output.choices.0.message.content.0.image", "output.results.0.url", "output.url", "data.url");
            if (StrUtil.isBlank(url)) {
                url = ProviderResponseHelper.findFirstUrl(root);
            }
            return url;
        }
    }

    private static final class QwenSyncMultimodalDialect extends AbstractImageDialect {

        private static final QwenSyncMultimodalDialect INSTANCE = new QwenSyncMultimodalDialect();

        @Override
        public boolean supports(String normalizedModelName) {
            return normalizedModelName.startsWith(DashscopeConstants.MODEL_QWEN_IMAGE_MAX_PREFIX)
                    || normalizedModelName.startsWith(DashscopeConstants.MODEL_QWEN_IMAGE_2_0_PREFIX)
                    || DashscopeConstants.MODEL_QWEN_IMAGE_2.equals(normalizedModelName)
                    || normalizedModelName.startsWith(DashscopeConstants.MODEL_QWEN_IMAGE_PLUS + "-");
        }

        @Override
        public Map<String, Object> buildSubmitBody(String modelName, MediaImageGenerateRequest request) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put(DashscopeConstants.JSON_MODEL, modelName);
            Map<String, Object> contentItem = new LinkedHashMap<>();
            contentItem.put(DashscopeConstants.JSON_TEXT, request.getPrompt());
            Map<String, Object> message = new LinkedHashMap<>();
            message.put(DashscopeConstants.JSON_ROLE, DashscopeConstants.JSON_ROLE_USER);
            message.put(DashscopeConstants.JSON_CONTENT, Collections.singletonList(contentItem));
            Map<String, Object> input = new LinkedHashMap<>();
            input.put(DashscopeConstants.JSON_MESSAGES, Collections.singletonList(message));
            body.put(DashscopeConstants.JSON_INPUT, input);
            Map<String, Object> parameters = buildParameters(request);
            body.put(DashscopeConstants.JSON_PARAMETERS, parameters);
            mergeOptions(body, input, parameters, request);
            return body;
        }

        @Override
        public Map<String, String> extraHeaders() {
            return Collections.emptyMap();
        }
    }

    private static final class QwenImageAsyncDialect extends AbstractImageDialect {

        private static final QwenImageAsyncDialect INSTANCE = new QwenImageAsyncDialect();

        @Override
        public boolean supports(String normalizedModelName) {
            return isQwenImageAsyncModel(normalizedModelName);
        }

        @Override
        public Map<String, Object> buildSubmitBody(String modelName, MediaImageGenerateRequest request) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put(DashscopeConstants.JSON_MODEL, canonicalizeQwenImageAsyncModel(modelName));
            Map<String, Object> input = new LinkedHashMap<>();
            input.put(DashscopeConstants.JSON_PROMPT, request.getPrompt());
            body.put(DashscopeConstants.JSON_INPUT, input);
            Map<String, Object> parameters = buildParameters(request);
            if (StrUtil.isBlank(request.getSize())) {
                parameters.put(DashscopeConstants.JSON_SIZE, DashscopeConstants.QWEN_IMAGE_DEFAULT_SIZE);
            }
            parameters.putIfAbsent(DashscopeConstants.JSON_N, DashscopeConstants.DEFAULT_N);
            parameters.putIfAbsent(DashscopeConstants.JSON_PROMPT_EXTEND, DashscopeConstants.DEFAULT_PROMPT_EXTEND);
            parameters.putIfAbsent(DashscopeConstants.JSON_WATERMARK, DashscopeConstants.DEFAULT_WATERMARK);
            if (!parameters.containsKey(DashscopeConstants.JSON_NEGATIVE_PROMPT)) {
                parameters.put(DashscopeConstants.JSON_NEGATIVE_PROMPT, DashscopeConstants.DEFAULT_NEGATIVE_PROMPT);
            }
            body.put(DashscopeConstants.JSON_PARAMETERS, parameters);
            mergeOptions(body, input, parameters, request);
            return body;
        }

        @Override
        public Map<String, String> extraHeaders() {
            return Collections.singletonMap(DashscopeConstants.HEADER_ASYNC, DashscopeConstants.HEADER_ASYNC_ENABLE);
        }

        @Override
        public String extractDirectUrl(JsonNode root) {
            return super.extractDirectUrl(root);
        }
    }

    private static final class Wan26ImageGenerationAsyncDialect extends AbstractImageDialect {

        private static final Wan26ImageGenerationAsyncDialect INSTANCE = new Wan26ImageGenerationAsyncDialect();

        @Override
        public boolean supports(String normalizedModelName) {
            return normalizedModelName.startsWith(DashscopeConstants.MODEL_WAN_26_PREFIX)
                    || normalizedModelName.startsWith(DashscopeConstants.MODEL_WAN_27_PREFIX);
        }

        @Override
        public Map<String, Object> buildSubmitBody(String modelName, MediaImageGenerateRequest request) {
            normalizeWanNewSizeAndAspectRatio(modelName, request);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put(DashscopeConstants.JSON_MODEL, modelName);
            List<Map<String, Object>> contentList = new ArrayList<>();
            Map<String, Object> textItem = new LinkedHashMap<>();
            textItem.put(DashscopeConstants.JSON_TEXT, request.getPrompt());
            contentList.add(textItem);
            String singleRef = request.getReferenceImageUrl();
            if (StrUtil.isNotBlank(singleRef)) {
                Map<String, Object> imageItem = new LinkedHashMap<>();
                imageItem.put(DashscopeConstants.JSON_IMAGE, singleRef);
                contentList.add(imageItem);
            }
            Map<String, Object> rawOptions = request.getOptions();
            if (rawOptions != null) {
                Object refImagesValue = rawOptions.get("referenceImages");
                if (refImagesValue instanceof List<?> refList) {
                    for (Object url : refList) {
                        if (url == null) {
                            continue;
                        }
                        String urlStr = String.valueOf(url);
                        if (StrUtil.isBlank(urlStr) || urlStr.equals(singleRef)) {
                            continue;
                        }
                        Map<String, Object> imageItem = new LinkedHashMap<>();
                        imageItem.put(DashscopeConstants.JSON_IMAGE, urlStr);
                        contentList.add(imageItem);
                    }
                }
            }
            Map<String, Object> message = new LinkedHashMap<>();
            message.put(DashscopeConstants.JSON_ROLE, DashscopeConstants.JSON_ROLE_USER);
            message.put(DashscopeConstants.JSON_CONTENT, contentList);
            Map<String, Object> input = new LinkedHashMap<>();
            input.put(DashscopeConstants.JSON_MESSAGES, Collections.singletonList(message));
            body.put(DashscopeConstants.JSON_INPUT, input);
            Map<String, Object> parameters = buildParameters(request);
            mergeOptions(body, input, parameters, request);
            finalizeWanNewParameters(modelName, request, parameters);
            body.put(DashscopeConstants.JSON_PARAMETERS, parameters);
            return body;
        }

        @Override
        public Map<String, String> extraHeaders() {
            return Collections.singletonMap(DashscopeConstants.HEADER_ASYNC, DashscopeConstants.HEADER_ASYNC_ENABLE);
        }

        private void finalizeWanNewParameters(
                String modelName, MediaImageGenerateRequest request, Map<String, Object> parameters) {
            if (parameters == null) {
                return;
            }
            String normalized = StringUtils.defaultString(modelName).toLowerCase();
            boolean isWan27 = normalized.startsWith(DashscopeConstants.MODEL_WAN_27_PREFIX);
            boolean isWan26Image = normalized.startsWith(DashscopeConstants.MODEL_WAN_26_IMAGE_PREFIX);
            parameters.putIfAbsent(DashscopeConstants.JSON_WATERMARK, DashscopeConstants.DEFAULT_WATERMARK);
            parameters.put(DashscopeConstants.JSON_N, resolveOutputCount(request));
            if (isWan27) {
                boolean sequentialOn =
                        Boolean.parseBoolean(String.valueOf(parameters.get(DashscopeConstants.JSON_ENABLE_SEQUENTIAL)));
                if (sequentialOn) {
                    parameters.remove(DashscopeConstants.JSON_THINKING_MODE);
                } else {
                    parameters.put(DashscopeConstants.JSON_ENABLE_SEQUENTIAL, Boolean.FALSE);
                    parameters.put(DashscopeConstants.JSON_THINKING_MODE, Boolean.FALSE);
                }
                parameters.remove(DashscopeConstants.JSON_NEGATIVE_PROMPT);
                parameters.remove(DashscopeConstants.JSON_PROMPT_EXTEND);
            }
            if (isWan26Image) {
                parameters.putIfAbsent(DashscopeConstants.JSON_ENABLE_INTERLEAVE, Boolean.FALSE);
            }
        }

        private int resolveOutputCount(MediaImageGenerateRequest request) {
            Integer expected = request == null ? null : request.getExpectedImageCount();
            if (expected == null || expected < 1) {
                return DashscopeConstants.DEFAULT_N;
            }
            if (expected > DashscopeConstants.WAN_NEW_MAX_OUTPUT_N) {
                log.info(Messages.get(
                        "log.application_core.media.provider.impl.dashscope_image_provider_client.1",
                        DashscopeConstants.WAN_NEW_MAX_OUTPUT_N,
                        expected));
                throw new ServiceException(Messages.get(
                        "error.application_core.media.provider.impl.configurable_async_image_provider_client.7"));
            }
            return expected;
        }

        private static final String WAN_NEW_DEFAULT_RATIO = "1:1";

        private static final Map<String, String> WAN_NEW_RATIO_TO_2K_SIZE;
        private static final Map<String, String> WAN_NEW_RATIO_TO_1K_SIZE;
        private static final Map<String, String> WAN_NEW_RATIO_TO_4K_SIZE;

        static {
            Map<String, String> m2k = new HashMap<>();
            m2k.put("1:1", "2048*2048");
            m2k.put("16:9", "2720*1536");
            m2k.put("9:16", "1536*2720");
            m2k.put("4:3", "2352*1760");
            m2k.put("3:4", "1760*2352");
            m2k.put("3:2", "2496*1664");
            m2k.put("2:3", "1664*2496");
            m2k.put("7:9", "1792*2304");
            m2k.put("9:7", "2304*1792");
            m2k.put("21:9", "2016*864");
            m2k.put("9:21", "864*2016");
            m2k.put("2:1", "2880*1440");
            m2k.put("1:2", "1440*2880");
            m2k.put("4:5", "1792*2240");
            m2k.put("5:4", "2240*1792");
            WAN_NEW_RATIO_TO_2K_SIZE = Collections.unmodifiableMap(m2k);

            Map<String, String> m1k = new HashMap<>();
            m1k.put("1:1", "1024*1024");
            m1k.put("16:9", "1360*768");
            m1k.put("9:16", "768*1360");
            m1k.put("4:3", "1184*880");
            m1k.put("3:4", "880*1184");
            m1k.put("3:2", "1248*832");
            m1k.put("2:3", "832*1248");
            m1k.put("7:9", "896*1152");
            m1k.put("9:7", "1152*896");
            m1k.put("21:9", "1568*672");
            m1k.put("9:21", "672*1568");
            m1k.put("2:1", "1440*720");
            m1k.put("1:2", "720*1440");
            m1k.put("4:5", "896*1120");
            m1k.put("5:4", "1120*896");
            WAN_NEW_RATIO_TO_1K_SIZE = Collections.unmodifiableMap(m1k);

            Map<String, String> m4k = new HashMap<>();
            m4k.put("1:1", "4096*4096");
            m4k.put("16:9", "5248*2944");
            m4k.put("9:16", "2944*5248");
            m4k.put("4:3", "4608*3456");
            m4k.put("3:4", "3456*4608");
            m4k.put("3:2", "4992*3328");
            m4k.put("2:3", "3328*4992");
            m4k.put("7:9", "3584*4608");
            m4k.put("9:7", "4608*3584");
            m4k.put("21:9", "6272*2688");
            m4k.put("9:21", "2688*6272");
            WAN_NEW_RATIO_TO_4K_SIZE = Collections.unmodifiableMap(m4k);
        }

        private void normalizeWanNewSizeAndAspectRatio(String modelName, MediaImageGenerateRequest request) {
            if (request == null) {
                return;
            }
            Map<String, Object> options = request.getOptions();
            Object ratioObj = options == null ? null : options.get("aspect_ratio");
            if (ratioObj == null && options != null) {
                ratioObj = options.get("aspectRatio");
            }
            String ratio = ratioObj == null ? null : String.valueOf(ratioObj).trim();
            String size = StringUtils.defaultString(request.getSize()).trim();
            String normalizedModel = StringUtils.defaultString(modelName).toLowerCase(Locale.ROOT);
            boolean isWan27Pro = normalizedModel.startsWith("wan2.7-image-pro");
            boolean hasReferenceImages = hasReferenceImages(request);
            boolean sequential = options != null
                    && Boolean.parseBoolean(String.valueOf(options.get(DashscopeConstants.JSON_ENABLE_SEQUENTIAL)));
            if (isWan27Pro && "4K".equalsIgnoreCase(size) && (hasReferenceImages || sequential)) {
                log.info(Messages.get(
                        "log.application_core.media.provider.impl.dashscope_image_provider_client.2",
                        modelName,
                        hasReferenceImages,
                        sequential));
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.impl.dashscope_image_provider_client.2"));
            }
            if (!StrUtil.isBlank(size) && size.contains("*")) {
                if (StrUtil.isNotBlank(ratio)) {
                    log.info(Messages.get(
                            "log.application_core.media.provider.impl.dashscope_image_provider_client.3",
                            size,
                            ratio,
                            request.getModelName()));
                }
            } else if (StrUtil.isBlank(size)
                    || "1K".equalsIgnoreCase(size)
                    || "2K".equalsIgnoreCase(size)
                    || "4K".equalsIgnoreCase(size)) {
                if (StrUtil.isBlank(ratio)) {
                    request.setSize(StrUtil.isBlank(size) ? "2K" : size.toUpperCase(Locale.ROOT));
                    removeAspectRatioOptions(options);
                    return;
                }
                Map<String, String> table = "1K".equalsIgnoreCase(size)
                        ? WAN_NEW_RATIO_TO_1K_SIZE
                        : ("4K".equalsIgnoreCase(size) ? WAN_NEW_RATIO_TO_4K_SIZE : WAN_NEW_RATIO_TO_2K_SIZE);
                String explicit = table.get(ratio);
                if (explicit == null) {
                    log.warn(Messages.get(
                            "log.application_core.media.provider.impl.dashscope_image_provider_client.4",
                            ratio,
                            size,
                            request.getModelName()));
                    explicit = table.get(WAN_NEW_DEFAULT_RATIO);
                }
                request.setSize(explicit);
                log.info(Messages.get(
                        "log.application_core.media.provider.impl.dashscope_image_provider_client.5",
                        ratio,
                        StrUtil.isBlank(size)
                                ? Messages.get(
                                        "error.application_core.media.provider.impl.dashscope_image_provider_client.6")
                                : size,
                        explicit,
                        request.getModelName()));
            } else {
                log.warn(Messages.get(
                        "log.application_core.media.provider.impl.dashscope_image_provider_client.6",
                        size,
                        ratio,
                        request.getModelName()));
            }
            removeAspectRatioOptions(options);
        }

        private boolean hasReferenceImages(MediaImageGenerateRequest request) {
            if (StrUtil.isNotBlank(request.getReferenceImageUrl())) {
                return true;
            }
            Map<String, Object> options = request.getOptions();
            if (options == null) {
                return false;
            }
            for (String key : List.of("referenceImages", "images")) {
                Object value = options.get(key);
                if (value instanceof List<?> list && !list.isEmpty()) {
                    return true;
                }
            }
            return false;
        }

        private void removeAspectRatioOptions(Map<String, Object> options) {
            if (options == null) {
                return;
            }
            options.remove("aspect_ratio");
            options.remove("aspectRatio");
        }
    }

    private static final class KlingImageGenerationAsyncDialect extends AbstractImageDialect {

        private static final KlingImageGenerationAsyncDialect INSTANCE = new KlingImageGenerationAsyncDialect();

        @Override
        public boolean supports(String normalizedModelName) {
            return normalizedModelName.startsWith(DashscopeConstants.MODEL_KLING_PREFIX);
        }

        @Override
        public Map<String, Object> buildSubmitBody(String modelName, MediaImageGenerateRequest request) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put(DashscopeConstants.JSON_MODEL, modelName);
            Map<String, Object> contentItem = new LinkedHashMap<>();
            contentItem.put(DashscopeConstants.JSON_TEXT, request.getPrompt());
            Map<String, Object> message = new LinkedHashMap<>();
            message.put(DashscopeConstants.JSON_ROLE, DashscopeConstants.JSON_ROLE_USER);
            message.put(DashscopeConstants.JSON_CONTENT, Collections.singletonList(contentItem));
            Map<String, Object> input = new LinkedHashMap<>();
            input.put(DashscopeConstants.JSON_MESSAGES, Collections.singletonList(message));
            body.put(DashscopeConstants.JSON_INPUT, input);
            Map<String, Object> parameters = buildParameters(request);
            body.put(DashscopeConstants.JSON_PARAMETERS, parameters);
            mergeOptions(body, input, parameters, request);
            return body;
        }

        @Override
        public Map<String, String> extraHeaders() {
            return Collections.singletonMap(DashscopeConstants.HEADER_ASYNC, DashscopeConstants.HEADER_ASYNC_ENABLE);
        }
    }

    private static final class WanxImageEditAsyncDialect extends AbstractImageDialect {

        private static final WanxImageEditAsyncDialect INSTANCE = new WanxImageEditAsyncDialect();

        private static final String DEFAULT_FUNCTION = "description_edit";
        private static final Map<String, String> CAPABILITY_FUNCTIONS = Map.ofEntries(
                Map.entry("image_edit", "description_edit"),
                Map.entry("image_inpainting", "description_edit_with_mask"),
                Map.entry("image_outpainting", "expand"),
                Map.entry("image_upscale", "super_resolution"),
                Map.entry("image_stylization", "stylization_all"),
                Map.entry("image_local_stylization", "stylization_local"),
                Map.entry("image_text_removal", "remove_watermark"),
                Map.entry("image_colorization", "colorization"),
                Map.entry("image_doodle", "doodle"),
                Map.entry("image_cartoon_reference", "control_cartoon_feature"));

        @Override
        public boolean supports(String normalizedModelName) {
            return DashscopeConstants.MODEL_WANX_IMAGE_EDIT.equals(normalizedModelName);
        }

        @Override
        public Map<String, Object> buildSubmitBody(String modelName, MediaImageGenerateRequest request) {
            return buildSubmitBody(modelName, request, null);
        }

        @Override
        public Map<String, Object> buildSubmitBody(
                String modelName, MediaImageGenerateRequest request, AiModelConfigVo modelConfig) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put(DashscopeConstants.JSON_MODEL, modelName);

            Map<String, Object> input = new LinkedHashMap<>();
            Map<String, Object> options = request.getOptions();

            String function = resolveWanFunction(modelConfig, request);
            input.put("function", function);
            input.put(DashscopeConstants.JSON_PROMPT, request.getPrompt());

            String baseImageUrl = request.getReferenceImageUrl();
            if (StrUtil.isBlank(baseImageUrl) && options != null) {
                Object refImagesVal = options.get("referenceImages");
                if (refImagesVal instanceof List<?> refList && !refList.isEmpty()) {
                    Object first = refList.get(0);
                    if (first != null && StrUtil.isNotBlank(String.valueOf(first))) {
                        baseImageUrl = String.valueOf(first);
                    }
                }
            }
            if (StrUtil.isNotBlank(baseImageUrl)) {
                input.put("base_image_url", baseImageUrl);
            }

            if ("description_edit_with_mask".equals(function)) {
                if (StrUtil.isBlank(request.getMaskImageUrl())) {
                    throw new ServiceException(Messages.get(
                            "error.application_core.media.provider.impl.dashscope_image_provider_client.3"));
                }
                input.put("mask_image_url", request.getMaskImageUrl());
            }

            body.put(DashscopeConstants.JSON_INPUT, input);

            Map<String, Object> parameters = new LinkedHashMap<>();
            int outputCount = request.getExpectedImageCount() == null ? 1 : request.getExpectedImageCount();
            parameters.put(DashscopeConstants.JSON_N, outputCount);
            if (options != null) {
                Object optParamsObj = options.get(DashscopeConstants.OPTIONS_KEY_PARAMETERS);
                if (optParamsObj instanceof Map<?, ?> optParamsRaw) {
                    Map<String, Object> optParams = toStringObjectMap(optParamsRaw);
                    for (String allowed :
                            new String[] {"seed", "watermark", "strength", "upscale_factor", "is_sketch"}) {
                        Object v = optParams.get(allowed);
                        if (v != null) {
                            parameters.put(allowed, v);
                        }
                    }
                }
            }
            if ("expand".equals(function)) {
                addExpandParameters(parameters, request);
            }
            body.put(DashscopeConstants.JSON_PARAMETERS, parameters);

            return body;
        }

        private String resolveWanFunction(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
            if (modelConfig != null && StrUtil.isNotBlank(modelConfig.getCapabilityJson())) {
                try {
                    Object configured =
                            JSONUtil.parseObj(modelConfig.getCapabilityJson()).get("wanxFunction");
                    if (configured != null && StrUtil.isNotBlank(String.valueOf(configured))) {
                        String value = String.valueOf(configured).trim();
                        if (CAPABILITY_FUNCTIONS.containsValue(value)) return value;
                        log.warn(Messages.get(
                                "log.application_core.media.provider.impl.dashscope_image_provider_client.7",
                                modelConfig.getModelCode(),
                                value));
                        throw new ServiceException(Messages.get(
                                "error.application_core.media.provider.impl.dashscope_image_provider_client.4"));
                    }
                } catch (ServiceException ex) {
                    throw ex;
                } catch (Exception ex) {
                    log.warn(Messages.get(
                            "log.application_core.media.provider.impl.dashscope_image_provider_client.8",
                            modelConfig.getModelCode()));
                    throw new ServiceException(Messages.get(
                            "error.application_core.media.provider.impl.dashscope_image_provider_client.4"));
                }
            }
            String capabilityCode = request == null ? null : request.getCapabilityCode();
            return CAPABILITY_FUNCTIONS.getOrDefault(capabilityCode, DEFAULT_FUNCTION);
        }

        private void addExpandParameters(Map<String, Object> parameters, MediaImageGenerateRequest request) {
            ImageEditAssetSupport.Dimensions dimensions = ImageEditAssetSupport.verifiedDimensions(request, "原图");
            ImageEditAssetSupport.validateExpand(request, dimensions);
            int sourceWidth = dimensions.width();
            int sourceHeight = dimensions.height();
            parameters.put("left_scale", scale(request.getSourceX(), sourceWidth));
            parameters.put(
                    "right_scale", scale(request.getTargetWidth() - request.getSourceX() - sourceWidth, sourceWidth));
            parameters.put("top_scale", scale(request.getSourceY(), sourceHeight));
            parameters.put(
                    "bottom_scale",
                    scale(request.getTargetHeight() - request.getSourceY() - sourceHeight, sourceHeight));
        }

        private java.math.BigDecimal scale(int pixels, int sourcePixels) {
            if (sourcePixels <= 0 || pixels < 0)
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.image_edit_asset_support.12"));
            if (pixels > sourcePixels)
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.impl.dashscope_image_provider_client.5"));
            return java.math.BigDecimal.ONE.add(java.math.BigDecimal.valueOf(pixels)
                    .divide(java.math.BigDecimal.valueOf(sourcePixels), 4, java.math.RoundingMode.HALF_UP)
                    .stripTrailingZeros());
        }

        @Override
        public Map<String, String> extraHeaders() {
            return Collections.singletonMap(DashscopeConstants.HEADER_ASYNC, DashscopeConstants.HEADER_ASYNC_ENABLE);
        }
    }

    private static final class WanLegacyAsyncDialect extends AbstractImageDialect {

        private static final WanLegacyAsyncDialect INSTANCE = new WanLegacyAsyncDialect();

        @Override
        public boolean supports(String normalizedModelName) {
            return (normalizedModelName.startsWith(DashscopeConstants.MODEL_WAN_2_DOT_PREFIX)
                            || normalizedModelName.startsWith(DashscopeConstants.MODEL_WANX_2_PREFIX))
                    && !normalizedModelName.startsWith(DashscopeConstants.MODEL_WAN_26_PREFIX)
                    && !normalizedModelName.startsWith(DashscopeConstants.MODEL_WAN_27_PREFIX);
        }

        @Override
        public Map<String, Object> buildSubmitBody(String modelName, MediaImageGenerateRequest request) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put(DashscopeConstants.JSON_MODEL, modelName);
            Map<String, Object> input = new LinkedHashMap<>();
            input.put(DashscopeConstants.JSON_PROMPT, request.getPrompt());
            if (StrUtil.isNotBlank(request.getNegativePrompt())) {
                input.put(DashscopeConstants.JSON_NEGATIVE_PROMPT, request.getNegativePrompt());
            }
            body.put(DashscopeConstants.JSON_INPUT, input);
            Map<String, Object> parameters = buildParameters(request);
            body.put(DashscopeConstants.JSON_PARAMETERS, parameters);
            mergeOptions(body, input, parameters, request);
            return body;
        }

        @Override
        public Map<String, String> extraHeaders() {
            return Collections.singletonMap(DashscopeConstants.HEADER_ASYNC, DashscopeConstants.HEADER_ASYNC_ENABLE);
        }
    }

    private static final class LegacyText2ImageAsyncDialect extends AbstractImageDialect {

        private static final LegacyText2ImageAsyncDialect INSTANCE = new LegacyText2ImageAsyncDialect();

        @Override
        public boolean supports(String normalizedModelName) {
            return true;
        }

        @Override
        public Map<String, Object> buildSubmitBody(String modelName, MediaImageGenerateRequest request) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put(DashscopeConstants.JSON_MODEL, modelName);
            Map<String, Object> input = new LinkedHashMap<>();
            input.put(DashscopeConstants.JSON_PROMPT, request.getPrompt());
            if (StrUtil.isNotBlank(request.getNegativePrompt())) {
                input.put(DashscopeConstants.JSON_NEGATIVE_PROMPT, request.getNegativePrompt());
            }
            body.put(DashscopeConstants.JSON_INPUT, input);
            Map<String, Object> parameters = buildParameters(request);
            body.put(DashscopeConstants.JSON_PARAMETERS, parameters);
            mergeOptions(body, input, parameters, request);
            return body;
        }

        @Override
        public Map<String, String> extraHeaders() {
            return Collections.singletonMap(DashscopeConstants.HEADER_ASYNC, DashscopeConstants.HEADER_ASYNC_ENABLE);
        }
    }
}
