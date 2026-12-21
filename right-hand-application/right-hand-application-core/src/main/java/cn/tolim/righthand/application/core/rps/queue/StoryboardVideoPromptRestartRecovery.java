package cn.tolim.righthand.application.core.rps.queue;

import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskService;
import cn.tolim.righthand.application.core.rps.service.IExtractBillingService;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class StoryboardVideoPromptRestartRecovery implements BatchTaskRestartRecovery {
    private static final String TASK_TYPE = "storyboard_video_prompt_batch";
    private static final String BIZ_TASK_TYPE = "storyboard_video_prompt";

    private static final String MEDIA_STATUS_SUCCEEDED = "SUCCEEDED";
    private static final String TASK_STATUS_FAILED = "FAILED";
    private static final String TASK_STATUS_PARTIAL_FAILED = "PARTIAL_FAILED";
    private static final String TASK_STATUS_RECOVERING = "RECOVERING";

    @Autowired
    private IRightHandExtractTaskService extractTaskService;

    @Autowired
    private RightHandMediaTaskMapper rightHandMediaTaskMapper;

    @Autowired
    private IExtractBillingService extractBillingService;

    @Override
    public boolean supports(String taskType) {
        return TASK_TYPE.equals(taskType);
    }

    @Override
    public boolean recover(Long taskId) {
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (Objects.isNull(task) || !TASK_TYPE.equals(task.getTaskType())) {
            return false;
        }
        Long userId = task.getUserId();

        if (!TASK_STATUS_RECOVERING.equals(task.getStatus())) {
            LambdaUpdateWrapper<RightHandExtractTask> claim = Wrappers.lambdaUpdate();
            claim.eq(RightHandExtractTask::getId, taskId);
            claim.eq(RightHandExtractTask::getStatus, task.getStatus());
            claim.eq(RightHandExtractTask::getBillingTraceId, task.getBillingTraceId());
            claim.set(RightHandExtractTask::getStatus, TASK_STATUS_RECOVERING);
            claim.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            if (!extractTaskService.update(claim)) {
                return false;
            }
            task.setStatus(TASK_STATUS_RECOVERING);
        }

        boolean produced = hasSucceededSubTask(taskId);
        boolean refunded = false;
        try {
            refunded = extractBillingService.refundBilling(taskId, userId, task.getBillingTraceId());
        } catch (Exception billingEx) {
            log.error(
                    Messages.get("log.application_core.rps.queue.storyboard_video_prompt_restart_recovery.1", taskId),
                    billingEx);
        }
        if (!refunded) {
            return false;
        }

        boolean partialFailed = produced;
        LambdaUpdateWrapper<RightHandExtractTask> taskUpd = Wrappers.lambdaUpdate();
        taskUpd.eq(RightHandExtractTask::getId, taskId);
        taskUpd.eq(RightHandExtractTask::getStatus, TASK_STATUS_RECOVERING);
        taskUpd.eq(RightHandExtractTask::getBillingTraceId, task.getBillingTraceId());
        if (partialFailed) {
            taskUpd.set(RightHandExtractTask::getStatus, TASK_STATUS_PARTIAL_FAILED);
            taskUpd.set(RightHandExtractTask::getErrorMessage, "服务重启中断，部分已完成，可继续生成")
                    .set(
                            RightHandExtractTask::getErrorDetailJson,
                            TaskErrorSnapshot.fromMessage(Messages.get(
                                    "error.application_core.rps.queue.storyboard_image_prompt_restart_recovery.1")));
        } else {
            taskUpd.set(RightHandExtractTask::getStatus, TASK_STATUS_FAILED);
            taskUpd.set(RightHandExtractTask::getErrorMessage, "服务重启中断，已退回")
                    .set(
                            RightHandExtractTask::getErrorDetailJson,
                            TaskErrorSnapshot.fromMessage(Messages.get(
                                    "error.application_core.rps.queue.storyboard_image_prompt_restart_recovery.2")));
        }
        taskUpd.set(RightHandExtractTask::getRemark, null);
        taskUpd.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        boolean updated = extractTaskService.update(taskUpd);

        log.warn(Messages.get(
                "log.application_core.rps.queue.storyboard_video_prompt_restart_recovery.2",
                taskId,
                produced,
                updated,
                partialFailed ? TASK_STATUS_PARTIAL_FAILED : TASK_STATUS_FAILED));
        return updated;
    }

    private boolean hasSucceededSubTask(Long taskId) {
        Long cnt = rightHandMediaTaskMapper.selectCount(Wrappers.<RightHandMediaTask>lambdaQuery()
                .eq(RightHandMediaTask::getBizTaskId, taskId)
                .eq(RightHandMediaTask::getBizTaskType, BIZ_TASK_TYPE)
                .eq(RightHandMediaTask::getStatus, MEDIA_STATUS_SUCCEEDED));
        return cnt != null && cnt > 0;
    }
}
