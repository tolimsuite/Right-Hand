package cn.tolim.righthand.application.core.media.service;

import cn.tolim.righthand.application.core.common.error.TaskErrorResult;
import cn.tolim.righthand.application.core.media.admission.MediaTaskCancellationRequest;
import cn.tolim.righthand.application.core.media.admission.MediaTaskCancellationResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;

public interface TaskCompletionService {

    boolean completeTask(Long taskId, ProviderTaskResult taskResult);

    boolean completeSubmissionFailure(
            Long taskId, cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult receipt);

    boolean completeSynchronousExecutionFailure(Long taskId, String executionToken);

    boolean completeExecutionFailure(
            Long taskId,
            String executionToken,
            String providerTaskId,
            cn.tolim.righthand.application.core.media.model.MediaTaskFailureReason reason,
            String message,
            TaskErrorResult taskError);

    boolean completeManualFailure(Long taskId, java.util.Date expectedUpdateTime, Long operatorId, String reason);

    boolean closeUnsubmittedTask(Long taskId, String errorMessage);

    boolean cancelQueuedTask(Long taskId, Long userId, String errorMessage);

    String cancelQueuedUserTask(Long taskId, Long userId);

    String cancelQueuedRuntimeTask(Long taskId, Long userId, Long runId);

    boolean requeueUnsubmittedTask(Long taskId);

    boolean deferUnsubmittedTask(Long taskId);

    boolean deferCanvasVideoForProviderCapacity(Long taskId, String executionPermit);

    MediaTaskCancellationResult cancelBudgetManagedUnsubmittedTask(Long taskId);

    MediaTaskCancellationResult cancelBudgetManagedUnsubmittedTask(MediaTaskCancellationRequest request);
}
