package cn.tolim.righthand.application.core.compose.service;

import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;

public interface ComposeCompletionService {

    void onSucceeded(RightHandMediaTask task, ProviderTaskResult result);

    void onFailed(RightHandMediaTask task, ProviderTaskResult result);

    void onProgress(RightHandMediaTask task, Integer progress);
}
