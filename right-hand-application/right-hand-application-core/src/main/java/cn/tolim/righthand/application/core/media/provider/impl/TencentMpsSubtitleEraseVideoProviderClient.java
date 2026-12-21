package cn.tolim.righthand.application.core.media.provider.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.ReferenceVideoInput;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmissionOutcomeUnknownException;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.provider.VideoProviderClient;
import cn.tolim.righthand.application.core.media.service.VerifiedMediaMetadataService;
import cn.tolim.righthand.communal.moderation.tencent.TencentCloudTc3Signer;
import cn.tolim.righthand.communal.tencent.TencentMediaCosConfig;
import cn.tolim.righthand.communal.tencent.TencentMediaCosConfigManager;
import cn.tolim.righthand.communal.tencent.TencentMediaServiceSettings;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import java.math.BigDecimal;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class TencentMpsSubtitleEraseVideoProviderClient implements VideoProviderClient {
    public static final String PROTOCOL = "tencent-mps:subtitle-erase";
    public static final String PROVIDER_CODE = "tencent_mps";
    private static final String HOST = "mps.tencentcloudapi.com";
    private static final String API = "https://" + HOST;
    private static final String VERSION = "2019-06-12";
    private static final Set<String> ALLOWED_OPTIONS = Set.of(
            "eraseMode",
            "subtitleModel",
            "areas",
            "resolution",
            "referenceVideos",
            "referenceVideoDurations",
            "referenceVideoSeconds",
            "inputVideoSeconds");
    private final TencentMediaCosConfigManager mediaCosConfigManager;
    private final TencentMediaServiceSettings serviceSettings;
    private final TencentCiCosMediaGateway mediaGateway;
    private final MediaTaskFileRegistry taskFiles;
    private final VerifiedMediaMetadataService verifiedMediaMetadataService;

    @Override
    public String protocol() {
        return PROTOCOL;
    }

    @Override
    public boolean supportsProviderCode(String code) {
        return PROVIDER_CODE.equalsIgnoreCase(StrUtil.trim(code));
    }

    @Override
    public Integer fallbackMaxReferenceImages(AiModelConfigVo model) {
        return 0;
    }

    @Override
    public Integer fallbackMaxReferenceVideos(AiModelConfigVo model) {
        return 1;
    }

    @Override
    public boolean requiresVerifiedMetadataForQuote() {
        return true;
    }

    @Override
    public boolean hasTrustedMetadataForQuote(MediaVideoGenerateRequest request) {
        ReferenceVideoInput input = source(request);
        return input != null
                && input.getDurationMs() != null
                && input.getDurationMs() > 0
                && input.getWidth() != null
                && input.getWidth() > 0
                && input.getHeight() != null
                && input.getHeight() > 0;
    }

    @Override
    public void normalizeRequest(AiModelConfigVo model, MediaVideoGenerateRequest request) {
        if (request == null) return;
        Map<String, Object> options =
                request.getOptions() == null ? new LinkedHashMap<>() : new LinkedHashMap<>(request.getOptions());
        options.putIfAbsent("eraseMode", "AUTO");
        options.putIfAbsent("subtitleModel", "standard");
        ReferenceVideoInput source = source(request);
        if (source != null && source.getDurationMs() != null) {
            request.setDurationSeconds(Math.toIntExact((source.getDurationMs() + 999L) / 1000L));
        }
        if (source != null && source.getWidth() != null && source.getHeight() != null) {
            int shortSide = Math.min(source.getWidth(), source.getHeight());
            if (shortSide > 0 && shortSide <= 2160) {
                options.put(
                        "resolution",
                        shortSide <= 720 ? "720p" : shortSide <= 1080 ? "1080p" : shortSide <= 1440 ? "2K" : "4K");
            }
        }
        request.setOptions(options);
    }

    @Override
    public void validateRequest(AiModelConfigVo model, MediaVideoGenerateRequest request) {
        buildPayload(model, request);
    }

    @Override
    public ProviderSubmitResult submit(AiModelConfigVo model, MediaVideoGenerateRequest request) {
        String session = request == null ? null : request.getProviderIdempotencyKey();
        if (session == null || !session.matches("[A-Za-z0-9_-]{1,50}")) {
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.1"));
        }
        JSONObject payload = buildPayload(model, request);
        payload.put("OutputDir", "/right-hand-mps/subtitle/" + DigestUtil.sha256Hex(session) + "/");
        payload.put("SessionId", session);
        String raw;
        try {
            raw = call("ProcessMedia", payload.toJSONString(), true);
        } catch (ServiceException | ProviderSubmissionOutcomeUnknownException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.1",
                    ex.getClass().getSimpleName()));
            throw new ProviderSubmissionOutcomeUnknownException();
        }
        JSONObject response = parseResponse(raw);
        JSONObject error = response == null ? null : response.getJSONObject("Error");
        if (error != null) {
            String code = error.getString("Code");
            if ("InvalidParameterValue.SessionId".equals(code)) {
                throw new ProviderSubmissionOutcomeUnknownException();
            }
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.2"));
        }
        String taskId = response == null ? null : response.getString("TaskId");
        if (StrUtil.isBlank(taskId)) throw new ProviderSubmissionOutcomeUnknownException();
        return ProviderSubmitResult.builder()
                .providerTaskId(taskId)
                .rawResponse(raw)
                .build();
    }

    @Override
    public ProviderTaskResult query(AiModelConfigVo model, String taskId) {
        if (StrUtil.isBlank(taskId) || !taskId.matches("[A-Za-z0-9_-]{1,160}")) {
            return unknown(
                    Messages.get(
                            "error.application_core.media.provider.impl.tencent_ci_async_media_provider_client.27"),
                    null);
        }
        JSONObject request = new JSONObject();
        request.put("TaskId", taskId);
        try {
            String raw = call("DescribeTaskDetail", request.toJSONString(), false);
            JSONObject response = parseResponse(raw);
            if (response == null || response.getJSONObject("Error") != null)
                return unknown(
                        Messages.get(
                                "error.application_core.media.provider.impl.configurable_async_image_provider_client.9"),
                        raw);
            JSONObject workflow = response.getJSONObject("WorkflowTask");
            if (workflow == null || !taskId.equals(workflow.getString("TaskId")))
                return unknown(
                        Messages.get(
                                "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.26"),
                        raw);
            String workflowStatus = workflow.getString("Status");
            if ("PROCESSING".equals(workflowStatus)) return processing(raw, null);
            if (!"FINISH".equals(workflowStatus))
                return unknown(
                        Messages.get("error.application_core.media.provider.impl.dmc_h3_video_provider_client.5"), raw);
            JSONObject result = workflow.getJSONObject("SmartEraseTaskResult");
            if (result == null)
                return unknown(
                        Messages.get(
                                "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.27"),
                        raw);
            String status = result.getString("Status");
            if ("PROCESSING".equals(status)) return processing(raw, result.getInteger("Progress"));
            if ("FAIL".equals(status) || workflow.getIntValue("ErrCode") != 0) {
                return ProviderTaskResult.builder()
                        .status("FAILED")
                        .providerStatus(status)
                        .errorMessage(
                                Messages.get(
                                        "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.28"))
                        .rawErrorMessage(result.getString("Message"))
                        .rawResponse(raw)
                        .querySuccessful(true)
                        .terminalConfirmed(true)
                        .build();
            }
            if (!"SUCCESS".equals(status))
                return unknown(
                        Messages.get(
                                "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.29"),
                        raw);
            JSONObject output = result.getJSONObject("Output");
            String url = outputUrl(output);
            if (url == null)
                return unknown(
                        Messages.get(
                                "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.30"),
                        raw);
            TencentCiCosMediaGateway.PersistedResult stored;
            try (TencentCiCosMediaGateway.Session session = mediaGateway.openForMps()) {
                String objectKey = URI.create(url).getPath().substring(1);
                if (!objectKey.endsWith(".mp4")) return processing(raw, null);
                String token = taskId.length() <= 64
                        ? taskId
                        : java.util
                                .UUID
                                .nameUUIDFromBytes(taskId.getBytes(java.nio.charset.StandardCharsets.UTF_8))
                                .toString()
                                .replace("-", "");
                taskFiles.register(
                        taskFiles.taskIdForProviderTask(taskId),
                        token,
                        "OUTPUT_0",
                        session.region(),
                        session.bucket(),
                        objectKey,
                        session.outputRequiresTransfer());
                MediaTaskFileRegistry.StoredOutput existing = taskFiles.storedOutput(token, "OUTPUT_0");
                stored = existing == null
                        ? session.persistOutput(objectKey, "mp4", "video/mp4")
                        : new TencentCiCosMediaGateway.PersistedResult(
                                existing.url(), existing.contentType(), existing.fileSize());
                if (existing == null)
                    taskFiles.storedOutput(token, "OUTPUT_0", stored.url(), stored.contentType(), stored.fileSize());
            } catch (RuntimeException ex) {
                log.warn(Messages.get(
                        "log.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.2",
                        taskId,
                        ex.getClass().getSimpleName()));
                return processing(raw, null);
            }
            return ProviderTaskResult.builder()
                    .status("SUCCEEDED")
                    .providerStatus(status)
                    .resultUrl(url)
                    .progress(100)
                    .rawResponse(raw)
                    .querySuccessful(true)
                    .persistedResultUrls(List.of(stored.url()))
                    .persistedResultMimeTypes(List.of(stored.contentType()))
                    .persistedResultFileSizes(List.of(stored.fileSize()))
                    .terminalConfirmed(true)
                    .build();
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.3",
                    ex.getClass().getSimpleName()));
            return unknown(
                    Messages.get(
                            "error.application_core.media.provider.impl.configurable_async_image_provider_client.9"),
                    null);
        }
    }

    JSONObject buildPayload(AiModelConfigVo model, MediaVideoGenerateRequest request) {
        if (!serviceSettings.enabled("subtitle"))
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.3"));
        if (model == null || !"SmartEraseSubtitle".equals(model.getRealModelCode())) {
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.4"));
        }
        if (request == null
                || request.getReferenceVideoRecordIds() == null
                || request.getReferenceVideoRecordIds().size() != 1) {
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.5"));
        }
        if (StrUtil.isNotBlank(request.getPrompt())
                || StrUtil.isNotBlank(request.getImageUrl())
                || request.getReferenceAudios() != null
                        && !request.getReferenceAudios().isEmpty()) {
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.6"));
        }
        ReferenceVideoInput source = source(request);
        if (source == null
                || !request.getReferenceVideoRecordIds().get(0).equals(source.getRecordId())
                || StrUtil.isBlank(source.getVideoUrl())
                || source.getDurationMs() == null
                || source.getDurationMs() < 1_000L
                || source.getDurationMs() > 300_000L
                || source.getWidth() == null
                || source.getHeight() == null) {
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.7"));
        }
        Map<String, Object> options = request.getOptions() == null ? Map.of() : request.getOptions();
        if (options.keySet().stream().anyMatch(key -> !ALLOWED_OPTIONS.contains(key))) {
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.8"));
        }
        Object inputSeconds = options.get("inputVideoSeconds");
        if (inputSeconds != null) {
            try {
                BigDecimal trustedSeconds = BigDecimal.valueOf(source.getDurationMs(), 3);
                if (new BigDecimal(String.valueOf(inputSeconds)).compareTo(trustedSeconds) != 0) {
                    throw new ServiceException(
                            Messages.get(
                                    "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.9"));
                }
            } catch (NumberFormatException ex) {
                throw new ServiceException(
                        Messages.get(
                                "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.10"));
            }
        }
        String mode = options.get("eraseMode") == null ? null : String.valueOf(options.get("eraseMode"));
        if (StrUtil.isBlank(mode)) mode = "AUTO";
        if (!Set.of("AUTO", "CUSTOM").contains(mode))
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.11"));
        String subtitleModel =
                options.get("subtitleModel") == null ? null : String.valueOf(options.get("subtitleModel"));
        if (StrUtil.isBlank(subtitleModel)) subtitleModel = "standard";
        if (!Set.of("standard", "area").contains(subtitleModel)) {
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.12"));
        }
        if (request.getDurationSeconds() == null
                || request.getDurationSeconds() != (int) ((source.getDurationMs() + 999L) / 1000L)) {
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.13"));
        }
        int shortSide = Math.min(source.getWidth(), source.getHeight());
        if (shortSide < 1 || shortSide > 2160)
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.14"));
        String expectedResolution =
                shortSide <= 720 ? "720p" : shortSide <= 1080 ? "1080p" : shortSide <= 1440 ? "2K" : "4K";
        if (!expectedResolution.equals(options.get("resolution")))
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.15"));

        JSONObject config = new JSONObject();
        config.put("SubtitleEraseMethod", "AUTO".equals(mode) ? "auto" : "custom");
        config.put("SubtitleModel", subtitleModel);
        Object areas = options.get("areas");
        if ("CUSTOM".equals(mode)) config.put("CustomAreas", validateAreas(areas, source.getDurationMs()));
        else if (areas != null)
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.16"));
        JSONObject raw = new JSONObject();
        raw.put("EraseType", "subtitle");
        raw.put("EraseSubtitleConfig", config);
        JSONObject eraseTask = new JSONObject();
        eraseTask.put("Definition", 0);
        eraseTask.put("RawParameter", raw);
        TencentMediaCosConfig credentials = mediaCosConfigManager.forMps();
        if (StrUtil.isBlank(credentials.secretId())
                || StrUtil.isBlank(credentials.secretKey())
                || StrUtil.isBlank(credentials.bucketName())
                || StrUtil.isBlank(credentials.region())) {
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.17"));
        }
        JSONObject input = sourceInput(source.getVideoUrl(), credentials);
        JSONObject outputCos = new JSONObject();
        outputCos.put("Bucket", credentials.bucketName());
        outputCos.put("Region", credentials.region());
        JSONObject storage = new JSONObject();
        storage.put("Type", "COS");
        storage.put("CosOutputStorage", outputCos);
        JSONObject payload = new JSONObject();
        payload.put("InputInfo", input);
        payload.put("OutputStorage", storage);
        payload.put("SmartEraseTask", eraseTask);
        return payload;
    }

    private JSONArray validateAreas(Object value, long durationMs) {
        if (!(value instanceof List<?> list)
                || list.isEmpty()
                || list.size() > 32
                || JSON.toJSONString(value).length() > 65_536) {
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.18"));
        }
        JSONArray result = new JSONArray();
        for (Object item : list) {
            JSONObject area = JSON.parseObject(JSON.toJSONString(item));
            Object beginValue = area == null ? null : area.get("beginMs");
            Object endValue = area == null ? null : area.get("endMs");
            long begin = integralMilliseconds(beginValue);
            long end = integralMilliseconds(endValue);
            JSONArray boxes = area == null ? null : area.getJSONArray("boxes");
            if (begin < 0 || end <= begin || end > durationMs || boxes == null || boxes.isEmpty() || boxes.size() > 8) {
                throw new ServiceException(
                        Messages.get(
                                "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.19"));
            }
            JSONArray mappedBoxes = new JSONArray();
            for (Object boxValue : boxes) {
                JSONObject box = JSON.parseObject(JSON.toJSONString(boxValue));
                double x1 = ratio(box, "x1");
                double y1 = ratio(box, "y1");
                double x2 = ratio(box, "x2");
                double y2 = ratio(box, "y2");
                if (x2 <= x1 || y2 <= y1)
                    throw new ServiceException(
                            Messages.get(
                                    "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.20"));
                JSONObject mapped = new JSONObject();
                mapped.put("LeftTopX", x1);
                mapped.put("LeftTopY", y1);
                mapped.put("RightBottomX", x2);
                mapped.put("RightBottomY", y2);
                mapped.put("Unit", 1);
                mappedBoxes.add(mapped);
            }
            JSONObject mapped = new JSONObject();
            mapped.put("BeginMs", begin);
            mapped.put("EndMs", end);
            mapped.put("Areas", mappedBoxes);
            result.add(mapped);
        }
        return result;
    }

    private double ratio(JSONObject box, String key) {
        if (box == null || !box.containsKey(key))
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.21"));
        Object raw = box.get(key);
        if (!(raw instanceof Number number))
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.22"));
        double value = number.doubleValue();
        if (!Double.isFinite(value) || value < 0 || value > 1)
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.23"));
        return value;
    }

    private long integralMilliseconds(Object raw) {
        if (!(raw instanceof Number number)) return -1;
        double value = number.doubleValue();
        if (!Double.isFinite(value) || value < 0 || value != Math.rint(value) || value > Long.MAX_VALUE) return -1;
        return number.longValue();
    }

    private JSONObject sourceInput(String url, TencentMediaCosConfig config) {
        URI uri = TencentCiCosMediaGateway.validateHttpsSource(url);
        JSONObject input = new JSONObject();
        String objectPath =
                verifiedMediaMetadataService.trustedCosObjectPath(url, config.bucketName(), config.region());
        if (StrUtil.isNotBlank(objectPath) && !"/".equals(objectPath)) {
            JSONObject cos = new JSONObject();
            cos.put("Bucket", config.bucketName());
            cos.put("Region", config.region());
            cos.put("Object", objectPath);
            input.put("Type", "COS");
            input.put("CosInputInfo", cos);
        } else {
            JSONObject publicUrl = new JSONObject();
            publicUrl.put("Url", url);
            input.put("Type", "URL");
            input.put("UrlInputInfo", publicUrl);
        }
        return input;
    }

    private String outputUrl(JSONObject output) {
        if (output == null) return null;
        String path = output.getString("Path");
        if (StrUtil.isBlank(path) || path.contains("..") || !path.matches("/[A-Za-z0-9_./-]+")) return null;
        TencentMediaCosConfig config = mediaCosConfigManager.forMps();
        JSONObject storage = output.getJSONObject("OutputStorage");
        JSONObject cos = storage == null ? null : storage.getJSONObject("CosOutputStorage");
        if (cos != null
                && (!config.bucketName().equals(cos.getString("Bucket"))
                        || !config.region().equals(cos.getString("Region")))) return null;
        try (TencentCiCosMediaGateway.Session session = mediaGateway.openForMps()) {
            return session.signedReadUrl(path.substring(1));
        }
    }

    private String call(String action, String payload, boolean submission) {
        TencentMediaCosConfig config = mediaCosConfigManager.forMps();
        Map<String, String> headers = TencentCloudTc3Signer.buildHeaders(
                "mps",
                HOST,
                action,
                VERSION,
                config.region(),
                payload,
                config.secretId(),
                config.secretKey(),
                System.currentTimeMillis() / 1000L);
        try (HttpResponse response = HttpRequest.post(API)
                .addHeaders(headers)
                .body(payload)
                .timeout(30_000)
                .execute()) {
            if (response.getStatus() >= 500 || response.getStatus() == 408 || response.getStatus() == 429) {
                if (submission) throw new ProviderSubmissionOutcomeUnknownException();
                throw new ServiceException(
                        Messages.get(
                                "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.24"));
            }
            if (response.getStatus() != 200)
                throw new ServiceException(
                        Messages.get(
                                "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.25"));
            return response.body();
        } catch (ServiceException | ProviderSubmissionOutcomeUnknownException ex) {
            throw ex;
        } catch (Exception ex) {
            if (submission) throw new ProviderSubmissionOutcomeUnknownException();
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.tencent_mps_subtitle_erase_video_provider_client.24"));
        }
    }

    private static JSONObject parseResponse(String raw) {
        try {
            JSONObject root = JSON.parseObject(raw);
            return root == null ? null : root.getJSONObject("Response");
        } catch (Exception ex) {
            return null;
        }
    }

    private static String safeError(String code) {
        return StrUtil.isBlank(code) ? "供应商响应异常" : code.replaceAll("[^A-Za-z0-9._-]", "");
    }

    private static ReferenceVideoInput source(MediaVideoGenerateRequest request) {
        return request.getResolvedReferenceVideos() != null
                        && request.getResolvedReferenceVideos().size() == 1
                ? request.getResolvedReferenceVideos().get(0)
                : null;
    }

    private static ProviderTaskResult processing(String raw, Integer progress) {
        return ProviderTaskResult.builder()
                .status("PROCESSING")
                .providerStatus("PROCESSING")
                .progress(progress)
                .rawResponse(raw)
                .querySuccessful(true)
                .terminalConfirmed(false)
                .build();
    }

    private static ProviderTaskResult unknown(String message, String raw) {
        return ProviderTaskResult.builder()
                .status("PROCESSING")
                .errorMessage(message)
                .rawResponse(raw)
                .querySuccessful(false)
                .terminalConfirmed(false)
                .build();
    }
}
