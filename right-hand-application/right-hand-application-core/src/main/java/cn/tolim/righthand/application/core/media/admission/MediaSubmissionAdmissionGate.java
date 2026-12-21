package cn.tolim.righthand.application.core.media.admission;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetContext;
import cn.tolim.righthand.application.core.billing.model.BillingSnapshot;
import cn.tolim.righthand.application.core.billing.service.AssistantBillingBudgetService;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmissionOutcomeUnknownException;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class MediaSubmissionAdmissionGate {

    private final List<MediaSubmissionAdmissionHandler> handlers;
    private final AssistantBillingBudgetService billingBudgetService;

    public void admitBeforeProvider(RightHandMediaTask task) {
        BillingSnapshot snapshot = parseSnapshot(task);
        boolean assistantTask = task != null && BillingBudgetContext.isBudgetManagedBizTaskType(task.getBizTaskType());
        boolean budgetMode =
                snapshot != null && BillingBudgetContext.MODE_RUN_AUTHORIZATION.equals(snapshot.getBudgetMode());
        if (!assistantTask && !budgetMode) {
            return;
        }
        if (!assistantTask || !budgetMode) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.admission.media_submission_admission_gate.1"));
        }

        MediaSubmissionAdmissionHandler handler = requireUniqueHandler(task);
        MediaSubmissionAdmissionDecision decision = handler.claimBeforeProvider(task, snapshot);
        if (decision == MediaSubmissionAdmissionDecision.DEFER_UNTIL_RESUME) {
            throw new MediaSubmissionDeferredException();
        }
        if (decision != MediaSubmissionAdmissionDecision.PROCEED_NEW_CLAIM) {
            markOutcomeUnknown(task);
            throw new ProviderSubmissionOutcomeUnknownException();
        }
        billingBudgetService.assertSubmissionAdmitted(task);
    }

    public void markOutcomeUnknown(RightHandMediaTask task) {
        billingBudgetService.markSubmissionUnknown(task, "system");
        BillingSnapshot snapshot = parseSnapshot(task);
        boolean assistantTask = task != null && BillingBudgetContext.isBudgetManagedBizTaskType(task.getBizTaskType());
        boolean budgetMode =
                snapshot != null && BillingBudgetContext.MODE_RUN_AUTHORIZATION.equals(snapshot.getBudgetMode());
        if (!assistantTask && !budgetMode) {
            return;
        }
        if (!assistantTask || !budgetMode) {
            throw new ServiceException("budget admission identity is incomplete");
        }
        requireUniqueHandler(task).markReconciliationRequired(task, snapshot);
    }

    public void releaseAfterOrphanRefund(RightHandMediaTask task) {
        billingBudgetService.releaseAfterOrphanRefund(task, "system");
    }

    private MediaSubmissionAdmissionHandler requireUniqueHandler(RightHandMediaTask task) {
        List<MediaSubmissionAdmissionHandler> matched = handlers.stream()
                .filter(handler -> task.getBizTaskType().equals(handler.supportedBizTaskType()))
                .toList();
        if (matched.size() != 1) {
            throw new ServiceException("budget admission handler cardinality is invalid");
        }
        return matched.get(0);
    }

    private BillingSnapshot parseSnapshot(RightHandMediaTask task) {
        if (task == null || StrUtil.isBlank(task.getBillingSnapshotJson())) {
            return null;
        }
        try {
            return JSONUtil.toBean(task.getBillingSnapshotJson(), BillingSnapshot.class);
        } catch (Exception error) {
            throw new ServiceException(Messages.get(
                    "error.application_core.billing.service.impl.assistant_billing_budget_service_impl.1"));
        }
    }
}
