package cn.tolim.righthand.application.core.media.provider.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.constants.JimengConstants;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.ImageProviderClient;
import cn.tolim.righthand.application.core.media.provider.ProviderResponseHelper;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.provider.ReferenceImageLimiter;
import cn.tolim.righthand.application.core.media.provider.ReferencePromptSanitizer;
import cn.tolim.righthand.application.core.media.provider.volcengine.VolcengineVisualSigner;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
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
public class JimengImageProviderClient implements ImageProviderClient {

    private static final Map<String, int[]> JIMENG_RATIO_TO_2K_SIZE;
    private static final Map<String, int[]> JIMENG_RATIO_TO_1K_SIZE;
    private static final Map<String, int[]> JIMENG_RATIO_TO_1K_SIZE_V31;
    private static final Map<String, int[]> JIMENG_RATIO_TO_4K_SIZE_V40;
    private static final Map<String, int[]> JIMENG_RATIO_TO_4K_SIZE_V46;

    private static final int V31_DEFAULT_DIMENSION = 1328;
    private static final int V31_2K_DIMENSION = 2048;

    static {
        Map<String, int[]> m2k = new HashMap<>();
        m2k.put("1:1", new int[] {2048, 2048});
        m2k.put("4:3", new int[] {2304, 1728});
        m2k.put("3:4", new int[] {1728, 2304});
        m2k.put("3:2", new int[] {2496, 1664});
        m2k.put("2:3", new int[] {1664, 2496});
        m2k.put("16:9", new int[] {2560, 1440});
        m2k.put("9:16", new int[] {1440, 2560});
        m2k.put("21:9", new int[] {3024, 1296});
        m2k.put("9:21", new int[] {1296, 3024});
        JIMENG_RATIO_TO_2K_SIZE = Collections.unmodifiableMap(m2k);

        Map<String, int[]> m1k = new HashMap<>();
        m1k.put("1:1", new int[] {1024, 1024});
        m1k.put("4:3", new int[] {1184, 896});
        m1k.put("3:4", new int[] {896, 1184});
        m1k.put("3:2", new int[] {1264, 832});
        m1k.put("2:3", new int[] {832, 1264});
        m1k.put("16:9", new int[] {1376, 768});
        m1k.put("9:16", new int[] {768, 1376});
        m1k.put("21:9", new int[] {1568, 672});
        m1k.put("9:21", new int[] {672, 1568});
        JIMENG_RATIO_TO_1K_SIZE = Collections.unmodifiableMap(m1k);

        Map<String, int[]> m1kV31 = new HashMap<>();
        m1kV31.put("1:1", new int[] {1328, 1328});
        m1kV31.put("4:3", new int[] {1472, 1104});
        m1kV31.put("3:4", new int[] {1104, 1472});
        m1kV31.put("3:2", new int[] {1584, 1056});
        m1kV31.put("2:3", new int[] {1056, 1584});
        m1kV31.put("16:9", new int[] {1664, 936});
        m1kV31.put("9:16", new int[] {936, 1664});
        m1kV31.put("21:9", new int[] {2016, 864});
        m1kV31.put("9:21", new int[] {864, 2016});
        JIMENG_RATIO_TO_1K_SIZE_V31 = Collections.unmodifiableMap(m1kV31);

        Map<String, int[]> m4kV40 = new HashMap<>();
        m4kV40.put("1:1", new int[] {4096, 4096});
        m4kV40.put("4:3", new int[] {4694, 3520});
        m4kV40.put("3:4", new int[] {3520, 4694});
        m4kV40.put("3:2", new int[] {4992, 3328});
        m4kV40.put("2:3", new int[] {3328, 4992});
        m4kV40.put("16:9", new int[] {5404, 3040});
        m4kV40.put("9:16", new int[] {3040, 5404});
        m4kV40.put("21:9", new int[] {6198, 2656});
        m4kV40.put("9:21", new int[] {2656, 6198});
        JIMENG_RATIO_TO_4K_SIZE_V40 = Collections.unmodifiableMap(m4kV40);

        Map<String, int[]> m4kV46 = new HashMap<>();
        m4kV46.put("1:1", new int[] {4096, 4096});
        m4kV46.put("4:3", new int[] {4693, 3520});
        m4kV46.put("3:4", new int[] {3520, 4693});
        m4kV46.put("3:2", new int[] {4992, 3328});
        m4kV46.put("2:3", new int[] {3328, 4992});
        m4kV46.put("16:9", new int[] {5404, 3040});
        m4kV46.put("9:16", new int[] {3040, 5404});
        m4kV46.put("21:9", new int[] {6197, 2656});
        m4kV46.put("9:21", new int[] {2656, 6197});
        JIMENG_RATIO_TO_4K_SIZE_V46 = Collections.unmodifiableMap(m4kV46);
    }

    @Override
    public InputDelivery inputDelivery(AiModelConfigVo config, MediaImageGenerateRequest request) {
        return cn.tolim.righthand.application.core.media.provider.ReferenceImageBase64Support.isBase64Enabled(config)
                ? InputDelivery.INLINE
                : InputDelivery.URL;
    }

    @Override
    public String protocol() {
        return JimengConstants.PROTOCOL_IMAGE;
    }

    @Override
    public Integer fallbackMaxReferenceImages(AiModelConfigVo modelConfig) {
        String modelCode = modelConfig == null ? null : modelConfig.getModelCode();
        return JimengConstants.MODEL_CODE_ULTRA.equalsIgnoreCase(modelCode)
                ? JimengConstants.MAX_REF_IMAGES_ULTRA
                : (JimengConstants.MODEL_CODE_V46.equalsIgnoreCase(modelCode)
                        ? JimengConstants.MAX_REF_IMAGES_V46
                        : JimengConstants.MAX_REF_IMAGES_V40);
    }

    private static final int JIMENG_SUBMIT_MAX_ATTEMPTS = 3;
    private static final long JIMENG_SUBMIT_RETRY_BACKOFF_MS = 2000L;
    private static final int JIMENG_CODE_CONCURRENT_LIMIT = 50430;

    @Override
    public boolean supportsProviderCode(String providerCode) {
        return providerCode != null && JimengConstants.PROVIDER_CODE.equalsIgnoreCase(providerCode.trim());
    }

    @Override
    public ProviderSubmitResult submit(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
        String modelCode = resolveEffectiveModel(modelConfig, request);
        String reqKey =
                cn.tolim.righthand.application.core.model.definition.ModelConfiguredRequestBody.configuredRequestKey(
                        modelConfig, request);
        if (reqKey == null) reqKey = resolveReqKey(modelCode);

        List<String> imageInputs = resolveImageInputs(request);
        int jimengMaxRef = JimengConstants.MODEL_CODE_ULTRA.equalsIgnoreCase(modelCode)
                ? JimengConstants.MAX_REF_IMAGES_ULTRA
                : (JimengConstants.MODEL_CODE_V46.equalsIgnoreCase(modelCode)
                        ? JimengConstants.MAX_REF_IMAGES_V46
                        : JimengConstants.MAX_REF_IMAGES_V40);
        imageInputs = ReferenceImageLimiter.limit(imageInputs, modelConfig, jimengMaxRef, "即梦-" + modelCode);
        ReferencePromptSanitizer.sanitizeInPlace(request, imageInputs.size());
        boolean useBase64 =
                cn.tolim.righthand.application.core.media.provider.ReferenceImageBase64Support.isBase64Enabled(
                        modelConfig);
        if (useBase64 && CollectionUtil.isNotEmpty(imageInputs)) {
            imageInputs = cn.tolim.righthand.application.core.media.provider.ReferenceImageBase64Support.toRawBase64s(
                    imageInputs);
            log.info(Messages.get(
                    "log.application_core.media.provider.impl.jimeng_image_provider_client.1",
                    modelCode,
                    imageInputs.size()));
        } else {
            useBase64 = false;
        }
        Map<String, Object> body = buildSubmitBody(modelCode, reqKey, request, imageInputs, useBase64);
        body = cn.tolim.righthand.application.core.model.definition.ModelConfiguredRequestBody.apply(
                modelConfig, body, request);

        boolean isImg2Img = CollectionUtil.isNotEmpty(imageInputs);
        log.info(Messages.get(
                "log.application_core.media.provider.impl.jimeng_image_provider_client.2",
                modelCode,
                reqKey,
                body.containsKey(JimengConstants.JSON_PROMPT)
                        ? String.valueOf(body.get(JimengConstants.JSON_PROMPT)).length()
                        : 0,
                imageInputs.size(),
                isImg2Img
                        ? Messages.get("error.application_core.media.provider.impl.gemini_image_provider_client.5")
                        : Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.28"),
                body.get(JimengConstants.JSON_WIDTH),
                body.get(JimengConstants.JSON_HEIGHT),
                body.get(JimengConstants.JSON_SIZE),
                body.get(JimengConstants.JSON_FORCE_SINGLE)));

        String raw = null;
        JsonNode root = null;
        int code = JimengConstants.RESP_CODE_SUCCESS;
        for (int attempt = 1; ; attempt++) {
            try {
                raw = doSignedPost(modelConfig, JimengConstants.ACTION_SUBMIT, body);
            } catch (IllegalArgumentException e) {
                log.error(Messages.get(
                        "log.application_core.media.provider.impl.jimeng_image_provider_client.3",
                        modelCode,
                        e.getMessage()));
                throw e;
            } catch (Exception e) {
                if (attempt < JIMENG_SUBMIT_MAX_ATTEMPTS) {
                    log.warn(Messages.get(
                            "log.application_core.media.provider.impl.jimeng_image_provider_client.4",
                            modelCode,
                            attempt,
                            JIMENG_SUBMIT_MAX_ATTEMPTS,
                            e.getMessage()));
                    sleepBackoff(attempt);
                    continue;
                }
                log.error(
                        Messages.get(
                                "log.application_core.media.provider.impl.jimeng_image_provider_client.5",
                                modelCode,
                                attempt),
                        e);
                return ProviderSubmitResult.builder()
                        .rawResponse(e.getMessage())
                        .build();
            }

            root = ProviderResponseHelper.readTree(raw);
            code = readCode(root);
            if (code == JimengConstants.RESP_CODE_SUCCESS) {
                break;
            }
            if (isTransientSubmitFailure(code, raw) && attempt < JIMENG_SUBMIT_MAX_ATTEMPTS) {
                log.warn(Messages.get(
                        "log.application_core.media.provider.impl.jimeng_image_provider_client.6",
                        modelCode,
                        code,
                        attempt,
                        JIMENG_SUBMIT_MAX_ATTEMPTS,
                        StringUtils.length(raw)));
                sleepBackoff(attempt);
                continue;
            }
            String errMsg = ProviderResponseHelper.readText(root, JimengConstants.RESP_MESSAGE);
            String requestId = ProviderResponseHelper.readText(root, JimengConstants.RESP_REQUEST_ID);
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.jimeng_image_provider_client.7",
                    modelCode,
                    code,
                    errMsg,
                    requestId,
                    attempt,
                    body.containsKey(JimengConstants.JSON_PROMPT)
                            ? String.valueOf(body.get(JimengConstants.JSON_PROMPT))
                                    .length()
                            : 0,
                    imageInputs.size()));
            return ProviderSubmitResult.builder().rawResponse(raw).build();
        }

        String taskId = ProviderResponseHelper.readText(
                root, JimengConstants.RESP_DATA + "." + JimengConstants.RESP_TASK_ID, JimengConstants.RESP_TASK_ID);
        if (StrUtil.isBlank(taskId)) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.jimeng_image_provider_client.8",
                    modelCode,
                    StringUtils.length(raw)));
            return ProviderSubmitResult.builder().rawResponse(raw).build();
        }

        log.info(Messages.get(
                "log.application_core.media.provider.impl.jimeng_image_provider_client.9", modelCode, reqKey, taskId));
        return ProviderSubmitResult.builder()
                .providerTaskId(
                        modelConfig.getCapabilityCode() == null
                                ? taskId
                                : taskId + JimengConstants.VIDEO_TASK_ID_REQ_KEY_SEPARATOR + reqKey)
                .rawResponse(raw)
                .build();
    }

    private boolean isTransientSubmitFailure(int code, String raw) {
        if (code == JIMENG_CODE_CONCURRENT_LIMIT) {
            return true;
        }
        if (StrUtil.isBlank(raw)) {
            return false;
        }
        String lower = raw.toLowerCase(Locale.ROOT);
        return lower.contains("gateway time-out")
                || lower.contains("gateway timeout")
                || lower.contains("bad gateway")
                || lower.contains("service unavailable")
                || lower.contains("service temporarily unavailable");
    }

    private void sleepBackoff(int attempt) {
        try {
            Thread.sleep(JIMENG_SUBMIT_RETRY_BACKOFF_MS * attempt);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public ProviderTaskResult query(AiModelConfigVo modelConfig, String providerTaskId) {
        String modelCode = cn.tolim.righthand.application.core.media.provider.ModelCodeResolver.resolveUpstreamModel(
                modelConfig, null);
        String reqKey;
        try {
            reqKey = null;
            if (providerTaskId != null && providerTaskId.contains(JimengConstants.VIDEO_TASK_ID_REQ_KEY_SEPARATOR)) {
                int separator = providerTaskId.lastIndexOf(JimengConstants.VIDEO_TASK_ID_REQ_KEY_SEPARATOR);
                reqKey = providerTaskId.substring(separator + JimengConstants.VIDEO_TASK_ID_REQ_KEY_SEPARATOR.length());
                providerTaskId = providerTaskId.substring(0, separator);
            }
            if (reqKey == null)
                reqKey =
                        cn.tolim.righthand.application.core.model.definition.ModelConfiguredRequestBody
                                .configuredRequestKey(modelConfig, null);
            if (reqKey == null) reqKey = resolveReqKey(modelCode);
        } catch (IllegalArgumentException e) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.jimeng_image_provider_client.10",
                    modelCode,
                    providerTaskId,
                    e.getMessage()));
            return queryAnomaly(null, e.getMessage(), null);
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put(JimengConstants.JSON_REQ_KEY, reqKey);
        body.put(JimengConstants.JSON_TASK_ID, providerTaskId);
        body.put(JimengConstants.JSON_REQ_JSON, JimengConstants.DEFAULT_RETURN_URL_JSON);

        String raw;
        try {
            raw = doSignedPost(modelConfig, JimengConstants.ACTION_QUERY, body);
        } catch (IllegalArgumentException e) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.jimeng_image_provider_client.11",
                    modelCode,
                    providerTaskId,
                    e.getMessage()));
            return queryAnomaly(
                    null,
                    StrUtil.blankToDefault(
                            e.getMessage(),
                            Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.7")),
                    null);
        } catch (IllegalStateException e) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.jimeng_image_provider_client.12",
                    modelCode,
                    providerTaskId,
                    e.getMessage()));
            return queryAnomaly(
                    null,
                    StrUtil.blankToDefault(
                            e.getMessage(),
                            Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.7")),
                    null);
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.media.provider.impl.jimeng_image_provider_client.13",
                            modelCode,
                            providerTaskId),
                    e);
            return queryAnomaly(null, e.getMessage(), null);
        }

        JsonNode root = ProviderResponseHelper.readTree(raw);
        if (root == null) {
            return queryAnomaly(
                    raw,
                    Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.12"),
                    null);
        }
        int code = readCode(root);
        String vendorStatus =
                ProviderResponseHelper.readText(root, JimengConstants.RESP_DATA + "." + JimengConstants.RESP_STATUS);
        if (code != JimengConstants.RESP_CODE_SUCCESS) {
            String message = ProviderResponseHelper.readText(root, JimengConstants.RESP_MESSAGE);
            String requestId = ProviderResponseHelper.readText(root, JimengConstants.RESP_REQUEST_ID);
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.jimeng_image_provider_client.14",
                    modelCode,
                    providerTaskId,
                    code,
                    message,
                    requestId));
            if (isDocumentedTerminalStatus(vendorStatus)) {
                return ProviderTaskResult.builder()
                        .status(JimengConstants.TASK_STATUS_FAILED)
                        .errorMessage(StrUtil.blankToDefault(
                                message,
                                Messages.get(
                                        "error.application_core.media.provider.impl.jimeng_image_provider_client.8")))
                        .rawResponse(raw)
                        .querySuccessful(Boolean.TRUE)
                        .providerStatus(vendorStatus)
                        .terminalConfirmed(Boolean.TRUE)
                        .build();
            }
            return queryAnomaly(
                    raw,
                    StrUtil.blankToDefault(
                            message,
                            Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.7")),
                    vendorStatus);
        }

        if (!isKnownStatus(vendorStatus)) {
            return queryAnomaly(
                    raw,
                    StrUtil.isBlank(vendorStatus)
                            ? Messages.get("error.application_core.media.provider.impl.vidu_video_provider_client.14")
                            : Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.16")
                                    + vendorStatus,
                    vendorStatus);
        }
        String normalized = normalizeStatus(vendorStatus);
        String resultUrl = null;
        List<String> resultUrls = Collections.emptyList();
        Integer resultCount = null;
        if (JimengConstants.TASK_STATUS_SUCCEEDED.equals(normalized)) {
            resultUrls = readImageUrls(root);
            if (!resultUrls.isEmpty()) {
                resultUrl = resultUrls.get(0);
            }
            if (StrUtil.isBlank(resultUrl)) {
                resultUrl = ProviderResponseHelper.findFirstUrl(root);
                if (StrUtil.isNotBlank(resultUrl)) {
                    resultUrls = Collections.singletonList(resultUrl);
                }
            }
            if (StrUtil.isBlank(resultUrl)) {
                log.error(Messages.get(
                        "log.application_core.media.provider.impl.jimeng_image_provider_client.15",
                        modelCode,
                        providerTaskId,
                        StringUtils.length(raw)));
                return queryAnomaly(
                        raw,
                        Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.13"),
                        vendorStatus);
            }
            resultCount = resultUrls.size();
        }

        return ProviderTaskResult.builder()
                .status(normalized)
                .resultUrl(resultUrl)
                .resultUrls(resultUrls)
                .resultCount(resultCount)
                .rawResponse(raw)
                .querySuccessful(Boolean.TRUE)
                .providerStatus(vendorStatus)
                .terminalConfirmed(isDocumentedTerminalStatus(vendorStatus))
                .build();
    }

    private Map<String, Object> buildSubmitBody(
            String modelCode,
            String reqKey,
            MediaImageGenerateRequest request,
            List<String> imageInputs,
            boolean useBase64) {
        String imageField = useBase64 ? JimengConstants.JSON_BINARY_DATA_BASE64 : JimengConstants.JSON_IMAGE_URLS;
        Map<String, Object> body = new LinkedHashMap<>();
        body.put(JimengConstants.JSON_REQ_KEY, reqKey);

        String prompt = request == null ? null : request.getPrompt();
        if (JimengConstants.MODEL_CODE_ULTRA.equalsIgnoreCase(modelCode)) {
            if (CollectionUtil.isEmpty(imageInputs)
                    || imageInputs.size() < JimengConstants.MIN_REF_IMAGES_ULTRA
                    || imageInputs.size() > JimengConstants.MAX_REF_IMAGES_ULTRA) {
                log.error(Messages.get(
                        "log.application_core.media.provider.impl.jimeng_image_provider_client.16",
                        imageInputs == null ? 0 : imageInputs.size()));
                throw new IllegalArgumentException(
                        Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.1"));
            }
            body.put(imageField, imageInputs);
            applyOptionsUltra(body, request);
            return body;
        }

        if (JimengConstants.MODEL_CODE_V31.equalsIgnoreCase(modelCode)) {
            if (StrUtil.isBlank(prompt)) {
                throw new IllegalArgumentException(
                        Messages.get("error.application_core.media.provider.impl.gemini_image_provider_client.1"));
            }
            if (prompt.length() > JimengConstants.PROMPT_MAX_LENGTH) {
                throw invalidParameter(
                        Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.9"),
                        Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.10"));
            }
            body.put(JimengConstants.JSON_PROMPT, prompt);
            applyOptionsV31(body, request);
            return body;
        }

        if (StrUtil.isBlank(prompt)) {
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.media.provider.impl.gemini_image_provider_client.1"));
        }
        if (prompt.length() > JimengConstants.PROMPT_MAX_LENGTH) {
            throw invalidParameter(
                    Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.9"),
                    Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.10"));
        }
        int maxRef = JimengConstants.MODEL_CODE_V46.equalsIgnoreCase(modelCode)
                ? JimengConstants.MAX_REF_IMAGES_V46
                : JimengConstants.MAX_REF_IMAGES_V40;
        if (CollectionUtil.isNotEmpty(imageInputs) && imageInputs.size() > maxRef) {
            throw invalidParameter(
                    Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.11"),
                    Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.12"));
        }
        body.put(JimengConstants.JSON_PROMPT, prompt);
        if (CollectionUtil.isNotEmpty(imageInputs)) {
            body.put(imageField, imageInputs);
        }
        if (JimengConstants.MODEL_CODE_V46.equalsIgnoreCase(modelCode)) {
            applyOptionsV46(body, request, modelCode);
        } else {
            applyOptionsV40(body, request, modelCode);
        }
        return body;
    }

    private void applyOptionsUltra(Map<String, Object> body, MediaImageGenerateRequest request) {
        Map<String, Object> options = request == null ? null : request.getOptions();
        if (options == null) {
            return;
        }
        Object resolutionVal = options.get(JimengConstants.OPTIONS_RESOLUTION);
        if (resolutionVal != null && StrUtil.isNotBlank(String.valueOf(resolutionVal))) {
            String normalized = String.valueOf(resolutionVal).trim().toLowerCase(Locale.ROOT);
            if (JimengConstants.ULTRA_RESOLUTION_4K.equals(normalized)
                    || JimengConstants.ULTRA_RESOLUTION_8K.equals(normalized)) {
                body.put(JimengConstants.JSON_RESOLUTION, normalized);
            } else {
                throw invalidParameter(
                        Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.13"),
                        Messages.get("error.application_core.media.provider.dmc_h3_video_request_builder.7"));
            }
        }
        Object scaleVal = options.get(JimengConstants.OPTIONS_SCALE);
        if (scaleVal != null) {
            if (!(scaleVal instanceof Number number) || number.doubleValue() != Math.rint(number.doubleValue())) {
                throw invalidParameter(
                        Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.14"),
                        Messages.get("error.application_core.media.provider.impl.agnes_video25_request_builder.1"));
            }
            int value = number.intValue();
            if (value < JimengConstants.SCALE_ULTRA_MIN || value > JimengConstants.SCALE_ULTRA_MAX) {
                throw invalidParameter(
                        Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.15"),
                        Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.16"));
            }
            body.put(JimengConstants.JSON_SCALE, value);
        }
    }

    private void applyOptionsV31(Map<String, Object> body, MediaImageGenerateRequest request) {
        applyWidthHeight(body, request, JimengConstants.MODEL_CODE_V31);
        Map<String, Object> options = request == null ? null : request.getOptions();
        if (options != null) {
            putIfPresent(body, options, JimengConstants.JSON_USE_PRE_LLM, JimengConstants.OPTIONS_USE_PRE_LLM);
            putIfPresent(body, options, JimengConstants.JSON_SEED, JimengConstants.OPTIONS_SEED);
        }
        if (!body.containsKey(JimengConstants.JSON_USE_PRE_LLM)) {
            body.put(JimengConstants.JSON_USE_PRE_LLM, false);
        }
    }

    private void applyOptionsV40(Map<String, Object> body, MediaImageGenerateRequest request, String modelCode) {
        applyWidthHeight(body, request, modelCode);
        Map<String, Object> options = request == null ? null : request.getOptions();
        if (options == null) {
            body.put(JimengConstants.JSON_SCALE, JimengConstants.SCALE_V40_DEFAULT);
            return;
        }
        Object scaleVal = options.get(JimengConstants.OPTIONS_SCALE);
        double sv;
        if (scaleVal != null) {
            if (!(scaleVal instanceof Number number)) {
                throw invalidParameter(
                        Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.17"),
                        Messages.get("error.application_core.media.provider.impl.agnes_video25_request_builder.1"));
            }
            sv = number.doubleValue();
            if (sv > JimengConstants.SCALE_V40_MAX) {
                sv = sv / JimengConstants.SCALE_V46_MAX;
                log.info(Messages.get(
                        "log.application_core.media.provider.impl.jimeng_image_provider_client.17", scaleVal, sv));
            }
        } else {
            sv = JimengConstants.SCALE_V40_DEFAULT;
        }
        if (sv < JimengConstants.SCALE_V40_MIN || sv > JimengConstants.SCALE_V40_MAX) {
            throw invalidParameter(
                    Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.18"),
                    Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.16"));
        }
        body.put(JimengConstants.JSON_SCALE, sv);
        putIfPresent(body, options, JimengConstants.JSON_FORCE_SINGLE, JimengConstants.OPTIONS_FORCE_SINGLE);
        putIfPresent(body, options, JimengConstants.JSON_MIN_RATIO, JimengConstants.OPTIONS_MIN_RATIO);
        putIfPresent(body, options, JimengConstants.JSON_MAX_RATIO, JimengConstants.OPTIONS_MAX_RATIO);
        applyForceSingleGuard(body, request);
    }

    private void applyOptionsV46(Map<String, Object> body, MediaImageGenerateRequest request, String modelCode) {
        applyWidthHeight(body, request, modelCode);
        Map<String, Object> options = request == null ? null : request.getOptions();
        if (options == null) {
            body.put(JimengConstants.JSON_SCALE, JimengConstants.SCALE_V46_DEFAULT);
            return;
        }
        Object scaleVal = options.get(JimengConstants.OPTIONS_SCALE);
        int ivs;
        if (scaleVal != null) {
            if (!(scaleVal instanceof Number number)) {
                throw invalidParameter(
                        Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.19"),
                        Messages.get("error.application_core.media.provider.impl.agnes_video25_request_builder.1"));
            }
            double sv = number.doubleValue();
            if (sv > 0 && sv <= JimengConstants.SCALE_V40_MAX) {
                ivs = (int) Math.round(sv * JimengConstants.SCALE_V46_MAX);
                log.info(Messages.get(
                        "log.application_core.media.provider.impl.jimeng_image_provider_client.18", scaleVal, ivs));
            } else {
                if (sv != Math.rint(sv)) {
                    throw invalidParameter(
                            Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.20"),
                            Messages.get("error.application_core.media.provider.impl.agnes_video25_request_builder.1"));
                }
                ivs = number.intValue();
            }
        } else {
            ivs = JimengConstants.SCALE_V46_DEFAULT;
        }
        if (ivs < JimengConstants.SCALE_V46_MIN || ivs > JimengConstants.SCALE_V46_MAX) {
            throw invalidParameter(
                    Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.21"),
                    Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.16"));
        }
        body.put(JimengConstants.JSON_SCALE, ivs);
        putIfPresent(body, options, JimengConstants.JSON_FORCE_SINGLE, JimengConstants.OPTIONS_FORCE_SINGLE);
        putIfPresent(body, options, JimengConstants.JSON_MIN_RATIO, JimengConstants.OPTIONS_MIN_RATIO);
        putIfPresent(body, options, JimengConstants.JSON_MAX_RATIO, JimengConstants.OPTIONS_MAX_RATIO);
        applyForceSingleGuard(body, request);
    }

    private void applyForceSingleGuard(Map<String, Object> body, MediaImageGenerateRequest request) {
        if (body.containsKey(JimengConstants.JSON_FORCE_SINGLE)) {
            return;
        }
        Integer expected = request == null ? null : request.getExpectedImageCount();
        if (expected == null || expected <= 1) {
            body.put(JimengConstants.JSON_FORCE_SINGLE, true);
        }
    }

    private void applyWidthHeight(Map<String, Object> body, MediaImageGenerateRequest request, String modelCode) {
        if (request == null) {
            return;
        }
        Map<String, Object> options = request.getOptions();
        Object w = options == null ? null : options.get(JimengConstants.OPTIONS_WIDTH);
        Object h = options == null ? null : options.get(JimengConstants.OPTIONS_HEIGHT);
        if (w != null || h != null) {
            if (!(w instanceof Number width)
                    || !(h instanceof Number height)
                    || width.doubleValue() != Math.rint(width.doubleValue())
                    || height.doubleValue() != Math.rint(height.doubleValue())
                    || width.intValue() <= 0
                    || height.intValue() <= 0) {
                throw invalidParameter(
                        Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.22"),
                        Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.2"));
            }
            body.put(JimengConstants.JSON_WIDTH, width.intValue());
            body.put(JimengConstants.JSON_HEIGHT, height.intValue());
            if (options != null) {
                options.remove("aspect_ratio");
            }
            return;
        }
        String size = request.getSize();
        if (StrUtil.isNotBlank(size) && size.matches(".*" + JimengConstants.SIZE_DIMENSION_SPLIT_REGEX + ".*")) {
            String[] parts = size.split(JimengConstants.SIZE_DIMENSION_SPLIT_REGEX);
            if (parts.length == 2) {
                try {
                    int width = Integer.parseInt(parts[0].trim());
                    int height = Integer.parseInt(parts[1].trim());
                    body.put(JimengConstants.JSON_WIDTH, width);
                    body.put(JimengConstants.JSON_HEIGHT, height);
                } catch (NumberFormatException exception) {
                    log.info(Messages.get(
                            "log.application_core.media.provider.impl.jimeng_image_provider_client.19", size));
                    throw new IllegalArgumentException(
                            Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.2"),
                            exception);
                }
            }
            if (options != null) {
                options.remove("aspect_ratio");
            }
            return;
        }
        boolean isV31 = JimengConstants.MODEL_CODE_V31.equalsIgnoreCase(modelCode);
        if (options != null) {
            Object ratioObj = options.remove("aspect_ratio");
            if (ratioObj != null) {
                String ratio = String.valueOf(ratioObj).trim();
                Map<String, int[]> table = resolveSizeTable(size, modelCode);
                int[] dims = table.get(ratio);
                if (dims != null) {
                    body.put(JimengConstants.JSON_WIDTH, dims[0]);
                    body.put(JimengConstants.JSON_HEIGHT, dims[1]);
                    log.info(Messages.get(
                            "log.application_core.media.provider.impl.jimeng_image_provider_client.20",
                            modelCode,
                            ratio,
                            StrUtil.isBlank(size)
                                    ? Messages.get(
                                            "error.application_core.media.provider.impl.dashscope_image_provider_client.6")
                                    : size,
                            dims[0],
                            dims[1]));
                    return;
                } else {
                    throw invalidParameter(
                            Messages.get(
                                    "error.application_core.media.provider.impl.jimeng_image_provider_client.23",
                                    ratio),
                            Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.24"));
                }
            }
        }
        if (isV31) {
            applyDefaultDimsV31(body, size);
            return;
        }
        if (StrUtil.isNotBlank(size)) {
            String upper = size.toUpperCase(Locale.ROOT);
            Integer area = switch (upper) {
                case "1K" -> JimengConstants.SIZE_AREA_1K;
                case "2K" -> JimengConstants.SIZE_AREA_2K;
                case "4K" -> JimengConstants.SIZE_AREA_4K;
                default -> null;
            };
            if (area != null) {
                body.put(JimengConstants.JSON_SIZE, area);
                log.info(Messages.get(
                        "log.application_core.media.provider.impl.jimeng_image_provider_client.21",
                        size,
                        area,
                        modelCode));
            } else {
                throw invalidParameter(
                        Messages.get(
                                "error.application_core.media.provider.impl.jimeng_image_provider_client.25", size),
                        Messages.get(
                                "error.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.7"));
            }
        }
    }

    private void applyDefaultDimsV31(Map<String, Object> body, String size) {
        if (StrUtil.isBlank(size)) {
            return;
        }
        String upper = size.toUpperCase(Locale.ROOT);
        if ("1K".equals(upper)) {
            body.put(JimengConstants.JSON_WIDTH, V31_DEFAULT_DIMENSION);
            body.put(JimengConstants.JSON_HEIGHT, V31_DEFAULT_DIMENSION);
        } else if ("2K".equals(upper)) {
            body.put(JimengConstants.JSON_WIDTH, V31_2K_DIMENSION);
            body.put(JimengConstants.JSON_HEIGHT, V31_2K_DIMENSION);
        } else {
            throw invalidParameter(
                    Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.26"),
                    Messages.get(
                            "error.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.7"));
        }
    }

    private Map<String, int[]> resolveSizeTable(String size, String modelCode) {
        boolean isV31 = JimengConstants.MODEL_CODE_V31.equalsIgnoreCase(modelCode);
        if ("1K".equalsIgnoreCase(size)) {
            return isV31 ? JIMENG_RATIO_TO_1K_SIZE_V31 : JIMENG_RATIO_TO_1K_SIZE;
        }
        if ("4K".equalsIgnoreCase(size)) {
            if (isV31) {
                throw invalidParameter(
                        Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.27"),
                        Messages.get(
                                "error.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.7"));
            }
            return JimengConstants.MODEL_CODE_V46.equalsIgnoreCase(modelCode)
                    ? JIMENG_RATIO_TO_4K_SIZE_V46
                    : JIMENG_RATIO_TO_4K_SIZE_V40;
        }
        return JIMENG_RATIO_TO_2K_SIZE;
    }

    private void putIfPresent(Map<String, Object> body, Map<String, Object> options, String bodyKey, String optionKey) {
        Object v = options.get(optionKey);
        if (v != null) {
            body.put(bodyKey, v);
        }
    }

    @SuppressWarnings("unchecked")
    private List<String> resolveImageInputs(MediaImageGenerateRequest request) {
        if (request == null) {
            return Collections.emptyList();
        }
        List<String> merged = new ArrayList<>();
        Map<String, Object> options = request.getOptions();
        if (options != null) {
            Object imagesVal = options.get(JimengConstants.OPTIONS_IMAGES);
            if (imagesVal instanceof List<?>) {
                for (Object o : (List<Object>) imagesVal) {
                    if (o != null) {
                        merged.add(String.valueOf(o));
                    }
                }
            }
            Object refImagesVal = options.get(JimengConstants.OPTIONS_REFERENCE_IMAGES);
            if (refImagesVal instanceof List<?>) {
                for (Object o : (List<Object>) refImagesVal) {
                    if (o != null) {
                        merged.add(String.valueOf(o));
                    }
                }
            }
        }
        if (StrUtil.isNotBlank(request.getReferenceImageUrl())) {
            merged.add(request.getReferenceImageUrl());
        }
        List<String> deduped = new ArrayList<>(merged.size());
        for (String s : merged) {
            if (StrUtil.isNotBlank(s) && !deduped.contains(s)) {
                deduped.add(s);
            }
        }
        return deduped;
    }

    private String doSignedPost(AiModelConfigVo modelConfig, String action, Map<String, Object> body) {
        if (Objects.isNull(modelConfig)
                || StrUtil.isBlank(modelConfig.getApiKey())
                || StrUtil.isBlank(modelConfig.getApiSecret())) {
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.3"));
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
                log.error(Messages.get(
                        "log.application_core.media.provider.impl.jimeng_image_provider_client.22",
                        response.getStatus(),
                        StringUtils.length(raw)));
            }
            return raw;
        }
    }

    private String resolveSignedPath(String apiSuffix) {
        String normalized = ProviderEndpointUtils.normalizeSubmitPath(apiSuffix);
        if (normalized.contains("?")) {
            log.warn(Messages.get("log.application_core.media.provider.impl.jimeng_image_provider_client.23"));
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.4"));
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

    private List<String> readImageUrls(JsonNode root) {
        if (root == null) {
            return Collections.emptyList();
        }
        JsonNode data = root.get(JimengConstants.RESP_DATA);
        if (data == null) {
            return Collections.emptyList();
        }
        JsonNode urls = data.get(JimengConstants.RESP_IMAGE_URLS);
        if (urls == null || !urls.isArray() || urls.isEmpty()) {
            return Collections.emptyList();
        }
        List<String> out = new ArrayList<>(urls.size());
        for (JsonNode node : urls) {
            if (node == null || node.isNull()) {
                continue;
            }
            String v = node.asText(null);
            if (StrUtil.isNotBlank(v)) {
                out.add(v);
            }
        }
        return out;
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
                .errorMessage(StrUtil.blankToDefault(
                        message,
                        Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.14")))
                .rawResponse(raw)
                .querySuccessful(Boolean.FALSE)
                .providerStatus(providerStatus)
                .terminalConfirmed(Boolean.FALSE)
                .build();
    }

    private static IllegalArgumentException invalidParameter(String detail, String userMessage) {
        log.info(Messages.get("log.application_core.media.provider.impl.jimeng_image_provider_client.24", detail));
        return new IllegalArgumentException(userMessage);
    }

    private String resolveEffectiveModel(AiModelConfigVo modelConfig, MediaImageGenerateRequest request) {
        return cn.tolim.righthand.application.core.media.provider.ModelCodeResolver.resolveUpstreamModel(
                modelConfig, request == null ? null : request.getModelName());
    }

    private String resolveReqKey(String modelCode) {
        if (StrUtil.isBlank(modelCode)) {
            log.error(Messages.get("log.application_core.media.provider.impl.jimeng_image_provider_client.25"));
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.5"));
        }
        String reqKey = JimengConstants.MODEL_CODE_TO_REQ_KEY.get(modelCode.toLowerCase(java.util.Locale.ROOT));
        if (StrUtil.isBlank(reqKey)) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.jimeng_image_provider_client.26", modelCode));
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.media.provider.impl.jimeng_image_provider_client.6"));
        }
        return reqKey;
    }
}
