package cn.tolim.righthand.application.core.media.provider.impl;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.constants.OpenAiImageConstants;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.BoundedResponseBody;
import cn.tolim.righthand.application.core.media.provider.ImageEditAssetSupport;
import cn.tolim.righthand.application.core.media.provider.ImageProviderClient;
import cn.tolim.righthand.application.core.media.provider.MiniMaxH3ImageOptions;
import cn.tolim.righthand.application.core.media.provider.MiniMaxH3ImageStream;
import cn.tolim.righthand.application.core.media.provider.ModelCodeResolver;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.provider.ReferenceImageLimiter;
import cn.tolim.righthand.application.core.media.provider.ReferencePromptSanitizer;
import cn.tolim.righthand.application.core.media.provider.SubmitTimeoutResolver;
import cn.tolim.righthand.communal.constant.HttpConstants;
import cn.tolim.righthand.communal.integration.image.ManagedImageIO;
import cn.tolim.righthand.communal.oss.entity.UploadResult;
import cn.tolim.righthand.communal.oss.factory.OssFactory;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.BufferedOutputStream;
import java.io.FilterOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class OpenAiImageProviderClient implements ImageProviderClient {
    private static final java.net.http.HttpClient HTTP_CLIENT = java.net.http.HttpClient.newBuilder()
            .version(java.net.http.HttpClient.Version.HTTP_1_1)
            .connectTimeout(java.time.Duration.ofSeconds(30))
            .build();

    @Override
    public boolean usesSynchronousExecution(AiModelConfigVo modelConfig) {
        return true;
    }

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String OPERATION_PLACEHOLDER = "{operation}";
    private static final String OPERATION_GENERATIONS = "generations";
    private static final String OPERATION_EDITS = "edits";
    private static final int MAX_MULTIPART_BYTES = 110 * 1024 * 1024;

    @Override
    public String protocol() {
        return OpenAiImageConstants.PROTOCOL_IMAGE;
    }

    @Override
    public InputDelivery inputDelivery(AiModelConfigVo config, MediaImageGenerateRequest request) {
        return !resolveReferenceImages(request, config).isEmpty()
                        && useMultipartEdits(config, resolveEffectiveModel(config, request))
                ? InputDelivery.MULTIPART
                : (cn.tolim.righthand.application.core.media.provider.ReferenceImageBase64Support.isBase64Enabled(
                                config)
                        ? InputDelivery.INLINE
                        : InputDelivery.URL);
    }

    @Override
    public Integer fallbackMaxReferenceImages(AiModelConfigVo modelConfig) {
        return OpenAiImageConstants.MAX_REFERENCE_IMAGES;
    }

    @Override
    public boolean supportsProviderCode(String providerCode) {
        return providerCode != null && OpenAiImageConstants.PROVIDER_CODE.equalsIgnoreCase(providerCode.trim());
    }

    @Override
    public void validateRequest(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
        String model = resolveEffectiveModel(modelConfig, request);
        if (cn.tolim.righthand.application.core.media.provider.MiniMaxH3ImageOptions.matches(model)) {
            cn.tolim.righthand.application.core.media.provider.MiniMaxH3ImageOptions.resolve(
                    request,
                    resolveImageCount(request, modelConfig),
                    !resolveReferenceImages(request, modelConfig).isEmpty());
            return;
        }
        validateGpt25Size(model, resolveSize(model, request));
        validateGpt25Quality(model, getStringOption(request == null ? null : request.getOptions(), "quality"));
        resolveImageCount(request, modelConfig);
    }

    @Override
    public ProviderSubmitResult submit(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
        String apiKey = modelConfig != null ? modelConfig.getApiKey() : null;
        if (StringUtils.isBlank(apiKey)) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.open_ai_image_provider_client.1",
                    modelConfig == null ? null : modelConfig.getModelCode()));
            return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures
                    .localPreparationFailure(
                            cn.tolim.righthand.application.core.common.error.TaskErrorPresentation.fromCode(
                                    cn.tolim.righthand.application.core.common.error.TaskErrorCode
                                            .MODEL_ACCOUNT_UNAVAILABLE,
                                    Messages.get(
                                            "error.application_core.media.provider.impl.open_ai_image_provider_client.15")));
        }
        String model = resolveEffectiveModel(modelConfig, request);
        List<String> images = resolveReferenceImages(request, modelConfig);
        ReferencePromptSanitizer.sanitizeInPlace(request, images.size());
        boolean edit = !images.isEmpty();

        Map<String, Object> body = buildRequestBody(model, request, images, edit, modelConfig);
        body = cn.tolim.righthand.application.core.model.definition.ModelConfiguredRequestBody.apply(
                modelConfig, body, request);
        String json;
        try {
            json = MAPPER.writeValueAsString(body);
        } catch (Exception e) {
            log.error(
                    Messages.get("log.application_core.media.provider.impl.open_ai_image_provider_client.2", model), e);
            return ProviderSubmitResult.builder()
                    .rawResponse(OpenAiImageConstants.ERROR_SERIALIZE)
                    .build();
        }

        String url;
        try {
            url = buildApiUrl(modelConfig, edit);
        } catch (IllegalArgumentException e) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.open_ai_image_provider_client.3",
                    modelConfig.getModelCode(),
                    e.getMessage()));
            return ProviderSubmitResult.builder()
                    .rawResponse(Messages.get(
                            "error.application_core.media.provider.impl.minimax_h3_video_provider_client.1"))
                    .build();
        }
        log.info(Messages.get(
                "log.application_core.media.provider.impl.open_ai_image_provider_client.4",
                url,
                model,
                edit,
                images.size(),
                body.get(OpenAiImageConstants.JSON_N),
                body.get(OpenAiImageConstants.JSON_SIZE),
                body.get(OpenAiImageConstants.JSON_QUALITY),
                StringUtils.length(request == null ? null : request.getPrompt())));

        String respBody;
        try {
            int timeoutMs = SubmitTimeoutResolver.resolveMs(modelConfig, OpenAiImageConstants.IMAGE_TIMEOUT_MS);
            boolean stream = MiniMaxH3ImageOptions.matches(model) && Boolean.TRUE.equals(body.get("stream"));
            int count = resolveImageCount(request, modelConfig);
            HttpReply response = edit && useMultipartEdits(modelConfig, model)
                    ? doMultipart(
                            url,
                            apiKey,
                            modelConfig.getAuthHeader(),
                            modelConfig.getAuthPrefix(),
                            body,
                            images,
                            request,
                            timeoutMs,
                            stream,
                            count)
                    : doPost(
                            url,
                            apiKey,
                            modelConfig.getAuthHeader(),
                            modelConfig.getAuthPrefix(),
                            json,
                            timeoutMs,
                            stream,
                            count,
                            edit);
            if (response.status() < 200 || response.status() >= 300)
                return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.httpResponse(
                        response.status(), response.body(), model);
            respBody = response.body();
        } catch (MultipartPreparationException e) {
            return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures
                    .localPreparationFailure(e.getCause());
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.media.provider.impl.open_ai_image_provider_client.5",
                            model,
                            e.getMessage()),
                    e);
            return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.unknownResponse(
                    e.getMessage());
        }

        try {
            String outputFormat = getStringOption(request == null ? null : request.getOptions(), "output_format");
            return parseImageResponse(respBody, model, outputFormat, request);
        } catch (Exception e) {
            log.error(
                    Messages.get("log.application_core.media.provider.impl.open_ai_image_provider_client.6", model), e);
            return ProviderSubmitResult.builder()
                    .rawResponse(StringUtils.abbreviate(respBody, OpenAiImageConstants.LOG_RESPONSE_SNIPPET_MAX))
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
            String model,
            MediaImageGenerateRequest request,
            List<String> images,
            boolean edit,
            AiModelConfigVo modelConfig) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put(OpenAiImageConstants.JSON_MODEL, model);
        body.put(
                OpenAiImageConstants.JSON_PROMPT,
                request == null ? "" : StringUtils.defaultString(request.getPrompt()));
        body.put(OpenAiImageConstants.JSON_N, resolveImageCount(request, modelConfig));

        if (cn.tolim.righthand.application.core.media.provider.MiniMaxH3ImageOptions.matches(model)) {
            body.putAll(cn.tolim.righthand.application.core.media.provider.MiniMaxH3ImageOptions.resolve(
                    request, resolveImageCount(request, modelConfig), edit));
            if (edit) {
                body.put(
                        OpenAiImageConstants.JSON_IMAGES,
                        images.stream()
                                .map(url -> Map.of(OpenAiImageConstants.JSON_IMAGE_URL, url))
                                .toList());
            }
            return body;
        }

        String size = resolveSize(model, request);
        validateGpt25Size(model, size);
        if (StringUtils.isNotBlank(size)) {
            body.put(OpenAiImageConstants.JSON_SIZE, size);
        }
        String quality = getStringOption(request == null ? null : request.getOptions(), "quality");
        if (StringUtils.isNotBlank(quality)) {
            validateGpt25Quality(model, quality);
            body.put(OpenAiImageConstants.JSON_QUALITY, quality.trim());
        }
        String complexity = getStringOption(request == null ? null : request.getOptions(), "complexity");
        if (isGpt26(model) && StringUtils.isNotBlank(complexity)) {
            String normalized = complexity.trim().toLowerCase(java.util.Locale.ROOT);
            if (!java.util.Set.of("low", "medium", "high").contains(normalized)) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.impl.open_ai_image_provider_client.1"));
            }
            body.put("complexity", normalized);
        }
        String background = getStringOption(request == null ? null : request.getOptions(), "background");
        if (StringUtils.isNotBlank(background)) {
            String normalizedBackground = background.trim().toLowerCase();
            if (!java.util.Set.of("auto", "opaque", "transparent").contains(normalizedBackground)) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.impl.open_ai_image_provider_client.2"));
            }
            body.put(OpenAiImageConstants.JSON_BACKGROUND, normalizedBackground);
            background = normalizedBackground;
        }
        String outputFormat = getStringOption(request == null ? null : request.getOptions(), "output_format");
        if (StringUtils.isNotBlank(outputFormat)) {
            String fmt = outputFormat.trim().toLowerCase();
            if (OpenAiImageConstants.OUTPUT_FORMAT_JPEG.equals(fmt)
                    || OpenAiImageConstants.OUTPUT_FORMAT_JPG.equals(fmt)) {
                body.put(OpenAiImageConstants.JSON_OUTPUT_FORMAT, OpenAiImageConstants.OUTPUT_FORMAT_JPEG);
            } else if (OpenAiImageConstants.OUTPUT_FORMAT_PNG.equals(fmt)
                    || OpenAiImageConstants.OUTPUT_FORMAT_WEBP.equals(fmt)) {
                body.put(OpenAiImageConstants.JSON_OUTPUT_FORMAT, fmt);
            } else {
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.impl.open_ai_image_provider_client.3"));
            }
        }
        Integer outputCompression = getIntegerOption(
                request == null ? null : request.getOptions(), OpenAiImageConstants.JSON_OUTPUT_COMPRESSION);
        if (outputCompression != null) {
            if (outputCompression < 0 || outputCompression > 100) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.impl.open_ai_image_provider_client.4"));
            }
            body.put(OpenAiImageConstants.JSON_OUTPUT_COMPRESSION, outputCompression);
        }
        String moderation =
                getStringOption(request == null ? null : request.getOptions(), OpenAiImageConstants.JSON_MODERATION);
        if (StringUtils.isNotBlank(moderation)) {
            String normalizedModeration = moderation.trim().toLowerCase();
            if (!java.util.Set.of("auto", "low").contains(normalizedModeration)) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.impl.open_ai_image_provider_client.5"));
            }
            body.put(OpenAiImageConstants.JSON_MODERATION, normalizedModeration);
        }
        if (ImageEditAssetSupport.isInpainting(request) || ImageEditAssetSupport.isOutpainting(request)) {
            body.put(OpenAiImageConstants.JSON_OUTPUT_FORMAT, OpenAiImageConstants.OUTPUT_FORMAT_PNG);
            body.remove(OpenAiImageConstants.JSON_OUTPUT_COMPRESSION);
        }
        Object effectiveFormat = body.get(OpenAiImageConstants.JSON_OUTPUT_FORMAT);
        if (body.containsKey(OpenAiImageConstants.JSON_OUTPUT_COMPRESSION)
                && (effectiveFormat == null || OpenAiImageConstants.OUTPUT_FORMAT_PNG.equals(effectiveFormat))) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.open_ai_image_provider_client.6"));
        }
        if ("transparent".equalsIgnoreCase(background)
                && OpenAiImageConstants.OUTPUT_FORMAT_JPEG.equals(effectiveFormat)) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.open_ai_image_provider_client.7"));
        }

        if (edit) {
            List<String> effectiveImages = images;
            if (cn.tolim.righthand.application.core.media.provider.ReferenceImageBase64Support.isBase64Enabled(
                    modelConfig)) {
                effectiveImages =
                        cn.tolim.righthand.application.core.media.provider.ReferenceImageBase64Support.toDataUris(
                                images);
                log.info(Messages.get(
                        "log.application_core.media.provider.impl.open_ai_image_provider_client.7",
                        model,
                        effectiveImages.size()));
            }
            List<Map<String, Object>> imageRefs = new ArrayList<>();
            for (String imgUrl : effectiveImages) {
                Map<String, Object> ref = new LinkedHashMap<>();
                ref.put(OpenAiImageConstants.JSON_IMAGE_URL, imgUrl);
                imageRefs.add(ref);
            }
            body.put(OpenAiImageConstants.JSON_IMAGES, imageRefs);
        }
        return body;
    }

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
        return ReferenceImageLimiter.limit(result, modelConfig, OpenAiImageConstants.MAX_REFERENCE_IMAGES, "OpenAI");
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

    private int resolveImageCount(MediaImageGenerateRequest request, AiModelConfigVo modelConfig) {
        Integer n = request == null ? null : request.getExpectedImageCount();
        int count = (n == null || n < 1) ? 1 : n;
        Integer configuredMax = modelConfig == null ? null : modelConfig.getMaxOutputCount();
        if (configuredMax != null && configuredMax > 0) {
            if (count > configuredMax) {
                log.info(Messages.get(
                        "log.application_core.media.provider.impl.open_ai_image_provider_client.8",
                        configuredMax,
                        count));
                throw new ServiceException(Messages.get(
                        "error.application_core.media.provider.impl.configurable_async_image_provider_client.7"));
            }
        }
        if (count > OpenAiImageConstants.MAX_IMAGE_COUNT) {
            log.info(Messages.get(
                    "log.application_core.media.provider.impl.open_ai_image_provider_client.9",
                    OpenAiImageConstants.MAX_IMAGE_COUNT,
                    count));
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.configurable_async_image_provider_client.7"));
        }
        return count;
    }

    public static String resolveSize(String model, MediaImageGenerateRequest request) {
        if (request == null) {
            return OpenAiImageConstants.DEFAULT_IMAGE_SIZE;
        }
        Map<String, Object> options = request.getOptions();
        String optSize = getStringOption(options, "size");
        String ratio = getStringOption(options, "aspect_ratio");
        if (StringUtils.isBlank(ratio)) {
            ratio = getStringOption(options, "aspectRatio");
        }
        if (ImageEditAssetSupport.isOutpainting(request)) {
            String target = request.getTargetWidth() + "x" + request.getTargetHeight();
            String explicit = normalizeSize(optSize);
            if (StringUtils.isNotBlank(optSize) && explicit == null) {
                throw new ServiceException(Messages.get("error.application_core.billing.enums.billing_constants.1"));
            }
            if (explicit != null && !target.equals(explicit)) {
                throw new ServiceException(Messages.get(
                        "error.application_core.generation.service.impl.generic_generation_facade_impl.36"));
            }
            if (explicit == null) {
                explicit = normalizeSize(request.getSize());
                if (StringUtils.isNotBlank(request.getSize()) && explicit == null) {
                    throw new ServiceException(
                            Messages.get("error.application_core.billing.enums.billing_constants.1"));
                }
            }
            if (StringUtils.isNotBlank(ratio) && !matchesAspectRatio(target, ratio)) {
                throw new ServiceException(Messages.get(
                        "error.application_core.generation.service.impl.generic_generation_facade_impl.37"));
            }
            return explicit != null ? explicit : target;
        }
        String byRatio = sizeFromAspectRatio(ratio);
        String normalized = normalizeSize(optSize);
        if ((isGpt25(model) || isGpt26(model))
                && StringUtils.isNotBlank(optSize)
                && !"auto".equalsIgnoreCase(optSize.trim())
                && normalized == null) {
            throw new ServiceException(Messages.get("error.application_core.billing.enums.billing_constants.1"));
        }
        if (normalized == null) {
            normalized = normalizeSize(request.getSize());
            if ((isGpt25(model) || isGpt26(model))
                    && StringUtils.isNotBlank(request.getSize())
                    && !"auto".equalsIgnoreCase(request.getSize().trim())
                    && normalized == null) {
                throw new ServiceException(Messages.get("error.application_core.billing.enums.billing_constants.1"));
            }
        }
        if (byRatio != null) {
            return normalized != null && matchesAspectRatio(normalized, ratio) ? normalized : byRatio;
        }
        if ((StringUtils.isNotBlank(optSize) && "auto".equalsIgnoreCase(optSize.trim()))
                || (StringUtils.isBlank(optSize)
                        && StringUtils.isNotBlank(request.getSize())
                        && "auto".equalsIgnoreCase(request.getSize().trim()))) {
            return "auto";
        }
        if (normalized != null) {
            return normalized;
        }
        return OpenAiImageConstants.DEFAULT_IMAGE_SIZE;
    }

    private static boolean matchesAspectRatio(String size, String ratio) {
        if (StringUtils.isBlank(size) || StringUtils.isBlank(ratio)) {
            return false;
        }
        String[] dims = size.split("x");
        String[] ratioParts = ratio.trim().split(":");
        if (dims.length != 2 || ratioParts.length != 2) {
            return false;
        }
        try {
            double actual = Double.parseDouble(dims[0]) / Double.parseDouble(dims[1]);
            double expected = Double.parseDouble(ratioParts[0]) / Double.parseDouble(ratioParts[1]);
            return Math.abs(actual - expected) <= 0.01D;
        } catch (NumberFormatException | ArithmeticException ex) {
            return false;
        }
    }

    private static String normalizeSize(String size) {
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

    private static String sizeFromAspectRatio(String ratio) {
        if (StringUtils.isBlank(ratio)) {
            return null;
        }
        switch (ratio.trim()) {
            case "1:1":
                return "1024x1024";
            case "3:2":
                return "1536x1024";
            case "2:3":
                return "1024x1536";
            case "16:9":
                return "1536x864";
            case "9:16":
                return "864x1536";
            default:
                return null;
        }
    }

    private ProviderSubmitResult parseImageResponse(
            String respBody, String model, String outputFormat, MediaImageGenerateRequest request) throws Exception {
        if (StringUtils.isBlank(respBody)) {
            log.error(Messages.get("log.application_core.media.provider.impl.open_ai_image_provider_client.10", model));
            return ProviderSubmitResult.builder()
                    .rawResponse(OpenAiImageConstants.ERROR_NO_IMAGE)
                    .build();
        }
        JsonNode root = MAPPER.readTree(respBody);

        JsonNode errorNode = root.path(OpenAiImageConstants.JSON_ERROR);
        if (errorNode.isObject() && !errorNode.isNull()) {
            String errMsg = errorNode.path(OpenAiImageConstants.JSON_MESSAGE).asText("未知错误");
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.open_ai_image_provider_client.11", model, errMsg));
            JsonNode outputs = root.path(OpenAiImageConstants.JSON_DATA);
            if (outputs.isArray() && !outputs.isEmpty())
                return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.unknownResponse(
                        Messages.get("error.application_core.media.provider.impl.agnes_image_provider_client.4"));
            return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.reportedFailure(
                    respBody, model);
        }

        JsonNode data = root.path(OpenAiImageConstants.JSON_DATA);
        if (!data.isArray() || data.isEmpty()) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.open_ai_image_provider_client.12",
                    model,
                    respBody.length()));
            return ProviderSubmitResult.builder()
                    .rawResponse(OpenAiImageConstants.ERROR_NO_IMAGE)
                    .build();
        }

        List<String> ossUrls = new ArrayList<>();
        List<String> directUrls = new ArrayList<>();
        boolean requiresPostProcess =
                ImageEditAssetSupport.isInpainting(request) || ImageEditAssetSupport.isOutpainting(request);
        String persistedFormat = requiresPostProcess
                ? OpenAiImageConstants.OUTPUT_FORMAT_PNG
                : root.path("output_format").asText(outputFormat);
        for (JsonNode item : data) {
            String b64 = item.path(OpenAiImageConstants.JSON_B64).asText(null);
            if (StringUtils.isNotBlank(b64)) {
                String ossUrl = uploadBase64ToOss(b64, persistedFormat, request);
                if (StringUtils.isNotBlank(ossUrl)) {
                    if (requiresPostProcess) directUrls.add(ossUrl);
                    else ossUrls.add(ossUrl);
                }
                continue;
            }
            String directUrl = item.path(OpenAiImageConstants.JSON_URL).asText(null);
            if (StringUtils.isNotBlank(directUrl)) {
                directUrls.add(directUrl);
            }
        }

        Map<String, Object> usage = parseUsage(root);
        if (MiniMaxH3ImageOptions.matches(model)) {
            int delivered = ossUrls.size() + directUrls.size();
            List<JsonNode> successful = new ArrayList<>();
            data.forEach(item -> {
                if (StringUtils.isNotBlank(item.path("url").asText(null))
                        || StringUtils.isNotBlank(item.path("b64_json").asText(null))) successful.add(item);
            });
            if (delivered == successful.size() && delivered > 0) {
                var areas = successful.stream()
                        .map(item -> MiniMaxH3ImageOptions.deliveredPixels(
                                item.path("size").asText(null)))
                        .toList();
                if (!areas.contains(null)) {
                    usage.put(
                            MiniMaxH3ImageOptions.DELIVERED_IMAGE_PIXELS,
                            areas.stream().mapToLong(Long::longValue).min().orElseThrow());
                }
            }
        }

        if (!ossUrls.isEmpty()) {
            log.info(Messages.get(
                    "log.application_core.media.provider.impl.open_ai_image_provider_client.13",
                    model,
                    ossUrls.size(),
                    usage.get("input_tokens"),
                    usage.get("output_tokens")));
            return ProviderSubmitResult.builder()
                    .ossUrl(ossUrls.get(0))
                    .resultUrls(ossUrls)
                    .resultCount(ossUrls.size())
                    .usage(usage)
                    .rawResponse(StringUtils.abbreviate(respBody, OpenAiImageConstants.LOG_RESPONSE_SNIPPET_MAX))
                    .build();
        }
        if (!directUrls.isEmpty()) {
            log.info(Messages.get(
                    "log.application_core.media.provider.impl.open_ai_image_provider_client.14",
                    model,
                    directUrls.size(),
                    usage.get("input_tokens"),
                    usage.get("output_tokens")));
            return ProviderSubmitResult.builder()
                    .directUrl(directUrls.get(0))
                    .resultUrls(directUrls)
                    .resultCount(directUrls.size())
                    .usage(usage)
                    .rawResponse(StringUtils.abbreviate(respBody, OpenAiImageConstants.LOG_RESPONSE_SNIPPET_MAX))
                    .build();
        }

        log.error(Messages.get(
                "log.application_core.media.provider.impl.open_ai_image_provider_client.15", model, respBody.length()));
        return ProviderSubmitResult.builder()
                .rawResponse(OpenAiImageConstants.ERROR_NO_IMAGE)
                .build();
    }

    private Map<String, Object> parseUsage(JsonNode root) {
        Map<String, Object> usage = new LinkedHashMap<>();
        JsonNode meta = root.path("usage");
        if (meta.isMissingNode() || meta.isNull()) {
            return usage;
        }
        int inputTokens = meta.path("input_tokens").asInt(0);
        int outputTokens = meta.path("output_tokens").asInt(0);
        int totalTokens = meta.path("total_tokens").asInt(0);
        if (totalTokens <= 0) {
            totalTokens = inputTokens + outputTokens;
        }
        usage.put("input_tokens", inputTokens);
        usage.put("output_tokens", outputTokens);
        usage.put("total_tokens", totalTokens);
        JsonNode inputDetails = meta.path("input_tokens_details");
        if (inputDetails.path("text_tokens").isIntegralNumber()
                && inputDetails.path("image_tokens").isIntegralNumber()) {
            usage.put(
                    "image_request_text_tokens",
                    inputDetails.path("text_tokens").asInt());
            usage.put(
                    "image_request_image_tokens",
                    inputDetails.path("image_tokens").asInt());
        }
        usage.put("prompt_tokens", inputTokens);
        usage.put("completion_tokens", outputTokens);
        return usage;
    }

    private String uploadBase64ToOss(String base64Data, String outputFormat, MediaImageGenerateRequest request) {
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
            String suffix = OpenAiImageConstants.IMAGE_SUFFIX_PNG;
            String contentType = OpenAiImageConstants.IMAGE_CONTENT_TYPE_PNG;
            if (StringUtils.isNotBlank(outputFormat)) {
                String fmt = outputFormat.trim().toLowerCase();
                if (OpenAiImageConstants.OUTPUT_FORMAT_JPEG.equals(fmt)
                        || OpenAiImageConstants.OUTPUT_FORMAT_JPG.equals(fmt)) {
                    suffix = OpenAiImageConstants.IMAGE_SUFFIX_JPG;
                    contentType = OpenAiImageConstants.IMAGE_CONTENT_TYPE_JPEG;
                } else if (OpenAiImageConstants.OUTPUT_FORMAT_WEBP.equals(fmt)) {
                    suffix = OpenAiImageConstants.IMAGE_SUFFIX_WEBP;
                    contentType = OpenAiImageConstants.IMAGE_CONTENT_TYPE_WEBP;
                }
            }
            UploadResult uploadResult = OssFactory.instance().uploadSuffix(imageBytes, suffix, contentType);
            return uploadResult.getUrl();
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.media.provider.impl.open_ai_image_provider_client.16",
                            e.getMessage()),
                    e);
            return null;
        }
    }

    private record HttpReply(int status, String body) {}

    private HttpReply doPost(
            String url,
            String apiKey,
            String authHeader,
            String authPrefix,
            String json,
            int timeoutMs,
            boolean stream,
            int count,
            boolean edit)
            throws java.io.IOException, InterruptedException {
        String headerName = StringUtils.isNotBlank(authHeader) ? authHeader : HttpConstants.HEADER_AUTHORIZATION;
        String prefix = authPrefix != null ? authPrefix : HttpConstants.AUTH_BEARER_PREFIX;
        var request = java.net.http.HttpRequest.newBuilder(java.net.URI.create(url))
                .header(headerName, prefix + apiKey)
                .header(HttpConstants.HEADER_CONTENT_TYPE, HttpConstants.CONTENT_TYPE_JSON)
                .POST(java.net.http.HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                .timeout(java.time.Duration.ofMillis(timeoutMs))
                .build();
        return readReply(request, stream, count, edit);
    }

    private HttpReply readReply(java.net.http.HttpRequest request, boolean stream, int count, boolean edit)
            throws java.io.IOException, InterruptedException {
        if (stream) {
            var response = cn.tolim.righthand.application.core.media.provider.TextExecutionTransportScope.send(
                    HTTP_CLIENT, request, BoundedResponseBody.inputStreamOrError(65_536));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                return new HttpReply(
                        response.statusCode(),
                        BoundedResponseBody.requireRead(response.body()).body());
            }
            try (var body = BoundedResponseBody.requireInputStream(response.body())) {
                String contentType =
                        response.headers().firstValue("Content-Type").orElse("");
                if (contentType.toLowerCase(java.util.Locale.ROOT).startsWith("text/event-stream")) {
                    String result = MiniMaxH3ImageStream.read(body, count, edit);
                    log.info(Messages.get(
                            "log.application_core.media.provider.impl.open_ai_image_provider_client.17", edit, count));
                    return new HttpReply(response.statusCode(), result);
                }
                byte[] bytes = body.readNBytes(1_048_577);
                if (bytes.length > 1_048_576)
                    throw new java.io.IOException(
                            Messages.get("error.application_core.media.provider.impl.open_ai_image_provider_client.8"));
                return new HttpReply(response.statusCode(), new String(bytes, StandardCharsets.UTF_8));
            }
        }
        var response = cn.tolim.righthand.application.core.media.provider.TextExecutionTransportScope.send(
                HTTP_CLIENT, request, java.net.http.HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        return new HttpReply(response.statusCode(), response.body());
    }

    private void validateGpt25Size(String model, String size) {
        if ((!isGpt25(model) && !isGpt26(model)) || StringUtils.isBlank(size) || "auto".equalsIgnoreCase(size)) return;
        String[] parts = size.split("x");
        if (parts.length != 2)
            throw new ServiceException(Messages.get("error.application_core.billing.enums.billing_constants.1"));
        try {
            int width = Integer.parseInt(parts[0]);
            int height = Integer.parseInt(parts[1]);
            long pixels = (long) width * height;
            double ratio = (double) width / height;
            if (width <= 0
                    || height <= 0
                    || width % 16 != 0
                    || height % 16 != 0
                    || width > 3840
                    || height > 3840
                    || pixels < 655_360L
                    || pixels > 8_294_400L
                    || ratio < 1D / 3D
                    || ratio > 3D) {
                throw new ServiceException(Messages.get("error.application_core.billing.enums.billing_constants.1"));
            }
        } catch (NumberFormatException ex) {
            throw new ServiceException(Messages.get("error.application_core.billing.enums.billing_constants.1"));
        }
    }

    private void validateGpt25Quality(String model, String quality) {
        if ((!isGpt25(model) && !isGpt26(model)) || StringUtils.isBlank(quality)) return;
        String normalized = quality.trim().toLowerCase();
        if (!java.util.Set.of("auto", "low", "medium", "high", "xhigh", "max").contains(normalized)) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.open_ai_image_provider_client.9"));
        }
    }

    private static boolean isGpt25(String model) {
        return model != null && model.toLowerCase().contains("gpt-image-2.5");
    }

    private static boolean isGpt26(String model) {
        return "gpt-image-2.6-flare".equalsIgnoreCase(model) || "gpt-image-2.6-sunburst".equalsIgnoreCase(model);
    }

    private boolean useMultipartEdits(AiModelConfigVo modelConfig, String model) {
        if (isGpt25(model) || isGpt26(model)) return true;
        if (modelConfig == null || StringUtils.isBlank(modelConfig.getCapabilityJson())) return false;
        try {
            return MAPPER.readTree(modelConfig.getCapabilityJson())
                    .path("openAiMultipartEdits")
                    .asBoolean(false);
        } catch (Exception ex) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.dashscope_image_provider_client.4"));
        }
    }

    private HttpReply doMultipart(
            String url,
            String apiKey,
            String authHeader,
            String authPrefix,
            Map<String, Object> body,
            List<String> images,
            MediaImageGenerateRequest request,
            int timeoutMs,
            boolean stream,
            int count)
            throws Exception {
        String boundary = "----right-hand-image-" + UUID.randomUUID().toString().replace("-", "");
        Path multipartFile = null;
        try {
            java.net.http.HttpRequest httpRequest;
            try {
                multipartFile = Files.createTempFile(
                        cn.tolim.righthand.communal.config.RightHandAppConfig.getTemporaryDirectory(),
                        "right-hand-openai-image-",
                        ".multipart");
                try (OutputStream fileOutput = new BufferedOutputStream(Files.newOutputStream(
                                multipartFile, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE));
                        LimitedOutputStream output = new LimitedOutputStream(fileOutput, MAX_MULTIPART_BYTES)) {
                    for (Map.Entry<String, Object> entry : body.entrySet()) {
                        if (OpenAiImageConstants.JSON_IMAGES.equals(entry.getKey())
                                || entry.getValue() == null
                                || entry.getValue() instanceof Map<?, ?>
                                || entry.getValue() instanceof List<?>) continue;
                        writePart(output, boundary, entry.getKey(), String.valueOf(entry.getValue()));
                    }
                    if (ImageEditAssetSupport.isOutpainting(request)) {
                        ImageEditAssetSupport.OpenAiExpandPayload payload =
                                ImageEditAssetSupport.prepareOpenAiExpand(request);
                        writeFile(output, boundary, "image[]", "image.png", "image/png", payload.image());
                        writeFile(output, boundary, "mask", "mask.png", "image/png", payload.mask());
                    } else {
                        int index = 0;
                        java.awt.image.BufferedImage primaryImage = null;
                        for (String image : images) {
                            ImageEditAssetSupport.BinaryImage binary =
                                    ImageEditAssetSupport.readRequestReference(request, image, "参考图");
                            if (primaryImage == null) primaryImage = binary.image();
                            writeImageFile(
                                    output, boundary, "image[]", "image-" + (++index) + ".png", binary.image(), image);
                        }
                        if (ImageEditAssetSupport.isInpainting(request)) {
                            if (primaryImage == null)
                                throw new ServiceException(Messages.get(
                                        "error.application_core.media.provider.impl.open_ai_image_provider_client.10"));
                            writeFile(
                                    output,
                                    boundary,
                                    "mask",
                                    "mask.png",
                                    "image/png",
                                    ImageEditAssetSupport.toOpenAiMask(request, primaryImage));
                        }
                    }
                    output.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
                }
                String headerName =
                        StringUtils.isNotBlank(authHeader) ? authHeader : HttpConstants.HEADER_AUTHORIZATION;
                String prefix = authPrefix != null ? authPrefix : HttpConstants.AUTH_BEARER_PREFIX;
                httpRequest = java.net.http.HttpRequest.newBuilder(java.net.URI.create(url))
                        .header(headerName, prefix + apiKey)
                        .header(HttpConstants.HEADER_CONTENT_TYPE, "multipart/form-data; boundary=" + boundary)
                        .POST(java.net.http.HttpRequest.BodyPublishers.ofFile(multipartFile))
                        .timeout(java.time.Duration.ofMillis(timeoutMs))
                        .build();
            } catch (Exception preparationFailure) {
                throw new MultipartPreparationException(preparationFailure);
            }
            return readReply(httpRequest, stream, count, true);
        } finally {
            try {
                if (multipartFile != null) Files.deleteIfExists(multipartFile);
            } catch (Exception cleanupFailure) {
                log.warn(Messages.get(
                        "log.application_core.media.provider.impl.open_ai_image_provider_client.18",
                        multipartFile == null ? null : multipartFile.getFileName()));
            }
        }
    }

    private static final class MultipartPreparationException extends Exception {
        private MultipartPreparationException(Exception cause) {
            super(cause);
        }
    }

    private void writePart(OutputStream output, String boundary, String name, String value) throws Exception {
        output.write(
                ("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n" + value + "\r\n")
                        .getBytes(StandardCharsets.UTF_8));
    }

    private void writeFile(
            OutputStream output, String boundary, String name, String filename, String contentType, byte[] bytes)
            throws Exception {
        if (bytes == null || bytes.length == 0 || bytes.length > ImageEditAssetSupport.MAX_INPUT_BYTES) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.open_ai_image_provider_client.11"));
        }
        output.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name
                        + "\"; filename=\"" + filename + "\"\r\nContent-Type: " + contentType
                        + "\r\n\r\n")
                .getBytes(StandardCharsets.UTF_8));
        output.write(bytes);
        output.write("\r\n".getBytes(StandardCharsets.UTF_8));
    }

    private void writeImageFile(
            OutputStream output,
            String boundary,
            String name,
            String filename,
            java.awt.image.BufferedImage image,
            String source)
            throws Exception {
        output.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"; filename=\""
                        + filename + "\"\r\nContent-Type: image/png\r\n\r\n")
                .getBytes(StandardCharsets.UTF_8));
        var digest = java.security.MessageDigest.getInstance("SHA-256");
        LimitedOutputStream imageOutput = new LimitedOutputStream(
                new java.security.DigestOutputStream(output, digest), ImageEditAssetSupport.MAX_INPUT_BYTES);
        if (!ManagedImageIO.write(image, "png", imageOutput))
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.image_edit_asset_support.23"));
        imageOutput.flush();
        var scope = cn.tolim.righthand.application.core.media.provider.ImageInputExecutionScope.current();
        if (scope != null)
            scope.recordDelivery(
                    source,
                    "MULTIPART",
                    java.util.HexFormat.of().formatHex(digest.digest()),
                    image.getWidth(),
                    image.getHeight());
        output.write("\r\n".getBytes(StandardCharsets.UTF_8));
    }

    private static final class LimitedOutputStream extends FilterOutputStream {
        private final long limit;
        private long written;

        private LimitedOutputStream(OutputStream output, long limit) {
            super(output);
            this.limit = limit;
        }

        @Override
        public void write(int value) throws java.io.IOException {
            ensureCapacity(1);
            out.write(value);
            written++;
        }

        @Override
        public void write(byte[] bytes, int offset, int length) throws java.io.IOException {
            ensureCapacity(length);
            out.write(bytes, offset, length);
            written += length;
        }

        private void ensureCapacity(int length) {
            if (length < 0 || written + length > limit) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.impl.open_ai_image_provider_client.12"));
            }
        }
    }

    private Integer getIntegerOption(Map<String, Object> options, String key) {
        if (options == null || options.get(key) == null) return null;
        Object value = options.get(key);
        if (value instanceof Number number) return number.intValue();
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (NumberFormatException ex) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.open_ai_image_provider_client.13"));
        }
    }

    private String resolveEffectiveModel(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
        String resolved =
                ModelCodeResolver.resolveUpstreamModel(modelConfig, request == null ? null : request.getModelName());
        return StringUtils.isNotBlank(resolved) ? resolved : OpenAiImageConstants.DEFAULT_IMAGE_MODEL;
    }

    static String buildApiUrl(AiModelConfigVo modelConfig, boolean edit) {
        if (modelConfig == null) {
            log.warn(Messages.get("log.application_core.media.provider.impl.open_ai_image_provider_client.19"));
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.media.provider.impl.open_ai_image_provider_client.14"));
        }
        String suffix = ProviderEndpointUtils.normalizeSubmitPath(modelConfig.getApiSuffix());
        String operation = edit ? OPERATION_EDITS : OPERATION_GENERATIONS;
        int placeholderIndex = suffix.indexOf(OPERATION_PLACEHOLDER);
        if (placeholderIndex >= 0) {
            if (placeholderIndex != suffix.lastIndexOf(OPERATION_PLACEHOLDER)) {
                log.warn(Messages.get("log.application_core.media.provider.impl.open_ai_image_provider_client.20"));
                throw new IllegalArgumentException(Messages.get(
                        "error.application_core.media.provider.impl.configurable_async_image_provider_client.2"));
            }
            suffix = suffix.replace(OPERATION_PLACEHOLDER, operation);
        } else if (edit && suffix.endsWith('/' + OPERATION_GENERATIONS)) {
            suffix = suffix.substring(0, suffix.length() - OPERATION_GENERATIONS.length()) + OPERATION_EDITS;
        }
        return ProviderEndpointUtils.buildSubmitUrl(modelConfig.getBaseUrl(), suffix);
    }

    private static String getStringOption(Map<String, Object> options, String key) {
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
