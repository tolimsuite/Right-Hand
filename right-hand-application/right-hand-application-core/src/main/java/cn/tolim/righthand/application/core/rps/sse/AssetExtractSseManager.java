package cn.tolim.righthand.application.core.rps.sse;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.common.error.ErrorNormalizer;
import cn.tolim.righthand.application.core.common.error.RefundStatusMapper;
import cn.tolim.righthand.application.core.common.error.TaskErrorResult;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.media.dto.TaskEtaVO;
import cn.tolim.righthand.application.core.media.eta.MediaEtaService;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskService;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.communal.integration.oss.util.MediaPayloadUrlNormalizer;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.i18n.Messages;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Slf4j
@Component
public class AssetExtractSseManager {
    private static final String PROGRESS_KEY_PREFIX = "asset:task:progress:";
    private static final int PROGRESS_TTL_MINUTES = 30;

    private final ConcurrentHashMap<Long, SseEmitter> emitters = new ConcurrentHashMap<>();

    private final ConcurrentHashMap<Long, Long> lastLocalPushMillis = new ConcurrentHashMap<>();

    @Resource
    private RedisCache redisCache;

    @Resource
    private MediaPayloadUrlNormalizer mediaPayloadUrlNormalizer;

    @Resource
    private IRightHandExtractTaskService extractTaskService;

    @Resource
    private MediaEtaService mediaEtaService;

    public void register(Long taskId, SseEmitter emitter) {
        SseEmitter old = emitters.put(taskId, emitter);
        if (Objects.nonNull(old) && old != emitter) {
            try {
                old.complete();
            } catch (Exception ignore) {
            }
        }
        lastLocalPushMillis.remove(taskId);
        log.info(Messages.get("log.application_core.rps.sse.asset_extract_sse_manager.1", taskId));
    }

    public void unregister(Long taskId) {
        emitters.remove(taskId);
        lastLocalPushMillis.remove(taskId);
    }

    public void unregister(Long taskId, SseEmitter expected) {
        if (Objects.isNull(expected)) {
            return;
        }
        boolean removed = emitters.remove(taskId, expected);
        if (removed) {
            lastLocalPushMillis.remove(taskId);
        }
    }

    public long getLastLocalPushMillis(Long taskId) {
        return lastLocalPushMillis.getOrDefault(taskId, 0L);
    }

    public void sendProgress(Long taskId, String stage, int progress, String message) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("taskId", taskId);
        snapshot.put("status", "PROCESSING");
        snapshot.put("stage", stage);
        snapshot.put("progress", progress);
        snapshot.put("message", message);
        enrichTaskContext(taskId, snapshot, false);
        snapshot.put("updateTime", DateUtils.getTime());
        snapshot.put("updateMillis", System.currentTimeMillis());
        saveProgressSnapshot(taskId, snapshot);

        SseEmitter emitter = emitters.get(taskId);
        if (Objects.isNull(emitter)) {
            return;
        }
        try {
            emitter.send(
                    SseEmitter.event().name("progress").data(normalizePayload(snapshot), MediaType.APPLICATION_JSON));
            lastLocalPushMillis.put(taskId, (Long) snapshot.get("updateMillis"));
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.sse.asset_extract_sse_manager.2", taskId, stage));
            emitters.remove(taskId, emitter);
        }
    }

    public void sendAdmitted(Long taskId) {
        try {
            Map<String, Object> existing = redisCache.getCacheObject(buildProgressKey(taskId));
            if (Objects.nonNull(existing)) {
                String status = String.valueOf(existing.getOrDefault("status", ""));
                if (!"QUEUED".equals(status)) {
                    return;
                }
            }
        } catch (Exception ignore) {
        }

        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("taskId", taskId);
        snapshot.put("status", "PROCESSING");
        snapshot.put("stage", "admitted");
        snapshot.put("progress", 5);
        snapshot.put("message", "已获得执行名额，准备开始");
        enrichTaskContext(taskId, snapshot, false);
        snapshot.put("updateTime", DateUtils.getTime());
        snapshot.put("updateMillis", System.currentTimeMillis());
        saveProgressSnapshot(taskId, snapshot);

        SseEmitter emitter = emitters.get(taskId);
        if (Objects.isNull(emitter)) {
            return;
        }
        try {
            emitter.send(
                    SseEmitter.event().name("progress").data(normalizePayload(snapshot), MediaType.APPLICATION_JSON));
            lastLocalPushMillis.put(taskId, (Long) snapshot.get("updateMillis"));
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.sse.asset_extract_sse_manager.3", taskId));
            emitters.remove(taskId, emitter);
        }
    }

    public void sendStepProgress(
            Long taskId,
            String stage,
            int progress,
            String stepId,
            String stepTitle,
            Integer stepIndex,
            Integer stepTotal) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("taskId", taskId);
        snapshot.put("status", "PROCESSING");
        snapshot.put("stage", stage);
        snapshot.put("progress", progress);
        snapshot.put("message", stepTitle);
        snapshot.put("stepId", stepId);
        snapshot.put("stepTitle", stepTitle);
        snapshot.put("stepIndex", stepIndex);
        snapshot.put("stepTotal", stepTotal);
        enrichTaskContext(taskId, snapshot, false);
        snapshot.put("updateTime", DateUtils.getTime());
        snapshot.put("updateMillis", System.currentTimeMillis());
        saveProgressSnapshot(taskId, snapshot);

        SseEmitter emitter = emitters.get(taskId);
        if (Objects.isNull(emitter)) {
            return;
        }
        try {
            emitter.send(
                    SseEmitter.event().name("progress").data(normalizePayload(snapshot), MediaType.APPLICATION_JSON));
            lastLocalPushMillis.put(taskId, (Long) snapshot.get("updateMillis"));
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.sse.asset_extract_sse_manager.4", taskId, stage));
            emitters.remove(taskId, emitter);
        }
    }

    public void sendStepProgressWithData(
            Long taskId,
            String stage,
            int progress,
            String stepId,
            String stepTitle,
            Integer stepIndex,
            Integer stepTotal,
            Map<String, Object> extras) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("taskId", taskId);
        snapshot.put("status", "PROCESSING");
        snapshot.put("stage", stage);
        snapshot.put("progress", progress);
        snapshot.put("message", stepTitle);
        snapshot.put("stepId", stepId);
        snapshot.put("stepTitle", stepTitle);
        snapshot.put("stepIndex", stepIndex);
        snapshot.put("stepTotal", stepTotal);
        enrichTaskContext(taskId, snapshot, false);
        if (Objects.nonNull(extras) && !extras.isEmpty()) {
            extras.forEach(snapshot::putIfAbsent);
        }
        snapshot.put("updateTime", DateUtils.getTime());
        snapshot.put("updateMillis", System.currentTimeMillis());
        saveProgressSnapshot(taskId, snapshot);

        SseEmitter emitter = emitters.get(taskId);
        if (Objects.isNull(emitter)) {
            return;
        }
        try {
            emitter.send(
                    SseEmitter.event().name("progress").data(normalizePayload(snapshot), MediaType.APPLICATION_JSON));
            lastLocalPushMillis.put(taskId, (Long) snapshot.get("updateMillis"));
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.sse.asset_extract_sse_manager.5", taskId, stage));
            emitters.remove(taskId, emitter);
        }
    }

    public void sendComplete(Long taskId, Object data) {
        sendComplete(taskId, data, (Long) null, null);
    }

    public void sendComplete(Long taskId, Object data, Long chainChildTaskId, String chainChildTaskType) {
        sendComplete(taskId, data, singletonTaskId(chainChildTaskId), chainChildTaskType);
    }

    public void sendComplete(Long taskId, Object data, List<Long> chainChildTaskIds, String chainChildTaskType) {
        Long chainChildTaskId = firstTaskId(chainChildTaskIds);
        saveTerminalSnapshot(taskId, "SUCCEEDED", "任务完成", chainChildTaskIds, chainChildTaskType);

        SseEmitter emitter = emitters.get(taskId);
        if (Objects.isNull(emitter)) {
            return;
        }
        try {
            Object payload = withChain(withTaskId(data, taskId), chainChildTaskIds, chainChildTaskType);
            emitter.send(
                    SseEmitter.event().name("complete").data(normalizePayload(payload), MediaType.APPLICATION_JSON));
            emitter.complete();
            log.info(
                    Messages.get("log.application_core.rps.sse.asset_extract_sse_manager.6", taskId, chainChildTaskId));
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.sse.asset_extract_sse_manager.7", taskId));
            emitters.remove(taskId, emitter);
        }
    }

    public void sendPartialFailed(Long taskId, Object data, String message) {
        sendPartialFailed(taskId, data, message, (Long) null, null);
    }

    public void sendPartialFailed(
            Long taskId, Object data, String message, Long chainChildTaskId, String chainChildTaskType) {
        sendPartialFailed(taskId, data, message, singletonTaskId(chainChildTaskId), chainChildTaskType);
    }

    public void sendPartialFailed(
            Long taskId, Object data, String message, List<Long> chainChildTaskIds, String chainChildTaskType) {
        Long chainChildTaskId = firstTaskId(chainChildTaskIds);
        saveTerminalSnapshot(
                taskId,
                "PARTIAL_FAILED",
                blankToDefault(message, Messages.get("error.application_core.rps.sse.asset_extract_sse_manager.1")),
                chainChildTaskIds,
                chainChildTaskType);

        SseEmitter emitter = emitters.get(taskId);
        if (Objects.isNull(emitter)) {
            return;
        }
        try {
            Object payload = withChain(withTaskId(data, taskId), chainChildTaskIds, chainChildTaskType);
            emitter.send(SseEmitter.event()
                    .name("partial_failed")
                    .data(normalizePayload(payload), MediaType.APPLICATION_JSON));
            emitter.complete();
            log.info(
                    Messages.get("log.application_core.rps.sse.asset_extract_sse_manager.8", taskId, chainChildTaskId));
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.sse.asset_extract_sse_manager.9", taskId));
            emitters.remove(taskId, emitter);
        }
    }

    private static String blankToDefault(String s, String def) {
        return (s == null || s.trim().isEmpty()) ? def : s;
    }

    private Object withChain(Object payload, Long chainChildTaskId, String chainChildTaskType) {
        return withChain(payload, singletonTaskId(chainChildTaskId), chainChildTaskType);
    }

    private Object withChain(Object payload, List<Long> chainChildTaskIds, String chainChildTaskType) {
        List<Long> safeTaskIds = normalizeTaskIds(chainChildTaskIds);
        Long chainChildTaskId = firstTaskId(safeTaskIds);
        if (chainChildTaskId != null && payload instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> map = (Map<String, Object>) payload;
            map.put("chainChildTaskId", chainChildTaskId);
            map.put("chainChildTaskIds", safeTaskIds);
            map.put("chainChildTaskType", chainChildTaskType);
        }
        return payload;
    }

    public void sendWarning(Long taskId, String message) {
        SseEmitter emitter = emitters.get(taskId);
        if (Objects.isNull(emitter)) {
            return;
        }
        try {
            emitter.send(SseEmitter.event()
                    .name("warning")
                    .data(Map.of("taskId", taskId, "message", message), MediaType.APPLICATION_JSON));
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.sse.asset_extract_sse_manager.10", taskId));
            emitters.remove(taskId, emitter);
        }
    }

    public void sendCancelled(Long taskId, String message) {
        saveTerminalSnapshot(taskId, "CANCELLED", message);

        SseEmitter emitter = emitters.get(taskId);
        if (Objects.isNull(emitter)) {
            return;
        }
        try {
            emitter.send(SseEmitter.event()
                    .name("cancelled")
                    .data(Map.of("taskId", taskId, "message", message), MediaType.APPLICATION_JSON));
            emitter.complete();
            log.info(Messages.get("log.application_core.rps.sse.asset_extract_sse_manager.11", taskId));
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.sse.asset_extract_sse_manager.12", taskId));
            emitters.remove(taskId, emitter);
        }
    }

    public void sendError(Long taskId, String errorMessage) {
        TaskErrorResult errorResult = ErrorNormalizer.normalize(
                Objects.isNull(taskId) ? null : String.valueOf(taskId), null, null, -1, errorMessage);
        sendError(taskId, errorResult);
    }

    public void sendError(Long taskId, TaskErrorResult errorResult) {
        RightHandExtractTask task = loadTask(taskId);
        if (Objects.nonNull(task) && TaskErrorSnapshot.read(task.getErrorDetailJson()) != null) {
            errorResult = TaskErrorSnapshot.fromTask(task);
        }
        Map<String, Object> payload = assembleErrorEvent(taskId, task, errorResult);

        saveTerminalSnapshot(taskId, "FAILED", errorResult, task, payload);

        SseEmitter emitter = emitters.get(taskId);
        if (Objects.isNull(emitter)) {
            return;
        }
        try {
            emitter.send(SseEmitter.event().name("error").data(payload, MediaType.APPLICATION_JSON));
            emitter.complete();
            log.info(Messages.get(
                    "log.application_core.rps.sse.asset_extract_sse_manager.13", taskId, errorResult.getErrorCode()));
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.sse.asset_extract_sse_manager.14", taskId));
            emitters.remove(taskId, emitter);
        }
    }

    public Map<String, Object> buildErrorEventFromTask(RightHandExtractTask task) {
        if (Objects.isNull(task)) {
            return new LinkedHashMap<>();
        }
        return assembleErrorEvent(task.getId(), task, TaskErrorSnapshot.fromTask(task));
    }

    private Map<String, Object> assembleErrorEvent(
            Long taskId, RightHandExtractTask task, TaskErrorResult errorResult) {
        Map<String, Object> payload = buildErrorPayload(errorResult);
        payload.put("taskId", taskId);
        applyTaskContext(task, payload, false);
        applyBillingState(task, payload);
        return payload;
    }

    private void applyBillingState(RightHandExtractTask task, Map<String, Object> payload) {
        if (Objects.isNull(task)) {
            return;
        }
        boolean hasFrozen = Objects.nonNull(task.getFrozenAmount())
                && task.getFrozenAmount().signum() > 0;
        payload.put("billingStatus", task.getBillingStatus());
        payload.put(
                "refundStatus",
                RefundStatusMapper.resolveWithFrozen(task.getStatus(), task.getBillingStatus(), hasFrozen));
    }

    static Map<String, Object> buildErrorPayload(TaskErrorResult errorResult) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("taskStatus", errorResult.getTaskStatus() != null ? errorResult.getTaskStatus() : "FAILED");
        payload.put("errorCode", errorResult.getErrorCode());
        payload.put("errorType", errorResult.getErrorType());
        payload.put("errorSource", errorResult.getErrorSource());
        payload.put("userMessage", errorResult.getUserMessage());
        payload.put("retryable", errorResult.isRetryable());
        payload.put("billingStatus", errorResult.getBillingStatus());
        payload.put("refundStatus", errorResult.getRefundStatus());
        payload.put("errorMessage", errorResult.getUserMessage());
        return payload;
    }

    public static String buildProgressKey(Long taskId) {
        return PROGRESS_KEY_PREFIX + taskId;
    }

    private Object normalizePayload(Object payload) {
        return Objects.isNull(mediaPayloadUrlNormalizer) ? payload : mediaPayloadUrlNormalizer.normalize(payload);
    }

    private void saveProgressSnapshot(Long taskId, Map<String, Object> snapshot) {
        try {
            String key = buildProgressKey(taskId);
            redisCache.setCacheObject(key, snapshot, PROGRESS_TTL_MINUTES, TimeUnit.MINUTES);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.sse.asset_extract_sse_manager.15", taskId), e);
        }
    }

    public void sendQueued(Long taskId, int position, int ahead, int queueTotal, String blockedBy) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("taskId", taskId);
        snapshot.put("status", "QUEUED");
        snapshot.put("stage", "queued");
        snapshot.put("progress", 0);
        snapshot.put("position", position);
        snapshot.put("ahead", ahead);
        snapshot.put("queueTotal", queueTotal);
        snapshot.put("blockedBy", blockedBy);
        snapshot.put(
                "message",
                blockedBy != null ? ("正在排队，当前第 " + position + " 位，等待执行名额") : ("正在排队，当前第 " + position + " 位"));
        enrichTaskContext(taskId, snapshot, false);
        snapshot.put("updateTime", DateUtils.getTime());
        snapshot.put("updateMillis", System.currentTimeMillis());
        saveProgressSnapshot(taskId, snapshot);

        SseEmitter emitter = emitters.get(taskId);
        if (Objects.isNull(emitter)) {
            return;
        }
        try {
            emitter.send(SseEmitter.event().name("queued").data(snapshot, MediaType.APPLICATION_JSON));
            lastLocalPushMillis.put(taskId, (Long) snapshot.get("updateMillis"));
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.sse.asset_extract_sse_manager.16", taskId));
            emitters.remove(taskId, emitter);
        }
    }

    private void saveTerminalSnapshot(Long taskId, String status, String message) {
        saveTerminalSnapshot(taskId, status, message, (Long) null, null);
    }

    private void enrichTaskContext(Long taskId, Map<String, Object> snapshot, boolean prefixMessage) {
        applyTaskContext(loadTask(taskId), snapshot, prefixMessage);
    }

    private void applyTaskContext(RightHandExtractTask task, Map<String, Object> snapshot, boolean prefixMessage) {
        if (Objects.isNull(task)) {
            return;
        }
        snapshot.putIfAbsent("projectId", task.getProjectId());
        snapshot.putIfAbsent("episodeId", task.getEpisodeId());
        snapshot.putIfAbsent("taskType", task.getTaskType());
        snapshot.putIfAbsent("taskTitle", taskTitle(task.getTaskType()));
        snapshot.putIfAbsent("taskScope", taskScope(task));
        try {
            TaskEtaVO eta = mediaEtaService.estimateParentTask(task, snapshot);
            if (Objects.nonNull(eta)) {
                snapshot.put("eta", eta);
            }
        } catch (Exception e) {
            log.debug(Messages.get(
                    "log.application_core.rps.sse.asset_extract_sse_manager.17", task.getId(), e.getMessage()));
        }
        if (prefixMessage) {
            Object message = snapshot.get("message");
            snapshot.put("message", prefixTaskMessage(task, Objects.isNull(message) ? "" : String.valueOf(message)));
            Object stepTitle = snapshot.get("stepTitle");
            if (Objects.nonNull(stepTitle)) {
                snapshot.put("stepTitle", prefixTaskMessage(task, String.valueOf(stepTitle)));
            }
        }
    }

    private RightHandExtractTask loadTask(Long taskId) {
        if (Objects.isNull(taskId) || Objects.isNull(extractTaskService)) {
            return null;
        }
        try {
            return extractTaskService.getById(taskId);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.sse.asset_extract_sse_manager.18", taskId));
            return null;
        }
    }

    private String taskScope(RightHandExtractTask task) {
        String project = Objects.nonNull(task.getProjectId()) ? "项目" + task.getProjectId() : "未知项目";
        String episode = Objects.nonNull(task.getEpisodeId()) && task.getEpisodeId() > 0
                ? "第" + task.getEpisodeId() + "集"
                : "主项目";
        return project + "·" + episode + "·" + taskTitle(task.getTaskType());
    }

    private String prefixTaskMessage(RightHandExtractTask task, String message) {
        String scope = taskScope(task);
        if (StrUtil.isBlank(message)) {
            return scope;
        }
        if (message.startsWith(scope) || message.startsWith("项目")) {
            return message;
        }
        return scope + "：" + message;
    }

    private String taskTitle(String taskType) {
        if (Objects.isNull(taskType)) {
            return "任务";
        }
        return switch (taskType) {
            case "storyboard_script_batch" -> "分镜脚本";
            case "storyboard_image_prompt_batch" -> "分镜图脚本";
            case "storyboard_video_prompt_batch" -> "视频提示词";
            case "storyboard_image_generate" -> "分镜图生成";
            case "storyboard_video_generate" -> "分镜视频生成";
            case "form_generate_batch" -> "形象生成";
            case "form_image_batch" -> "形象图生成";
            case "asset_extract" -> "素材提取";
            case "storyboard_lip_sync_single" -> "对口型";
            case "storyboard_lip_sync_generate" -> "批量对口型";
            default -> taskType;
        };
    }

    private void saveTerminalSnapshot(
            Long taskId, String status, String message, Long chainChildTaskId, String chainChildTaskType) {
        saveTerminalSnapshot(taskId, status, message, singletonTaskId(chainChildTaskId), chainChildTaskType);
    }

    private void saveTerminalSnapshot(
            Long taskId, String status, String message, List<Long> chainChildTaskIds, String chainChildTaskType) {
        try {
            Map<String, Object> snapshot = new LinkedHashMap<>();
            snapshot.put("taskId", taskId);
            snapshot.put("status", status);
            snapshot.put("progress", 100);
            snapshot.put("message", message);
            enrichTaskContext(taskId, snapshot, false);
            snapshot.put("updateTime", DateUtils.getTime());
            snapshot.put("updateMillis", System.currentTimeMillis());
            List<Long> safeTaskIds = normalizeTaskIds(chainChildTaskIds);
            Long chainChildTaskId = firstTaskId(safeTaskIds);
            if (chainChildTaskId != null) {
                snapshot.put("chainChildTaskId", chainChildTaskId);
                snapshot.put("chainChildTaskIds", safeTaskIds);
                snapshot.put("chainChildTaskType", chainChildTaskType);
            }
            String key = buildProgressKey(taskId);
            redisCache.setCacheObject(key, snapshot, 5, TimeUnit.MINUTES);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.sse.asset_extract_sse_manager.19", taskId), e);
        }
    }

    private static List<Long> singletonTaskId(Long taskId) {
        List<Long> result = new ArrayList<>();
        if (taskId != null && taskId > 0) {
            result.add(taskId);
        }
        return result;
    }

    private static List<Long> normalizeTaskIds(List<Long> taskIds) {
        List<Long> result = new ArrayList<>();
        if (taskIds == null) {
            return result;
        }
        for (Long taskId : taskIds) {
            if (taskId != null && taskId > 0 && !result.contains(taskId)) {
                result.add(taskId);
            }
        }
        return result;
    }

    private static Long firstTaskId(List<Long> taskIds) {
        return taskIds == null || taskIds.isEmpty() ? null : taskIds.get(0);
    }

    private void saveTerminalSnapshot(
            Long taskId,
            String status,
            TaskErrorResult errorResult,
            RightHandExtractTask task,
            Map<String, Object> errorPayload) {
        try {
            Map<String, Object> snapshot = new LinkedHashMap<>();
            snapshot.put("taskId", taskId);
            snapshot.put("status", status);
            snapshot.put("progress", 100);
            snapshot.put("message", errorResult.getUserMessage());
            applyTaskContext(task, snapshot, false);
            snapshot.put("updateTime", DateUtils.getTime());
            snapshot.put("updateMillis", System.currentTimeMillis());
            snapshot.put("errorPayload", errorPayload);
            String key = buildProgressKey(taskId);
            redisCache.setCacheObject(key, snapshot, 5, TimeUnit.MINUTES);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.sse.asset_extract_sse_manager.20", taskId), e);
        }
    }

    private Object withTaskId(Object data, Long taskId) {
        if (data instanceof Map<?, ?> map) {
            Map<String, Object> payload = new LinkedHashMap<>();
            map.forEach((key, value) -> payload.put(String.valueOf(key), value));
            payload.putIfAbsent("taskId", taskId);
            return payload;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("taskId", taskId);
        payload.put("data", data);
        return payload;
    }
}
