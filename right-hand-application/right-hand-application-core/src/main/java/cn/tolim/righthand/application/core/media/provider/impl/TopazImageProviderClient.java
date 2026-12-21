package cn.tolim.righthand.application.core.media.provider.impl;

import cn.hutool.http.ContentType;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.ImageProviderClient;
import cn.tolim.righthand.application.core.media.provider.ModelCodeResolver;
import cn.tolim.righthand.application.core.media.provider.ProviderErrorSanitizer;
import cn.tolim.righthand.application.core.media.provider.ProviderResponseHelper;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.service.VerifiedMediaMetadataService;
import cn.tolim.righthand.application.core.media.util.ModelCapabilityResolver;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.communal.utils.image.ImageUrlValidator;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class TopazImageProviderClient implements ImageProviderClient {
    private static final String PROTOCOL = "topaz-image";
    private static final String PROVIDER = "topaz";
    private static final String DEFAULT_BASE = "https://api.topazlabs.com";
    private static final String STATUS_PATH = "/image/v1/status/%s";
    private static final String DOWNLOAD_PATH = "/image/v1/download/%s";
    private static final Set<String> IMAGE_PATHS = Set.of("/image/v1/enhance/async", "/image/v1/enhance-gen/async");
    private static final Set<String> ALLOWED_OPTIONS =
            Set.of("referenceImages", "images", "providerParameters", "n", "force_single");
    private static final Pattern SIZE = Pattern.compile("^(\\d{1,5})[xX*×](\\d{1,5})$");
    private static final int HTTP_TIMEOUT_MS = 30_000;

    private final VerifiedMediaMetadataService mediaMetadata;

    @Override
    public String protocol() {
        return PROTOCOL;
    }

    @Override
    public boolean supportsProviderCode(String providerCode) {
        return PROVIDER.equalsIgnoreCase(StringUtils.trimToEmpty(providerCode));
    }

    @Override
    public Integer fallbackMaxReferenceImages(AiModelConfigVo modelConfig) {
        return 1;
    }

    @Override
    public void validateRequest(AiModelConfigVo config, MediaImageGenerateRequest request) {
        check(config, request, true);
    }

    @Override
    public ProviderSubmitResult submit(AiModelConfigVo config, MediaImageGenerateRequest request) {
        Prepared prepared = check(config, request, false);
        String url = ProviderEndpointUtils.buildSubmitUrl(base(config), prepared.path());
        HttpRequest post = HttpRequest.post(url)
                .header("X-API-Key", config.getApiKey())
                .header("User-Agent", "RightHandStudio")
                .header("Accept", "application/json")
                .contentType(ContentType.MULTIPART.getValue())
                .form("source_url", prepared.sourceUrl())
                .form("model", prepared.model())
                .form("output_width", prepared.width())
                .form("output_height", prepared.height())
                .timeout(HTTP_TIMEOUT_MS);
        if (StringUtils.isNotBlank(request.getPrompt())) post.form("prompt", request.getPrompt());
        appendOptions(post, config, request);
        try (HttpResponse response = post.execute()) {
            if (!response.isOk()) {
                log.warn(Messages.get(
                        "log.application_core.media.provider.impl.topaz_image_provider_client.1",
                        config.getModelCode(),
                        response.getStatus()));
                return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.httpResponse(
                        response.getStatus(), response.body(), config.getModelCode());
            }
            JsonNode json = ProviderResponseHelper.readTree(response.body());
            String taskId = ProviderResponseHelper.readText(json, "process_id");
            if (StringUtils.isBlank(taskId)) {
                log.warn(Messages.get(
                        "log.application_core.media.provider.impl.topaz_image_provider_client.2",
                        config.getModelCode()));
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.impl.topaz_image_provider_client.1"));
            }
            return ProviderSubmitResult.builder()
                    .providerTaskId(taskId)
                    .rawResponse(response.body())
                    .build();
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.topaz_image_provider_client.3",
                    config.getModelCode(),
                    ex.getClass().getSimpleName()));
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.topaz_image_provider_client.2"));
        }
    }

    @Override
    public ProviderTaskResult query(AiModelConfigVo config, String taskId) {
        if (config == null || StringUtils.isBlank(config.getApiKey()) || StringUtils.isBlank(taskId)) {
            return anomaly(null, null);
        }
        try {
            JsonNode status;
            String statusBody;
            try (HttpResponse response = authenticatedGet(config, STATUS_PATH, taskId)) {
                if (!response.isOk()) return anomaly(null, null);
                statusBody = response.body();
                status = ProviderResponseHelper.readTree(statusBody);
            }
            String upstream = ProviderResponseHelper.readText(status, "status");
            if (upstream == null) return anomaly(null, null);
            String normalized = upstream.toLowerCase(Locale.ROOT);
            if ("pending".equals(normalized) || "processing".equals(normalized)) {
                return ProviderTaskResult.builder()
                        .status("PROCESSING")
                        .providerStatus(upstream)
                        .progress(ProviderResponseHelper.readInt(status, "progress"))
                        .rawResponse(statusBody)
                        .querySuccessful(true)
                        .terminalConfirmed(false)
                        .build();
            }
            if ("failed".equals(normalized) || "cancelled".equals(normalized)) {
                String detail = ProviderResponseHelper.readText(status, "error.message", "message", "detail");
                return ProviderTaskResult.builder()
                        .status("FAILED")
                        .providerStatus(upstream)
                        .errorMessage(Messages.get(
                                "error.application_core.media.provider.impl.topaz_image_provider_client.21"))
                        .rawErrorMessage(ProviderErrorSanitizer.safeMessage(
                                detail,
                                Messages.get(
                                        "error.application_core.media.provider.impl.topaz_image_provider_client.21")))
                        .rawResponse(statusBody)
                        .querySuccessful(true)
                        .terminalConfirmed(true)
                        .build();
            }
            if (!"completed".equals(normalized)) return anomaly(upstream, null);
            try (HttpResponse response = authenticatedGet(config, DOWNLOAD_PATH, taskId)) {
                if (!response.isOk()) return anomaly(upstream, null);
                JsonNode output = ProviderResponseHelper.readTree(response.body());
                String outputUrl = ProviderResponseHelper.readText(output, "download_url");
                if (StringUtils.isBlank(outputUrl) || !outputUrl.startsWith("https://")) {
                    return anomaly(upstream, null);
                }
                return ProviderTaskResult.builder()
                        .status("SUCCEEDED")
                        .providerStatus(upstream)
                        .resultUrl(outputUrl)
                        .resultUrls(List.of(outputUrl))
                        .resultCount(1)
                        .progress(100)
                        .rawResponse(statusBody)
                        .querySuccessful(true)
                        .terminalConfirmed(true)
                        .build();
            }
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.topaz_image_provider_client.4",
                    config.getModelCode(),
                    taskId,
                    ex.getClass().getSimpleName()));
            return anomaly(null, null);
        }
    }

    private static HttpResponse authenticatedGet(AiModelConfigVo config, String path, String taskId) {
        HttpResponse response = HttpRequest.get(ProviderEndpointUtils.buildTaskQueryUrl(base(config), path, taskId))
                .header("X-API-Key", config.getApiKey())
                .header("User-Agent", "RightHandStudio")
                .header("Accept", "application/json")
                .timeout(HTTP_TIMEOUT_MS)
                .execute();
        if (response.getStatus() != 200) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.topaz_image_provider_client.5",
                    config.getModelCode(),
                    taskId,
                    path,
                    response.getStatus()));
        }
        return response;
    }

    private static String base(AiModelConfigVo config) {
        return StringUtils.defaultIfBlank(config.getBaseUrl(), DEFAULT_BASE);
    }

    private static ProviderTaskResult anomaly(String upstream, String reason) {
        return ProviderTaskResult.builder()
                .status("PROCESSING")
                .providerStatus(upstream)
                .errorMessage(StringUtils.defaultIfBlank(
                        reason,
                        Messages.get("error.application_core.media.provider.impl.topaz_image_provider_client.22")))
                .querySuccessful(false)
                .terminalConfirmed(false)
                .build();
    }

    private Prepared check(AiModelConfigVo config, MediaImageGenerateRequest request, boolean validateSourceUrl) {
        if (request == null)
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.topaz_image_provider_client.3"));
        if (config == null || StringUtils.isBlank(config.getApiKey())) {
            throw cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.notSent(
                    Messages.get("error.application_core.media.provider.impl.topaz_image_provider_client.23"));
        }
        String path = StringUtils.defaultIfBlank(config.getApiSuffix(), "/image/v1/enhance/async");
        if (!IMAGE_PATHS.contains(path))
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.topaz_image_provider_client.4"));
        List<String> images = images(request);
        if (images.size() != 1)
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.topaz_image_provider_client.5"));
        String source = images.get(0);
        if (validateSourceUrl) {
            if (request.getAuthorizedReferenceImage() != null) {
                request.getAuthorizedReferenceImage()
                        .requireValid(
                                source,
                                Messages.get(
                                        "error.application_core.media.provider.impl.topaz_image_provider_client.24"));
            } else if (!source.startsWith("https://") || !mediaMetadata.isConfiguredStorageUrl(source)) {
                var urlValidation = ImageUrlValidator.validateImageUrlFormat(source);
                if (!urlValidation.isValid()) {
                    log.warn(Messages.get(
                            "log.application_core.media.provider.impl.topaz_image_provider_client.6",
                            config.getModelCode(),
                            urlValidation.getCode(),
                            source.length()));
                    throw new ServiceException(
                            Messages.get("error.application_core.media.provider.impl.topaz_image_provider_client.6"));
                }
            }
        }
        Matcher size = SIZE.matcher(StringUtils.trimToEmpty(request.getSize()));
        if (!size.matches())
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.topaz_image_provider_client.7"));
        int width = Integer.parseInt(size.group(1));
        int height = Integer.parseInt(size.group(2));
        if (width < 1 || width > 32000 || height < 1 || height > 32000) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.topaz_image_provider_client.8"));
        }
        JsonNode caps = ModelCapabilityResolver.parseCapability(config.getCapabilityJson());
        long maxPixels = caps == null ? 0 : caps.path("maxOutputPixels").asLong(0);
        if (maxPixels <= 0 || (long) width * height > maxPixels) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.topaz_image_provider_client.9"));
        }
        if (request.getExpectedImageCount() != null && request.getExpectedImageCount() != 1) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.topaz_image_provider_client.10"));
        }
        if (StringUtils.isNotBlank(request.getPrompt()) && !Boolean.TRUE.equals(config.getSupportsTextInput())) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.topaz_image_provider_client.11"));
        }
        if (StringUtils.isNotBlank(request.getNegativePrompt())) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.topaz_image_provider_client.12"));
        }
        if (request.getOptions() != null
                && request.getOptions().entrySet().stream()
                        .anyMatch(entry -> !ALLOWED_OPTIONS.contains(entry.getKey())
                                && !("resolution".equals(entry.getKey())
                                        && request.getSize().equals(entry.getValue())))) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.topaz_image_provider_client.13"));
        }
        String model = ModelCodeResolver.resolveUpstreamModel(config, request.getModelName());
        if (StringUtils.isBlank(model))
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.topaz_image_provider_client.14"));
        validateOptions(config, request);
        return new Prepared(path, model, source, width, height);
    }

    private static List<String> images(MediaImageGenerateRequest request) {
        if (request == null) return List.of();
        Set<String> values = new LinkedHashSet<>();
        if (StringUtils.isNotBlank(request.getReferenceImageUrl())) values.add(request.getReferenceImageUrl());
        Map<String, Object> options = request.getOptions();
        if (options != null) {
            for (String key : List.of("referenceImages", "images")) {
                if (options.get(key) instanceof List<?> list) {
                    for (Object entry : list) {
                        if (entry instanceof String text && StringUtils.isNotBlank(text)) values.add(text);
                    }
                }
            }
        }
        return new ArrayList<>(values);
    }

    private static void validateOptions(AiModelConfigVo config, MediaImageGenerateRequest request) {
        Object raw = request.getOptions() == null ? null : request.getOptions().get("providerParameters");
        if (raw == null) return;
        if (!(raw instanceof Map<?, ?> parameters))
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.topaz_image_provider_client.15"));
        JsonNode caps = ModelCapabilityResolver.parseCapability(config.getCapabilityJson());
        JsonNode schema = caps == null ? null : caps.path("providerParameters");
        for (var entry : parameters.entrySet()) {
            if (!(entry.getKey() instanceof String key)
                    || !key.matches("[a-z][A-Za-z0-9_]{0,63}")
                    || schema == null
                    || !schema.has(key)) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.impl.topaz_image_provider_client.16"));
            }
            Object value = entry.getValue();
            JsonNode rule = schema.path(key);
            if (value == null
                    || value instanceof Map<?, ?>
                    || value instanceof List<?>
                    || "boolean".equals(rule.path("type").asText()) && !(value instanceof Boolean)
                    || "number".equals(rule.path("type").asText()) && !(value instanceof Number)
                    || "integer".equals(rule.path("type").asText())
                            && !(value instanceof Byte
                                    || value instanceof Short
                                    || value instanceof Integer
                                    || value instanceof Long)
                    || "string".equals(rule.path("type").asText()) && !(value instanceof String)) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.impl.topaz_image_provider_client.17"));
            }
            if (value instanceof Number number
                    && (!Double.isFinite(number.doubleValue())
                            || rule.has("min")
                                    && number.doubleValue() < rule.path("min").asDouble()
                            || rule.has("max")
                                    && number.doubleValue() > rule.path("max").asDouble())) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.impl.topaz_image_provider_client.18"));
            }
            if (rule.has("enum") && rule.path("enum").isArray()) {
                boolean found = false;
                for (JsonNode option : rule.path("enum")) {
                    if (option.asText().equals(String.valueOf(value))) found = true;
                }
                if (!found)
                    throw new ServiceException(
                            Messages.get("error.application_core.media.provider.impl.topaz_image_provider_client.19"));
            }
        }
        if (Boolean.TRUE.equals(parameters.get("faceEnhancement"))
                && (!parameters.containsKey("faceEnhancementStrength")
                        || !parameters.containsKey("faceEnhancementCreativity"))) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.topaz_image_provider_client.20"));
        }
    }

    private static void appendOptions(HttpRequest post, AiModelConfigVo config, MediaImageGenerateRequest request) {
        Object raw = request.getOptions() == null ? null : request.getOptions().get("providerParameters");
        if (!(raw instanceof Map<?, ?> parameters)) return;
        JsonNode caps = ModelCapabilityResolver.parseCapability(config.getCapabilityJson());
        JsonNode schema = caps.path("providerParameters");
        parameters.forEach((key, value) -> {
            JsonNode rule = schema.path(String.valueOf(key));
            String upstream = rule.path("upstream").asText(String.valueOf(key));
            post.form(upstream, value);
        });
    }

    private record Prepared(String path, String model, String sourceUrl, int width, int height) {}
}
