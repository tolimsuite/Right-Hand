package cn.tolim.righthand.application.core.assistant.skill;

import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.billing.domain.RightHandBillingAuthorizationReservation;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetRequests.ReleaseUnsubmittedReservationRequest;
import cn.tolim.righthand.application.core.billing.mapper.RightHandBillingAuthorizationReservationMapper;
import cn.tolim.righthand.application.core.billing.service.AssistantBillingBudgetService;
import cn.tolim.righthand.application.core.media.admission.MediaTaskCancellationPurpose;
import cn.tolim.righthand.application.core.media.admission.MediaTaskCancellationRequest;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.service.TaskCompletionService;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.runtime.assistant.replan.RuntimeReplanCancellationAuthorizationPort;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeApproval;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRunStep;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeApprovalMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunStepMapper;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillRun;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillRunStep;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillRunTaskLink;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillRunMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillRunStepMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillRunTaskLinkMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
public class AssistantSkillReplanReconciliationService {
    private static final String NORMAL = "0";
    private static final Set<String> ACTIVE_STEP = Set.of("WAITING_TASK", "INFLIGHT", "RECONCILING");
    private static final Set<String> TERMINAL_STEP = Set.of("OUTPUT_READY", "FAILED", "CANCELLED");
    private static final Set<String> TERMINAL_TASK =
            Set.of(MediaTaskStatus.SUCCEEDED.name(), MediaTaskStatus.FAILED.name(), MediaTaskStatus.CANCELLED.name());
    private static final Set<String> TERMINAL_RUN = Set.of("SUCCEEDED", "FAILED", "CANCELED");

    private final RightHandSkillRunMapper runs;
    private final RightHandSkillRunStepMapper steps;
    private final RightHandSkillRunTaskLinkMapper taskLinks;
    private final RightHandMediaTaskMapper mediaTasks;
    private final TaskCompletionService taskCompletionService;
    private final TransactionTemplate transactions;
    private final RightHandRuntimeRunMapper assistantRuns;
    private final RightHandRuntimeRunStepMapper assistantSteps;
    private final RightHandRuntimeApprovalMapper assistantApprovals;
    private final RuntimeReplanCancellationAuthorizationPort replanCancellationAuthorization;
    private final RightHandBillingAuthorizationReservationMapper reservations;
    private final AssistantBillingBudgetService billingBudgetService;
    private final AssistantSkillUnsubmittedReservationReleaseGuard reservationReleaseGuard;

    public void reconcile(
            Long assistantRuntimeRunId,
            Long assistantParentStepId,
            String assistantOuterStableStepKey,
            Integer assistantAttemptNo,
            Long userId,
            String operator,
            MediaTaskCancellationRequest cancellation) {
        requireReplanTicket(assistantRuntimeRunId, cancellation);
        RightHandSkillRun run = requireInvocation(
                assistantRuntimeRunId,
                assistantParentStepId,
                assistantOuterStableStepKey,
                assistantAttemptNo,
                userId,
                cancellation);
        if (TERMINAL_RUN.contains(run.getStatus())) return;
        SkillTaskGraph graph = taskGraph(run);
        if (graph.linked().isEmpty() && graph.unlinkedActive().isEmpty()) return;
        for (LinkedTask value : graph.linked()) {
            RightHandMediaTask task = requireTask(run, value.link());
            if (TERMINAL_TASK.contains(task.getStatus())) continue;
            if (Set.of("WAITING_TASK", "RECONCILING").contains(value.step().getOrchestrationStatus())
                    && Set.of(MediaTaskStatus.QUEUED.name(), MediaTaskStatus.PENDING.name())
                            .contains(task.getStatus())) {
                try {
                    taskCompletionService.cancelBudgetManagedUnsubmittedTask(cancellation.withTaskId(task.getId()));
                } catch (RuntimeException uncertain) {
                }
            }
        }
        for (RightHandSkillRunStep step : graph.unlinkedActive()) {
            reconcileUnlinkedReservation(run, step, operator, cancellation);
        }
        SkillTaskGraph current = taskGraph(run);
        boolean allTerminal = current.unlinkedActive().isEmpty()
                && current.linked().stream()
                        .allMatch(value -> TERMINAL_TASK.contains(
                                requireTask(run, value.link()).getStatus()));
        if (allTerminal) settleTerminal(run.getId(), current.linked(), operator, cancellation);
        else markReconciliationRequired(run.getId(), operator, cancellation);
    }

    private RightHandSkillRun requireInvocation(
            Long assistantRuntimeRunId,
            Long assistantParentStepId,
            String stableStepKey,
            Integer attemptNo,
            Long userId,
            MediaTaskCancellationRequest cancellation) {
        if (assistantRuntimeRunId == null
                || assistantParentStepId == null
                || stableStepKey == null
                || attemptNo == null
                || userId == null) throw new ServiceException("Assistant Skill identity is invalid");
        List<RightHandSkillRun> matches = runs.selectByAssistantIdentity(
                assistantRuntimeRunId, assistantParentStepId, stableStepKey, attemptNo, userId);
        if (matches == null || matches.size() != 1) {
            throw new ServiceException(
                    matches == null || matches.isEmpty()
                            ? "Assistant Skill invocation is unavailable"
                            : "Assistant Skill identity is ambiguous");
        }
        RightHandSkillRun run = matches.get(0);
        if (!Objects.equals(userId, run.getUserId()) || !NORMAL.equals(run.getDelFlag()))
            throw new ServiceException("Assistant Skill invocation is unavailable");
        AssistantSkillBudgetEnvelope persistedEnvelope = envelope(run);
        if (!Objects.equals(persistedEnvelope.getAssistantRuntimeRunId(), assistantRuntimeRunId)
                || !Objects.equals(persistedEnvelope.getAssistantParentStepId(), assistantParentStepId)
                || !Objects.equals(persistedEnvelope.getAssistantOuterStableStepKey(), stableStepKey)
                || !Objects.equals(persistedEnvelope.getAssistantAttemptNo(), attemptNo)) {
            throw new ServiceException("Assistant Skill persisted invocation identity changed");
        }
        RightHandRuntimeRun outer = assistantRuns.selectById(assistantRuntimeRunId);
        if (outer == null
                || !NORMAL.equals(outer.getDelFlag())
                || !Objects.equals(userId, outer.getUserId())
                || Boolean.TRUE.equals(outer.getStopRequested())
                || !"PAUSING".equals(outer.getStatus())
                || !"USER_REQUEST".equals(outer.getPauseReason())
                || !Set.of("CANCEL_FOR_REPLAN", "WAIT_REPLAN_RECONCILIATION").contains(outer.getNextAction())
                || !Objects.equals(outer.getFencingToken(), cancellation.expectedRuntimeRunFencingToken())
                || !Objects.equals(outer.getLeaseOwner(), cancellation.leaseOwner())
                || outer.getLeaseUntil() == null
                || !outer.getLeaseUntil().after(new Date()))
            throw new ServiceException("Assistant run has not accepted REPLAN cancellation");
        RightHandRuntimeRunStep outerStep = assistantSteps.selectById(assistantParentStepId);
        if (outerStep == null
                || !NORMAL.equals(outerStep.getDelFlag())
                || !Objects.equals(outerStep.getRunId(), assistantRuntimeRunId)
                || !Objects.equals(outerStep.getChildRunId(), run.getId())
                || !"ASSISTANT_SKILL".equals(outerStep.getOperationKind())
                || !Objects.equals(outerStep.getStableStepId(), stableStepKey)
                || !Objects.equals(outerStep.getAttemptNo(), attemptNo))
            throw new ServiceException("Assistant Skill parent identity is invalid");
        return run;
    }

    private SkillTaskGraph taskGraph(RightHandSkillRun run) {
        List<RightHandSkillRunStep> persistedSteps = steps.selectList(Wrappers.<RightHandSkillRunStep>lambdaQuery()
                .eq(RightHandSkillRunStep::getRunId, run.getId())
                .eq(RightHandSkillRunStep::getDelFlag, NORMAL)
                .orderByAsc(RightHandSkillRunStep::getId));
        List<RightHandSkillRunTaskLink> persistedLinks =
                taskLinks.selectList(Wrappers.<RightHandSkillRunTaskLink>lambdaQuery()
                        .eq(RightHandSkillRunTaskLink::getRunId, run.getId())
                        .eq(RightHandSkillRunTaskLink::getDelFlag, NORMAL)
                        .orderByAsc(RightHandSkillRunTaskLink::getId));
        List<LinkedTask> result = new ArrayList<>();
        List<RightHandSkillRunStep> unlinkedActive = new ArrayList<>();
        for (RightHandSkillRunStep step : persistedSteps) {
            List<RightHandSkillRunTaskLink> links = persistedLinks.stream()
                    .filter(value -> Objects.equals(value.getStepId(), step.getId()))
                    .toList();
            if (links.size() > 1) throw new ServiceException("Assistant Skill task identity is ambiguous");
            if (links.isEmpty()) {
                if (ACTIVE_STEP.contains(step.getOrchestrationStatus())
                        || "PLANNED".equals(step.getOrchestrationStatus())) {
                    unlinkedActive.add(step);
                }
                continue;
            }
            RightHandSkillRunTaskLink link = links.get(0);
            if (!Objects.equals(link.getStepExecutionId(), step.getStepExecutionId())
                    || !Objects.equals(link.getWorkflowAttempt(), step.getWorkflowAttempt()))
                throw new ServiceException("Assistant Skill task binding is invalid");
            requireTask(run, link);
            result.add(new LinkedTask(step, link));
        }
        if (result.size() != persistedLinks.size())
            throw new ServiceException("Assistant Skill task identity is ambiguous");
        result.sort(Comparator.comparing(value -> value.step().getId()));
        unlinkedActive.sort(Comparator.comparing(RightHandSkillRunStep::getId));
        return new SkillTaskGraph(result, unlinkedActive);
    }

    private void reconcileUnlinkedReservation(
            RightHandSkillRun discoveredRun,
            RightHandSkillRunStep discoveredStep,
            String operator,
            MediaTaskCancellationRequest cancellation) {
        transactions.executeWithoutResult(status -> {
            lockReplanAuthorization(cancellation);
            lockRuntimeParents(discoveredRun.getId(), cancellation);
            RightHandSkillRun run = lockRun(discoveredRun.getId());
            RightHandSkillRunStep step = lockStep(run.getId(), discoveredStep.getId());
            if (TERMINAL_STEP.contains(step.getOrchestrationStatus())) return;
            if (!ACTIVE_STEP.contains(step.getOrchestrationStatus())
                    && !"PLANNED".equals(step.getOrchestrationStatus())) {
                throw new ServiceException("Assistant Skill step is not cancellable for REPLAN");
            }
            if (findAnyLink(step.getId()) != null) {
                throw new ServiceException("Assistant Skill task binding appeared during REPLAN");
            }
            String logicalCallKey = logicalCallKey(run, step);
            RightHandMediaTask task = mediaTasks.selectByAssistantOperationForUpdate(
                    run.getUserId(), AssistantSkillBudgetIdentity.BIZ_TASK_TYPE, run.getId(), logicalCallKey);
            if (task != null) {
                throw new ServiceException("Assistant Skill durable task appeared during REPLAN");
            }
            RightHandBillingAuthorizationReservation reservation =
                    reservations.selectByLogicalCallKeyForUpdate(logicalCallKey);
            if (reservation == null) {
                markUnreservedStepCancelled(step, operator, cancellation);
                return;
            }
            ReleaseUnsubmittedReservationRequest release =
                    releaseRequest(run, step, reservation, logicalCallKey, operator);
            reservationReleaseGuard.markReplanNotSubmitted(run.getId(), step.getId(), release, cancellation);
            billingBudgetService.releaseUnsubmittedReservation(release);
        });
    }

    private ReleaseUnsubmittedReservationRequest releaseRequest(
            RightHandSkillRun run,
            RightHandSkillRunStep step,
            RightHandBillingAuthorizationReservation reservation,
            String logicalCallKey,
            String operator) {
        AssistantSkillBudgetEnvelope envelope = envelope(run);
        if (!Objects.equals(reservation.getRuntimeRunId(), envelope.getAssistantRuntimeRunId())
                || !Objects.equals(reservation.getRuntimeStepId(), step.getId())
                || !Objects.equals(
                        reservation.getStableStepKey(), AssistantSkillBudgetIdentity.stableStepKey(envelope, step))
                || !Objects.equals(reservation.getApprovalId(), envelope.getApprovalId())
                || !Objects.equals(reservation.getAttemptNo(), step.getWorkflowAttempt())
                || !AssistantSkillUnsubmittedReservationReleaseGuard.OPERATION_KIND.equals(
                        reservation.getOperationKind())
                || !Objects.equals(reservation.getLogicalCallKey(), logicalCallKey)
                || !Objects.equals(reservation.getAuthorizationId(), envelope.getBillingAuthorizationId())
                || !Objects.equals(reservation.getAuthorizationRevision(), envelope.getBillingAuthorizationRevision())
                || reservation.getMediaTaskId() != null) {
            throw new ServiceException("Assistant Skill reservation identity is invalid");
        }
        ReleaseUnsubmittedReservationRequest request = new ReleaseUnsubmittedReservationRequest();
        request.setAuthorizationId(reservation.getAuthorizationId());
        request.setAuthorizationRevision(reservation.getAuthorizationRevision());
        request.setReservationId(reservation.getId());
        request.setExpectedReservationRevision(reservation.getRevision());
        request.setPayerUserId(run.getUserId());
        request.setRuntimeRunId(reservation.getRuntimeRunId());
        request.setRuntimeStepId(step.getId());
        request.setStableStepKey(reservation.getStableStepKey());
        request.setApprovalId(reservation.getApprovalId());
        request.setAttemptNo(step.getWorkflowAttempt());
        request.setOperationKind(reservation.getOperationKind());
        request.setLogicalCallKey(logicalCallKey);
        request.setOperator(operator);
        return request;
    }

    private void markUnreservedStepCancelled(
            RightHandSkillRunStep step, String operator, MediaTaskCancellationRequest cancellation) {
        com.alibaba.fastjson2.JSONObject checkpoint;
        try {
            checkpoint =
                    step.getCheckpointJson() == null || step.getCheckpointJson().isBlank()
                            ? new com.alibaba.fastjson2.JSONObject()
                            : com.alibaba.fastjson2.JSON.parseObject(step.getCheckpointJson());
        } catch (RuntimeException invalid) {
            throw new ServiceException("Assistant Skill checkpoint is invalid");
        }
        if (checkpoint == null) checkpoint = new com.alibaba.fastjson2.JSONObject();
        checkpoint.put("submissionEvidenceCode", "SKILL_REPLAN_CANCELLED_BEFORE_RESERVATION");
        checkpoint.put("cancellationPurpose", MediaTaskCancellationPurpose.REPLAN.name());
        checkpoint.put("replanIntentId", cancellation.replanIntentId());
        checkpoint.put("replanIntentStateRevision", cancellation.replanIntentStateRevision());
        checkpoint.put("replanCommandId", cancellation.replanCommandId());
        checkpoint.put("runFencingToken", cancellation.expectedRuntimeRunFencingToken());
        checkpoint.put("leaseOwner", cancellation.leaseOwner());
        step.setCheckpointJson(com.alibaba.fastjson2.JSON.toJSONString(checkpoint));
        step.setOrchestrationStatus("CANCELLED");
        step.setUpdateBy(operator);
        step.setUpdateTime(new Date());
        if (steps.updateById(step) != 1) {
            throw new ServiceException("Assistant Skill REPLAN step changed");
        }
    }

    private String logicalCallKey(RightHandSkillRun run, RightHandSkillRunStep step) {
        if (run.getIdempotencyScopeHash() == null
                || run.getIdempotencyScopeHash().isBlank()
                || run.getGeneration() == null
                || step.getStepExecutionId() == null
                || step.getStepExecutionId().isBlank()
                || step.getWorkflowAttempt() == null) {
            throw new ServiceException("Assistant Skill logical call identity is invalid");
        }
        return SecureUtil.sha256(run.getIdempotencyScopeHash() + "|" + run.getGeneration() + "|"
                + step.getStepExecutionId() + "|" + step.getWorkflowAttempt());
    }

    private RightHandSkillRunTaskLink findAnyLink(Long stepId) {
        return taskLinks
                .selectList(Wrappers.<RightHandSkillRunTaskLink>lambdaQuery()
                        .eq(RightHandSkillRunTaskLink::getStepId, stepId)
                        .eq(RightHandSkillRunTaskLink::getDelFlag, NORMAL)
                        .last("LIMIT 1 FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
    }

    private void settleTerminal(
            Long runId, List<LinkedTask> expected, String operator, MediaTaskCancellationRequest cancellation) {
        transactions.executeWithoutResult(status -> {
            lockReplanAuthorization(cancellation);
            lockRuntimeParents(runId, cancellation);
            RightHandSkillRun run = lockRun(runId);
            if (TERMINAL_RUN.contains(run.getStatus())) return;
            Date now = new Date();
            for (LinkedTask value : expected) {
                RightHandSkillRunStep step = lockStep(runId, value.step().getId());
                RightHandSkillRunTaskLink link =
                        lockLink(runId, step.getId(), value.link().getMediaTaskId());
                if (!Objects.equals(link.getStepExecutionId(), step.getStepExecutionId())
                        || !Objects.equals(link.getWorkflowAttempt(), step.getWorkflowAttempt())
                        || !Objects.equals(
                                link.getLogicalCallKey(), value.link().getLogicalCallKey()))
                    throw new ServiceException("Assistant Skill task binding has changed");
                RightHandMediaTask task = requireTask(run, link);
                if (!TERMINAL_TASK.contains(task.getStatus()))
                    throw new ServiceException("Assistant Skill terminal evidence is incomplete");
                String expectedStatus = MediaTaskStatus.SUCCEEDED.name().equals(task.getStatus())
                        ? "OUTPUT_READY"
                        : MediaTaskStatus.FAILED.name().equals(task.getStatus()) ? "FAILED" : "CANCELLED";
                if (TERMINAL_STEP.contains(step.getOrchestrationStatus())) {
                    if (!expectedStatus.equals(step.getOrchestrationStatus()))
                        throw new ServiceException("Assistant Skill terminal evidence has changed");
                    continue;
                }
                if (!ACTIVE_STEP.contains(step.getOrchestrationStatus()))
                    throw new ServiceException("Assistant Skill terminal state has changed");
                step.setOrchestrationStatus(expectedStatus);
                step.setUpdateBy(operator);
                step.setUpdateTime(now);
                if (steps.updateById(step) != 1)
                    throw new ServiceException("Assistant Skill terminal state has changed");
            }
            run.setStatus("CANCELED");
            run.setStage("FINALIZED");
            run.setFinishedAt(now);
            run.setUpdateBy(operator);
            run.setUpdateTime(now);
            if (runs.updateById(run) != 1) throw new ServiceException("Assistant Skill cancellation state has changed");
        });
    }

    private void markReconciliationRequired(Long runId, String operator, MediaTaskCancellationRequest cancellation) {
        transactions.executeWithoutResult(status -> {
            lockReplanAuthorization(cancellation);
            lockRuntimeParents(runId, cancellation);
            RightHandSkillRun run = lockRun(runId);
            if (TERMINAL_RUN.contains(run.getStatus())) return;
            Date now = new Date();
            List<RightHandSkillRunStep> current = steps.selectList(Wrappers.<RightHandSkillRunStep>lambdaQuery()
                    .eq(RightHandSkillRunStep::getRunId, runId)
                    .eq(RightHandSkillRunStep::getDelFlag, NORMAL)
                    .orderByAsc(RightHandSkillRunStep::getId)
                    .last("FOR UPDATE"));
            for (RightHandSkillRunStep step : current) {
                if (TERMINAL_STEP.contains(step.getOrchestrationStatus())) continue;
                if (ACTIVE_STEP.contains(step.getOrchestrationStatus())
                        && !"RECONCILING".equals(step.getOrchestrationStatus())) {
                    step.setOrchestrationStatus("RECONCILING");
                    step.setUpdateBy(operator);
                    step.setUpdateTime(now);
                    if (steps.updateById(step) != 1)
                        throw new ServiceException("Assistant Skill reconciliation state has changed");
                }
            }
            run.setStatus("RECONCILING");
            run.setStage("WAIT_TASK_RECONCILIATION");
            run.setUpdateBy(operator);
            run.setUpdateTime(now);
            if (runs.updateById(run) != 1)
                throw new ServiceException("Assistant Skill reconciliation state has changed");
        });
    }

    private void requireReplanTicket(Long assistantRuntimeRunId, MediaTaskCancellationRequest cancellation) {
        if (cancellation == null
                || cancellation.purpose() != MediaTaskCancellationPurpose.REPLAN
                || !Objects.equals(assistantRuntimeRunId, cancellation.expectedRuntimeRunId())
                || cancellation.expectedRuntimeRunFencingToken() == null
                || cancellation.leaseOwner() == null
                || cancellation.leaseOwner().isBlank()
                || cancellation.replanIntentId() == null
                || cancellation.replanIntentStateRevision() == null
                || cancellation.replanCommandId() == null) {
            throw new ServiceException("Assistant Skill REPLAN ticket is invalid");
        }
    }

    private RuntimeReplanCancellationAuthorizationPort.ReplanCancellationIdentity lockReplanAuthorization(
            MediaTaskCancellationRequest cancellation) {
        RightHandRuntimeRun discovered = assistantRuns.selectById(cancellation.expectedRuntimeRunId());
        if (discovered == null || discovered.getSessionId() == null || discovered.getUserId() == null) {
            throw new ServiceException("Assistant REPLAN runtime is unavailable");
        }
        return replanCancellationAuthorization.lockAndVerify(
                new RuntimeReplanCancellationAuthorizationPort.ReplanCancellationAuthorizationRequest(
                        discovered.getId(),
                        discovered.getSessionId(),
                        discovered.getUserId(),
                        cancellation.leaseOwner(),
                        cancellation.expectedRuntimeRunFencingToken(),
                        cancellation.replanIntentId(),
                        cancellation.replanIntentStateRevision(),
                        cancellation.replanCommandId()));
    }

    private RightHandSkillRun lockRun(Long runId) {
        RightHandSkillRun run = runs
                .selectList(Wrappers.<RightHandSkillRun>lambdaQuery()
                        .eq(RightHandSkillRun::getId, runId)
                        .eq(RightHandSkillRun::getDelFlag, NORMAL)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (run == null) throw new ServiceException("Assistant Skill invocation is unavailable");
        return run;
    }

    private void lockRuntimeParents(Long skillRunId, MediaTaskCancellationRequest cancellation) {
        RightHandSkillRun route = runs.selectById(skillRunId);
        if (route == null || !NORMAL.equals(route.getDelFlag())) {
            throw new ServiceException("Assistant Skill invocation is unavailable");
        }
        AssistantSkillBudgetEnvelope envelope = envelope(route);
        RightHandRuntimeApproval approval = assistantApprovals
                .selectList(Wrappers.<RightHandRuntimeApproval>lambdaQuery()
                        .eq(RightHandRuntimeApproval::getId, envelope.getApprovalId())
                        .eq(RightHandRuntimeApproval::getRunId, cancellation.expectedRuntimeRunId())
                        .eq(RightHandRuntimeApproval::getDelFlag, NORMAL)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        RightHandRuntimeRunStep outerStep = assistantSteps
                .selectList(Wrappers.<RightHandRuntimeRunStep>lambdaQuery()
                        .eq(RightHandRuntimeRunStep::getId, envelope.getAssistantParentStepId())
                        .eq(RightHandRuntimeRunStep::getRunId, cancellation.expectedRuntimeRunId())
                        .eq(RightHandRuntimeRunStep::getDelFlag, NORMAL)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (approval == null
                || outerStep == null
                || !Objects.equals(outerStep.getApprovalId(), approval.getId())
                || !Objects.equals(outerStep.getChildRunId(), skillRunId)
                || !"ASSISTANT_SKILL".equals(outerStep.getOperationKind())) {
            throw new ServiceException("Assistant Skill runtime parent identity is unavailable");
        }
    }

    private RightHandSkillRunStep lockStep(Long runId, Long stepId) {
        RightHandSkillRunStep step = steps
                .selectList(Wrappers.<RightHandSkillRunStep>lambdaQuery()
                        .eq(RightHandSkillRunStep::getId, stepId)
                        .eq(RightHandSkillRunStep::getRunId, runId)
                        .eq(RightHandSkillRunStep::getDelFlag, NORMAL)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (step == null) throw new ServiceException("Assistant Skill step is unavailable");
        return step;
    }

    private RightHandSkillRunTaskLink lockLink(Long runId, Long stepId, Long taskId) {
        RightHandSkillRunTaskLink link = taskLinks
                .selectList(Wrappers.<RightHandSkillRunTaskLink>lambdaQuery()
                        .eq(RightHandSkillRunTaskLink::getRunId, runId)
                        .eq(RightHandSkillRunTaskLink::getStepId, stepId)
                        .eq(RightHandSkillRunTaskLink::getMediaTaskId, taskId)
                        .eq(RightHandSkillRunTaskLink::getDelFlag, NORMAL)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (link == null) throw new ServiceException("Assistant Skill task binding is unavailable");
        return link;
    }

    private RightHandMediaTask requireTask(RightHandSkillRun run, RightHandSkillRunTaskLink link) {
        RightHandMediaTask task = mediaTasks.selectById(link.getMediaTaskId());
        if (task == null
                || !Objects.equals(task.getUserId(), run.getUserId())
                || !Objects.equals(task.getBizTaskId(), run.getId())
                || !"SKILL_RUNTIME_STEP".equals(task.getBizTaskType())
                || !Objects.equals(link.getRunId(), run.getId())
                || !Objects.equals(task.getId(), link.getMediaTaskId())
                || !Objects.equals(task.getIdempotencyKey(), link.getLogicalCallKey()))
            throw new ServiceException("Assistant Skill media task identity is invalid");
        return task;
    }

    private AssistantSkillBudgetEnvelope envelope(RightHandSkillRun run) {
        try {
            com.alibaba.fastjson2.JSONObject input = com.alibaba.fastjson2.JSON.parseObject(run.getInputJson());
            AssistantSkillBudgetEnvelope value = input == null
                    ? null
                    : input.getObject("assistantBudgetEnvelope", AssistantSkillBudgetEnvelope.class);
            AssistantSkillBudgetIdentity.validate(value);
            if (!AssistantSkillBudgetIdentity.INVOKE_SOURCE.equals(run.getInvokeSource())
                    || !Objects.equals(value.getSkillVersionId(), run.getSkillVersionId())
                    || !Objects.equals(value.getPayerUserId(), run.getUserId()))
                throw new ServiceException("Skill budget envelope identity changed");
            return value;
        } catch (RuntimeException invalid) {
            throw new ServiceException("Skill budget identity is invalid");
        }
    }

    private record LinkedTask(RightHandSkillRunStep step, RightHandSkillRunTaskLink link) {}

    private record SkillTaskGraph(List<LinkedTask> linked, List<RightHandSkillRunStep> unlinkedActive) {}
}
