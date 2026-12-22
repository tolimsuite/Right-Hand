package cn.tolim.righthand.consumer;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.common.error.TaskErrorResult;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskService;
import cn.tolim.righthand.application.core.rps.dto.ExtractTaskMessage;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskExecutionRejectedException;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskLocalOrchestrator;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskSlotService;
import cn.tolim.righthand.application.core.rps.queue.TaskQueueService;
import cn.tolim.righthand.application.core.rps.service.IAssetExtractService;
import cn.tolim.righthand.application.core.rps.service.IExtractBillingService;
import cn.tolim.righthand.application.core.rps.service.IRpsFormImageBusinessService;
import cn.tolim.righthand.application.core.rps.service.impl.RpsFormImageBusinessServiceImpl;
import cn.tolim.righthand.application.core.rps.sse.AssetExtractSseManager;
import cn.tolim.righthand.application.core.rps.vo.RpsAssetVO;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.apache.rocketmq.spring.core.RocketMQPushConsumerLifecycleListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
@ConditionalOnProperty(prefix = "rocketmq", name = "enabled", havingValue = "true", matchIfMissing = false)
@RocketMQMessageListener(
        topic = "ASSET_EXTRACT_TOPIC",
        selectorExpression = "extract || image_upscale",
        consumerGroup = "asset_extract_consumer_group",
        consumeThreadMax = 20)
public class AssetExtractConsumer implements RocketMQListener<String>, RocketMQPushConsumerLifecycleListener {

    private static final String TASK_STATUS_PENDING = "PENDING";
    private static final String TASK_STATUS_PROCESSING = "PROCESSING";
    private static final String TASK_STATUS_FINALIZING = "FINALIZING";
    private static final String TASK_STATUS_SUCCEEDED = "SUCCEEDED";
    private static final String TASK_STATUS_FAILED = "FAILED";
    private static final String TASK_STATUS_PARTIAL_FAILED = "PARTIAL_FAILED";
    private static final String TASK_STATUS_CANCELLED = "CANCELLED";
    private static final String TASK_TYPE_IMAGE_UPSCALE = "image_upscale";
    private static final String TASK_TYPE_FORM_GENERATE_BATCH = "form_generate_batch";
    private static final String TASK_TYPE_FORM_IMAGE_BATCH = "form_image_batch";
    private static final String TASK_TYPE_FORM_CARD_IMAGE_BATCH = "form_card_image_batch";
    private static final String TASK_TYPE_STORYBOARD_SCRIPT_BATCH = "storyboard_script_batch";

    private static final String TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH = "storyboard_image_prompt_batch";

    private static final String TASK_TYPE_STORYBOARD_VIDEO_PROMPT_BATCH = "storyboard_video_prompt_batch";

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Value("${right-hand.taskq.mq.consume-thread-max:20}")
    private int consumeThreadMax;

    @Value("${right-hand.taskq.mq.consume-thread-min:20}")
    private int consumeThreadMin;

    @Override
    public void prepareStart(DefaultMQPushConsumer consumer) {
        int max = consumeThreadMax > 0 ? consumeThreadMax : 20;
        int min = consumeThreadMin > 0 ? Math.min(consumeThreadMin, max) : max;
        consumer.setConsumeThreadMax(max);
        consumer.setConsumeThreadMin(min);
        log.info(Messages.get("log.consumer.asset_extract_consumer.1", min, max));
    }

    @Autowired
    private IRightHandExtractTaskService extractTaskService;

    @Autowired
    private IAssetExtractService assetExtractService;

    @Autowired
    private TaskQueueService taskQueueService;

    @Autowired
    private BatchTaskSlotService batchTaskSlotService;

    @Autowired
    private cn.tolim.righthand.application.core.rps.service.IStoryboardScriptService storyboardScriptService;

    @Autowired
    private cn.tolim.righthand.application.core.rps.service.IStoryboardImagePromptService storyboardImagePromptService;

    @Autowired
    private cn.tolim.righthand.application.core.rps.service.IStoryboardVideoPromptService storyboardVideoPromptService;

    @Autowired
    private IRpsFormImageBusinessService rpsFormImageBusinessService;

    @Autowired
    private AssetExtractSseManager sseManager;

    @Autowired
    private IExtractBillingService extractBillingService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private RedisCache redisCache;

    @Autowired
    private cn.tolim.righthand.application.core.storyboard.service.impl.StoryboardStepChainService
            storyboardStepChainService;

    @Override
    public void onMessage(String messageBody) {
        log.info(Messages.get("log.consumer.asset_extract_consumer.2", StrUtil.length(messageBody)));

        ExtractTaskMessage message;
        try {
            message = OBJECT_MAPPER.readValue(messageBody, ExtractTaskMessage.class);
            if (Objects.isNull(message) || Objects.isNull(message.getTaskId())) {
                throw new IllegalArgumentException(Messages.get("error.consumer.asset_extract_consumer.1"));
            }
        } catch (Exception e) {
            log.error(Messages.get("log.consumer.asset_extract_consumer.3", StrUtil.length(messageBody)), e);
            throw new RuntimeException(Messages.get("error.consumer.asset_extract_consumer.2"), e);
        }

        Long taskId = message.getTaskId();
        Long userId = message.getUserId();

        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (Objects.isNull(task)) {
            log.warn(Messages.get("log.consumer.asset_extract_consumer.4", taskId));
            throw new RuntimeException(Messages.get("error.consumer.asset_extract_consumer.3"));
        }
        if (Objects.isNull(task.getStatus())) {
            log.warn(Messages.get("log.consumer.asset_extract_consumer.5", taskId));
            throw new RuntimeException(Messages.get("error.consumer.asset_extract_consumer.4"));
        }
        if (!Objects.equals(TASK_STATUS_PENDING, task.getStatus())) {
            log.info(Messages.get("log.consumer.asset_extract_consumer.6", taskId, task.getStatus()));
            releaseLogicalSlotIfTerminal(taskId);
            return;
        }
        String dispatchToken = taskQueueService.resolveMqConsumerDispatchToken(message);
        if (StrUtil.isBlank(dispatchToken)) {
            log.info(Messages.get("log.consumer.asset_extract_consumer.7", taskId));
            return;
        }
        if (!taskQueueService.claimTaskForExecution(taskId, dispatchToken)) {
            log.info(Messages.get("log.consumer.asset_extract_consumer.8", taskId));
            return;
        }
        try {
            String taskType = task.getTaskType();
            if (TASK_TYPE_IMAGE_UPSCALE.equals(taskType)) {
                handleImageUpscale(taskId, userId, dispatchToken);
            } else if (TASK_TYPE_FORM_GENERATE_BATCH.equals(taskType)) {
                handleFormGenerateBatch(taskId, userId, dispatchToken);
            } else if (TASK_TYPE_FORM_IMAGE_BATCH.equals(taskType)) {
                handleFormImageBatch(taskId, userId, dispatchToken);
            } else if (TASK_TYPE_FORM_CARD_IMAGE_BATCH.equals(taskType)) {
                handleFormCardImageBatch(taskId, userId, dispatchToken);
            } else if (TASK_TYPE_STORYBOARD_SCRIPT_BATCH.equals(taskType)) {
                handleStoryboardScriptBatch(taskId, userId, dispatchToken);
            } else if (TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH.equals(taskType)) {
                handleStoryboardImagePromptBatch(taskId, userId, dispatchToken);
            } else if (TASK_TYPE_STORYBOARD_VIDEO_PROMPT_BATCH.equals(taskType)) {
                handleStoryboardVideoPromptBatch(taskId, userId, dispatchToken);
            } else {
                handleExtract(taskId, message, userId, dispatchToken);
            }
        } catch (Throwable outerEx) {
            log.error(Messages.get("log.consumer.asset_extract_consumer.9", taskId, userId), outerEx);
            try {
                failTaskAndCloseBilling(
                        taskId,
                        dispatchToken,
                        Messages.get(
                                "error.consumer.asset_extract_consumer.5",
                                outerEx.getClass().getSimpleName()));
            } catch (Exception cleanupEx) {
                log.error(Messages.get("log.consumer.asset_extract_consumer.10", taskId), cleanupEx);
            }
        } finally {
            try {
                assetExtractService.releaseTaskSlots(taskId, dispatchToken);
            } catch (Exception slotEx) {
                log.warn(Messages.get("log.consumer.asset_extract_consumer.11", taskId), slotEx);
            }
            releaseLogicalSlotIfTerminal(taskId);
        }
    }

    private void releaseLogicalSlotIfTerminal(Long taskId) {
        try {
            RightHandExtractTask current = extractTaskService.selectRightHandExtractTaskById(taskId);
            batchTaskSlotService.releaseForTask(current);
        } catch (Exception ex) {
            log.warn(Messages.get("log.consumer.asset_extract_consumer.12", taskId, ex.getMessage()));
        }
    }

    private void failTaskAndCloseBilling(Long taskId, String dispatchToken, String reason) {
        if (Objects.isNull(taskId) || StrUtil.isBlank(dispatchToken)) {
            log.warn(Messages.get("log.consumer.asset_extract_consumer.13", taskId));
            return;
        }
        RightHandExtractTask task;
        try {
            task = extractTaskService.selectRightHandExtractTaskById(taskId);
        } catch (Exception ex) {
            log.error(Messages.get("log.consumer.asset_extract_consumer.14", taskId), ex);
            return;
        }
        if (Objects.isNull(task)) {
            log.info(Messages.get("log.consumer.asset_extract_consumer.15", taskId));
            return;
        }

        int updated;
        try {
            LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
            update.eq(RightHandExtractTask::getId, taskId);
            update.eq(RightHandExtractTask::getBillingTraceId, dispatchToken);
            update.eq(RightHandExtractTask::getStatus, TASK_STATUS_PROCESSING);
            update.set(RightHandExtractTask::getStatus, TASK_STATUS_FAILED);
            update.set(RightHandExtractTask::getErrorMessage, StrUtil.sub(reason, 0, 255));
            update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            updated = extractTaskService.getBaseMapper().update(null, update);
        } catch (Exception ex) {
            log.error(Messages.get("log.consumer.asset_extract_consumer.16", taskId), ex);
            return;
        }
        if (updated == 0) {
            log.info(Messages.get("log.consumer.asset_extract_consumer.17", taskId));
            return;
        }

        releaseTaskBusinessLocks(task, dispatchToken);

        if (Objects.nonNull(task.getUserId())) {
            try {
                boolean billingClosed = extractBillingService.settleOrRefundAfterExecutionFailure(
                        taskId, task.getUserId(), dispatchToken);
                if (!billingClosed) {
                    log.warn(Messages.get("log.consumer.asset_extract_consumer.18", taskId));
                }
            } catch (Exception ex) {
                log.error(Messages.get("log.consumer.asset_extract_consumer.19", taskId), ex);
            }
        }

        RightHandExtractTask current = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (Objects.isNull(current) || !Objects.equals(dispatchToken, current.getBillingTraceId())) {
            log.info(Messages.get("log.consumer.asset_extract_consumer.20", taskId));
            return;
        }
        try {
            cn.tolim.righthand.application.core.common.error.TaskErrorResult errorResult =
                    cn.tolim.righthand.application.core.common.error.ErrorNormalizer.normalize(
                            new RuntimeException(reason));
            sseManager.sendError(taskId, errorResult);
        } catch (Exception ex) {
            log.warn(Messages.get("log.consumer.asset_extract_consumer.21", taskId), ex);
        }
    }

    private void releaseTaskBusinessLocks(RightHandExtractTask task, String expectedTraceId) {
        try {
            String type = task.getTaskType();
            if (Objects.isNull(type) || "asset_extract".equals(type)) {
                assetExtractService.releaseExtractLockForTask(task.getId(), expectedTraceId);
            } else if (TASK_TYPE_FORM_GENERATE_BATCH.equals(type)
                    || TASK_TYPE_FORM_IMAGE_BATCH.equals(type)
                    || TASK_TYPE_STORYBOARD_SCRIPT_BATCH.equals(type)
                    || TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH.equals(type)
                    || TASK_TYPE_STORYBOARD_VIDEO_PROMPT_BATCH.equals(type)
                    || TASK_TYPE_FORM_CARD_IMAGE_BATCH.equals(type)) {
                assetExtractService.releaseBatchFormLocks(task.getId(), type, expectedTraceId);
            } else if (TASK_TYPE_IMAGE_UPSCALE.equals(type)) {
                Long imageId = resolveImageIdFromInputSnapshot(task.getInputSnapshot());
                if (Objects.nonNull(imageId)) {
                    redisCache.deleteObject(RpsFormImageBusinessServiceImpl.buildUpscaleLockKey(imageId));
                }
            }
        } catch (Exception ex) {
            log.error(Messages.get("log.consumer.asset_extract_consumer.22", task.getId()), ex);
        }
    }

    private Long resolveImageIdFromInputSnapshot(String snapshot) {
        if (StrUtil.isBlank(snapshot)) {
            return null;
        }
        try {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"imageId\"\\s*:\\s*(\\d+)")
                    .matcher(snapshot);
            if (m.find()) {
                return Long.parseLong(m.group(1));
            }
        } catch (Exception ignore) {
        }
        return null;
    }

    private void handleExtract(Long taskId, ExtractTaskMessage message, Long userId, String dispatchToken) {
        boolean lockReleased = false;
        try {
            List<RpsAssetVO> results = assetExtractService.doExtract(
                    taskId, message.getProjectId(), message.getEpisodeId(), userId, dispatchToken);

            if (assetExtractService.isTaskCancelled(taskId)) {
                if (!updateTaskInNewTransaction(taskId, TASK_STATUS_CANCELLED, "用户取消", userId, dispatchToken)) {
                    return;
                }
                sseManager.sendCancelled(
                        taskId,
                        Messages.get(
                                "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
                cleanupCancelledExtractTask(taskId, message.getProjectId(), message.getEpisodeId(), dispatchToken);
                lockReleased = true;
                try {
                    Map<String, Object> usageData = extractBillingService.aggregateTokenUsage(taskId);
                    log.info(Messages.get("log.consumer.asset_extract_consumer.23", taskId, usageData));
                    extractBillingService.settleBilling(taskId, userId, usageData, dispatchToken);
                } catch (Exception billingEx) {
                    log.error(Messages.get("log.consumer.asset_extract_consumer.24", taskId, userId), billingEx);
                }
                log.info(Messages.get("log.consumer.asset_extract_consumer.25", taskId, results.size()));
                return;
            }

            if (!updateTaskSuccess(taskId, results.size(), OBJECT_MAPPER.writeValueAsString(results), dispatchToken)) {
                return;
            }
            assetExtractService.releaseExtractLockForTask(taskId, dispatchToken);
            lockReleased = true;
            sseManager.sendComplete(taskId, results);

            try {
                Map<String, Object> usageData = extractBillingService.aggregateTokenUsage(taskId);
                log.info(Messages.get("log.consumer.asset_extract_consumer.26", taskId, usageData));
                extractBillingService.settleBilling(taskId, userId, usageData, dispatchToken);
            } catch (Exception billingEx) {
                log.error(Messages.get("log.consumer.asset_extract_consumer.27", taskId, userId), billingEx);
            }

            log.info(Messages.get("log.consumer.asset_extract_consumer.28", taskId, results.size()));
        } catch (cn.tolim.righthand.application.core.rps.exception.PartialExtractionException partialEx) {
            log.warn(Messages.get(
                    "log.consumer.asset_extract_consumer.29",
                    taskId,
                    partialEx.getPartialAssets().size()));
            try {
                String partialResultJson = OBJECT_MAPPER.writeValueAsString(partialEx.getPartialAssets());
                if (!updateTaskInNewTransaction(
                        taskId, TASK_STATUS_PARTIAL_FAILED, partialEx.getMessage(), userId, dispatchToken)) {
                    return;
                }
                com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<
                                cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask>
                        partialUpd = com.baomidou.mybatisplus.core.toolkit.Wrappers.lambdaUpdate();
                partialUpd.eq(cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask::getId, taskId);
                partialUpd.eq(
                        cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask::getBillingTraceId,
                        dispatchToken);
                partialUpd.eq(
                        cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask::getStatus,
                        TASK_STATUS_PARTIAL_FAILED);
                partialUpd.set(
                        cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask::getResultData,
                        partialResultJson);
                partialUpd.set(
                        cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask::getTotalCount,
                        partialEx.getPartialAssets().size());
                extractTaskService.update(partialUpd);
                assetExtractService.releaseExtractLockForTask(taskId, dispatchToken);
                lockReleased = true;
            } catch (Exception updateEx) {
                log.error(Messages.get("log.consumer.asset_extract_consumer.30", taskId), updateEx);
            }
            try {
                Map<String, Object> usageData = extractBillingService.aggregateTokenUsage(taskId);
                log.info(Messages.get("log.consumer.asset_extract_consumer.31", taskId, usageData));
                extractBillingService.settleBilling(taskId, userId, usageData, dispatchToken);
            } catch (Exception billingEx) {
                log.error(Messages.get("log.consumer.asset_extract_consumer.32", taskId, userId), billingEx);
            }
            sseManager.sendPartialFailed(
                    taskId,
                    partialEx.getPartialAssets(),
                    Messages.get(
                            "error.application_core.rps.service.impl.asset_extract_service_impl.77",
                            partialEx.getPartialAssets().size()));
        } catch (Exception e) {
            log.error(Messages.get("log.consumer.asset_extract_consumer.33", taskId, userId), e);
            cn.tolim.righthand.application.core.common.error.TaskErrorResult errorResult =
                    cn.tolim.righthand.application.core.common.error.ErrorNormalizer.normalize(e);
            if (!updateTaskInNewTransaction(taskId, TASK_STATUS_FAILED, errorResult, userId, dispatchToken)) {
                return;
            }
            assetExtractService.releaseExtractLockForTask(taskId, dispatchToken);
            lockReleased = true;
            try {
                boolean billingClosed =
                        extractBillingService.settleOrRefundAfterExecutionFailure(taskId, userId, dispatchToken);
                if (!billingClosed) {
                    log.warn(Messages.get("log.consumer.asset_extract_consumer.34", taskId));
                }
            } catch (Exception billingEx) {
                log.error(Messages.get("log.consumer.asset_extract_consumer.35", taskId, userId), billingEx);
            }
            sseManager.sendError(taskId, errorResult);
        } finally {
            if (!lockReleased && isCurrentDispatchCycle(taskId, dispatchToken)) {
                try {
                    assetExtractService.releaseExtractLockForTask(taskId, dispatchToken);
                } catch (Exception lockEx) {
                    log.error(
                            Messages.get(
                                    "log.consumer.asset_extract_consumer.36",
                                    taskId,
                                    message.getProjectId(),
                                    message.getEpisodeId()),
                            lockEx);
                }
            }
        }
    }

    private void cleanupCancelledExtractTask(Long taskId, Long projectId, Long episodeId, String expectedTraceId) {
        try {
            assetExtractService.releaseExtractLockForTask(taskId, expectedTraceId);
        } catch (Exception e) {
            log.warn(Messages.get("log.consumer.asset_extract_consumer.37", taskId, projectId, episodeId), e);
        }
        try {
            assetExtractService.clearCancelFlag(taskId, expectedTraceId);
        } catch (Exception e) {
            log.warn(Messages.get("log.consumer.asset_extract_consumer.38", taskId), e);
        }
    }

    private void handleFormGenerateBatch(Long taskId, Long userId, String dispatchToken) {
        sseManager.sendStepProgress(
                taskId, "form_generate", 5, "init", Messages.get("error.consumer.asset_extract_consumer.6"), 0, 1);

        boolean cancelRequested = false;
        try {
            String resultJson = assetExtractService.doFormGenerateBatch(taskId, userId, dispatchToken);

            cancelRequested = assetExtractService.isTaskCancelled(taskId);
            if (cancelRequested) {
                if (hasBatchSkippedItems(resultJson)) {
                    if (!updateTaskCancelledWithResult(taskId, resultJson, dispatchToken)) {
                        return;
                    }
                    assetExtractService.clearCancelFlag(taskId, dispatchToken);
                    sseManager.sendCancelled(taskId, Messages.get("error.consumer.asset_extract_consumer.7"));
                    log.info(Messages.get("log.consumer.asset_extract_consumer.39", taskId));
                    return;
                }
                log.info(Messages.get("log.consumer.asset_extract_consumer.40", taskId));
            }

            BatchTaskLocalOrchestrator.BatchResultState resultState =
                    BatchTaskLocalOrchestrator.resolveResultState(resultJson);
            if (BatchTaskLocalOrchestrator.BatchResultState.FAILED.equals(resultState)) {
                String rawMessage = BatchTaskLocalOrchestrator.resolveFailureMessage(resultJson, "形态生成失败");
                TaskErrorResult error = BatchTaskLocalOrchestrator.resolveFailureError(resultJson, rawMessage);
                if (!updateTaskFailedWithResult(taskId, resultJson, rawMessage, dispatchToken)) {
                    return;
                }
                if (cancelRequested) {
                    assetExtractService.clearCancelFlag(taskId, dispatchToken);
                }
                try {
                    boolean billingClosed =
                            extractBillingService.settleOrRefundAfterExecutionFailure(taskId, userId, dispatchToken);
                    if (!billingClosed) {
                        log.warn(Messages.get("log.consumer.asset_extract_consumer.41", taskId));
                    }
                } catch (Exception billingEx) {
                    log.error(Messages.get("log.consumer.asset_extract_consumer.42", taskId), billingEx);
                }
                sseManager.sendError(taskId, error);
                return;
            }

            if (BatchTaskLocalOrchestrator.BatchResultState.PARTIAL_FAILED.equals(resultState)) {
                if (!updateTaskPartialFailedWithResult(taskId, resultJson, dispatchToken)) {
                    return;
                }
                if (cancelRequested) {
                    assetExtractService.clearCancelFlag(taskId, dispatchToken);
                }
                try {
                    Object resultObj = OBJECT_MAPPER.readValue(resultJson, Map.class);
                    sseManager.sendPartialFailed(
                            taskId, resultObj, Messages.get("error.consumer.asset_extract_consumer.8"));
                } catch (Exception ex) {
                    sseManager.sendPartialFailed(
                            taskId, resultJson, Messages.get("error.consumer.asset_extract_consumer.8"));
                }
                log.info(Messages.get("log.consumer.asset_extract_consumer.43", taskId));
                return;
            }

            if (!updateTaskSuccessWithResult(taskId, resultJson, dispatchToken)) {
                return;
            }
            if (cancelRequested) {
                assetExtractService.clearCancelFlag(taskId, dispatchToken);
            }
            try {
                Object resultObj = OBJECT_MAPPER.readValue(resultJson, Map.class);
                sseManager.sendComplete(taskId, resultObj);
            } catch (Exception e) {
                sseManager.sendComplete(taskId, resultJson);
            }
            log.info(Messages.get("log.consumer.asset_extract_consumer.44", taskId));
        } catch (BatchTaskExecutionRejectedException rejected) {
            closeSubmissionRejectedTask(taskId, userId, dispatchToken, TASK_TYPE_FORM_GENERATE_BATCH);
        } catch (Exception e) {
            log.error(Messages.get("log.consumer.asset_extract_consumer.45", taskId, userId), e);
            cn.tolim.righthand.application.core.common.error.TaskErrorResult batchFormError =
                    cn.tolim.righthand.application.core.common.error.ErrorNormalizer.normalize(e);
            if (!updateTaskInNewTransaction(taskId, TASK_STATUS_FAILED, batchFormError, userId, dispatchToken)) {
                return;
            }
            try {
                boolean billingClosed =
                        extractBillingService.settleOrRefundAfterExecutionFailure(taskId, userId, dispatchToken);
                if (!billingClosed) {
                    log.warn(Messages.get("log.consumer.asset_extract_consumer.46", taskId));
                }
            } catch (Exception billingEx) {
                log.error(Messages.get("log.consumer.asset_extract_consumer.47", taskId), billingEx);
            }
            assetExtractService.releaseBatchFormLocks(taskId, TASK_TYPE_FORM_GENERATE_BATCH, dispatchToken);
            sseManager.sendError(taskId, batchFormError);
        }
    }

    private void handleFormImageBatch(Long taskId, Long userId, String dispatchToken) {
        sseManager.sendStepProgress(
                taskId, "form_image_gen", 5, "init", Messages.get("error.consumer.asset_extract_consumer.9"), 0, 1);

        boolean cancelRequested = false;
        try {
            String resultJson = assetExtractService.doFormImageBatch(taskId, userId, dispatchToken);

            cancelRequested = assetExtractService.isTaskCancelled(taskId);
            if (cancelRequested) {
                if (hasBatchSkippedItems(resultJson)) {
                    if (!updateTaskCancelledWithResult(taskId, resultJson, dispatchToken)) {
                        return;
                    }
                    assetExtractService.clearCancelFlag(taskId, dispatchToken);
                    sseManager.sendCancelled(taskId, Messages.get("error.consumer.asset_extract_consumer.7"));
                    log.info(Messages.get("log.consumer.asset_extract_consumer.48", taskId));
                    return;
                }
                log.info(Messages.get("log.consumer.asset_extract_consumer.49", taskId));
            }

            BatchTaskLocalOrchestrator.BatchResultState resultState =
                    BatchTaskLocalOrchestrator.resolveResultState(resultJson);
            if (BatchTaskLocalOrchestrator.BatchResultState.FAILED.equals(resultState)) {
                String rawMessage = BatchTaskLocalOrchestrator.resolveFailureMessage(resultJson, "图片生成失败");
                TaskErrorResult error = BatchTaskLocalOrchestrator.resolveFailureError(resultJson, rawMessage);
                if (!updateTaskFailedWithResult(taskId, resultJson, rawMessage, dispatchToken)) {
                    return;
                }
                if (cancelRequested) {
                    assetExtractService.clearCancelFlag(taskId, dispatchToken);
                }
                sseManager.sendError(taskId, error);
                log.error(Messages.get("log.consumer.asset_extract_consumer.50", taskId));
                return;
            }
            if (BatchTaskLocalOrchestrator.BatchResultState.PARTIAL_FAILED.equals(resultState)) {
                if (!updateTaskPartialFailedWithResult(taskId, resultJson, dispatchToken)) {
                    return;
                }
                if (cancelRequested) {
                    assetExtractService.clearCancelFlag(taskId, dispatchToken);
                }
                try {
                    Object resultObj = OBJECT_MAPPER.readValue(resultJson, Map.class);
                    sseManager.sendPartialFailed(
                            taskId, resultObj, Messages.get("error.consumer.asset_extract_consumer.10"));
                } catch (Exception ex) {
                    sseManager.sendPartialFailed(
                            taskId, resultJson, Messages.get("error.consumer.asset_extract_consumer.10"));
                }
                log.info(Messages.get("log.consumer.asset_extract_consumer.51", taskId));
                return;
            }

            if (!updateTaskSuccessWithResult(taskId, resultJson, dispatchToken)) {
                return;
            }
            if (cancelRequested) {
                assetExtractService.clearCancelFlag(taskId, dispatchToken);
            }
            try {
                Object resultObj = OBJECT_MAPPER.readValue(resultJson, Map.class);
                sseManager.sendComplete(taskId, resultObj);
            } catch (Exception e) {
                sseManager.sendComplete(taskId, resultJson);
            }
            log.info(Messages.get("log.consumer.asset_extract_consumer.52", taskId));
        } catch (BatchTaskExecutionRejectedException rejected) {
            closeSubmissionRejectedTask(taskId, userId, dispatchToken, TASK_TYPE_FORM_IMAGE_BATCH);
        } catch (Exception e) {
            log.error(Messages.get("log.consumer.asset_extract_consumer.53", taskId, userId), e);
            cn.tolim.righthand.application.core.common.error.TaskErrorResult batchImgError =
                    cn.tolim.righthand.application.core.common.error.ErrorNormalizer.normalize(e);
            if (!updateTaskInNewTransaction(taskId, TASK_STATUS_FAILED, batchImgError, userId, dispatchToken)) {
                return;
            }
            settleFormDispatchCycle(taskId, userId, TASK_TYPE_FORM_IMAGE_BATCH, dispatchToken);
            assetExtractService.releaseBatchFormLocks(taskId, TASK_TYPE_FORM_IMAGE_BATCH, dispatchToken);
            sseManager.sendError(taskId, batchImgError);
        }
    }

    private void handleFormCardImageBatch(Long taskId, Long userId, String dispatchToken) {
        sseManager.sendStepProgress(
                taskId,
                "form_card_image_gen",
                5,
                "init",
                Messages.get("error.consumer.asset_extract_consumer.11"),
                0,
                1);

        boolean cancelRequested = false;
        try {
            String resultJson = assetExtractService.doFormCardImageBatch(taskId, userId, dispatchToken);

            cancelRequested = assetExtractService.isTaskCancelled(taskId);
            if (cancelRequested) {
                if (hasBatchSkippedItems(resultJson)) {
                    if (!updateTaskCancelledWithResult(taskId, resultJson, dispatchToken)) {
                        return;
                    }
                    assetExtractService.clearCancelFlag(taskId, dispatchToken);
                    sseManager.sendCancelled(taskId, Messages.get("error.consumer.asset_extract_consumer.7"));
                    log.info(Messages.get("log.consumer.asset_extract_consumer.54", taskId));
                    return;
                }
                log.info(Messages.get("log.consumer.asset_extract_consumer.55", taskId));
            }

            if (hasFailedItems(resultJson)) {
                if (!updateTaskPartialFailedWithResult(taskId, resultJson, dispatchToken)) {
                    return;
                }
                if (cancelRequested) {
                    assetExtractService.clearCancelFlag(taskId, dispatchToken);
                }
                try {
                    Object resultObj = OBJECT_MAPPER.readValue(resultJson, Map.class);
                    sseManager.sendPartialFailed(
                            taskId, resultObj, Messages.get("error.consumer.asset_extract_consumer.12"));
                } catch (Exception ex) {
                    sseManager.sendPartialFailed(
                            taskId, resultJson, Messages.get("error.consumer.asset_extract_consumer.12"));
                }
                log.info(Messages.get("log.consumer.asset_extract_consumer.56", taskId));
                return;
            }

            if (!updateTaskSuccessWithResult(taskId, resultJson, dispatchToken)) {
                return;
            }
            if (cancelRequested) {
                assetExtractService.clearCancelFlag(taskId, dispatchToken);
            }
            try {
                Object resultObj = OBJECT_MAPPER.readValue(resultJson, Map.class);
                sseManager.sendComplete(taskId, resultObj);
            } catch (Exception e) {
                sseManager.sendComplete(taskId, resultJson);
            }
            log.info(Messages.get("log.consumer.asset_extract_consumer.57", taskId));
        } catch (BatchTaskExecutionRejectedException rejected) {
            closeSubmissionRejectedTask(taskId, userId, dispatchToken, TASK_TYPE_FORM_CARD_IMAGE_BATCH);
        } catch (Exception e) {
            log.error(Messages.get("log.consumer.asset_extract_consumer.58", taskId, userId), e);
            cn.tolim.righthand.application.core.common.error.TaskErrorResult batchCardError =
                    cn.tolim.righthand.application.core.common.error.ErrorNormalizer.normalize(e);
            if (!updateTaskInNewTransaction(taskId, TASK_STATUS_FAILED, batchCardError, userId, dispatchToken)) {
                return;
            }
            settleFormDispatchCycle(taskId, userId, TASK_TYPE_FORM_CARD_IMAGE_BATCH, dispatchToken);
            assetExtractService.releaseBatchFormLocks(taskId, TASK_TYPE_FORM_CARD_IMAGE_BATCH, dispatchToken);
            sseManager.sendError(taskId, batchCardError);
        }
    }

    private void settleFormDispatchCycle(Long taskId, Long userId, String taskType, String dispatchToken) {
        if (StrUtil.isBlank(dispatchToken)) {
            return;
        }
        try {
            boolean closed = extractBillingService.settleBilling(
                    taskId, userId, Map.of("aggregation_complete", true), dispatchToken);
            if (!closed) {
                log.warn(Messages.get("log.consumer.asset_extract_consumer.59", taskId, taskType));
            }
        } catch (Exception billingEx) {
            log.error(Messages.get("log.consumer.asset_extract_consumer.60", taskId, taskType), billingEx);
        }
    }

    private void handleStoryboardScriptBatch(Long taskId, Long userId, String dispatchToken) {
        sseManager.sendStepProgress(
                taskId, "storyboard_script", 5, "init", Messages.get("error.consumer.asset_extract_consumer.13"), 0, 1);

        boolean cancelRequested = false;
        try {
            String resultJson = storyboardScriptService.doStoryboardScriptBatch(taskId, userId, dispatchToken);

            cancelRequested = assetExtractService.isTaskCancelled(taskId);
            if (cancelRequested) {
                if (hasBatchSkippedItems(resultJson)) {
                    if (!updateTaskCancelledWithResult(taskId, resultJson, dispatchToken)) {
                        return;
                    }
                    assetExtractService.clearCancelFlag(taskId, dispatchToken);
                    sseManager.sendCancelled(taskId, Messages.get("error.consumer.asset_extract_consumer.14"));
                    log.info(Messages.get("log.consumer.asset_extract_consumer.61", taskId));
                    return;
                }
                log.info(Messages.get("log.consumer.asset_extract_consumer.62", taskId));
            }

            if (hasFailedItems(resultJson)) {
                if (!updateStoryboardScriptPartialResult(taskId, resultJson, dispatchToken)) {
                    return;
                }
                if (cancelRequested) {
                    assetExtractService.clearCancelFlag(taskId, dispatchToken);
                }
                try {
                    Object resultObj = OBJECT_MAPPER.readValue(resultJson, Map.class);
                    sseManager.sendPartialFailed(
                            taskId, resultObj, Messages.get("error.consumer.asset_extract_consumer.15"));
                } catch (Exception ex) {
                    sseManager.sendPartialFailed(
                            taskId, resultJson, Messages.get("error.consumer.asset_extract_consumer.15"));
                }
                log.info(Messages.get("log.consumer.asset_extract_consumer.63", taskId));
                return;
            }

            if (!updateTaskSuccessWithResult(taskId, resultJson, dispatchToken)) {
                return;
            }
            if (cancelRequested) {
                assetExtractService.clearCancelFlag(taskId, dispatchToken);
            }
            try {
                Object resultObj = OBJECT_MAPPER.readValue(resultJson, Map.class);
                sseManager.sendComplete(taskId, resultObj);
            } catch (Exception e) {
                sseManager.sendComplete(taskId, resultJson);
            }
            log.info(Messages.get("log.consumer.asset_extract_consumer.64", taskId));
        } catch (BatchTaskExecutionRejectedException rejected) {
            closeSubmissionRejectedTask(taskId, userId, dispatchToken, TASK_TYPE_STORYBOARD_SCRIPT_BATCH);
        } catch (Exception e) {
            log.error(Messages.get("log.consumer.asset_extract_consumer.65", taskId, userId), e);
            cn.tolim.righthand.application.core.common.error.TaskErrorResult error =
                    cn.tolim.righthand.application.core.common.error.ErrorNormalizer.normalize(e);
            if (!updateTaskInNewTransaction(taskId, TASK_STATUS_FAILED, error, userId, dispatchToken)) {
                return;
            }
            assetExtractService.releaseBatchFormLocks(taskId, TASK_TYPE_STORYBOARD_SCRIPT_BATCH, dispatchToken);
            sseManager.sendError(taskId, error);
        }
    }

    private void handleStoryboardImagePromptBatch(Long taskId, Long userId, String dispatchToken) {
        sseManager.sendStepProgress(
                taskId,
                "storyboard_image_prompt",
                5,
                "init",
                Messages.get("error.consumer.asset_extract_consumer.16"),
                0,
                1);

        boolean cancelRequested = false;
        try {
            String resultJson =
                    storyboardImagePromptService.doStoryboardImagePromptBatch(taskId, userId, dispatchToken);
            if (!claimFinalization(taskId, dispatchToken)) {
                return;
            }

            cancelRequested = assetExtractService.isTaskCancelled(taskId);
            if (cancelRequested) {
                if (hasBatchSkippedItems(resultJson)) {
                    if (!updateTaskCancelledWithResult(taskId, resultJson, dispatchToken)) {
                        return;
                    }
                    assetExtractService.clearCancelFlag(taskId, dispatchToken);
                    sseManager.sendCancelled(taskId, Messages.get("error.consumer.asset_extract_consumer.17"));
                    log.info(Messages.get("log.consumer.asset_extract_consumer.66", taskId));
                    return;
                }
                log.info(Messages.get("log.consumer.asset_extract_consumer.67", taskId));
            }

            if (hasFailedItems(resultJson)) {
                if (!isCurrentDispatchCycleFinalizing(taskId, dispatchToken)) {
                    return;
                }
                cn.tolim.righthand.application.core.storyboard.dto.ChainTriggerResult chain =
                        storyboardStepChainService.onPromptBatchTerminal(
                                taskId, TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH, "PARTIAL_FAILED");
                resultJson = appendChainSuccess(resultJson, chain);
                resultJson = appendChainFailure(resultJson, chain);
                if (!updateTaskPartialFailedWithResult(taskId, resultJson, dispatchToken)) {
                    return;
                }
                if (cancelRequested) {
                    assetExtractService.clearCancelFlag(taskId, dispatchToken);
                }
                try {
                    Object resultObj = OBJECT_MAPPER.readValue(resultJson, Map.class);
                    sseManager.sendPartialFailed(
                            taskId,
                            resultObj,
                            Messages.get(
                                    "error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.21"),
                            chain.getChildTaskIds(),
                            chain.getChildTaskType());
                } catch (Exception ex) {
                    sseManager.sendPartialFailed(
                            taskId,
                            resultJson,
                            Messages.get(
                                    "error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.21"),
                            chain.getChildTaskIds(),
                            chain.getChildTaskType());
                }
                log.info(Messages.get("log.consumer.asset_extract_consumer.68", taskId));
                return;
            }

            if (!isCurrentDispatchCycleFinalizing(taskId, dispatchToken)) {
                return;
            }
            cn.tolim.righthand.application.core.storyboard.dto.ChainTriggerResult chain =
                    storyboardStepChainService.onPromptBatchTerminal(
                            taskId, TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH, "SUCCEEDED");
            if (chain.isChainFailed()) {
                resultJson = appendChainFailure(resultJson, chain);
                if (!updateTaskPartialFailedWithResult(taskId, resultJson, dispatchToken)) {
                    return;
                }
                if (cancelRequested) {
                    assetExtractService.clearCancelFlag(taskId, dispatchToken);
                }
                String terminalMessage =
                        chainTerminalMessage(chain, Messages.get("error.consumer.asset_extract_consumer.18"));
                try {
                    Object resultObj = OBJECT_MAPPER.readValue(resultJson, Map.class);
                    sseManager.sendPartialFailed(
                            taskId, resultObj, terminalMessage, chain.getChildTaskIds(), chain.getChildTaskType());
                } catch (Exception e) {
                    sseManager.sendPartialFailed(
                            taskId, resultJson, terminalMessage, chain.getChildTaskIds(), chain.getChildTaskType());
                }
                log.warn(Messages.get("log.consumer.asset_extract_consumer.69", taskId, terminalMessage));
                return;
            }
            resultJson = appendChainSuccess(resultJson, chain);
            if (!updateTaskSuccessWithResult(taskId, resultJson, dispatchToken)) {
                return;
            }
            if (cancelRequested) {
                assetExtractService.clearCancelFlag(taskId, dispatchToken);
            }
            try {
                Object resultObj = OBJECT_MAPPER.readValue(resultJson, Map.class);
                sseManager.sendComplete(taskId, resultObj, chain.getChildTaskIds(), chain.getChildTaskType());
            } catch (Exception e) {
                sseManager.sendComplete(taskId, resultJson, chain.getChildTaskIds(), chain.getChildTaskType());
            }
            log.info(Messages.get("log.consumer.asset_extract_consumer.70", taskId));
        } catch (BatchTaskExecutionRejectedException rejected) {
            closeSubmissionRejectedTask(taskId, userId, dispatchToken, TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH);
        } catch (Exception e) {
            log.error(Messages.get("log.consumer.asset_extract_consumer.71", taskId, userId), e);
            cn.tolim.righthand.application.core.common.error.TaskErrorResult error =
                    cn.tolim.righthand.application.core.common.error.ErrorNormalizer.normalize(e);
            if (!updateTaskInNewTransaction(taskId, TASK_STATUS_FAILED, error, userId, dispatchToken)) {
                return;
            }
            assetExtractService.releaseBatchFormLocks(taskId, TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH, dispatchToken);
            sseManager.sendError(taskId, error);
        }
    }

    private void handleStoryboardVideoPromptBatch(Long taskId, Long userId, String dispatchToken) {
        sseManager.sendStepProgress(
                taskId,
                "storyboard_video_prompt",
                5,
                "init",
                Messages.get("error.consumer.asset_extract_consumer.19"),
                0,
                1);

        boolean cancelRequested = false;
        try {
            String resultJson =
                    storyboardVideoPromptService.doStoryboardVideoPromptBatch(taskId, userId, dispatchToken);
            if (!claimFinalization(taskId, dispatchToken)) {
                return;
            }

            cancelRequested = assetExtractService.isTaskCancelled(taskId);
            if (cancelRequested) {
                if (hasBatchSkippedItems(resultJson)) {
                    if (!updateTaskCancelledWithResult(taskId, resultJson, dispatchToken)) {
                        return;
                    }
                    assetExtractService.clearCancelFlag(taskId, dispatchToken);
                    sseManager.sendCancelled(taskId, Messages.get("error.consumer.asset_extract_consumer.17"));
                    log.info(Messages.get("log.consumer.asset_extract_consumer.72", taskId));
                    return;
                }
            }

            if (hasFailedItems(resultJson)) {
                if (!isCurrentDispatchCycleFinalizing(taskId, dispatchToken)) {
                    return;
                }
                cn.tolim.righthand.application.core.storyboard.dto.ChainTriggerResult chain =
                        storyboardStepChainService.onPromptBatchTerminal(
                                taskId, TASK_TYPE_STORYBOARD_VIDEO_PROMPT_BATCH, "PARTIAL_FAILED");
                resultJson = appendChainSuccess(resultJson, chain);
                resultJson = appendChainFailure(resultJson, chain);
                if (!updateTaskPartialFailedWithResult(taskId, resultJson, dispatchToken)) {
                    return;
                }
                if (cancelRequested) {
                    assetExtractService.clearCancelFlag(taskId, dispatchToken);
                }
                try {
                    sseManager.sendPartialFailed(
                            taskId,
                            OBJECT_MAPPER.readValue(resultJson, Map.class),
                            Messages.get(
                                    "error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.21"),
                            chain.getChildTaskIds(),
                            chain.getChildTaskType());
                } catch (Exception ex) {
                    sseManager.sendPartialFailed(
                            taskId,
                            resultJson,
                            Messages.get(
                                    "error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.21"),
                            chain.getChildTaskIds(),
                            chain.getChildTaskType());
                }
                log.info(Messages.get("log.consumer.asset_extract_consumer.73", taskId));
                return;
            }

            if (!isCurrentDispatchCycleFinalizing(taskId, dispatchToken)) {
                return;
            }
            cn.tolim.righthand.application.core.storyboard.dto.ChainTriggerResult chain =
                    storyboardStepChainService.onPromptBatchTerminal(
                            taskId, TASK_TYPE_STORYBOARD_VIDEO_PROMPT_BATCH, "SUCCEEDED");
            if (chain.isChainFailed()) {
                resultJson = appendChainFailure(resultJson, chain);
                if (!updateTaskPartialFailedWithResult(taskId, resultJson, dispatchToken)) {
                    return;
                }
                if (cancelRequested) {
                    assetExtractService.clearCancelFlag(taskId, dispatchToken);
                }
                String terminalMessage =
                        chainTerminalMessage(chain, Messages.get("error.consumer.asset_extract_consumer.20"));
                try {
                    sseManager.sendPartialFailed(
                            taskId,
                            OBJECT_MAPPER.readValue(resultJson, Map.class),
                            terminalMessage,
                            chain.getChildTaskIds(),
                            chain.getChildTaskType());
                } catch (Exception e) {
                    sseManager.sendPartialFailed(
                            taskId, resultJson, terminalMessage, chain.getChildTaskIds(), chain.getChildTaskType());
                }
                log.warn(Messages.get("log.consumer.asset_extract_consumer.74", taskId, terminalMessage));
                return;
            }
            resultJson = appendChainSuccess(resultJson, chain);
            if (!updateTaskSuccessWithResult(taskId, resultJson, dispatchToken)) {
                return;
            }
            if (cancelRequested) {
                assetExtractService.clearCancelFlag(taskId, dispatchToken);
            }
            try {
                sseManager.sendComplete(
                        taskId,
                        OBJECT_MAPPER.readValue(resultJson, Map.class),
                        chain.getChildTaskIds(),
                        chain.getChildTaskType());
            } catch (Exception e) {
                sseManager.sendComplete(taskId, resultJson, chain.getChildTaskIds(), chain.getChildTaskType());
            }
            log.info(Messages.get("log.consumer.asset_extract_consumer.75", taskId));
        } catch (BatchTaskExecutionRejectedException rejected) {
            closeSubmissionRejectedTask(taskId, userId, dispatchToken, TASK_TYPE_STORYBOARD_VIDEO_PROMPT_BATCH);
        } catch (Exception e) {
            log.error(Messages.get("log.consumer.asset_extract_consumer.76", taskId, userId), e);
            cn.tolim.righthand.application.core.common.error.TaskErrorResult error =
                    cn.tolim.righthand.application.core.common.error.ErrorNormalizer.normalize(e);
            if (!updateTaskInNewTransaction(taskId, TASK_STATUS_FAILED, error, userId, dispatchToken)) {
                return;
            }
            assetExtractService.releaseBatchFormLocks(taskId, TASK_TYPE_STORYBOARD_VIDEO_PROMPT_BATCH, dispatchToken);
            sseManager.sendError(taskId, error);
        }
    }

    private boolean hasFailedItems(String resultJson) {
        if (resultJson == null || resultJson.isEmpty()) {
            return false;
        }
        try {
            Map<?, ?> result = OBJECT_MAPPER.readValue(resultJson, Map.class);
            Number total = (Number) result.get("totalCount");
            Number success = (Number) result.get("successCount");
            Number skip = (Number) result.get("skipCount");
            int t = total == null ? 0 : total.intValue();
            int s = success == null ? 0 : success.intValue();
            int k = skip == null ? 0 : skip.intValue();
            return t > 0 && (s + k) < t;
        } catch (Exception e) {
            log.warn(Messages.get("log.consumer.asset_extract_consumer.77", e.getMessage()));
            return false;
        }
    }

    private String appendChainSuccess(
            String resultJson, cn.tolim.righthand.application.core.storyboard.dto.ChainTriggerResult chain) {
        if (Objects.isNull(chain) || CollectionUtil.isEmpty(chain.getChildTaskIds())) {
            return resultJson;
        }
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> result = StrUtil.isBlank(resultJson)
                    ? new java.util.LinkedHashMap<>()
                    : OBJECT_MAPPER.readValue(resultJson, Map.class);
            result.remove("chainFailed");
            result.remove("chainMessage");
            result.put("chainChildTaskId", chain.getChildTaskId());
            result.put("chainChildTaskIds", chain.getChildTaskIds());
            result.put("chainChildTaskType", chain.getChildTaskType());
            return OBJECT_MAPPER.writeValueAsString(result);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.batch_task_local_orchestrator.23", e.getMessage()));
            return resultJson;
        }
    }

    private String appendChainFailure(
            String resultJson, cn.tolim.righthand.application.core.storyboard.dto.ChainTriggerResult chain) {
        if (Objects.isNull(chain) || !chain.isChainFailed()) {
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
                            chain,
                            Messages.get(
                                    "error.application_core.rps.service.impl.form_edit_chat_image_service_impl.12")));
            if (StrUtil.isNotBlank(chain.getChildTaskType())) {
                result.put("chainChildTaskType", chain.getChildTaskType());
            }
            if (CollectionUtil.isNotEmpty(chain.getChildTaskIds())) {
                result.put("chainChildTaskId", chain.getChildTaskId());
                result.put("chainChildTaskIds", chain.getChildTaskIds());
            }
            return OBJECT_MAPPER.writeValueAsString(result);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.batch_task_local_orchestrator.24", e.getMessage()));
            return resultJson;
        }
    }

    private String chainTerminalMessage(
            cn.tolim.righthand.application.core.storyboard.dto.ChainTriggerResult chain, String fallback) {
        if (Objects.nonNull(chain) && chain.isChainFailed() && StrUtil.isNotBlank(chain.getMessage())) {
            return chain.getMessage();
        }
        return fallback;
    }

    private boolean updateTaskPartialFailedWithResult(Long taskId, String resultJson, String dispatchToken) {
        if (StrUtil.isBlank(dispatchToken)) {
            log.error(Messages.get("log.consumer.asset_extract_consumer.78", taskId));
            return false;
        }
        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        Boolean updated = txTemplate.execute(s -> {
            LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
            appendCurrentProcessingGuard(update, taskId, dispatchToken);
            update.set(RightHandExtractTask::getStatus, TASK_STATUS_PARTIAL_FAILED);
            update.set(RightHandExtractTask::getResultData, resultJson);
            update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            return extractTaskService.getBaseMapper().update(null, update) > 0;
        });
        if (Boolean.TRUE.equals(updated)) {
            return true;
        }
        log.info(Messages.get("log.consumer.asset_extract_consumer.79", taskId));
        return false;
    }

    private boolean updateTaskFailedWithResult(
            Long taskId, String resultJson, String errorMessage, String dispatchToken) {
        if (StrUtil.isBlank(dispatchToken)) {
            log.error(Messages.get("log.consumer.asset_extract_consumer.80", taskId));
            return false;
        }
        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        Boolean updated = txTemplate.execute(s -> {
            LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
            appendCurrentProcessingGuard(update, taskId, dispatchToken);
            update.set(RightHandExtractTask::getStatus, TASK_STATUS_FAILED);
            update.set(RightHandExtractTask::getResultData, resultJson);
            update.set(RightHandExtractTask::getErrorMessage, StrUtil.sub(errorMessage, 0, 255));
            update.set(
                    RightHandExtractTask::getErrorDetailJson,
                    TaskErrorSnapshot.write(BatchTaskLocalOrchestrator.resolveFailureError(resultJson, errorMessage)));
            update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            return extractTaskService.getBaseMapper().update(null, update) > 0;
        });
        if (Boolean.TRUE.equals(updated)) {
            return true;
        }
        log.info(Messages.get("log.consumer.asset_extract_consumer.81", taskId));
        return false;
    }

    private boolean updateStoryboardScriptPartialResult(Long taskId, String resultJson, String dispatchToken) {
        if (StrUtil.isBlank(dispatchToken)) {
            return false;
        }
        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        Boolean updated = txTemplate.execute(s -> {
            LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
            update.eq(RightHandExtractTask::getId, taskId);
            update.eq(RightHandExtractTask::getBillingTraceId, dispatchToken);
            update.in(RightHandExtractTask::getStatus, TASK_STATUS_PROCESSING, TASK_STATUS_PARTIAL_FAILED);
            update.set(RightHandExtractTask::getStatus, TASK_STATUS_PARTIAL_FAILED);
            update.set(RightHandExtractTask::getResultData, resultJson);
            update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            return extractTaskService.getBaseMapper().update(null, update) > 0;
        });
        if (Boolean.TRUE.equals(updated)) {
            return true;
        }
        log.info(Messages.get("log.consumer.asset_extract_consumer.82", taskId));
        return false;
    }

    private boolean updateTaskSuccessWithResult(Long taskId, String resultJson, String dispatchToken) {
        if (StrUtil.isBlank(dispatchToken)) {
            log.error(Messages.get("log.consumer.asset_extract_consumer.83", taskId));
            return false;
        }
        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        Boolean updated = txTemplate.execute(s -> {
            LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
            appendCurrentProcessingGuard(update, taskId, dispatchToken);
            update.set(RightHandExtractTask::getStatus, TASK_STATUS_SUCCEEDED);
            update.set(RightHandExtractTask::getResultData, resultJson);
            update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            return extractTaskService.getBaseMapper().update(null, update) > 0;
        });
        if (Boolean.TRUE.equals(updated)) {
            return true;
        }
        log.info(Messages.get("log.consumer.asset_extract_consumer.84", taskId));
        return false;
    }

    private boolean updateTaskCancelledWithResult(Long taskId, String resultJson, String dispatchToken) {
        if (StrUtil.isBlank(dispatchToken)) {
            log.error(Messages.get("log.consumer.asset_extract_consumer.85", taskId));
            return false;
        }
        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        Boolean updated = txTemplate.execute(s -> {
            LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
            appendCurrentProcessingGuard(update, taskId, dispatchToken);
            update.set(RightHandExtractTask::getStatus, TASK_STATUS_CANCELLED);
            update.set(RightHandExtractTask::getResultData, resultJson);
            update.set(RightHandExtractTask::getErrorMessage, "用户取消");
            update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            return extractTaskService.getBaseMapper().update(null, update) > 0;
        });
        if (!Boolean.TRUE.equals(updated)) {
            log.info(Messages.get("log.consumer.asset_extract_consumer.86", taskId));
        }
        return Boolean.TRUE.equals(updated);
    }

    private void closeSubmissionRejectedTask(Long taskId, Long userId, String dispatchToken, String taskType) {
        if (!updateTaskCancelledWithResult(taskId, null, dispatchToken)) {
            return;
        }
        try {
            boolean billingClosed =
                    extractBillingService.settleOrRefundAfterExecutionFailure(taskId, userId, dispatchToken);
            if (!billingClosed) {
                log.warn(Messages.get("log.consumer.asset_extract_consumer.87", taskId, taskType));
            }
        } catch (Exception billingEx) {
            log.error(Messages.get("log.consumer.asset_extract_consumer.88", taskId, taskType), billingEx);
        }
        assetExtractService.releaseBatchFormLocks(taskId, taskType, dispatchToken);
        sseManager.sendCancelled(
                taskId,
                Messages.get("error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
        log.info(Messages.get("log.consumer.asset_extract_consumer.89", taskId, taskType));
    }

    @SuppressWarnings("unchecked")
    private boolean hasBatchSkippedItems(String resultJson) {
        try {
            Map<String, Object> result = OBJECT_MAPPER.readValue(resultJson, Map.class);
            int totalCount = ((Number) result.getOrDefault("totalCount", 0)).intValue();
            int successCount = ((Number) result.getOrDefault("successCount", 0)).intValue();
            int failCount = ((Number) result.getOrDefault("failCount", 0)).intValue();
            int processedCount = successCount + failCount;
            return processedCount < totalCount;
        } catch (Exception e) {
            log.warn(Messages.get("log.consumer.asset_extract_consumer.90", e.getMessage()));
            return true;
        }
    }

    private void handleImageUpscale(Long taskId, Long userId, String dispatchToken) {
        Long imageId = resolveImageIdFromTask(taskId);
        String lockKey = RpsFormImageBusinessServiceImpl.buildUpscaleLockKey(imageId);

        if (assetExtractService.isTaskCancelled(taskId)) {
            if (!updateTaskInNewTransaction(taskId, TASK_STATUS_CANCELLED, "用户取消", userId, dispatchToken)) {
                return;
            }
            sseManager.sendCancelled(
                    taskId,
                    Messages.get(
                            "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
            assetExtractService.clearCancelFlag(taskId, dispatchToken);
            try {
                redisCache.deleteObject(lockKey);
            } catch (Exception ignored) {
            }
            log.info(Messages.get("log.consumer.asset_extract_consumer.91", taskId));
            return;
        }

        sseManager.sendStepProgress(
                taskId,
                "image_upscale",
                20,
                "image_gen",
                Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.21"),
                1,
                1);

        try {
            Map<String, Object> result = rpsFormImageBusinessService.doUpscaleImage(taskId, userId);

            if (assetExtractService.isTaskCancelled(taskId)) {
                String resultJson = OBJECT_MAPPER.writeValueAsString(result);
                if (!updateTaskCancelledWithResult(taskId, resultJson, dispatchToken)) {
                    return;
                }
                sseManager.sendCancelled(
                        taskId,
                        Messages.get(
                                "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
                assetExtractService.clearCancelFlag(taskId, dispatchToken);
                log.info(Messages.get("log.consumer.asset_extract_consumer.92", taskId, StrUtil.length(resultJson)));
                return;
            }

            if (!updateTaskSuccess(taskId, 1, OBJECT_MAPPER.writeValueAsString(result), dispatchToken)) {
                return;
            }
            sseManager.sendComplete(taskId, result);

            log.info(Messages.get("log.consumer.asset_extract_consumer.93", taskId, result.get("imageId")));
        } catch (Exception e) {
            log.error(Messages.get("log.consumer.asset_extract_consumer.94", taskId, userId), e);
            cn.tolim.righthand.application.core.common.error.TaskErrorResult errorResult =
                    cn.tolim.righthand.application.core.common.error.ErrorNormalizer.normalize(e);
            if (!updateTaskInNewTransaction(taskId, TASK_STATUS_FAILED, errorResult, userId, dispatchToken)) {
                return;
            }
            sseManager.sendError(taskId, errorResult);
        } finally {
            try {
                if (isCurrentDispatchCycle(taskId, dispatchToken)) {
                    redisCache.deleteObject(lockKey);
                }
            } catch (Exception lockEx) {
                log.warn(Messages.get("log.consumer.asset_extract_consumer.95", taskId, lockKey), lockEx);
            }
        }
    }

    private Long resolveImageIdFromTask(Long taskId) {
        try {
            RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
            if (Objects.isNull(task) || StrUtil.isBlank(task.getInputSnapshot())) {
                return null;
            }
            Map<String, Object> snapshot = OBJECT_MAPPER.readValue(task.getInputSnapshot(), Map.class);
            Object idVal = snapshot.get("imageId");
            return idVal != null ? Long.valueOf(String.valueOf(idVal)) : null;
        } catch (Exception e) {
            log.warn(Messages.get("log.consumer.asset_extract_consumer.96", taskId), e);
            return null;
        }
    }

    private boolean updateTaskInNewTransaction(
            Long taskId, String status, String errorMessage, Long userId, String dispatchToken) {
        if (StrUtil.isBlank(dispatchToken)) {
            log.error(Messages.get("log.consumer.asset_extract_consumer.97", taskId));
            return false;
        }
        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        Boolean updated = txTemplate.execute(s -> {
            LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
            appendCurrentProcessingGuard(update, taskId, dispatchToken);
            update.set(RightHandExtractTask::getStatus, status);
            update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            if (errorMessage != null) {
                update.set(RightHandExtractTask::getErrorMessage, StrUtil.sub(errorMessage, 0, 255));
            }
            return extractTaskService.getBaseMapper().update(null, update) > 0;
        });
        if (!Boolean.TRUE.equals(updated)) {
            log.info(Messages.get("log.consumer.asset_extract_consumer.98", taskId, status));
        }
        return Boolean.TRUE.equals(updated);
    }

    private boolean updateTaskInNewTransaction(
            Long taskId,
            String status,
            cn.tolim.righthand.application.core.common.error.TaskErrorResult errorResult,
            Long userId,
            String dispatchToken) {
        String dbMessage =
                errorResult.getRawMessage() != null ? errorResult.getRawMessage() : errorResult.getUserMessage();
        return updateTaskInNewTransaction(
                taskId, status, dbMessage != null ? dbMessage : "任务失败", userId, dispatchToken);
    }

    private boolean updateTaskSuccess(Long taskId, int totalCount, String resultData, String dispatchToken) {
        if (StrUtil.isBlank(dispatchToken)) {
            log.error(Messages.get("log.consumer.asset_extract_consumer.83", taskId));
            return false;
        }
        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        Boolean updated = txTemplate.execute(s -> {
            LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
            appendCurrentProcessingGuard(update, taskId, dispatchToken);
            update.set(RightHandExtractTask::getStatus, TASK_STATUS_SUCCEEDED);
            update.set(RightHandExtractTask::getTotalCount, totalCount);
            update.set(RightHandExtractTask::getResultData, resultData);
            update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            return extractTaskService.getBaseMapper().update(null, update) > 0;
        });
        if (Boolean.TRUE.equals(updated)) {
            return true;
        }
        log.info(Messages.get("log.consumer.asset_extract_consumer.84", taskId));
        return false;
    }

    private boolean claimFinalization(Long taskId, String dispatchToken) {
        if (StrUtil.isBlank(dispatchToken)) {
            return false;
        }
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.eq(RightHandExtractTask::getBillingTraceId, dispatchToken);
        update.eq(RightHandExtractTask::getStatus, TASK_STATUS_PROCESSING);
        update.set(RightHandExtractTask::getStatus, TASK_STATUS_FINALIZING);
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        boolean claimed = extractTaskService.getBaseMapper().update(null, update) > 0;
        if (!claimed) {
            log.info(Messages.get("log.consumer.asset_extract_consumer.99", taskId));
        }
        return claimed;
    }

    private void appendCurrentProcessingGuard(
            LambdaUpdateWrapper<RightHandExtractTask> update, Long taskId, String dispatchToken) {
        update.eq(RightHandExtractTask::getId, taskId);
        update.eq(RightHandExtractTask::getBillingTraceId, dispatchToken);
        update.in(RightHandExtractTask::getStatus, TASK_STATUS_PROCESSING, TASK_STATUS_FINALIZING);
    }

    private boolean isCurrentDispatchCycle(Long taskId, String dispatchToken) {
        return isCurrentDispatchCycle(taskId, dispatchToken, null);
    }

    private boolean isCurrentDispatchCycleFinalizing(Long taskId, String dispatchToken) {
        return isCurrentDispatchCycle(taskId, dispatchToken, TASK_STATUS_FINALIZING);
    }

    private boolean isCurrentDispatchCycle(Long taskId, String dispatchToken, String requiredStatus) {
        if (StrUtil.isBlank(dispatchToken)) {
            return false;
        }
        try {
            LambdaQueryWrapper<RightHandExtractTask> query = Wrappers.lambdaQuery();
            query.select(RightHandExtractTask::getId);
            query.eq(RightHandExtractTask::getId, taskId);
            query.eq(RightHandExtractTask::getBillingTraceId, dispatchToken);
            if (StrUtil.isNotBlank(requiredStatus)) {
                query.eq(RightHandExtractTask::getStatus, requiredStatus);
            }
            query.last("LIMIT 1");
            return Objects.nonNull(
                    extractTaskService.list(query).stream().findFirst().orElse(null));
        } catch (Exception e) {
            log.error(Messages.get("log.consumer.asset_extract_consumer.100", taskId), e);
            return false;
        }
    }
}
