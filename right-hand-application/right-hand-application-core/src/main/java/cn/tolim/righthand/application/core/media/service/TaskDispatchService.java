package cn.tolim.righthand.application.core.media.service;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.reconciliation.AuthoritativeProviderTaskQuery;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;

public interface TaskDispatchService {

    cn.tolim.righthand.application.core.media.model.TaskRecheckResult recheckTask(
            Long taskId, boolean confirmFailure, String reason);

    cn.tolim.righthand.application.core.media.model.TaskRecheckResult recheckTask(
            Long taskId, boolean confirmFailure, String reason, Long operatorId);

    void initDispatchSchedule(RightHandMediaTask task, AiModelConfigVo modelConfig);

    void initHeartAsyncSchedule(RightHandMediaTask task);

    void initComposeDispatchSchedule(RightHandMediaTask task);

    int dispatchDueTasks(int batchSize);

    boolean dispatchDueTask(Long taskId);

    AuthoritativeProviderTaskQuery queryAuthoritativeProviderTask(RightHandMediaTask task);

    boolean attachAcceptedProviderTask(Long taskId, String providerTaskId);

    int transitionExpiredCallbacks(int batchSize);

    int closeTimeoutTasks(int batchSize);

    void markUpstreamProgress(RightHandMediaTask task);

    void scheduleImmediatePoll(RightHandMediaTask task);

    boolean scheduleImmediatePollIfWaitingCallback(RightHandMediaTask task);

    int closeStaleUnsubmittedTasks(int batchSize);
}
