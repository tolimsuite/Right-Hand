package cn.tolim.righthand.application.core.rps.queue;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.billing.service.IAccountUpdateService;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboardBatch;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboardShotGroupPlan;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskService;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardBatchService;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardShotGroupPlanService;
import cn.tolim.righthand.application.core.rps.helper.StoryboardResumeBillingExecutor;
import cn.tolim.righthand.application.core.rps.service.IExtractBillingService;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class StoryboardScriptRestartRecovery implements BatchTaskRestartRecovery {
    public static final String TASK_TYPE_STORYBOARD_SCRIPT_BATCH = "storyboard_script_batch";

    private static final String DEL_FLAG_NORMAL = "0";

    private static final String BATCH_STATUS_PENDING = "PENDING";
    private static final String BATCH_STATUS_PROCESSING = "PROCESSING";
    private static final String BATCH_STATUS_SUCCEEDED = "SUCCEEDED";
    private static final String BATCH_STATUS_FAILED = "FAILED";
    private static final String BATCH_STATUS_CANCELLED = "CANCELLED";

    private static final String BILLING_STATUS_FROZEN = "FROZEN";

    private static final String TASK_STATUS_FAILED = "FAILED";
    private static final String TASK_STATUS_PARTIAL_FAILED = "PARTIAL_FAILED";
    private static final String TASK_STATUS_RECOVERING = "RECOVERING";

    private static final String BIZ_TYPE_CREATE = "create";

    private static final String RESUME_MARKER_PREFIX = "RESUME_TRACE:";

    @Autowired
    private IRightHandExtractTaskService extractTaskService;

    @Autowired
    private IRightHandStoryboardBatchService storyboardBatchService;

    @Autowired
    private IRightHandStoryboardShotGroupPlanService shotGroupPlanService;

    @Autowired
    private IExtractBillingService extractBillingService;

    @Autowired
    private IAccountUpdateService accountUpdateService;

    public boolean supports(String taskType) {
        return TASK_TYPE_STORYBOARD_SCRIPT_BATCH.equals(taskType);
    }

    @Override
    public boolean recover(Long taskId) {
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (Objects.isNull(task) || !TASK_TYPE_STORYBOARD_SCRIPT_BATCH.equals(task.getTaskType())) {
            return false;
        }
        Long userId = task.getUserId();

        if (!TASK_STATUS_RECOVERING.equals(task.getStatus())) {
            LambdaUpdateWrapper<RightHandExtractTask> claim = Wrappers.lambdaUpdate();
            claim.eq(RightHandExtractTask::getId, taskId);
            claim.eq(RightHandExtractTask::getStatus, task.getStatus());
            if (StrUtil.isBlank(task.getBillingTraceId())) {
                claim.isNull(RightHandExtractTask::getBillingTraceId);
            } else {
                claim.eq(RightHandExtractTask::getBillingTraceId, task.getBillingTraceId());
            }
            claim.set(RightHandExtractTask::getStatus, TASK_STATUS_RECOVERING);
            claim.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            if (!extractTaskService.update(claim)) {
                return false;
            }
            task.setStatus(TASK_STATUS_RECOVERING);
        }

        List<RightHandStoryboardBatch> allBatches =
                storyboardBatchService.list(Wrappers.<RightHandStoryboardBatch>lambdaQuery()
                        .eq(RightHandStoryboardBatch::getParentTaskId, taskId)
                        .eq(RightHandStoryboardBatch::getDelFlag, DEL_FLAG_NORMAL));

        List<RightHandStoryboardBatch> inflightBatches = allBatches.stream()
                .filter(b -> BATCH_STATUS_PENDING.equalsIgnoreCase(b.getStatus())
                        || BATCH_STATUS_PROCESSING.equalsIgnoreCase(b.getStatus()))
                .collect(Collectors.toList());
        for (RightHandStoryboardBatch b : inflightBatches) {
            b.setStatus(BATCH_STATUS_FAILED);
            LambdaUpdateWrapper<RightHandStoryboardBatch> upd = Wrappers.lambdaUpdate();
            upd.eq(RightHandStoryboardBatch::getId, b.getId());
            upd.set(RightHandStoryboardBatch::getStatus, BATCH_STATUS_FAILED);
            upd.set(RightHandStoryboardBatch::getBillingStatus, BILLING_STATUS_FROZEN);
            upd.set(RightHandStoryboardBatch::getErrorMessage, "服务重启中断");
            upd.set(RightHandStoryboardBatch::getUpdateTime, DateUtils.getNowDate());
            storyboardBatchService.update(upd);
            if (Objects.nonNull(b.getShotGroupPlanId())) {
                LambdaUpdateWrapper<RightHandStoryboardShotGroupPlan> planUpd = Wrappers.lambdaUpdate();
                planUpd.eq(RightHandStoryboardShotGroupPlan::getId, b.getShotGroupPlanId());
                planUpd.set(RightHandStoryboardShotGroupPlan::getStatus, BATCH_STATUS_FAILED);
                planUpd.set(RightHandStoryboardShotGroupPlan::getErrorMsg, "服务重启中断");
                planUpd.set(RightHandStoryboardShotGroupPlan::getUpdateTime, DateUtils.getNowDate());
                shotGroupPlanService.update(planUpd);
            }
        }

        if (CollectionUtil.isEmpty(allBatches)) {
            LambdaUpdateWrapper<RightHandStoryboardShotGroupPlan> danglingPlanUpd = Wrappers.lambdaUpdate();
            danglingPlanUpd.eq(RightHandStoryboardShotGroupPlan::getTaskId, taskId);
            danglingPlanUpd.eq(RightHandStoryboardShotGroupPlan::getDelFlag, DEL_FLAG_NORMAL);
            danglingPlanUpd.in(
                    RightHandStoryboardShotGroupPlan::getStatus, BATCH_STATUS_PENDING, BATCH_STATUS_PROCESSING);
            danglingPlanUpd.set(RightHandStoryboardShotGroupPlan::getStatus, BATCH_STATUS_FAILED);
            danglingPlanUpd.set(RightHandStoryboardShotGroupPlan::getErrorMsg, "服务重启中断");
            danglingPlanUpd.set(RightHandStoryboardShotGroupPlan::getUpdateTime, DateUtils.getNowDate());
            shotGroupPlanService.update(danglingPlanUpd);
        }

        long succeededCount = allBatches.stream()
                .filter(b -> BATCH_STATUS_SUCCEEDED.equalsIgnoreCase(b.getStatus()))
                .count();

        boolean isResume =
                StrUtil.isNotBlank(task.getRemark()) && task.getRemark().startsWith(RESUME_MARKER_PREFIX);

        boolean billingSucceeded = false;
        try {
            if (isResume) {
                billingSucceeded = settleResumeRound(taskId, userId, task.getRemark(), allBatches);
            } else {
                billingSucceeded = extractBillingService.refundBilling(taskId, userId, task.getBillingTraceId());
            }
        } catch (Exception billingEx) {
            log.error(
                    Messages.get("log.application_core.rps.queue.storyboard_script_restart_recovery.1", taskId),
                    billingEx);
        }
        if (billingSucceeded && !isResume) {
            markAllBatchesRefunded(allBatches);
        }

        LambdaUpdateWrapper<RightHandExtractTask> taskUpd = Wrappers.lambdaUpdate();
        taskUpd.eq(RightHandExtractTask::getId, taskId);
        taskUpd.eq(RightHandExtractTask::getStatus, TASK_STATUS_RECOVERING);
        if (StrUtil.isBlank(task.getBillingTraceId())) {
            taskUpd.isNull(RightHandExtractTask::getBillingTraceId);
        } else {
            taskUpd.eq(RightHandExtractTask::getBillingTraceId, task.getBillingTraceId());
        }
        if (succeededCount > 0) {
            taskUpd.set(RightHandExtractTask::getStatus, TASK_STATUS_PARTIAL_FAILED);
            taskUpd.set(RightHandExtractTask::getErrorMessage, billingSucceeded ? "服务重启中断，部分已完成，可继续生成" : "服务重启中断，计费处理中")
                    .set(
                            RightHandExtractTask::getErrorDetailJson,
                            TaskErrorSnapshot.fromMessage(
                                    billingSucceeded
                                            ? Messages.get(
                                                    "error.application_core.rps.queue.storyboard_image_prompt_restart_recovery.1")
                                            : Messages.get(
                                                    "error.application_core.rps.queue.storyboard_script_restart_recovery.1")));
        } else {
            taskUpd.set(RightHandExtractTask::getStatus, TASK_STATUS_FAILED);
            taskUpd.set(RightHandExtractTask::getErrorMessage, billingSucceeded ? "服务重启中断，已退回" : "服务重启中断，计费处理中")
                    .set(
                            RightHandExtractTask::getErrorDetailJson,
                            TaskErrorSnapshot.fromMessage(
                                    billingSucceeded
                                            ? Messages.get(
                                                    "error.application_core.rps.queue.storyboard_image_prompt_restart_recovery.2")
                                            : Messages.get(
                                                    "error.application_core.rps.queue.storyboard_script_restart_recovery.1")));
        }
        if (billingSucceeded && isResume) {
            taskUpd.set(RightHandExtractTask::getRemark, null);
        }
        taskUpd.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        boolean updated = extractTaskService.update(taskUpd);

        log.warn(Messages.get(
                "log.application_core.rps.queue.storyboard_script_restart_recovery.2",
                taskId,
                inflightBatches.size(),
                succeededCount,
                isResume));
        return updated;
    }

    private boolean settleResumeRound(
            Long taskId, Long userId, String marker, List<RightHandStoryboardBatch> allBatches) {
        StoryboardResumeBillingExecutor.ResumeMarker resumeMarker;
        try {
            resumeMarker = StoryboardResumeBillingExecutor.parseMarker(marker);
        } catch (Exception e) {
            log.error(
                    Messages.get("log.application_core.rps.queue.storyboard_script_restart_recovery.3", taskId, marker),
                    e);
            return false;
        }
        List<RightHandStoryboardBatch> thisRound = allBatches.stream()
                .filter(b -> Objects.equals(b.getRetryRound(), resumeMarker.retryRound()))
                .collect(Collectors.toList());

        BigDecimal succeededAmount = BigDecimal.ZERO;
        for (RightHandStoryboardBatch b : thisRound) {
            BigDecimal amt = Objects.isNull(b.getFrozenAmount()) ? BigDecimal.ZERO : b.getFrozenAmount();
            if (BATCH_STATUS_SUCCEEDED.equalsIgnoreCase(b.getStatus())) {
                succeededAmount = succeededAmount.add(amt);
            }
        }
        BigDecimal unsuccessAmount =
                resumeMarker.frozenAmount().subtract(succeededAmount).max(BigDecimal.ZERO);

        BigDecimal finalSucceededAmount = succeededAmount;
        StoryboardResumeBillingExecutor.BillingResult result = StoryboardResumeBillingExecutor.execute(
                () -> {
                    if (finalSucceededAmount.compareTo(BigDecimal.ZERO) > 0) {
                        accountUpdateService.settle(
                                userId, finalSucceededAmount, resumeMarker.traceId(), BIZ_TYPE_CREATE, "分镜脚本续生结算");
                    }
                },
                () -> {
                    if (unsuccessAmount.compareTo(BigDecimal.ZERO) > 0) {
                        accountUpdateService.refund(
                                userId, unsuccessAmount, resumeMarker.traceId(), BIZ_TYPE_CREATE, "分镜脚本续生退款");
                    }
                });
        if (!result.succeeded()) {
            log.error(
                    Messages.get(
                            "log.application_core.rps.queue.storyboard_script_restart_recovery.4",
                            taskId,
                            resumeMarker.traceId()),
                    result.error());
            return false;
        }
        markResumeRoundBillingTerminal(thisRound);
        log.info(Messages.get(
                "log.application_core.rps.queue.storyboard_script_restart_recovery.5",
                taskId,
                resumeMarker.traceId(),
                resumeMarker.retryRound(),
                succeededAmount,
                unsuccessAmount));
        return true;
    }

    private void markResumeRoundBillingTerminal(List<RightHandStoryboardBatch> batches) {
        for (RightHandStoryboardBatch batch : batches) {
            LambdaUpdateWrapper<RightHandStoryboardBatch> update = Wrappers.lambdaUpdate();
            update.eq(RightHandStoryboardBatch::getId, batch.getId());
            update.set(
                    RightHandStoryboardBatch::getBillingStatus,
                    StoryboardResumeBillingExecutor.terminalBatchBillingStatus(
                            false, BATCH_STATUS_SUCCEEDED.equalsIgnoreCase(batch.getStatus())));
            update.set(RightHandStoryboardBatch::getUpdateTime, DateUtils.getNowDate());
            storyboardBatchService.update(update);
        }
    }

    private void markAllBatchesRefunded(List<RightHandStoryboardBatch> batches) {
        for (RightHandStoryboardBatch batch : batches) {
            LambdaUpdateWrapper<RightHandStoryboardBatch> update = Wrappers.lambdaUpdate();
            update.eq(RightHandStoryboardBatch::getId, batch.getId());
            update.set(
                    RightHandStoryboardBatch::getBillingStatus,
                    StoryboardResumeBillingExecutor.terminalBatchBillingStatus(
                            true, BATCH_STATUS_SUCCEEDED.equalsIgnoreCase(batch.getStatus())));
            update.set(RightHandStoryboardBatch::getUpdateTime, DateUtils.getNowDate());
            storyboardBatchService.update(update);
        }
    }
}
