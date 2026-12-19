package cn.tolim.righthand.application.core.assistant.service;

import cn.tolim.righthand.application.core.assistant.dto.AssistantExecutionRequests;
import cn.tolim.righthand.application.core.assistant.vo.AssistantExecutionViews;
import cn.tolim.righthand.application.core.runtime.assistant.RuntimeLease;

public interface AssistantPlanningService {
    AssistantExecutionViews.PlanningApproval quotePlanning(
            Long userId, AssistantExecutionRequests.PlanningQuote request);

    AssistantExecutionViews.ApprovalConfirmed confirmApproval(
            Long userId, AssistantExecutionRequests.ApprovalConfirm request);

    AssistantExecutionViews.PlanningApproval approvalDetail(
            Long userId, AssistantExecutionRequests.ApprovalDetail request);

    boolean advanceAutomaticText(Long runId, RuntimeLease lease);
}
