package cn.tolim.righthand.application.core.billing.admission;

import cn.tolim.righthand.application.core.billing.dto.BillingBudgetRequests.ReleaseUnsubmittedReservationRequest;

public interface UnsubmittedReservationReleaseGuard {

    boolean supports(String persistedOperationKind);

    ReleaseEvidence lockAndVerify(ReleaseUnsubmittedReservationRequest request, ReservationIdentity persistedIdentity);

    void recordOutcome(ReleaseEvidence evidence, ReleaseOutcome outcome);
}
