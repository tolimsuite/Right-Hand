package cn.tolim.righthand.application.core.media.service;

import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;

public interface MediaTaskAnomalyRegistry {
    void recordQueryFailure(RightHandMediaTask task, String reason, ProviderTaskResult result);

    void resolveTerminal(Long taskId, String taskStatus, String resolutionType);

    void invalidateConfig();
}
