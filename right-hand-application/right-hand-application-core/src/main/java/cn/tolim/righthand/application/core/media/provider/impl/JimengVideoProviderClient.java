package cn.tolim.righthand.application.core.media.provider.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.constants.JimengConstants;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.ModelCodeResolver;
import cn.tolim.righthand.application.core.media.provider.ProviderResponseHelper;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.provider.ReferenceImageLimiter;
import cn.tolim.righthand.application.core.media.provider.ReferencePromptSanitizer;
import cn.tolim.righthand.application.core.media.provider.VideoProviderClient;
import cn.tolim.righthand.application.core.media.provider.volcengine.VolcengineVisualSigner;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class JimengVideoProviderClient implements VideoProviderClient {

    @Override
    public String protocol() {
        return JimengConstants.PROTOCOL_VIDEO;
    }

    @Override
    public boolean supportsProviderCode(String providerCode) {
        return providerCode != null && JimengConstants.PROVIDER_CODE.equalsIgnoreCase(providerCode.trim());
    }

    @Override
    public ProviderSubmitResult submit(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        ReferencePromptSanitizer.sanitizeInPlace(request, ReferenceImageLimiter.resolveMax(modelConfig, 0), 0);
        String modelCode = resolveEffectiveModel(modelConfig, request);
        List<String> imageUrls = resolveFrameImages(request, modelCode);
        String reqKey =
                cn.tolim.righthand.application.core.model.definition.ModelConfiguredRequestBody.configuredRequestKey(
                        modelConfig, request);
        if (reqKey == null) {
            int scenarioFrames = imageUrls.size();
            if (modelConfig.getCapabilityCode() != null)
                scenarioFrames = switch (modelConfig.getGenerateMode()) {
                    case "text_to_video" -> 0;
                    case "image_to_video" -> 1;
                    case "start_end_to_video" -> 2;
                    default -> throw new IllegalArgumentException("即梦视频能力未配置服务标识");
                };
            reqKey = resolveSubmitReqKey(modelCode, scenarioFrames, resolveResolution(request));
        }

        Map<String, Object> body = buildSubmitBody(reqKey, modelCode, request, imageUrls);
        body = cn.tolim.righthand.application.core.model.definition.ModelConfiguredRequestBody.apply(
                modelConfig, body, request);
        applyBase64FramesIfEnabled(body, modelConfig);

        String raw;
        try {
            raw = doSignedPost(modelConfig, JimengConstants.ACTION_SUBMIT, body);
        } catch (IllegalArgumentException e) {
            log.error("即梦视频提交参数异常, modelCode={}, msg={}", modelCode, e.getMessage());
            throw e;
        } catch (Exception e) {
            log.error("即梦视频提交网络/签名异常, modelCode={}", modelCode, e);
            return ProviderSubmitResult.builder().rawResponse(e.getMessage()).build();
        }

        JsonNode root = ProviderResponseHelper.readTree(raw);
        int code = readCode(root);
        if (code != JimengConstants.RESP_CODE_SUCCESS) {
            String errMsg = ProviderResponseHelper.readText(root, JimengConstants.RESP_MESSAGE);
            String requestId = ProviderResponseHelper.readText(root, JimengConstants.RESP_REQUEST_ID);
            log.error("即梦视频提交失败, modelCode={}, code={}, message={}, request_id={}", modelCode, code, errMsg, requestId);
            return ProviderSubmitResult.builder().rawResponse(raw).build();
        }
        String taskId = ProviderResponseHelper.readText(
                root, JimengConstants.RESP_DATA + "." + JimengConstants.RESP_TASK_ID, JimengConstants.RESP_TASK_ID);
        if (StrUtil.isBlank(taskId)) {
            log.error("即梦视频提交成功但未返回 task_id, modelCode={}, responseLen={}", modelCode, StringUtils.length(raw));
            return ProviderSubmitResult.builder().rawResponse(raw).build();
        }

        log.info("即梦视频提交成功, modelCode={}, reqKey={}, taskId={}", modelCode, reqKey, taskId);
        return ProviderSubmitResult.builder()
                .providerTaskId(taskId + JimengConstants.VIDEO_TASK_ID_REQ_KEY_SEPARATOR + reqKey)
                .rawResponse(raw)
                .build();
    }

    @Override
    public ProviderTaskResult query(AiModelConfigVo modelConfig, String providerTaskId) {
        String modelCode = ModelCodeResolver.resolveUpstreamModel(modelConfig, null);
        String taskId = providerTaskId;
        String reqKey = null;
        if (StrUtil.isNotBlank(providerTaskId)
                && providerTaskId.contains(JimengConstants.VIDEO_TASK_ID_REQ_KEY_SEPARATOR)) {
            int sep = providerTaskId.indexOf(JimengConstants.VIDEO_TASK_ID_REQ_KEY_SEPARATOR);
            taskId = providerTaskId.substring(0, sep);
            reqKey = providerTaskId.substring(sep + 1);
        }
        if (StrUtil.isBlank(reqKey)) {
            try {
                reqKey = resolveFallbackReqKey(modelCode);
            } catch (IllegalArgumentException e) {
                log.error("即梦视频查询配置错误, modelCode={}, taskId={}, msg={}", modelCode, providerTaskId, e.getMessage());
                return queryAnomaly(null, e.getMessage(), null);
            }
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put(JimengConstants.JSON_REQ_KEY, reqKey);
        body.put(JimengConstants.JSON_TASK_ID, taskId);

        String raw;
        try {
            raw = doSignedPost(modelConfig, JimengConstants.ACTION_QUERY, body);
        } catch (IllegalArgumentException e) {
            log.error("即梦视频查询参数/配置错误, modelCode={}, taskId={}, msg={}", modelCode, providerTaskId, e.getMessage());
            return queryAnomaly(null, StrUtil.blankToDefault(e.getMessage(), "即梦查询失败"), null);
        } catch (IllegalStateException e) {
            log.error("即梦视频签名环境错误, modelCode={}, taskId={}, msg={}", modelCode, providerTaskId, e.getMessage());
            return queryAnomaly(null, StrUtil.blankToDefault(e.getMessage(), "即梦查询失败"), null);
        } catch (Exception e) {
            log.error("即梦视频查询瞬时异常, modelCode={}, taskId={}", modelCode, providerTaskId, e);
            return queryAnomaly(null, e.getMessage(), null);
        }

        JsonNode root = ProviderResponseHelper.readTree(raw);
        if (root == null) {
            return queryAnomaly(raw, "上游响应非JSON", null);
        }
        int code = readCode(root);
        String vendorStatus =
                ProviderResponseHelper.readText(root, JimengConstants.RESP_DATA + "." + JimengConstants.RESP_STATUS);
        if (code != JimengConstants.RESP_CODE_SUCCESS) {
            String message = ProviderResponseHelper.readText(root, JimengConstants.RESP_MESSAGE);
            String requestId = ProviderResponseHelper.readText(root, JimengConstants.RESP_REQUEST_ID);
            log.error(
                    "即梦视频查询失败, modelCode={}, taskId={}, code={}, message={}, request_id={}",
                    modelCode,
                    providerTaskId,
                    code,
                    message,
                    requestId);
            if (isDocumentedTerminalStatus(vendorStatus)) {
                return ProviderTaskResult.builder()
                        .status(JimengConstants.TASK_STATUS_FAILED)
                        .errorMessage(StrUtil.blankToDefault(message, "即梦任务失败"))
                        .rawResponse(raw)
                        .querySuccessful(Boolean.TRUE)
                        .providerStatus(vendorStatus)
                        .terminalConfirmed(Boolean.TRUE)
                        .build();
            }
            return queryAnomaly(raw, StrUtil.blankToDefault(message, "即梦查询失败"), vendorStatus);
        }

        if (!isKnownStatus(vendorStatus)) {
            return queryAnomaly(
                    raw, StrUtil.isBlank(vendorStatus) ? "上游响应缺少状态" : "上游返回未知状态:" + vendorStatus, vendorStatus);
        }
        String normalized = normalizeStatus(vendorStatus);
        String resultUrl = null;
        if (JimengConstants.TASK_STATUS_SUCCEEDED.equals(normalized)) {
            resultUrl = ProviderResponseHelper.readText(
                    root, JimengConstants.RESP_DATA + "." + JimengConstants.RESP_VIDEO_URL);
            if (StrUtil.isBlank(resultUrl)) {
                resultUrl = ProviderResponseHelper.findFirstUrl(root);
            }
            if (StrUtil.isBlank(resultUrl)) {
                log.error(
                        "即梦视频 status=done 但未解析到 video_url, modelCode={}, taskId={}, responseLen={}",
                        modelCode,
                        providerTaskId,
                        StringUtils.length(raw));
                return queryAnomaly(raw, "上游成功但结果链接未就绪", vendorStatus);
            }
        }

        return ProviderTaskResult.builder()
                .status(normalized)
                .resultUrl(resultUrl)
                .rawResponse(raw)
                .querySuccessful(Boolean.TRUE)
                .providerStatus(vendorStatus)
                .terminalConfirmed(isDocumentedTerminalStatus(vendorStatus))
                .build();
    }

    private Map<String, Object> buildSubmitBody(
            String reqKey, String modelCode, MediaVideoGenerateRequest request, List<String> imageUrls) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put(JimengConstants.JSON_REQ_KEY, reqKey);

        boolean hasImage = !imageUrls.isEmpty();
        if (hasImage) {
            body.put(JimengConstants.JSON_IMAGE_URLS, imageUrls);
        }

        String prompt = request == null ? null : request.getPrompt();
        if (StrUtil.isNotBlank(prompt)) {
            if (prompt.length() > JimengConstants.VIDEO_PROMPT_MAX_LENGTH) {
                throw invalidParameter("提示词长度超过即梦视频模型上限", "提示词过长");
            }
            body.put(JimengConstants.JSON_PROMPT, prompt);
        }

        boolean isPro = JimengConstants.VIDEO_MODEL_CODE_V30_PRO.equalsIgnoreCase(modelCode);
        if (StrUtil.isBlank(prompt) && (!isPro || !hasImage)) {
            log.error("即梦视频提交缺少 prompt, modelCode={}, hasImage={}", modelCode, hasImage);
            throw new IllegalArgumentException("缺少提示词");
        }

        body.put(JimengConstants.JSON_FRAMES, resolveFrames(request));

        if (!hasImage) {
            String aspectRatio = (request != null && StrUtil.isNotBlank(request.getAspectRatio()))
                    ? request.getAspectRatio().trim()
                    : JimengConstants.VIDEO_DEFAULT_ASPECT_RATIO;
            body.put(JimengConstants.JSON_ASPECT_RATIO, aspectRatio);
        }

        if (request != null && request.getOptions() != null) {
            Object seed = request.getOptions().get(JimengConstants.OPTIONS_SEED);
            if (seed != null) {
                body.put(JimengConstants.JSON_SEED, seed);
            }
        }
        return body;
    }

    private void applyBase64FramesIfEnabled(Map<String, Object> body, AiModelConfigVo modelConfig) {
        if (!cn.tolim.righthand.application.core.media.provider.ReferenceImageBase64Support.isBase64Enabled(
                modelConfig)) {
            return;
        }
        Object urlsObj = body.get(JimengConstants.JSON_IMAGE_URLS);
        if (!(urlsObj instanceof List<?> list) || list.isEmpty()) {
            return;
        }
        List<String> urls = new ArrayList<>();
        for (Object item : list) {
            if (!(item instanceof String value) || value.isBlank())
                throw cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.notSent(
                        "参考图列表包含无效图片");
            urls.add(value);
        }
        List<String> rawBase64s =
                cn.tolim.righthand.application.core.media.provider.ReferenceImageBase64Support.toRawBase64s(urls);
        body.remove(JimengConstants.JSON_IMAGE_URLS);
        body.put(JimengConstants.JSON_BINARY_DATA_BASE64, rawBase64s);
        log.info("即梦视频帧图按 binary_data_base64 下发, count={}", rawBase64s.size());
    }

    private List<String> resolveFrameImages(MediaVideoGenerateRequest request, String modelCode) {
        if (request == null) {
            return Collections.emptyList();
        }
        String firstFrame = StrUtil.isBlank(request.getImageUrl())
                ? null
                : request.getImageUrl().trim();
        String lastFrame = resolveLastFrameUrl(request.getOptions());

        boolean isPro = JimengConstants.VIDEO_MODEL_CODE_V30_PRO.equalsIgnoreCase(modelCode);
        if (StrUtil.isNotBlank(lastFrame)) {
            if (isPro) {
                log.error("即梦视频3.0Pro 不支持尾帧, modelCode={}", modelCode);
                throw new IllegalArgumentException("尾帧不支持");
            }
            if (StrUtil.isBlank(firstFrame)) {
                log.error("即梦视频首尾帧缺少首帧图, modelCode={}", modelCode);
                throw new IllegalArgumentException("缺少首帧图");
            }
            List<String> pair = new ArrayList<>(2);
            pair.add(firstFrame);
            pair.add(lastFrame.trim());
            return pair;
        }
        if (StrUtil.isBlank(firstFrame)) {
            return Collections.emptyList();
        }
        List<String> single = new ArrayList<>(1);
        single.add(firstFrame);
        return single;
    }

    private String resolveLastFrameUrl(Map<String, Object> options) {
        if (options == null || options.isEmpty()) {
            return null;
        }
        for (String key : new String[] {"lastFrameImageUrl", "endImageUrl", "end_image_url"}) {
            Object v = options.get(key);
            if (v != null && StrUtil.isNotBlank(String.valueOf(v))) {
                return String.valueOf(v);
            }
        }
        return null;
    }

    private String resolveResolution(MediaVideoGenerateRequest request) {
        if (request != null && request.getOptions() != null) {
            Object v = request.getOptions().get(JimengConstants.OPTIONS_RESOLUTION);
            if (v != null && StrUtil.isNotBlank(String.valueOf(v))) {
                String normalized = String.valueOf(v).trim().toUpperCase(Locale.ROOT);
                if (JimengConstants.VIDEO_RESOLUTION_1080P.equals(normalized)) {
                    return JimengConstants.VIDEO_RESOLUTION_1080P;
                }
                if (JimengConstants.VIDEO_RESOLUTION_720P.equals(normalized)) {
                    return JimengConstants.VIDEO_RESOLUTION_720P;
                }
                throw invalidParameter("即梦视频分辨率不在 720P/1080P 枚举内", "分辨率不支持");
            }
        }
        return JimengConstants.VIDEO_RESOLUTION_720P;
    }

    private int resolveFrames(MediaVideoGenerateRequest request) {
        int seconds = (request != null && request.getDurationSeconds() != null && request.getDurationSeconds() > 0)
                ? request.getDurationSeconds()
                : JimengConstants.VIDEO_DEFAULT_DURATION_SECONDS;
        if (seconds != JimengConstants.VIDEO_DURATION_SHORT_SECONDS
                && seconds != JimengConstants.VIDEO_DURATION_LONG_SECONDS) {
            throw invalidParameter("即梦视频时长不在 5/10 秒枚举内", "视频时长不支持");
        }
        return JimengConstants.VIDEO_FRAMES_PER_SECOND_FACTOR * seconds + 1;
    }

    private String doSignedPost(AiModelConfigVo modelConfig, String action, Map<String, Object> body) {
        if (Objects.isNull(modelConfig)
                || StrUtil.isBlank(modelConfig.getApiKey())
                || StrUtil.isBlank(modelConfig.getApiSecret())) {
            throw new IllegalArgumentException("即梦未配置 AK/SK");
        }
        String requestPath = resolveSignedPath(modelConfig.getApiSuffix());
        String fullUrl = ProviderEndpointUtils.buildSubmitUrl(modelConfig.getBaseUrl(), requestPath);
        String host = URI.create(fullUrl).getHost();

        Map<String, String> query = new LinkedHashMap<>();
        query.put(JimengConstants.QUERY_ACTION, action);
        query.put(JimengConstants.QUERY_VERSION, JimengConstants.API_VERSION);
        String queryString = JimengConstants.QUERY_ACTION
                + '='
                + action
                + '&'
                + JimengConstants.QUERY_VERSION
                + '='
                + JimengConstants.API_VERSION;
        fullUrl = fullUrl + '?' + queryString;

        String payload = JSONUtil.toJsonStr(body);

        Map<String, String> signedHeaders = VolcengineVisualSigner.sign(
                modelConfig.getApiKey(),
                modelConfig.getApiSecret(),
                JimengConstants.REGION,
                JimengConstants.SERVICE,
                host,
                "POST",
                requestPath,
                query,
                JimengConstants.CONTENT_TYPE_JSON,
                payload);

        HttpRequest post = HttpRequest.post(fullUrl).body(payload).timeout(JimengConstants.HTTP_TIMEOUT_MS);
        for (Map.Entry<String, String> entry : signedHeaders.entrySet()) {
            post.header(entry.getKey(), entry.getValue(), true);
        }
        try (HttpResponse response = post.execute()) {
            String raw = response.body();
            if (!response.isOk()) {
                log.error("即梦视频 HTTP 非 2xx, status={}, responseLen={}", response.getStatus(), StringUtils.length(raw));
            }
            return raw;
        }
    }

    private String resolveSignedPath(String apiSuffix) {
        String normalized = ProviderEndpointUtils.normalizeSubmitPath(apiSuffix);
        if (normalized.contains("?")) {
            log.warn("即梦视频端点校验失败, reason=query");
            throw new IllegalArgumentException("即梦路径无效");
        }
        return normalized;
    }

    private int readCode(JsonNode root) {
        if (root == null) {
            return 0;
        }
        JsonNode node = root.get(JimengConstants.RESP_CODE);
        return (node == null || !node.isNumber()) ? 0 : node.asInt();
    }

    private String normalizeStatus(String vendorStatus) {
        if (StrUtil.isBlank(vendorStatus)) {
            return JimengConstants.TASK_STATUS_PROCESSING;
        }
        String lower = vendorStatus.toLowerCase();
        if (JimengConstants.VENDOR_STATUS_DONE.equals(lower)) {
            return JimengConstants.TASK_STATUS_SUCCEEDED;
        }
        if (JimengConstants.VENDOR_STATUS_NOT_FOUND.equals(lower)
                || JimengConstants.VENDOR_STATUS_EXPIRED.equals(lower)) {
            return JimengConstants.TASK_STATUS_FAILED;
        }
        return JimengConstants.TASK_STATUS_PROCESSING;
    }

    private boolean isKnownStatus(String vendorStatus) {
        if (StrUtil.isBlank(vendorStatus)) {
            return false;
        }
        String lower = vendorStatus.trim().toLowerCase(Locale.ROOT);
        return JimengConstants.VENDOR_STATUS_IN_QUEUE.equals(lower)
                || JimengConstants.VENDOR_STATUS_GENERATING.equals(lower)
                || JimengConstants.VENDOR_STATUS_DONE.equals(lower)
                || JimengConstants.VENDOR_STATUS_NOT_FOUND.equals(lower)
                || JimengConstants.VENDOR_STATUS_EXPIRED.equals(lower);
    }

    private boolean isDocumentedTerminalStatus(String vendorStatus) {
        if (StrUtil.isBlank(vendorStatus)) {
            return false;
        }
        String lower = vendorStatus.trim().toLowerCase(Locale.ROOT);
        return JimengConstants.VENDOR_STATUS_DONE.equals(lower)
                || JimengConstants.VENDOR_STATUS_NOT_FOUND.equals(lower)
                || JimengConstants.VENDOR_STATUS_EXPIRED.equals(lower);
    }

    private ProviderTaskResult queryAnomaly(String raw, String message, String providerStatus) {
        return ProviderTaskResult.builder()
                .status(JimengConstants.TASK_STATUS_PROCESSING)
                .errorMessage(StrUtil.blankToDefault(message, "上游状态待确认"))
                .rawResponse(raw)
                .querySuccessful(Boolean.FALSE)
                .providerStatus(providerStatus)
                .terminalConfirmed(Boolean.FALSE)
                .build();
    }

    private static IllegalArgumentException invalidParameter(String detail, String userMessage) {
        log.info("即梦视频参数校验失败: {}", detail);
        return new IllegalArgumentException(userMessage);
    }

    private String resolveEffectiveModel(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        return ModelCodeResolver.resolveUpstreamModel(modelConfig, request == null ? null : request.getModelName());
    }

    private String resolveSubmitReqKey(String modelCode, int frameImageCount, String resolution) {
        if (StrUtil.isBlank(modelCode)) {
            log.error("即梦视频 modelCode 为空");
            throw new IllegalArgumentException("缺少模型");
        }
        String lower = modelCode.toLowerCase(Locale.ROOT);
        if (JimengConstants.VIDEO_MODEL_CODE_V30_PRO.equals(lower)) {
            return JimengConstants.VIDEO_REQ_KEY_V30_PRO;
        }
        if (JimengConstants.VIDEO_MODEL_CODE_V30.equals(lower)) {
            boolean is1080 = JimengConstants.VIDEO_RESOLUTION_1080P.equalsIgnoreCase(resolution);
            if (frameImageCount >= 2) {
                return is1080
                        ? JimengConstants.VIDEO_REQ_KEY_V30_I2V_FIRST_TAIL_1080
                        : JimengConstants.VIDEO_REQ_KEY_V30_I2V_FIRST_TAIL_720;
            }
            if (frameImageCount == 1) {
                return is1080
                        ? JimengConstants.VIDEO_REQ_KEY_V30_I2V_FIRST_1080
                        : JimengConstants.VIDEO_REQ_KEY_V30_I2V_FIRST_720;
            }
            return is1080 ? JimengConstants.VIDEO_REQ_KEY_V30_T2V_1080 : JimengConstants.VIDEO_REQ_KEY_V30_T2V_720;
        }
        log.error("即梦视频 modelCode 未在固定映射中, modelCode={}", modelCode);
        throw new IllegalArgumentException("模型不支持");
    }

    private String resolveFallbackReqKey(String modelCode) {
        if (StrUtil.isBlank(modelCode)) {
            log.error("即梦视频 modelCode 为空");
            throw new IllegalArgumentException("缺少模型");
        }
        String reqKey = JimengConstants.VIDEO_MODEL_CODE_TO_REQ_KEY.get(modelCode.toLowerCase(Locale.ROOT));
        if (StrUtil.isBlank(reqKey)) {
            log.error("即梦视频 modelCode 未在固定映射中, modelCode={}", modelCode);
            throw new IllegalArgumentException("模型不支持");
        }
        return reqKey;
    }
}
