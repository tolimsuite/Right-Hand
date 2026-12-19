package cn.tolim.righthand.consumer;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.common.error.TaskErrorResult;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.notify.service.IWechatNotifyService;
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
        log.info("RocketMQ 消费并发已设置: consumeThreadMin={}, consumeThreadMax={}", min, max);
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
    private IWechatNotifyService wechatNotifyService;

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
        log.info("收到提取任务消息, bodyLen={}", StrUtil.length(messageBody));

        ExtractTaskMessage message;
        try {
            message = OBJECT_MAPPER.readValue(messageBody, ExtractTaskMessage.class);
            if (Objects.isNull(message) || Objects.isNull(message.getTaskId())) {
                throw new IllegalArgumentException("任务标识缺失");
            }
        } catch (Exception e) {
            log.error("反序列化提取任务消息失败, bodyLen={}", StrUtil.length(messageBody), e);
            throw new RuntimeException("消息格式错误", e);
        }

        Long taskId = message.getTaskId();
        Long userId = message.getUserId();

        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (Objects.isNull(task)) {
            log.warn("任务尚不可见或不存在，触发MQ重投: taskId={}", taskId);
            throw new RuntimeException("任务尚不可见或不存在: taskId=" + taskId);
        }
        if (Objects.isNull(task.getStatus())) {
            log.warn("任务status为null（事务未完全可见），触发MQ重投: taskId={}", taskId);
            throw new RuntimeException("任务尚未完全可见: taskId=" + taskId);
        }
        if (!Objects.equals(TASK_STATUS_PENDING, task.getStatus())) {
            log.info("跳过非PENDING任务: taskId={}, status={}", taskId, task.getStatus());
            releaseLogicalSlotIfTerminal(taskId);
            return;
        }
        String dispatchToken = taskQueueService.resolveMqConsumerDispatchToken(message);
        if (StrUtil.isBlank(dispatchToken)) {
            log.info("跳过过期或错周期MQ消息: taskId={}", taskId);
            return;
        }
        if (!taskQueueService.claimTaskForExecution(taskId, dispatchToken)) {
            log.info("任务已被领取或派发周期已变化，跳过重复消息: taskId={}", taskId);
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
            log.error("MQ 消费顶层兜底异常: taskId={}, userId={}", taskId, userId, outerEx);
            try {
                failTaskAndCloseBilling(
                        taskId,
                        dispatchToken,
                        "consumer 异常: " + outerEx.getClass().getSimpleName());
            } catch (Exception cleanupEx) {
                log.error("顶层兜底清理失败: taskId={}", taskId, cleanupEx);
            }
        } finally {
            try {
                assetExtractService.releaseTaskSlots(taskId, dispatchToken);
            } catch (Exception slotEx) {
                log.warn("释放并发名额异常(不影响业务): taskId={}", taskId, slotEx);
            }
            releaseLogicalSlotIfTerminal(taskId);
        }
    }

    private void releaseLogicalSlotIfTerminal(Long taskId) {
        try {
            RightHandExtractTask current = extractTaskService.selectRightHandExtractTaskById(taskId);
            batchTaskSlotService.releaseForTask(current);
        } catch (Exception ex) {
            log.warn("MQ批量任务释放逻辑槽异常: taskId={}, err={}", taskId, ex.getMessage());
        }
    }

    private void failTaskAndCloseBilling(Long taskId, String dispatchToken, String reason) {
        if (Objects.isNull(taskId) || StrUtil.isBlank(dispatchToken)) {
            log.warn("顶层兜底缺少周期令牌，跳过任务修改: taskId={}", taskId);
            return;
        }
        RightHandExtractTask task;
        try {
            task = extractTaskService.selectRightHandExtractTaskById(taskId);
        } catch (Exception ex) {
            log.error("兜底加载任务失败, taskId={}", taskId, ex);
            return;
        }
        if (Objects.isNull(task)) {
            log.info("兜底任务不存在，跳过: taskId={}", taskId);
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
            log.error("兜底标记 FAILED 失败, taskId={}", taskId, ex);
            return;
        }
        if (updated == 0) {
            log.info("兜底跳过，任务状态或派发周期已变化: taskId={}", taskId);
            return;
        }

        releaseTaskBusinessLocks(task, dispatchToken);

        if (Objects.nonNull(task.getUserId())) {
            try {
                boolean billingClosed = extractBillingService.settleOrRefundAfterExecutionFailure(
                        taskId, task.getUserId(), dispatchToken);
                if (!billingClosed) {
                    log.warn("兜底计费尚未收口，保留冻结等待补偿: taskId={}", taskId);
                }
            } catch (Exception ex) {
                log.error("兜底计费收口失败，保留冻结等待补偿: taskId={}", taskId, ex);
            }
        }

        RightHandExtractTask current = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (Objects.isNull(current) || !Objects.equals(dispatchToken, current.getBillingTraceId())) {
            log.info("兜底终态通知跳过，派发周期已变化: taskId={}", taskId);
            return;
        }
        try {
            cn.tolim.righthand.application.core.common.error.TaskErrorResult errorResult =
                    cn.tolim.righthand.application.core.common.error.ErrorNormalizer.normalize(
                            new RuntimeException(reason));
            sseManager.sendError(taskId, errorResult);
        } catch (Exception ex) {
            log.warn("兜底推送 SSE 终态失败(不影响清理): taskId={}", taskId, ex);
        }
        wechatNotifyService.notifyTaskTerminal(taskId);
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
            log.error("兜底释放 Redis 锁失败, taskId={}", task.getId(), ex);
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
                sseManager.sendCancelled(taskId, "用户取消");
                cleanupCancelledExtractTask(taskId, message.getProjectId(), message.getEpisodeId(), dispatchToken);
                lockReleased = true;
                try {
                    Map<String, Object> usageData = extractBillingService.aggregateTokenUsage(taskId);
                    log.info("MQ提取被取消，按实际用量结算: taskId={}, usageData={}", taskId, usageData);
                    extractBillingService.settleBilling(taskId, userId, usageData, dispatchToken);
                } catch (Exception billingEx) {
                    log.error("MQ取消结算失败（不影响业务结果）, taskId={}, userId={}", taskId, userId, billingEx);
                }
                log.info("MQ消费提取被取消: taskId={}, partialCount={}", taskId, results.size());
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
                log.info("MQ提取主任务结算前usageData: taskId={}, usageData={}", taskId, usageData);
                extractBillingService.settleBilling(taskId, userId, usageData, dispatchToken);
            } catch (Exception billingEx) {
                log.error("MQ消费提取结算失败（不影响业务结果）, taskId={}, userId={}", taskId, userId, billingEx);
            }

            log.info("MQ消费提取完成: taskId={}, count={}", taskId, results.size());
        } catch (cn.tolim.righthand.application.core.rps.exception.PartialExtractionException partialEx) {
            log.warn(
                    "MQ消费提取部分完成: taskId={}, partialCount={}",
                    taskId,
                    partialEx.getPartialAssets().size());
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
                wechatNotifyService.notifyTaskTerminal(taskId);
                assetExtractService.releaseExtractLockForTask(taskId, dispatchToken);
                lockReleased = true;
            } catch (Exception updateEx) {
                log.error("MQ消费部分完成状态更新异常: taskId={}", taskId, updateEx);
            }
            try {
                Map<String, Object> usageData = extractBillingService.aggregateTokenUsage(taskId);
                log.info("MQ提取部分完成结算: taskId={}, usageData={}", taskId, usageData);
                extractBillingService.settleBilling(taskId, userId, usageData, dispatchToken);
            } catch (Exception billingEx) {
                log.error("MQ消费部分完成结算失败: taskId={}, userId={}", taskId, userId, billingEx);
            }
            sseManager.sendPartialFailed(
                    taskId,
                    partialEx.getPartialAssets(),
                    "提取部分完成，可继续生成（已提取" + partialEx.getPartialAssets().size() + "个资产）");
        } catch (Exception e) {
            log.error("MQ消费提取失败: taskId={}, userId={}", taskId, userId, e);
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
                    log.warn("MQ消费失败计费尚未收口，保留冻结等待补偿: taskId={}", taskId);
                }
            } catch (Exception billingEx) {
                log.error("MQ消费失败后计费收口异常，保留冻结等待补偿: taskId={}, userId={}", taskId, userId, billingEx);
            }
            sseManager.sendError(taskId, errorResult);
        } finally {
            if (!lockReleased && isCurrentDispatchCycle(taskId, dispatchToken)) {
                try {
                    assetExtractService.releaseExtractLockForTask(taskId, dispatchToken);
                } catch (Exception lockEx) {
                    log.error(
                            "MQ消费finally兜底释放extract锁异常, taskId={}, projectId={}, episodeId={}",
                            taskId,
                            message.getProjectId(),
                            message.getEpisodeId(),
                            lockEx);
                }
            }
        }
    }

    private void cleanupCancelledExtractTask(Long taskId, Long projectId, Long episodeId, String expectedTraceId) {
        try {
            assetExtractService.releaseExtractLockForTask(taskId, expectedTraceId);
        } catch (Exception e) {
            log.warn("MQ取消后释放extract锁异常: taskId={}, projectId={}, episodeId={}", taskId, projectId, episodeId, e);
        }
        try {
            assetExtractService.clearCancelFlag(taskId, expectedTraceId);
        } catch (Exception e) {
            log.warn("MQ取消后清除cancelFlag异常: taskId={}", taskId, e);
        }
    }

    private void handleFormGenerateBatch(Long taskId, Long userId, String dispatchToken) {
        sseManager.sendStepProgress(taskId, "form_generate", 5, "init", "初始化批量形态生成...", 0, 1);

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
                    sseManager.sendCancelled(taskId, "剩余任务已取消");
                    log.info("MQ批量形态生成被取消(有剩余项被跳过): taskId={}", taskId);
                    return;
                }
                log.info("MQ批量形态生成: 全部项目已处理完毕，按实际结果结算: taskId={}", taskId);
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
                        log.warn("MQ批量形态生成全部失败计费尚未收口，保留冻结等待补偿: taskId={}", taskId);
                    }
                } catch (Exception billingEx) {
                    log.error("MQ批量形态生成全部失败计费收口异常: taskId={}", taskId, billingEx);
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
                    sseManager.sendPartialFailed(taskId, resultObj, "部分形态生成失败，可续生");
                } catch (Exception ex) {
                    sseManager.sendPartialFailed(taskId, resultJson, "部分形态生成失败，可续生");
                }
                log.info("MQ批量形态生成部分失败: taskId={}", taskId);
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
            log.info("MQ批量形态生成完成: taskId={}", taskId);
        } catch (BatchTaskExecutionRejectedException rejected) {
            closeSubmissionRejectedTask(taskId, userId, dispatchToken, TASK_TYPE_FORM_GENERATE_BATCH);
        } catch (Exception e) {
            log.error("MQ批量形态生成失败: taskId={}, userId={}", taskId, userId, e);
            cn.tolim.righthand.application.core.common.error.TaskErrorResult batchFormError =
                    cn.tolim.righthand.application.core.common.error.ErrorNormalizer.normalize(e);
            if (!updateTaskInNewTransaction(taskId, TASK_STATUS_FAILED, batchFormError, userId, dispatchToken)) {
                return;
            }
            try {
                boolean billingClosed =
                        extractBillingService.settleOrRefundAfterExecutionFailure(taskId, userId, dispatchToken);
                if (!billingClosed) {
                    log.warn("MQ批量形态生成异常计费尚未收口，保留冻结等待补偿: taskId={}", taskId);
                }
            } catch (Exception billingEx) {
                log.error("MQ批量形态生成异常计费收口失败: taskId={}", taskId, billingEx);
            }
            assetExtractService.releaseBatchFormLocks(taskId, TASK_TYPE_FORM_GENERATE_BATCH, dispatchToken);
            sseManager.sendError(taskId, batchFormError);
        }
    }

    private void handleFormImageBatch(Long taskId, Long userId, String dispatchToken) {
        sseManager.sendStepProgress(taskId, "form_image_gen", 5, "init", "初始化批量形态图生成...", 0, 1);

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
                    sseManager.sendCancelled(taskId, "剩余任务已取消");
                    log.info("MQ批量形态图生成被取消(有剩余项被跳过): taskId={}", taskId);
                    return;
                }
                log.info("MQ批量形态图生成: 取消标记已清除，全部项目已处理完毕，按成功结算: taskId={}", taskId);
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
                log.error("MQ批量形态图生成全部失败: taskId={}", taskId);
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
                    sseManager.sendPartialFailed(taskId, resultObj, "部分形态图生成失败，可续生");
                } catch (Exception ex) {
                    sseManager.sendPartialFailed(taskId, resultJson, "部分形态图生成失败，可续生");
                }
                log.info("MQ批量形态图生成部分失败: taskId={}", taskId);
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
            log.info("MQ批量形态图生成完成: taskId={}", taskId);
        } catch (BatchTaskExecutionRejectedException rejected) {
            closeSubmissionRejectedTask(taskId, userId, dispatchToken, TASK_TYPE_FORM_IMAGE_BATCH);
        } catch (Exception e) {
            log.error("MQ批量形态图生成失败: taskId={}, userId={}", taskId, userId, e);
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
        sseManager.sendStepProgress(taskId, "form_card_image_gen", 5, "init", "初始化批量角色设定卡生成...", 0, 1);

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
                    sseManager.sendCancelled(taskId, "剩余任务已取消");
                    log.info("MQ批量设定卡生成被取消(有剩余项被跳过): taskId={}", taskId);
                    return;
                }
                log.info("MQ批量设定卡生成: 取消标记已清除，全部项目已处理完毕，按成功结算: taskId={}", taskId);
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
                    sseManager.sendPartialFailed(taskId, resultObj, "部分设定卡生成失败，可续生");
                } catch (Exception ex) {
                    sseManager.sendPartialFailed(taskId, resultJson, "部分设定卡生成失败，可续生");
                }
                log.info("MQ批量设定卡生成部分失败: taskId={}", taskId);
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
            log.info("MQ批量设定卡生成完成: taskId={}", taskId);
        } catch (BatchTaskExecutionRejectedException rejected) {
            closeSubmissionRejectedTask(taskId, userId, dispatchToken, TASK_TYPE_FORM_CARD_IMAGE_BATCH);
        } catch (Exception e) {
            log.error("MQ批量设定卡生成失败: taskId={}, userId={}", taskId, userId, e);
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
                log.warn("MQ图片批量父周期尚未收口: taskId={}, taskType={}", taskId, taskType);
            }
        } catch (Exception billingEx) {
            log.error("MQ图片批量父周期收口失败: taskId={}, taskType={}", taskId, taskType, billingEx);
        }
    }

    private void handleStoryboardScriptBatch(Long taskId, Long userId, String dispatchToken) {
        sseManager.sendStepProgress(taskId, "storyboard_script", 5, "init", "初始化分镜脚本批量生成...", 0, 1);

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
                    sseManager.sendCancelled(taskId, "剩余剧本片段已取消");
                    log.info("MQ分镜脚本批量被取消: taskId={}", taskId);
                    return;
                }
                log.info("MQ分镜脚本批量: 取消标记已清除，全部场景已处理完毕: taskId={}", taskId);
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
                    sseManager.sendPartialFailed(taskId, resultObj, "部分片段生成失败，可续生");
                } catch (Exception ex) {
                    sseManager.sendPartialFailed(taskId, resultJson, "部分片段生成失败，可续生");
                }
                log.info("MQ分镜脚本批量部分失败: taskId={}", taskId);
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
            log.info("MQ分镜脚本批量完成: taskId={}", taskId);
        } catch (BatchTaskExecutionRejectedException rejected) {
            closeSubmissionRejectedTask(taskId, userId, dispatchToken, TASK_TYPE_STORYBOARD_SCRIPT_BATCH);
        } catch (Exception e) {
            log.error("MQ分镜脚本批量失败: taskId={}, userId={}", taskId, userId, e);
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
        sseManager.sendStepProgress(taskId, "storyboard_image_prompt", 5, "init", "初始化分镜图脚本批量生成...", 0, 1);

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
                    sseManager.sendCancelled(taskId, "剩余镜头已取消");
                    log.info("MQ分镜图脚本批量被取消: taskId={}", taskId);
                    return;
                }
                log.info("MQ分镜图脚本批量: 取消标记已清除，全部镜头已处理完毕: taskId={}", taskId);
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
                            taskId, resultObj, "部分镜头生成失败，可续生", chain.getChildTaskIds(), chain.getChildTaskType());
                } catch (Exception ex) {
                    sseManager.sendPartialFailed(
                            taskId, resultJson, "部分镜头生成失败，可续生", chain.getChildTaskIds(), chain.getChildTaskType());
                }
                log.info("MQ分镜图脚本批量部分失败: taskId={}", taskId);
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
                String terminalMessage = chainTerminalMessage(chain, "出图提交失败");
                try {
                    Object resultObj = OBJECT_MAPPER.readValue(resultJson, Map.class);
                    sseManager.sendPartialFailed(
                            taskId, resultObj, terminalMessage, chain.getChildTaskIds(), chain.getChildTaskType());
                } catch (Exception e) {
                    sseManager.sendPartialFailed(
                            taskId, resultJson, terminalMessage, chain.getChildTaskIds(), chain.getChildTaskType());
                }
                log.warn("MQ分镜图提示词批量完成但自动出图提交失败: taskId={}, message={}", taskId, terminalMessage);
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
            log.info("MQ分镜图脚本批量完成: taskId={}", taskId);
        } catch (BatchTaskExecutionRejectedException rejected) {
            closeSubmissionRejectedTask(taskId, userId, dispatchToken, TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH);
        } catch (Exception e) {
            log.error("MQ分镜图脚本批量失败: taskId={}, userId={}", taskId, userId, e);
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
        sseManager.sendStepProgress(taskId, "storyboard_video_prompt", 5, "init", "初始化视频提示词批量生成...", 0, 1);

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
                    sseManager.sendCancelled(taskId, "剩余镜头已取消");
                    log.info("MQ视频提示词批量被取消: taskId={}", taskId);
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
                            "部分镜头生成失败，可续生",
                            chain.getChildTaskIds(),
                            chain.getChildTaskType());
                } catch (Exception ex) {
                    sseManager.sendPartialFailed(
                            taskId, resultJson, "部分镜头生成失败，可续生", chain.getChildTaskIds(), chain.getChildTaskType());
                }
                log.info("MQ视频提示词批量部分失败: taskId={}", taskId);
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
                String terminalMessage = chainTerminalMessage(chain, "视频提交失败");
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
                log.warn("MQ视频提示词批量完成但自动出片提交失败: taskId={}, message={}", taskId, terminalMessage);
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
            log.info("MQ视频提示词批量完成: taskId={}", taskId);
        } catch (BatchTaskExecutionRejectedException rejected) {
            closeSubmissionRejectedTask(taskId, userId, dispatchToken, TASK_TYPE_STORYBOARD_VIDEO_PROMPT_BATCH);
        } catch (Exception e) {
            log.error("MQ视频提示词批量失败: taskId={}, userId={}", taskId, userId, e);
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
            log.warn("分镜图脚本任务结果解析失败（按无失败项处理）: err={}", e.getMessage());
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
            log.warn("追加链式子任务信息异常: err={}", e.getMessage());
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
            result.put("chainMessage", chainTerminalMessage(chain, "提交失败"));
            if (StrUtil.isNotBlank(chain.getChildTaskType())) {
                result.put("chainChildTaskType", chain.getChildTaskType());
            }
            if (CollectionUtil.isNotEmpty(chain.getChildTaskIds())) {
                result.put("chainChildTaskId", chain.getChildTaskId());
                result.put("chainChildTaskIds", chain.getChildTaskIds());
            }
            return OBJECT_MAPPER.writeValueAsString(result);
        } catch (Exception e) {
            log.warn("追加链式任务失败原因异常: err={}", e.getMessage());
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
            log.error("更新部分失败缺少周期令牌: taskId={}", taskId);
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
            wechatNotifyService.notifyTaskTerminal(taskId);
            return true;
        }
        log.info("部分失败终态CAS未命中: taskId={}", taskId);
        return false;
    }

    private boolean updateTaskFailedWithResult(
            Long taskId, String resultJson, String errorMessage, String dispatchToken) {
        if (StrUtil.isBlank(dispatchToken)) {
            log.error("更新失败缺少周期令牌: taskId={}", taskId);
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
            wechatNotifyService.notifyTaskTerminal(taskId);
            return true;
        }
        log.info("失败终态CAS未命中: taskId={}", taskId);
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
            wechatNotifyService.notifyTaskTerminal(taskId);
            return true;
        }
        log.info("分镜脚本部分失败终态CAS未命中: taskId={}", taskId);
        return false;
    }

    private boolean updateTaskSuccessWithResult(Long taskId, String resultJson, String dispatchToken) {
        if (StrUtil.isBlank(dispatchToken)) {
            log.error("更新成功缺少周期令牌: taskId={}", taskId);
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
            wechatNotifyService.notifyTaskTerminal(taskId);
            return true;
        }
        log.info("成功终态CAS未命中: taskId={}", taskId);
        return false;
    }

    private boolean updateTaskCancelledWithResult(Long taskId, String resultJson, String dispatchToken) {
        if (StrUtil.isBlank(dispatchToken)) {
            log.error("更新取消缺少周期令牌: taskId={}", taskId);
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
            log.info("取消终态CAS未命中: taskId={}", taskId);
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
                log.warn("MQ停止任务计费尚未收敛，保留补偿: taskId={}, type={}", taskId, taskType);
            }
        } catch (Exception billingEx) {
            log.error("MQ停止任务计费收口异常: taskId={}, type={}", taskId, taskType, billingEx);
        }
        assetExtractService.releaseBatchFormLocks(taskId, taskType, dispatchToken);
        sseManager.sendCancelled(taskId, "用户取消");
        log.info("MQ批量任务在提交周期内取消: taskId={}, type={}", taskId, taskType);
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
            log.warn("解析批量结果JSON失败，默认按有跳过项处理: {}", e.getMessage());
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
            sseManager.sendCancelled(taskId, "用户取消");
            assetExtractService.clearCancelFlag(taskId, dispatchToken);
            try {
                redisCache.deleteObject(lockKey);
            } catch (Exception ignored) {
            }
            log.info("MQ高清任务执行前检测到取消: taskId={}", taskId);
            return;
        }

        sseManager.sendStepProgress(taskId, "image_upscale", 20, "image_gen", "正在进行图片高清处理...", 1, 1);

        try {
            Map<String, Object> result = rpsFormImageBusinessService.doUpscaleImage(taskId, userId);

            if (assetExtractService.isTaskCancelled(taskId)) {
                String resultJson = OBJECT_MAPPER.writeValueAsString(result);
                if (!updateTaskCancelledWithResult(taskId, resultJson, dispatchToken)) {
                    return;
                }
                sseManager.sendCancelled(taskId, "用户取消");
                assetExtractService.clearCancelFlag(taskId, dispatchToken);
                log.info("MQ高清任务执行后检测到取消(resultData已保留): taskId={}, resultLen={}", taskId, StrUtil.length(resultJson));
                return;
            }

            if (!updateTaskSuccess(taskId, 1, OBJECT_MAPPER.writeValueAsString(result), dispatchToken)) {
                return;
            }
            sseManager.sendComplete(taskId, result);

            log.info("MQ消费高清完成: taskId={}, imageId={}", taskId, result.get("imageId"));
        } catch (Exception e) {
            log.error("MQ消费高清失败: taskId={}, userId={}", taskId, userId, e);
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
                log.warn("释放高清防重锁失败: taskId={}, lockKey={}", taskId, lockKey, lockEx);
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
            log.warn("解析高清任务imageId失败: taskId={}", taskId, e);
            return null;
        }
    }

    private boolean updateTaskInNewTransaction(
            Long taskId, String status, String errorMessage, Long userId, String dispatchToken) {
        if (StrUtil.isBlank(dispatchToken)) {
            log.error("更新任务状态缺少周期令牌: taskId={}", taskId);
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
        if (Boolean.TRUE.equals(updated) && TASK_STATUS_FAILED.equals(status)) {
            wechatNotifyService.notifyTaskTerminal(taskId);
        }
        if (!Boolean.TRUE.equals(updated)) {
            log.info("任务终态CAS未命中: taskId={}, targetStatus={}", taskId, status);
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
            log.error("更新成功缺少周期令牌: taskId={}", taskId);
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
            wechatNotifyService.notifyTaskTerminal(taskId);
            return true;
        }
        log.info("成功终态CAS未命中: taskId={}", taskId);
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
            log.info("任务终结权CAS未命中: taskId={}", taskId);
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
            return Objects.nonNull(extractTaskService.getOne(query, false));
        } catch (Exception e) {
            log.error("校验任务派发周期失败: taskId={}", taskId, e);
            return false;
        }
    }
}
