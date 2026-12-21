package cn.tolim.righthand.application.core.assistant.skill;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.assistant.budget.AssistantBudgetOperationScope;
import cn.tolim.righthand.application.core.assistant.service.AssistantBudgetPolicyService;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetContext;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetRequests.SubmissionClaimRequest;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetViews.SubmissionClaimResult;
import cn.tolim.righthand.application.core.billing.model.BillingSnapshot;
import cn.tolim.righthand.application.core.billing.service.AssistantBillingBudgetService;
import cn.tolim.righthand.application.core.media.admission.MediaSubmissionAdmissionDecision;
import cn.tolim.righthand.application.core.media.admission.MediaSubmissionAdmissionHandler;
import cn.tolim.righthand.application.core.media.admission.MediaTaskCancellationAdmissionDecision;
import cn.tolim.righthand.application.core.media.admission.MediaTaskCancellationAdmissionHandler;
import cn.tolim.righthand.application.core.media.admission.MediaTaskCancellationPurpose;
import cn.tolim.righthand.application.core.media.admission.MediaTaskCancellationRequest;
import cn.tolim.righthand.application.core.media.admission.MediaTaskIntentAdmissionDecision;
import cn.tolim.righthand.application.core.media.admission.MediaTaskIntentAdmissionHandler;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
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
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.Date;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class AssistantSkillSubmissionAdmissionHandler
        implements MediaSubmissionAdmissionHandler,
                MediaTaskIntentAdmissionHandler,
                MediaTaskCancellationAdmissionHandler {
    private static final String NORMAL = "0";
    private static final Set<String> TERMINAL_STEP = Set.of("OUTPUT_READY", "FAILED", "CANCELLED");
    private final RightHandSkillRunMapper runMapper;
    private final RightHandSkillRunStepMapper stepMapper;
    private final RightHandSkillRunTaskLinkMapper taskLinkMapper;
    private final RightHandRuntimeRunMapper runtimeRunMapper;
    private final RightHandRuntimeApprovalMapper runtimeApprovalMapper;
    private final RightHandRuntimeRunStepMapper runtimeStepMapper;
    private final AssistantBillingBudgetService budgetService;
    private final AssistantBudgetPolicyService budgetPolicyService;
    private final RuntimeReplanCancellationAuthorizationPort replanCancellationAuthorization;

    @Override
    public String supportedBizTaskType() {
        return AssistantSkillBudgetIdentity.BIZ_TASK_TYPE;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public MediaTaskIntentAdmissionDecision claimBeforeCommit(RightHandMediaTask task, BillingBudgetContext context) {
        validateIntent(task, context);
        AssistantSkillBudgetEnvelope routing = routeEnvelope(task.getBizTaskId());
        RightHandRuntimeRun outerRun = lockOuterRun(context.getRuntimeRunId());
        RightHandRuntimeApproval approval = lockOuterApproval(outerRun.getId(), routing.getApprovalId());
        RightHandRuntimeRunStep outerStep =
                lockOuterStep(outerRun.getId(), routing.getAssistantParentStepId(), approval.getId());
        RightHandSkillRun run = lockRun(task.getBizTaskId());
        AssistantSkillBudgetEnvelope envelope = envelope(run);
        RightHandSkillRunStep step = lockStep(run.getId(), context.getRuntimeStepId());
        validateIntentIdentity(task, context, outerRun, approval, outerStep, run, step, envelope);

        RightHandSkillRunTaskLink existing = lockLinkByLogicalCall(step.getId(), context.getLogicalCallKey());
        if (existing != null) {
            return sameTaskLink(existing, run, step, task, context)
                    ? MediaTaskIntentAdmissionDecision.REPLAY_EXISTING
                    : MediaTaskIntentAdmissionDecision.RECONCILE_ONLY;
        }
        if (!"RUNNING".equals(run.getStatus()) || !"PLANNED".equals(step.getOrchestrationStatus())) {
            return MediaTaskIntentAdmissionDecision.RECONCILE_ONLY;
        }

        Date now = new Date();
        RightHandSkillRunTaskLink link = new RightHandSkillRunTaskLink();
        link.setRunId(run.getId());
        link.setStepId(step.getId());
        link.setStepExecutionId(step.getStepExecutionId());
        link.setWorkflowAttempt(step.getWorkflowAttempt());
        link.setLogicalCallKey(context.getLogicalCallKey());
        link.setMediaTaskId(task.getId());
        link.setDelFlag(NORMAL);
        link.setCreateBy("skill:" + run.getId());
        link.setCreateTime(now);
        if (taskLinkMapper.insert(link) != 1) {
            throw new ServiceException("Skill task intent was not persisted");
        }
        step.setOrchestrationStatus("WAITING_TASK");
        step.setUpdateBy("skill:" + run.getId());
        step.setUpdateTime(now);
        if (stepMapper.updateById(step) != 1) {
            throw new ServiceException("Skill task intent state has changed");
        }
        return MediaTaskIntentAdmissionDecision.PERSIST_NEW;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MediaSubmissionAdmissionDecision claimBeforeProvider(RightHandMediaTask task, BillingSnapshot snapshot) {
        validateSnapshot(task, snapshot);
        AssistantSkillBudgetEnvelope routing = routeEnvelope(task.getBizTaskId());
        RightHandRuntimeRun outerRun = lockOuterRun(snapshot.getRuntimeRunId());
        RightHandRuntimeApproval outerApproval = lockOuterApproval(outerRun.getId(), routing.getApprovalId());
        RightHandRuntimeRunStep outerStep =
                lockOuterStep(outerRun.getId(), routing.getAssistantParentStepId(), outerApproval.getId());
        RightHandSkillRun run = lockRun(task.getBizTaskId());
        AssistantSkillBudgetEnvelope envelope = envelope(run);
        RightHandSkillRunStep step = lockStep(run.getId(), snapshot.getRuntimeStepId());
        RightHandSkillRunTaskLink link = lockLink(step.getId(), task.getId());
        validateIdentity(task, snapshot, run, step, link, envelope);
        validateOuterProviderIdentity(outerRun, outerApproval, outerStep, envelope, task);
        AssistantBudgetOperationScope approvedScope = providerScope(envelope, task, run, snapshot);
        budgetPolicyService.assertProviderSubmission(
                envelope.getAssistantRuntimeRunId(),
                envelope.getBillingAuthorizationId(),
                envelope.getBillingAuthorizationRevision(),
                approvedScope);
        if ("INFLIGHT".equals(step.getOrchestrationStatus()) || "RECONCILING".equals(step.getOrchestrationStatus())) {
            return MediaSubmissionAdmissionDecision.RECONCILE_ONLY;
        }
        if (Boolean.TRUE.equals(outerRun.getStopRequested())) {
            return MediaSubmissionAdmissionDecision.RECONCILE_ONLY;
        }
        if (!Boolean.TRUE.equals(outerRun.getStopRequested())
                && Set.of("PAUSING", "PAUSED").contains(outerRun.getStatus())
                && "WAITING_TASK".equals(step.getOrchestrationStatus())) {
            return MediaSubmissionAdmissionDecision.DEFER_UNTIL_RESUME;
        }
        if (!"RUNNING".equals(run.getStatus()) || !"WAITING_TASK".equals(step.getOrchestrationStatus())) {
            throw new ServiceException("Skill submission state has changed");
        }
        step.setOrchestrationStatus("INFLIGHT");
        step.setUpdateBy("skill:" + run.getId());
        step.setUpdateTime(new Date());
        if (stepMapper.updateById(step) != 1) {
            throw new ServiceException("Skill submission state has changed");
        }

        SubmissionClaimRequest claim = new SubmissionClaimRequest();
        claim.setAuthorizationId(snapshot.getBillingAuthorizationId());
        claim.setAuthorizationRevision(snapshot.getBillingAuthorizationRevision());
        claim.setReservationId(snapshot.getBillingReservationId());
        claim.setExpectedReservationRevision(snapshot.getBillingReservationRevision());
        claim.setRuntimeRunId(snapshot.getRuntimeRunId());
        claim.setRuntimeStepId(step.getId());
        claim.setStableStepKey(AssistantSkillBudgetIdentity.stableStepKey(envelope, step));
        claim.setAttemptNo(step.getWorkflowAttempt());
        claim.setLogicalCallKey(link.getLogicalCallKey());
        claim.setMediaTaskId(task.getId());
        claim.setOperator("skill:" + run.getId());
        SubmissionClaimResult result = budgetService.claimSubmission(claim);
        if (result == null || (!result.isNewlyClaimed() && !result.isAlreadyInflight())) {
            throw new ServiceException("Skill budget claim failed");
        }
        return result.isNewlyClaimed()
                ? MediaSubmissionAdmissionDecision.PROCEED_NEW_CLAIM
                : MediaSubmissionAdmissionDecision.RECONCILE_ONLY;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public MediaTaskCancellationAdmissionDecision claimCancellation(
            RightHandMediaTask task, BillingSnapshot snapshot, MediaTaskCancellationRequest request) {
        validateSnapshot(task, snapshot);
        AssistantSkillBudgetEnvelope routing = routeEnvelope(task.getBizTaskId());
        RightHandRuntimeRun discoveredOuterRun = runtimeRunMapper.selectById(snapshot.getRuntimeRunId());
        RuntimeReplanCancellationAuthorizationPort.ReplanCancellationIdentity replanIdentity =
                authorizeReplanCancellation(task, snapshot, request, discoveredOuterRun);
        RightHandRuntimeRun outerRun = lockOuterRun(snapshot.getRuntimeRunId());
        RightHandRuntimeApproval outerApproval = lockOuterApproval(outerRun.getId(), routing.getApprovalId());
        RightHandRuntimeRunStep outerStep =
                lockOuterStep(outerRun.getId(), routing.getAssistantParentStepId(), outerApproval.getId());
        RightHandSkillRun run = lockRun(task.getBizTaskId());
        AssistantSkillBudgetEnvelope envelope = envelope(run);
        RightHandSkillRunStep step = lockStep(run.getId(), snapshot.getRuntimeStepId());
        RightHandSkillRunTaskLink link = lockLink(step.getId(), task.getId());
        validateIdentity(task, snapshot, run, step, link, envelope);
        validateOuterProviderIdentity(outerRun, outerApproval, outerStep, envelope, task);
        if (!purposeAllowsCancellation(outerRun, request, replanIdentity)
                || !Set.of("RUNNING", "RECONCILING").contains(run.getStatus())
                || !Set.of("WAITING_TASK", "RECONCILING").contains(step.getOrchestrationStatus())
                || !Set.of(MediaTaskStatus.QUEUED.name(), MediaTaskStatus.PENDING.name())
                        .contains(task.getStatus())
                || StrUtil.isNotBlank(task.getProviderTaskId())
                || task.getUpstreamAcceptTime() != null) {
            return MediaTaskCancellationAdmissionDecision.RECONCILE_ONLY;
        }
        if (!budgetService.lockUnsubmittedCancellation(task)) {
            return MediaTaskCancellationAdmissionDecision.RECONCILE_ONLY;
        }
        return MediaTaskCancellationAdmissionDecision.CANCEL_NOT_SUBMITTED;
    }

    private RuntimeReplanCancellationAuthorizationPort.ReplanCancellationIdentity authorizeReplanCancellation(
            RightHandMediaTask task,
            BillingSnapshot snapshot,
            MediaTaskCancellationRequest request,
            RightHandRuntimeRun discoveredRun) {
        if (request == null || request.purpose() == null) {
            throw new ServiceException("Skill cancellation purpose is unavailable");
        }
        if (request.purpose() == MediaTaskCancellationPurpose.STOP) return null;
        if (!request.isReplan()
                || discoveredRun == null
                || discoveredRun.getSessionId() == null
                || !Objects.equals(request.expectedRuntimeRunId(), snapshot.getRuntimeRunId())) {
            return null;
        }
        try {
            return replanCancellationAuthorization.lockAndVerify(
                    new RuntimeReplanCancellationAuthorizationPort.ReplanCancellationAuthorizationRequest(
                            snapshot.getRuntimeRunId(),
                            discoveredRun.getSessionId(),
                            task.getUserId(),
                            request.leaseOwner(),
                            request.expectedRuntimeRunFencingToken(),
                            request.replanIntentId(),
                            request.replanIntentStateRevision(),
                            request.replanCommandId()));
        } catch (RuntimeException stale) {
            return null;
        }
    }

    private boolean purposeAllowsCancellation(
            RightHandRuntimeRun run,
            MediaTaskCancellationRequest request,
            RuntimeReplanCancellationAuthorizationPort.ReplanCancellationIdentity identity) {
        if (request == null || request.purpose() == null) return false;
        if (request.purpose() == MediaTaskCancellationPurpose.STOP) {
            return Boolean.TRUE.equals(run.getStopRequested());
        }
        return identity != null
                && !Boolean.TRUE.equals(run.getStopRequested())
                && "PAUSING".equals(run.getStatus())
                && "USER_REQUEST".equals(run.getPauseReason())
                && Set.of("CANCEL_FOR_REPLAN", "WAIT_REPLAN_RECONCILIATION").contains(run.getNextAction())
                && Objects.equals(run.getId(), request.expectedRuntimeRunId())
                && Objects.equals(run.getId(), identity.runId())
                && Objects.equals(run.getSessionId(), identity.sessionId())
                && Objects.equals(run.getFencingToken(), request.expectedRuntimeRunFencingToken())
                && Objects.equals(run.getLeaseOwner(), request.leaseOwner())
                && run.getLeaseUntil() != null
                && run.getLeaseUntil().after(new Date())
                && Objects.equals(identity.intentId(), request.replanIntentId())
                && Objects.equals(identity.intentStateRevision(), request.replanIntentStateRevision())
                && Objects.equals(identity.commandId(), request.replanCommandId());
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void markReconciliationRequired(RightHandMediaTask task, BillingSnapshot snapshot) {
        validateSnapshot(task, snapshot);
        RightHandSkillRun run = lockRun(task.getBizTaskId());
        AssistantSkillBudgetEnvelope envelope = envelope(run);
        RightHandSkillRunStep step = lockStep(run.getId(), snapshot.getRuntimeStepId());
        RightHandSkillRunTaskLink link = lockLink(step.getId(), task.getId());
        validateIdentity(task, snapshot, run, step, link, envelope);
        if (TERMINAL_STEP.contains(step.getOrchestrationStatus())) {
            return;
        }
        if (!Set.of("INFLIGHT", "RECONCILING").contains(step.getOrchestrationStatus())) {
            throw new ServiceException("Skill reconciliation state has changed");
        }
        Date now = new Date();
        if (!"RECONCILING".equals(step.getOrchestrationStatus())) {
            step.setOrchestrationStatus("RECONCILING");
            step.setUpdateBy("skill:" + run.getId());
            step.setUpdateTime(now);
            if (stepMapper.updateById(step) != 1) {
                throw new ServiceException("Skill reconciliation state has changed");
            }
        }
        if (!Set.of("SUCCEEDED", "FAILED", "CANCELED", "RECONCILING").contains(run.getStatus())) {
            run.setStatus("RECONCILING");
            run.setStage("WAIT_TASK_RECONCILIATION");
            run.setUpdateBy("skill:" + run.getId());
            run.setUpdateTime(now);
            if (runMapper.updateById(run) != 1) {
                throw new ServiceException("Skill reconciliation state has changed");
            }
        }
    }

    private RightHandRuntimeRun lockOuterRun(Long runId) {
        RightHandRuntimeRun run = runtimeRunMapper
                .selectList(Wrappers.<RightHandRuntimeRun>lambdaQuery()
                        .eq(RightHandRuntimeRun::getId, runId)
                        .eq(RightHandRuntimeRun::getDelFlag, NORMAL)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (run == null) throw new ServiceException("Assistant runtime is unavailable");
        return run;
    }

    private RightHandRuntimeApproval lockOuterApproval(Long runId, Long approvalId) {
        RightHandRuntimeApproval approval = runtimeApprovalMapper
                .selectList(Wrappers.<RightHandRuntimeApproval>lambdaQuery()
                        .eq(RightHandRuntimeApproval::getId, approvalId)
                        .eq(RightHandRuntimeApproval::getRunId, runId)
                        .eq(RightHandRuntimeApproval::getScopeKind, "PLAN_EXECUTION")
                        .eq(RightHandRuntimeApproval::getDelFlag, NORMAL)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (approval == null) throw new ServiceException("Assistant Skill approval is unavailable");
        return approval;
    }

    private RightHandRuntimeRunStep lockOuterStep(Long runId, Long stepId, Long approvalId) {
        RightHandRuntimeRunStep step = runtimeStepMapper
                .selectList(Wrappers.<RightHandRuntimeRunStep>lambdaQuery()
                        .eq(RightHandRuntimeRunStep::getId, stepId)
                        .eq(RightHandRuntimeRunStep::getRunId, runId)
                        .eq(RightHandRuntimeRunStep::getApprovalId, approvalId)
                        .eq(RightHandRuntimeRunStep::getOperationKind, "ASSISTANT_SKILL")
                        .eq(RightHandRuntimeRunStep::getDelFlag, NORMAL)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (step == null) throw new ServiceException("Assistant Skill outer step is unavailable");
        return step;
    }

    private AssistantSkillBudgetEnvelope routeEnvelope(Long skillRunId) {
        RightHandSkillRun run = runMapper.selectById(skillRunId);
        if (run == null || !NORMAL.equals(run.getDelFlag())) {
            throw new ServiceException("Skill run is unavailable");
        }
        return envelope(run);
    }

    private RightHandSkillRunTaskLink lockLinkByLogicalCall(Long stepId, String logicalCallKey) {
        return taskLinkMapper
                .selectList(Wrappers.<RightHandSkillRunTaskLink>lambdaQuery()
                        .eq(RightHandSkillRunTaskLink::getStepId, stepId)
                        .eq(RightHandSkillRunTaskLink::getLogicalCallKey, logicalCallKey)
                        .eq(RightHandSkillRunTaskLink::getDelFlag, NORMAL)
                        .last("LIMIT 1 FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
    }

    private boolean sameTaskLink(
            RightHandSkillRunTaskLink link,
            RightHandSkillRun run,
            RightHandSkillRunStep step,
            RightHandMediaTask task,
            BillingBudgetContext context) {
        return Objects.equals(link.getRunId(), run.getId())
                && Objects.equals(link.getStepId(), step.getId())
                && Objects.equals(link.getStepExecutionId(), step.getStepExecutionId())
                && Objects.equals(link.getWorkflowAttempt(), step.getWorkflowAttempt())
                && Objects.equals(link.getLogicalCallKey(), context.getLogicalCallKey())
                && Objects.equals(link.getMediaTaskId(), task.getId())
                && Objects.equals(task.getIdempotencyKey(), context.getLogicalCallKey());
    }

    private void validateIntentIdentity(
            RightHandMediaTask task,
            BillingBudgetContext context,
            RightHandRuntimeRun outerRun,
            RightHandRuntimeApproval approval,
            RightHandRuntimeRunStep outerStep,
            RightHandSkillRun run,
            RightHandSkillRunStep step,
            AssistantSkillBudgetEnvelope envelope) {
        if (!Objects.equals(outerRun.getUserId(), task.getUserId())
                || Boolean.TRUE.equals(outerRun.getStopRequested())
                || !Objects.equals(outerRun.getFencingToken(), context.getRuntimeRunFencingToken())
                || !Objects.equals(outerStep.getFencingToken(), context.getRuntimeStepFencingToken())
                || !Objects.equals(outerStep.getId(), envelope.getAssistantParentStepId())
                || !Objects.equals(outerStep.getStableStepId(), envelope.getAssistantOuterStableStepKey())
                || !Objects.equals(outerStep.getAttemptNo(), envelope.getAssistantAttemptNo())
                || !Objects.equals(outerStep.getApprovalId(), envelope.getApprovalId())
                || !"SUBMITTING".equals(outerStep.getStatus())
                || !"ACCEPTED".equals(outerStep.getProviderAcceptanceState())
                || !"ACCEPTED".equals(approval.getStatus())
                || !cn.tolim.righthand.application.core.runtime.assistant.AssistantApprovalAcceptance
                        .acceptedWithinQuoteWindow(approval, new Date())
                || !Objects.equals(approval.getId(), envelope.getApprovalId())
                || !Objects.equals(approval.getBillingAuthorizationId(), context.getAuthorizationId())
                || !Objects.equals(approval.getBillingAuthorizationRevision(), context.getAuthorizationRevision())
                || !Objects.equals(envelope.getAssistantRuntimeRunFencingToken(), context.getRuntimeRunFencingToken())
                || !Objects.equals(envelope.getAssistantParentStepFencingToken(), context.getRuntimeStepFencingToken())
                || !Objects.equals(run.getUserId(), task.getUserId())
                || !Objects.equals(run.getUserId(), envelope.getPayerUserId())
                || !Objects.equals(context.getRuntimeStepId(), step.getId())
                || !Objects.equals(
                        context.getStableStepKey(), AssistantSkillBudgetIdentity.stableStepKey(envelope, step))
                || !Objects.equals(context.getAttemptNo(), step.getWorkflowAttempt())
                || !Objects.equals(context.getLogicalCallKey(), task.getIdempotencyKey())) {
            throw new ServiceException("Skill task intent identity has changed");
        }
    }

    private void validateOuterProviderIdentity(
            RightHandRuntimeRun run,
            RightHandRuntimeApproval approval,
            RightHandRuntimeRunStep step,
            AssistantSkillBudgetEnvelope envelope,
            RightHandMediaTask task) {
        if (!Objects.equals(run.getId(), envelope.getAssistantRuntimeRunId())
                || !Objects.equals(run.getUserId(), task.getUserId())
                || !Objects.equals(approval.getId(), envelope.getApprovalId())
                || !Objects.equals(step.getId(), envelope.getAssistantParentStepId())
                || !Objects.equals(step.getApprovalId(), approval.getId())
                || !Objects.equals(step.getStableStepId(), envelope.getAssistantOuterStableStepKey())
                || !Objects.equals(step.getAttemptNo(), envelope.getAssistantAttemptNo())
                || !"ACCEPTED".equals(approval.getStatus())) {
            throw new ServiceException("Skill outer submission identity has changed");
        }
    }

    private void validateIntent(RightHandMediaTask task, BillingBudgetContext context) {
        if (task == null
                || task.getId() == null
                || task.getBizTaskId() == null
                || !supportedBizTaskType().equals(task.getBizTaskType())
                || context == null
                || !context.isRunAuthorizationMode()
                || context.getRuntimeRunId() == null
                || context.getRuntimeStepId() == null
                || context.getRuntimeRunFencingToken() == null
                || context.getRuntimeStepFencingToken() == null
                || context.getAuthorizationId() == null
                || context.getAuthorizationRevision() == null
                || context.getReservationId() == null
                || context.getReservationRevision() == null
                || context.getLogicalCallKey() == null
                || task.getIdempotencyKey() == null) {
            throw new ServiceException("Skill task intent is invalid");
        }
    }

    private RightHandSkillRun lockRun(Long runId) {
        RightHandSkillRun run = runMapper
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

    private RightHandSkillRunStep lockStep(Long runId, Long stepId) {
        RightHandSkillRunStep step = stepMapper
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

    private RightHandSkillRunTaskLink lockLink(Long stepId, Long mediaTaskId) {
        RightHandSkillRunTaskLink link = taskLinkMapper
                .selectList(Wrappers.<RightHandSkillRunTaskLink>lambdaQuery()
                        .eq(RightHandSkillRunTaskLink::getStepId, stepId)
                        .eq(RightHandSkillRunTaskLink::getMediaTaskId, mediaTaskId)
                        .eq(RightHandSkillRunTaskLink::getDelFlag, NORMAL)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (link == null) throw new ServiceException("Skill task binding is unavailable");
        return link;
    }

    private AssistantSkillBudgetEnvelope envelope(RightHandSkillRun run) {
        try {
            JSONObject input = JSON.parseObject(run.getInputJson());
            AssistantSkillBudgetEnvelope result = input == null
                    ? null
                    : input.getObject("assistantBudgetEnvelope", AssistantSkillBudgetEnvelope.class);
            AssistantSkillBudgetIdentity.validate(result);
            return result;
        } catch (RuntimeException error) {
            throw new ServiceException("Skill budget identity is invalid");
        }
    }

    private AssistantBudgetOperationScope providerScope(
            AssistantSkillBudgetEnvelope envelope,
            RightHandMediaTask task,
            RightHandSkillRun run,
            BillingSnapshot snapshot) {
        if (snapshot == null
                || !"TEXT".equalsIgnoreCase(snapshot.getModelType())
                || task == null
                || !"TEXT".equals(task.getMediaType())
                || run == null
                || StrUtil.isBlank(task.getModelName())
                || !Objects.equals(task.getModelName(), run.getModelCode())
                || snapshot.getAuthorizedChargeCap() == null) {
            throw new ServiceException("Skill Provider billing scope is invalid");
        }
        return AssistantSkillBudgetIdentity.providerScope(
                envelope, task.getModelName(), snapshot.getAuthorizedChargeCap());
    }

    private void validateIdentity(
            RightHandMediaTask task,
            BillingSnapshot snapshot,
            RightHandSkillRun run,
            RightHandSkillRunStep step,
            RightHandSkillRunTaskLink link,
            AssistantSkillBudgetEnvelope envelope) {
        if (!Objects.equals(run.getUserId(), task.getUserId())
                || !Objects.equals(run.getUserId(), envelope.getPayerUserId())
                || !Objects.equals(run.getSkillVersionId(), envelope.getSkillVersionId())
                || !Objects.equals(run.getSkillConfigHash(), envelope.getPackageDigest())
                || !Objects.equals(snapshot.getRuntimeRunId(), envelope.getAssistantRuntimeRunId())
                || !Objects.equals(snapshot.getRuntimeRunFencingToken(), envelope.getAssistantRuntimeRunFencingToken())
                || !Objects.equals(snapshot.getRuntimeStepFencingToken(), envelope.getAssistantParentStepFencingToken())
                || !Objects.equals(snapshot.getBillingAuthorizationId(), envelope.getBillingAuthorizationId())
                || !Objects.equals(
                        snapshot.getBillingAuthorizationRevision(), envelope.getBillingAuthorizationRevision())
                || !Objects.equals(snapshot.getRuntimeStepId(), step.getId())
                || !Objects.equals(
                        snapshot.getStableStepKey(), AssistantSkillBudgetIdentity.stableStepKey(envelope, step))
                || !Objects.equals(snapshot.getBillingAttemptNo(), step.getWorkflowAttempt())
                || !Objects.equals(snapshot.getLogicalCallKey(), link.getLogicalCallKey())
                || !Objects.equals(task.getIdempotencyKey(), link.getLogicalCallKey())
                || !Objects.equals(link.getRunId(), run.getId())
                || !Objects.equals(link.getStepExecutionId(), step.getStepExecutionId())
                || !Objects.equals(link.getWorkflowAttempt(), step.getWorkflowAttempt())) {
            throw new ServiceException("Skill submission identity has changed");
        }
    }

    private void validateSnapshot(RightHandMediaTask task, BillingSnapshot snapshot) {
        if (task == null
                || task.getId() == null
                || task.getBizTaskId() == null
                || !supportedBizTaskType().equals(task.getBizTaskType())
                || snapshot == null
                || !"RUN_AUTHORIZATION".equals(snapshot.getBudgetMode())
                || snapshot.getRuntimeRunId() == null
                || snapshot.getRuntimeStepId() == null
                || snapshot.getRuntimeRunFencingToken() == null
                || snapshot.getRuntimeStepFencingToken() == null
                || snapshot.getBillingAuthorizationId() == null
                || snapshot.getBillingAuthorizationRevision() == null
                || snapshot.getBillingReservationId() == null
                || snapshot.getBillingReservationRevision() == null) {
            throw new ServiceException("Skill budget snapshot is invalid");
        }
    }
}
