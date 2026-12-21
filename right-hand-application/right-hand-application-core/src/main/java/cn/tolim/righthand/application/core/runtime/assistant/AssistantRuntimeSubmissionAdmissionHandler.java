package cn.tolim.righthand.application.core.runtime.assistant;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.assistant.budget.AssistantBudgetOperationScope;
import cn.tolim.righthand.application.core.assistant.domain.RightHandAssistantSession;
import cn.tolim.righthand.application.core.assistant.mapper.RightHandAssistantSessionMapper;
import cn.tolim.righthand.application.core.assistant.service.AssistantBudgetPolicyService;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetContext;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetRequests;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetViews;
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
import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandComicEpisodeMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandComicProjectMapper;
import cn.tolim.righthand.application.core.runtime.assistant.replan.RuntimeReplanCancellationAuthorizationPort;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeApproval;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeEvent;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRunStep;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeApprovalMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeEventMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunStepMapper;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.Resource;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Component
public class AssistantRuntimeSubmissionAdmissionHandler
        implements MediaSubmissionAdmissionHandler,
                MediaTaskIntentAdmissionHandler,
                MediaTaskCancellationAdmissionHandler {
    public static final String BIZ_TASK_TYPE = "ASSISTANT_RUNTIME_STEP";

    @Resource
    private RightHandRuntimeRunMapper runMapper;

    @Resource
    private RightHandRuntimeRunStepMapper stepMapper;

    @Resource
    private RightHandRuntimeApprovalMapper approvalMapper;

    @Resource
    private RightHandAssistantSessionMapper sessionMapper;

    @Resource
    private RightHandRuntimeEventMapper eventMapper;

    @Resource
    private ApplicationEventPublisher applicationEventPublisher;

    @Resource
    private RightHandComicProjectMapper projectMapper;

    @Resource
    private RightHandComicEpisodeMapper episodeMapper;

    @Resource
    private AssistantBillingBudgetService budgetService;

    @Resource
    private AssistantBudgetPolicyService budgetPolicyService;

    @Resource
    private RuntimeReplanCancellationAuthorizationPort replanCancellationAuthorization;

    @Autowired(required = false)
    private List<AssistantRuntimeSubmissionScopeGuard> scopeGuards = Collections.emptyList();

    @Override
    public String supportedBizTaskType() {
        return BIZ_TASK_TYPE;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public MediaTaskIntentAdmissionDecision claimBeforeCommit(RightHandMediaTask task, BillingBudgetContext context) {
        validateIntentIdentity(task, context);
        RightHandRuntimeRun discoveredRun = runMapper.selectById(context.getRuntimeRunId());
        RightHandRuntimeRunStep discoveredStep = stepMapper.selectById(context.getRuntimeStepId());
        if (discoveredRun == null
                || discoveredRun.getSessionId() == null
                || discoveredStep == null
                || discoveredStep.getApprovalId() == null)
            throw new ServiceException("Assistant task intent identity is unavailable");
        RightHandAssistantSession session = sessionMapper
                .selectList(new LambdaQueryWrapper<RightHandAssistantSession>()
                        .eq(RightHandAssistantSession::getId, discoveredRun.getSessionId())
                        .eq(RightHandAssistantSession::getDelFlag, "0")
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        RightHandRuntimeRun run = runMapper
                .selectList(new LambdaQueryWrapper<RightHandRuntimeRun>()
                        .eq(RightHandRuntimeRun::getId, context.getRuntimeRunId())
                        .eq(RightHandRuntimeRun::getDelFlag, "0")
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        RightHandRuntimeApproval approval = approvalMapper
                .selectList(new LambdaQueryWrapper<RightHandRuntimeApproval>()
                        .eq(RightHandRuntimeApproval::getId, discoveredStep.getApprovalId())
                        .eq(RightHandRuntimeApproval::getRunId, context.getRuntimeRunId())
                        .eq(RightHandRuntimeApproval::getDelFlag, "0")
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        RightHandRuntimeRunStep step = stepMapper
                .selectList(new LambdaQueryWrapper<RightHandRuntimeRunStep>()
                        .eq(RightHandRuntimeRunStep::getId, context.getRuntimeStepId())
                        .eq(RightHandRuntimeRunStep::getRunId, context.getRuntimeRunId())
                        .eq(RightHandRuntimeRunStep::getDelFlag, "0")
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (session == null
                || run == null
                || approval == null
                || step == null
                || !Objects.equals(run.getUserId(), task.getUserId())
                || !Objects.equals(session.getUserId(), run.getUserId())
                || !Objects.equals(session.getActiveRuntimeRunId(), run.getId())
                || !Objects.equals(run.getBudgetAuthorizationId(), context.getAuthorizationId())
                || !Objects.equals(step.getApprovalId(), approval.getId())
                || !Objects.equals(step.getStableStepId(), context.getStableStepKey())
                || !Objects.equals(step.getAttemptNo(), context.getAttemptNo())
                || !Objects.equals(step.getReservationId(), context.getReservationId())
                || !Objects.equals(task.getBizTaskId(), step.getId())
                || !Objects.equals(task.getIdempotencyKey(), context.getLogicalCallKey())
                || !Objects.equals(approval.getBillingAuthorizationId(), context.getAuthorizationId())
                || !Objects.equals(approval.getBillingAuthorizationRevision(), context.getAuthorizationRevision())
                || !Objects.equals(approval.getRequestDigest(), context.getRequestDigest())
                || !Objects.equals(approval.getQuoteId(), context.getQuoteId())
                || !Objects.equals(approval.getQuoteDigest(), context.getQuoteDigest()))
            throw new ServiceException("Assistant task intent identity changed");

        if (step.getMediaTaskId() != null) {
            return Objects.equals(step.getMediaTaskId(), task.getId())
                    ? MediaTaskIntentAdmissionDecision.REPLAY_EXISTING
                    : MediaTaskIntentAdmissionDecision.RECONCILE_ONLY;
        }
        if (!Arrays.asList("READY", "RUNNING").contains(run.getStatus())
                || Boolean.TRUE.equals(run.getStopRequested())
                || !"READY".equals(step.getStatus())
                || !"NOT_SUBMITTED".equals(step.getProviderAcceptanceState())
                || run.getFencingToken() == null
                || step.getFencingToken() == null
                || !Objects.equals(run.getFencingToken(), context.getRuntimeRunFencingToken())
                || !Objects.equals(step.getFencingToken(), context.getRuntimeStepFencingToken()))
            throw new ServiceException("Assistant task intent fence or state changed");

        verifyAuthoritativeScope(session, run, step, approval, task, intentSnapshot(context), "TASK_INTENT");
        step.setMediaTaskId(task.getId());
        step.setUpdateBy(String.valueOf(run.getUserId()));
        step.setUpdateTime(DateUtils.getNowDate());
        if (stepMapper.updateById(step) != 1) throw new ServiceException("Assistant task intent state changed");
        return MediaTaskIntentAdmissionDecision.PERSIST_NEW;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public MediaTaskCancellationAdmissionDecision claimCancellation(
            RightHandMediaTask task, BillingSnapshot snapshot, MediaTaskCancellationRequest request) {
        validateIdentity(task, snapshot);
        RightHandRuntimeRun discoveredRun = runMapper.selectById(snapshot.getRuntimeRunId());
        RightHandRuntimeRunStep discoveredStep = stepMapper.selectById(snapshot.getRuntimeStepId());
        if (discoveredRun == null
                || discoveredRun.getSessionId() == null
                || discoveredStep == null
                || discoveredStep.getApprovalId() == null) return MediaTaskCancellationAdmissionDecision.RECONCILE_ONLY;
        RuntimeReplanCancellationAuthorizationPort.ReplanCancellationIdentity replanIdentity =
                authorizeReplanCancellation(task, snapshot, request, discoveredRun);
        RightHandAssistantSession session = sessionMapper
                .selectList(new LambdaQueryWrapper<RightHandAssistantSession>()
                        .eq(RightHandAssistantSession::getId, discoveredRun.getSessionId())
                        .eq(RightHandAssistantSession::getDelFlag, "0")
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        RightHandRuntimeRun run = runMapper
                .selectList(new LambdaQueryWrapper<RightHandRuntimeRun>()
                        .eq(RightHandRuntimeRun::getId, snapshot.getRuntimeRunId())
                        .eq(RightHandRuntimeRun::getDelFlag, "0")
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        RightHandRuntimeApproval approval = approvalMapper
                .selectList(new LambdaQueryWrapper<RightHandRuntimeApproval>()
                        .eq(RightHandRuntimeApproval::getId, discoveredStep.getApprovalId())
                        .eq(RightHandRuntimeApproval::getRunId, snapshot.getRuntimeRunId())
                        .eq(RightHandRuntimeApproval::getDelFlag, "0")
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        RightHandRuntimeRunStep step = stepMapper
                .selectList(new LambdaQueryWrapper<RightHandRuntimeRunStep>()
                        .eq(RightHandRuntimeRunStep::getId, snapshot.getRuntimeStepId())
                        .eq(RightHandRuntimeRunStep::getRunId, snapshot.getRuntimeRunId())
                        .eq(RightHandRuntimeRunStep::getDelFlag, "0")
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (session == null
                || run == null
                || approval == null
                || step == null
                || !purposeAllowsCancellation(run, request, replanIdentity)
                || !Objects.equals(session.getUserId(), run.getUserId())
                || !Objects.equals(session.getActiveRuntimeRunId(), run.getId())
                || !Objects.equals(run.getUserId(), task.getUserId())
                || !Objects.equals(run.getBudgetAuthorizationId(), snapshot.getBillingAuthorizationId())
                || !Objects.equals(step.getApprovalId(), approval.getId())
                || !Objects.equals(step.getStableStepId(), snapshot.getStableStepKey())
                || !Objects.equals(step.getAttemptNo(), snapshot.getBillingAttemptNo())
                || !Objects.equals(step.getReservationId(), snapshot.getBillingReservationId())
                || !Objects.equals(step.getMediaTaskId(), task.getId())
                || !Objects.equals(task.getBizTaskId(), step.getId())
                || !Objects.equals(task.getIdempotencyKey(), snapshot.getLogicalCallKey())
                || !Arrays.asList("READY", "INFLIGHT").contains(step.getStatus())
                || !"NOT_SUBMITTED".equals(step.getProviderAcceptanceState())
                || !Arrays.asList("QUEUED", "PENDING").contains(task.getStatus())
                || StrUtil.isNotBlank(task.getProviderTaskId())
                || task.getUpstreamAcceptTime() != null) return MediaTaskCancellationAdmissionDecision.RECONCILE_ONLY;
        try {
            verifyHistoricalApprovalIdentity(run, step, approval, snapshot);
        } catch (RuntimeException changed) {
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
            throw new ServiceException("Assistant cancellation purpose is unavailable");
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
                && Arrays.asList("CANCEL_FOR_REPLAN", "WAIT_REPLAN_RECONCILIATION")
                        .contains(run.getNextAction())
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
    @Transactional(rollbackFor = Exception.class)
    public MediaSubmissionAdmissionDecision claimBeforeProvider(RightHandMediaTask task, BillingSnapshot snapshot) {
        validateIdentity(task, snapshot);
        RightHandRuntimeRun discoveredRun = runMapper.selectById(snapshot.getRuntimeRunId());
        if (discoveredRun == null || discoveredRun.getSessionId() == null) {
            throw new ServiceException("Assistant runtime identity is unavailable");
        }
        RightHandAssistantSession session = sessionMapper
                .selectList(new LambdaQueryWrapper<RightHandAssistantSession>()
                        .eq(RightHandAssistantSession::getId, discoveredRun.getSessionId())
                        .eq(RightHandAssistantSession::getDelFlag, "0")
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        RightHandRuntimeRun run = runMapper
                .selectList(new LambdaQueryWrapper<RightHandRuntimeRun>()
                        .eq(RightHandRuntimeRun::getId, snapshot.getRuntimeRunId())
                        .eq(RightHandRuntimeRun::getDelFlag, "0")
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (run == null
                || !Objects.equals(run.getUserId(), task.getUserId())
                || !Objects.equals(run.getBudgetAuthorizationId(), snapshot.getBillingAuthorizationId())
                || !Arrays.asList("READY", "RUNNING", "PAUSING", "PAUSED", "RECONCILING")
                        .contains(run.getStatus())) {
            log.info(Messages.get(
                    "log.application_core.runtime.assistant.assistant_runtime_submission_admission_handler.1",
                    task.getId(),
                    snapshot.getRuntimeRunId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.runtime.assistant.assistant_runtime_submission_admission_handler.1"));
        }
        RightHandRuntimeRunStep discoveredStep = stepMapper.selectById(snapshot.getRuntimeStepId());
        if (discoveredStep == null || discoveredStep.getApprovalId() == null) {
            throw new ServiceException("Assistant approval identity is unavailable");
        }
        RightHandRuntimeApproval approval = approvalMapper
                .selectList(new LambdaQueryWrapper<RightHandRuntimeApproval>()
                        .eq(RightHandRuntimeApproval::getId, discoveredStep.getApprovalId())
                        .eq(RightHandRuntimeApproval::getDelFlag, "0")
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        RightHandRuntimeRunStep step = stepMapper
                .selectList(new LambdaQueryWrapper<RightHandRuntimeRunStep>()
                        .eq(RightHandRuntimeRunStep::getId, snapshot.getRuntimeStepId())
                        .eq(RightHandRuntimeRunStep::getRunId, run.getId())
                        .eq(RightHandRuntimeRunStep::getDelFlag, "0")
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (step == null
                || !Objects.equals(step.getStableStepId(), snapshot.getStableStepKey())
                || !Objects.equals(step.getAttemptNo(), snapshot.getBillingAttemptNo())
                || !Objects.equals(step.getReservationId(), snapshot.getBillingReservationId())
                || !Objects.equals(task.getBizTaskId(), step.getId())
                || !Objects.equals(task.getIdempotencyKey(), snapshot.getLogicalCallKey())) {
            log.info(Messages.get(
                    "log.application_core.runtime.assistant.assistant_runtime_submission_admission_handler.2",
                    task.getId(),
                    snapshot.getRuntimeStepId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.runtime.assistant.assistant_runtime_submission_admission_handler.2"));
        }
        boolean exactTaskBinding = Objects.equals(step.getMediaTaskId(), task.getId());
        if ("SUBMITTING".equals(step.getStatus()) || !"NOT_SUBMITTED".equals(step.getProviderAcceptanceState())) {
            if (!exactTaskBinding) throw new ServiceException("Assistant historical task identity changed");
            verifyHistoricalApprovalIdentity(run, step, approval, snapshot);
            return MediaSubmissionAdmissionDecision.RECONCILE_ONLY;
        }
        if (Boolean.TRUE.equals(run.getStopRequested())) {
            if (!exactTaskBinding || !Arrays.asList("READY", "INFLIGHT").contains(step.getStatus()))
                throw new ServiceException("Assistant stopped task identity changed");
            verifyHistoricalApprovalIdentity(run, step, approval, snapshot);
            return MediaSubmissionAdmissionDecision.DEFER_UNTIL_RESUME;
        }
        if (Arrays.asList("PAUSING", "PAUSED").contains(run.getStatus())) {
            if (!exactTaskBinding || !Arrays.asList("READY", "INFLIGHT").contains(step.getStatus()))
                throw new ServiceException("Assistant deferred task identity changed");
            verifyHistoricalApprovalIdentity(run, step, approval, snapshot);
            return MediaSubmissionAdmissionDecision.DEFER_UNTIL_RESUME;
        }
        verifyAuthoritativeScope(session, run, step, approval, task, snapshot, "PROVIDER_CLAIM");
        if (!cn.tolim.righthand.application.core.assistant.service.AssistantAutomaticTextExecution.WALLET_APPROVAL_MODE
                .equals(approval.getMode()))
            budgetPolicyService.assertProviderSubmission(
                    run.getId(),
                    snapshot.getBillingAuthorizationId(),
                    snapshot.getBillingAuthorizationRevision(),
                    operationScope(approval, step, task, snapshot));
        if (!Arrays.asList("READY", "INFLIGHT").contains(step.getStatus())) {
            log.info(Messages.get(
                    "log.application_core.runtime.assistant.assistant_runtime_submission_admission_handler.3",
                    task.getId(),
                    step.getId(),
                    step.getStatus()));
            throw new ServiceException(Messages.get(
                    "error.application_core.runtime.assistant.assistant_runtime_submission_admission_handler.3"));
        }
        if (!exactTaskBinding) {
            log.info(Messages.get(
                    "log.application_core.runtime.assistant.assistant_runtime_submission_admission_handler.4",
                    step.getId(),
                    step.getMediaTaskId(),
                    task.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.runtime.assistant.assistant_runtime_submission_admission_handler.4"));
        }

        Date now = DateUtils.getNowDate();
        step.setMediaTaskId(task.getId());
        step.setStatus("SUBMITTING");
        step.setProviderAcceptanceState("SUBMITTING");
        step.setUpdateBy(String.valueOf(run.getUserId()));
        step.setUpdateTime(now);
        if (stepMapper.updateById(step) != 1) {
            throw new ServiceException("Assistant step state changed");
        }

        BillingBudgetRequests.SubmissionClaimRequest claim = new BillingBudgetRequests.SubmissionClaimRequest();
        claim.setAuthorizationId(snapshot.getBillingAuthorizationId());
        claim.setAuthorizationRevision(snapshot.getBillingAuthorizationRevision());
        claim.setReservationId(snapshot.getBillingReservationId());
        claim.setExpectedReservationRevision(snapshot.getBillingReservationRevision());
        claim.setRuntimeRunId(run.getId());
        claim.setRuntimeStepId(step.getId());
        claim.setStableStepKey(step.getStableStepId());
        claim.setAttemptNo(step.getAttemptNo());
        claim.setLogicalCallKey(snapshot.getLogicalCallKey());
        claim.setMediaTaskId(task.getId());
        claim.setOperator("runtime:" + run.getId());
        BillingBudgetViews.SubmissionClaimResult result = budgetService.claimSubmission(claim);
        if (result == null) {
            throw new ServiceException("Budget admission result is unavailable");
        }
        if (result.isAlreadyInflight()) {
            return MediaSubmissionAdmissionDecision.RECONCILE_ONLY;
        }
        if (!result.isNewlyClaimed()) {
            throw new ServiceException("Budget admission was not claimed");
        }
        return MediaSubmissionAdmissionDecision.PROCEED_NEW_CLAIM;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void markReconciliationRequired(RightHandMediaTask task, BillingSnapshot snapshot) {
        validateIdentity(task, snapshot);
        RightHandRuntimeRun discoveredRun = runMapper.selectById(snapshot.getRuntimeRunId());
        if (discoveredRun == null || discoveredRun.getSessionId() == null) {
            throw new ServiceException("Assistant reconciliation session is unavailable");
        }
        RightHandAssistantSession session = sessionMapper
                .selectList(new LambdaQueryWrapper<RightHandAssistantSession>()
                        .eq(RightHandAssistantSession::getId, discoveredRun.getSessionId())
                        .eq(RightHandAssistantSession::getDelFlag, "0")
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        RightHandRuntimeRun run = runMapper
                .selectList(new LambdaQueryWrapper<RightHandRuntimeRun>()
                        .eq(RightHandRuntimeRun::getId, snapshot.getRuntimeRunId())
                        .eq(RightHandRuntimeRun::getDelFlag, "0")
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (run == null
                || session == null
                || !"ASSISTANT".equals(session.getSessionType())
                || !Objects.equals(run.getSessionId(), session.getId())
                || !Objects.equals(session.getUserId(), run.getUserId())
                || !Objects.equals(run.getUserId(), task.getUserId())
                || !Objects.equals(run.getBudgetAuthorizationId(), snapshot.getBillingAuthorizationId())) {
            throw new ServiceException("\u8fd0\u884c\u8eab\u4efd\u51b2\u7a81");
        }
        RightHandRuntimeRunStep step = stepMapper
                .selectList(new LambdaQueryWrapper<RightHandRuntimeRunStep>()
                        .eq(RightHandRuntimeRunStep::getId, snapshot.getRuntimeStepId())
                        .eq(RightHandRuntimeRunStep::getRunId, run.getId())
                        .eq(RightHandRuntimeRunStep::getDelFlag, "0")
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (step == null
                || !Objects.equals(step.getStableStepId(), snapshot.getStableStepKey())
                || !Objects.equals(step.getAttemptNo(), snapshot.getBillingAttemptNo())
                || !Objects.equals(step.getReservationId(), snapshot.getBillingReservationId())
                || !Objects.equals(step.getMediaTaskId(), task.getId())
                || !Objects.equals(task.getBizTaskId(), step.getId())
                || !Objects.equals(task.getIdempotencyKey(), snapshot.getLogicalCallKey())) {
            throw new ServiceException("\u6b65\u9aa4\u8eab\u4efd\u51b2\u7a81");
        }
        if (Arrays.asList("SUCCEEDED", "FAILED", "CANCELLED").contains(step.getStatus())) {
            return;
        }
        if (!Arrays.asList("SUBMITTING", "INFLIGHT", "RUNNING", "RECONCILING").contains(step.getStatus())) {
            throw new ServiceException("\u6b65\u9aa4\u72b6\u6001\u51b2\u7a81");
        }
        Date now = DateUtils.getNowDate();
        boolean stepChanged =
                !"RECONCILING".equals(step.getStatus()) || !"UNKNOWN".equals(step.getProviderAcceptanceState());
        if (stepChanged) {
            step.setStatus("RECONCILING");
            step.setProviderAcceptanceState("UNKNOWN");
            step.setErrorMessage("PROVIDER_ACCEPTANCE_UNKNOWN");
            step.setUpdateBy(String.valueOf(run.getUserId()));
            step.setUpdateTime(now);
            if (stepMapper.updateById(step) != 1) {
                throw new ServiceException("\u6b65\u9aa4\u72b6\u6001\u5df2\u53d8\u66f4");
            }
        }
        String reconcileAction =
                "ASSISTANT_TOOL".equals(step.getOperationKind()) ? "RECONCILE_OPERATION" : "WAIT_TASK_RECONCILIATION";
        boolean runChanged = !Arrays.asList("SUCCEEDED", "FAILED", "STOPPED").contains(run.getStatus())
                && (!"RECONCILING".equals(run.getStatus()) || !Objects.equals(reconcileAction, run.getNextAction()));
        if (runChanged) {
            run.setStatus("RECONCILING");
            run.setNextAction(reconcileAction);
            run.setStateRevision((run.getStateRevision() == null ? 0L : run.getStateRevision()) + 1L);
            run.setUpdateBy(String.valueOf(run.getUserId()));
            run.setUpdateTime(now);
            if (runMapper.updateById(run) != 1) {
                throw new ServiceException("\u8fd0\u884c\u72b6\u6001\u5df2\u53d8\u66f4");
            }
        }
        if (stepChanged || runChanged) {
            appendReconciliationEvent(session, run, step, task, now);
        }
    }

    private void appendReconciliationEvent(
            RightHandAssistantSession session,
            RightHandRuntimeRun run,
            RightHandRuntimeRunStep step,
            RightHandMediaTask task,
            Date now) {
        session.setLastEventSeq((session.getLastEventSeq() == null ? 0L : session.getLastEventSeq()) + 1L);
        session.setUpdateBy(String.valueOf(run.getUserId()));
        session.setUpdateTime(now);
        if (sessionMapper.updateById(session) != 1) {
            throw new ServiceException("Assistant reconciliation event cursor changed");
        }
        JSONObject payload = new JSONObject();
        payload.put("status", run.getStatus());
        payload.put("nextAction", run.getNextAction());
        payload.put("stepId", String.valueOf(step.getId()));
        payload.put("providerAcceptanceState", step.getProviderAcceptanceState());
        payload.put("reason", "PROVIDER_ACCEPTANCE_UNKNOWN");
        RightHandRuntimeEvent event = new RightHandRuntimeEvent();
        event.setSessionId(session.getId());
        event.setRunId(run.getId());
        event.setSeq(session.getLastEventSeq());
        event.setEventType("run.state_changed");
        event.setEntityId(String.valueOf(run.getId()));
        event.setEntityRevision(run.getStateRevision());
        event.setCausationId(String.valueOf(task.getId()));
        event.setPayloadJson(JSON.toJSONString(payload));
        event.setPublishAttempt(0);
        event.setCreateTime(now);
        if (eventMapper.insert(event) != 1) {
            throw new ServiceException("Assistant reconciliation event was not persisted");
        }
        applicationEventPublisher.publishEvent(event);
    }

    private void verifyAuthoritativeScope(
            RightHandAssistantSession session,
            RightHandRuntimeRun run,
            RightHandRuntimeRunStep step,
            RightHandRuntimeApproval approval,
            RightHandMediaTask task,
            BillingSnapshot snapshot,
            String submissionPhase) {
        Date now = DateUtils.getNowDate();
        if (session == null
                || !"ASSISTANT".equals(session.getSessionType())
                || !Objects.equals(session.getUserId(), run.getUserId())
                || !Objects.equals(session.getActiveRuntimeRunId(), run.getId())
                || !"ASSISTANT_LOOP".equals(run.getExecutorStrategy())
                || approval == null
                || !"ACCEPTED".equals(approval.getStatus())
                || !Objects.equals(approval.getRunId(), run.getId())
                || !Objects.equals(approval.getUserId(), run.getUserId())
                || !Objects.equals(step.getApprovalId(), approval.getId())
                || !Objects.equals(approval.getBillingAuthorizationId(), snapshot.getBillingAuthorizationId())
                || !Objects.equals(
                        approval.getBillingAuthorizationRevision(), snapshot.getBillingAuthorizationRevision())
                || !Objects.equals(step.getPlanRevision(), run.getPlanRevision())
                || !Objects.equals(approval.getPlanRevision(), run.getPlanRevision())
                || !Objects.equals(approval.getRequestDigest(), snapshot.getRequestDigest())
                || !Objects.equals(approval.getQuoteId(), snapshot.getQuoteId())
                || !Objects.equals(approval.getQuoteDigest(), snapshot.getQuoteDigest())
                || !Objects.equals(approval.getContextDigest(), run.getContextDigest())
                || !AssistantApprovalAcceptance.acceptedWithinQuoteWindow(approval, now)
                || run.getFencingToken() == null
                || run.getFencingToken() <= 0
                || step.getFencingToken() == null
                || step.getFencingToken() <= 0) {
            throw new ServiceException("Assistant submission authorization changed");
        }

        Long projectId = zeroToNull(session.getProjectId());
        if (projectId != null) {
            RightHandComicProject project = projectMapper
                    .selectList(new LambdaQueryWrapper<RightHandComicProject>()
                            .eq(RightHandComicProject::getId, projectId)
                            .eq(RightHandComicProject::getUserId, run.getUserId())
                            .eq(RightHandComicProject::getDelFlag, "0")
                            .last("LIMIT 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (project == null) {
                throw new ServiceException("Assistant project access was revoked");
            }
        }
        Long episodeId = zeroToNull(session.getEpisodeId());
        if (episodeId != null) {
            RightHandComicEpisode episode = episodeMapper
                    .selectList(new LambdaQueryWrapper<RightHandComicEpisode>()
                            .eq(RightHandComicEpisode::getId, episodeId)
                            .eq(RightHandComicEpisode::getUserId, run.getUserId())
                            .eq(projectId != null, RightHandComicEpisode::getProjectId, projectId)
                            .eq(RightHandComicEpisode::getDelFlag, "0")
                            .last("LIMIT 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (episode == null) {
                throw new ServiceException("Assistant episode access was revoked");
            }
        }

        boolean anyCanvasIdentity = run.getWorkspaceId() != null
                || StrUtil.isNotBlank(run.getNodeObjectId())
                || run.getNodeVersion() != null;
        if (anyCanvasIdentity) {
            boolean hasObject = StrUtil.isNotBlank(run.getNodeObjectId());
            boolean hasObjectVersion = run.getNodeVersion() != null;
            if (run.getWorkspaceId() == null || hasObject != hasObjectVersion) {
                throw new ServiceException("Assistant canvas submission identity is incomplete");
            }
            List<AssistantRuntimeSubmissionScopeGuard> matching = scopeGuards.stream()
                    .filter(guard -> "FREE_CANVAS".equals(guard.supportedContextKind()))
                    .collect(Collectors.toList());
            if (matching.size() != 1) {
                throw new ServiceException("Assistant canvas submission guard is unavailable");
            }
            AssistantRuntimeSubmissionScopeGuard.Context context =
                    AssistantRuntimeSubmissionScopeGuard.Context.builder()
                            .contextKind("FREE_CANVAS")
                            .runId(run.getId())
                            .userId(run.getUserId())
                            .projectId(projectId)
                            .workspaceId(run.getWorkspaceId())
                            .objectId(run.getNodeObjectId())
                            .objectVersion(run.getNodeVersion())
                            .executorStrategy(run.getExecutorStrategy())
                            .runtimeLeaseOwner(run.getLeaseOwner())
                            .runtimeFencingToken(run.getFencingToken())
                            .stepId(step.getId())
                            .toolCode(step.getToolCode())
                            .operationKind(step.getOperationKind())
                            .submissionFencingToken(step.getFencingToken())
                            .mediaTaskId(task.getId())
                            .submissionPhase(submissionPhase)
                            .build();
            matching.get(0).assertStillAuthorized(context);
        }
    }

    private void verifyHistoricalApprovalIdentity(
            RightHandRuntimeRun run,
            RightHandRuntimeRunStep step,
            RightHandRuntimeApproval approval,
            BillingSnapshot snapshot) {
        if (approval == null
                || !Objects.equals(approval.getRunId(), run.getId())
                || !Objects.equals(approval.getUserId(), run.getUserId())
                || !Objects.equals(step.getApprovalId(), approval.getId())
                || !Objects.equals(step.getPlanRevision(), approval.getPlanRevision())
                || !Objects.equals(approval.getBillingAuthorizationId(), snapshot.getBillingAuthorizationId())
                || !Objects.equals(
                        approval.getBillingAuthorizationRevision(), snapshot.getBillingAuthorizationRevision())
                || !Objects.equals(approval.getRequestDigest(), snapshot.getRequestDigest())
                || !Objects.equals(approval.getQuoteId(), snapshot.getQuoteId())
                || !Objects.equals(approval.getQuoteDigest(), snapshot.getQuoteDigest())) {
            throw new ServiceException("Assistant submission history changed");
        }
    }

    private AssistantBudgetOperationScope operationScope(
            RightHandRuntimeApproval approval,
            RightHandRuntimeRunStep step,
            RightHandMediaTask task,
            BillingSnapshot snapshot) {
        AssistantBudgetOperationScope result = null;
        try {
            JSONObject persisted = JSON.parseObject(approval.getScopeJson());
            JSONObject operation = persisted == null ? null : persisted.getJSONObject("operationScope");
            if (operation != null) result = operation.toJavaObject(AssistantBudgetOperationScope.class);
        } catch (RuntimeException invalid) {
            throw new ServiceException("Assistant operation scope is invalid");
        }
        if (result == null && "ASSISTANT_ITERATION".equals(approval.getScopeKind())) {
            result = new AssistantBudgetOperationScope();
            result.setOperationKind("ASSISTANT_DECISION");
            result.setModelCode(task.getModelName());
            result.setCapabilityCodes(List.of("text.chat"));
            result.setMediaTypes(List.of("TEXT"));
            result.setQuotedUpperBound(snapshot.getAuthorizedChargeCap());
            result.setCountsAsIteration(true);
        }
        if (result == null
                || result.getQuotedUpperBound() == null
                || snapshot.getAuthorizedChargeCap() == null
                || result.getQuotedUpperBound().compareTo(snapshot.getAuthorizedChargeCap()) != 0
                || !Objects.equals(result.getModelCode(), task.getModelName())
                || "ASSISTANT_TOOL".equals(step.getOperationKind()) && StrUtil.isBlank(result.getToolCode()))
            throw new ServiceException("Assistant operation scope changed");
        return result;
    }

    private Long zeroToNull(Long value) {
        return value == null || value == 0L ? null : value;
    }

    private BillingSnapshot intentSnapshot(BillingBudgetContext context) {
        BillingSnapshot value = new BillingSnapshot();
        value.setBudgetMode(context.getMode());
        value.setBillingAuthorizationId(context.getAuthorizationId());
        value.setBillingAuthorizationRevision(context.getAuthorizationRevision());
        value.setBillingReservationId(context.getReservationId());
        value.setBillingReservationRevision(context.getReservationRevision());
        value.setRuntimeRunId(context.getRuntimeRunId());
        value.setRuntimeStepId(context.getRuntimeStepId());
        value.setRuntimeRunFencingToken(context.getRuntimeRunFencingToken());
        value.setRuntimeStepFencingToken(context.getRuntimeStepFencingToken());
        value.setStableStepKey(context.getStableStepKey());
        value.setBillingAttemptNo(context.getAttemptNo());
        value.setLogicalCallKey(context.getLogicalCallKey());
        value.setRequestDigest(context.getRequestDigest());
        value.setQuoteId(context.getQuoteId());
        value.setQuoteDigest(context.getQuoteDigest());
        return value;
    }

    private void validateIntentIdentity(RightHandMediaTask task, BillingBudgetContext context) {
        if (task == null
                || task.getId() == null
                || context == null
                || !BIZ_TASK_TYPE.equals(task.getBizTaskType())
                || !context.isRunAuthorizationMode()
                || context.getAuthorizationId() == null
                || context.getAuthorizationRevision() == null
                || context.getReservationId() == null
                || context.getReservationRevision() == null
                || context.getRuntimeRunId() == null
                || context.getRuntimeStepId() == null
                || context.getRuntimeRunFencingToken() == null
                || context.getRuntimeStepFencingToken() == null
                || context.getAttemptNo() == null
                || isBlank(context.getStableStepKey())
                || isBlank(context.getLogicalCallKey())
                || isBlank(context.getRequestDigest())
                || isBlank(context.getQuoteId())
                || isBlank(context.getQuoteDigest())) throw new ServiceException("Assistant task intent is incomplete");
    }

    private void validateIdentity(RightHandMediaTask task, BillingSnapshot snapshot) {
        if (task == null
                || task.getId() == null
                || snapshot == null
                || !BIZ_TASK_TYPE.equals(task.getBizTaskType())
                || !"RUN_AUTHORIZATION".equals(snapshot.getBudgetMode())
                || snapshot.getRuntimeRunId() == null
                || snapshot.getRuntimeStepId() == null
                || snapshot.getBillingAuthorizationId() == null
                || snapshot.getBillingAuthorizationRevision() == null
                || snapshot.getBillingReservationId() == null
                || snapshot.getBillingReservationRevision() == null
                || snapshot.getRuntimeRunFencingToken() == null
                || snapshot.getRuntimeStepFencingToken() == null
                || snapshot.getBillingAttemptNo() == null
                || isBlank(snapshot.getStableStepKey())
                || isBlank(snapshot.getLogicalCallKey())) {
            log.info(Messages.get(
                    "log.application_core.runtime.assistant.assistant_runtime_submission_admission_handler.5",
                    task == null ? null : task.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.runtime.assistant.assistant_runtime_submission_admission_handler.5"));
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
