package cn.tolim.righthand.application.core.assistant.service;

import cn.tolim.righthand.application.core.assistant.domain.RightHandAssistantSession;
import cn.tolim.righthand.application.core.assistant.vo.AssistantExecutionViews;
import cn.tolim.righthand.application.core.runtime.assistant.AssistantLoopBinding;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;

public interface AssistantRunBudgetScopeService {
    AssistantExecutionViews.RunBudgetScope discover(
            Long userId, RightHandAssistantSession session, RightHandRuntimeRun run, AssistantLoopBinding binding);

    AssistantExecutionViews.RunBudgetScope discover(
            Long userId, RightHandAssistantSession session, RightHandRuntimeRun run);
}
