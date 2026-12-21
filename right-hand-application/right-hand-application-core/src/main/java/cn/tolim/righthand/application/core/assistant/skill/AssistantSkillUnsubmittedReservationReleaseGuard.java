package cn.tolim.righthand.application.core.assistant.skill;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.billing.admission.ReleaseEvidence;
import cn.tolim.righthand.application.core.billing.admission.ReleaseOutcome;
import cn.tolim.righthand.application.core.billing.admission.ReservationIdentity;
import cn.tolim.righthand.application.core.billing.admission.UnsubmittedReservationReleaseGuard;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetContext;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetRequests.ReleaseUnsubmittedReservationRequest;
import cn.tolim.righthand.application.core.media.admission.MediaTaskCancellationPurpose;
import cn.tolim.righthand.application.core.media.admission.MediaTaskCancellationRequest;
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
import cn.tolim.righthand.application.core.skill.executor.SkillExecutionContext;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillRunMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillRunStepMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillRunTaskLinkMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.Date;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class AssistantSkillUnsubmittedReservationReleaseGuard implements UnsubmittedReservationReleaseGuard {
    public static final String OPERATION_KIND = "SKILL_TEXT";
    private static final String NORMAL = "0";

    private final RightHandRuntimeRunMapper runtimeRuns;
    private final RightHandRuntimeApprovalMapper runtimeApprovals;
    private final RightHandRuntimeRunStepMapper runtimeSteps;
    private final RightHandSkillRunMapper skillRuns;
    private final RightHandSkillRunStepMapper skillSteps;
    private final RightHandSkillRunTaskLinkMapper taskLinks;
    private final RightHandMediaTaskMapper mediaTasks;
    private final RuntimeReplanCancellationAuthorizationPort replanCancellationAuthorization;

    @Override
    public boolean supports(String persistedOperationKind) {
        return OPERATION_KIND.equals(persistedOperationKind);
    }

    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void markNotEntered(SkillExecutionContext execution, BillingBudgetContext budget, String evidenceCode) {
        requireExecution(execution, budget);
        Locked locked = lockGraph(
                execution.getRun().getId(),
                execution.getStep().getId(),
                budget.getRuntimeRunId(),
                execution.getAssistantBudgetEnvelope());
        validateCurrentTicket(locked, execution, budget);
        if (!"PLANNED".equals(locked.skillStep().getOrchestrationStatus())
                || findLink(locked.skillStep().getId(), budget.getLogicalCallKey()) != null
                || findTask(locked.skillRun(), budget.getLogicalCallKey()) != null) {
            throw new ServiceException("Skill submission already has durable intent");
        }
        JSONObject checkpoint = checkpoint(locked.skillStep());
        checkpoint.put("billingAuthorizationId", budget.getAuthorizationId());
        checkpoint.put("billingAuthorizationRevision", budget.getAuthorizationRevision());
        checkpoint.put("billingReservationId", budget.getReservationId());
        checkpoint.put("billingReservationRevision", budget.getReservationRevision());
        checkpoint.put("logicalCallKey", budget.getLogicalCallKey());
        checkpoint.put("submissionEvidenceCode", safeCode(evidenceCode));
        locked.skillStep().setCheckpointJson(JSON.toJSONString(checkpoint));
        locked.skillStep().setOrchestrationStatus("FAILED_PRETASK");
        locked.skillStep().setUpdateBy("skill:" + locked.skillRun().getId());
        locked.skillStep().setUpdateTime(new Date());
        if (skillSteps.updateById(locked.skillStep()) != 1) {
            throw new ServiceException("Skill not-entered evidence changed");
        }
    }

    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void markReplanNotSubmitted(
            Long skillRunId,
            Long skillStepId,
            ReleaseUnsubmittedReservationRequest release,
            MediaTaskCancellationRequest cancellation) {
        if (skillRunId == null
                || skillStepId == null
                || release == null
                || cancellation == null
                || cancellation.purpose() != MediaTaskCancellationPurpose.REPLAN
                || !Objects.equals(release.getRuntimeRunId(), cancellation.expectedRuntimeRunId())
                || !Objects.equals(release.getRuntimeStepId(), skillStepId)
                || !OPERATION_KIND.equals(release.getOperationKind())) {
            throw new ServiceException("Skill REPLAN reservation evidence is invalid");
        }
        RightHandSkillRun routeRun = skillRuns.selectById(skillRunId);
        if (routeRun == null || !NORMAL.equals(routeRun.getDelFlag())) {
            throw new ServiceException("Skill run is unavailable");
        }
        AssistantSkillBudgetEnvelope envelope = envelope(routeRun);
        authorizeReplan(release.getRuntimeRunId(), routeRun.getUserId(), cancellation);
        Locked locked = lockGraph(skillRunId, skillStepId, release.getRuntimeRunId(), envelope);
        if (Boolean.TRUE.equals(locked.runtimeRun().getStopRequested())
                || !"PAUSING".equals(locked.runtimeRun().getStatus())
                || !"USER_REQUEST".equals(locked.runtimeRun().getPauseReason())
                || !java.util.Set.of("CANCEL_FOR_REPLAN", "WAIT_REPLAN_RECONCILIATION")
                        .contains(locked.runtimeRun().getNextAction())
                || !Objects.equals(locked.runtimeRun().getFencingToken(), cancellation.expectedRuntimeRunFencingToken())
                || !Objects.equals(locked.runtimeRun().getLeaseOwner(), cancellation.leaseOwner())
                || locked.runtimeRun().getLeaseUntil() == null
                || !locked.runtimeRun().getLeaseUntil().after(new Date())
                || !Objects.equals(locked.skillRun().getUserId(), release.getPayerUserId())
                || !Objects.equals(locked.approval().getId(), envelope.getApprovalId())
                || !Objects.equals(locked.skillStep().getWorkflowAttempt(), release.getAttemptNo())
                || !Objects.equals(
                        AssistantSkillBudgetIdentity.stableStepKey(envelope, locked.skillStep()),
                        release.getStableStepKey())
                || !java.util.Set.of("PLANNED", "RECONCILING")
                        .contains(locked.skillStep().getOrchestrationStatus())
                || findLink(skillStepId, release.getLogicalCallKey()) != null
                || findTask(locked.skillRun(), release.getLogicalCallKey()) != null) {
            throw new ServiceException("Skill REPLAN reservation is not releasable");
        }
        JSONObject checkpoint = checkpoint(locked.skillStep());
        checkpoint.put("billingAuthorizationId", release.getAuthorizationId());
        checkpoint.put("billingAuthorizationRevision", release.getAuthorizationRevision());
        checkpoint.put("billingReservationId", release.getReservationId());
        checkpoint.put("billingReservationRevision", release.getExpectedReservationRevision());
        checkpoint.put("logicalCallKey", release.getLogicalCallKey());
        checkpoint.put("submissionEvidenceCode", "SKILL_REPLAN_CANCELLED_BEFORE_TASK_INTENT");
        checkpoint.put("cancellationPurpose", MediaTaskCancellationPurpose.REPLAN.name());
        checkpoint.put("replanIntentId", cancellation.replanIntentId());
        checkpoint.put("replanIntentStateRevision", cancellation.replanIntentStateRevision());
        checkpoint.put("replanCommandId", cancellation.replanCommandId());
        checkpoint.put("runFencingToken", cancellation.expectedRuntimeRunFencingToken());
        checkpoint.put("leaseOwner", cancellation.leaseOwner());
        locked.skillStep().setCheckpointJson(JSON.toJSONString(checkpoint));
        locked.skillStep().setOrchestrationStatus("FAILED_PRETASK");
        locked.skillStep().setUpdateBy("replan:" + cancellation.replanIntentId());
        locked.skillStep().setUpdateTime(new Date());
        if (skillSteps.updateById(locked.skillStep()) != 1) {
            throw new ServiceException("Skill REPLAN evidence changed");
        }
    }

    @Override
    public ReleaseEvidence lockAndVerify(ReleaseUnsubmittedReservationRequest request, ReservationIdentity persisted) {
        if (request == null || persisted == null || !sameRequest(request, persisted)) {
            throw new ServiceException("Skill reservation release identity changed");
        }
        RightHandSkillRunStep routeStep = skillSteps.selectById(persisted.runtimeStepId());
        if (routeStep == null) throw new ServiceException("Skill step is unavailable");
        RightHandSkillRun routeRun = skillRuns.selectById(routeStep.getRunId());
        if (routeRun == null) throw new ServiceException("Skill run is unavailable");
        AssistantSkillBudgetEnvelope envelope = envelope(routeRun);
        JSONObject routingCheckpoint = checkpoint(routeStep);
        if (MediaTaskCancellationPurpose.REPLAN.name().equals(routingCheckpoint.getString("cancellationPurpose"))) {
            authorizeReplan(
                    persisted.runtimeRunId(),
                    routeRun.getUserId(),
                    new MediaTaskCancellationRequest(
                            null,
                            MediaTaskCancellationPurpose.REPLAN,
                            persisted.runtimeRunId(),
                            routingCheckpoint.getLong("runFencingToken"),
                            routingCheckpoint.getString("leaseOwner"),
                            routingCheckpoint.getLong("replanIntentId"),
                            routingCheckpoint.getLong("replanIntentStateRevision"),
                            routingCheckpoint.getLong("replanCommandId")));
        }
        Locked locked = lockGraph(routeRun.getId(), persisted.runtimeStepId(), persisted.runtimeRunId(), envelope);
        JSONObject checkpoint = checkpoint(locked.skillStep());
        if (!Objects.equals(locked.skillRun().getUserId(), request.getPayerUserId())
                || !Objects.equals(locked.skillStep().getId(), persisted.runtimeStepId())
                || !Objects.equals(
                        AssistantSkillBudgetIdentity.stableStepKey(envelope, locked.skillStep()),
                        persisted.stableStepKey())
                || !Objects.equals(locked.skillStep().getWorkflowAttempt(), persisted.attemptNo())
                || !Objects.equals(checkpoint.getLong("billingAuthorizationId"), persisted.authorizationId())
                || !Objects.equals(
                        checkpoint.getLong("billingAuthorizationRevision"), persisted.authorizationRevision())
                || !Objects.equals(checkpoint.getLong("billingReservationId"), persisted.reservationId())
                || !Objects.equals(checkpoint.getString("logicalCallKey"), persisted.logicalCallKey())
                || !"FAILED_PRETASK".equals(locked.skillStep().getOrchestrationStatus())
                || findLink(locked.skillStep().getId(), persisted.logicalCallKey()) != null
                || findTask(locked.skillRun(), persisted.logicalCallKey()) != null) {
            throw new ServiceException("Skill reservation is not releasable");
        }
        return new ReleaseEvidence(
                locked.skillRun().getUserId(),
                persisted.runtimeRunId(),
                locked.skillStep().getId(),
                persisted.stableStepKey(),
                envelope.getApprovalId(),
                locked.skillStep().getWorkflowAttempt(),
                OPERATION_KIND,
                persisted.logicalCallKey(),
                AssistantSkillBudgetIdentity.BIZ_TASK_TYPE,
                locked.skillRun().getId());
    }

    @Override
    public void recordOutcome(ReleaseEvidence evidence, ReleaseOutcome outcome) {
        RightHandSkillRun run = lockSkillRun(evidence.bizTaskId());
        RightHandSkillRunStep step = lockSkillStep(run.getId(), evidence.runtimeStepId());
        if (!Objects.equals(step.getWorkflowAttempt(), evidence.attemptNo())
                || !Objects.equals(
                        AssistantSkillBudgetIdentity.stableStepKey(envelope(run), step), evidence.stableStepKey())
                || findLink(step.getId(), evidence.logicalCallKey()) != null
                || findTask(run, evidence.logicalCallKey()) != null) {
            throw new ServiceException("Skill release outcome identity changed");
        }
        JSONObject checkpoint = checkpoint(step);
        checkpoint.put("billingReleaseState", outcome.name());
        step.setCheckpointJson(JSON.toJSONString(checkpoint));
        boolean replan = MediaTaskCancellationPurpose.REPLAN.name().equals(checkpoint.getString("cancellationPurpose"));
        step.setOrchestrationStatus(
                outcome == ReleaseOutcome.RELEASED ? (replan ? "CANCELLED" : "FAILED") : "RECONCILING");
        step.setUpdateBy("skill:" + run.getId());
        step.setUpdateTime(new Date());
        if (skillSteps.updateById(step) != 1) {
            throw new ServiceException("Skill release outcome changed");
        }
        if (outcome == ReleaseOutcome.RECONCILING
                && !java.util.Set.of("SUCCEEDED", "FAILED", "CANCELED").contains(run.getStatus())) {
            run.setStatus("RECONCILING");
            run.setStage("WAIT_TASK_RECONCILIATION");
            run.setUpdateBy("skill:" + run.getId());
            run.setUpdateTime(new Date());
            if (skillRuns.updateById(run) != 1) {
                throw new ServiceException("Skill reconciliation state changed");
            }
        }
    }

    private Locked lockGraph(
            Long skillRunId, Long skillStepId, Long runtimeRunId, AssistantSkillBudgetEnvelope envelope) {
        RightHandRuntimeRun runtimeRun = runtimeRuns
                .selectList(Wrappers.<RightHandRuntimeRun>lambdaQuery()
                        .eq(RightHandRuntimeRun::getId, runtimeRunId)
                        .eq(RightHandRuntimeRun::getDelFlag, NORMAL)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        RightHandRuntimeApproval approval = runtimeApprovals
                .selectList(Wrappers.<RightHandRuntimeApproval>lambdaQuery()
                        .eq(RightHandRuntimeApproval::getId, envelope.getApprovalId())
                        .eq(RightHandRuntimeApproval::getRunId, runtimeRunId)
                        .eq(RightHandRuntimeApproval::getDelFlag, NORMAL)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        RightHandRuntimeRunStep runtimeStep = runtimeSteps
                .selectList(Wrappers.<RightHandRuntimeRunStep>lambdaQuery()
                        .eq(RightHandRuntimeRunStep::getId, envelope.getAssistantParentStepId())
                        .eq(RightHandRuntimeRunStep::getRunId, runtimeRunId)
                        .eq(RightHandRuntimeRunStep::getDelFlag, NORMAL)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        RightHandSkillRun skillRun = lockSkillRun(skillRunId);
        RightHandSkillRunStep skillStep = lockSkillStep(skillRun.getId(), skillStepId);
        if (runtimeRun == null || approval == null || runtimeStep == null) {
            throw new ServiceException("Skill release runtime identity is unavailable");
        }
        return new Locked(runtimeRun, approval, runtimeStep, skillRun, skillStep, envelope(skillRun));
    }

    private RuntimeReplanCancellationAuthorizationPort.ReplanCancellationIdentity authorizeReplan(
            Long runtimeRunId, Long userId, MediaTaskCancellationRequest cancellation) {
        if (cancellation == null
                || cancellation.purpose() != MediaTaskCancellationPurpose.REPLAN
                || !Objects.equals(runtimeRunId, cancellation.expectedRuntimeRunId())
                || cancellation.expectedRuntimeRunFencingToken() == null
                || StrUtil.isBlank(cancellation.leaseOwner())
                || cancellation.replanIntentId() == null
                || cancellation.replanIntentStateRevision() == null
                || cancellation.replanCommandId() == null) {
            throw new ServiceException("Skill REPLAN authorization is invalid");
        }
        RightHandRuntimeRun discovered = runtimeRuns.selectById(runtimeRunId);
        if (discovered == null || discovered.getSessionId() == null) {
            throw new ServiceException("Assistant REPLAN runtime is unavailable");
        }
        return replanCancellationAuthorization.lockAndVerify(
                new RuntimeReplanCancellationAuthorizationPort.ReplanCancellationAuthorizationRequest(
                        runtimeRunId,
                        discovered.getSessionId(),
                        userId,
                        cancellation.leaseOwner(),
                        cancellation.expectedRuntimeRunFencingToken(),
                        cancellation.replanIntentId(),
                        cancellation.replanIntentStateRevision(),
                        cancellation.replanCommandId()));
    }

    private RightHandSkillRun lockSkillRun(Long runId) {
        RightHandSkillRun run = skillRuns
                .selectList(Wrappers.<RightHandSkillRun>lambdaQuery()
                        .eq(RightHandSkillRun::getId, runId)
                        .eq(RightHandSkillRun::getDelFlag, NORMAL)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (run == null) throw new ServiceException("Skill run is unavailable");
        return run;
    }

    private RightHandSkillRunStep lockSkillStep(Long runId, Long stepId) {
        RightHandSkillRunStep step = skillSteps
                .selectList(Wrappers.<RightHandSkillRunStep>lambdaQuery()
                        .eq(RightHandSkillRunStep::getId, stepId)
                        .eq(RightHandSkillRunStep::getRunId, runId)
                        .eq(RightHandSkillRunStep::getDelFlag, NORMAL)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (step == null) throw new ServiceException("Skill step is unavailable");
        return step;
    }

    private void validateCurrentTicket(Locked locked, SkillExecutionContext execution, BillingBudgetContext budget) {
        AssistantSkillBudgetEnvelope envelope = locked.envelope();
        if (!Objects.equals(execution.getRun().getId(), locked.skillRun().getId())
                || !Objects.equals(
                        execution.getStep().getId(), locked.skillStep().getId())
                || !Objects.equals(
                        locked.runtimeRun().getUserId(), locked.skillRun().getUserId())
                || Boolean.TRUE.equals(locked.runtimeRun().getStopRequested())
                || !Objects.equals(locked.runtimeRun().getFencingToken(), budget.getRuntimeRunFencingToken())
                || !Objects.equals(locked.runtimeStep().getFencingToken(), budget.getRuntimeStepFencingToken())
                || !Objects.equals(envelope.getAssistantRuntimeRunFencingToken(), budget.getRuntimeRunFencingToken())
                || !Objects.equals(envelope.getAssistantParentStepFencingToken(), budget.getRuntimeStepFencingToken())
                || !Objects.equals(locked.approval().getId(), envelope.getApprovalId())
                || !Objects.equals(locked.approval().getBillingAuthorizationId(), budget.getAuthorizationId())
                || !Objects.equals(
                        locked.approval().getBillingAuthorizationRevision(), budget.getAuthorizationRevision())
                || !"SUBMITTING".equals(locked.runtimeStep().getStatus())
                || !"ACCEPTED".equals(locked.runtimeStep().getProviderAcceptanceState())
                || !Objects.equals(budget.getRuntimeStepId(), locked.skillStep().getId())
                || !Objects.equals(
                        budget.getStableStepKey(),
                        AssistantSkillBudgetIdentity.stableStepKey(envelope, locked.skillStep()))
                || !Objects.equals(budget.getAttemptNo(), locked.skillStep().getWorkflowAttempt())
                || !Objects.equals(budget.getLogicalCallKey(), execution.getLogicalCallKey())) {
            throw new ServiceException("Skill not-entered ticket is stale");
        }
    }

    private void requireExecution(SkillExecutionContext execution, BillingBudgetContext budget) {
        if (execution == null
                || execution.getRun() == null
                || execution.getStep() == null
                || execution.getAssistantBudgetEnvelope() == null
                || budget == null
                || !budget.isRunAuthorizationMode()
                || budget.getReservationId() == null
                || budget.getReservationRevision() == null
                || StrUtil.isBlank(budget.getLogicalCallKey())) {
            throw new ServiceException("Skill not-entered evidence is invalid");
        }
    }

    private RightHandSkillRunTaskLink findLink(Long stepId, String logicalCallKey) {
        return taskLinks
                .selectList(Wrappers.<RightHandSkillRunTaskLink>lambdaQuery()
                        .eq(RightHandSkillRunTaskLink::getStepId, stepId)
                        .eq(RightHandSkillRunTaskLink::getLogicalCallKey, logicalCallKey)
                        .eq(RightHandSkillRunTaskLink::getDelFlag, NORMAL)
                        .last("LIMIT 1 FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
    }

    private RightHandMediaTask findTask(RightHandSkillRun run, String logicalCallKey) {
        return mediaTasks.selectByAssistantOperationForUpdate(
                run.getUserId(), AssistantSkillBudgetIdentity.BIZ_TASK_TYPE, run.getId(), logicalCallKey);
    }

    private AssistantSkillBudgetEnvelope envelope(RightHandSkillRun run) {
        try {
            JSONObject input = JSON.parseObject(run.getInputJson());
            AssistantSkillBudgetEnvelope envelope = input == null
                    ? null
                    : input.getObject("assistantBudgetEnvelope", AssistantSkillBudgetEnvelope.class);
            AssistantSkillBudgetIdentity.validate(envelope);
            return envelope;
        } catch (RuntimeException invalid) {
            throw new ServiceException("Skill budget identity is invalid");
        }
    }

    private JSONObject checkpoint(RightHandSkillRunStep step) {
        try {
            JSONObject value = StrUtil.isBlank(step.getCheckpointJson())
                    ? new JSONObject()
                    : JSON.parseObject(step.getCheckpointJson());
            return value == null ? new JSONObject() : value;
        } catch (RuntimeException invalid) {
            throw new ServiceException("Skill checkpoint is invalid");
        }
    }

    private boolean sameRequest(ReleaseUnsubmittedReservationRequest request, ReservationIdentity persisted) {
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

    private String safeCode(String value) {
        return StrUtil.isBlank(value) ? "SKILL_MEDIA_NOT_ENTERED" : StrUtil.sub(value, 0, 80);
    }

    private record Locked(
            RightHandRuntimeRun runtimeRun,
            RightHandRuntimeApproval approval,
            RightHandRuntimeRunStep runtimeStep,
            RightHandSkillRun skillRun,
            RightHandSkillRunStep skillStep,
            AssistantSkillBudgetEnvelope envelope) {}
}
