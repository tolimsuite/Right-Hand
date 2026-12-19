package cn.tolim.righthand.application.core.assistant.service;

import cn.tolim.righthand.application.core.assistant.dto.AssistantExecutionRequests;
import cn.tolim.righthand.application.core.assistant.dto.AssistantRequests;
import cn.tolim.righthand.application.core.assistant.vo.AssistantExecutionViews;
import cn.tolim.righthand.application.core.assistant.vo.AssistantTargetViews;
import cn.tolim.righthand.application.core.assistant.vo.AssistantViews;

public interface AssistantCoreService {
    cn.tolim.righthand.application.core.assistant.domain.RightHandAssistantSession authorizeSession(
            Long userId, Long sessionId, boolean lock);

    boolean completeDeferredReplan(
            Long runId, cn.tolim.righthand.application.core.runtime.assistant.RuntimeLease lease);

    AssistantViews.Capabilities capabilities(Long userId, AssistantRequests.Capabilities request);

    AssistantViews.Session openSession(Long userId, AssistantRequests.SessionOpen request);

    AssistantViews.Page<AssistantViews.Session> pageSessions(Long userId, AssistantRequests.SessionPage request);

    AssistantViews.SessionDetail sessionDetail(Long userId, AssistantRequests.SessionDetail request);

    AssistantViews.MessageSent sendMessage(Long userId, AssistantRequests.MessageSend request);

    AssistantViews.ContextRefreshed refreshContext(Long userId, AssistantRequests.ContextRefresh request);

    AssistantExecutionViews.PlanConfirmed confirmPlan(Long userId, AssistantExecutionRequests.PlanConfirm request);

    AssistantViews.Draft saveDraft(Long userId, AssistantRequests.DraftSave request);

    AssistantViews.InputView saveView(Long userId, AssistantRequests.ViewSave request);

    AssistantViews.InputSubmitted submitInput(Long userId, AssistantRequests.InputSubmit request);

    AssistantViews.Run suspendInput(Long userId, AssistantRequests.InputSuspend request);

    AssistantViews.Run pauseRun(Long userId, AssistantRequests.RunControl request);

    AssistantViews.Run resumeRun(Long userId, AssistantRequests.RunControl request);

    AssistantViews.Run stopRun(Long userId, AssistantRequests.RunControl request);

    AssistantViews.Run runDetail(Long userId, AssistantRequests.RunDetail request);

    AssistantViews.RunStepPage pageRunSteps(Long userId, AssistantRequests.RunStepPage request);

    AssistantTargetViews.EffectResolved resolveEffect(Long userId, AssistantRequests.EffectResolve request);

    AssistantViews.EventPage pageEvents(Long userId, AssistantRequests.EventPage request);

    AssistantViews.InputRequest requestInput(Long userId, AssistantRequests.InputRequestCreate request);
}
