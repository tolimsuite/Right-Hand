package cn.tolim.righthand.application.core.media.provider.impl;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.constants.GeminiConstants;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.ImageProviderClient;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.provider.ReferencePromptSanitizer;
import cn.tolim.righthand.application.core.media.provider.SubmitTimeoutResolver;
import cn.tolim.righthand.communal.constant.HttpConstants;
import cn.tolim.righthand.communal.oss.entity.UploadResult;
import cn.tolim.righthand.communal.oss.factory.OssFactory;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class GeminiImageProviderClient implements ImageProviderClient {
    @Override
    public InputDelivery inputDelivery(AiModelConfigVo config, MediaImageGenerateRequest request) {
        return InputDelivery.INLINE;
    }

    @Override
    public boolean usesSynchronousExecution(AiModelConfigVo modelConfig) {
        return true;
    }

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final long MAX_REFERENCE_IMAGE_BYTES = 20L * 1024L * 1024L;
    private static final HttpClient SHARED_HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofMinutes(GeminiConstants.IMAGE_HTTP_TIMEOUT_MINUTES))
            .build();
    private static final String DIRECT_IMAGE_OUTPUT_INSTRUCTION =
            "\n\n请直接生成最终图片，不要输出提示词文本、解释、说明、标题或任何纯文本回复。" + "直接返回图片结果。";

    @Override
    public String protocol() {
        return GeminiConstants.PROTOCOL_IMAGE;
    }

    @Override
    public Integer fallbackMaxReferenceImages(AiModelConfigVo modelConfig) {
        return GEMINI_IMAGE_REFERENCE_MAX;
    }

    @Override
    public boolean supportsProviderCode(String providerCode) {
        return providerCode != null && GeminiConstants.PROVIDER_CODE.equalsIgnoreCase(providerCode.trim());
    }

    @Override
    public ProviderSubmitResult submit(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
        ReferencePromptSanitizer.sanitizeInPlace(
                request,
                cn.tolim.righthand.application.core.media.provider.ReferenceImageLimiter.resolveMax(
                        modelConfig, GEMINI_IMAGE_REFERENCE_MAX));
        String apiKey = modelConfig != null ? modelConfig.getApiKey() : null;
        if (StringUtils.isBlank(apiKey)) {
            log.error(Messages.get("log.application_core.media.provider.impl.gemini_image_provider_client.1"));
            return ProviderSubmitResult.builder()
                    .rawResponse(GeminiConstants.ERROR_API_KEY_EMPTY)
                    .build();
        }

        String model = resolveEffectiveModel(modelConfig, request);
        String url = buildGenerateContentUrl(modelConfig.getBaseUrl(), modelConfig.getApiSuffix(), model);

        Map<String, Object> body;
        try {
            body = buildRequestBody(modelConfig, request);
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.media.provider.impl.gemini_image_provider_client.2",
                            model,
                            e.getMessage()),
                    e);
            return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures
                    .localPreparationFailure(e);
        }

        String json;
        try {
            json = MAPPER.writeValueAsString(
                    cn.tolim.righthand.application.core.model.definition.ModelConfiguredRequestBody.apply(
                            modelConfig, body, request));
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.media.provider.impl.gemini_image_provider_client.3"), e);
            return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures
                    .localPreparationFailure(e);
        }

        log.info(Messages.get(
                "log.application_core.media.provider.impl.gemini_image_provider_client.4", url, model, json.length()));

        String respBody;
        try {
            int timeoutMs = SubmitTimeoutResolver.resolveMs(
                    modelConfig, GeminiConstants.IMAGE_HTTP_TIMEOUT_MINUTES * 60 * 1000);
            HttpResponse<String> response = doPost(url, apiKey, json, timeoutMs);
            if (response.statusCode() < 200 || response.statusCode() >= 300)
                return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.httpResponse(
                        response.statusCode(), response.body(), model);
            respBody = response.body() == null ? "" : response.body();
        } catch (Exception e) {
            log.error(
                    Messages.get("log.application_core.media.provider.impl.gemini_image_provider_client.5", model), e);
            return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.unknownResponse(
                    e.getMessage());
        }

        try {
            return parseImageResponse(respBody, model);
        } catch (Exception e) {
            String sanitized = sanitizeResponseForLog(respBody);
            log.error(
                    Messages.get(
                            "log.application_core.media.provider.impl.gemini_image_provider_client.6",
                            model,
                            sanitized),
                    e);
            return ProviderSubmitResult.builder().rawResponse(sanitized).build();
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

    private static final int GEMINI_IMAGE_REFERENCE_MAX = 9;

    private Map<String, Object> buildRequestBody(AiModelConfigVo modelConfig, MediaImageGenerateRequest request)
            throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();

        List<Map<String, Object>> parts = new ArrayList<>();
        String prompt = normalizePromptForImageOutput(request != null ? request.getPrompt() : null);
        if (StringUtils.isNotBlank(prompt)) {
            parts.add(Map.of("text", prompt));
        }
        List<String> refImages = cn.tolim.righthand.application.core.media.provider.ReferenceImageLimiter.limit(
                resolveReferenceImages(request), modelConfig, GEMINI_IMAGE_REFERENCE_MAX, "Gemini图片");
        boolean hasRefImage = !refImages.isEmpty();
        for (String imgUrl : refImages) {
            parts.add(buildInlineDataPart(request, imgUrl));
        }
        log.info(Messages.get(
                "log.application_core.media.provider.impl.gemini_image_provider_client.7",
                hasRefImage
                        ? Messages.get("error.application_core.media.provider.impl.gemini_image_provider_client.5")
                        : Messages.get("error.application_core.media.provider.impl.gemini_image_provider_client.6"),
                refImages.size()));
        if (parts.isEmpty()) {
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.media.provider.impl.gemini_image_provider_client.1"));
        }
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("parts", parts);
        body.put("contents", List.of(content));

        Map<String, Object> genConfig = new LinkedHashMap<>();
        genConfig.put("responseModalities", List.of("Text", "Image"));
        Map<String, Object> imageConfig = buildImageConfig(request);
        if (!imageConfig.isEmpty()) {
            genConfig.put("imageConfig", imageConfig);
        }
        body.put("generationConfig", genConfig);

        return body;
    }

    private Map<String, Object> buildImageConfig(MediaImageGenerateRequest request) {
        Map<String, Object> imageConfig = new LinkedHashMap<>();
        if (request == null) {
            return imageConfig;
        }
        Map<String, Object> options = request.getOptions();

        String aspectRatio = getStringOption(options, "aspect_ratio");
        if (StringUtils.isBlank(aspectRatio)) {
            aspectRatio = getStringOption(options, "aspectRatio");
        }
        if (StringUtils.isBlank(aspectRatio) && StringUtils.isNotBlank(request.getSize())) {
            aspectRatio = inferAspectRatioFromSize(request.getSize());
        }
        if (StringUtils.isNotBlank(aspectRatio)) {
            imageConfig.put("aspectRatio", aspectRatio);
        }

        String imageSize = getStringOption(options, "imageSize");
        if (StringUtils.isBlank(imageSize)) {
            imageSize = getStringOption(options, "image_size");
        }
        if (StringUtils.isBlank(imageSize) && StringUtils.isNotBlank(request.getSize())) {
            imageSize = inferImageSizeFromSize(request.getSize());
        }
        if (StringUtils.isNotBlank(imageSize)) {
            imageConfig.put("imageSize", imageSize);
        }

        return imageConfig;
    }

    private String normalizePromptForImageOutput(String prompt) {
        if (StringUtils.isBlank(prompt)) {
            return prompt;
        }
        if (prompt.contains(DIRECT_IMAGE_OUTPUT_INSTRUCTION.trim())) {
            return prompt;
        }
        return prompt + DIRECT_IMAGE_OUTPUT_INSTRUCTION;
    }

    private List<String> resolveReferenceImages(MediaImageGenerateRequest request) {
        if (request == null) {
            return Collections.emptyList();
        }
        List<String> result = new ArrayList<>();
        if (StringUtils.isNotBlank(request.getReferenceImageUrl())) {
            result.add(request.getReferenceImageUrl());
        }
        Map<String, Object> options = request.getOptions();
        if (options != null) {
            addUrlsFromOption(result, options.get("referenceImages"));
            addUrlsFromOption(result, options.get("images"));
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private void addUrlsFromOption(List<String> target, Object value) {
        if (value instanceof List) {
            for (Object item : (List<Object>) value) {
                if (item instanceof String && StringUtils.isNotBlank((String) item)) {
                    target.add((String) item);
                }
            }
        }
    }

    private Map<String, Object> buildInlineDataPart(MediaImageGenerateRequest request, String imageUrl) {
        var image = cn.tolim.righthand.application.core.media.provider.ImageEditAssetSupport.readRequestReference(
                request, imageUrl, "参考图");
        byte[] bytes = image.bytes();
        if (bytes.length > MAX_REFERENCE_IMAGE_BYTES)
            throw cn.tolim.righthand.application.core.common.error.TaskErrorPresentation.fromCode(
                    cn.tolim.righthand.application.core.common.error.TaskErrorCode.USER_FILE_TOO_LARGE,
                    Messages.get(
                            "error.application_core.media.provider.impl.configurable_async_image_provider_client.13"));
        String mimeType = inferMimeTypeByMagicBytes(bytes);
        if (mimeType == null) {
            mimeType = inferMimeType(imageUrl);
        }
        var scope = cn.tolim.righthand.application.core.media.provider.ImageInputExecutionScope.current();
        if (scope != null)
            scope.recordDelivery(
                    imageUrl,
                    "INLINE",
                    cn.tolim.righthand.application.core.media.provider.ImageInputExecutionScope.sha256(bytes),
                    image.image().getWidth(),
                    image.image().getHeight());
        String base64Data = Base64.getEncoder().encodeToString(bytes);
        Map<String, Object> inlineData = new LinkedHashMap<>();
        inlineData.put("mimeType", mimeType);
        inlineData.put("data", base64Data);
        return Map.of("inlineData", inlineData);
    }

    private String inferMimeTypeByMagicBytes(byte[] data) {
        if (data == null || data.length < 4) {
            return null;
        }
        if ((data[0] & 0xFF) == 0xFF && (data[1] & 0xFF) == 0xD8 && (data[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        if ((data[0] & 0xFF) == 0x89 && data[1] == 0x50 && data[2] == 0x4E && data[3] == 0x47) {
            return "image/png";
        }
        if (data[0] == 0x47 && data[1] == 0x49 && data[2] == 0x46) {
            return "image/gif";
        }
        if (data.length >= 12
                && data[0] == 0x52
                && data[1] == 0x49
                && data[2] == 0x46
                && data[3] == 0x46
                && data[8] == 0x57
                && data[9] == 0x45
                && data[10] == 0x42
                && data[11] == 0x50) {
            return "image/webp";
        }
        if (data[0] == 0x42 && data[1] == 0x4D) {
            return "image/bmp";
        }
        return null;
    }

    private ProviderSubmitResult parseImageResponse(String respBody, String model) throws Exception {
        JsonNode root = MAPPER.readTree(respBody);
        String logResponse = sanitizeResponseForLog(root);

        JsonNode errorNode = root.path("error");
        if (!errorNode.isMissingNode() && !errorNode.isNull()) {
            String errMsg = errorNode.path("message").asText("未知错误");
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.gemini_image_provider_client.8",
                    model,
                    errMsg,
                    logResponse));
            JsonNode outputs = root.path("candidates");
            if (outputs.isArray() && !outputs.isEmpty())
                return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.unknownResponse(
                        Messages.get("error.application_core.media.provider.impl.gemini_image_provider_client.4"));
            return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.reportedFailure(
                    respBody, model);
        }

        JsonNode candidates = root.path("candidates");
        if (candidates.isArray() && !candidates.isEmpty()) {
            String finishReason = candidates.get(0).path("finishReason").asText("");
            if ("NO_IMAGE".equalsIgnoreCase(finishReason)) {
                JsonNode usageMeta = root.path("usageMetadata");
                log.error(Messages.get(
                        "log.application_core.media.provider.impl.gemini_image_provider_client.9",
                        model,
                        finishReason,
                        usageMeta.isMissingNode() ? "N/A" : usageMeta.toString(),
                        logResponse));
                return ProviderSubmitResult.builder().rawResponse(logResponse).build();
            }
        }

        List<String> ossUrls = new ArrayList<>();
        if (candidates.isArray() && !candidates.isEmpty()) {
            JsonNode parts = candidates.get(0).path("content").path("parts");
            if (parts.isArray()) {
                for (JsonNode part : parts) {
                    JsonNode textNode = part.path("text");
                    if (!textNode.isMissingNode() && StringUtils.isNotBlank(textNode.asText())) {
                        log.info(Messages.get(
                                "log.application_core.media.provider.impl.gemini_image_provider_client.10",
                                textNode.asText().length()));
                    }
                    JsonNode inlineData = part.path("inlineData");
                    if (inlineData.isMissingNode() || inlineData.isNull()) {
                        continue;
                    }
                    String mimeType = inlineData.path("mimeType").asText("image/png");
                    String base64Data = inlineData.path("data").asText(null);
                    if (StringUtils.isBlank(base64Data)) {
                        continue;
                    }
                    String ossUrl = uploadBase64ToOss(base64Data, mimeType);
                    if (StringUtils.isNotBlank(ossUrl)) {
                        ossUrls.add(ossUrl);
                    }
                }
            }
        }

        if (ossUrls.isEmpty()) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.gemini_image_provider_client.11", model, logResponse));
            return ProviderSubmitResult.builder().rawResponse(logResponse).build();
        }

        Map<String, Object> usage = parseUsageMetadata(root);
        log.info(Messages.get(
                "log.application_core.media.provider.impl.gemini_image_provider_client.12",
                model,
                ossUrls.size(),
                usage.get("prompt_tokens"),
                usage.get("completion_tokens"),
                usage.get("input_tokens"),
                usage.get("output_tokens"),
                usage.get("total_tokens")));
        return ProviderSubmitResult.builder()
                .ossUrl(ossUrls.get(0))
                .resultUrls(ossUrls)
                .resultCount(ossUrls.size())
                .rawResponse(logResponse)
                .usage(usage)
                .build();
    }

    private String uploadBase64ToOss(String base64Data, String mimeType) {
        try {
            byte[] imageBytes = Base64.getDecoder().decode(base64Data);
            if (imageBytes.length == 0) {
                return null;
            }
            String suffix = mimeTypeToSuffix(mimeType);
            UploadResult uploadResult = OssFactory.instance().uploadSuffix(imageBytes, suffix, mimeType);
            return uploadResult.getUrl();
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.media.provider.impl.gemini_image_provider_client.13",
                            mimeType,
                            e.getMessage()),
                    e);
            return null;
        }
    }

    private HttpResponse<String> doPost(String url, String apiKey, String jsonBody, int timeoutMs) throws Exception {
        HttpClient client = SHARED_HTTP_CLIENT;
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofMillis(timeoutMs))
                .header(GeminiConstants.HEADER_API_KEY, apiKey)
                .header(HttpConstants.HEADER_CONTENT_TYPE, HttpConstants.CONTENT_TYPE_JSON)
                .POST(HttpRequest.BodyPublishers.ofString(
                        cn.tolim.righthand.application.core.diagnostics.DiagnosticCapture.outboundBody(jsonBody),
                        StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> resp;
        try {
            resp = cn.tolim.righthand.application.core.diagnostics.DiagnosticHttp.send(
                    client, req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(
                    Messages.get("error.application_core.media.provider.impl.gemini_image_provider_client.2"), ie);
        }
        return resp;
    }

    static String buildGenerateContentUrl(String baseUrl, String apiSuffix, String model) {
        if (StringUtils.isBlank(baseUrl)) {
            log.error(Messages.get("log.application_core.media.provider.impl.gemini_image_provider_client.14"));
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.media.provider.impl.gemini_image_provider_client.3"));
        }
        if (StringUtils.isBlank(apiSuffix)) {
            log.error(Messages.get("log.application_core.media.provider.impl.gemini_image_provider_client.15"));
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.media.provider.impl.gemini_image_provider_client.3"));
        }
        String suffix = apiSuffix.trim();
        if (!suffix.contains("{model}")) {
            if (suffix.endsWith("/")) {
                suffix = suffix + "{model}" + GeminiConstants.OPERATION_GENERATE_CONTENT;
            } else {
                return ProviderEndpointUtils.buildSubmitUrl(baseUrl, suffix);
            }
        }
        return ProviderEndpointUtils.buildModelSubmitUrl(baseUrl, suffix, model);
    }

    private String resolveEffectiveModel(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
        String resolved = cn.tolim.righthand.application.core.media.provider.ModelCodeResolver.resolveUpstreamModel(
                modelConfig, request == null ? null : request.getModelName());
        if (StringUtils.isNotBlank(resolved)) {
            return resolved;
        }
        return GeminiConstants.MODEL_FLASH_IMAGE;
    }

    private String inferImageSizeFromSize(String size) {
        if (StringUtils.isBlank(size)) {
            return null;
        }
        String s = size.trim().toUpperCase();
        if ("512".equals(s) || "1K".equals(s) || "2K".equals(s) || "4K".equals(s)) {
            return s;
        }
        return null;
    }

    private String inferAspectRatioFromSize(String size) {
        if (StringUtils.isBlank(size)) {
            return null;
        }
        String s = size.trim().toUpperCase();
        if ("1K".equals(s) || "2K".equals(s) || "4K".equals(s)) {
            return null;
        }
        String[] dims = size.split("[*xX×]");
        if (dims.length != 2) {
            return null;
        }
        try {
            int w = Integer.parseInt(dims[0].trim());
            int h = Integer.parseInt(dims[1].trim());
            if (w <= 0 || h <= 0) {
                return null;
            }
            int gcd = gcd(w, h);
            return (w / gcd) + ":" + (h / gcd);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private int gcd(int a, int b) {
        while (b != 0) {
            int t = b;
            b = a % b;
            a = t;
        }
        return a;
    }

    private String inferMimeType(String url) {
        if (StringUtils.isBlank(url)) {
            return "image/png";
        }
        String lower = url.toLowerCase();
        if (lower.contains(".jpg") || lower.contains(".jpeg")) {
            return "image/jpeg";
        }
        if (lower.contains(".webp")) {
            return "image/webp";
        }
        if (lower.contains(".gif")) {
            return "image/gif";
        }
        return "image/png";
    }

    private String mimeTypeToSuffix(String mimeType) {
        if (StringUtils.isBlank(mimeType)) {
            return GeminiConstants.IMAGE_SUFFIX_PNG;
        }
        String lower = mimeType.toLowerCase();
        if (lower.contains("jpeg") || lower.contains("jpg")) {
            return ".jpg";
        }
        if (lower.contains("webp")) {
            return ".webp";
        }
        if (lower.contains("gif")) {
            return ".gif";
        }
        return GeminiConstants.IMAGE_SUFFIX_PNG;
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

    private Map<String, Object> parseUsageMetadata(JsonNode root) {
        Map<String, Object> usage = new LinkedHashMap<>();
        JsonNode meta = root.path("usageMetadata");
        if (meta.isMissingNode() || meta.isNull()) {
            return usage;
        }
        int promptTokens = meta.path("promptTokenCount").asInt(0);
        int candidatesTokens = meta.path("candidatesTokenCount").asInt(0);
        int totalTokens = meta.path("totalTokenCount").asInt(0);
        if (totalTokens <= 0 && (promptTokens > 0 || candidatesTokens > 0)) {
            totalTokens = promptTokens + candidatesTokens;
        }
        usage.put("prompt_tokens", promptTokens);
        usage.put("completion_tokens", candidatesTokens);
        usage.put("input_tokens", promptTokens);
        usage.put("output_tokens", candidatesTokens);
        usage.put("total_tokens", totalTokens);
        return usage;
    }

    private String sanitizeResponseForLog(JsonNode root) {
        try {
            JsonNode copy = root.deepCopy();
            JsonNode candidates = copy.path("candidates");
            if (candidates.isArray()) {
                for (JsonNode candidate : candidates) {
                    JsonNode parts = candidate.path("content").path("parts");
                    if (parts.isArray()) {
                        for (JsonNode part : parts) {
                            JsonNode inlineData = part.path("inlineData");
                            if (inlineData.isMissingNode() || inlineData.isNull()) {
                                continue;
                            }
                            if (inlineData.isObject() && inlineData.has("data")) {
                                String dataVal = inlineData.path("data").asText("");
                                ((com.fasterxml.jackson.databind.node.ObjectNode) inlineData)
                                        .put("data", "<base64 omitted, length=" + dataVal.length() + ">");
                            }
                        }
                    }
                }
            }
            return MAPPER.writeValueAsString(copy);
        } catch (Exception e) {
            return "<sanitize failed, rawLength="
                    + (root != null ? root.toString().length() : 0) + ">";
        }
    }

    private String sanitizeResponseForLog(String respBody) {
        if (StringUtils.isBlank(respBody)) {
            return respBody;
        }
        try {
            JsonNode root = MAPPER.readTree(respBody);
            return sanitizeResponseForLog(root);
        } catch (Exception e) {
            return respBody;
        }
    }
}
