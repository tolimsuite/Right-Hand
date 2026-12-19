package cn.tolim.righthand.application.core.media.admission;

import cn.tolim.righthand.application.core.billing.model.BillingSnapshot;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;

public interface MediaTaskCancellationAdmissionHandler {
    String supportedBizTaskType();

    MediaTaskCancellationAdmissionDecision claimCancellation(
            RightHandMediaTask task, BillingSnapshot snapshot, MediaTaskCancellationRequest request);
}
