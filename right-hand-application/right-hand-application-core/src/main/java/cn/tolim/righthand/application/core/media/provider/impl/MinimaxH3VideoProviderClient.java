package cn.tolim.righthand.application.core.media.provider.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.common.error.TaskErrorResult;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.constants.MinimaxH3Constants;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.MinimaxH3StatusMapper;
import cn.tolim.righthand.application.core.media.provider.MinimaxH3VideoRequestBuilder;
import cn.tolim.righthand.application.core.media.provider.ProviderErrorSanitizer;
import cn.tolim.righthand.application.core.media.provider.ProviderResponseHelper;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.provider.VideoProviderClient;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class MinimaxH3VideoProviderClient implements VideoProviderClient {

    @Override
    public String protocol() {
        return MinimaxH3Constants.PROTOCOL_VIDEO;
    }

    @Override
    public Integer fallbackMaxReferenceImages(AiModelConfigVo modelConfig) {
        return 9;
    }

    @Override
    public Integer fallbackMaxReferenceVideos(AiModelConfigVo modelConfig) {
        return 3;
    }

    @Override
    public boolean supportsProviderCode(String providerCode) {
        return MinimaxH3Constants.PROVIDER_CODE.equalsIgnoreCase(StrUtil.trim(providerCode))
                || MinimaxH3Constants.LEGACY_PROVIDER_CODE.equalsIgnoreCase(StrUtil.trim(providerCode));
    }

    @Override
    public ProviderSubmitResult submit(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        MinimaxH3VideoRequestBuilder.sanitizePrompt(modelConfig, request);
        validateBaseUrl(modelConfig);
        requireApiKey(modelConfig.getApiKey());
        Map<String, Object> body = MinimaxH3VideoRequestBuilder.buildSubmissionBody(modelConfig, request);
        HttpResult response;
        try {
            response = doPost(
                    buildSubmitUrl(modelConfig),
                    modelConfig.getApiKey(),
                    JSONUtil.toJsonStr(
                            cn.tolim.righthand.application.core.model.definition.ModelConfiguredRequestBody.apply(
                                    modelConfig, body, request)));
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn(
                    "MiniMax H3 submit outcome unknown, modelCode={}, error={}",
                    modelConfig.getModelCode(),
                    ex.getClass().getSimpleName());
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.configurable_async_image_provider_client.1"));
        }
        return parseSubmitResponse(response.statusCode(), response.body());
    }

    @Override
    public ProviderTaskResult query(AiModelConfigVo modelConfig, String providerTaskId) {
        validateBaseUrl(modelConfig);
        requireApiKey(modelConfig.getApiKey());
        if (StrUtil.isBlank(providerTaskId)) {
            log.warn("MiniMax H3 query rejected: blank provider task id");
            return anomaly(
                    null,
                    Messages.get(
                            "error.application_core.media.provider.impl.configurable_async_image_provider_client.8"),
                    null);
        }
        HttpResult response;
        try {
            response = doGet(buildQueryUrl(modelConfig, providerTaskId), modelConfig.getApiKey());
        } catch (Exception ex) {
            log.warn(
                    "MiniMax H3 query unavailable, taskId={}, error={}",
                    providerTaskId,
                    ex.getClass().getSimpleName());
            return anomaly(
                    null,
                    Messages.get(
                            "error.application_core.media.provider.impl.configurable_async_image_provider_client.9"),
                    null);
        }
        return parseQueryResponse(
                response.statusCode(),
                response.body(),
                providerTaskId,
                StrUtil.blankToDefault(modelConfig.getCapabilityCode(), modelConfig.getModelCode()),
                modelConfig.getRealModelCode());
    }

    static ProviderSubmitResult parseSubmitResponse(int httpStatus, String raw) {
        if (httpStatus < 200 || httpStatus >= 300) {
            return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.httpResponse(
                    httpStatus, raw, null);
        }
        if (!JSONUtil.isTypeJSON(raw)) {
            return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.unknownResponse(
                    Messages.get("error.application_core.media.provider.impl.minimax_h3_video_provider_client.5"));
        }
        JsonNode root = ProviderResponseHelper.readTree(raw);
        String taskId = ProviderResponseHelper.readText(root, "task_id");
        JsonNode rejection = root == null ? null : root.path("base_resp");
        if (StrUtil.isBlank(taskId)
                && rejection != null
                && rejection.path("status_code").canConvertToInt()
                && rejection.path("status_code").asInt() > 0
                && StrUtil.isBlank(ProviderResponseHelper.findFirstUrl(root))) {
            return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.reportedFailure(
                    rejection.path("status_msg").asText("上游明确拒绝视频生成"), null);
        }
        if (StrUtil.isBlank(taskId)) {
            log.warn("MiniMax H3 submit response missing task_id, responseLength={}", StrUtil.length(raw));
            return ProviderSubmitResult.builder()
                    .rawResponse(ProviderErrorSanitizer.safeMessage(
                            raw,
                            Messages.get(
                                    "error.application_core.media.provider.impl.minimax_h3_video_provider_client.6")))
                    .build();
        }
        return ProviderSubmitResult.builder()
                .providerTaskId(taskId)
                .rawResponse(raw)
                .build();
    }

    static ProviderTaskResult parseQueryResponse(
            int httpStatus, String raw, String providerTaskId, String platformModelCode) {
        return parseQueryResponse(
                httpStatus, raw, providerTaskId, platformModelCode, MinimaxH3Constants.REAL_MODEL_CODE);
    }

    static ProviderTaskResult parseQueryResponse(
            int httpStatus, String raw, String providerTaskId, String platformModelCode, String realModelCode) {
        if (httpStatus == 404) {
            log.warn("MiniMax H3 query endpoint returned 404, taskId={}", providerTaskId);
            return ProviderTaskResult.builder()
                    .status(MinimaxH3Constants.STATUS_FAILURE)
                    .errorMessage(Messages.get(
                            "error.application_core.media.provider.impl.minimax_h3_video_provider_client.7"))
                    .taskError(TaskErrorResult.of(TaskErrorCode.UPSTREAM_QUERY_NOT_FOUND))
                    .rawResponse(ProviderErrorSanitizer.fromHttp(httpStatus, raw))
                    .querySuccessful(Boolean.TRUE)
                    .providerStatus("HTTP_404")
                    .terminalConfirmed(Boolean.TRUE)
                    .build();
        }
        if (httpStatus < 200 || httpStatus >= 300 || !JSONUtil.isTypeJSON(raw)) {
            log.warn(
                    "MiniMax H3 query HTTP/document anomaly, taskId={}, httpStatus={}, responseLength={}",
                    providerTaskId,
                    httpStatus,
                    StrUtil.length(raw));
            return anomaly(
                    raw,
                    Messages.get(
                            "error.application_core.media.provider.impl.configurable_async_image_provider_client.9"),
                    null);
        }
        JsonNode root = ProviderResponseHelper.readTree(raw);
        JsonNode task = root == null ? null : root.path("task");
        if (root != null && !task.isObject() && providerTaskId.equals(text(root, "id"))) task = root;
        if (task == null || !task.isObject()) {
            log.warn("MiniMax H3 query response missing task object, taskId={}", providerTaskId);
            return anomaly(
                    raw,
                    Messages.get("error.application_core.media.provider.impl.kling_video_provider_client.5"),
                    null);
        }
        boolean regeneration = "video_enhance".equals(platformModelCode);
        if (!StrUtil.equals(StrUtil.trim(realModelCode), text(task, "model"))
                || !(regeneration ? "regeneration" : "generation").equals(text(task, "task_type"))
                || !"video".equals(text(task, "modality"))) {
            log.warn("MiniMax H3 query task contract mismatch, taskId={}", providerTaskId);
            return anomaly(
                    raw,
                    Messages.get("error.application_core.media.provider.impl.minimax_h3_video_provider_client.8"),
                    text(task, "status"));
        }
        String providerStatus = text(task, "status");
        if (!MinimaxH3StatusMapper.isKnown(providerStatus)) {
            log.warn("MiniMax H3 query unknown status, taskId={}, status={}", providerTaskId, providerStatus);
            return anomaly(
                    raw,
                    Messages.get("error.application_core.media.provider.impl.kling_video_provider_client.6"),
                    providerStatus);
        }
        String normalized = MinimaxH3StatusMapper.normalize(providerStatus);
        String resultUrl = text(task.path("content"), "url");
        if (MinimaxH3Constants.STATUS_SUCCESS.equals(normalized) && StrUtil.isBlank(resultUrl)) {
            log.warn("MiniMax H3 succeeded task has no output URL yet, taskId={}", providerTaskId);
            return anomaly(
                    raw,
                    Messages.get("error.application_core.media.provider.impl.kling_video_provider_client.7"),
                    providerStatus);
        }
        JsonNode usage = task.path("usage");
        Integer outputSeconds = nonNegativeInteger(usage.get("output_seconds"));
        Integer inputSeconds = nonNegativeInteger(usage.get("input_seconds"));
        Integer inputImageCount = nonNegativeInteger(usage.get("input_image_count"));
        if (MinimaxH3Constants.STATUS_SUCCESS.equals(normalized) && (outputSeconds == null || outputSeconds <= 0)) {
            outputSeconds = positiveInteger(task.get("duration"));
            if (outputSeconds == null) {
                log.warn("MiniMax H3 succeeded task usage is incomplete, taskId={}", providerTaskId);
                return anomaly(
                        raw,
                        Messages.get("error.application_core.media.provider.impl.minimax_h3_video_provider_client.9"),
                        providerStatus);
            }
            log.warn("MiniMax H3 output_seconds omitted; using official task duration, taskId={}", providerTaskId);
        }
        if (MinimaxH3Constants.STATUS_SUCCESS.equals(normalized)) {
            InputUsage resolvedInput = resolveSuccessfulInputUsage(platformModelCode, inputSeconds, inputImageCount);
            if (resolvedInput == null) {
                log.warn(
                        "MiniMax H3 succeeded task input usage is unavailable or inconsistent, taskId={}, modelCode={}",
                        providerTaskId,
                        platformModelCode);
                return anomaly(
                        raw,
                        Messages.get("error.application_core.media.provider.impl.minimax_h3_video_provider_client.10"),
                        providerStatus);
            }
            inputSeconds = resolvedInput.videoSeconds();
            inputImageCount = resolvedInput.imageCount();
        }
        String error = null;
        if (MinimaxH3Constants.STATUS_FAILURE.equals(normalized)) {
            error = MinimaxH3Constants.STATUS_CANCELLED.equalsIgnoreCase(providerStatus)
                    ? "上游任务已取消"
                    : safeFailure(task);
        }
        return ProviderTaskResult.builder()
                .status(normalized)
                .resultUrl(resultUrl)
                .videoDurationSeconds(outputSeconds)
                .inputVideoSeconds(inputSeconds)
                .inputImageCount(inputImageCount)
                .errorMessage(error)
                .rawResponse(raw)
                .querySuccessful(Boolean.TRUE)
                .providerStatus(providerStatus)
                .terminalConfirmed(MinimaxH3StatusMapper.isTerminal(providerStatus))
                .build();
    }

    private static String safeFailure(JsonNode task) {
        String message = text(task.path("error"), "message");
        String normalized = StrUtil.trimToEmpty(message).toLowerCase();
        if (normalized.contains("sensitive")
                || normalized.contains("safety")
                || normalized.contains("policy")
                || normalized.contains("审核")) {
            return "生成内容未通过安全校验";
        }
        return "上游任务执行失败";
    }

    private static Integer nonNegativeInteger(JsonNode node) {
        if (node == null || node.isNull() || (!node.isNumber() && !node.isTextual())) {
            return null;
        }
        try {
            int value = new BigDecimal(node.asText())
                    .setScale(0, RoundingMode.CEILING)
                    .intValueExact();
            return value >= 0 ? value : null;
        } catch (Exception ex) {
            return null;
        }
    }

    private static Integer positiveInteger(JsonNode node) {
        Integer value = nonNegativeInteger(node);
        return value != null && value > 0 ? value : null;
    }

    private static InputUsage resolveSuccessfulInputUsage(String modelCode, Integer videoSeconds, Integer imageCount) {
        if (MinimaxH3Constants.MODEL_T2V.equals(modelCode)
                || MinimaxH3Constants.MODEL_OFFICIAL.equals(modelCode)
                || MinimaxH3Constants.MODEL_MAX_OFFICIAL.equals(modelCode)
                || "text_to_video".equals(modelCode)) {
            return knownSceneInputUsage(videoSeconds, imageCount, 0);
        }
        if (MinimaxH3Constants.MODEL_I2V_FIRST.equals(modelCode)
                || MinimaxH3Constants.MODEL_I2V_LAST.equals(modelCode)
                || "image_to_video".equals(modelCode)
                || "last_frame_to_video".equals(modelCode)) {
            return knownSceneInputUsage(videoSeconds, imageCount, 1);
        }
        if (MinimaxH3Constants.MODEL_I2V_FIRST_LAST.equals(modelCode) || "start_end_to_video".equals(modelCode)) {
            return knownSceneInputUsage(videoSeconds, imageCount, 2);
        }
        if ("video_enhance".equals(modelCode)
                || MinimaxH3Constants.MODEL_REFERENCE.equals(modelCode)
                || "reference_to_video".equals(modelCode)) {
            return videoSeconds != null && imageCount != null ? new InputUsage(videoSeconds, imageCount) : null;
        }
        return null;
    }

    private static InputUsage knownSceneInputUsage(Integer videoSeconds, Integer imageCount, int expectedImages) {
        if ((videoSeconds != null && videoSeconds != 0) || (imageCount != null && imageCount > expectedImages)) {
            return null;
        }
        return new InputUsage(0, imageCount == null ? expectedImages : imageCount);
    }

    private static String text(JsonNode node, String field) {
        if (node == null || !node.isObject()) {
            return null;
        }
        String value = node.path(field).asText(null);
        return StrUtil.trimToNull(value);
    }

    private static ProviderTaskResult anomaly(String raw, String message, String providerStatus) {
        return ProviderTaskResult.builder()
                .status(MinimaxH3Constants.STATUS_PROCESSING)
                .errorMessage(message)
                .rawResponse(raw)
                .querySuccessful(Boolean.FALSE)
                .providerStatus(providerStatus)
                .terminalConfirmed(Boolean.FALSE)
                .build();
    }

    protected HttpResult doPost(String url, String apiKey, String body) {
        try (HttpResponse response = HttpRequest.post(url)
                .header("Authorization", MinimaxH3Constants.AUTH_PREFIX + apiKey.trim())
                .header("Content-Type", "application/json")
                .body(body)
                .timeout(MinimaxH3Constants.HTTP_TIMEOUT_MS)
                .execute()) {
            return new HttpResult(response.getStatus(), response.body());
        }
    }

    private HttpResult doGet(String url, String apiKey) {
        try (HttpResponse response = HttpRequest.get(url)
                .header("Authorization", MinimaxH3Constants.AUTH_PREFIX + apiKey.trim())
                .header("Content-Type", "application/json")
                .timeout(MinimaxH3Constants.HTTP_TIMEOUT_MS)
                .execute()) {
            return new HttpResult(response.getStatus(), response.body());
        }
    }

    static String buildSubmitUrl(AiModelConfigVo config) {
        try {
            return ProviderEndpointUtils.buildSubmitUrl(config.getBaseUrl(), config.getApiSuffix());
        } catch (IllegalArgumentException ex) {
            log.warn(
                    "MiniMax H3 submit path rejected, modelCode={}, reason={}", config.getModelCode(), ex.getMessage());
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.minimax_h3_video_provider_client.1"));
        }
    }

    static String buildQueryUrl(AiModelConfigVo config, String providerTaskId) {
        try {
            return ProviderEndpointUtils.buildTaskQueryUrl(
                    config.getBaseUrl(), config.getTaskQuerySuffix(), providerTaskId);
        } catch (IllegalArgumentException ex) {
            log.warn("MiniMax H3 query path rejected, modelCode={}, reason={}", config.getModelCode(), ex.getMessage());
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.minimax_h3_video_provider_client.2"));
        }
    }

    public static void validateBaseUrl(AiModelConfigVo config) {
        if (config == null || StrUtil.isBlank(config.getBaseUrl())) {
            log.warn("MiniMax H3 base URL is missing, modelCode={}", config == null ? null : config.getModelCode());
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.minimax_h3_video_provider_client.3"));
        }
        try {
            ProviderEndpointUtils.buildSubmitUrl(config.getBaseUrl(), config.getApiSuffix());
            ProviderEndpointUtils.normalizeTaskQueryTemplate(config.getTaskQuerySuffix());
        } catch (IllegalArgumentException ex) {
            log.warn(
                    "MiniMax H3 base URL cannot be parsed, modelCode={}, error={}",
                    config.getModelCode(),
                    ex.getClass().getSimpleName());
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.minimax_h3_video_provider_client.4"));
        }
    }

    protected static void requireApiKey(String apiKey) {
        if (StrUtil.isBlank(apiKey)) {
            log.warn("MiniMax H3 API key is missing");
            throw cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.notSent(
                    Messages.get("error.application_core.media.provider.impl.minimax_h3_video_provider_client.11"));
        }
    }

    protected record HttpResult(int statusCode, String body) {}

    private record InputUsage(int videoSeconds, int imageCount) {}
}
