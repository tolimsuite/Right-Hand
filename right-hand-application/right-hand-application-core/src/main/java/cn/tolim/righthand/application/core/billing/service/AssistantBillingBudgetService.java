package cn.tolim.righthand.application.core.billing.service;

import cn.tolim.righthand.application.core.billing.dto.BillingBudgetContext;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetRequests.AuthorizationQuery;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetRequests.CreateAuthorizationRequest;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetRequests.ReleaseUnsubmittedReservationRequest;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetRequests.RenewAuthorizationRequest;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetRequests.ReserveCallRequest;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetRequests.ReviseAuthorizationRequest;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetRequests.SubmissionClaimRequest;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetViews.AuthorizationPageView;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetViews.AuthorizationView;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetViews.ReservationView;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetViews.SubmissionClaimResult;
import cn.tolim.righthand.application.core.billing.model.BillingSnapshot;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.support.i18n.Messages;
import java.math.BigDecimal;
import java.util.List;

public interface AssistantBillingBudgetService {

    AuthorizationView createAuthorization(CreateAuthorizationRequest request);

    AuthorizationView reviseAuthorization(ReviseAuthorizationRequest request);

    default AuthorizationView renewExpiredAuthorization(RenewAuthorizationRequest request) {
        throw new UnsupportedOperationException(
                Messages.get("error.application_core.billing.service.assistant_billing_budget_service.1"));
    }

    default boolean hasUnresolvedReservations(Long authorizationId) {
        return true;
    }

    ReservationView reserveCall(ReserveCallRequest request);

    ReservationView reserveWalletTextCall(ReserveCallRequest request);

    SubmissionClaimResult claimSubmission(SubmissionClaimRequest request);

    ReservationView releaseUnsubmittedReservation(ReleaseUnsubmittedReservationRequest request);

    AuthorizationView getAuthorization(Long authorizationId);

    AuthorizationView getAuthorizationByRunId(Long runtimeRunId);

    AuthorizationPageView listAuthorizations(AuthorizationQuery query);

    List<ReservationView> listReservations(Long authorizationId);

    ReservationView verifyPreHold(
            BillingBudgetContext context,
            RightHandMediaTask task,
            BigDecimal calculatedPreHold,
            BillingSnapshot snapshot);

    ReservationView markReserved(BillingBudgetContext context, RightHandMediaTask task, String operator);

    void compensatePreHoldFailure(
            BillingBudgetContext context, RightHandMediaTask task, BigDecimal calculatedPreHold, String operator);

    void assertSubmissionAdmitted(RightHandMediaTask task);

    boolean lockUnsubmittedCancellation(RightHandMediaTask task);

    void markSubmissionUnknown(RightHandMediaTask task, String operator);

    void settleFromMediaTask(RightHandMediaTask task, String operator);

    default void recoverSettledTextFromLedger(
            RightHandMediaTask task, IAccountUpdateService.WalletLedgerEvidence ledger, String operator) {
        throw new UnsupportedOperationException(
                Messages.get("error.application_core.billing.service.assistant_billing_budget_service.2"));
    }

    void refundFromMediaTask(RightHandMediaTask task, String operator);

    void releaseAfterOrphanRefund(RightHandMediaTask task, String operator);

    void verifySettledTextRefund(RightHandMediaTask task, BigDecimal originalAmount);

    void correctSettledTextRefund(
            RightHandMediaTask task,
            BigDecimal originalAmount,
            IAccountUpdateService.WalletLedgerEvidence ledger,
            String operator);
}
