package cn.tolim.righthand.application.core.media.provider.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.constants.ConfigurableAsyncMediaConstants;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.ImageProviderClient;
import cn.tolim.righthand.application.core.media.provider.ModelCodeResolver;
import cn.tolim.righthand.application.core.media.provider.ProviderErrorSanitizer;
import cn.tolim.righthand.application.core.media.provider.ProviderResponseHelper;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.provider.ReferenceImageLimiter;
import cn.tolim.righthand.application.core.media.provider.ReferencePromptSanitizer;
import cn.tolim.righthand.application.core.media.util.ModelCapabilityResolver;
import cn.tolim.righthand.communal.constant.HttpConstants;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.communal.utils.image.ImageUrlValidator;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class ConfigurableAsyncImageProviderClient implements ImageProviderClient {
    @Override
    public InputDelivery inputDelivery(AiModelConfigVo config, MediaImageGenerateRequest request) {
        return referenceImages(config, request).isEmpty() ? InputDelivery.URL : InputDelivery.MULTIPART;
    }

    @Override
    public String protocol() {
        return ConfigurableAsyncMediaConstants.PROTOCOL_IMAGE;
    }

    @Override
    public Integer fallbackMaxReferenceImages(AiModelConfigVo modelConfig) {
        return 1;
    }

    @Override
    public void validateRequest(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
        requireConfig(modelConfig);
    }

    @Override
    public ProviderSubmitResult submit(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
        requireConfig(modelConfig);
        List<String> references = referenceImages(modelConfig, request);
        ReferencePromptSanitizer.sanitizeInPlace(request, references.size());
        boolean edit = !references.isEmpty();
        HttpResult response;
        try {
            response =
                    edit ? submitEdit(modelConfig, request, references.get(0)) : submitGeneration(modelConfig, request);
        } catch (ImagePreparationException preparation) {
            return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures
                    .localPreparationFailure(preparation.getCause());
        }
        if (!isSuccess(response.statusCode())) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.configurable_async_image_provider_client.1",
                    modelConfig.getModelCode(),
                    ProviderErrorSanitizer.fromHttp(response.statusCode(), response.body())));
            return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.httpResponse(
                    response.statusCode(), response.body(), modelConfig.getModelCode());
        }
        JsonNode root = ProviderResponseHelper.readTree(response.body());
        String taskId = ProviderResponseHelper.readText(root, "task_id", "id", "data.task_id", "data.id");
        if (StrUtil.isNotBlank(taskId)) {
            return ProviderSubmitResult.builder()
                    .providerTaskId(taskId)
                    .rawResponse(response.body())
                    .build();
        }
        List<String> resultUrls = resultUrls(modelConfig, root);
        if (!resultUrls.isEmpty()) {
            return ProviderSubmitResult.builder()
                    .directUrl(resultUrls.get(0))
                    .resultUrls(resultUrls)
                    .resultCount(resultUrls.size())
                    .rawResponse(response.body())
                    .build();
        }
        log.error(Messages.get(
                "log.application_core.media.provider.impl.configurable_async_image_provider_client.2",
                modelConfig.getModelCode(),
                StrUtil.length(response.body())));
        throw new ServiceException(
                Messages.get("error.application_core.media.provider.impl.configurable_async_image_provider_client.1"));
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
                    "log.application_core.media.provider.impl.configurable_async_image_provider_client.3",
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
                    "log.application_core.media.provider.impl.configurable_async_image_provider_client.4",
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
                    "log.application_core.media.provider.impl.configurable_async_image_provider_client.5",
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
        List<String> urls = resultUrls(modelConfig, root);
        if (urls.isEmpty()) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.configurable_async_image_provider_client.6",
                    providerTaskId));
            return queryAnomaly(
                    response.body(),
                    providerStatus,
                    Messages.get(
                            "error.application_core.media.provider.impl.configurable_async_image_provider_client.12"));
        }
        return ProviderTaskResult.builder()
                .status(normalizedStatus)
                .resultUrl(urls.get(0))
                .resultUrls(urls)
                .resultCount(urls.size())
                .progress(readInteger(root, "progress", "data.progress"))
                .rawResponse(response.body())
                .querySuccessful(Boolean.TRUE)
                .providerStatus(providerStatus)
                .terminalConfirmed(Boolean.TRUE)
                .build();
    }

    static String buildSubmitUrl(AiModelConfigVo modelConfig, boolean edit) {
        String path = operationPath(
                modelConfig.getApiSuffix(),
                edit
                        ? ConfigurableAsyncMediaConstants.OPERATION_EDITS
                        : ConfigurableAsyncMediaConstants.OPERATION_GENERATIONS);
        return ProviderEndpointUtils.buildSubmitUrl(modelConfig.getBaseUrl(), path);
    }

    static String buildQueryUrl(AiModelConfigVo modelConfig, String providerTaskId) {
        String generationPath =
                operationPath(modelConfig.getApiSuffix(), ConfigurableAsyncMediaConstants.OPERATION_GENERATIONS);
        String queryTemplate = generationPath.endsWith("/") ? generationPath + "%s" : generationPath + "/%s";
        return ProviderEndpointUtils.buildTaskQueryUrl(modelConfig.getBaseUrl(), queryTemplate, providerTaskId);
    }

    private static String operationPath(String template, String operation) {
        String normalized = ProviderEndpointUtils.normalizeSubmitPath(template);
        int first = normalized.indexOf(ConfigurableAsyncMediaConstants.OPERATION_PLACEHOLDER);
        if (first >= 0) {
            if (first != normalized.lastIndexOf(ConfigurableAsyncMediaConstants.OPERATION_PLACEHOLDER)) {
                throw new IllegalArgumentException(Messages.get(
                        "error.application_core.media.provider.impl.configurable_async_image_provider_client.2"));
            }
            return normalized.replace(ConfigurableAsyncMediaConstants.OPERATION_PLACEHOLDER, operation);
        }
        String generationSegment = "/" + ConfigurableAsyncMediaConstants.OPERATION_GENERATIONS + "/";
        String editSegment = "/" + ConfigurableAsyncMediaConstants.OPERATION_EDITS + "/";
        if (ConfigurableAsyncMediaConstants.OPERATION_EDITS.equals(operation)
                && normalized.contains(generationSegment)) {
            return normalized.replace(generationSegment, editSegment);
        }
        if (ConfigurableAsyncMediaConstants.OPERATION_GENERATIONS.equals(operation)
                && normalized.contains(editSegment)) {
            return normalized.replace(editSegment, generationSegment);
        }
        return normalized;
    }

    private static HttpResult submitGeneration(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put(
                "model",
                ModelCodeResolver.resolveUpstreamModel(modelConfig, request == null ? null : request.getModelName()));
        body.put("prompt", request == null ? "" : StrUtil.nullToEmpty(request.getPrompt()));
        body.put("n", resolveImageCount(modelConfig, request));
        String size = resolveSize(modelConfig, request);
        if (StrUtil.isNotBlank(size)) {
            body.put("size", size);
        }
        return executeJsonPost(
                buildSubmitUrl(modelConfig, false),
                modelConfig,
                JSONUtil.toJsonStr(
                        cn.tolim.righthand.application.core.model.definition.ModelConfiguredRequestBody.apply(
                                modelConfig, body, request)));
    }

    private static HttpResult submitEdit(
            AiModelConfigVo modelConfig, MediaImageGenerateRequest request, String imageUrl) {
        HttpRequest httpRequest;
        try {
            var image = cn.tolim.righthand.application.core.media.provider.ImageEditAssetSupport.readRequestReference(
                    request, imageUrl, "参考图");
            byte[] imageBytes = image.bytes();
            if (imageBytes.length > ConfigurableAsyncMediaConstants.MAX_REFERENCE_IMAGE_BYTES)
                throw cn.tolim.righthand.application.core.common.error.TaskErrorPresentation.fromCode(
                        cn.tolim.righthand.application.core.common.error.TaskErrorCode.USER_FILE_TOO_LARGE,
                        Messages.get(
                                "error.application_core.media.provider.impl.configurable_async_image_provider_client.13"));
            var scope = cn.tolim.righthand.application.core.media.provider.ImageInputExecutionScope.current();
            if (scope != null)
                scope.recordDelivery(
                        imageUrl,
                        "MULTIPART",
                        cn.tolim.righthand.application.core.media.provider.ImageInputExecutionScope.sha256(imageBytes),
                        image.image().getWidth(),
                        image.image().getHeight());
            String fileName = resolveFileName(imageUrl);
            httpRequest = applyAuth(HttpRequest.post(buildSubmitUrl(modelConfig, true)), modelConfig)
                    .form(
                            "model",
                            ModelCodeResolver.resolveUpstreamModel(
                                    modelConfig, request == null ? null : request.getModelName()))
                    .form("prompt", request == null ? "" : StrUtil.nullToEmpty(request.getPrompt()))
                    .form("image", imageBytes, fileName);
            String size = resolveSize(modelConfig, request);
            if (StrUtil.isNotBlank(size)) {
                httpRequest.form("size", size);
            }
        } catch (Exception preparation) {
            throw new ImagePreparationException(preparation);
        }
        try (HttpResponse response = httpRequest
                .timeout(ConfigurableAsyncMediaConstants.HTTP_TIMEOUT_MS)
                .execute()) {
            return new HttpResult(response.getStatus(), response.body());
        } catch (Exception ex) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.configurable_async_image_provider_client.7",
                    modelConfig.getModelCode(),
                    ex.getClass().getSimpleName()));
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.configurable_async_image_provider_client.1"));
        }
    }

    private static final class ImagePreparationException extends RuntimeException {
        private ImagePreparationException(Exception cause) {
            super(cause);
        }
    }

    static byte[] downloadReferenceImage(String imageUrl) {
        if (!ImageUrlValidator.validateImageUrlFormat(imageUrl).isValid()
                || !ImageUrlValidator.validateRemoteImageUrl(imageUrl).isValid()) {
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.configurable_async_image_provider_client.3"));
        }
        try (HttpResponse response = HttpRequest.get(imageUrl)
                .setFollowRedirects(false)
                .timeout(ConfigurableAsyncMediaConstants.IMAGE_DOWNLOAD_TIMEOUT_MS)
                .executeAsync()) {
            if (!response.isOk()) {
                throw new ServiceException(Messages.get(
                        "error.application_core.media.provider.impl.configurable_async_image_provider_client.4"));
            }
            String contentType =
                    StrUtil.trimToEmpty(response.header("Content-Type")).toLowerCase(Locale.ROOT);
            if (!contentType.startsWith("image/")) {
                throw new ServiceException(Messages.get(
                        "error.application_core.media.provider.impl.configurable_async_image_provider_client.5"));
            }
            String contentLength = response.header("Content-Length");
            if (StrUtil.isNotBlank(contentLength)) {
                try {
                    if (Long.parseLong(contentLength) > ConfigurableAsyncMediaConstants.MAX_REFERENCE_IMAGE_BYTES) {
                        throw new ServiceException(
                                Messages.get(
                                        "error.application_core.media.provider.impl.configurable_async_image_provider_client.6"));
                    }
                } catch (NumberFormatException ignored) {
                }
            }
            try (InputStream input = response.bodyStream()) {
                return readBoundedReferenceImage(input);
            }
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.configurable_async_image_provider_client.8",
                    ex.getClass().getSimpleName()));
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.configurable_async_image_provider_client.4"));
        }
    }

    static byte[] readBoundedReferenceImage(InputStream input) throws Exception {
        if (input == null) {
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.configurable_async_image_provider_client.4"));
        }
        byte[] bytes = input.readNBytes(ConfigurableAsyncMediaConstants.MAX_REFERENCE_IMAGE_BYTES + 1);
        if (bytes.length == 0) {
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.configurable_async_image_provider_client.4"));
        }
        if (bytes.length > ConfigurableAsyncMediaConstants.MAX_REFERENCE_IMAGE_BYTES) {
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.configurable_async_image_provider_client.6"));
        }
        return bytes;
    }

    private static String resolveFileName(String imageUrl) {
        String path = imageUrl.split("[?#]", 2)[0];
        int slash = path.lastIndexOf('/');
        String candidate = slash >= 0 ? path.substring(slash + 1) : path;
        String lower = candidate.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".webp")) {
            return candidate;
        }
        return "reference.png";
    }

    private static List<String> referenceImages(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
        List<String> result = new ArrayList<>();
        if (request == null) {
            return result;
        }
        addUrl(result, request.getReferenceImageUrl());
        if (request.getOptions() != null) {
            addUrls(result, request.getOptions().get("referenceImages"));
            addUrls(result, request.getOptions().get("images"));
        }
        return ReferenceImageLimiter.limit(result, modelConfig, 1, "可配置异步图片");
    }

    private static int resolveImageCount(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
        int count = request == null || request.getExpectedImageCount() == null
                ? 1
                : Math.max(1, request.getExpectedImageCount());
        if (modelConfig.getMaxOutputCount() != null && modelConfig.getMaxOutputCount() > 0) {
            if (count > modelConfig.getMaxOutputCount()) {
                log.info(Messages.get(
                        "log.application_core.media.provider.impl.configurable_async_image_provider_client.9",
                        modelConfig.getModelCode(),
                        modelConfig.getMaxOutputCount(),
                        count));
                throw new ServiceException(Messages.get(
                        "error.application_core.media.provider.impl.configurable_async_image_provider_client.7"));
            }
        }
        return count;
    }

    private static String resolveSize(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
        JsonNode capability = ModelCapabilityResolver.parseCapability(modelConfig.getCapabilityJson());
        String configured = ModelCapabilityResolver.readText(capability, "upstreamSize");
        if (StrUtil.isNotBlank(configured)) {
            return configured;
        }
        String resolved = ModelCapabilityResolver.resolveSize(modelConfig, request == null ? null : request.getSize());
        return resolved != null && "1k".equalsIgnoreCase(resolved.trim()) ? "1024x1024" : resolved;
    }

    private static List<String> resultUrls(AiModelConfigVo modelConfig, JsonNode root) {
        List<String> result = new ArrayList<>();
        addResultUrl(result, modelConfig, ProviderResponseHelper.readText(root, "url", "data.url"));
        collectResultArray(result, modelConfig, ProviderResponseHelper.nodeByPath(root, "data"));
        collectResultArray(result, modelConfig, ProviderResponseHelper.nodeByPath(root, "images"));
        collectResultArray(result, modelConfig, ProviderResponseHelper.nodeByPath(root, "output"));
        collectResultArray(result, modelConfig, ProviderResponseHelper.nodeByPath(root, "results"));
        return result;
    }

    private static void collectResultArray(List<String> target, AiModelConfigVo modelConfig, JsonNode node) {
        if (node == null || !node.isArray()) {
            return;
        }
        for (JsonNode item : node) {
            if (item.isTextual()) {
                addResultUrl(target, modelConfig, item.asText());
            } else if (item.isObject()) {
                addResultUrl(target, modelConfig, ProviderResponseHelper.readText(item, "url", "image_url"));
            }
        }
    }

    private static void addResultUrl(List<String> target, AiModelConfigVo modelConfig, String rawUrl) {
        if (StrUtil.isBlank(rawUrl)) {
            return;
        }
        String value = rawUrl.trim();
        String resolved = value.startsWith("http://") || value.startsWith("https://")
                ? value
                : ProviderEndpointUtils.buildSubmitUrl(modelConfig.getBaseUrl(), value);
        if (!target.contains(resolved)) {
            target.add(resolved);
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
            if (node != null && !node.isNull() && (node.isNumber() || node.isTextual())) {
                try {
                    int value = Integer.parseInt(node.asText());
                    if (value >= 0) {
                        return value;
                    }
                } catch (NumberFormatException ignored) {
                }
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

    private static HttpResult executeJsonPost(String url, AiModelConfigVo modelConfig, String body) {
        try (HttpResponse response = applyAuth(HttpRequest.post(url), modelConfig)
                .header(HttpConstants.HEADER_CONTENT_TYPE, HttpConstants.CONTENT_TYPE_JSON, true)
                .body(body)
                .timeout(ConfigurableAsyncMediaConstants.HTTP_TIMEOUT_MS)
                .execute()) {
            return new HttpResult(response.getStatus(), response.body());
        } catch (Exception ex) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.configurable_async_image_provider_client.10",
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
                    "log.application_core.media.provider.impl.configurable_async_image_provider_client.11",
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
