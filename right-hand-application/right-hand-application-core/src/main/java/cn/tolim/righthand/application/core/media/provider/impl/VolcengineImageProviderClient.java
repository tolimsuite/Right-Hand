package cn.tolim.righthand.application.core.media.provider.impl;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.constants.VolcengineConstants;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.ImageOutputItem;
import cn.tolim.righthand.application.core.media.provider.ImageProviderClient;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.provider.ReferenceImageLimiter;
import cn.tolim.righthand.application.core.media.provider.ReferencePromptSanitizer;
import cn.tolim.righthand.application.core.media.provider.SubmitTimeoutResolver;
import cn.tolim.righthand.application.core.media.util.Seedream55;
import cn.tolim.righthand.communal.constant.HttpConstants;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.volcengine.ark.runtime.model.images.generation.GenerateImagesRequest;
import com.volcengine.ark.runtime.model.images.generation.ImagesResponse;
import com.volcengine.ark.runtime.model.images.generation.ResponseFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class VolcengineImageProviderClient implements ImageProviderClient {
    private static final java.net.http.HttpClient HTTP_CLIENT = java.net.http.HttpClient.newBuilder()
            .version(java.net.http.HttpClient.Version.HTTP_1_1)
            .connectTimeout(java.time.Duration.ofSeconds(30))
            .build();

    @Override
    public boolean usesSynchronousExecution(AiModelConfigVo modelConfig) {
        return true;
    }

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
            .addMixIn(GenerateImagesRequest.SequentialImageGenerationOptions.class, SequentialOptionsJson.class);

    private abstract static class SequentialOptionsJson {
        @JsonProperty(VolcengineConstants.JSON_MAX_IMAGES)
        abstract Integer getMaxImages();
    }

    private static final int DEFAULT_MAX_REFERENCE_IMAGES = 10;
    private static final String LAYER_CAPABILITY = "image_layer_decomposition";
    private static final String LAYER_MODEL = "doubao-seedream-5-0-pro-260628";
    private static final java.util.regex.Pattern SINGLE_OUTPUT_MODEL = java.util.regex.Pattern.compile(
            "^(?:doubao-)?seedream[-.](?:5[-.]0[-.](?:pro|flash)|5[-.]5)(?:$|[-.])",
            java.util.regex.Pattern.CASE_INSENSITIVE);

    private static final Map<String, String> SEEDREAM_1K_SIZES = createSeedream1KSizes();
    private static final Map<String, String> SEEDREAM_2K_SIZES = createSeedream2KSizes();

    @Override
    public InputDelivery inputDelivery(AiModelConfigVo config, MediaImageGenerateRequest request) {
        return cn.tolim.righthand.application.core.media.provider.ReferenceImageBase64Support.isBase64Enabled(config)
                ? InputDelivery.INLINE
                : InputDelivery.URL;
    }

    @Override
    public String protocol() {
        return VolcengineConstants.PROTOCOL_SEEDREAM_IMAGE;
    }

    @Override
    public Integer fallbackMaxReferenceImages(AiModelConfigVo modelConfig) {
        return DEFAULT_MAX_REFERENCE_IMAGES;
    }

    @Override
    public boolean supportsProviderCode(String providerCode) {
        return providerCode != null && VolcengineConstants.PROVIDER_CODE.equalsIgnoreCase(providerCode.trim());
    }

    @Override
    public void validateRequest(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
        boolean seedream55 = modelConfig != null && Seedream55.matches(modelConfig.getModelCode());
        if (seedream55) {
            Seedream55.validate(request);
        }
        if (!isLayerRequest(request)) return;
        if (!seedream55 && (modelConfig == null || !LAYER_MODEL.equals(modelConfig.getModelCode()))) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.volcengine_image_provider_client.1"));
        }
        if (request.getMaskImageUrl() != null || request.getNegativePrompt() != null) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.volcengine_image_provider_client.2"));
        }
        String size = request.getSize();
        if (size != null && !List.of("auto", "1K", "1.5K", "2K").contains(size)) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.volcengine_image_provider_client.3"));
        }
        if (!seedream55 && request.getExpectedImageCount() != null && request.getExpectedImageCount() != 17) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.13"));
        }
        Map<String, Object> options = request.getOptions();
        if (options != null
                && options.keySet().stream()
                        .anyMatch(key -> Set.of(
                                        "images",
                                        "layer_decomposition",
                                        "sequential_image_generation",
                                        "aspectRatio",
                                        "aspect_ratio",
                                        "background")
                                .contains(key))) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.volcengine_image_provider_client.4"));
        }
        if (resolveSeedreamImageInputs(request, modelConfig).size() != 1) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.volcengine_image_provider_client.5"));
        }
    }

    private static boolean isLayerRequest(MediaImageGenerateRequest request) {
        return request != null && LAYER_CAPABILITY.equals(request.getCapabilityCode());
    }

    @Override
    public ProviderSubmitResult submit(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
        ReferencePromptSanitizer.sanitizeInPlace(
                request, ReferenceImageLimiter.resolveMax(modelConfig, DEFAULT_MAX_REFERENCE_IMAGES));
        int timeoutSeconds =
                SubmitTimeoutResolver.resolveMs(modelConfig, VolcengineConstants.HTTP_TIMEOUT_SECONDS * 1000) / 1000;
        String effectiveModel = resolveEffectiveModel(modelConfig, isLayerRequest(request) ? null : request);
        validateRequest(modelConfig, request);
        boolean seedream55 = Seedream55.matches(modelConfig.getModelCode());

        log.info(Messages.get(
                "log.application_core.media.provider.impl.volcengine_image_provider_client.1",
                effectiveModel,
                StringUtils.length(request.getPrompt())));

        ImagesResponse response;
        String raw;
        try {
            String body = buildRequestBody(modelConfig, request, effectiveModel);
            HttpResult httpResponse =
                    doPost(buildSubmitUrl(modelConfig), modelConfig.getApiKey(), body, timeoutSeconds);
            raw = httpResponse.body();
            if (httpResponse.statusCode() < 200 || httpResponse.statusCode() >= 300) {
                log.error(Messages.get(
                        "log.application_core.media.provider.impl.volcengine_image_provider_client.2",
                        effectiveModel,
                        httpResponse.statusCode(),
                        StringUtils.length(raw)));
                return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.httpResponse(
                        httpResponse.statusCode(), raw, effectiveModel);
            }
            response = OBJECT_MAPPER.readValue(raw, ImagesResponse.class);
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.media.provider.impl.volcengine_image_provider_client.3",
                            effectiveModel),
                    e);
            return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.unknownResponse(
                    e.getMessage());
        }
        List<String> resultUrls = new ArrayList<>();
        if (response.getData() != null) {
            for (var item : response.getData()) {
                if (item != null && StringUtils.isNotBlank(item.getUrl())) {
                    resultUrls.add(item.getUrl());
                }
            }
        }
        String directUrl = resultUrls.isEmpty() ? null : resultUrls.get(0);

        List<ImageOutputItem> imageOutputs = null;
        Map<String, Object> usage = null;
        boolean layer = isLayerRequest(request);
        if ((layer || seedream55) && directUrl != null) {
            try {
                JsonNode responseBody = OBJECT_MAPPER.readTree(raw);
                imageOutputs = readImageOutputs(responseBody, layer);
                JsonNode inputImages = responseBody.at("/usage/input_images");
                if (seedream55
                        && inputImages.isIntegralNumber()
                        && inputImages.canConvertToInt()
                        && inputImages.intValue() >= 0) {
                    usage = Map.of("actualInputImageCount", inputImages.intValue());
                }
                int maximum = layer ? (seedream55 ? Seedream55.layerCount(request) : 17) : 1;
                if (imageOutputs.isEmpty() || imageOutputs.size() > maximum) {
                    throw new IllegalArgumentException(Messages.get(
                            "error.application_core.media.provider.impl.volcengine_image_provider_client.6"));
                }
                resultUrls = imageOutputs.stream().map(ImageOutputItem::getUrl).toList();
                directUrl = resultUrls.get(0);
            } catch (Exception invalid) {
                log.error(
                        Messages.get(
                                "log.application_core.media.provider.impl.volcengine_image_provider_client.4",
                                effectiveModel),
                        invalid);
                return ProviderSubmitResult.builder()
                        .rawResponse(Messages.get(
                                "error.application_core.media.provider.impl.volcengine_image_provider_client.11"))
                        .build();
            }
        }

        if (StringUtils.isBlank(directUrl) && response.getError() != null) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.volcengine_image_provider_client.5",
                    response.getError()));
            return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.reportedFailure(
                    raw, effectiveModel);
        }

        return ProviderSubmitResult.builder()
                .directUrl(directUrl)
                .resultUrls(resultUrls)
                .imageOutputs(imageOutputs)
                .usage(usage)
                .resultCount(resultUrls.isEmpty() ? null : resultUrls.size())
                .rawResponse(raw)
                .build();
    }

    String buildRequestBody(AiModelConfigVo config, MediaImageGenerateRequest request, String model) throws Exception {
        boolean seedream55 = Seedream55.matches(config.getModelCode());
        boolean singleOutput = isSingleOutputModel(model) || isSingleOutputModel(config.getModelCode());
        GenerateImagesRequest generateRequest = buildRequest(model, request, config, singleOutput);
        String body = cn.tolim.righthand.application.core.model.definition.ModelConfiguredRequestBody.applyJson(
                config, OBJECT_MAPPER.writeValueAsString(generateRequest), request);
        boolean layer = isLayerRequest(request);
        if (!layer && !singleOutput) return body;

        ObjectNode imageBody = (ObjectNode) OBJECT_MAPPER.readTree(body);
        imageBody.remove(List.of(
                VolcengineConstants.JSON_SEQUENTIAL_IMAGE_GENERATION,
                VolcengineConstants.JSON_SEQUENTIAL_IMAGE_GENERATION_OPTIONS));
        if (layer) {
            imageBody.retain("model", "prompt", "image", "response_format", "watermark");
            JsonNode image = imageBody.path("image");
            if (image.isArray() && image.size() == 1) imageBody.set("image", image.get(0));
            imageBody.put("layer_decomposition", true);
            imageBody.put("size", StringUtils.defaultIfBlank(request.getSize(), seedream55 ? "auto" : "1.5K"));
            imageBody.put("output_format", seedream55 ? Seedream55.outputFormat(request) : "png");
            if (StringUtils.isBlank(request.getPrompt())) imageBody.remove("prompt");
            if (seedream55) {
                imageBody
                        .putObject("layer_decomposition_options")
                        .put("max_images", Seedream55.layerCount(request))
                        .put("text_recognition", Seedream55.textRecognition(request));
            }
        }
        if (seedream55) {
            if (Seedream55.options(request).containsKey("watermark")) {
                imageBody.put(
                        "watermark",
                        !Boolean.FALSE.equals(Seedream55.options(request).get("watermark")));
            }
            if (!layer) {
                imageBody.remove(List.of("stream", "seed", "guidance_scale", "optimize_prompt_options"));
                imageBody.put("output_format", Seedream55.outputFormat(request));
                imageBody.put("background", Seedream55.background(request));
                imageBody.putObject("optimize_prompt_options").put("mode", "standard");
                imageBody.put("size", Seedream55.generationSize(request));
            }
        }
        return OBJECT_MAPPER.writeValueAsString(imageBody);
    }

    static List<ImageOutputItem> readImageOutputs(JsonNode response, boolean layer) {
        JsonNode data = response.path("data");
        if (!data.isArray())
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.media.provider.impl.volcengine_image_provider_client.7"));
        List<ImageOutputItem> outputs = new ArrayList<>();
        for (JsonNode item : data) {
            if (!item.isObject() || item.path("url").asText("").isBlank()) {
                throw new IllegalArgumentException(
                        Messages.get("error.application_core.media.provider.impl.volcengine_image_provider_client.8"));
            }
            ImageOutputItem output = new ImageOutputItem();
            output.setUrl(item.path("url").asText());
            if (item.has("z_index") && item.path("z_index").canConvertToInt())
                output.setZIndex(item.path("z_index").asInt());
            JsonNode size = item.path("size");
            if (size.isTextual()) {
                String[] dimensions = size.asText().split("[xX×]");
                if (dimensions.length == 2) {
                    output.setWidth(Integer.parseInt(dimensions[0].trim()));
                    output.setHeight(Integer.parseInt(dimensions[1].trim()));
                }
            } else if (size.isObject()) {
                if (size.path("width").canConvertToInt())
                    output.setWidth(size.path("width").asInt());
                if (size.path("height").canConvertToInt())
                    output.setHeight(size.path("height").asInt());
            }
            if (output.getWidth() == null
                    || output.getHeight() == null
                    || output.getWidth() <= 0
                    || output.getHeight() <= 0) {
                throw new IllegalArgumentException(
                        Messages.get("error.application_core.media.provider.impl.volcengine_image_provider_client.9"));
            }
            output.setName(item.path("name").asText(null));
            output.setDescription(item.path("description").asText(null));
            output.setOutputFormat(item.path("output_format").asText(null));
            output.setBackground(item.path("background").asText(null));
            if (item.path("bounding_box").isObject()) {
                output.setBoundingBox(OBJECT_MAPPER.convertValue(item.path("bounding_box"), Map.class));
            }
            if (item.path("text_recognition").isObject()) {
                output.setTextRecognition(OBJECT_MAPPER.convertValue(item.path("text_recognition"), Map.class));
            }
            outputs.add(output);
        }
        if (!layer) return outputs;
        outputs.sort(java.util.Comparator.comparing(
                ImageOutputItem::getZIndex, java.util.Comparator.nullsLast(Integer::compareTo)));
        for (int index = 0; index < outputs.size(); index++) {
            if (outputs.get(index).getZIndex() == null || outputs.get(index).getZIndex() != index) {
                throw new IllegalArgumentException(
                        Messages.get("error.application_core.media.provider.impl.volcengine_image_provider_client.10"));
            }
        }
        return outputs;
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

    private GenerateImagesRequest buildRequest(
            String model, MediaImageGenerateRequest request, AiModelConfigVo modelConfig, boolean singleOutput) {
        List<String> imageInputs = resolveSeedreamImageInputs(request, modelConfig);
        if (cn.tolim.righthand.application.core.media.provider.ReferenceImageBase64Support.isBase64Enabled(modelConfig)
                && !imageInputs.isEmpty()) {
            imageInputs = cn.tolim.righthand.application.core.media.provider.ReferenceImageBase64Support.toDataUris(
                    imageInputs);
            log.info(Messages.get(
                    "log.application_core.media.provider.impl.volcengine_image_provider_client.6", imageInputs.size()));
        }

        GenerateImagesRequest.Builder builder = GenerateImagesRequest.builder()
                .model(model)
                .prompt(request.getPrompt())
                .size(
                        isLayerRequest(request)
                                ? StringUtils.defaultIfBlank(request.getSize(), "1.5K")
                                : resolveSeedreamSize(request))
                .outputFormat(VolcengineConstants.DEFAULT_OUTPUT_FORMAT)
                .responseFormat(ResponseFormat.Url)
                .stream(VolcengineConstants.DEFAULT_STREAM)
                .watermark(VolcengineConstants.DEFAULT_WATERMARK);

        if (!imageInputs.isEmpty()) {
            if (imageInputs.size() == 1) {
                builder.image(imageInputs.get(0));
            } else {
                builder.image(imageInputs);
            }
        }

        Map<String, Object> options = request.getOptions();
        applyOptions(builder, options, singleOutput);

        if (!singleOutput
                && imageInputs.size() > 1
                && (options == null || !options.containsKey(VolcengineConstants.JSON_SEQUENTIAL_IMAGE_GENERATION))) {
            builder.sequentialImageGeneration("disabled");
        }

        return builder.build();
    }

    private static boolean isSingleOutputModel(String model) {
        return model != null && SINGLE_OUTPUT_MODEL.matcher(model.trim()).find();
    }

    private List<String> resolveSeedreamImageInputs(MediaImageGenerateRequest request, AiModelConfigVo modelConfig) {
        Map<String, Object> options = request == null ? null : request.getOptions();
        List<String> explicitImages = extractNonBlankStringList(options, VolcengineConstants.JSON_IMAGES);
        if (!explicitImages.isEmpty()) {
            return ReferenceImageLimiter.limit(explicitImages, modelConfig, DEFAULT_MAX_REFERENCE_IMAGES, "Volcengine");
        }
        List<String> bizReferenceImages =
                extractNonBlankStringList(options, VolcengineConstants.OPTIONS_REFERENCE_IMAGES);
        if (!bizReferenceImages.isEmpty()) {
            return ReferenceImageLimiter.limit(
                    bizReferenceImages, modelConfig, DEFAULT_MAX_REFERENCE_IMAGES, "Volcengine");
        }
        if (request != null && StringUtils.isNotBlank(request.getReferenceImageUrl())) {
            return ReferenceImageLimiter.limit(
                    Collections.singletonList(request.getReferenceImageUrl()),
                    modelConfig,
                    DEFAULT_MAX_REFERENCE_IMAGES,
                    "Volcengine");
        }
        return Collections.emptyList();
    }

    private List<String> extractNonBlankStringList(Map<String, Object> options, String key) {
        if (options == null || key == null || !options.containsKey(key)) {
            return Collections.emptyList();
        }
        Object raw = options.get(key);
        if (!(raw instanceof List<?> rawList)) {
            return Collections.emptyList();
        }
        List<String> out = new ArrayList<>();
        for (Object item : rawList) {
            if (item != null && StringUtils.isNotBlank(String.valueOf(item))) {
                out.add(String.valueOf(item));
            }
        }
        return out;
    }

    private void applyOptions(
            GenerateImagesRequest.Builder builder, Map<String, Object> options, boolean singleOutput) {
        if (options == null || options.isEmpty()) {
            return;
        }

        if (!singleOutput && options.containsKey(VolcengineConstants.JSON_SEQUENTIAL_IMAGE_GENERATION)) {
            builder.sequentialImageGeneration(
                    String.valueOf(options.get(VolcengineConstants.JSON_SEQUENTIAL_IMAGE_GENERATION)));
        }
        if (!singleOutput
                && options.get(VolcengineConstants.JSON_SEQUENTIAL_IMAGE_GENERATION_OPTIONS)
                        instanceof Map<?, ?> seqOpts) {
            GenerateImagesRequest.SequentialImageGenerationOptions opts =
                    new GenerateImagesRequest.SequentialImageGenerationOptions();
            Object maxImages = seqOpts.get(VolcengineConstants.JSON_MAX_IMAGES);
            if (maxImages instanceof Number num) {
                opts.setMaxImages(num.intValue());
            }
            builder.sequentialImageGenerationOptions(opts);
        }

        if (options.containsKey(VolcengineConstants.JSON_WATERMARK)) {
            builder.watermark(Boolean.parseBoolean(String.valueOf(options.get(VolcengineConstants.JSON_WATERMARK))));
        }

        if (options.containsKey(VolcengineConstants.JSON_OUTPUT_FORMAT)) {
            builder.outputFormat(String.valueOf(options.get(VolcengineConstants.JSON_OUTPUT_FORMAT)));
        }

        if (options.get(VolcengineConstants.JSON_SEED) instanceof Number seed) {
            builder.seed(seed.intValue());
        }

        if (options.get(VolcengineConstants.JSON_GUIDANCE_SCALE) instanceof Number gs) {
            builder.guidanceScale(gs.doubleValue());
        }
    }

    private String resolveSeedreamSize(MediaImageGenerateRequest request) {
        Map<String, Object> options = request == null ? null : request.getOptions();
        String size = request == null ? null : request.getSize();
        if (options != null
                && options.get(VolcengineConstants.JSON_SIZE) != null
                && StringUtils.isNotBlank(String.valueOf(options.get(VolcengineConstants.JSON_SIZE)))) {
            size = String.valueOf(options.get(VolcengineConstants.JSON_SIZE)).trim();
        }
        size = StringUtils.defaultIfBlank(size, VolcengineConstants.DEFAULT_IMAGE_SIZE)
                .trim();
        if (size.contains("*")
                || size.contains("×")
                || size.toLowerCase(Locale.ROOT).contains("x")) {
            return size.replace('*', 'x').replace('×', 'x').replace('X', 'x');
        }
        String ratio = readAspectRatio(options);
        if (StringUtils.isBlank(ratio)) {
            return size;
        }
        Map<String, String> table = "1K".equalsIgnoreCase(size)
                ? SEEDREAM_1K_SIZES
                : ("2K".equalsIgnoreCase(size) ? SEEDREAM_2K_SIZES : Collections.emptyMap());
        String explicitSize = table.get(ratio);
        if (StringUtils.isBlank(explicitSize)) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.volcengine_image_provider_client.7", size, ratio));
            return size;
        }
        log.info(Messages.get(
                "log.application_core.media.provider.impl.volcengine_image_provider_client.8",
                size,
                ratio,
                explicitSize));
        return explicitSize;
    }

    private String readAspectRatio(Map<String, Object> options) {
        if (options == null) {
            return null;
        }
        Object value = options.get("aspect_ratio");
        if (value == null) {
            value = options.get("aspectRatio");
        }
        return value == null ? null : StringUtils.trimToNull(String.valueOf(value));
    }

    private static Map<String, String> createSeedream1KSizes() {
        Map<String, String> sizes = new LinkedHashMap<>();
        sizes.put("1:1", "1024x1024");
        sizes.put("4:3", "1152x864");
        sizes.put("3:4", "864x1152");
        sizes.put("16:9", "1424x800");
        sizes.put("9:16", "800x1424");
        sizes.put("3:2", "1248x832");
        sizes.put("2:3", "832x1248");
        sizes.put("21:9", "1568x672");
        return Collections.unmodifiableMap(sizes);
    }

    private static Map<String, String> createSeedream2KSizes() {
        Map<String, String> sizes = new LinkedHashMap<>();
        sizes.put("1:1", "2048x2048");
        sizes.put("4:3", "2368x1776");
        sizes.put("3:4", "1776x2368");
        sizes.put("16:9", "2816x1584");
        sizes.put("9:16", "1584x2816");
        sizes.put("3:2", "2496x1664");
        sizes.put("2:3", "1664x2496");
        sizes.put("21:9", "3136x1344");
        return Collections.unmodifiableMap(sizes);
    }

    static String buildSubmitUrl(AiModelConfigVo modelConfig) {
        if (modelConfig == null) {
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.heart.heart_gateway_connection_service.1"));
        }
        return ProviderEndpointUtils.buildSubmitUrl(modelConfig.getBaseUrl(), modelConfig.getApiSuffix());
    }

    private HttpResult doPost(String url, String apiKey, String body, int timeoutSeconds)
            throws java.io.IOException, InterruptedException {
        if (StringUtils.isBlank(apiKey)) {
            throw cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.notSent(
                    Messages.get("error.application_core.media.provider.impl.volcengine_image_provider_client.12"));
        }
        int timeoutMs = Math.max(timeoutSeconds, 1) * 1000;
        var request = java.net.http.HttpRequest.newBuilder(java.net.URI.create(url))
                .header(HttpConstants.HEADER_AUTHORIZATION, HttpConstants.AUTH_BEARER_PREFIX + apiKey.trim())
                .header(HttpConstants.HEADER_CONTENT_TYPE, HttpConstants.CONTENT_TYPE_JSON)
                .POST(java.net.http.HttpRequest.BodyPublishers.ofString(body, java.nio.charset.StandardCharsets.UTF_8))
                .timeout(java.time.Duration.ofMillis(timeoutMs))
                .build();
        var response = cn.tolim.righthand.application.core.media.provider.TextExecutionTransportScope.send(
                HTTP_CLIENT,
                request,
                java.net.http.HttpResponse.BodyHandlers.ofString(java.nio.charset.StandardCharsets.UTF_8));
        return new HttpResult(response.statusCode(), response.body());
    }

    private String resolveEffectiveModel(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
        String resolved = cn.tolim.righthand.application.core.media.provider.ModelCodeResolver.resolveUpstreamModel(
                modelConfig, request == null ? null : request.getModelName());
        if (StringUtils.isNotBlank(resolved)) {
            return resolved;
        }
        return VolcengineConstants.DEFAULT_IMAGE_MODEL;
    }

    private record HttpResult(int statusCode, String body) {}
}
