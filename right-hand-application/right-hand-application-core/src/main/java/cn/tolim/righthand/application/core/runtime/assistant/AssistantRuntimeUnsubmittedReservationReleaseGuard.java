package cn.tolim.righthand.application.core.runtime.assistant;

import cn.tolim.righthand.application.core.billing.admission.ReleaseEvidence;
import cn.tolim.righthand.application.core.billing.admission.ReleaseOutcome;
import cn.tolim.righthand.application.core.billing.admission.ReservationIdentity;
import cn.tolim.righthand.application.core.billing.admission.UnsubmittedReservationReleaseGuard;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetRequests;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeApproval;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeBudgetPolicy;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRunStep;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeApprovalMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeBudgetPolicyMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunStepMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.Resource;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Component;

@Component
public class AssistantRuntimeUnsubmittedReservationReleaseGuard implements UnsubmittedReservationReleaseGuard {
    private static final List<String> OPERATION_KINDS =
            List.of("ASSISTANT_DECISION", "ASSISTANT_TOOL", "ASSISTANT_SKILL");
    private static final List<String> PRETASK_TERMINAL = List.of("FAILED_PRETASK", "CANCELLED_PRETASK");

    @Resource
    private RightHandRuntimeRunMapper runs;

    @Resource
    private cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeReplanIntentMapper replanIntents;

    @Resource
    private RightHandRuntimeBudgetPolicyMapper policies;

    @Resource
    private RightHandRuntimeApprovalMapper approvals;

    @Resource
    private RightHandRuntimeRunStepMapper steps;

    @Override
    public boolean supports(String persistedOperationKind) {
        return OPERATION_KINDS.contains(persistedOperationKind);
    }

    @Override
    public ReleaseEvidence lockAndVerify(
            BillingBudgetRequests.ReleaseUnsubmittedReservationRequest request, ReservationIdentity persisted) {
        if (request == null || persisted == null || !sameRequest(request, persisted))
            throw new ServiceException("Assistant reservation release identity changed");
        RightHandRuntimeRun run = runs
                .selectList(new LambdaQueryWrapper<RightHandRuntimeRun>()
                        .eq(RightHandRuntimeRun::getId, persisted.runtimeRunId())
                        .eq(RightHandRuntimeRun::getDelFlag, "0")
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        RightHandRuntimeBudgetPolicy policy = policies
                .selectList(new LambdaQueryWrapper<RightHandRuntimeBudgetPolicy>()
                        .eq(RightHandRuntimeBudgetPolicy::getRunId, persisted.runtimeRunId())
                        .eq(RightHandRuntimeBudgetPolicy::getDelFlag, "0")
                        .last("LIMIT 1 FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        RightHandRuntimeApproval approval = approvals
                .selectList(new LambdaQueryWrapper<RightHandRuntimeApproval>()
                        .eq(RightHandRuntimeApproval::getId, persisted.approvalId())
                        .eq(RightHandRuntimeApproval::getRunId, persisted.runtimeRunId())
                        .eq(RightHandRuntimeApproval::getDelFlag, "0")
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        RightHandRuntimeRunStep step = steps
                .selectList(new LambdaQueryWrapper<RightHandRuntimeRunStep>()
                        .eq(RightHandRuntimeRunStep::getId, persisted.runtimeStepId())
                        .eq(RightHandRuntimeRunStep::getRunId, persisted.runtimeRunId())
                        .eq(RightHandRuntimeRunStep::getDelFlag, "0")
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (run == null
                || policy == null
                || approval == null
                || step == null
                || !Objects.equals(run.getUserId(), request.getPayerUserId())
                || !Objects.equals(policy.getAuthorizationId(), persisted.authorizationId())
                || !Objects.equals(approval.getBillingAuthorizationId(), persisted.authorizationId())
                || !Objects.equals(approval.getBillingAuthorizationRevision(), persisted.authorizationRevision())
                || !Objects.equals(step.getApprovalId(), persisted.approvalId())
                || !Objects.equals(step.getStableStepId(), persisted.stableStepKey())
                || !Objects.equals(step.getAttemptNo(), persisted.attemptNo())
                || !Objects.equals(step.getOperationKind(), persisted.operationKind())
                || !Objects.equals(step.getIdempotencyKey(), persisted.logicalCallKey())
                || !Objects.equals(step.getReservationId(), persisted.reservationId())
                || step.getMediaTaskId() != null
                || !releasableState(step)) throw new ServiceException("Assistant reservation is not releasable");
        return new ReleaseEvidence(
                run.getUserId(),
                run.getId(),
                step.getId(),
                step.getStableStepId(),
                approval.getId(),
                step.getAttemptNo(),
                step.getOperationKind(),
                step.getIdempotencyKey(),
                AssistantRuntimeSubmissionAdmissionHandler.BIZ_TASK_TYPE,
                step.getId());
    }

    @Override
    public void recordOutcome(ReleaseEvidence evidence, ReleaseOutcome outcome) {
        RightHandRuntimeRunStep step = steps
                .selectList(new LambdaQueryWrapper<RightHandRuntimeRunStep>()
                        .eq(RightHandRuntimeRunStep::getId, evidence.runtimeStepId())
                        .eq(RightHandRuntimeRunStep::getRunId, evidence.runtimeRunId())
                        .eq(RightHandRuntimeRunStep::getDelFlag, "0")
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (step == null
                || !Objects.equals(step.getStableStepId(), evidence.stableStepKey())
                || !Objects.equals(step.getApprovalId(), evidence.approvalId())
                || !Objects.equals(step.getAttemptNo(), evidence.attemptNo())
                || !Objects.equals(step.getOperationKind(), evidence.operationKind())
                || !Objects.equals(step.getIdempotencyKey(), evidence.logicalCallKey())
                || step.getMediaTaskId() != null)
            throw new ServiceException("Assistant release outcome identity changed");
        Date now = new Date();
        if (outcome == ReleaseOutcome.RELEASED) {
            if ("RECONCILING".equals(step.getStatus())
                    && "UNKNOWN".equals(step.getProviderAcceptanceState())
                    && "UNSUBMITTED_RESERVATION_RELEASE_UNKNOWN".equals(step.getErrorMessage())
                    && replanIntents.selectActiveByRunIdForUpdate(evidence.runtimeRunId()) != null) {
                step.setStatus("CANCELLED_PRETASK");
                step.setProviderAcceptanceState("NOT_SUBMITTED");
                step.setErrorMessage("RUNTIME_REPLAN_CANCELLED_BEFORE_TASK_INTENT");
            }
            if (!PRETASK_TERMINAL.contains(step.getStatus())
                    || !List.of("NOT_SUBMITTED", "RELEASED").contains(step.getProviderAcceptanceState()))
                throw new ServiceException("Assistant release outcome conflicts with runtime state");
            step.setProviderAcceptanceState("RELEASED");
        } else {
            step.setStatus("RECONCILING");
            step.setProviderAcceptanceState("UNKNOWN");
            step.setErrorMessage("UNSUBMITTED_RESERVATION_RELEASE_UNKNOWN");
            RightHandRuntimeRun run = runs
                    .selectList(new LambdaQueryWrapper<RightHandRuntimeRun>()
                            .eq(RightHandRuntimeRun::getId, evidence.runtimeRunId())
                            .eq(RightHandRuntimeRun::getDelFlag, "0")
                            .last("FOR UPDATE"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (run == null) throw new ServiceException("Assistant runtime is unavailable");
            if (!List.of("SUCCEEDED", "FAILED", "STOPPED").contains(run.getStatus())) {
                boolean replan = replanIntents.selectActiveByRunIdForUpdate(run.getId()) != null;
                run.setStatus(replan ? "PAUSING" : "RECONCILING");
                run.setNextAction(
                        replan
                                ? "WAIT_REPLAN_RECONCILIATION"
                                : "ASSISTANT_DECISION".equals(evidence.operationKind())
                                        ? "WAIT_TASK_RECONCILIATION"
                                        : "RECONCILE_OPERATION");
                run.setStateRevision(value(run.getStateRevision()) + 1L);
                run.setUpdateBy(String.valueOf(evidence.payerUserId()));
                run.setUpdateTime(now);
                runs.updateById(run);
            }
        }
        step.setUpdateBy(String.valueOf(evidence.payerUserId()));
        step.setUpdateTime(now);
        steps.updateById(step);
    }

    private boolean sameRequest(
            BillingBudgetRequests.ReleaseUnsubmittedReservationRequest request, ReservationIdentity persisted) {
        return Objects.equals(request.getAuthorizationId(), persisted.authorizationId())
                && Objects.equals(request.getAuthorizationRevision(), persisted.authorizationRevision())
                && Objects.equals(request.getReservationId(), persisted.reservationId())
                && Objects.equals(request.getRuntimeRunId(), persisted.runtimeRunId())
                && Objects.equals(request.getRuntimeStepId(), persisted.runtimeStepId())
                && Objects.equals(request.getStableStepKey(), persisted.stableStepKey())
                && Objects.equals(request.getApprovalId(), persisted.approvalId())
                && Objects.equals(request.getAttemptNo(), persisted.attemptNo())
                && Objects.equals(request.getOperationKind(), persisted.operationKind())
                && Objects.equals(request.getLogicalCallKey(), persisted.logicalCallKey());
    }

    private boolean releasableState(RightHandRuntimeRunStep step) {
        return PRETASK_TERMINAL.contains(step.getStatus())
                        && List.of("NOT_SUBMITTED", "RELEASED").contains(step.getProviderAcceptanceState())
                || "RECONCILING".equals(step.getStatus()) && "UNKNOWN".equals(step.getProviderAcceptanceState());
    }

    private long value(Long value) {
        return value == null ? 0L : value;
    }
}
