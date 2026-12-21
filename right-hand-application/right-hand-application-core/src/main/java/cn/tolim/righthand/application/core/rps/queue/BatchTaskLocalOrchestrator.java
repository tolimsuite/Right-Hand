package cn.tolim.righthand.application.core.rps.queue;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.common.error.ErrorNormalizer;
import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.common.error.TaskErrorResult;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskService;
import cn.tolim.righthand.application.core.rps.service.IExtractBillingService;
import cn.tolim.righthand.application.core.rps.sse.AssetExtractSseManager;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class BatchTaskLocalOrchestrator {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final String TASK_STATUS_PROCESSING = "PROCESSING";
    private static final String TASK_STATUS_FINALIZING = "FINALIZING";
    private static final String TASK_STATUS_SUCCEEDED = "SUCCEEDED";
    private static final String TASK_STATUS_FAILED = "FAILED";
    private static final String TASK_STATUS_PARTIAL_FAILED = "PARTIAL_FAILED";
    private static final String TASK_STATUS_CANCELLED = "CANCELLED";
    private static final String TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH = "storyboard_image_prompt_batch";
    private static final String TASK_TYPE_STORYBOARD_VIDEO_PROMPT_BATCH = "storyboard_video_prompt_batch";
    private static final String CHILD_TASK_TYPE_IMAGE = "storyboard_image_generate";
    private static final String CHILD_TASK_TYPE_VIDEO = "storyboard_video_generate";

    public enum BatchResultState {
        SUCCEEDED,
        PARTIAL_FAILED,
        FAILED
    }

    @Resource
    private IRightHandExtractTaskService extractTaskService;

    @Resource
    private TaskQueueService taskQueueService;

    @Resource
    private TaskCancelFlagManager taskCancelFlagManager;

    @Resource
    private BatchTaskSlotService batchTaskSlotService;

    @Resource
    private IExtractBillingService extractBillingService;

    @Resource
    private AssetExtractSseManager sseManager;

    @Resource
    private ApplicationEventPublisher eventPublisher;

    public static final class Spec {
        public final String stepKey;
        public final String initMessage;
        public final String cancelSkippedMessage;
        public final String partialMessage;
        public final String taskType;
        public final boolean partialOnFailed;
        public final boolean failWhenNoSuccess;

        public Spec(
                String stepKey,
                String initMessage,
                String cancelSkippedMessage,
                String partialMessage,
                String taskType) {
            this(stepKey, initMessage, cancelSkippedMessage, partialMessage, taskType, true, false);
        }

        public Spec(
                String stepKey,
                String initMessage,
                String cancelSkippedMessage,
                String partialMessage,
                String taskType,
                boolean partialOnFailed) {
            this(stepKey, initMessage, cancelSkippedMessage, partialMessage, taskType, partialOnFailed, false);
        }

        public Spec(
                String stepKey,
                String initMessage,
                String cancelSkippedMessage,
                String partialMessage,
                String taskType,
                boolean partialOnFailed,
                boolean failWhenNoSuccess) {
            this.stepKey = stepKey;
            this.initMessage = initMessage;
            this.cancelSkippedMessage = cancelSkippedMessage;
            this.partialMessage = partialMessage;
            this.taskType = taskType;
            this.partialOnFailed = partialOnFailed;
            this.failWhenNoSuccess = failWhenNoSuccess;
        }
    }

    public void run(Long taskId, Long userId, Spec spec, Supplier<String> body, Runnable onFailureReleaseLocks) {
        String dispatchToken = taskQueueService.currentLocalDispatchToken(taskId);
        if (StrUtil.isBlank(dispatchToken) || !claimExecution(taskId, dispatchToken)) {
            log.info(Messages.get(
                    "log.application_core.rps.queue.batch_task_local_orchestrator.1", taskId, spec.taskType));
            releaseLogicalSlotIfTerminal(taskId);
            return;
        }
        taskQueueService.markProcessing(taskId);
        sseManager.sendStepProgress(taskId, spec.stepKey, 5, "init", spec.initMessage, 0, 1);
        try {
            String resultJson = body.get();
            if (!claimFinalization(taskId, dispatchToken)) {
                log.info(Messages.get(
                        "log.application_core.rps.queue.batch_task_local_orchestrator.2", taskId, spec.taskType));
                return;
            }

            if (taskCancelFlagManager.isCancelled(taskId)) {
                taskCancelFlagManager.clearCancelled(taskId, dispatchToken);
                if (hasBatchSkippedItems(resultJson)) {
                    if (!updateResult(taskId, dispatchToken, TASK_STATUS_CANCELLED, resultJson, "用户取消")) {
                        log.info(
                                Messages.get("log.application_core.rps.queue.batch_task_local_orchestrator.3", taskId));
                        return;
                    }
                    sseManager.sendCancelled(taskId, spec.cancelSkippedMessage);
                    log.info(Messages.get(
                            "log.application_core.rps.queue.batch_task_local_orchestrator.4", taskId, spec.taskType));
                    return;
                }
                log.info(Messages.get(
                        "log.application_core.rps.queue.batch_task_local_orchestrator.5", taskId, spec.taskType));
            }

            BatchResultState resultState = resolveResultState(resultJson);
            if (spec.failWhenNoSuccess && BatchResultState.FAILED.equals(resultState)) {
                String rawMessage = resolveFailureMessage(resultJson, "图片生成失败");
                TaskErrorResult error = resolveFailureError(resultJson, rawMessage);
                if (!updateResult(
                        taskId,
                        dispatchToken,
                        TASK_STATUS_FAILED,
                        resultJson,
                        rawMessage,
                        TaskErrorSnapshot.write(error))) {
                    log.info(Messages.get("log.application_core.rps.queue.batch_task_local_orchestrator.6", taskId));
                    return;
                }
                sseManager.sendError(taskId, error);
                log.error(Messages.get(
                        "log.application_core.rps.queue.batch_task_local_orchestrator.7", taskId, spec.taskType));
                return;
            }

            if (spec.partialOnFailed && !BatchResultState.SUCCEEDED.equals(resultState)) {
                BatchPromptTerminalEvent event = publishTerminal(taskId, spec.taskType, TASK_STATUS_PARTIAL_FAILED);
                resultJson = appendChainSuccess(resultJson, event);
                resultJson = appendChainFailure(resultJson, event);
                if (!updateResult(taskId, dispatchToken, TASK_STATUS_PARTIAL_FAILED, resultJson, null)) {
                    log.info(Messages.get("log.application_core.rps.queue.batch_task_local_orchestrator.8", taskId));
                    return;
                }
                sendPartialFailedSafely(
                        taskId,
                        resultJson,
                        chainTerminalMessage(event, spec.partialMessage),
                        event.getChainChildTaskIds(),
                        event.getChainChildTaskType());
                log.info(Messages.get(
                        "log.application_core.rps.queue.batch_task_local_orchestrator.9", taskId, spec.taskType));
                return;
            }

            BatchPromptTerminalEvent event = publishTerminal(taskId, spec.taskType, TASK_STATUS_SUCCEEDED);
            if (event.isChainFailed()) {
                resultJson = appendChainFailure(resultJson, event);
                if (!updateResult(taskId, dispatchToken, TASK_STATUS_PARTIAL_FAILED, resultJson, null)) {
                    log.info(Messages.get("log.application_core.rps.queue.batch_task_local_orchestrator.10", taskId));
                    return;
                }
                sendPartialFailedSafely(
                        taskId,
                        resultJson,
                        chainTerminalMessage(
                                event,
                                Messages.get(
                                        "error.application_core.rps.service.impl.form_edit_chat_image_service_impl.12")),
                        event.getChainChildTaskIds(),
                        event.getChainChildTaskType());
                log.warn(Messages.get(
                        "log.application_core.rps.queue.batch_task_local_orchestrator.11",
                        taskId,
                        spec.taskType,
                        event.getChainMessage()));
                return;
            }
            resultJson = appendChainSuccess(resultJson, event);
            if (!updateResult(taskId, dispatchToken, TASK_STATUS_SUCCEEDED, resultJson, null)) {
                log.info(Messages.get("log.application_core.rps.queue.batch_task_local_orchestrator.12", taskId));
                return;
            }
            sendCompleteSafely(taskId, resultJson, event.getChainChildTaskIds(), event.getChainChildTaskType());
            log.info(Messages.get(
                    "log.application_core.rps.queue.batch_task_local_orchestrator.13", taskId, spec.taskType));
        } catch (BatchTaskExecutionRejectedException rejected) {
            if (updateResult(taskId, dispatchToken, TASK_STATUS_CANCELLED, null, "用户取消")) {
                try {
                    boolean billingClosed =
                            extractBillingService.settleOrRefundAfterExecutionFailure(taskId, userId, dispatchToken);
                    if (!billingClosed) {
                        log.warn(Messages.get(
                                "log.application_core.rps.queue.batch_task_local_orchestrator.14",
                                taskId,
                                spec.taskType));
                    }
                } catch (Exception billingEx) {
                    log.error(
                            Messages.get(
                                    "log.application_core.rps.queue.batch_task_local_orchestrator.15",
                                    taskId,
                                    spec.taskType),
                            billingEx);
                }
                RightHandExtractTask cancelled = extractTaskService.selectRightHandExtractTaskById(taskId);
                batchTaskSlotService.releaseForTask(cancelled);
                if (onFailureReleaseLocks != null) {
                    try {
                        onFailureReleaseLocks.run();
                    } catch (Exception ignore) {
                    }
                }
                sseManager.sendCancelled(
                        taskId,
                        Messages.get(
                                "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
            }
            log.info(Messages.get(
                    "log.application_core.rps.queue.batch_task_local_orchestrator.16", taskId, spec.taskType));
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.rps.queue.batch_task_local_orchestrator.17",
                            taskId,
                            spec.taskType,
                            userId),
                    e);
            cn.tolim.righthand.application.core.common.error.TaskErrorResult error =
                    cn.tolim.righthand.application.core.common.error.ErrorNormalizer.normalize(e);
            if (!updateFailed(taskId, dispatchToken, error)) {
                log.info(Messages.get("log.application_core.rps.queue.batch_task_local_orchestrator.18", taskId));
                return;
            }
            if (onFailureReleaseLocks != null) {
                try {
                    onFailureReleaseLocks.run();
                } catch (Exception ignore) {
                }
            }
            sseManager.sendError(taskId, error);
        } finally {
            try {
                taskQueueService.releaseSlots(taskId, dispatchToken);
            } catch (Exception ex) {
                log.warn(Messages.get("log.application_core.rps.queue.batch_task_local_orchestrator.19", taskId), ex);
            }
            releaseLogicalSlotIfTerminal(taskId);
        }
    }

    private void releaseLogicalSlotIfTerminal(Long taskId) {
        try {
            RightHandExtractTask current = extractTaskService.selectRightHandExtractTaskById(taskId);
            batchTaskSlotService.releaseForTask(current);
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.rps.queue.batch_task_local_orchestrator.20", taskId, ex.getMessage()));
        }
    }

    private BatchPromptTerminalEvent publishTerminal(Long taskId, String taskType, String status) {
        BatchPromptTerminalEvent event = new BatchPromptTerminalEvent(this, taskId, taskType, status);
        boolean publishFailed = false;
        try {
            eventPublisher.publishEvent(event);
        } catch (Exception e) {
            publishFailed = true;
            log.warn(
                    Messages.get("log.application_core.rps.queue.batch_task_local_orchestrator.21", taskId, taskType),
                    e);
        }
        if (publishFailed && !event.isChainRequested() && hasChainNext(taskId)) {
            event.setChainRequested(true);
            event.setChainFailed(true);
            event.setChainMessage(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.12"));
            event.setChainChildTaskType(chainChildType(taskType));
        }
        return event;
    }

    private boolean hasChainNext(Long taskId) {
        if (Objects.isNull(taskId)) {
            return false;
        }
        try {
            RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
            if (Objects.isNull(task) || StrUtil.isBlank(task.getInputSnapshot())) {
                return false;
            }
            JsonNode chainNode = OBJECT_MAPPER.readTree(task.getInputSnapshot()).path("chainNext");
            return !chainNode.isMissingNode() && !chainNode.isNull() && !chainNode.isEmpty();
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.rps.queue.batch_task_local_orchestrator.22", taskId, ex.getMessage()));
            return false;
        }
    }

    private String chainChildType(String taskType) {
        if (TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH.equals(taskType)) {
            return CHILD_TASK_TYPE_IMAGE;
        }
        if (TASK_TYPE_STORYBOARD_VIDEO_PROMPT_BATCH.equals(taskType)) {
            return CHILD_TASK_TYPE_VIDEO;
        }
        return null;
    }

    private boolean claimExecution(Long taskId, String dispatchToken) {
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.eq(RightHandExtractTask::getStatus, "PENDING");
        update.eq(RightHandExtractTask::getBillingTraceId, dispatchToken);
        update.set(RightHandExtractTask::getStatus, TASK_STATUS_PROCESSING);
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        if (extractTaskService.getBaseMapper().update(null, update) > 0) {
            return true;
        }

        RightHandExtractTask current = extractTaskService
                .list(Wrappers.<RightHandExtractTask>lambdaQuery()
                        .select(
                                RightHandExtractTask::getId,
                                RightHandExtractTask::getStatus,
                                RightHandExtractTask::getBillingTraceId)
                        .eq(RightHandExtractTask::getId, taskId)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        return Objects.nonNull(current)
                && Objects.equals(TASK_STATUS_PROCESSING, current.getStatus())
                && Objects.equals(dispatchToken, current.getBillingTraceId());
    }

    private boolean claimFinalization(Long taskId, String dispatchToken) {
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.eq(RightHandExtractTask::getBillingTraceId, dispatchToken);
        update.eq(RightHandExtractTask::getStatus, TASK_STATUS_PROCESSING);
        update.set(RightHandExtractTask::getStatus, TASK_STATUS_FINALIZING);
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        return extractTaskService.getBaseMapper().update(null, update) > 0;
    }

    private boolean updateResult(
            Long taskId, String dispatchToken, String status, String resultJson, String errorMessage) {
        return updateResult(
                taskId, dispatchToken, status, resultJson, errorMessage, TaskErrorSnapshot.fromMessage(errorMessage));
    }

    private boolean updateResult(
            Long taskId,
            String dispatchToken,
            String status,
            String resultJson,
            String errorMessage,
            String errorDetailJson) {
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.eq(RightHandExtractTask::getBillingTraceId, dispatchToken);
        update.in(RightHandExtractTask::getStatus, TASK_STATUS_PROCESSING, TASK_STATUS_FINALIZING);
        update.set(RightHandExtractTask::getStatus, status);
        if (Objects.nonNull(resultJson)) {
            update.set(RightHandExtractTask::getResultData, resultJson);
        }
        if (Objects.nonNull(errorMessage)) {
            update.set(RightHandExtractTask::getErrorMessage, errorMessage)
                    .set(RightHandExtractTask::getErrorDetailJson, errorDetailJson);
        }
        if (TASK_STATUS_SUCCEEDED.equals(status)) {
            update.set(RightHandExtractTask::getErrorMessage, null).set(RightHandExtractTask::getErrorDetailJson, null);
        }
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        return extractTaskService.getBaseMapper().update(null, update) > 0;
    }

    private boolean updateFailed(
            Long taskId, String dispatchToken, cn.tolim.righthand.application.core.common.error.TaskErrorResult error) {
        String msg = Objects.isNull(error)
                ? "生成失败"
                : StrUtil.blankToDefault(
                        error.getUserMessage(),
                        Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.3"));
        return updateResult(
                taskId,
                dispatchToken,
                TASK_STATUS_FAILED,
                null,
                StrUtil.sub(msg, 0, 80),
                TaskErrorSnapshot.write(error));
    }

    private void sendPartialFailedSafely(
            Long taskId, String resultJson, String message, List<Long> chainChildTaskIds, String chainChildTaskType) {
        try {
            sseManager.sendPartialFailed(
                    taskId,
                    OBJECT_MAPPER.readValue(resultJson, Map.class),
                    message,
                    chainChildTaskIds,
                    chainChildTaskType);
        } catch (Exception ex) {
            sseManager.sendPartialFailed(taskId, resultJson, message, chainChildTaskIds, chainChildTaskType);
        }
    }

    private void sendCompleteSafely(
            Long taskId, String resultJson, List<Long> chainChildTaskIds, String chainChildTaskType) {
        try {
            sseManager.sendComplete(
                    taskId, OBJECT_MAPPER.readValue(resultJson, Map.class), chainChildTaskIds, chainChildTaskType);
        } catch (Exception ex) {
            sseManager.sendComplete(taskId, resultJson, chainChildTaskIds, chainChildTaskType);
        }
    }

    private String appendChainSuccess(String resultJson, BatchPromptTerminalEvent event) {
        if (Objects.isNull(event) || CollectionUtil.isEmpty(event.getChainChildTaskIds())) {
            return resultJson;
        }
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> result = StrUtil.isBlank(resultJson)
                    ? new java.util.LinkedHashMap<>()
                    : OBJECT_MAPPER.readValue(resultJson, Map.class);
            result.remove("chainFailed");
            result.remove("chainMessage");
            result.put("chainChildTaskId", event.getChainChildTaskId());
            result.put("chainChildTaskIds", event.getChainChildTaskIds());
            result.put("chainChildTaskType", event.getChainChildTaskType());
            return OBJECT_MAPPER.writeValueAsString(result);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.batch_task_local_orchestrator.23", e.getMessage()));
            return resultJson;
        }
    }

    private String appendChainFailure(String resultJson, BatchPromptTerminalEvent event) {
        if (Objects.isNull(event) || !event.isChainFailed()) {
            return resultJson;
        }
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> result = StrUtil.isBlank(resultJson)
                    ? new java.util.LinkedHashMap<>()
                    : OBJECT_MAPPER.readValue(resultJson, Map.class);
            result.put("chainFailed", true);
            result.put(
                    "chainMessage",
                    chainTerminalMessage(
                            event,
                            Messages.get(
                                    "error.application_core.rps.service.impl.form_edit_chat_image_service_impl.12")));
            if (StrUtil.isNotBlank(event.getChainChildTaskType())) {
                result.put("chainChildTaskType", event.getChainChildTaskType());
            }
            if (CollectionUtil.isNotEmpty(event.getChainChildTaskIds())) {
                result.put("chainChildTaskId", event.getChainChildTaskId());
                result.put("chainChildTaskIds", event.getChainChildTaskIds());
            }
            return OBJECT_MAPPER.writeValueAsString(result);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.batch_task_local_orchestrator.24", e.getMessage()));
            return resultJson;
        }
    }

    private String chainTerminalMessage(BatchPromptTerminalEvent event, String fallback) {
        if (Objects.nonNull(event) && event.isChainFailed() && StrUtil.isNotBlank(event.getChainMessage())) {
            return event.getChainMessage();
        }
        return fallback;
    }

    public static BatchResultState resolveResultState(String resultJson) {
        if (StrUtil.isBlank(resultJson)) {
            return BatchResultState.SUCCEEDED;
        }
        try {
            Map<?, ?> result = OBJECT_MAPPER.readValue(resultJson, Map.class);
            int t = intVal(result.get("totalCount"));
            int s = intVal(result.get("successCount"));
            int k = intVal(result.get("skipCount"));
            if (t <= 0 || (s + k) >= t) {
                return BatchResultState.SUCCEEDED;
            }
            return (s + k) > 0 ? BatchResultState.PARTIAL_FAILED : BatchResultState.FAILED;
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.batch_task_local_orchestrator.25", e.getMessage()));
            return BatchResultState.SUCCEEDED;
        }
    }

    public static String resolveFailureMessage(String resultJson, String fallback) {
        if (StrUtil.isBlank(resultJson)) {
            return fallback;
        }
        try {
            JsonNode first =
                    OBJECT_MAPPER.readTree(resultJson).path("failedItems").path(0);
            String message = first.path("message").asText(null);
            if (StrUtil.isBlank(message)) {
                message = first.path("errorMessage").asText(null);
            }
            return StrUtil.blankToDefault(message, fallback);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.batch_task_local_orchestrator.26", e.getMessage()));
            return fallback;
        }
    }

    public static TaskErrorResult resolveFailureError(String resultJson, String fallback) {
        String message = resolveFailureMessage(resultJson, fallback);
        try {
            String code = OBJECT_MAPPER
                    .readTree(resultJson)
                    .path("failedItems")
                    .path(0)
                    .path("errorCode")
                    .asText(null);
            if (StrUtil.isNotBlank(code)) {
                TaskErrorCode type = TaskErrorCode.valueOf(code);
                TaskErrorResult error = TaskErrorResult.of(type, message);
                if (!ErrorNormalizer.usesProtectedUserMessage(type)) {
                    error.setUserMessage(message);
                }
                return error;
            }
        } catch (Exception ignored) {
        }
        return ErrorNormalizer.classifyByMessage(message);
    }

    private boolean hasBatchSkippedItems(String resultJson) {
        if (StrUtil.isBlank(resultJson)) {
            return false;
        }
        try {
            Map<?, ?> result = OBJECT_MAPPER.readValue(resultJson, Map.class);
            int t = intVal(result.get("totalCount"));
            int s = intVal(result.get("successCount"));
            int f = intVal(result.get("failCount"));
            return t > 0 && (s + f) < t;
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.batch_task_local_orchestrator.27", e.getMessage()));
            return false;
        }
    }

    private static int intVal(Object v) {
        return (v instanceof Number) ? ((Number) v).intValue() : 0;
    }
}
