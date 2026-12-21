package cn.tolim.righthand.application.core.media.provider.impl;

import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.constants.AgnesConstants;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.ModelCodeResolver;
import cn.tolim.righthand.application.core.media.provider.ProviderResponseHelper;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.provider.ReferenceImageLimiter;
import cn.tolim.righthand.application.core.media.provider.ReferencePromptSanitizer;
import cn.tolim.righthand.application.core.media.provider.VideoProviderClient;
import cn.tolim.righthand.communal.constant.HttpConstants;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class AgnesVideoProviderClient implements VideoProviderClient {

    private static final int SUBMIT_TIMEOUT_MS = 120_000;

    private static final int MIN_DURATION_SECONDS = 4;

    private static final long QUERY_MIN_GAP_MS = 2_000L;

    private static final long QUERY_GATE_MAX_WAIT_MS = 15_000L;

    private static final long QUERY_GATE_SLEEP_STEP_MS = 200L;

    private static final AtomicLong LAST_QUERY_AT_MS = new AtomicLong(0L);

    @Override
    public String protocol() {
        return AgnesConstants.PROTOCOL_VIDEO;
    }

    @Override
    public boolean supportsProviderCode(String providerCode) {
        return providerCode != null && AgnesConstants.PROVIDER_CODE.equalsIgnoreCase(providerCode.trim());
    }

    @Override
    public ProviderSubmitResult submit(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        cn.tolim.righthand.application.core.media.provider.VideoProviderConfigurationValidator.validate(modelConfig);
        String apiKey = modelConfig != null ? modelConfig.getApiKey() : null;
        if (StringUtils.isBlank(apiKey)) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.agnes_video_provider_client.1",
                    modelConfig == null ? null : modelConfig.getModelCode()));
            throw cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.notSent(
                    Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.8"));
        }

        String model = resolveEffectiveModel(modelConfig, request);
        validateLegacyReferenceInputs(modelConfig, request);
        String submitUrl = buildApiUrl(modelConfig.getBaseUrl(), modelConfig.getApiSuffix());
        Map<String, Object> body;
        if (AgnesVideo25RequestBuilder.supportsModelName(model)) {
            body = AgnesVideo25RequestBuilder.buildSubmissionBody(model, modelConfig, request);
        } else {
            ReferencePromptSanitizer.sanitizeInPlace(request, ReferenceImageLimiter.resolveMax(modelConfig, 0), 0);
            Integer reqDuration = request == null ? null : request.getDurationSeconds();
            if (reqDuration != null && reqDuration > 0 && reqDuration < MIN_DURATION_SECONDS) {
                log.error(Messages.get(
                        "log.application_core.media.provider.impl.agnes_video_provider_client.2",
                        reqDuration,
                        MIN_DURATION_SECONDS,
                        modelConfig == null ? null : modelConfig.getModelCode()));
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.1"));
            }
            body = buildSubmitBody(model, request);
        }
        String json = JSONUtil.toJsonStr(
                cn.tolim.righthand.application.core.model.definition.ModelConfiguredRequestBody.apply(
                        modelConfig, body, request));
        log.info(Messages.get(
                "log.application_core.media.provider.impl.agnes_video_provider_client.3",
                submitUrl,
                model,
                body.get(AgnesConstants.JSON_MODE),
                body.get("seconds")));

        HttpReply response = doPost(submitUrl, apiKey, modelConfig.getAuthHeader(), modelConfig.getAuthPrefix(), json);
        if (response.status() >= 300)
            return AgnesVideoSubmissionFailures.classify(response.status(), response.body(), model);
        String raw = response.body();
        JsonNode root = ProviderResponseHelper.readTree(raw);
        if (root == null) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.agnes_video_provider_client.4",
                    model,
                    StringUtils.length(raw)));
            return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.unknownResponse(
                    Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.9"));
        }

        JsonNode errorNode = root.path("error");
        if (errorNode.isObject() && !errorNode.isNull()) {
            String errMsg = errorNode.path("message").asText("未知错误");
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.agnes_video_provider_client.5",
                    model,
                    errMsg,
                    StringUtils.length(raw)));
            String accepted = ProviderResponseHelper.readText(
                    root,
                    "video_id",
                    "data.video_id",
                    "task_id",
                    "id",
                    "data.task_id",
                    "data.id",
                    "video_url",
                    "data.video_url",
                    "metadata.url");
            if (StringUtils.isNotBlank(accepted)) {
                ProviderSubmitResult uncertain =
                        cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.unknownResponse(
                                Messages.get(
                                        "error.application_core.media.provider.impl.agnes_video_provider_client.10"));
                uncertain.setProviderTaskId(ProviderResponseHelper.readText(
                        root, "video_id", "data.video_id", "task_id", "id", "data.task_id", "data.id"));
                return uncertain;
            }
            return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.reportedFailure(
                    raw, model);
        }

        String taskId = ProviderResponseHelper.readText(
                root, "video_id", "data.video_id", "task_id", "id", "data.task_id", "data.id");
        String directUrl = ProviderResponseHelper.readText(root, "video_url", "data.video_url", "metadata.url");
        if (StringUtils.isBlank(taskId) && StringUtils.isBlank(directUrl)) {
            String error = ProviderResponseHelper.readText(root, "error.message", "message", "error");
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.agnes_video_provider_client.6",
                    model,
                    error,
                    StringUtils.length(raw)));
            return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.unknownResponse(
                    StringUtils.defaultIfBlank(
                            error,
                            Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.11")));
        }
        return ProviderSubmitResult.builder()
                .providerTaskId(taskId)
                .directUrl(directUrl)
                .rawResponse(StringUtils.abbreviate(raw, AgnesConstants.LOG_RESPONSE_SNIPPET_MAX))
                .build();
    }

    @Override
    public ProviderTaskResult query(AiModelConfigVo modelConfig, String providerTaskId) {
        acquireQuerySlot(providerTaskId);
        String queryUrl = buildTaskUrl(modelConfig.getBaseUrl(), modelConfig.getTaskQuerySuffix(), providerTaskId);
        queryUrl = AgnesVideo25RequestBuilder.appendModelName(
                queryUrl, ModelCodeResolver.resolveUpstreamModel(modelConfig, null));
        String raw = doGet(queryUrl, modelConfig.getApiKey(), modelConfig.getAuthHeader(), modelConfig.getAuthPrefix());
        JsonNode root = ProviderResponseHelper.readTree(raw);
        if (root == null) {
            return queryAnomaly(
                    raw,
                    Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.12"),
                    null);
        }
        String taskStatus = ProviderResponseHelper.readText(root, "status", "data.status", "task_status");
        JsonNode errorNode = root.path("error");
        String errMsg = null;
        if (errorNode.isObject() && !errorNode.isNull()) {
            errMsg = errorNode.path("message").asText("查询失败");
        }
        if (!isKnownStatus(taskStatus)) {
            if (StringUtils.isNotBlank(errMsg)) {
                return queryAnomaly(raw, errMsg, taskStatus);
            }
            return queryAnomaly(
                    raw,
                    StringUtils.isBlank(taskStatus)
                            ? Messages.get("error.application_core.media.provider.impl.vidu_video_provider_client.14")
                            : Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.16")
                                    + taskStatus,
                    taskStatus);
        }
        if (errorNode.isObject() && !errorNode.isNull() && !AgnesConstants.STATUS_FAILED.equalsIgnoreCase(taskStatus)) {
            int errCode = errorNode.path("code").asInt(0);
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.agnes_video_provider_client.7",
                    providerTaskId,
                    errCode,
                    errMsg));
            return queryAnomaly(raw, errMsg, taskStatus);
        }
        String normalizedStatus = normalizeStatus(taskStatus);
        String videoUrl = ProviderResponseHelper.readText(
                root, "video_url", "data.video_url", "output.video_url", "metadata.url", "data.url", "url");
        if (StringUtils.isBlank(videoUrl)) {
            videoUrl = ProviderResponseHelper.findFirstUrl(root);
        }
        String errorMessage = ProviderResponseHelper.readText(root, "error.message", "error", "message");
        Integer videoDuration = parseSeconds(root);

        if (AgnesConstants.TASK_STATUS_SUCCEEDED.equals(normalizedStatus) && StringUtils.isBlank(videoUrl)) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.agnes_video_provider_client.8",
                    providerTaskId,
                    taskStatus,
                    StringUtils.length(raw)));
            return queryAnomaly(
                    raw,
                    StringUtils.defaultIfBlank(
                            errorMessage,
                            Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.13")),
                    taskStatus);
        }

        return ProviderTaskResult.builder()
                .status(normalizedStatus)
                .resultUrl(videoUrl)
                .errorMessage(errorMessage)
                .videoDurationSeconds(videoDuration)
                .rawResponse(StringUtils.abbreviate(raw, AgnesConstants.LOG_RESPONSE_SNIPPET_MAX))
                .querySuccessful(Boolean.TRUE)
                .providerStatus(taskStatus)
                .terminalConfirmed(isTerminalStatus(taskStatus))
                .build();
    }

    private boolean isKnownStatus(String status) {
        if (StringUtils.isBlank(status)) {
            return false;
        }
        String lower = status.trim().toLowerCase();
        return AgnesConstants.STATUS_QUEUED.equals(lower)
                || AgnesConstants.STATUS_PENDING.equals(lower)
                || AgnesConstants.STATUS_IN_PROGRESS.equals(lower)
                || AgnesConstants.STATUS_COMPLETED.equals(lower)
                || AgnesConstants.STATUS_FAILED.equals(lower);
    }

    private boolean isTerminalStatus(String status) {
        String lower = StringUtils.defaultString(status).trim().toLowerCase();
        return AgnesConstants.STATUS_COMPLETED.equals(lower) || AgnesConstants.STATUS_FAILED.equals(lower);
    }

    private ProviderTaskResult queryAnomaly(String raw, String message, String providerStatus) {
        return ProviderTaskResult.builder()
                .status(AgnesConstants.TASK_STATUS_PROCESSING)
                .errorMessage(StringUtils.defaultIfBlank(
                        message,
                        Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.14")))
                .rawResponse(StringUtils.abbreviate(raw, AgnesConstants.LOG_RESPONSE_SNIPPET_MAX))
                .querySuccessful(Boolean.FALSE)
                .providerStatus(providerStatus)
                .terminalConfirmed(Boolean.FALSE)
                .build();
    }

    private void acquireQuerySlot(String providerTaskId) {
        long deadline = System.currentTimeMillis() + QUERY_GATE_MAX_WAIT_MS;
        while (true) {
            long last = LAST_QUERY_AT_MS.get();
            long now = System.currentTimeMillis();
            long readyAt = last + QUERY_MIN_GAP_MS;
            if (now >= readyAt) {
                if (LAST_QUERY_AT_MS.compareAndSet(last, now)) {
                    return;
                }
                continue;
            }
            if (now >= deadline) {
                log.warn(Messages.get(
                        "log.application_core.media.provider.impl.agnes_video_provider_client.9", providerTaskId));
                return;
            }
            try {
                Thread.sleep(Math.min(readyAt - now, QUERY_GATE_SLEEP_STEP_MS));
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private Map<String, Object> buildSubmitBody(String model, MediaVideoGenerateRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put(AgnesConstants.JSON_MODEL, model);
        body.put(AgnesConstants.JSON_PROMPT, request == null ? "" : request.getPrompt());

        Map<String, Object> options = request == null ? null : request.getOptions();

        int frameRate = resolveFrameRate(options);
        body.put(AgnesConstants.JSON_FRAME_RATE, frameRate);
        int numFrames = resolveNumFrames(request, frameRate, options);
        body.put(AgnesConstants.JSON_NUM_FRAMES, numFrames);
        int[] wh = resolveWidthHeight(request, options);
        body.put(AgnesConstants.JSON_WIDTH, wh[0]);
        body.put(AgnesConstants.JSON_HEIGHT, wh[1]);

        String negativePrompt = getStringOption(options, "negative_prompt");
        if (StringUtils.isNotBlank(negativePrompt)) {
            body.put(AgnesConstants.JSON_NEGATIVE_PROMPT, negativePrompt);
        }

        List<String> refImages = resolveReferenceImages(request);
        String mode = getStringOption(options, "mode");
        String lastFrameUrl = resolveLastFrameUrl(options);
        if (StringUtils.isNotBlank(lastFrameUrl)) {
            String firstFrame =
                    !refImages.isEmpty() ? refImages.get(0) : (request != null ? request.getImageUrl() : null);
            List<String> keyframes = new ArrayList<>();
            if (StringUtils.isNotBlank(firstFrame)) {
                keyframes.add(firstFrame);
            }
            keyframes.add(lastFrameUrl);
            Map<String, Object> extraBody = new LinkedHashMap<>();
            extraBody.put(AgnesConstants.JSON_IMAGE, keyframes);
            extraBody.put(
                    AgnesConstants.JSON_MODE, StringUtils.isNotBlank(mode) ? mode : AgnesConstants.MODE_KEYFRAMES);
            body.put(AgnesConstants.JSON_EXTRA_BODY, extraBody);
        } else if (StringUtils.isNotBlank(mode)) {
            Map<String, Object> extraBody = new LinkedHashMap<>();
            if (!refImages.isEmpty()) {
                extraBody.put(AgnesConstants.JSON_IMAGE, refImages);
            } else if (StringUtils.isNotBlank(request != null ? request.getImageUrl() : null)) {
                extraBody.put(AgnesConstants.JSON_IMAGE, List.of(request.getImageUrl()));
            }
            extraBody.put(AgnesConstants.JSON_MODE, mode);
            body.put(AgnesConstants.JSON_EXTRA_BODY, extraBody);
        } else {
            String single = !refImages.isEmpty() ? refImages.get(0) : (request != null ? request.getImageUrl() : null);
            if (refImages.size() > 1) {
                log.info(Messages.get(
                        "log.application_core.media.provider.impl.agnes_video_provider_client.10", refImages.size()));
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.2"));
            }
            if (StringUtils.isNotBlank(single)) {
                body.put(AgnesConstants.JSON_IMAGE, single);
            }
        }
        return body;
    }

    private String resolveLastFrameUrl(Map<String, Object> options) {
        String url = getStringOption(options, "lastFrameImageUrl");
        if (StringUtils.isBlank(url)) {
            url = getStringOption(options, "end_image_url");
        }
        if (StringUtils.isBlank(url)) {
            url = getStringOption(options, "endImageUrl");
        }
        return url;
    }

    private int resolveFrameRate(Map<String, Object> options) {
        Integer fr = getIntOption(options, "frame_rate");
        boolean explicitlyConfigured = options != null && options.containsKey("frame_rate");
        if (fr == null && !explicitlyConfigured) {
            fr = getIntOption(options, "fps");
            explicitlyConfigured = options != null && options.containsKey("fps");
        }
        if (fr == null && !explicitlyConfigured) {
            return AgnesConstants.DEFAULT_FRAME_RATE;
        }
        if (fr == null || fr < 1 || fr > 60) {
            log.info(Messages.get("log.application_core.media.provider.impl.agnes_video_provider_client.11", fr));
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.3"));
        }
        return fr;
    }

    private int resolveNumFrames(MediaVideoGenerateRequest request, int frameRate, Map<String, Object> options) {
        Integer explicit = getIntOption(options, "num_frames");
        if (options != null && options.containsKey("num_frames")) {
            if (explicit == null
                    || explicit < AgnesConstants.MIN_NUM_FRAMES
                    || explicit > AgnesConstants.MAX_NUM_FRAMES
                    || (explicit - 1) % 8 != 0) {
                log.info(Messages.get(
                        "log.application_core.media.provider.impl.agnes_video_provider_client.12", explicit));
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.4"));
            }
            return explicit;
        }
        Integer duration = request == null ? null : request.getDurationSeconds();
        if (duration == null || duration <= 0) {
            return AgnesConstants.DEFAULT_NUM_FRAMES;
        }
        return alignDerivedFrames(Math.multiplyExact((long) duration, frameRate));
    }

    private int alignDerivedFrames(long desired) {
        long frames = Math.max(
                AgnesConstants.MIN_NUM_FRAMES, Math.addExact(Math.floorDiv(Math.max(desired - 1, 0) + 7, 8) * 8, 1));
        if (frames > AgnesConstants.MAX_NUM_FRAMES) {
            log.info(Messages.get(
                    "log.application_core.media.provider.impl.agnes_video_provider_client.13", desired, frames));
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.5"));
        }
        return Math.toIntExact(frames);
    }

    private int[] resolveWidthHeight(MediaVideoGenerateRequest request, Map<String, Object> options) {
        Integer w = getIntOption(options, "width");
        Integer h = getIntOption(options, "height");
        boolean hasWidth = options != null && options.containsKey("width");
        boolean hasHeight = options != null && options.containsKey("height");
        if (hasWidth || hasHeight) {
            if (!hasWidth || !hasHeight || w == null || h == null || w <= 0 || h <= 0) {
                log.info(Messages.get("log.application_core.media.provider.impl.agnes_video_provider_client.14", w, h));
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.6"));
            }
        }
        if (w != null && h != null && w > 0 && h > 0) {
            return new int[] {w, h};
        }

        String ratio = request == null ? null : request.getAspectRatio();
        if (StringUtils.isBlank(ratio)) {
            ratio = getStringOption(options, "aspect_ratio");
        }

        String sizePreset = getStringOption(options, "resolution");
        if (StringUtils.isBlank(sizePreset)) {
            sizePreset = getStringOption(options, "size");
        }
        int[] byPreset = resolveDimsBySizePreset(sizePreset, ratio);
        if (byPreset != null) {
            return byPreset;
        }
        if (StringUtils.isNotBlank(sizePreset)) {
            log.info(Messages.get(
                    "log.application_core.media.provider.impl.agnes_video_provider_client.15", sizePreset));
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.7"));
        }

        if (StringUtils.isNotBlank(ratio)) {
            switch (ratio.trim()) {
                case "16:9":
                    return new int[] {1280, 720};
                case "9:16":
                    return new int[] {720, 1280};
                case "1:1":
                    return new int[] {960, 960};
                case "4:3":
                    return new int[] {1024, 768};
                case "3:4":
                    return new int[] {768, 1024};
                default:
                    log.info(Messages.get(
                            "log.application_core.media.provider.impl.agnes_video_provider_client.16", ratio));
                    throw new ServiceException(
                            Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.17"));
            }
        }
        return new int[] {AgnesConstants.DEFAULT_VIDEO_WIDTH, AgnesConstants.DEFAULT_VIDEO_HEIGHT};
    }

    private int[] resolveDimsBySizePreset(String sizePreset, String ratio) {
        if (StringUtils.isBlank(sizePreset)) {
            return null;
        }
        int shortSide;
        switch (sizePreset.trim().toUpperCase()) {
            case "1080P":
                shortSide = 1080;
                break;
            case "720P":
                shortSide = 720;
                break;
            case "480P":
                shortSide = 480;
                break;
            default:
                return null;
        }
        String r = StringUtils.isNotBlank(ratio) ? ratio.trim() : "16:9";
        switch (r) {
            case "16:9":
                return new int[] {alignTo8(shortSide * 16 / 9), shortSide};
            case "9:16":
                return new int[] {shortSide, alignTo8(shortSide * 16 / 9)};
            case "1:1":
                return new int[] {shortSide, shortSide};
            case "4:3":
                return new int[] {alignTo8(shortSide * 4 / 3), shortSide};
            case "3:4":
                return new int[] {shortSide, alignTo8(shortSide * 4 / 3)};
            default:
                log.info(
                        Messages.get("log.application_core.media.provider.impl.agnes_video_provider_client.16", ratio));
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.17"));
        }
    }

    private int alignTo8(int value) {
        int remainder = value % 8;
        return remainder == 0 ? value : value + (8 - remainder);
    }

    private List<String> resolveReferenceImages(MediaVideoGenerateRequest request) {
        if (request == null) {
            return Collections.emptyList();
        }
        List<String> result = new ArrayList<>();
        if (StringUtils.isNotBlank(request.getImageUrl())) {
            result.add(request.getImageUrl());
        }
        Map<String, Object> options = request.getOptions();
        if (options != null) {
            addUrls(result, options.get("referenceImages"));
            addUrls(result, options.get("images"));
        }
        return result;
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

    private String normalizeStatus(String status) {
        if (StringUtils.isBlank(status)) {
            return AgnesConstants.TASK_STATUS_PROCESSING;
        }
        String lower = status.trim().toLowerCase();
        if (AgnesConstants.STATUS_COMPLETED.equals(lower)) {
            return AgnesConstants.TASK_STATUS_SUCCEEDED;
        }
        if (AgnesConstants.STATUS_FAILED.equals(lower)) {
            return AgnesConstants.TASK_STATUS_FAILED;
        }
        return AgnesConstants.TASK_STATUS_PROCESSING;
    }

    private Integer parseSeconds(JsonNode root) {
        String seconds = ProviderResponseHelper.readText(root, "seconds", "data.seconds", "metadata.seconds");
        if (StringUtils.isBlank(seconds)) {
            return null;
        }
        try {
            return (int) Math.ceil(Double.parseDouble(seconds.trim()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private record HttpReply(int status, String body) {}

    private HttpReply doPost(String url, String apiKey, String authHeader, String authPrefix, String json) {
        String headerName = StringUtils.isNotBlank(authHeader) ? authHeader : HttpConstants.HEADER_AUTHORIZATION;
        String prefix = authPrefix != null ? authPrefix : HttpConstants.AUTH_BEARER_PREFIX;
        try (HttpResponse response = HttpRequest.post(url)
                .header(headerName, prefix + apiKey)
                .header(HttpConstants.HEADER_CONTENT_TYPE, HttpConstants.CONTENT_TYPE_JSON)
                .body(json)
                .timeout(SUBMIT_TIMEOUT_MS)
                .execute()) {
            return new HttpReply(response.getStatus(), response.body());
        }
    }

    private String doGet(String url, String apiKey, String authHeader, String authPrefix) {
        String headerName = StringUtils.isNotBlank(authHeader) ? authHeader : HttpConstants.HEADER_AUTHORIZATION;
        String prefix = authPrefix != null ? authPrefix : HttpConstants.AUTH_BEARER_PREFIX;
        try (HttpResponse response = HttpRequest.get(url)
                .header(headerName, prefix + apiKey)
                .header(HttpConstants.HEADER_CONTENT_TYPE, HttpConstants.CONTENT_TYPE_JSON)
                .timeout(HttpConstants.DEFAULT_TIMEOUT_MS)
                .execute()) {
            return response.body();
        }
    }

    public static void validateLegacyReferenceInputs(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        if (modelConfig == null || !AgnesConstants.PROVIDER_CODE.equalsIgnoreCase(modelConfig.getProviderCode()))
            return;
        if (!AgnesVideo25RequestBuilder.supportsModelName(resolveEffectiveModel(modelConfig, request))
                && AgnesVideo25RequestBuilder.hasVideoInput(request)) {
            throw cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.notSent(
                    Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.15"));
        }
    }

    private static String resolveEffectiveModel(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        String resolved =
                ModelCodeResolver.resolveUpstreamModel(modelConfig, request == null ? null : request.getModelName());
        return StringUtils.isNotBlank(resolved) ? resolved : AgnesConstants.DEFAULT_VIDEO_MODEL;
    }

    static String buildApiUrl(String baseUrl, String apiSuffix) {
        return ProviderEndpointUtils.buildSubmitUrl(baseUrl, apiSuffix);
    }

    static String buildTaskUrl(String baseUrl, String taskQuerySuffix, String providerTaskId) {
        return ProviderEndpointUtils.buildTaskQueryUrl(baseUrl, taskQuerySuffix, providerTaskId);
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

    private Integer getIntOption(Map<String, Object> options, String key) {
        if (options == null || key == null) {
            return null;
        }
        Object val = options.get(key);
        if (val instanceof Number) {
            try {
                return new BigDecimal(val.toString()).intValueExact();
            } catch (ArithmeticException | NumberFormatException ignore) {
                return null;
            }
        }
        if (val instanceof String && StringUtils.isNotBlank((String) val)) {
            try {
                return new BigDecimal(((String) val).trim()).intValueExact();
            } catch (ArithmeticException | NumberFormatException ignore) {
                return null;
            }
        }
        return null;
    }
}
