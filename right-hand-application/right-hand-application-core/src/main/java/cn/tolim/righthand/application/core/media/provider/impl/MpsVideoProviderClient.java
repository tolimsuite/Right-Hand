package cn.tolim.righthand.application.core.media.provider.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.tolim.righthand.application.core.compose.config.MpsConfigManager;
import cn.tolim.righthand.application.core.compose.config.MpsProperties;
import cn.tolim.righthand.application.core.compose.exception.ComposeUpstreamUnavailableException;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.provider.VideoProviderClient;
import cn.tolim.righthand.communal.moderation.tencent.TencentCloudTc3Signer;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import java.net.URI;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class MpsVideoProviderClient implements VideoProviderClient {

    public static final String PROTOCOL_MPS = "tencent-mps";

    public static final String OPTION_EDIT_MEDIA_REQUEST = "editMediaRequest";

    private static final String MPS_HOST = "mps.tencentcloudapi.com";

    private static final String MPS_ENDPOINT = "https://mps.tencentcloudapi.com";

    private static final String MPS_SERVICE = "mps";

    private static final String MPS_VERSION = "2019-06-12";

    private static final String ACTION_EDIT_MEDIA = "EditMedia";

    private static final String ACTION_DESCRIBE_TASK = "DescribeTaskDetail";

    private static final String ACTION_DESCRIBE_TASKS = "DescribeTasks";

    private static final String ERROR_DUPLICATE_SESSION_ID = "InvalidParameterValue.SessionId";

    private static final int MAX_RECOVERY_DETAILS = 100;

    private static final int HTTP_TIMEOUT_MS = 30_000;

    private final MpsConfigManager mpsConfigManager;
    private final cn.tolim.righthand.communal.tencent.TencentMediaCosConfigManager mediaCosConfigManager;
    private final TencentCiCosMediaGateway mediaGateway;
    private final MediaTaskFileRegistry taskFiles;

    @Override
    public String protocol() {
        return PROTOCOL_MPS;
    }

    @Override
    public boolean supportsProtocol(String protocol) {
        return PROTOCOL_MPS.equalsIgnoreCase(protocol);
    }

    @Override
    public ProviderSubmitResult submit(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        Object body = request == null || request.getOptions() == null
                ? null
                : request.getOptions().get(OPTION_EDIT_MEDIA_REQUEST);
        if (Objects.isNull(body)) {
            log.error(Messages.get("log.application_core.media.provider.impl.mps_video_provider_client.1"));
            throw new RuntimeException(
                    Messages.get("error.application_core.media.provider.impl.mps_video_provider_client.1"));
        }
        String payload = JSON.toJSONString(body);
        validateOutputOwnership(parse(payload));
        String raw = doRequest(ACTION_EDIT_MEDIA, payload);
        JSONObject root = parse(raw);
        JSONObject response = root.getJSONObject("Response");
        if (Objects.isNull(response)) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.mps_video_provider_client.2", StrUtil.length(raw)));
            throw new ComposeUpstreamUnavailableException(
                    Messages.get("error.application_core.media.provider.impl.aliyun_ims_video_provider_client.1"));
        }
        JSONObject error = response.getJSONObject("Error");
        if (Objects.nonNull(error)) {
            String errorCode = error.getString("Code");
            if (ERROR_DUPLICATE_SESSION_ID.equalsIgnoreCase(errorCode)) {
                JSONObject submitBody = parse(payload);
                String recoveredTaskId = recoverDuplicateTaskId(
                        submitBody.getString("SessionId"),
                        submitBody.getString("SessionContext"),
                        submitBody.getString("OutputObjectPath"));
                if (StrUtil.isNotBlank(recoveredTaskId)) {
                    log.info(Messages.get(
                            "log.application_core.media.provider.impl.mps_video_provider_client.3", recoveredTaskId));
                    return ProviderSubmitResult.builder()
                            .providerTaskId(recoveredTaskId)
                            .rawResponse(raw)
                            .build();
                }
                log.warn(Messages.get(
                        "log.application_core.media.provider.impl.mps_video_provider_client.4",
                        submitBody.getString("SessionContext")));
                throw new ComposeUpstreamUnavailableException(
                        Messages.get("error.application_core.media.provider.impl.mps_video_provider_client.2"));
            }
            if (isRetryableApiError(errorCode)) {
                log.warn(Messages.get("log.application_core.media.provider.impl.mps_video_provider_client.5", error));
                throw new ComposeUpstreamUnavailableException(
                        Messages.get("error.application_core.media.provider.impl.mps_video_provider_client.3"));
            }
            log.error(Messages.get("log.application_core.media.provider.impl.mps_video_provider_client.6", error));
            throw new RuntimeException(
                    Messages.get("error.application_core.media.provider.impl.mps_video_provider_client.1"));
        }
        String taskId = response.getString("TaskId");
        if (StrUtil.isBlank(taskId)) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.mps_video_provider_client.7", StrUtil.length(raw)));
            throw new RuntimeException(
                    Messages.get("error.application_core.media.provider.impl.mps_video_provider_client.1"));
        }
        log.info(Messages.get("log.application_core.media.provider.impl.mps_video_provider_client.8", taskId));
        return ProviderSubmitResult.builder()
                .providerTaskId(taskId)
                .rawResponse(raw)
                .build();
    }

    private String recoverDuplicateTaskId(String sessionId, String sessionContext, String outputObjectPath) {
        if (StrUtil.isBlank(sessionId) || StrUtil.isBlank(sessionContext) || StrUtil.isBlank(outputObjectPath)) {
            return null;
        }
        String startTime = Instant.now().minus(3, ChronoUnit.DAYS).toString();
        String endTime = Instant.now().plus(1, ChronoUnit.MINUTES).toString();
        int checked = 0;
        for (String status : List.of("PROCESSING", "WAITING", "FINISH")) {
            JSONObject listRequest = new JSONObject();
            listRequest.put("Status", status);
            listRequest.put("Limit", 100);
            listRequest.put("StartTime", startTime);
            listRequest.put("EndTime", endTime);
            JSONObject listResponse = parse(doRequest(ACTION_DESCRIBE_TASKS, listRequest.toJSONString()))
                    .getJSONObject("Response");
            if (Objects.isNull(listResponse) || Objects.nonNull(listResponse.getJSONObject("Error"))) {
                continue;
            }
            JSONArray taskSet = listResponse.getJSONArray("TaskSet");
            if (Objects.isNull(taskSet)) {
                continue;
            }
            for (Object itemValue : taskSet) {
                if (!(itemValue instanceof JSONObject item)
                        || !"EditMediaTask".equalsIgnoreCase(item.getString("TaskType"))) {
                    continue;
                }
                if (++checked > MAX_RECOVERY_DETAILS) {
                    return null;
                }
                String candidateTaskId = item.getString("TaskId");
                if (StrUtil.isBlank(candidateTaskId)) {
                    continue;
                }
                JSONObject detailRequest = new JSONObject();
                detailRequest.put("TaskId", candidateTaskId);
                JSONObject detailResponse = parse(doRequest(ACTION_DESCRIBE_TASK, detailRequest.toJSONString()))
                        .getJSONObject("Response");
                if (matchesRecoveredTask(detailResponse, sessionId, sessionContext, outputObjectPath)) {
                    return candidateTaskId;
                }
            }
        }
        return null;
    }

    private boolean matchesRecoveredTask(
            JSONObject response, String sessionId, String sessionContext, String expectedOutputPath) {
        if (Objects.isNull(response) || !"EditMediaTask".equalsIgnoreCase(response.getString("TaskType"))) {
            return false;
        }
        String returnedSessionId = response.getString("SessionId");
        String returnedContext = response.getString("SessionContext");
        if ((StrUtil.isNotBlank(returnedSessionId) && !sessionId.equals(returnedSessionId))
                || (StrUtil.isNotBlank(returnedContext) && !sessionContext.equals(returnedContext))) {
            return false;
        }
        JSONObject editTask = response.getJSONObject("EditMediaTask");
        JSONObject output = editTask == null ? null : editTask.getJSONObject("Output");
        String actualPath = output == null ? null : output.getString("Path");
        return outputPathMatches(expectedOutputPath, actualPath);
    }

    private boolean outputPathMatches(String expected, String actual) {
        if (StrUtil.isBlank(expected) || StrUtil.isBlank(actual)) {
            return false;
        }
        if (expected.equals(actual)) {
            return true;
        }
        String marker = ".{format}";
        if (!expected.endsWith(marker)) {
            return false;
        }
        String prefix = expected.substring(0, expected.length() - marker.length());
        if (!actual.startsWith(prefix + ".")) {
            return false;
        }
        String extension = actual.substring(prefix.length() + 1);
        return extension.matches("[A-Za-z0-9]{1,10}");
    }

    private boolean isRetryableApiError(String errorCode) {
        return StrUtil.startWithIgnoreCase(errorCode, "InternalError")
                || StrUtil.startWithIgnoreCase(errorCode, "RequestLimitExceeded")
                || StrUtil.startWithIgnoreCase(errorCode, "LimitExceeded");
    }

    private void validateOutputOwnership(JSONObject submitBody) {
        var current = mediaCosConfigManager.forMps();
        JSONObject output = submitBody == null ? null : submitBody.getJSONObject("OutputStorage");
        JSONObject cos = output == null ? null : output.getJSONObject("CosOutputStorage");
        if (current == null
                || !current.configured()
                || cos == null
                || !StrUtil.equals(cos.getString("Bucket"), current.bucketName())
                || !StrUtil.equalsIgnoreCase(cos.getString("Region"), current.region())) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.mps_video_provider_client.9",
                    current == null ? null : current.legacy(),
                    current == null ? null : current.bucketName(),
                    cos == null ? null : cos.getString("Bucket")));
            throw new IllegalStateException(
                    Messages.get("error.application_core.media.provider.impl.aliyun_ims_video_provider_client.4"));
        }
    }

    @Override
    public ProviderTaskResult query(AiModelConfigVo modelConfig, String providerTaskId) {
        JSONObject reqBody = new JSONObject();
        reqBody.put("TaskId", providerTaskId);
        String raw = doRequest(ACTION_DESCRIBE_TASK, reqBody.toJSONString());
        JSONObject root = parse(raw);
        JSONObject response = root.getJSONObject("Response");
        if (Objects.isNull(response)) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.mps_video_provider_client.10",
                    providerTaskId,
                    StrUtil.length(raw)));
            return ProviderTaskResult.builder()
                    .status(MediaTaskStatus.PROCESSING.name())
                    .rawResponse(raw)
                    .querySuccessful(Boolean.FALSE)
                    .terminalConfirmed(Boolean.FALSE)
                    .build();
        }
        JSONObject error = response.getJSONObject("Error");
        if (Objects.nonNull(error)) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.mps_video_provider_client.11", providerTaskId, error));
            return ProviderTaskResult.builder()
                    .status(MediaTaskStatus.PROCESSING.name())
                    .errorMessage(error.toString())
                    .rawResponse(raw)
                    .querySuccessful(Boolean.FALSE)
                    .terminalConfirmed(Boolean.FALSE)
                    .build();
        }
        JSONObject editTask = response.getJSONObject("EditMediaTask");
        String mpsStatus = Objects.nonNull(editTask) ? editTask.getString("Status") : response.getString("Status");
        Integer errCode = Objects.nonNull(editTask) ? editTask.getInteger("ErrCode") : null;
        String message = Objects.nonNull(editTask) ? editTask.getString("Message") : null;
        if (!isKnownStatus(mpsStatus)) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.mps_video_provider_client.12",
                    providerTaskId,
                    mpsStatus));
            return ProviderTaskResult.builder()
                    .status(MediaTaskStatus.PROCESSING.name())
                    .errorMessage(Messages.get(
                            "error.application_core.media.provider.impl.mps_video_provider_client.5",
                            StrUtil.blankToDefault(mpsStatus, "empty")))
                    .rawResponse(raw)
                    .querySuccessful(Boolean.FALSE)
                    .providerStatus(mpsStatus)
                    .terminalConfirmed(Boolean.FALSE)
                    .build();
        }
        String normalized = normalizeStatus(mpsStatus, errCode);

        ProviderTaskResult.ProviderTaskResultBuilder builder = ProviderTaskResult.builder()
                .status(normalized)
                .rawResponse(raw)
                .querySuccessful(Boolean.TRUE)
                .providerStatus(mpsStatus)
                .terminalConfirmed("FINISH".equalsIgnoreCase(mpsStatus));

        Integer progress = Objects.nonNull(editTask) ? editTask.getInteger("Progress") : null;
        if (Objects.nonNull(progress)) {
            builder.progress(progress);
        }

        if (MediaTaskStatus.SUCCEEDED.name().equals(normalized)) {
            String resultUrl = resolveOutputUrl(editTask);
            Long duration = resolveOutputDuration(editTask);
            builder.resultUrl(resultUrl);
            builder.outputDurationSeconds(duration);
            if (StrUtil.isBlank(resultUrl)) {
                log.warn(Messages.get(
                        "log.application_core.media.provider.impl.mps_video_provider_client.13",
                        providerTaskId,
                        StrUtil.length(raw)));
                return ProviderTaskResult.builder()
                        .status(MediaTaskStatus.PROCESSING.name())
                        .errorMessage(Messages.get(
                                "error.application_core.media.provider.impl.agnes_video_provider_client.13"))
                        .rawResponse(raw)
                        .querySuccessful(Boolean.FALSE)
                        .providerStatus(mpsStatus)
                        .terminalConfirmed(Boolean.FALSE)
                        .build();
            }
            if (!isOwnedCosUrl(resultUrl)) {
                log.error(Messages.get(
                        "log.application_core.media.provider.impl.mps_video_provider_client.14",
                        providerTaskId,
                        resultUrl));
                return ProviderTaskResult.builder()
                        .status(MediaTaskStatus.FAILED.name())
                        .providerStatus(mpsStatus)
                        .errorMessage(Messages.get(
                                "error.application_core.media.provider.impl.aliyun_ims_video_provider_client.5"))
                        .rawErrorMessage("MPS output storage mismatch")
                        .rawResponse(raw)
                        .querySuccessful(Boolean.TRUE)
                        .terminalConfirmed(Boolean.TRUE)
                        .build();
            }
            try (TencentCiCosMediaGateway.Session session = mediaGateway.openForMps()) {
                String objectKey = URI.create(resultUrl).getPath().substring(1);
                if (!objectKey.endsWith(".mp4")) return unknownStoredResult(raw, mpsStatus);
                String token = providerTaskId.length() <= 64
                        ? providerTaskId
                        : java.util
                                .UUID
                                .nameUUIDFromBytes(providerTaskId.getBytes(java.nio.charset.StandardCharsets.UTF_8))
                                .toString()
                                .replace("-", "");
                taskFiles.register(
                        taskFiles.taskIdForProviderTask(providerTaskId),
                        token,
                        "OUTPUT_0",
                        session.region(),
                        session.bucket(),
                        objectKey,
                        session.outputRequiresTransfer());
                MediaTaskFileRegistry.StoredOutput existing = taskFiles.storedOutput(token, "OUTPUT_0");
                TencentCiCosMediaGateway.PersistedResult stored = existing == null
                        ? session.persistOutput(objectKey, "mp4", "video/mp4")
                        : new TencentCiCosMediaGateway.PersistedResult(
                                existing.url(), existing.contentType(), existing.fileSize());
                if (existing == null)
                    taskFiles.storedOutput(token, "OUTPUT_0", stored.url(), stored.contentType(), stored.fileSize());
                builder.persistedResultUrls(List.of(stored.url()))
                        .persistedResultMimeTypes(List.of(stored.contentType()))
                        .persistedResultFileSizes(List.of(stored.fileSize()));
            } catch (RuntimeException ex) {
                log.warn(Messages.get(
                        "log.application_core.media.provider.impl.mps_video_provider_client.15",
                        providerTaskId,
                        ex.getClass().getSimpleName()));
                return unknownStoredResult(raw, mpsStatus);
            }
        } else if (MediaTaskStatus.FAILED.name().equals(normalized)) {
            String err = StrUtil.isNotBlank(message) ? message : ("ErrCode=" + errCode);
            builder.errorMessage(err);
        }
        return builder.build();
    }

    private ProviderTaskResult unknownStoredResult(String raw, String mpsStatus) {
        return ProviderTaskResult.builder()
                .status(MediaTaskStatus.PROCESSING.name())
                .providerStatus(mpsStatus)
                .errorMessage(Messages.get("error.application_core.media.provider.impl.mps_video_provider_client.6"))
                .rawResponse(raw)
                .querySuccessful(Boolean.TRUE)
                .terminalConfirmed(Boolean.FALSE)
                .build();
    }

    private boolean isOwnedCosUrl(String value) {
        try {
            var storage = mediaCosConfigManager.forMps();
            if (storage == null || !storage.configured()) {
                return false;
            }
            URI uri = URI.create(value);
            String expectedHost = storage.bucketName() + ".cos." + storage.region() + ".myqcloud.com";
            return StrUtil.equalsIgnoreCase(uri.getHost(), expectedHost)
                    && StrUtil.isNotBlank(uri.getPath())
                    && !"/".equals(uri.getPath());
        } catch (Exception e) {
            return false;
        }
    }

    private String normalizeStatus(String mpsStatus, Integer errCode) {
        if (StrUtil.isBlank(mpsStatus)) {
            return MediaTaskStatus.PROCESSING.name();
        }
        String upper = mpsStatus.trim().toUpperCase();
        if ("FINISH".equals(upper)) {
            if (Objects.isNull(errCode) || errCode == 0) {
                return MediaTaskStatus.SUCCEEDED.name();
            }
            return MediaTaskStatus.FAILED.name();
        }
        return MediaTaskStatus.PROCESSING.name();
    }

    private boolean isKnownStatus(String mpsStatus) {
        if (StrUtil.isBlank(mpsStatus)) {
            return false;
        }
        String upper = mpsStatus.trim().toUpperCase();
        return "WAITING".equals(upper) || "PROCESSING".equals(upper) || "FINISH".equals(upper);
    }

    private String resolveOutputUrl(JSONObject editTask) {
        if (Objects.isNull(editTask)) {
            return null;
        }
        JSONObject output = editTask.getJSONObject("Output");
        if (Objects.isNull(output)) {
            return null;
        }
        String path = output.getString("Path");
        if (StrUtil.isBlank(path)) {
            path = output.getString("OutputObjectPath");
        }
        if (StrUtil.isBlank(path)) {
            path = output.getString("Object");
        }
        if (StrUtil.isBlank(path)) {
            return null;
        }
        String bucket = null;
        String region = null;
        JSONObject storage = output.getJSONObject("OutputStorage");
        if (Objects.nonNull(storage)) {
            JSONObject cos = storage.getJSONObject("CosOutputStorage");
            if (Objects.nonNull(cos)) {
                bucket = cos.getString("Bucket");
                region = cos.getString("Region");
            }
        }
        var storageProps = mediaCosConfigManager.forMps();
        if (StrUtil.isBlank(bucket)) {
            bucket = storageProps.bucketName();
        }
        if (StrUtil.isBlank(region)) {
            region = storageProps.region();
        }
        if (StrUtil.isBlank(bucket) || StrUtil.isBlank(region)) {
            return null;
        }
        String normalizedPath = path.startsWith("/") ? path.substring(1) : path;
        if (!normalizedPath.matches("[A-Za-z0-9_./-]{1,1024}")
                || normalizedPath.contains("..")
                || normalizedPath.contains("//")) return null;
        var configured = mediaCosConfigManager.forMps();
        if (!bucket.equals(configured.bucketName()) || !region.equals(configured.region())) return null;
        try (TencentCiCosMediaGateway.Session session = mediaGateway.openForMps()) {
            return session.signedReadUrl(normalizedPath);
        }
    }

    private Long resolveOutputDuration(JSONObject editTask) {
        if (Objects.isNull(editTask)) {
            return null;
        }
        JSONObject output = editTask.getJSONObject("Output");
        if (Objects.isNull(output)) {
            return null;
        }
        JSONObject metaData = output.getJSONObject("MetaData");
        Double duration = null;
        if (Objects.nonNull(metaData)) {
            duration = metaData.getDouble("Duration");
        }
        if (Objects.isNull(duration)) {
            duration = output.getDouble("Duration");
        }
        if (Objects.isNull(duration) || duration <= 0) {
            return null;
        }
        return (long) Math.ceil(duration);
    }

    private String doRequest(String action, String payload) {
        MpsProperties props = mpsConfigManager.getMpsProperties();
        if (StrUtil.isBlank(props.getSecretId())
                || StrUtil.isBlank(props.getSecretKey())
                || StrUtil.isBlank(props.getRegion())) {
            log.error(Messages.get("log.application_core.media.provider.impl.mps_video_provider_client.16", action));
            throw new RuntimeException(
                    Messages.get("error.application_core.media.provider.impl.mps_video_provider_client.4"));
        }
        long timestamp = System.currentTimeMillis() / 1000L;
        Map<String, String> headers = TencentCloudTc3Signer.buildHeaders(
                MPS_SERVICE,
                MPS_HOST,
                action,
                MPS_VERSION,
                props.getRegion(),
                payload,
                props.getSecretId(),
                props.getSecretKey(),
                timestamp);
        try (HttpResponse response = HttpRequest.post(MPS_ENDPOINT)
                .addHeaders(headers)
                .body(payload)
                .timeout(HTTP_TIMEOUT_MS)
                .execute()) {
            if (response.getStatus() == 408 || response.getStatus() == 429 || response.getStatus() >= 500) {
                throw new ComposeUpstreamUnavailableException(
                        Messages.get("error.application_core.media.provider.impl.mps_video_provider_client.3"));
            }
            return response.body();
        } catch (ComposeUpstreamUnavailableException e) {
            throw e;
        } catch (Exception e) {
            throw new ComposeUpstreamUnavailableException(
                    Messages.get("error.application_core.media.provider.impl.mps_video_provider_client.3"), e);
        }
    }

    private JSONObject parse(String raw) {
        if (StrUtil.isBlank(raw)) {
            return new JSONObject();
        }
        try {
            return JSON.parseObject(raw);
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.mps_video_provider_client.17", StrUtil.length(raw)));
            return new JSONObject();
        }
    }
}
