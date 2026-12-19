package cn.tolim.righthand.application.core.media.admission;

import cn.tolim.righthand.application.core.billing.model.BillingSnapshot;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;

public interface MediaSubmissionAdmissionHandler {

    String supportedBizTaskType();

    MediaSubmissionAdmissionDecision claimBeforeProvider(RightHandMediaTask task, BillingSnapshot snapshot);

    void markReconciliationRequired(RightHandMediaTask task, BillingSnapshot snapshot);
}
