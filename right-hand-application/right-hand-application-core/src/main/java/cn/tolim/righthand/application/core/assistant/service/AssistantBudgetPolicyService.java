package cn.tolim.righthand.application.core.assistant.service;

import cn.tolim.righthand.application.core.assistant.budget.AssistantBudgetOperationAdmission;
import cn.tolim.righthand.application.core.assistant.budget.AssistantBudgetOperationScope;
import cn.tolim.righthand.application.core.assistant.dto.AssistantExecutionRequests;
import cn.tolim.righthand.application.core.assistant.vo.AssistantExecutionViews;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetViews;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeApproval;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeBudgetPolicy;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;
import cn.tolim.righthand.support.i18n.Messages;
import java.math.BigDecimal;

public interface AssistantBudgetPolicyService {
    String executionMode(RightHandRuntimeRun run);

    BillingBudgetViews.AuthorizationView ensureOperationPolicy(
            Long userId, RightHandRuntimeRun run, AssistantExecutionRequests.RunBudgetPolicy defaults, String operator);

    Confirmation confirmCall(
            Long userId,
            RightHandRuntimeRun run,
            RightHandRuntimeApproval approval,
            AssistantExecutionRequests.RunBudgetPolicy requested,
            String operator);

    default Confirmation confirmCall(
            Long userId,
            RightHandRuntimeRun run,
            RightHandRuntimeApproval approval,
            AssistantExecutionRequests.RunBudgetPolicy requested,
            boolean confirmRenewedExecution,
            String operator) {
        if (confirmRenewedExecution)
            throw new UnsupportedOperationException(
                    Messages.get("error.application_core.assistant.service.assistant_budget_policy_service.1"));
        return confirmCall(userId, run, approval, requested, operator);
    }

    AssistantExecutionViews.BudgetPolicy detail(Long userId, AssistantExecutionRequests.BudgetDetail request);

    AssistantExecutionViews.BudgetRevision revise(Long userId, AssistantExecutionRequests.BudgetRevise request);

    void recordScheduledIteration(
            Long runId,
            Long authorizationId,
            Long authorizationRevision,
            String modelCode,
            String operationKind,
            BigDecimal quotedUpperBound,
            String operator);

    void assertProviderSubmission(
            Long runId,
            Long authorizationId,
            Long authorizationRevision,
            String modelCode,
            String operationKind,
            BigDecimal authorizedChargeCap);

    AssistantBudgetOperationAdmission admitScheduledOperation(
            Long runId, AssistantBudgetOperationScope operationScope, String operator);

    AssistantBudgetOperationAdmission assertOperationSchedulable(
            Long runId, AssistantBudgetOperationScope operationScope);

    default AssistantBudgetOperationAdmission assertOperationQuotable(
            Long runId, AssistantBudgetOperationScope operationScope) {
        throw new UnsupportedOperationException(
                Messages.get("error.application_core.assistant.service.assistant_budget_policy_service.2"));
    }

    default AssistantBudgetOperationAdmission admitScheduledOperation(
            Long runId,
            AssistantBudgetOperationScope operationScope,
            String operator,
            boolean confirmRenewedExecution) {
        if (confirmRenewedExecution)
            throw new UnsupportedOperationException(
                    Messages.get("error.application_core.assistant.service.assistant_budget_policy_service.1"));
        return admitScheduledOperation(runId, operationScope, operator);
    }

    void assertProviderSubmission(
            Long runId, Long authorizationId, Long authorizationRevision, AssistantBudgetOperationScope operationScope);

    record Confirmation(RightHandRuntimeBudgetPolicy policy, BillingBudgetViews.AuthorizationView authorization) {}
}
