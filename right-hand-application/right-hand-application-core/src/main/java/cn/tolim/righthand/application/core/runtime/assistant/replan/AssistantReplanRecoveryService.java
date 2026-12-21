package cn.tolim.righthand.application.core.runtime.assistant.replan;

import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.assistant.service.AssistantCoreService;
import cn.tolim.righthand.application.core.assistant.skill.AssistantSkillReplanReconciliationService;
import cn.tolim.righthand.application.core.billing.domain.RightHandBillingAuthorizationReservation;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetRequests;
import cn.tolim.righthand.application.core.billing.mapper.RightHandBillingAuthorizationReservationMapper;
import cn.tolim.righthand.application.core.billing.service.AssistantBillingBudgetService;
import cn.tolim.righthand.application.core.billing.service.IAccountUpdateService;
import cn.tolim.righthand.application.core.media.admission.*;
import cn.tolim.righthand.application.core.media.enums.MediaBillingStatus;
import cn.tolim.righthand.application.core.media.service.TaskCompletionService;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.runtime.assistant.*;
import cn.tolim.righthand.application.core.runtime.assistant.execution.*;
import cn.tolim.righthand.application.core.runtime.domain.*;
import cn.tolim.righthand.application.core.runtime.mapper.*;
import cn.tolim.righthand.support.exception.ServiceException;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import jakarta.annotation.Resource;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class AssistantReplanRecoveryService {
    private static final Set<String> TERMINAL =
            Set.of("SUCCEEDED", "FAILED", "CANCELLED", "FAILED_PRETASK", "CANCELLED_PRETASK");
    private static final Set<String> MONEY_TERMINAL = Set.of("RELEASED", "SETTLED", "REFUNDED");

    @Resource
    private RightHandRuntimeRunMapper runs;

    @Resource
    private RightHandRuntimeRunStepMapper steps;

    @Resource
    private RightHandRuntimeReplanIntentMapper intents;

    @Resource
    private RightHandRuntimeApprovalMapper approvals;

    @Resource
    private RightHandMediaTaskMapper tasks;

    @Resource
    private RightHandBillingAuthorizationReservationMapper reservations;

    @Resource
    private RuntimeReplanCancellationAuthorizationPort authorization;

    @Resource
    private AssistantBillingBudgetService budgets;

    @Resource
    private IAccountUpdateService accounts;

    @Resource
    private TaskCompletionService completion;

    @Resource
    private AssistantSkillReplanReconciliationService skills;

    @Resource
    private AssistantPlanExecutionService execution;

    @Resource
    private AssistantCoreService core;

    @Resource
    private TransactionTemplate transactions;

    public AssistantLoopReconcileResult reconcile(Long runId, RuntimeLease lease) {
        RightHandRuntimeRun run = runs.selectById(runId);
        RightHandRuntimeReplanIntent intent = transactions.execute(status -> {
            RightHandRuntimeReplanIntent value = activeIntent(runId);
            if (value == null) throw new ServiceException("REPLAN_INTENT_UNAVAILABLE");
            verify(run, value, lease);
            return value;
        });
        MediaTaskCancellationRequest ticket = new MediaTaskCancellationRequest(
                null,
                MediaTaskCancellationPurpose.REPLAN,
                runId,
                lease.getFencingToken(),
                lease.getOwner(),
                intent.getId(),
                intent.getStateRevision(),
                intent.getCommandId());
        List<RightHandRuntimeRunStep> graph = steps.selectList(Wrappers.<RightHandRuntimeRunStep>lambdaQuery()
                .select(
                        RightHandRuntimeRunStep::getId,
                        RightHandRuntimeRunStep::getRunId,
                        RightHandRuntimeRunStep::getOperationKind,
                        RightHandRuntimeRunStep::getStatus,
                        RightHandRuntimeRunStep::getProviderAcceptanceState,
                        RightHandRuntimeRunStep::getReservationId,
                        RightHandRuntimeRunStep::getMediaTaskId,
                        RightHandRuntimeRunStep::getChildRunId,
                        RightHandRuntimeRunStep::getApprovalId,
                        RightHandRuntimeRunStep::getStableStepId,
                        RightHandRuntimeRunStep::getAttemptNo,
                        RightHandRuntimeRunStep::getIdempotencyKey,
                        RightHandRuntimeRunStep::getErrorMessage)
                .eq(RightHandRuntimeRunStep::getRunId, runId)
                .eq(RightHandRuntimeRunStep::getDelFlag, "0")
                .orderByAsc(RightHandRuntimeRunStep::getId)
                .last("LIMIT 1001"));
        if (graph.size() > 1000) throw new ServiceException("REPLAN_GRAPH_LIMIT_EXCEEDED");
        graph.sort(Comparator.comparing(
                        (RightHandRuntimeRunStep step) -> "ASSISTANT_DECISION".equals(step.getOperationKind()))
                .thenComparing(RightHandRuntimeRunStep::getId));
        boolean blocked = false;
        String errorCode = null;
        for (RightHandRuntimeRunStep step : graph) {
            try {
                if (!reconcileStep(run, intent, step, lease, ticket)) blocked = true;
            } catch (RuntimeException uncertain) {
                blocked = true;
                errorCode = "REPLAN_EXISTING_STATE_UNKNOWN";
            }
        }
        if (!blocked) {
            try {
                blocked = !core.completeDeferredReplan(runId, lease);
            } catch (RuntimeException unsettled) {
                blocked = true;
                errorCode = "REPLAN_APPLY_REQUIRES_REVIEW";
            }
        }
        if (blocked) {
            String persistedError = errorCode;
            transactions.executeWithoutResult(status -> {
                RightHandRuntimeReplanIntent current = activeIntent(runId);
                verify(runs.selectById(runId), current, lease);
                Date retry = new Date(System.currentTimeMillis() + 30_000);
                intents.update(
                        null,
                        Wrappers.<RightHandRuntimeReplanIntent>lambdaUpdate()
                                .eq(RightHandRuntimeReplanIntent::getId, current.getId())
                                .set(RightHandRuntimeReplanIntent::getStatus, "RECONCILING")
                                .set(RightHandRuntimeReplanIntent::getStateRevision, current.getStateRevision() + 1)
                                .set(RightHandRuntimeReplanIntent::getNextRetryAt, retry)
                                .set(RightHandRuntimeReplanIntent::getLastErrorCode, persistedError));
                runs.update(
                        null,
                        Wrappers.<RightHandRuntimeRun>lambdaUpdate()
                                .eq(RightHandRuntimeRun::getId, runId)
                                .eq(RightHandRuntimeRun::getLeaseOwner, lease.getOwner())
                                .eq(RightHandRuntimeRun::getFencingToken, lease.getFencingToken())
                                .set(RightHandRuntimeRun::getStatus, "PAUSING")
                                .set(RightHandRuntimeRun::getNextAction, "WAIT_REPLAN_RECONCILIATION")
                                .set(RightHandRuntimeRun::getNextRetryAt, retry));
            });
        }
        RightHandRuntimeRun current = runs.selectById(runId);
        AssistantLoopReconcileResult result = new AssistantLoopReconcileResult();
        result.setRunId(runId);
        result.setStateRevision(current.getStateRevision());
        result.setStatus(current.getStatus());
        result.setRecovered(!blocked);
        result.setNextRetryAt(current.getNextRetryAt());
        return result;
    }

    private boolean reconcileStep(
            RightHandRuntimeRun run,
            RightHandRuntimeReplanIntent intent,
            RightHandRuntimeRunStep step,
            RuntimeLease lease,
            MediaTaskCancellationRequest ticket) {
        if (step.getReservationId() != null
                && step.getMediaTaskId() == null
                && step.getChildRunId() == null
                && ("READY".equals(step.getStatus()) && "NOT_SUBMITTED".equals(step.getProviderAcceptanceState())
                        || "CANCELLED_PRETASK".equals(step.getStatus())
                                && "NOT_SUBMITTED".equals(step.getProviderAcceptanceState())
                        || "RECONCILING".equals(step.getStatus())
                                && "UNKNOWN".equals(step.getProviderAcceptanceState())
                                && "UNSUBMITTED_RESERVATION_RELEASE_UNKNOWN".equals(step.getErrorMessage()))) {
            return releaseBeforeTask(run, intent, step, lease);
        }
        if (TERMINAL.contains(step.getStatus())) return moneySettled(step);
        if (step.getChildRunId() != null && "ASSISTANT_SKILL".equals(step.getOperationKind())) {
            skills.reconcile(
                    run.getId(),
                    step.getId(),
                    step.getStableStepId(),
                    step.getAttemptNo(),
                    run.getUserId(),
                    lease.getOwner(),
                    ticket);
            return reconcileChild(run, step, lease);
        }
        if (step.getMediaTaskId() != null) {
            RightHandMediaTask task = tasks.selectById(step.getMediaTaskId());
            if (task == null
                    || !Objects.equals(task.getUserId(), run.getUserId())
                    || !AssistantRuntimeSubmissionAdmissionHandler.BIZ_TASK_TYPE.equals(task.getBizTaskType())
                    || !Objects.equals(task.getBizTaskId(), step.getId())) return false;
            if (Set.of("PENDING", "QUEUED").contains(task.getStatus()))
                completion.cancelBudgetManagedUnsubmittedTask(ticket.withTaskId(task.getId()));
            task = tasks.selectById(task.getId());
            if (task == null
                    || !Set.of("SUCCEEDED", "FAILED", "CANCELLED").contains(Objects.toString(task.getStatus(), ""))
                    || !(MediaBillingStatus.SUCCESS.name().equals(task.getBillingStatus())
                            || MediaBillingStatus.FAILED.name().equals(task.getBillingStatus()))) return false;
            requireTaskSettlement(run, step, task);
            if (!"ASSISTANT_DECISION".equals(step.getOperationKind())) return reconcileChild(run, step, lease);
            RightHandMediaTask receipt = task;
            transactions.executeWithoutResult(status -> {
                verify(run, intent, lease);
                RightHandRuntimeRunStep current = steps
                        .selectList(Wrappers.<RightHandRuntimeRunStep>lambdaQuery()
                                .eq(RightHandRuntimeRunStep::getId, step.getId())
                                .eq(RightHandRuntimeRunStep::getRunId, run.getId())
                                .last("FOR UPDATE"))
                        .stream()
                        .findFirst()
                        .orElse(null);
                if (current == null || !Objects.equals(current.getMediaTaskId(), receipt.getId()))
                    throw new ServiceException("REPLAN_TASK_IDENTITY_CHANGED");
                RightHandRuntimeApproval used = approvals
                        .selectList(Wrappers.<RightHandRuntimeApproval>lambdaQuery()
                                .eq(RightHandRuntimeApproval::getId, current.getApprovalId())
                                .eq(RightHandRuntimeApproval::getRunId, run.getId())
                                .eq(RightHandRuntimeApproval::getUserId, run.getUserId())
                                .eq(RightHandRuntimeApproval::getDelFlag, "0")
                                .last("FOR UPDATE"))
                        .stream()
                        .findFirst()
                        .orElse(null);
                if (used == null || !("ACCEPTED".equals(used.getStatus()) || "CONSUMED".equals(used.getStatus())))
                    throw new ServiceException("REPLAN_EXECUTED_APPROVAL_CHANGED");
                if ("ACCEPTED".equals(used.getStatus())) {
                    used.setStatus("CONSUMED");
                    used.setStateRevision((used.getStateRevision() == null ? 0L : used.getStateRevision()) + 1L);
                    used.setUpdateBy(lease.getOwner());
                    used.setUpdateTime(new Date());
                    if (approvals.updateById(used) != 1) throw new ServiceException("REPLAN_EXECUTED_APPROVAL_CHANGED");
                }
                String state = "SUCCEEDED".equals(receipt.getStatus())
                        ? "SUCCEEDED"
                        : "CANCELLED".equals(receipt.getStatus()) ? "CANCELLED" : "FAILED";
                JSONObject output = new JSONObject();
                output.put("mediaTaskId", String.valueOf(receipt.getId()));
                output.put("status", receipt.getStatus());
                output.put("obsoleteDecisionDiscarded", true);
                output.put(
                        "resultDigest",
                        receipt.getResultText() == null ? null : SecureUtil.sha256(receipt.getResultText()));
                steps.update(
                        null,
                        Wrappers.<RightHandRuntimeRunStep>lambdaUpdate()
                                .eq(RightHandRuntimeRunStep::getId, current.getId())
                                .set(RightHandRuntimeRunStep::getStatus, state)
                                .set(RightHandRuntimeRunStep::getProviderAcceptanceState, "ACCEPTED")
                                .set(RightHandRuntimeRunStep::getOutputJson, output.toJSONString())
                                .set(RightHandRuntimeRunStep::getErrorMessage, "REPLAN_SUPERSEDED_DECISION")
                                .set(RightHandRuntimeRunStep::getLeaseOwner, null)
                                .set(RightHandRuntimeRunStep::getLeaseUntil, null));
            });
            return moneySettled(steps.selectById(step.getId()));
        }
        if (Set.of("PREPARING", "AWAITING_APPROVAL", "READY").contains(step.getStatus())
                && step.getReservationId() == null
                && step.getChildRunId() == null
                && "NOT_SUBMITTED".equals(step.getProviderAcceptanceState())) {
            transactions.executeWithoutResult(status -> {
                verify(run, intent, lease);
                steps.update(
                        null,
                        Wrappers.<RightHandRuntimeRunStep>lambdaUpdate()
                                .eq(RightHandRuntimeRunStep::getId, step.getId())
                                .in(RightHandRuntimeRunStep::getStatus, "PREPARING", "AWAITING_APPROVAL", "READY")
                                .eq(RightHandRuntimeRunStep::getProviderAcceptanceState, "NOT_SUBMITTED")
                                .isNull(RightHandRuntimeRunStep::getReservationId)
                                .isNull(RightHandRuntimeRunStep::getChildRunId)
                                .isNull(RightHandRuntimeRunStep::getMediaTaskId)
                                .set(RightHandRuntimeRunStep::getStatus, "CANCELLED_PRETASK")
                                .set(
                                        RightHandRuntimeRunStep::getErrorMessage,
                                        "RUNTIME_REPLAN_CANCELLED_BEFORE_TASK_INTENT")
                                .set(RightHandRuntimeRunStep::getLeaseOwner, null)
                                .set(RightHandRuntimeRunStep::getLeaseUntil, null));
            });
            return true;
        }
        if ("DECISION_READY".equals(step.getStatus()) && "ASSISTANT_DECISION".equals(step.getOperationKind())) {
            boolean activeChild = steps
                    .selectList(Wrappers.<RightHandRuntimeRunStep>lambdaQuery()
                            .eq(RightHandRuntimeRunStep::getRunId, run.getId())
                            .in(RightHandRuntimeRunStep::getOperationKind, "ASSISTANT_TOOL", "ASSISTANT_SKILL")
                            .eq(RightHandRuntimeRunStep::getDelFlag, "0")
                            .notIn(RightHandRuntimeRunStep::getStatus, TERMINAL))
                    .stream()
                    .anyMatch(child -> Objects.equals(parentId(child), step.getId()));
            if (activeChild) return false;
            transactions.executeWithoutResult(status -> {
                verify(run, intent, lease);
                steps.update(
                        null,
                        Wrappers.<RightHandRuntimeRunStep>lambdaUpdate()
                                .eq(RightHandRuntimeRunStep::getId, step.getId())
                                .eq(RightHandRuntimeRunStep::getStatus, "DECISION_READY")
                                .set(RightHandRuntimeRunStep::getStatus, "SUCCEEDED")
                                .set(RightHandRuntimeRunStep::getErrorMessage, "REPLAN_SUPERSEDED_DECISION"));
            });
            return moneySettled(steps.selectById(step.getId()));
        }
        return false;
    }

    private boolean reconcileChild(RightHandRuntimeRun run, RightHandRuntimeRunStep step, RuntimeLease lease) {
        Long parentId = parentId(step);
        RightHandRuntimeRunStep parent = parentId == null ? null : steps.selectById(parentId);
        if (parent == null || parent.getOutputJson() == null || !Objects.equals(parent.getRunId(), run.getId()))
            return false;
        execution.applyDecision(
                new AssistantPlanExecutionCommand(run.getId(), parent.getId(), parent.getOutputJson(), lease));
        RightHandRuntimeRunStep current = steps.selectById(step.getId());
        return current != null && TERMINAL.contains(current.getStatus()) && moneySettled(current);
    }

    private boolean releaseBeforeTask(
            RightHandRuntimeRun run,
            RightHandRuntimeReplanIntent intent,
            RightHandRuntimeRunStep step,
            RuntimeLease lease) {
        return Boolean.TRUE.equals(transactions.execute(status -> {
            verify(run, intent, lease);
            RightHandRuntimeRunStep current = steps
                    .selectList(Wrappers.<RightHandRuntimeRunStep>lambdaQuery()
                            .eq(RightHandRuntimeRunStep::getId, step.getId())
                            .eq(RightHandRuntimeRunStep::getRunId, run.getId())
                            .last("FOR UPDATE"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            boolean refundRetry = current != null
                    && "RECONCILING".equals(current.getStatus())
                    && "UNKNOWN".equals(current.getProviderAcceptanceState())
                    && "UNSUBMITTED_RESERVATION_RELEASE_UNKNOWN".equals(current.getErrorMessage());
            if (current == null
                    || current.getMediaTaskId() != null
                    || current.getChildRunId() != null
                    || !refundRetry
                            && (!Set.of("READY", "CANCELLED_PRETASK").contains(current.getStatus())
                                    || !"NOT_SUBMITTED".equals(current.getProviderAcceptanceState()))) return false;
            if (tasks.selectByAssistantOperationForUpdate(
                            run.getUserId(),
                            AssistantRuntimeSubmissionAdmissionHandler.BIZ_TASK_TYPE,
                            current.getId(),
                            current.getIdempotencyKey())
                    != null) return false;
            RightHandBillingAuthorizationReservation reservation = reservations
                    .selectList(Wrappers.<RightHandBillingAuthorizationReservation>lambdaQuery()
                            .eq(RightHandBillingAuthorizationReservation::getId, current.getReservationId())
                            .eq(RightHandBillingAuthorizationReservation::getRuntimeRunId, run.getId())
                            .last("FOR UPDATE"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (reservation == null || reservation.getMediaTaskId() != null) return false;
            if (!refundRetry)
                steps.update(
                        null,
                        Wrappers.<RightHandRuntimeRunStep>lambdaUpdate()
                                .eq(RightHandRuntimeRunStep::getId, current.getId())
                                .set(RightHandRuntimeRunStep::getStatus, "CANCELLED_PRETASK")
                                .set(
                                        RightHandRuntimeRunStep::getErrorMessage,
                                        "RUNTIME_REPLAN_CANCELLED_BEFORE_TASK_INTENT")
                                .set(RightHandRuntimeRunStep::getLeaseOwner, null)
                                .set(RightHandRuntimeRunStep::getLeaseUntil, null));
            BillingBudgetRequests.ReleaseUnsubmittedReservationRequest request =
                    new BillingBudgetRequests.ReleaseUnsubmittedReservationRequest();
            request.setAuthorizationId(reservation.getAuthorizationId());
            request.setAuthorizationRevision(reservation.getAuthorizationRevision());
            request.setReservationId(reservation.getId());
            request.setExpectedReservationRevision(reservation.getRevision());
            request.setPayerUserId(run.getUserId());
            request.setRuntimeRunId(run.getId());
            request.setRuntimeStepId(current.getId());
            request.setStableStepKey(current.getStableStepId());
            request.setApprovalId(current.getApprovalId());
            request.setAttemptNo(current.getAttemptNo());
            request.setOperationKind(current.getOperationKind());
            request.setLogicalCallKey(current.getIdempotencyKey());
            request.setOperator(lease.getOwner());
            return "RELEASED"
                    .equals(budgets.releaseUnsubmittedReservation(request).getState());
        }));
    }

    private boolean moneySettled(RightHandRuntimeRunStep step) {
        if (step.getReservationId() == null) return true;
        RightHandBillingAuthorizationReservation reservation = reservations.selectById(step.getReservationId());
        return reservation != null
                && Objects.equals(reservation.getRuntimeRunId(), step.getRunId())
                && Objects.equals(reservation.getRuntimeStepId(), step.getId())
                && MONEY_TERMINAL.contains(reservation.getState());
    }

    private void requireTaskSettlement(RightHandRuntimeRun run, RightHandRuntimeRunStep step, RightHandMediaTask task) {
        RightHandBillingAuthorizationReservation reservation =
                step.getReservationId() == null ? null : reservations.selectById(step.getReservationId());
        if (reservation == null
                || !Objects.equals(reservation.getRuntimeRunId(), run.getId())
                || !Objects.equals(reservation.getRuntimeStepId(), step.getId())
                || task.getBillingTraceId() == null
                || task.getBillingTraceId().isBlank()) throw new ServiceException("REPLAN_SETTLEMENT_UNPROVEN");
        AssistantTerminalChildEvidenceVerifier.requireTerminalSettlement(
                run.getUserId(), reservation, task, accounts.inspectLedger(task.getBillingTraceId()));
    }

    private void verify(RightHandRuntimeRun run, RightHandRuntimeReplanIntent intent, RuntimeLease lease) {
        if (run == null || intent == null || lease == null) throw new ServiceException("REPLAN_IDENTITY_UNAVAILABLE");
        authorization.lockAndVerify(
                new RuntimeReplanCancellationAuthorizationPort.ReplanCancellationAuthorizationRequest(
                        run.getId(),
                        run.getSessionId(),
                        run.getUserId(),
                        lease.getOwner(),
                        lease.getFencingToken(),
                        intent.getId(),
                        intent.getStateRevision(),
                        intent.getCommandId()));
    }

    private RightHandRuntimeReplanIntent activeIntent(Long runId) {
        return intents.selectOne(Wrappers.<RightHandRuntimeReplanIntent>lambdaQuery()
                .eq(RightHandRuntimeReplanIntent::getRunId, runId)
                .eq(RightHandRuntimeReplanIntent::getActiveSlot, 1)
                .eq(RightHandRuntimeReplanIntent::getDelFlag, "0"));
    }

    private Long parentId(RightHandRuntimeRunStep step) {
        if (step.getApprovalId() == null) return null;
        RightHandRuntimeApproval approval = approvals.selectById(step.getApprovalId());
        if (approval == null
                || !Objects.equals(approval.getRunId(), step.getRunId())
                || !"0".equals(approval.getDelFlag())
                || approval.getScopeJson() == null
                || !Objects.equals(approval.getScopeDigest(), SecureUtil.sha256(approval.getScopeJson())))
            throw new ServiceException("REPLAN_PARENT_IDENTITY_CHANGED");
        JSONObject scope = JSON.parseObject(approval.getScopeJson());
        if (!"assistant-operation-scope/v1".equals(scope.getString("schemaVersion"))
                || scope.getJSONObject("decision") == null) throw new ServiceException("REPLAN_PARENT_SCOPE_INVALID");
        return scope.getJSONObject("decision").getLong("mainAgentStepId");
    }
}
