package cn.tolim.righthand.application.core.media.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.constants.KlingConstants;
import cn.tolim.righthand.application.core.media.dto.KlingCallbackContext;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.provider.KlingCallbackSignatureUtil;
import cn.tolim.righthand.application.core.media.provider.KlingCallbackSupport;
import cn.tolim.righthand.application.core.media.provider.KlingStatusMapper;
import cn.tolim.righthand.application.core.media.provider.ProviderResponseHelper;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.service.KlingCallbackResult;
import cn.tolim.righthand.application.core.media.service.KlingCallbackService;
import cn.tolim.righthand.application.core.media.service.TaskCompletionService;
import cn.tolim.righthand.application.core.media.service.TaskDispatchService;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.application.core.platform.service.IRightHandMediaTaskService;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class KlingCallbackServiceImpl implements KlingCallbackService {

    private static final String IDEMPOTENCY_PREFIX = "kling:callback:webhook:";
    private static final int IDEMPOTENCY_TTL_DAYS = 7;
    private static final int PROCESSING_TTL_MINUTES = 5;
    private static final int TASK_CANDIDATE_LIMIT = 10;
    private static final String COMPLETED = "COMPLETED";

    private final IRightHandMediaTaskService rightHandMediaTaskService;
    private final IRightHandAiProviderService rightHandAiProviderService;
    private final IAiModelConfigService aiModelConfigService;
    private final TaskCompletionService taskCompletionService;
    private final TaskDispatchService taskDispatchService;
    private final RedisCache redisCache;

    @Override
    public KlingCallbackResult handleKlingCallback(String rawBody, KlingCallbackContext context) {
        try {
            return handle(rawBody, context);
        } catch (Exception ex) {
            log.error("Kling callback processing failed; polling remains authoritative", ex);
            return KlingCallbackResult.RETRYABLE_INTERNAL;
        }
    }

    private KlingCallbackResult handle(String rawBody, KlingCallbackContext context) {
        String providerSecret = resolveProviderWebhookSecret();
        boolean providerAuthenticated = verify(rawBody, context, providerSecret);
        JsonNode root = ProviderResponseHelper.readTree(rawBody);
        String providerTaskId = firstText(root, "id", "task_id");
        if (StrUtil.isBlank(providerTaskId)) {
            log.warn("Kling callback missing task id");
            return KlingCallbackResult.INVALID_SIGNATURE_OR_PAYLOAD;
        }
        List<RightHandMediaTask> candidates = findTaskCandidates(providerTaskId);
        if (candidates.isEmpty()) {
            if (!providerAuthenticated) {
                log.warn("Kling callback signature rejected for an unmatched task");
                return KlingCallbackResult.INVALID_SIGNATURE_OR_PAYLOAD;
            }
            log.info("Kling callback did not match a known task");
            return KlingCallbackResult.ACCEPTED;
        }
        RightHandMediaTask task = authenticateTask(candidates, rawBody, context);
        if (task == null) {
            log.warn(
                    "Kling callback signature rejected for matched task candidates, providerTaskId={}", providerTaskId);
            return KlingCallbackResult.INVALID_SIGNATURE_OR_PAYLOAD;
        }
        if (isTerminalTask(task)) {
            log.info("Kling callback duplicate for terminal task, taskId={}", task.getId());
            return KlingCallbackResult.ACCEPTED;
        }
        String providerStatus = firstText(root, "status", "task_status");
        if (!KlingStatusMapper.isKnown(providerStatus)) {
            log.warn("Kling callback contains unknown status, taskId={}, status={}", task.getId(), providerStatus);
            return KlingCallbackResult.INVALID_SIGNATURE_OR_PAYLOAD;
        }
        String normalized = KlingStatusMapper.normalize(providerStatus);
        ProviderTaskResult result = null;
        if (KlingStatusMapper.isTerminal(providerStatus)) {
            VideoOutput output = findVideoOutput(root);
            if (KlingConstants.TASK_STATUS_SUCCEEDED.equals(normalized) && StrUtil.isBlank(output.url())) {
                log.warn("Kling succeeded callback has no video output; polling will recheck, taskId={}", task.getId());
                return KlingCallbackResult.RETRYABLE_INTERNAL;
            }
            String rawError = KlingConstants.TASK_STATUS_FAILED.equals(normalized)
                    ? firstText(root, "message", "task_status_msg")
                    : null;
            result = ProviderTaskResult.builder()
                    .status(normalized)
                    .resultUrl(output.url())
                    .videoDurationSeconds(output.durationSeconds())
                    .errorMessage(KlingConstants.TASK_STATUS_FAILED.equals(normalized) ? safeFailure(rawError) : null)
                    .rawErrorMessage(rawError)
                    .rawResponse(rawBody)
                    .querySuccessful(Boolean.TRUE)
                    .providerStatus(providerStatus)
                    .terminalConfirmed(Boolean.TRUE)
                    .build();
        }
        String webhookId = context.getHeader(KlingConstants.CALLBACK_HEADER_ID);
        WebhookLease lease = acquireWebhook(webhookId);
        if (lease.completed()) {
            log.info("Kling callback duplicate, taskId={}", task.getId());
            return KlingCallbackResult.ACCEPTED;
        }
        if (!lease.acquired()) {
            log.info("Kling callback is already processing, taskId={}", task.getId());
            return KlingCallbackResult.RETRYABLE_INTERNAL;
        }
        try {
            if (!KlingStatusMapper.isTerminal(providerStatus)) {
                taskDispatchService.markUpstreamProgress(task);
            } else {
                boolean completed = taskCompletionService.completeTask(task.getId(), result);
                log.info(
                        "Kling callback terminal handling complete, taskId={}, status={}, completed={}",
                        task.getId(),
                        normalized,
                        completed);
            }
            markWebhookCompleted(lease.key());
            return KlingCallbackResult.ACCEPTED;
        } finally {
            releaseWebhookLease(lease);
        }
    }

    private String resolveProviderWebhookSecret() {
        LambdaQueryWrapper<RightHandAiProvider> wrapper = new LambdaQueryWrapper<>();
        wrapper.select(RightHandAiProvider::getProviderCode, RightHandAiProvider::getApiSecret)
                .eq(RightHandAiProvider::getProviderCode, KlingConstants.PROVIDER_CODE);
        List<RightHandAiProvider> providers = rightHandAiProviderService.list(wrapper);
        if (providers == null || providers.size() != 1) {
            return null;
        }
        RightHandAiProvider provider = providers.get(0);
        if (!Objects.equals(
                        KlingConstants.PROVIDER_CODE,
                        StrUtil.trimToEmpty(provider.getProviderCode()).toLowerCase(Locale.ROOT))
                || !KlingCallbackSignatureUtil.hasValidSecret(provider.getApiSecret())) {
            return null;
        }
        return provider.getApiSecret();
    }

    private List<RightHandMediaTask> findTaskCandidates(String providerTaskId) {
        LambdaQueryWrapper<RightHandMediaTask> wrapper = new LambdaQueryWrapper<>();
        wrapper.select(
                        RightHandMediaTask::getId,
                        RightHandMediaTask::getModelName,
                        RightHandMediaTask::getProtocol,
                        RightHandMediaTask::getProviderTaskId,
                        RightHandMediaTask::getStatus,
                        RightHandMediaTask::getUserId)
                .eq(RightHandMediaTask::getProviderTaskId, providerTaskId)
                .eq(RightHandMediaTask::getProtocol, KlingConstants.PROTOCOL_VIDEO)
                .in(
                        RightHandMediaTask::getStatus,
                        MediaTaskStatus.WAIT_CALLBACK.name(),
                        MediaTaskStatus.WAIT_POLL.name(),
                        MediaTaskStatus.PROCESSING.name(),
                        MediaTaskStatus.SUCCEEDED.name(),
                        MediaTaskStatus.FAILED.name())
                .orderByDesc(RightHandMediaTask::getId)
                .last("LIMIT " + TASK_CANDIDATE_LIMIT);
        List<RightHandMediaTask> tasks = rightHandMediaTaskService.list(wrapper);
        return tasks == null ? List.of() : tasks;
    }

    private RightHandMediaTask authenticateTask(
            List<RightHandMediaTask> candidates, String rawBody, KlingCallbackContext context) {
        RightHandMediaTask authenticated = null;
        for (RightHandMediaTask task : candidates) {
            AiModelConfigVo config = resolveModel(task);
            if (!isKling(config)
                    || StrUtil.isBlank(KlingCallbackSupport.resolveCallbackUrlForSubmission(config))
                    || !verify(rawBody, context, config.getApiSecret())) {
                continue;
            }
            if (authenticated != null) {
                log.warn(
                        "Kling callback matched multiple task credentials, providerTaskId={}",
                        task.getProviderTaskId());
                return null;
            }
            authenticated = task;
        }
        return authenticated;
    }

    private boolean isTerminalTask(RightHandMediaTask task) {
        return Objects.equals(MediaTaskStatus.SUCCEEDED.name(), task.getStatus())
                || Objects.equals(MediaTaskStatus.FAILED.name(), task.getStatus());
    }

    private AiModelConfigVo resolveModel(RightHandMediaTask task) {
        try {
            return aiModelConfigService.selectByModelCodeForUser(task.getModelName(), task.getUserId());
        } catch (Exception ex) {
            log.warn(
                    "Kling callback cannot resolve model, taskId={}, error={}",
                    task.getId(),
                    ex.getClass().getSimpleName());
            return null;
        }
    }

    private boolean isKling(AiModelConfigVo config) {
        return config != null
                && Objects.equals(
                        KlingConstants.PROVIDER_CODE,
                        StrUtil.trimToEmpty(config.getProviderCode()).toLowerCase(Locale.ROOT));
    }

    private boolean verify(String rawBody, KlingCallbackContext context, String secrets) {
        return context != null
                && KlingCallbackSignatureUtil.verify(
                        context.getHeader(KlingConstants.CALLBACK_HEADER_ID),
                        context.getHeader(KlingConstants.CALLBACK_HEADER_TIMESTAMP),
                        context.getHeader(KlingConstants.CALLBACK_HEADER_SIGNATURE),
                        rawBody,
                        secrets);
    }

    private WebhookLease acquireWebhook(String webhookId) {
        if (StrUtil.isBlank(webhookId)) {
            return WebhookLease.notAcquired();
        }
        String key = IDEMPOTENCY_PREFIX + DigestUtil.sha256Hex(webhookId);
        if (COMPLETED.equals(redisCache.getCacheObject(key))) {
            return WebhookLease.alreadyCompleted(key);
        }
        String token = "PROCESSING:" + UUID.randomUUID();
        boolean acquired = redisCache.setCacheObjectIfAbsent(key, token, PROCESSING_TTL_MINUTES, TimeUnit.MINUTES);
        if (!acquired && COMPLETED.equals(redisCache.getCacheObject(key))) {
            return WebhookLease.alreadyCompleted(key);
        }
        return acquired ? WebhookLease.acquired(key, token) : WebhookLease.notAcquired();
    }

    private void markWebhookCompleted(String key) {
        redisCache.setCacheObject(key, COMPLETED, IDEMPOTENCY_TTL_DAYS, TimeUnit.DAYS);
    }

    private void releaseWebhookLease(WebhookLease lease) {
        if (!lease.acquired()) {
            return;
        }
        try {
            redisCache.deleteObjectIfValueEquals(lease.key(), lease.token());
        } catch (Exception ex) {
            log.warn("Kling callback processing lease release failed, key={}", lease.key());
        }
    }

    private VideoOutput findVideoOutput(JsonNode root) {
        JsonNode outputs = root == null ? null : root.path("outputs");
        if (outputs != null && outputs.isArray()) {
            for (JsonNode item : outputs) {
                if ("video".equalsIgnoreCase(item.path("type").asText())) {
                    return new VideoOutput(
                            item.path("url").asText(null),
                            duration(item.path("duration").asText(null)));
                }
            }
        }
        JsonNode legacyVideos = root == null ? null : root.path("task_result").path("videos");
        if (legacyVideos != null && legacyVideos.isArray() && !legacyVideos.isEmpty()) {
            JsonNode item = legacyVideos.get(0);
            return new VideoOutput(
                    item.path("url").asText(null),
                    duration(item.path("duration").asText(null)));
        }
        return new VideoOutput(null, null);
    }

    private String firstText(JsonNode root, String... fields) {
        if (root == null) {
            return null;
        }
        for (String field : fields) {
            String value = root.path(field).asText(null);
            if (StrUtil.isNotBlank(value)) {
                return value;
            }
        }
        return null;
    }

    private Integer duration(String value) {
        try {
            return StrUtil.isBlank(value)
                    ? null
                    : new BigDecimal(value.trim())
                            .setScale(0, RoundingMode.CEILING)
                            .intValueExact();
        } catch (Exception ex) {
            return null;
        }
    }

    private String safeFailure(String message) {
        String normalized = StrUtil.trimToEmpty(message).toLowerCase();
        return normalized.contains("content")
                        || normalized.contains("policy")
                        || normalized.contains("safety")
                        || normalized.contains("risk")
                ? "生成内容未通过安全校验"
                : "上游任务执行失败";
    }

    private record VideoOutput(String url, Integer durationSeconds) {}

    private record WebhookLease(String key, String token, boolean acquired, boolean completed) {
        private static WebhookLease acquired(String key, String token) {
            return new WebhookLease(key, token, true, false);
        }

        private static WebhookLease alreadyCompleted(String key) {
            return new WebhookLease(key, null, false, true);
        }

        private static WebhookLease notAcquired() {
            return new WebhookLease(null, null, false, false);
        }
    }
}
