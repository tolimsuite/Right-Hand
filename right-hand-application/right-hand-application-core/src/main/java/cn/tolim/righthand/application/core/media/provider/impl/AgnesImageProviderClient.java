package cn.tolim.righthand.application.core.media.provider.impl;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.constants.AgnesConstants;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.ImageProviderClient;
import cn.tolim.righthand.application.core.media.provider.ModelCodeResolver;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.provider.ReferenceImageLimiter;
import cn.tolim.righthand.application.core.media.provider.ReferencePromptSanitizer;
import cn.tolim.righthand.application.core.media.provider.SubmitTimeoutResolver;
import cn.tolim.righthand.application.core.media.reference.ImageReferenceRenderContext;
import cn.tolim.righthand.application.core.media.reference.ImageReferenceRenderPlan;
import cn.tolim.righthand.application.core.media.reference.ImageReferenceRenderPlanner;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardImageReferenceResolver.ResolvedImageReference;
import cn.tolim.righthand.communal.constant.HttpConstants;
import cn.tolim.righthand.communal.oss.entity.UploadResult;
import cn.tolim.righthand.communal.oss.factory.OssFactory;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class AgnesImageProviderClient implements ImageProviderClient {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final java.net.http.HttpClient HTTP_CLIENT = java.net.http.HttpClient.newBuilder()
            .version(java.net.http.HttpClient.Version.HTTP_1_1)
            .connectTimeout(java.time.Duration.ofSeconds(30))
            .build();

    @Override
    public boolean usesSynchronousExecution(AiModelConfigVo modelConfig) {
        return true;
    }

    private static final String OPTION_REFERENCE_MANIFEST = "referenceManifest";

    @Autowired
    private ImageReferenceRenderPlanner imageReferenceRenderPlanner;

    private static final int IMAGE_TIMEOUT_MS = 300_000;

    private static final int MAX_REFERENCE_IMAGES = 10;

    @Override
    public InputDelivery inputDelivery(AiModelConfigVo config, MediaImageGenerateRequest request) {
        return cn.tolim.righthand.application.core.media.provider.ReferenceImageBase64Support.isBase64Enabled(config)
                ? InputDelivery.INLINE
                : InputDelivery.URL;
    }

    @Override
    public String protocol() {
        return AgnesConstants.PROTOCOL_IMAGE;
    }

    @Override
    public Integer fallbackMaxReferenceImages(AiModelConfigVo modelConfig) {
        return MAX_REFERENCE_IMAGES;
    }

    @Override
    public boolean supportsProviderCode(String providerCode) {
        return providerCode != null && AgnesConstants.PROVIDER_CODE.equalsIgnoreCase(providerCode.trim());
    }

    @Override
    public ProviderSubmitResult submit(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
        boolean hasManifest = hasReferenceManifest(request);
        if (!hasManifest) {
            ReferencePromptSanitizer.sanitizeInPlace(
                    request, ReferenceImageLimiter.resolveMax(modelConfig, MAX_REFERENCE_IMAGES));
        }
        String apiKey = modelConfig != null ? modelConfig.getApiKey() : null;
        if (StringUtils.isBlank(apiKey)) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.agnes_image_provider_client.1",
                    modelConfig == null ? null : modelConfig.getModelCode()));
            throw cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.notSent(
                    Messages.get("error.application_core.media.provider.impl.agnes_image_provider_client.1"));
        }

        String model = resolveEffectiveModel(modelConfig, request);
        validateSizeAndRatio(model, request);
        String url = buildApiUrl(modelConfig.getBaseUrl(), modelConfig.getApiSuffix());

        Map<String, Object> body = buildRequestBody(model, request, modelConfig);
        String json;
        try {
            json = MAPPER.writeValueAsString(
                    cn.tolim.righthand.application.core.model.definition.ModelConfiguredRequestBody.apply(
                            modelConfig, body, request));
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.media.provider.impl.agnes_image_provider_client.2", model), e);
            return ProviderSubmitResult.builder()
                    .rawResponse(
                            Messages.get("error.application_core.media.provider.impl.agnes_image_provider_client.2"))
                    .build();
        }
        Object extraForLog = body.get(AgnesConstants.JSON_EXTRA_BODY);
        List<?> imgsForLog =
                (extraForLog instanceof Map<?, ?> em && em.get(AgnesConstants.JSON_IMAGE) instanceof List<?> el)
                        ? el
                        : null;
        Object finalPromptForLog = body.get(AgnesConstants.JSON_PROMPT);
        log.info(Messages.get(
                "log.application_core.media.provider.impl.agnes_image_provider_client.3",
                url,
                model,
                imgsForLog != null,
                imgsForLog != null ? imgsForLog.size() : 0,
                finalPromptForLog == null ? 0 : finalPromptForLog.toString().length()));

        String respBody;
        try {
            int timeoutMs = SubmitTimeoutResolver.resolveMs(modelConfig, IMAGE_TIMEOUT_MS);
            HttpReply response =
                    doPost(url, apiKey, modelConfig.getAuthHeader(), modelConfig.getAuthPrefix(), json, timeoutMs);
            if (response.status() >= 300)
                return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.httpResponse(
                        response.status(), response.body(), model);
            respBody = response.body();
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.media.provider.impl.agnes_image_provider_client.4",
                            model,
                            e.getMessage()),
                    e);
            return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.unknownResponse(
                    e.getMessage());
        }

        try {
            return parseImageResponse(respBody, model);
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.media.provider.impl.agnes_image_provider_client.5", model), e);
            return ProviderSubmitResult.builder()
                    .rawResponse(StringUtils.abbreviate(respBody, AgnesConstants.LOG_RESPONSE_SNIPPET_MAX))
                    .build();
        }
    }

    @Override
    public ProviderTaskResult query(AiModelConfigVo modelConfig, String providerTaskId) {
        return ProviderTaskResult.builder()
                .status("PROCESSING")
                .errorMessage(Messages.get("error.application_core.media.provider.impl.agnes_image_provider_client.3"))
                .querySuccessful(Boolean.FALSE)
                .terminalConfirmed(Boolean.FALSE)
                .build();
    }

    private Map<String, Object> buildRequestBody(
            String model, MediaImageGenerateRequest request, AiModelConfigVo modelConfig) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put(AgnesConstants.JSON_MODEL, model);
        applySizeAndRatio(body, request);

        String finalPrompt;
        List<String> images;
        List<ResolvedImageReference> manifest = readReferenceManifest(request);
        if (manifest != null) {
            ImageReferenceRenderContext ctx = new ImageReferenceRenderContext(
                    request == null ? null : request.getPrompt(), manifest, modelConfig, MAX_REFERENCE_IMAGES);
            ImageReferenceRenderPlan plan = imageReferenceRenderPlanner.plan(ctx);
            finalPrompt = plan.getFinalPrompt();
            images = plan.getReferenceImageUrls();
        } else {
            images = resolveReferenceImages(request, modelConfig);
            finalPrompt =
                    ReferencePromptSanitizer.sanitize(request == null ? "" : request.getPrompt(), images.size(), 0);
        }
        var inputScope = cn.tolim.righthand.application.core.media.provider.ImageInputExecutionScope.current();
        if (inputScope != null)
            images = images.stream().map(inputScope::deliveredLocator).toList();
        body.put(AgnesConstants.JSON_PROMPT, finalPrompt);

        if (!images.isEmpty()) {
            List<String> effectiveImages = images;
            if (inputDelivery(modelConfig, request) == InputDelivery.INLINE) {
                effectiveImages =
                        cn.tolim.righthand.application.core.media.provider.ReferenceImageBase64Support.toDataUris(
                                images);
                log.info(Messages.get(
                        "log.application_core.media.provider.impl.agnes_image_provider_client.6",
                        model,
                        effectiveImages.size()));
            }
            Map<String, Object> extraBody = new LinkedHashMap<>();
            extraBody.put(AgnesConstants.JSON_IMAGE, effectiveImages);
            extraBody.put(AgnesConstants.JSON_RESPONSE_FORMAT, AgnesConstants.RESPONSE_FORMAT_URL);
            body.put(AgnesConstants.JSON_EXTRA_BODY, extraBody);
        } else {
            Map<String, Object> extraBody = new LinkedHashMap<>();
            extraBody.put(AgnesConstants.JSON_RESPONSE_FORMAT, AgnesConstants.RESPONSE_FORMAT_URL);
            body.put(AgnesConstants.JSON_EXTRA_BODY, extraBody);
        }
        return body;
    }

    private boolean hasReferenceManifest(MediaImageGenerateRequest request) {
        if (request == null || request.getOptions() == null) {
            return false;
        }
        Object raw = request.getOptions().get(OPTION_REFERENCE_MANIFEST);
        return raw instanceof String && StringUtils.isNotBlank((String) raw);
    }

    private List<ResolvedImageReference> readReferenceManifest(MediaImageGenerateRequest request) {
        if (!hasReferenceManifest(request)) {
            return null;
        }
        String json = (String) request.getOptions().get(OPTION_REFERENCE_MANIFEST);
        try {
            return MAPPER.readValue(json, new TypeReference<List<ResolvedImageReference>>() {});
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.agnes_image_provider_client.7", e.getMessage()));
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private List<String> resolveReferenceImages(MediaImageGenerateRequest request, AiModelConfigVo modelConfig) {
        if (request == null) {
            return Collections.emptyList();
        }
        List<String> result = new ArrayList<>();
        if (StringUtils.isNotBlank(request.getReferenceImageUrl())) {
            result.add(request.getReferenceImageUrl());
        }
        Map<String, Object> options = request.getOptions();
        if (options != null) {
            addUrls(result, options.get("referenceImages"));
            addUrls(result, options.get("images"));
        }
        return ReferenceImageLimiter.limit(result, modelConfig, MAX_REFERENCE_IMAGES, "Agnes");
    }

    @SuppressWarnings("unchecked")
    private void addUrls(List<String> target, Object value) {
        if (value instanceof List) {
            for (Object item : (List<Object>) value) {
                if (item instanceof String && StringUtils.isNotBlank((String) item) && !target.contains(item)) {
                    target.add((String) item);
                }
            }
        }
    }

    private void applySizeAndRatio(Map<String, Object> body, MediaImageGenerateRequest request) {
        Map<String, Object> options = request == null ? null : request.getOptions();
        String optSize = getStringOption(options, "size");
        String reqSize = request == null ? null : request.getSize();
        String ratio = resolveRatio(options);

        String tier = normalizeSizeTier(optSize);
        if (tier == null) {
            tier = normalizeSizeTier(reqSize);
        }
        if (tier != null) {
            body.put(AgnesConstants.JSON_SIZE, tier);
            if (ratio != null) {
                body.put(AgnesConstants.JSON_RATIO, ratio);
            }
            return;
        }

        String normalized = normalizeSize(optSize);
        if (normalized == null) {
            normalized = normalizeSize(reqSize);
        }
        if (normalized != null) {
            body.put(AgnesConstants.JSON_SIZE, normalized);
            return;
        }

        if (ratio != null) {
            body.put(AgnesConstants.JSON_SIZE, AgnesConstants.SIZE_TIER_1K);
            body.put(AgnesConstants.JSON_RATIO, ratio);
            return;
        }

        body.put(AgnesConstants.JSON_SIZE, AgnesConstants.DEFAULT_IMAGE_SIZE);
    }

    private void validateSizeAndRatio(String model, MediaImageGenerateRequest request) {
        String size = resolveRequestedSize(request);
        String ratio = resolveRequestedRatio(request);

        if (Objects.equals(AgnesConstants.IMAGE_MODEL_20_FLASH, model)) {
            validateImage20Parameters(model, size, ratio);
            return;
        }
        if (Objects.equals(AgnesConstants.IMAGE_MODEL_21_FLASH, model)) {
            validateImage21Parameters(model, size, ratio);
        }
    }

    private void validateImage20Parameters(String model, String size, String ratio) {
        if (StringUtils.isNotBlank(ratio)) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.agnes_image_provider_client.8", model, ratio));
            throw new IllegalArgumentException(AgnesConstants.ERROR_RATIO_DISABLED);
        }
        if (StringUtils.isBlank(size)) {
            return;
        }
        String normalizedSize = normalizeSize(size);
        if (!AgnesConstants.IMAGE_20_SIZES.contains(normalizedSize)) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.agnes_image_provider_client.9", model, size));
            throw new IllegalArgumentException(AgnesConstants.ERROR_SIZE_UNSUPPORTED);
        }
    }

    private void validateImage21Parameters(String model, String size, String ratio) {
        String sizeTier = normalizeSizeTier(size);
        String normalizedSize = normalizeSize(size);
        if (StringUtils.isNotBlank(size) && sizeTier == null && normalizedSize == null) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.agnes_image_provider_client.9", model, size));
            throw new IllegalArgumentException(AgnesConstants.ERROR_SIZE_UNSUPPORTED);
        }
        if (StringUtils.isNotBlank(ratio) && !AgnesConstants.SUPPORTED_RATIOS.contains(ratio.trim())) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.agnes_image_provider_client.10", model, ratio));
            throw new IllegalArgumentException(AgnesConstants.ERROR_RATIO_UNSUPPORTED);
        }
        if (normalizedSize != null && StringUtils.isNotBlank(ratio)) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.agnes_image_provider_client.11", model, size, ratio));
            throw new IllegalArgumentException(AgnesConstants.ERROR_SIZE_RATIO_CONFLICT);
        }
    }

    private String resolveRequestedSize(MediaImageGenerateRequest request) {
        Map<String, Object> options = Objects.isNull(request) ? null : request.getOptions();
        String optionSize = getStringOption(options, "size");
        return StringUtils.isNotBlank(optionSize) ? optionSize : Objects.isNull(request) ? null : request.getSize();
    }

    private String resolveRequestedRatio(MediaImageGenerateRequest request) {
        Map<String, Object> options = Objects.isNull(request) ? null : request.getOptions();
        String ratio = getStringOption(options, "aspect_ratio");
        return StringUtils.isNotBlank(ratio) ? ratio : getStringOption(options, "aspectRatio");
    }

    private String normalizeSizeTier(String size) {
        if (StringUtils.isBlank(size)) {
            return null;
        }
        String upper = size.trim().toUpperCase();
        return AgnesConstants.SIZE_TIERS.contains(upper) ? upper : null;
    }

    private String resolveRatio(Map<String, Object> options) {
        String ratio = getStringOption(options, "aspect_ratio");
        if (StringUtils.isBlank(ratio)) {
            ratio = getStringOption(options, "aspectRatio");
        }
        if (StringUtils.isBlank(ratio)) {
            return null;
        }
        String trimmed = ratio.trim();
        return AgnesConstants.SUPPORTED_RATIOS.contains(trimmed) ? trimmed : null;
    }

    private String normalizeSize(String size) {
        if (StringUtils.isBlank(size)) {
            return null;
        }
        String[] dims = size.trim().split("[*xX×]");
        if (dims.length != 2) {
            return null;
        }
        try {
            int w = Integer.parseInt(dims[0].trim());
            int h = Integer.parseInt(dims[1].trim());
            if (w <= 0 || h <= 0) {
                return null;
            }
            return w + "x" + h;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private ProviderSubmitResult parseImageResponse(String respBody, String model) throws Exception {
        if (StringUtils.isBlank(respBody)) {
            log.error(Messages.get("log.application_core.media.provider.impl.agnes_image_provider_client.12", model));
            return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.unknownResponse(
                    AgnesConstants.ERROR_NO_IMAGE);
        }
        JsonNode root = MAPPER.readTree(respBody);

        JsonNode errorNode = root.path("error");
        if (errorNode.isObject() && !errorNode.isNull()) {
            String errMsg = errorNode.path("message").asText("未知错误");
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.agnes_image_provider_client.13", model, errMsg));
            JsonNode outputs = root.path("data");
            if (outputs.isArray() && !outputs.isEmpty())
                return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.unknownResponse(
                        Messages.get("error.application_core.media.provider.impl.agnes_image_provider_client.4"));
            return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.reportedFailure(
                    respBody, model);
        }

        JsonNode data = root.path("data");
        if (!data.isArray() || data.isEmpty()) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.agnes_image_provider_client.14",
                    model,
                    respBody.length()));
            return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.unknownResponse(
                    AgnesConstants.ERROR_NO_IMAGE);
        }

        List<String> ossUrls = new ArrayList<>();
        List<String> directUrls = new ArrayList<>();
        for (JsonNode item : data) {
            String b64 = item.path("b64_json").asText(null);
            if (StringUtils.isNotBlank(b64)) {
                String ossUrl = uploadBase64ToOss(b64);
                if (StringUtils.isNotBlank(ossUrl)) {
                    ossUrls.add(ossUrl);
                }
                continue;
            }
            String directUrl = item.path("url").asText(null);
            if (StringUtils.isNotBlank(directUrl)) {
                directUrls.add(directUrl);
            }
        }

        if (!ossUrls.isEmpty()) {
            log.info(Messages.get(
                    "log.application_core.media.provider.impl.agnes_image_provider_client.15", model, ossUrls.size()));
            return ProviderSubmitResult.builder()
                    .ossUrl(ossUrls.get(0))
                    .resultUrls(ossUrls)
                    .resultCount(ossUrls.size())
                    .rawResponse(StringUtils.abbreviate(respBody, AgnesConstants.LOG_RESPONSE_SNIPPET_MAX))
                    .build();
        }
        if (!directUrls.isEmpty()) {
            log.info(Messages.get(
                    "log.application_core.media.provider.impl.agnes_image_provider_client.16",
                    model,
                    directUrls.size()));
            return ProviderSubmitResult.builder()
                    .directUrl(directUrls.get(0))
                    .resultUrls(directUrls)
                    .resultCount(directUrls.size())
                    .rawResponse(StringUtils.abbreviate(respBody, AgnesConstants.LOG_RESPONSE_SNIPPET_MAX))
                    .build();
        }

        log.error(Messages.get(
                "log.application_core.media.provider.impl.agnes_image_provider_client.17", model, respBody.length()));
        return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.unknownResponse(
                AgnesConstants.ERROR_NO_IMAGE);
    }

    private String uploadBase64ToOss(String base64Data) {
        try {
            String pure = base64Data;
            int comma = base64Data.indexOf(',');
            if (base64Data.startsWith("data:") && comma > 0) {
                pure = base64Data.substring(comma + 1);
            }
            byte[] imageBytes = Base64.getDecoder().decode(pure);
            if (imageBytes.length == 0) {
                return null;
            }
            UploadResult uploadResult = OssFactory.instance()
                    .uploadSuffix(imageBytes, AgnesConstants.IMAGE_SUFFIX_PNG, AgnesConstants.IMAGE_CONTENT_TYPE_PNG);
            return uploadResult.getUrl();
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.media.provider.impl.agnes_image_provider_client.18", e.getMessage()),
                    e);
            return null;
        }
    }

    private record HttpReply(int status, String body) {}

    private HttpReply doPost(
            String url, String apiKey, String authHeader, String authPrefix, String json, int timeoutMs)
            throws java.io.IOException, InterruptedException {
        String headerName = StringUtils.isNotBlank(authHeader) ? authHeader : HttpConstants.HEADER_AUTHORIZATION;
        String prefix = authPrefix != null ? authPrefix : HttpConstants.AUTH_BEARER_PREFIX;
        var request = java.net.http.HttpRequest.newBuilder(java.net.URI.create(url))
                .header(headerName, prefix + apiKey)
                .header(HttpConstants.HEADER_CONTENT_TYPE, HttpConstants.CONTENT_TYPE_JSON)
                .POST(java.net.http.HttpRequest.BodyPublishers.ofString(json, java.nio.charset.StandardCharsets.UTF_8))
                .timeout(java.time.Duration.ofMillis(timeoutMs))
                .build();
        var response = cn.tolim.righthand.application.core.media.provider.TextExecutionTransportScope.send(
                HTTP_CLIENT,
                request,
                java.net.http.HttpResponse.BodyHandlers.ofString(java.nio.charset.StandardCharsets.UTF_8));
        return new HttpReply(response.statusCode(), response.body());
    }

    private String resolveEffectiveModel(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
        String resolved =
                ModelCodeResolver.resolveUpstreamModel(modelConfig, request == null ? null : request.getModelName());
        return StringUtils.isNotBlank(resolved) ? resolved : AgnesConstants.DEFAULT_IMAGE_MODEL;
    }

    static String buildApiUrl(String baseUrl, String apiSuffix) {
        return ProviderEndpointUtils.buildSubmitUrl(baseUrl, apiSuffix);
    }

    private String getStringOption(Map<String, Object> options, String key) {
        if (options == null || key == null) {
            return null;
        }
        Object val = options.get(key);
        if (val instanceof String) {
            return (String) val;
        }
        return val != null ? String.valueOf(val) : null;
    }
}
