package cn.tolim.righthand.application.core.media.admission;

import cn.tolim.righthand.application.core.billing.dto.BillingBudgetContext;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;

public interface MediaTaskIntentAdmissionHandler {
    String supportedBizTaskType();

    MediaTaskIntentAdmissionDecision claimBeforeCommit(RightHandMediaTask task, BillingBudgetContext context);
}
