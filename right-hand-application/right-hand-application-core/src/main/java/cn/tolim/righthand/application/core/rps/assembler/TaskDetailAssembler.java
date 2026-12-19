package cn.tolim.righthand.application.core.rps.assembler;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.common.error.RefundStatusMapper;
import cn.tolim.righthand.application.core.common.error.TaskErrorResult;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.rps.dto.TaskDetailVO;
import java.text.SimpleDateFormat;
import java.util.Objects;

public class TaskDetailAssembler {

    private static final String DATE_FORMAT = "yyyy-MM-dd HH:mm:ss";

    public static TaskDetailVO toDetailVO(RightHandExtractTask task) {
        SimpleDateFormat sdf = new SimpleDateFormat(DATE_FORMAT);

        String errorCode = null;
        String errorType = null;
        String errorSource = null;
        Boolean retryable = null;
        String userMessage = task.getErrorMessage();

        if (StrUtil.isNotBlank(task.getErrorMessage()) || StrUtil.isNotBlank(task.getErrorDetailJson())) {
            TaskErrorResult normalized = TaskErrorSnapshot.fromTask(task);
            errorCode = normalized.getErrorCode();
            errorType = normalized.getErrorType();
            errorSource = normalized.getErrorSource();
            retryable = normalized.isRetryable();
            userMessage = normalized.getUserMessage();
        }

        String refundStatus = RefundStatusMapper.resolveWithFrozen(
                task.getStatus(),
                task.getBillingStatus(),
                Objects.nonNull(task.getFrozenAmount())
                        && task.getFrozenAmount().signum() > 0);

        return TaskDetailVO.builder()
                .taskId(task.getId())
                .projectId(task.getProjectId())
                .episodeId(task.getEpisodeId())
                .taskType(task.getTaskType())
                .status(task.getStatus())
                .inputSnapshot(task.getInputSnapshot())
                .resultData(task.getResultData())
                .errorMessage(userMessage)
                .errorCode(errorCode)
                .errorType(errorType)
                .errorSource(errorSource)
                .retryable(retryable)
                .billingStatus(task.getBillingStatus())
                .refundStatus(refundStatus)
                .totalCount(task.getTotalCount())
                .modelCode(task.getModelCode())
                .createTime(Objects.nonNull(task.getCreateTime()) ? sdf.format(task.getCreateTime()) : null)
                .updateTime(Objects.nonNull(task.getUpdateTime()) ? sdf.format(task.getUpdateTime()) : null)
                .build();
    }
}
