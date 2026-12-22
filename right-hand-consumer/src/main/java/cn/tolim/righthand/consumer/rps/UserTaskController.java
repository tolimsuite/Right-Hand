package cn.tolim.righthand.consumer.rps;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.media.eta.MediaEtaService;
import cn.tolim.righthand.application.core.media.service.TaskCompletionService;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskService;
import cn.tolim.righthand.application.core.rps.assembler.TaskDetailAssembler;
import cn.tolim.righthand.application.core.rps.dto.CancelBatchRequest;
import cn.tolim.righthand.application.core.rps.dto.CancelBatchResult;
import cn.tolim.righthand.application.core.rps.dto.CancelTaskRequest;
import cn.tolim.righthand.application.core.rps.dto.TaskDetailRequest;
import cn.tolim.righthand.application.core.rps.dto.TaskDetailVO;
import cn.tolim.righthand.application.core.rps.dto.TaskListRequest;
import cn.tolim.righthand.application.core.rps.dto.TaskResumeRequest;
import cn.tolim.righthand.application.core.rps.service.IAssetExtractService;
import cn.tolim.righthand.application.core.rps.service.ITaskResumeService;
import cn.tolim.righthand.application.core.rps.sse.AssetExtractSseManager;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.communal.integration.oss.util.MediaPayloadUrlNormalizer;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping(API_PATH + "/user/task")
public class UserTaskController extends BaseController {
    @Resource
    private IRightHandExtractTaskService extractTaskService;

    @Resource
    private IAssetExtractService assetExtractService;

    @Resource
    private AssetExtractSseManager sseManager;

    @Resource
    private ObjectMapper objectMapper;

    @Resource
    private RedisCache redisCache;

    @Resource
    private MediaPayloadUrlNormalizer mediaPayloadUrlNormalizer;

    @Resource
    private ITaskResumeService taskResumeService;

    @Resource
    private MediaEtaService mediaEtaService;

    @Resource
    private TaskCompletionService taskCompletionService;

    @PostMapping("/resume")
    public AjaxResult resumeTask(@Valid @RequestBody TaskResumeRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            Object data = taskResumeService.resume(request.getTaskId(), userId);
            return AjaxResult.success(Messages.get("message.consumer.rps.user_task_controller.1"), data);
        } catch (ServiceException e) {
            logger.error(Messages.get("log.consumer.rps.user_task_controller.1", e.getMessage()), e);
            return error(e.getMessage());
        } catch (RuntimeException e) {
            logger.error(Messages.get("log.consumer.rps.user_task_controller.2"), e);
            return error(Messages.get("message.consumer.rps.user_task_controller.4"));
        }
    }

    @PostMapping("/cancel")
    public AjaxResult cancelTask(@Valid @RequestBody CancelTaskRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            if ("MEDIA".equals(request.getTaskSource())) {
                String state = taskCompletionService.cancelQueuedUserTask(request.getTaskId(), userId);
                if ("IN_PROGRESS".equals(state))
                    return error(Messages.get("message.consumer.rps.user_task_controller.5"));
                if ("FINISHED".equals(state)) return error(Messages.get("message.consumer.rps.user_task_controller.6"));
                return AjaxResult.success(
                        "ALREADY_CANCELLED".equals(state)
                                ? Messages.get("message.consumer.rps.user_task_controller.11")
                                : Messages.get("message.consumer.rps.user_task_controller.12"),
                        Map.of("taskId", String.valueOf(request.getTaskId()), "status", "CANCELLED"));
            }
            if (request.getTaskSource() != null && !"EXTRACT".equals(request.getTaskSource())) {
                return error(Messages.get("message.consumer.rps.user_task_controller.7"));
            }
            assetExtractService.cancelTask(request.getTaskId(), userId);
            return success(Messages.get("message.consumer.rps.user_task_controller.2"));
        } catch (ServiceException e) {
            logger.error(Messages.get("log.consumer.rps.user_task_controller.3", e.getMessage()), e);
            return error(e.getMessage());
        } catch (RuntimeException e) {
            logger.error(Messages.get("log.consumer.rps.user_task_controller.4"), e);
            return error(Messages.get("message.consumer.rps.user_task_controller.8"));
        }
    }

    @PostMapping("/cancel-batch")
    public AjaxResult cancelBatch(@Valid @RequestBody CancelBatchRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            if ("MEDIA".equals(request.getTaskSource())) {
                if (request.getTaskIds().size() > 100)
                    return error(Messages.get("message.consumer.rps.user_task_controller.9"));
                List<Map<String, String>> items = new ArrayList<>();
                int cancelled = 0, alreadyCancelled = 0, running = 0, finished = 0, rejected = 0;
                for (Long taskId : new LinkedHashSet<>(request.getTaskIds())) {
                    String state;
                    try {
                        state = taskCompletionService.cancelQueuedUserTask(taskId, userId);
                    } catch (ServiceException invalid) {
                        state = "REJECTED";
                    }
                    items.add(Map.of("taskId", String.valueOf(taskId), "status", state));
                    switch (state) {
                        case "CANCELLED" -> cancelled++;
                        case "ALREADY_CANCELLED" -> alreadyCancelled++;
                        case "IN_PROGRESS" -> running++;
                        case "FINISHED" -> finished++;
                        default -> rejected++;
                    }
                }
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("cancelCount", cancelled);
                result.put("alreadyCancelledCount", alreadyCancelled);
                result.put("runningCount", running);
                result.put("finishedCount", finished);
                result.put("rejectedCount", rejected);
                result.put("items", items);
                return AjaxResult.success(Messages.get("message.consumer.rps.user_task_controller.3"), result);
            }
            if (request.getTaskSource() != null && !"EXTRACT".equals(request.getTaskSource())) {
                return error(Messages.get("message.consumer.rps.user_task_controller.7"));
            }
            CancelBatchResult result = assetExtractService.cancelBatchTasks(request.getTaskIds(), userId);
            return success(result);
        } catch (ServiceException e) {
            logger.error(Messages.get("log.consumer.rps.user_task_controller.5", e.getMessage()), e);
            return error(e.getMessage());
        } catch (RuntimeException e) {
            logger.error(Messages.get("log.consumer.rps.user_task_controller.6"), e);
            return error(Messages.get("message.consumer.rps.user_task_controller.8"));
        }
    }

    private static final ScheduledExecutorService POLL_SCHEDULER = Executors.newScheduledThreadPool(4, r -> {
        Thread t = new Thread(r, "sse-redis-poll");
        t.setDaemon(true);
        return t;
    });

    private static final int SSE_HEARTBEAT_INTERVAL_SECONDS = 15;
    private static final long REDIS_POLL_INTERVAL_MS = 1500L;
    private static final long SSE_TIMEOUT_MS = 1_800_000L;

    private HttpHeaders buildSseHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setCacheControl("no-cache");
        headers.set("X-Accel-Buffering", "no");
        headers.setConnection("keep-alive");
        headers.setContentType(MediaType.TEXT_EVENT_STREAM);
        return headers;
    }

    @PostMapping("/list")
    public AjaxResult list(@RequestBody(required = false) TaskListRequest request) {
        Long userId = SecurityUtils.getUserId();

        LambdaQueryWrapper<RightHandExtractTask> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandExtractTask::getUserId, userId);
        wrapper.eq(RightHandExtractTask::getDelFlag, "0");

        int pageNum = 1;
        int pageSize = 10;
        if (request != null) {
            if (Objects.nonNull(request.getProjectId())) {
                wrapper.eq(RightHandExtractTask::getProjectId, request.getProjectId());
            }
            if (StrUtil.isNotBlank(request.getTaskType())) {
                wrapper.eq(RightHandExtractTask::getTaskType, request.getTaskType());
            }
            if (StrUtil.isNotBlank(request.getStatus())) {
                wrapper.eq(RightHandExtractTask::getStatus, request.getStatus());
            }
            if (Objects.nonNull(request.getPageNum()) && request.getPageNum() >= 1) {
                pageNum = request.getPageNum();
            }
            if (Objects.nonNull(request.getPageSize()) && request.getPageSize() >= 1) {
                pageSize = Math.min(request.getPageSize(), 50);
            }
        }

        wrapper.select(
                RightHandExtractTask::getId,
                RightHandExtractTask::getProjectId,
                RightHandExtractTask::getEpisodeId,
                RightHandExtractTask::getTaskType,
                RightHandExtractTask::getStatus,
                RightHandExtractTask::getErrorMessage,
                RightHandExtractTask::getErrorDetailJson,
                RightHandExtractTask::getTotalCount,
                RightHandExtractTask::getModelCode,
                RightHandExtractTask::getCreateTime,
                RightHandExtractTask::getUpdateTime);

        wrapper.orderByDesc(RightHandExtractTask::getCreateTime);

        IPage<RightHandExtractTask> page = extractTaskService.page(new Page<>(pageNum, pageSize), wrapper);
        for (RightHandExtractTask task : page.getRecords()) {
            if (StrUtil.isNotBlank(task.getErrorMessage()) || StrUtil.isNotBlank(task.getErrorDetailJson())) {
                task.setErrorMessage(TaskErrorSnapshot.fromTask(task).getUserMessage());
            }
        }
        AjaxResult ajax = AjaxResult.success();
        ajax.put("data", page.getRecords());
        ajax.put("total", page.getTotal());
        ajax.put("pageNum", page.getCurrent());
        ajax.put("pageSize", page.getSize());
        return ajax;
    }

    @PostMapping("/detail")
    public AjaxResult detail(@Valid @RequestBody TaskDetailRequest request) {
        Long userId = SecurityUtils.getUserId();
        RightHandExtractTask task = findOwnTaskForDetail(request.getTaskId(), userId);
        if (Objects.isNull(task)) {
            return error(Messages.get("message.consumer.rps.user_task_controller.10"));
        }
        TaskDetailVO vo = TaskDetailAssembler.toDetailVO(task);
        vo.setResultData(normalizeResultDataJson(vo.getResultData()));
        if ("QUEUED".equals(task.getStatus())) {
            vo.setQueuePosition(assetExtractService.getTaskQueuePosition(task.getId()));
        }
        Map<String, Object> etaContext = new LinkedHashMap<>();
        if (vo.getQueuePosition() != null) {
            etaContext.put("position", vo.getQueuePosition());
            etaContext.put("ahead", Math.max(0, vo.getQueuePosition() - 1));
        }
        vo.setEta(mediaEtaService.estimateParentTask(task, etaContext));
        return success(vo);
    }

    @GetMapping(value = "/stream/{taskId}", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> streamTaskProgress(@PathVariable Long taskId) {
        Long userId = SecurityUtils.getUserId();
        HttpHeaders headers = buildSseHeaders();

        RightHandExtractTask task = findOwnTaskForStream(taskId, userId);
        if (Objects.isNull(task)) {
            SseEmitter emitter = new SseEmitter(0L);
            trySendError(
                    emitter,
                    taskId,
                    Messages.get("error.application_core.media.provider.audio.official_audio_task_access.1"));
            return ResponseEntity.ok().headers(headers).body(emitter);
        }

        if ("SUCCEEDED".equals(task.getStatus())) {
            SseEmitter emitter = new SseEmitter(0L);
            trySendComplete(emitter, taskId, task.getResultData());
            return ResponseEntity.ok().headers(headers).body(emitter);
        }

        if ("FAILED".equals(task.getStatus())) {
            SseEmitter emitter = new SseEmitter(0L);
            trySendStructuredError(emitter, task);
            return ResponseEntity.ok().headers(headers).body(emitter);
        }

        if ("CANCELLED".equals(task.getStatus())) {
            SseEmitter emitter = new SseEmitter(0L);
            trySendCancelled(emitter, taskId, "用户取消");
            return ResponseEntity.ok().headers(headers).body(emitter);
        }

        if ("PARTIAL_FAILED".equals(task.getStatus())) {
            SseEmitter emitter = new SseEmitter(0L);
            trySendPartialFailed(emitter, taskId, task.getResultData());
            return ResponseEntity.ok().headers(headers).body(emitter);
        }

        String status = task.getStatus();
        if ("QUEUED".equals(status) || "PENDING".equals(status) || "PROCESSING".equals(status)) {
            SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
            sseManager.register(taskId, emitter);

            tryFlushOpening(emitter);

            FirstPacketResult firstResult = sendFirstPacket(emitter, taskId);
            if (firstResult.terminal) {
                sseManager.unregister(taskId, emitter);
                return ResponseEntity.ok().headers(headers).body(emitter);
            }

            startRedisPolling(emitter, taskId, firstResult.lastUpdateMillis);

            return ResponseEntity.ok().headers(headers).body(emitter);
        }

        logger.warn(Messages.get("log.consumer.rps.user_task_controller.7", taskId, status));
        SseEmitter fallback = new SseEmitter(0L);
        trySendError(fallback, taskId, Messages.get("error.application_core.rps.queue.batch_task_slot_service.2"));
        return ResponseEntity.ok().headers(headers).body(fallback);
    }

    private void tryFlushOpening(SseEmitter emitter) {
        try {
            emitter.send(SseEmitter.event().comment("opening"));
        } catch (Exception e) {
            logger.warn(Messages.get("log.consumer.rps.user_task_controller.8"), e);
        }
    }

    private static final class FirstPacketResult {
        final boolean terminal;
        final long lastUpdateMillis;

        FirstPacketResult(boolean terminal, long lastUpdateMillis) {
            this.terminal = terminal;
            this.lastUpdateMillis = lastUpdateMillis;
        }
    }

    private RightHandExtractTask findOwnTaskForDetail(Long taskId, Long userId) {
        LambdaQueryWrapper<RightHandExtractTask> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandExtractTask::getId, taskId);
        wrapper.eq(RightHandExtractTask::getUserId, userId);
        wrapper.eq(RightHandExtractTask::getDelFlag, "0");
        wrapper.select(
                RightHandExtractTask::getId,
                RightHandExtractTask::getProjectId,
                RightHandExtractTask::getEpisodeId,
                RightHandExtractTask::getTaskType,
                RightHandExtractTask::getStatus,
                RightHandExtractTask::getInputSnapshot,
                RightHandExtractTask::getResultData,
                RightHandExtractTask::getErrorMessage,
                RightHandExtractTask::getErrorDetailJson,
                RightHandExtractTask::getBillingStatus,
                RightHandExtractTask::getFrozenAmount,
                RightHandExtractTask::getTotalCount,
                RightHandExtractTask::getModelCode,
                RightHandExtractTask::getCreateTime,
                RightHandExtractTask::getUpdateTime);
        wrapper.last("LIMIT 1");
        return extractTaskService.list(wrapper).stream().findFirst().orElse(null);
    }

    private RightHandExtractTask findOwnTaskForStream(Long taskId, Long userId) {
        LambdaQueryWrapper<RightHandExtractTask> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandExtractTask::getId, taskId);
        if (userId != null) {
            wrapper.eq(RightHandExtractTask::getUserId, userId);
        }
        wrapper.eq(RightHandExtractTask::getDelFlag, "0");
        wrapper.select(
                RightHandExtractTask::getId,
                RightHandExtractTask::getStatus,
                RightHandExtractTask::getResultData,
                RightHandExtractTask::getErrorMessage,
                RightHandExtractTask::getErrorDetailJson,
                RightHandExtractTask::getBillingStatus,
                RightHandExtractTask::getFrozenAmount,
                RightHandExtractTask::getProjectId,
                RightHandExtractTask::getEpisodeId,
                RightHandExtractTask::getTaskType,
                RightHandExtractTask::getModelCode);
        wrapper.last("LIMIT 1");
        return extractTaskService.list(wrapper).stream().findFirst().orElse(null);
    }

    private void trySendComplete(SseEmitter emitter, Long taskId, String resultData) {
        trySendComplete(emitter, taskId, resultData, (List<Long>) null, null);
    }

    private void trySendComplete(
            SseEmitter emitter, Long taskId, String resultData, Long chainChildTaskId, String chainChildTaskType) {
        trySendComplete(emitter, taskId, resultData, singletonTaskId(chainChildTaskId), chainChildTaskType);
    }

    private void trySendComplete(
            SseEmitter emitter,
            Long taskId,
            String resultData,
            List<Long> chainChildTaskIds,
            String chainChildTaskType) {
        try {
            Object data = StrUtil.isNotBlank(resultData) ? objectMapper.readValue(resultData, Object.class) : null;
            Object payload =
                    normalizePayload(withChain(withTaskId(data, taskId), chainChildTaskIds, chainChildTaskType));
            emitter.send(SseEmitter.event().name("complete").data(payload, MediaType.APPLICATION_JSON));
            emitter.complete();
        } catch (Exception e) {
            if (isClientAbort(e)) {
                logger.info(Messages.get("log.consumer.rps.user_task_controller.9"));
                quietlyComplete(emitter, e);
                return;
            }
            if (isAlreadyCompleted(e)) {
                logger.info(Messages.get("log.consumer.rps.user_task_controller.10"));
                quietlyComplete(emitter, e);
                return;
            }
            logger.warn(Messages.get("log.consumer.rps.user_task_controller.11"), e);
            trySendError(emitter, taskId, Messages.get("error.consumer.rps.user_task_controller.1"));
        }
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

    private void trySendPartialFailed(SseEmitter emitter, Long taskId, String resultData) {
        trySendPartialFailed(emitter, taskId, resultData, (List<Long>) null, null);
    }

    private void trySendPartialFailed(
            SseEmitter emitter, Long taskId, String resultData, Long chainChildTaskId, String chainChildTaskType) {
        trySendPartialFailed(emitter, taskId, resultData, singletonTaskId(chainChildTaskId), chainChildTaskType);
    }

    private void trySendPartialFailed(
            SseEmitter emitter,
            Long taskId,
            String resultData,
            List<Long> chainChildTaskIds,
            String chainChildTaskType) {
        try {
            Object data = StrUtil.isNotBlank(resultData) ? objectMapper.readValue(resultData, Object.class) : null;
            Object payload =
                    normalizePayload(withChain(withTaskId(data, taskId), chainChildTaskIds, chainChildTaskType));
            emitter.send(SseEmitter.event().name("partial_failed").data(payload, MediaType.APPLICATION_JSON));
            emitter.complete();
        } catch (Exception e) {
            if (isClientAbort(e)) {
                logger.info(Messages.get("log.consumer.rps.user_task_controller.12"));
                quietlyComplete(emitter, e);
                return;
            }
            if (isAlreadyCompleted(e)) {
                logger.info(Messages.get("log.consumer.rps.user_task_controller.13"));
                quietlyComplete(emitter, e);
                return;
            }
            logger.warn(Messages.get("log.consumer.rps.user_task_controller.14"), e);
            quietlyComplete(emitter, e);
        }
    }

    private void trySendError(SseEmitter emitter, Long taskId, String errorMessage) {
        try {
            emitter.send(SseEmitter.event()
                    .name("error")
                    .data(Map.of("taskId", taskId, "errorMessage", errorMessage), MediaType.APPLICATION_JSON));
            emitter.complete();
        } catch (Exception e) {
            emitter.completeWithError(e);
        }
    }

    private void trySendErrorPayload(SseEmitter emitter, Long taskId, Map<String, Object> errorPayload) {
        try {
            Map<String, Object> payload = new LinkedHashMap<>(errorPayload);
            payload.putIfAbsent("taskId", taskId);
            emitter.send(SseEmitter.event().name("error").data(payload, MediaType.APPLICATION_JSON));
            emitter.complete();
        } catch (Exception e) {
            emitter.completeWithError(e);
        }
    }

    private void trySendStructuredError(SseEmitter emitter, RightHandExtractTask task) {
        try {
            emitter.send(SseEmitter.event()
                    .name("error")
                    .data(sseManager.buildErrorEventFromTask(task), MediaType.APPLICATION_JSON));
            emitter.complete();
        } catch (Exception e) {
            emitter.completeWithError(e);
        }
    }

    private void trySendCancelled(SseEmitter emitter, Long taskId, String message) {
        try {
            emitter.send(SseEmitter.event()
                    .name("cancelled")
                    .data(Map.of("taskId", taskId, "message", message), MediaType.APPLICATION_JSON));
            emitter.complete();
        } catch (Exception e) {
            emitter.completeWithError(e);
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

    private Object normalizePayload(Object payload) {
        return Objects.isNull(mediaPayloadUrlNormalizer) ? payload : mediaPayloadUrlNormalizer.normalize(payload);
    }

    private String normalizeResultDataJson(String resultData) {
        if (StrUtil.isBlank(resultData)) {
            return resultData;
        }
        try {
            Object data = objectMapper.readValue(resultData, Object.class);
            return objectMapper.writeValueAsString(normalizePayload(data));
        } catch (Exception e) {
            logger.warn(Messages.get("log.consumer.rps.user_task_controller.15"), e);
            return resultData;
        }
    }

    private FirstPacketResult sendFirstPacket(SseEmitter emitter, Long taskId) {
        long seedUpdateMillis = 0L;
        try {
            String key = AssetExtractSseManager.buildProgressKey(taskId);
            Map<String, Object> snapshot = redisCache.getCacheObject(key);
            if (snapshot != null) {
                Long um = resolveUpdateMillis(snapshot);
                if (um != null) {
                    seedUpdateMillis = um;
                }

                String snapshotStatus = String.valueOf(snapshot.getOrDefault("status", ""));

                boolean snapshotTerminal = "SUCCEEDED".equals(snapshotStatus)
                        || "FAILED".equals(snapshotStatus)
                        || "CANCELLED".equals(snapshotStatus)
                        || "PARTIAL_FAILED".equals(snapshotStatus);
                RightHandExtractTask dbTask = null;
                if (snapshotTerminal) {
                    dbTask = findOwnTaskForStream(taskId, null);
                    String dbStatus = dbTask == null ? null : dbTask.getStatus();
                    boolean dbActive =
                            "PENDING".equals(dbStatus) || "QUEUED".equals(dbStatus) || "PROCESSING".equals(dbStatus);
                    if (dbActive) {
                        logger.info(Messages.get(
                                "log.consumer.rps.user_task_controller.16", taskId, snapshotStatus, dbStatus));
                        emitter.send(SseEmitter.event()
                                .name("progress")
                                .data(
                                        Map.of(
                                                "taskId",
                                                taskId,
                                                "stage",
                                                "connected",
                                                "progress",
                                                0,
                                                "message",
                                                "连接成功，等待任务进度"),
                                        MediaType.APPLICATION_JSON));
                        return new FirstPacketResult(false, seedUpdateMillis);
                    }
                }

                if ("SUCCEEDED".equals(snapshotStatus)) {
                    List<Long> chainChildTaskIds = resolveChainChildTaskIds(snapshot);
                    String chainChildTaskType = (String) snapshot.get("chainChildTaskType");
                    RightHandExtractTask task = dbTask;
                    if (task != null && StrUtil.isNotBlank(task.getResultData())) {
                        trySendComplete(emitter, taskId, task.getResultData(), chainChildTaskIds, chainChildTaskType);
                    } else {
                        Object payload = normalizePayload(withChain(
                                withTaskId(Map.of("message", "任务完成"), taskId), chainChildTaskIds, chainChildTaskType));
                        emitter.send(SseEmitter.event().name("complete").data(payload, MediaType.APPLICATION_JSON));
                        emitter.complete();
                    }
                    return new FirstPacketResult(true, seedUpdateMillis);
                }
                if ("FAILED".equals(snapshotStatus)) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> errorPayload = (Map<String, Object>) snapshot.get("errorPayload");
                    if (errorPayload != null) {
                        trySendErrorPayload(emitter, taskId, errorPayload);
                    } else {
                        String msg = String.valueOf(snapshot.getOrDefault("message", "任务失败"));
                        trySendError(emitter, taskId, msg);
                    }
                    return new FirstPacketResult(true, seedUpdateMillis);
                }
                if ("CANCELLED".equals(snapshotStatus)) {
                    String msg = String.valueOf(snapshot.getOrDefault("message", "用户取消"));
                    trySendCancelled(emitter, taskId, msg);
                    return new FirstPacketResult(true, seedUpdateMillis);
                }
                if ("PARTIAL_FAILED".equals(snapshotStatus)) {
                    List<Long> chainChildTaskIds = resolveChainChildTaskIds(snapshot);
                    String chainChildTaskType = (String) snapshot.get("chainChildTaskType");
                    trySendPartialFailed(
                            emitter,
                            taskId,
                            dbTask != null ? dbTask.getResultData() : null,
                            chainChildTaskIds,
                            chainChildTaskType);
                    return new FirstPacketResult(true, seedUpdateMillis);
                }

                snapshot.remove("@type");
                snapshot.putIfAbsent("taskId", taskId);
                String firstEventName = "QUEUED".equals(snapshotStatus) ? "queued" : "progress";
                emitter.send(SseEmitter.event()
                        .name(firstEventName)
                        .data(normalizePayload(snapshot), MediaType.APPLICATION_JSON));
            } else {
                emitter.send(SseEmitter.event()
                        .name("progress")
                        .data(
                                Map.of("taskId", taskId, "stage", "connected", "progress", 0, "message", "连接成功，等待任务进度"),
                                MediaType.APPLICATION_JSON));
            }
        } catch (Exception e) {
            logger.warn(Messages.get("log.consumer.rps.user_task_controller.17", taskId), e);
        }
        return new FirstPacketResult(false, seedUpdateMillis);
    }

    private void startRedisPolling(SseEmitter emitter, Long taskId, long seedUpdateMillis) {
        final long[] lastUpdateMillis = {seedUpdateMillis};
        final String[] lastSignature = {""};
        final long[] lastWriteMillis = {System.currentTimeMillis()};
        final ScheduledFuture<?>[] futureHolder = new ScheduledFuture<?>[1];

        ScheduledFuture<?> future = POLL_SCHEDULER.scheduleWithFixedDelay(
                () -> {
                    try {
                        String key = AssetExtractSseManager.buildProgressKey(taskId);
                        Map<String, Object> snapshot = redisCache.getCacheObject(key);
                        if (snapshot == null) {
                            maybeSendHeartbeat(emitter, taskId, lastWriteMillis);
                            return;
                        }

                        Long updateMillis = resolveUpdateMillis(snapshot);
                        if (updateMillis != null) {
                            if (updateMillis <= lastUpdateMillis[0]) {
                                maybeSendHeartbeat(emitter, taskId, lastWriteMillis);
                                return;
                            }
                            lastUpdateMillis[0] = updateMillis;
                        } else {
                            String signature = buildSnapshotSignature(snapshot);
                            if (signature.equals(lastSignature[0])) {
                                maybeSendHeartbeat(emitter, taskId, lastWriteMillis);
                                return;
                            }
                            lastSignature[0] = signature;
                        }

                        String snapshotStatus = String.valueOf(snapshot.getOrDefault("status", ""));

                        if ("SUCCEEDED".equals(snapshotStatus)) {
                            List<Long> chainChildTaskIds = resolveChainChildTaskIds(snapshot);
                            String chainChildTaskType = (String) snapshot.get("chainChildTaskType");
                            RightHandExtractTask task = findOwnTaskForStream(taskId, null);
                            if (task != null && StrUtil.isNotBlank(task.getResultData())) {
                                trySendComplete(
                                        emitter, taskId, task.getResultData(), chainChildTaskIds, chainChildTaskType);
                            } else {
                                Object payload = normalizePayload(withChain(
                                        withTaskId(Map.of("message", "任务完成"), taskId),
                                        chainChildTaskIds,
                                        chainChildTaskType));
                                emitter.send(
                                        SseEmitter.event().name("complete").data(payload, MediaType.APPLICATION_JSON));
                                emitter.complete();
                            }
                            cancelPolling(futureHolder[0]);
                            return;
                        }
                        if ("FAILED".equals(snapshotStatus)) {
                            @SuppressWarnings("unchecked")
                            Map<String, Object> errorPayload = (Map<String, Object>) snapshot.get("errorPayload");
                            if (errorPayload != null) {
                                trySendErrorPayload(emitter, taskId, errorPayload);
                            } else {
                                String msg = String.valueOf(snapshot.getOrDefault("message", "任务失败"));
                                trySendError(emitter, taskId, msg);
                            }
                            cancelPolling(futureHolder[0]);
                            return;
                        }
                        if ("CANCELLED".equals(snapshotStatus)) {
                            String msg = String.valueOf(snapshot.getOrDefault("message", "用户取消"));
                            trySendCancelled(emitter, taskId, msg);
                            cancelPolling(futureHolder[0]);
                            return;
                        }
                        if ("PARTIAL_FAILED".equals(snapshotStatus)) {
                            List<Long> chainChildTaskIds = resolveChainChildTaskIds(snapshot);
                            String chainChildTaskType = (String) snapshot.get("chainChildTaskType");
                            RightHandExtractTask task = findOwnTaskForStream(taskId, null);
                            trySendPartialFailed(
                                    emitter,
                                    taskId,
                                    task != null ? task.getResultData() : null,
                                    chainChildTaskIds,
                                    chainChildTaskType);
                            cancelPolling(futureHolder[0]);
                            return;
                        }

                        if (updateMillis != null && updateMillis <= sseManager.getLastLocalPushMillis(taskId)) {
                            lastWriteMillis[0] = System.currentTimeMillis();
                            return;
                        }
                        snapshot.remove("@type");
                        snapshot.putIfAbsent("taskId", taskId);
                        String pollEventName = "QUEUED".equals(snapshotStatus) ? "queued" : "progress";
                        emitter.send(SseEmitter.event()
                                .name(pollEventName)
                                .data(normalizePayload(snapshot), MediaType.APPLICATION_JSON));
                        lastWriteMillis[0] = System.currentTimeMillis();
                    } catch (SseHeartbeatClosedException hbe) {
                        logger.info(Messages.get("log.consumer.rps.user_task_controller.18", taskId));
                        cancelPolling(futureHolder[0]);
                        sseManager.unregister(taskId, emitter);
                    } catch (Exception e) {
                        logger.warn(Messages.get("log.consumer.rps.user_task_controller.19", taskId), e);
                        cancelPolling(futureHolder[0]);
                        sseManager.unregister(taskId, emitter);
                    }
                },
                REDIS_POLL_INTERVAL_MS,
                REDIS_POLL_INTERVAL_MS,
                TimeUnit.MILLISECONDS);

        futureHolder[0] = future;

        Runnable cleanup = () -> {
            cancelPolling(future);
            sseManager.unregister(taskId, emitter);
        };
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(e -> cleanup.run());
    }

    private void maybeSendHeartbeat(SseEmitter emitter, Long taskId, long[] lastWriteMillis) {
        long now = System.currentTimeMillis();
        if (now - lastWriteMillis[0] < SSE_HEARTBEAT_INTERVAL_SECONDS * 1000L) {
            return;
        }
        try {
            emitter.send(SseEmitter.event().comment("heartbeat"));
            lastWriteMillis[0] = now;
        } catch (Exception e) {
            throw new SseHeartbeatClosedException(e);
        }
    }

    private void cancelPolling(ScheduledFuture<?> future) {
        if (future != null && !future.isCancelled()) {
            future.cancel(false);
        }
    }

    private Long resolveUpdateMillis(Map<String, Object> snapshot) {
        Object val = snapshot.get("updateMillis");
        if (val instanceof Number) {
            return ((Number) val).longValue();
        }
        if (val != null) {
            try {
                return Long.parseLong(String.valueOf(val));
            } catch (NumberFormatException ignored) {
            }
        }
        return null;
    }

    private List<Long> resolveChainChildTaskIds(Map<String, Object> snapshot) {
        List<Long> result = new ArrayList<>();
        if (snapshot == null) {
            return result;
        }
        Object listVal = snapshot.get("chainChildTaskIds");
        if (listVal instanceof List<?> values) {
            for (Object item : values) {
                addChainChildTaskId(result, item);
            }
        }
        addChainChildTaskId(result, snapshot.get("chainChildTaskId"));
        return result;
    }

    private static List<Long> singletonTaskId(Long taskId) {
        List<Long> result = new ArrayList<>();
        if (Objects.nonNull(taskId) && taskId > 0L) {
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
            addChainChildTaskId(result, taskId);
        }
        return result;
    }

    private static Long firstTaskId(List<Long> taskIds) {
        return taskIds == null || taskIds.isEmpty() ? null : taskIds.get(0);
    }

    private static void addChainChildTaskId(List<Long> target, Object value) {
        if (Objects.isNull(value)) {
            return;
        }
        Long taskId = null;
        if (value instanceof Number n) {
            taskId = n.longValue();
        } else if (StrUtil.isNotBlank(String.valueOf(value))) {
            try {
                taskId = Long.parseLong(String.valueOf(value));
            } catch (Exception ignored) {
                return;
            }
        }
        if (Objects.nonNull(taskId) && taskId > 0L && !target.contains(taskId)) {
            target.add(taskId);
        }
    }

    private String buildSnapshotSignature(Map<String, Object> snapshot) {
        return String.valueOf(snapshot.getOrDefault("status", ""))
                + "|" + snapshot.getOrDefault("stage", "")
                + "|" + snapshot.getOrDefault("progress", "")
                + "|" + snapshot.getOrDefault("message", "")
                + "|" + snapshot.getOrDefault("updateTime", "");
    }

    private boolean isClientAbort(Throwable e) {
        Throwable cur = e;
        int depth = 0;
        while (cur != null && depth < 10) {
            String cn = cur.getClass().getName();
            if (cn.contains("ClientAbortException") || cn.contains("AsyncRequestNotUsableException")) {
                return true;
            }
            String msg = cur.getMessage();
            if (StrUtil.isNotBlank(msg)) {
                String lower = msg.toLowerCase();
                if (lower.contains("broken pipe")
                        || msg.contains("断开的管道")
                        || lower.contains("connection reset")
                        || lower.contains("connection reset by peer")) {
                    return true;
                }
            }
            cur = cur.getCause();
            depth++;
        }
        return false;
    }

    private boolean isAlreadyCompleted(Throwable e) {
        Throwable cur = e;
        int depth = 0;
        while (cur != null && depth < 10) {
            if (cur instanceof IllegalStateException) {
                String msg = cur.getMessage();
                if (StrUtil.isNotBlank(msg) && msg.toLowerCase().contains("already completed")) {
                    return true;
                }
            }
            cur = cur.getCause();
            depth++;
        }
        return false;
    }

    private void quietlyComplete(SseEmitter emitter, Throwable e) {
        try {
            emitter.completeWithError(e);
        } catch (Exception ignore) {
        }
    }

    private static final class SseHeartbeatClosedException extends RuntimeException {
        SseHeartbeatClosedException(Throwable cause) {
            super(cause);
        }
    }
}
