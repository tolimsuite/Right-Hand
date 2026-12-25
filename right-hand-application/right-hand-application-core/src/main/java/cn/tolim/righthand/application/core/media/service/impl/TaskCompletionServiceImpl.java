package cn.tolim.righthand.application.core.media.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetContext;
import cn.tolim.righthand.application.core.billing.service.BillingFacadeService;
import cn.tolim.righthand.application.core.common.error.ErrorNormalizer;
import cn.tolim.righthand.application.core.common.error.TaskErrorResult;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.compose.ComposeConstants;
import cn.tolim.righthand.application.core.compose.service.ComposeCompletionService;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.heart.HeartTaskCancellationService;
import cn.tolim.righthand.application.core.media.admission.MediaTaskCancellationAdmissionDecision;
import cn.tolim.righthand.application.core.media.admission.MediaTaskCancellationAdmissionGate;
import cn.tolim.righthand.application.core.media.admission.MediaTaskCancellationPurpose;
import cn.tolim.righthand.application.core.media.admission.MediaTaskCancellationRequest;
import cn.tolim.righthand.application.core.media.admission.MediaTaskCancellationResult;
import cn.tolim.righthand.application.core.media.enums.DispatchMode;
import cn.tolim.righthand.application.core.media.enums.MediaBillingStatus;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.enums.MediaType;
import cn.tolim.righthand.application.core.media.eta.MediaEtaRecorder;
import cn.tolim.righthand.application.core.media.event.MediaQueueSlotReleasedEvent;
import cn.tolim.righthand.application.core.media.event.MediaTaskCompletedEvent;
import cn.tolim.righthand.application.core.media.event.MediaTaskOssPersistedEvent;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.provider.TextFailureBillingPolicy;
import cn.tolim.righthand.application.core.media.service.CanvasMediaTaskCancelPolicy;
import cn.tolim.righthand.application.core.media.service.MediaConcurrencyLimiter;
import cn.tolim.righthand.application.core.media.service.MediaTaskArchiveService;
import cn.tolim.righthand.application.core.media.service.TaskCompletionService;
import cn.tolim.righthand.application.core.media.util.MediaTaskPayloadSanitizer;
import cn.tolim.righthand.application.core.model.definition.ModelTaskConfigurationResolver;
import cn.tolim.righthand.application.core.modelhealth.service.ModelHealthRecorder;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaResult;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaResultMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Slf4j
@Service
@RequiredArgsConstructor(onConstructor_ = @org.springframework.beans.factory.annotation.Autowired)
public class TaskCompletionServiceImpl implements TaskCompletionService {

    private final RightHandMediaTaskMapper rightHandMediaTaskMapper;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private RightHandMediaResultMapper rightHandMediaResultMapper;

    @jakarta.annotation.Resource
    private cn.tolim.righthand.application.core.compose.service.RuntimeComposeResultArchive runtimeComposeResultArchive;

    private final BillingFacadeService billingFacadeService;
    private final MediaConcurrencyLimiter concurrencyLimiter;
    private final ApplicationEventPublisher eventPublisher;
    private final ComposeCompletionService composeCompletionService;
    private final MediaTaskArchiveService mediaTaskArchiveService;
    private final ModelHealthRecorder modelHealthRecorder;
    private final KlingTerminalFailureRecorder klingTerminalFailureRecorder;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private ModelTaskConfigurationResolver taskConfigurationResolver;

    @org.springframework.beans.factory.annotation.Autowired
    private MediaEtaRecorder mediaEtaRecorder;

    @org.springframework.beans.factory.annotation.Autowired
    private MediaTaskCancellationAdmissionGate mediaTaskCancellationAdmissionGate;

    @org.springframework.beans.factory.annotation.Autowired
    private HeartTaskCancellationService heartTaskCancellationService;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.platform.mapper.MediaExecutionPermitMapper executionPermitMapper;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.billing.service.ExistingTextSettlementRecovery
            existingTextSettlementRecovery;

    @org.springframework.beans.factory.annotation.Autowired
    private org.springframework.beans.factory.ObjectProvider<
                    cn.tolim.righthand.application.core.media.reconciliation.MediaSubmissionReconciliationService>
            submissionReconciliations;

    private record ManualFailureContext(Long operatorId, String reason) {}

    private record LocalFailureContext(
            cn.tolim.righthand.application.core.media.model.MediaTaskFailureReason reason, String providerTaskId) {}

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean completeManualFailure(Long taskId, Date expectedUpdateTime, Long operatorId, String reason) {
        if (operatorId == null
                || operatorId <= 0
                || StrUtil.isBlank(reason)
                || reason.trim().length() < 2
                || reason.length() > 500)
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.task_completion_service_impl.1"));
        RightHandMediaTask task = rightHandMediaTaskMapper
                .selectList(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<RightHandMediaTask>()
                        .eq(RightHandMediaTask::getId, taskId)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (task == null
                || !Objects.equals(expectedUpdateTime, task.getUpdateTime())
                || task.getStatus() == null
                || !List.of("PENDING", "WAIT_POLL", "WAIT_CALLBACK", "PROCESSING")
                        .contains(task.getStatus())
                || task.getMediaType() == null
                || !List.of("IMAGE", "VIDEO", "AUDIO", "TEXT").contains(task.getMediaType())) return false;
        return completeTaskInternal(
                taskId,
                ProviderTaskResult.builder()
                        .status(MediaTaskStatus.FAILED.name())
                        .providerStatus("MANUAL_FAILED")
                        .errorMessage(reason)
                        .taskError(TaskErrorResult.of(
                                cn.tolim.righthand.application.core.common.error.TaskErrorCode.TASK_INTERRUPTED,
                                reason))
                        .terminalConfirmed(true)
                        .querySuccessful(false)
                        .build(),
                true,
                false,
                null,
                new ManualFailureContext(operatorId, reason.trim()));
    }

    private static final String COMPOSE_MEDIA_TYPE = ComposeConstants.MEDIA_TYPE_COMPOSE;
    private static final long CANVAS_PROVIDER_CAPACITY_DELAY_MS = 30_000L;

    TaskCompletionServiceImpl(
            RightHandMediaTaskMapper rightHandMediaTaskMapper,
            BillingFacadeService billingFacadeService,
            MediaConcurrencyLimiter concurrencyLimiter,
            ApplicationEventPublisher eventPublisher,
            ComposeCompletionService composeCompletionService,
            cn.tolim.righthand.communal.integration.oss.config.OssConfigManager ignoredOssConfigManager,
            MediaTaskArchiveService mediaTaskArchiveService,
            ModelHealthRecorder modelHealthRecorder,
            KlingTerminalFailureRecorder klingTerminalFailureRecorder) {
        this(
                rightHandMediaTaskMapper,
                billingFacadeService,
                concurrencyLimiter,
                eventPublisher,
                composeCompletionService,
                mediaTaskArchiveService,
                modelHealthRecorder,
                klingTerminalFailureRecorder);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean completeTask(Long taskId, ProviderTaskResult taskResult) {
        return completeTaskInternal(taskId, taskResult, false, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean completeSubmissionFailure(
            Long taskId, cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult receipt) {
        return completeTaskInternal(taskId, submissionFailureResult(receipt), false, true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean completeExecutionFailure(
            Long taskId,
            String executionToken,
            String providerTaskId,
            cn.tolim.righthand.application.core.media.model.MediaTaskFailureReason reason,
            String message,
            cn.tolim.righthand.application.core.common.error.TaskErrorResult taskError) {
        Objects.requireNonNull(reason, "Failure reason required");
        boolean accepted = StrUtil.isNotBlank(providerTaskId);
        if (accepted
                != (reason
                        == cn.tolim.righthand.application.core.media.model.MediaTaskFailureReason
                                .UPSTREAM_QUERY_UNAVAILABLE))
            throw new IllegalArgumentException("Failure reason does not match submission phase");
        String safeMessage = cn.tolim.righthand.application.core.media.provider.ProviderErrorSanitizer.safeMessage(
                message,
                accepted
                        ? Messages.get("error.application_core.media.service.impl.task_completion_service_impl.19")
                        : Messages.get("error.application_core.media.service.impl.task_completion_service_impl.20"));
        cn.tolim.righthand.application.core.common.error.TaskErrorResult effectiveError = taskError == null
                ? cn.tolim.righthand.application.core.common.error.TaskErrorResult.of(
                        cn.tolim.righthand.application.core.common.error.TaskErrorCode.TASK_INTERRUPTED, safeMessage)
                : taskError;
        if (StrUtil.isBlank(effectiveError.getRawMessage())) effectiveError.setRawMessage(safeMessage);
        return completeTaskInternal(
                taskId,
                ProviderTaskResult.builder()
                        .status(MediaTaskStatus.FAILED.name())
                        .providerStatus(reason.name())
                        .errorMessage(effectiveError.getUserMessage())
                        .taskError(effectiveError)
                        .querySuccessful(false)
                        .terminalConfirmed(false)
                        .build(),
                !accepted,
                executionToken,
                null,
                new LocalFailureContext(reason, providerTaskId));
    }

    private static ProviderTaskResult submissionFailureResult(
            cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult receipt) {
        var snapshot =
                cn.tolim.righthand.application.core.media.reconciliation.ProviderSubmissionReceiptSnapshot.capture(
                        receipt);
        if (snapshot == null || !snapshot.hasTerminalFailure())
            throw new ServiceException("MEDIA_SUBMISSION_FAILURE_EVIDENCE_REQUIRED");
        var safe = snapshot.restore();
        return ProviderTaskResult.builder()
                .status(MediaTaskStatus.FAILED.name())
                .errorMessage(cn.tolim.righthand.application.core.media.provider.ProviderErrorSanitizer.safeMessage(
                        safe.getSubmissionErrorMessage(),
                        Messages.get(
                                "error.application_core.media.service.impl.media_generation_service_impl.85",
                                safe.getConfirmedFailureCode())))
                .taskError(TaskErrorSnapshot.read(safe.getErrorDetailJson()))
                .errorDetailJson(safe.getErrorDetailJson())
                .usage(safe.getUsage())
                .providerStatus(safe.getConfirmedFailureCode())
                .querySuccessful(Boolean.TRUE)
                .terminalConfirmed(Boolean.TRUE)
                .build();
    }

    private boolean completeTaskInternal(
            Long taskId, ProviderTaskResult taskResult, boolean trustedAdminFailure, boolean submissionFailure) {
        return completeTaskInternal(taskId, taskResult, trustedAdminFailure, submissionFailure, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean completeSynchronousExecutionFailure(Long taskId, String executionToken) {
        RightHandMediaTask task = rightHandMediaTaskMapper.selectById(taskId);
        if (executionToken == null
                || executionToken.isBlank()
                || task == null
                || !Objects.equals(executionToken, task.getExecutionPermitToken())) return false;
        var permit = executionPermitMapper.selectByToken(executionToken);
        var evidence =
                cn.tolim.righthand.application.core.media.reconciliation.SynchronousExecutionFailureEvidence.capture(
                        task, permit);
        if (evidence == null) return false;
        return completeExecutionFailure(
                taskId,
                executionToken,
                null,
                "SUBMITTING".equals(permit.getExecutionMode())
                        ? cn.tolim.righthand.application.core.media.model.MediaTaskFailureReason.SUBMISSION_FAILED
                        : cn.tolim.righthand.application.core.media.model.MediaTaskFailureReason
                                .SYNCHRONOUS_INTERRUPTED,
                cn.tolim.righthand.application.core.media.reconciliation.SynchronousExecutionFailureEvidence.MESSAGE,
                cn.tolim.righthand.application.core.common.error.TaskErrorResult.of(
                        cn.tolim.righthand.application.core.common.error.TaskErrorCode.TASK_INTERRUPTED,
                        cn.tolim.righthand.application.core.media.reconciliation.SynchronousExecutionFailureEvidence
                                .MESSAGE));
    }

    private boolean completeTaskInternal(
            Long taskId,
            ProviderTaskResult taskResult,
            boolean trustedAdminFailure,
            boolean submissionFailure,
            String expectedExecutionToken) {
        return completeTaskInternal(
                taskId, taskResult, trustedAdminFailure, submissionFailure, expectedExecutionToken, null);
    }

    private boolean completeTaskInternal(
            Long taskId,
            ProviderTaskResult taskResult,
            boolean trustedAdminFailure,
            boolean submissionFailure,
            String expectedExecutionToken,
            ManualFailureContext manual) {
        return completeTaskInternal(
                taskId, taskResult, trustedAdminFailure, submissionFailure, expectedExecutionToken, manual, null);
    }

    private boolean completeTaskInternal(
            Long taskId,
            ProviderTaskResult taskResult,
            boolean submissionFailure,
            String token,
            ManualFailureContext manual,
            LocalFailureContext localFailure) {
        return completeTaskInternal(taskId, taskResult, false, submissionFailure, token, manual, localFailure);
    }

    private boolean completeTaskInternal(
            Long taskId,
            ProviderTaskResult taskResult,
            boolean trustedAdminFailure,
            boolean submissionFailure,
            String expectedExecutionToken,
            ManualFailureContext manual,
            LocalFailureContext localFailure) {
        RightHandMediaTask task = rightHandMediaTaskMapper.selectById(taskId);
        if (Objects.isNull(task)) {
            log.warn(Messages.get("log.application_core.media.service.impl.task_completion_service_impl.1", taskId));
            return false;
        }

        String currentStatus = task.getStatus();
        if (expectedExecutionToken != null && !Objects.equals(expectedExecutionToken, task.getExecutionPermitToken()))
            return false;
        if (localFailure != null
                && !Objects.equals(
                        StrUtil.blankToDefault(localFailure.providerTaskId(), ""),
                        StrUtil.blankToDefault(task.getProviderTaskId(), ""))) return false;
        if (submissionFailure
                && (!MediaTaskStatus.PENDING.name().equals(currentStatus)
                        || StrUtil.isNotBlank(task.getProviderTaskId()))) return false;
        boolean pendingAcceptedTerminal = !submissionFailure
                && MediaTaskStatus.PENDING.name().equals(currentStatus)
                && StrUtil.isNotBlank(task.getProviderTaskId())
                && (localFailure != null
                        || Boolean.TRUE.equals(taskResult.getQuerySuccessful())
                                && Boolean.TRUE.equals(taskResult.getTerminalConfirmed()));
        boolean directLocalCompose = COMPOSE_MEDIA_TYPE.equals(task.getMediaType())
                && cn.tolim.righthand.application.core.compose.config.MpsConfigManager.MODE_LOCAL_FFMPEG.equals(
                        task.getProtocol())
                && MediaTaskStatus.PENDING.name().equals(currentStatus)
                && Boolean.TRUE.equals(taskResult.getQuerySuccessful())
                && Boolean.TRUE.equals(taskResult.getTerminalConfirmed());
        boolean canTransition = MediaTaskStatus.WAIT_POLL.name().equals(currentStatus)
                || MediaTaskStatus.WAIT_CALLBACK.name().equals(currentStatus)
                || MediaTaskStatus.PROCESSING.name().equals(currentStatus)
                || MediaTaskStatus.RUNNING.name().equals(currentStatus)
                || directLocalCompose
                || submissionFailure
                || pendingAcceptedTerminal
                || manual != null;
        if (!canTransition) {
            log.info(Messages.get(
                    "log.application_core.media.service.impl.task_completion_service_impl.2", taskId, currentStatus));
            return false;
        }

        if (!trustedAdminFailure
                && localFailure == null
                && StrUtil.isNotBlank(task.getProviderTaskId())
                && (!Boolean.TRUE.equals(taskResult.getQuerySuccessful())
                        || !Boolean.TRUE.equals(taskResult.getTerminalConfirmed()))) {
            log.warn(Messages.get(
                    "log.application_core.media.service.impl.task_completion_service_impl.3",
                    taskId,
                    task.getProviderTaskId(),
                    taskResult.getProviderStatus()));
            return false;
        }

        String targetStatus;
        if (MediaTaskStatus.SUCCEEDED.name().equals(taskResult.getStatus())) {
            targetStatus = MediaTaskStatus.SUCCEEDED.name();
        } else if (MediaTaskStatus.FAILED.name().equals(taskResult.getStatus())) {
            targetStatus = MediaTaskStatus.FAILED.name();
        } else if (MediaTaskStatus.CANCELLED.name().equals(taskResult.getStatus())
                && StrUtil.isNotBlank(task.getProviderTaskId())
                && Boolean.TRUE.equals(taskResult.getQuerySuccessful())
                && Boolean.TRUE.equals(taskResult.getTerminalConfirmed())
                && (MediaType.TEXT.name().equals(task.getMediaType())
                                && cn.tolim.righthand.application.core.media.provider.OpenAiResponsesProtocol.NAME
                                        .equals(task.getProtocol())
                        || DispatchMode.HEART_ASYNC.name().equals(task.getDispatchMode()))) {
            targetStatus = MediaTaskStatus.CANCELLED.name();
        } else {
            return false;
        }

        TencentStoredAudioResults tencentStoredAudio = null;
        if (MediaTaskStatus.SUCCEEDED.name().equals(targetStatus)
                && TENCENT_CI_PROTOCOL.equalsIgnoreCase(task.getProtocol())) {
            try {
                tencentStoredAudio = resolveTencentStoredAudioResults(task, taskResult);
            } catch (RuntimeException ex) {
                log.error(Messages.get(
                        "log.application_core.media.service.impl.task_completion_service_impl.4",
                        taskId,
                        ex.getMessage()));
                return false;
            }
        }
        TencentStoredVideoResult tencentStoredVideo = null;
        if (MediaTaskStatus.SUCCEEDED.name().equals(targetStatus)
                && tencentStoredAudio == null
                && ((MediaType.VIDEO.name().equals(task.getMediaType())
                                && (TENCENT_CI_PROTOCOL.equalsIgnoreCase(task.getProtocol())
                                        || "tencent-mps:subtitle-erase".equalsIgnoreCase(task.getProtocol())))
                        || COMPOSE_MEDIA_TYPE.equals(task.getMediaType())
                                && "tencent-mps".equalsIgnoreCase(task.getProtocol()))) {
            try {
                tencentStoredVideo = resolveTencentStoredVideoResult(taskResult);
            } catch (RuntimeException ex) {
                log.warn(Messages.get(
                        "log.application_core.media.service.impl.task_completion_service_impl.5",
                        taskId,
                        ex.getClass().getSimpleName()));
                return false;
            }
        }

        String userStr = manual != null
                ? String.valueOf(manual.operatorId())
                : task.getUserId() != null ? String.valueOf(task.getUserId()) : "";
        LambdaUpdateWrapper<RightHandMediaTask> casWrapper = new LambdaUpdateWrapper<>();
        casWrapper.eq(RightHandMediaTask::getId, taskId);
        if (manual != null) {
            casWrapper.eq(RightHandMediaTask::getStatus, currentStatus);
        } else if (directLocalCompose || submissionFailure || pendingAcceptedTerminal) {
            casWrapper.eq(RightHandMediaTask::getStatus, MediaTaskStatus.PENDING.name());
        } else {
            casWrapper.in(
                    RightHandMediaTask::getStatus,
                    MediaTaskStatus.WAIT_POLL.name(),
                    MediaTaskStatus.WAIT_CALLBACK.name(),
                    MediaTaskStatus.PROCESSING.name(),
                    MediaTaskStatus.RUNNING.name());
        }
        if (submissionFailure) {
            casWrapper.and(noAcceptance -> noAcceptance
                    .isNull(RightHandMediaTask::getProviderTaskId)
                    .or()
                    .eq(RightHandMediaTask::getProviderTaskId, ""));
            if (expectedExecutionToken != null)
                casWrapper.eq(RightHandMediaTask::getExecutionPermitToken, expectedExecutionToken);
        }
        if (pendingAcceptedTerminal) casWrapper.eq(RightHandMediaTask::getProviderTaskId, task.getProviderTaskId());
        if (localFailure != null) {
            if (StrUtil.isNotBlank(localFailure.providerTaskId()))
                casWrapper.eq(RightHandMediaTask::getProviderTaskId, localFailure.providerTaskId());
            if (expectedExecutionToken != null)
                casWrapper.eq(RightHandMediaTask::getExecutionPermitToken, expectedExecutionToken);
        }
        Date terminalTime = new Date();
        casWrapper.set(RightHandMediaTask::getStatus, targetStatus);
        casWrapper.set(RightHandMediaTask::getTerminalTime, terminalTime);
        casWrapper.set(RightHandMediaTask::getUpdateBy, userStr);
        casWrapper.set(RightHandMediaTask::getUpdateTime, new Date());
        MediaTaskArchiveService.PreparedTerminalPayload preparedPayload =
                mediaTaskArchiveService.prepareTerminalPayload(task, targetStatus, taskResult.getRawResponse());
        if (!Objects.equals(preparedPayload.getRequestJson(), task.getRequestJson())) {
            casWrapper.set(RightHandMediaTask::getRequestJson, preparedPayload.getRequestJson());
        }

        if (MediaTaskStatus.SUCCEEDED.name().equals(targetStatus)) {
            casWrapper.set(RightHandMediaTask::getOriginUrl, taskResult.getResultUrl());
            if (MediaType.VIDEO.name().equals(task.getMediaType())
                    && taskResult.getPersistedResultUrls() != null
                    && !taskResult.getPersistedResultUrls().isEmpty()) {
                casWrapper.set(
                        RightHandMediaTask::getOssUrl,
                        taskResult.getPersistedResultUrls().get(0));
                if (taskResult.getOutputDurationSeconds() != null)
                    casWrapper.set(RightHandMediaTask::getOutputDurationSeconds, taskResult.getOutputDurationSeconds());
            }
            if (MediaType.AUDIO.name().equals(task.getMediaType())
                    && taskResult.getAudioOutputs() != null
                    && !taskResult.getAudioOutputs().isEmpty()) {
                var first = taskResult.getAudioOutputs().get(0);
                if (Boolean.TRUE.equals(first.getPersisted()))
                    casWrapper.set(RightHandMediaTask::getOssUrl, first.getUrl());
                if (first.getDurationMs() != null)
                    casWrapper.set(RightHandMediaTask::getOutputDurationSeconds, (first.getDurationMs() + 999) / 1000);
            }
            if (taskResult.getResultText() != null)
                casWrapper.set(RightHandMediaTask::getResultText, taskResult.getResultText());
            if (tencentStoredAudio != null) {
                casWrapper.set(
                        RightHandMediaTask::getOssUrl,
                        tencentStoredAudio.storedUrls().get(0));
            }
            if (tencentStoredVideo != null) {
                casWrapper.set(RightHandMediaTask::getOssUrl, tencentStoredVideo.storedUrl());
            }
            casWrapper.set(RightHandMediaTask::getErrorMessage, null);
            casWrapper.set(RightHandMediaTask::getErrorDetailJson, null);
            if (COMPOSE_MEDIA_TYPE.equals(task.getMediaType()) && tencentStoredVideo == null) {
                String composeOssUrl = resolveComposeOssRelativePath(taskResult.getResultUrl());
                if (StrUtil.isNotBlank(composeOssUrl)) {
                    casWrapper.set(RightHandMediaTask::getOssUrl, composeOssUrl);
                }
            }
        } else {
            TaskErrorResult error = normalizeProviderFailure(taskId, task.getModelName(), taskResult);
            String failureEvidence = MediaType.TEXT.name().equals(task.getMediaType())
                    ? TextFailureBillingPolicy.mergeFailureEvidence(
                            task.getErrorDetailJson(), taskResult.getErrorDetailJson())
                    : task.getErrorDetailJson();
            casWrapper.set(
                    RightHandMediaTask::getErrorDetailJson,
                    TextFailureBillingPolicy.mergeErrorSnapshot(failureEvidence, error));
            casWrapper.set(
                    RightHandMediaTask::getErrorMessage,
                    MediaTaskPayloadSanitizer.sanitizeForStorage(error.getUserMessage()));
        }
        casWrapper.set(RightHandMediaTask::getResponseJson, preparedPayload.getResponseJson());

        int rows = rightHandMediaTaskMapper.update(null, casWrapper);
        if (rows == 0) {
            log.info(Messages.get("log.application_core.media.service.impl.task_completion_service_impl.6", taskId));
            return false;
        }
        if (MediaTaskStatus.SUCCEEDED.name().equals(targetStatus)) {
            if (tencentStoredAudio == null) {
                persistResultManifest(task, normalizeResultUrls(taskResult), userStr);
                if (MediaType.VIDEO.name().equals(task.getMediaType()) && taskResult.getPersistedResultUrls() != null) {
                    for (int index = 0;
                            index < taskResult.getPersistedResultUrls().size();
                            index++) {
                        LambdaUpdateWrapper<RightHandMediaResult> stored = new LambdaUpdateWrapper<>();
                        stored.eq(RightHandMediaResult::getTaskId, task.getId())
                                .eq(RightHandMediaResult::getResultIndex, index)
                                .set(
                                        RightHandMediaResult::getOssUrl,
                                        taskResult.getPersistedResultUrls().get(index))
                                .set(
                                        RightHandMediaResult::getMimeType,
                                        taskResult.getPersistedResultMimeTypes().get(index))
                                .set(
                                        RightHandMediaResult::getFileSize,
                                        taskResult.getPersistedResultFileSizes().get(index));
                        if (rightHandMediaResultMapper.update(null, stored) != 1)
                            throw new ServiceException(Messages.get(
                                    "error.application_core.media.service.impl.task_completion_service_impl.2"));
                    }
                }
                if (MediaType.AUDIO.name().equals(task.getMediaType())) {
                    cn.tolim.righthand.application.core.media.provider.audio.AudioResultManifestSupport.persist(
                            task, taskResult.getAudioOutputs(), rightHandMediaResultMapper);
                }
                if (tencentStoredVideo != null) {
                    persistTencentStoredVideoManifest(task, tencentStoredVideo, userStr);
                }
            } else {
                persistTencentStoredAudioManifest(task, tencentStoredAudio, userStr);
            }
        }
        task.setTerminalTime(terminalTime);
        if (MediaTaskStatus.SUCCEEDED.name().equals(targetStatus) && mediaEtaRecorder != null) {
            mediaEtaRecorder.recordSuccess(task);
        }
        if (MediaTaskStatus.FAILED.name().equals(targetStatus) && StrUtil.isNotBlank(taskResult.getRawErrorMessage())) {
            klingTerminalFailureRecorder.record(taskId, task.getModelName(), taskResult.getRawErrorMessage());
        }
        mediaTaskArchiveService.archiveAfterCommit(preparedPayload);

        RightHandMediaTask originalBeforeTerminal = task;
        task = rightHandMediaTaskMapper.selectById(taskId);

        if (localFailure != null)
            submissionReconciliations.getObject().recordLocalTerminalFailure(task, localFailure.reason());

        runtimeComposeResultArchive.ensureManifest(task);

        if (!trustedAdminFailure
                && localFailure == null
                && !MediaTaskStatus.CANCELLED.name().equals(targetStatus)
                && !cn.tolim.righthand.application.core.media.reconciliation.SynchronousExecutionFailureEvidence.STATUS
                        .equals(taskResult.getProviderStatus())) {
            recordModelHealth(task, targetStatus, taskResult);
        }

        if (COMPOSE_MEDIA_TYPE.equals(task.getMediaType())) {
            if (MediaTaskStatus.SUCCEEDED.name().equals(targetStatus)) {
                composeCompletionService.onSucceeded(task, taskResult);
                if (StrUtil.isNotBlank(task.getOssUrl())) {
                    registerAfterCommitOssPersisted(task);
                }
            } else {
                composeCompletionService.onFailed(task, taskResult);
            }
            registerAfterCommitRelease(task);
            return true;
        }

        Map<String, Object> settleUsage = buildSettleUsage(task, taskResult);
        boolean billingWon;
        if (cn.tolim.righthand.application.core.media.reconciliation.SynchronousExecutionFailureEvidence.STATUS.equals(
                        taskResult.getProviderStatus())
                && existingTextSettlementRecovery != null
                && existingTextSettlementRecovery.recover(originalBeforeTerminal, task)) {
            billingWon = true;
        } else if (MediaTaskStatus.SUCCEEDED.name().equals(targetStatus)) {
            billingWon = billingFacadeService.settleBilling(task, settleUsage);
            log.info(Messages.get(
                    "log.application_core.media.service.impl.task_completion_service_impl.7", taskId, billingWon));
        } else if (!trustedAdminFailure
                && cn.tolim.righthand.application.core.billing.util.CompositeVideoUsageCalculator.usesCompositePricing(
                        task.getBillingSnapshotJson())
                && cn.tolim.righthand.application.core.billing.util.CompositeVideoUsageCalculator.hasObservedUsage(
                        settleUsage)) {
            billingWon = billingFacadeService.settleBilling(task, settleUsage);
        } else if (!trustedAdminFailure
                && MediaType.TEXT.name().equals(task.getMediaType())
                && task.getBillingStatus() != null
                && TextFailureBillingPolicy.shouldSettle(
                        false,
                        task.getUpstreamAcceptTime() != null,
                        task.getProtocol(),
                        task.getErrorDetailJson(),
                        settleUsage)) {
            billingWon = billingFacadeService.settleBilling(task, settleUsage);
            log.info(Messages.get(
                    "log.application_core.media.service.impl.task_completion_service_impl.8", taskId, billingWon));
        } else {
            billingWon = billingFacadeService.refundBilling(task);
            log.info(Messages.get(
                    "log.application_core.media.service.impl.task_completion_service_impl.9",
                    taskId,
                    taskResult.getErrorMessage(),
                    billingWon));
        }

        if (billingWon) {
            LambdaUpdateWrapper<RightHandMediaTask> billingUpdate = new LambdaUpdateWrapper<>();
            billingUpdate.eq(RightHandMediaTask::getId, taskId);
            billingUpdate.set(RightHandMediaTask::getActualCost, task.getActualCost());
            billingUpdate.set(RightHandMediaTask::getBillingSnapshotJson, task.getBillingSnapshotJson());
            billingUpdate.set(RightHandMediaTask::getBillingStatus, task.getBillingStatus());
            billingUpdate.set(RightHandMediaTask::getFrozenAmount, task.getFrozenAmount());
            billingUpdate.set(RightHandMediaTask::getUpdateBy, userStr);
            billingUpdate.set(RightHandMediaTask::getUpdateTime, new Date());
            rightHandMediaTaskMapper.update(null, billingUpdate);
        } else {
            RightHandMediaTask dbTask = rightHandMediaTaskMapper.selectById(taskId);
            if (dbTask != null) {
                task.setActualCost(dbTask.getActualCost());
                task.setBillingSnapshotJson(dbTask.getBillingSnapshotJson());
                task.setBillingStatus(dbTask.getBillingStatus());
                task.setFrozenAmount(dbTask.getFrozenAmount());
            }
        }

        if (manual != null)
            submissionReconciliations
                    .getObject()
                    .recordOperatorTerminalFailure(task, manual.operatorId(), manual.reason());

        registerAfterCommitRelease(task);

        if (billingWon && MediaTaskStatus.SUCCEEDED.name().equals(targetStatus)) {
            return true;
        }
        return billingWon;
    }

    private void persistResultManifest(RightHandMediaTask task, List<String> resultUrls, String operator) {
        if (rightHandMediaResultMapper == null || resultUrls.isEmpty()) {
            return;
        }
        for (int index = 0; index < resultUrls.size(); index++) {
            rightHandMediaResultMapper.upsertTaskResult(
                    task.getId(),
                    index,
                    COMPOSE_MEDIA_TYPE.equals(task.getMediaType())
                                    && cn.tolim.righthand.application.core.billing.dto.BillingBudgetContext
                                            .isBudgetManagedBizTaskType(task.getBizTaskType())
                            ? MediaType.VIDEO.name()
                            : task.getMediaType(),
                    resultUrls.get(index),
                    operator);
        }
    }

    static TaskErrorResult normalizeProviderFailure(Long taskId, String model, ProviderTaskResult result) {
        TaskErrorResult explicit = result.getTaskError();
        if (!cn.tolim.righthand.application.core.common.error.TaskErrorPresentation.isGeneric(explicit))
            return explicit;
        String raw = StrUtil.blankToDefault(result.getRawErrorMessage(), result.getErrorMessage());
        TaskErrorResult text = ErrorNormalizer.classify(null, model, -1, raw);
        TaskErrorResult response = ErrorNormalizer.classify(null, model, -1, result.getRawResponse());
        if (!cn.tolim.righthand.application.core.common.error.TaskErrorPresentation.isGeneric(response)
                && cn.tolim.righthand.application.core.common.error.TaskErrorPresentation.specificity(response)
                        >= cn.tolim.righthand.application.core.common.error.TaskErrorPresentation.specificity(text)) {
            raw = result.getRawResponse();
        }
        return ErrorNormalizer.normalize(String.valueOf(taskId), null, model, -1, raw);
    }

    private static List<String> normalizeResultUrls(ProviderTaskResult taskResult) {
        LinkedHashSet<String> ordered = new LinkedHashSet<>();
        if (StrUtil.isNotBlank(taskResult.getResultUrl())) {
            ordered.add(taskResult.getResultUrl().trim());
        }
        if (taskResult.getResultUrls() != null) {
            for (String resultUrl : taskResult.getResultUrls()) {
                if (StrUtil.isNotBlank(resultUrl)) ordered.add(resultUrl.trim());
            }
        }
        return new ArrayList<>(ordered);
    }

    private static final String TENCENT_CI_PROTOCOL = "tencent-ci-async-media";

    private TencentStoredAudioResults resolveTencentStoredAudioResults(
            RightHandMediaTask task, ProviderTaskResult taskResult) {
        if (taskConfigurationResolver == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.task_completion_service_impl.3"));
        }
        AiModelConfigVo config = taskConfigurationResolver.resolve(task);
        if (config == null
                || !TENCENT_CI_PROTOCOL.equalsIgnoreCase(config.getProtocol())
                || !"tencent_ci_media".equalsIgnoreCase(config.getProviderCode())) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.task_completion_service_impl.4"));
        }
        JSONObject capability;
        try {
            capability = JSON.parseObject(config.getCapabilityJson());
        } catch (RuntimeException ex) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.task_completion_service_impl.5"));
        }
        JSONArray outputModalities = capability == null ? null : capability.getJSONArray("outputModalities");
        if (outputModalities == null || outputModalities.size() != 1) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.task_completion_service_impl.6"));
        }
        String outputModality = outputModalities.getString(0);
        if ("VIDEO".equalsIgnoreCase(outputModality)) {
            return null;
        }
        if (!"AUDIO".equalsIgnoreCase(outputModality)) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.task_completion_service_impl.7"));
        }
        Integer expectedCount = capability.getInteger("maxOutputCount");
        List<String> originUrls = normalizeResultUrls(taskResult);
        List<String> storedUrls = taskResult.getPersistedResultUrls();
        List<String> mimeTypes = taskResult.getPersistedResultMimeTypes();
        List<Long> fileSizes = taskResult.getPersistedResultFileSizes();
        int actualCount = originUrls.size();
        if (expectedCount == null
                || expectedCount < 1
                || expectedCount > 2
                || actualCount < 1
                || actualCount > expectedCount
                || (taskResult.getResultCount() != null && taskResult.getResultCount() != actualCount)
                || storedUrls == null
                || storedUrls.size() != actualCount
                || mimeTypes == null
                || mimeTypes.size() != actualCount
                || fileSizes == null
                || fileSizes.size() != actualCount
                || new LinkedHashSet<>(storedUrls).size() != actualCount) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.task_completion_service_impl.8"));
        }
        for (int index = 0; index < actualCount; index++) {
            String storedUrl = StrUtil.trim(storedUrls.get(index));
            String mimeType = StrUtil.trim(mimeTypes.get(index));
            Long fileSize = fileSizes.get(index);
            if (StrUtil.isBlank(storedUrl)
                    || !storedUrl.startsWith("/")
                    || storedUrl.startsWith("//")
                    || storedUrl.contains("://")
                    || storedUrl.contains("..")
                    || storedUrl.contains("\\")
                    || !Set.of("audio/aac", "audio/mp4", "audio/mpeg", "audio/flac", "audio/amr")
                            .contains(mimeType)
                    || fileSize == null
                    || fileSize <= 0L) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.impl.task_completion_service_impl.9"));
            }
        }
        return new TencentStoredAudioResults(
                originUrls, List.copyOf(storedUrls), List.copyOf(mimeTypes), List.copyOf(fileSizes));
    }

    private void persistTencentStoredAudioManifest(
            RightHandMediaTask task, TencentStoredAudioResults results, String operator) {
        if (rightHandMediaResultMapper == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.task_completion_service_impl.10"));
        }
        for (int index = 0; index < results.originUrls().size(); index++) {
            rightHandMediaResultMapper.upsertTaskResult(
                    task.getId(),
                    index,
                    MediaType.AUDIO.name(),
                    results.originUrls().get(index),
                    operator);
            LambdaUpdateWrapper<RightHandMediaResult> update = new LambdaUpdateWrapper<>();
            update.eq(RightHandMediaResult::getTaskId, task.getId());
            update.eq(RightHandMediaResult::getResultIndex, index);
            update.set(RightHandMediaResult::getMediaType, MediaType.AUDIO.name());
            update.set(RightHandMediaResult::getOssUrl, results.storedUrls().get(index));
            update.set(RightHandMediaResult::getMimeType, results.mimeTypes().get(index));
            update.set(RightHandMediaResult::getFileSize, results.fileSizes().get(index));
            update.set(RightHandMediaResult::getUpdateBy, operator);
            update.set(RightHandMediaResult::getUpdateTime, new Date());
            if (rightHandMediaResultMapper.update(null, update) != 1) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.impl.task_completion_service_impl.11"));
            }
        }
    }

    private record TencentStoredAudioResults(
            List<String> originUrls, List<String> storedUrls, List<String> mimeTypes, List<Long> fileSizes) {}

    private TencentStoredVideoResult resolveTencentStoredVideoResult(ProviderTaskResult result) {
        List<String> stored = result.getPersistedResultUrls();
        List<String> mime = result.getPersistedResultMimeTypes();
        List<Long> sizes = result.getPersistedResultFileSizes();
        if (stored == null
                || stored.size() != 1
                || mime == null
                || mime.size() != 1
                || sizes == null
                || sizes.size() != 1) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.task_completion_service_impl.12"));
        }
        String url = StrUtil.trim(stored.get(0));
        if (StrUtil.isBlank(url)
                || !url.startsWith("/")
                || url.startsWith("//")
                || url.contains("://")
                || url.contains("..")
                || url.contains("\\")
                || !Set.of("video/mp4", "video/webm", "video/quicktime").contains(mime.get(0))
                || sizes.get(0) == null
                || sizes.get(0) <= 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.task_completion_service_impl.13"));
        }
        return new TencentStoredVideoResult(url, mime.get(0), sizes.get(0));
    }

    private void persistTencentStoredVideoManifest(
            RightHandMediaTask task, TencentStoredVideoResult result, String operator) {
        if (rightHandMediaResultMapper == null)
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.task_completion_service_impl.10"));
        LambdaUpdateWrapper<RightHandMediaResult> update = new LambdaUpdateWrapper<>();
        update.eq(RightHandMediaResult::getTaskId, task.getId());
        update.eq(RightHandMediaResult::getResultIndex, 0);
        update.set(RightHandMediaResult::getOssUrl, result.storedUrl());
        update.set(RightHandMediaResult::getMimeType, result.mimeType());
        update.set(RightHandMediaResult::getFileSize, result.fileSize());
        update.set(RightHandMediaResult::getUpdateBy, operator);
        update.set(RightHandMediaResult::getUpdateTime, new Date());
        if (rightHandMediaResultMapper.update(null, update) != 1) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.task_completion_service_impl.14"));
        }
    }

    private record TencentStoredVideoResult(String storedUrl, String mimeType, long fileSize) {}

    private void recordModelHealth(RightHandMediaTask task, String targetStatus, ProviderTaskResult taskResult) {
        if (COMPOSE_MEDIA_TYPE.equals(task.getMediaType())) {
            return;
        }
        if (MediaTaskStatus.SUCCEEDED.name().equals(targetStatus)) {
            Long latencyMs = Objects.nonNull(task.getCreateTime())
                    ? System.currentTimeMillis() - task.getCreateTime().getTime()
                    : null;
            modelHealthRecorder.recordSuccess(task.getModelName(), task.getMediaType(), latencyMs);
        } else {
            modelHealthRecorder.recordFailure(task.getModelName(), task.getMediaType(), taskResult.getErrorMessage());
        }
    }

    private Map<String, Object> buildSettleUsage(RightHandMediaTask task, ProviderTaskResult taskResult) {
        if (MediaType.TEXT.name().equals(task.getMediaType())) {
            Map<String, Object> actual =
                    cn.tolim.righthand.application.core.media.provider.ProviderUsageSupport.actualUsage(
                            cn.tolim.righthand.application.core.media.provider.ProviderUsageSupport.merge(
                                    TextFailureBillingPolicy.observedUsage(task.getErrorDetailJson()),
                                    taskResult.getUsage()));
            return actual.isEmpty() ? null : actual;
        }
        if (MediaType.AUDIO.name().equals(task.getMediaType()) && taskResult.getUsage() != null) {
            return new HashMap<>(taskResult.getUsage());
        }
        if (Objects.equals(task.getMediaType(), MediaType.IMAGE.name())) {
            int actualCount = 0;
            if (Objects.nonNull(taskResult.getResultCount()) && taskResult.getResultCount() > 0) {
                actualCount = taskResult.getResultCount();
            } else if (taskResult.getResultUrls() != null
                    && !taskResult.getResultUrls().isEmpty()) {
                actualCount = taskResult.getResultUrls().size();
            } else if (StrUtil.isNotBlank(taskResult.getResultUrl())) {
                actualCount = 1;
            }
            Map<String, Object> usage = new HashMap<>();
            usage.put("actualImageCount", Math.max(actualCount, 1));
            usage.put("resultCount", Math.max(actualCount, 1));
            return usage;
        }
        if (Objects.equals(task.getMediaType(), MediaType.VIDEO.name())) {
            Map<String, Object> usage = new HashMap<>();
            if (taskResult.getUsage() != null) usage.putAll(taskResult.getUsage());
            if (taskResult.getProviderCredits() != null
                    && taskResult.getProviderCredits().signum() > 0) {
                usage.put("actualProviderCredits", taskResult.getProviderCredits());
            }
            if (Objects.nonNull(taskResult.getVideoDurationSeconds()) && taskResult.getVideoDurationSeconds() > 0) {
                usage.put("actualDuration", taskResult.getVideoDurationSeconds());
            }
            if (Objects.nonNull(taskResult.getInputVideoSeconds()) && taskResult.getInputVideoSeconds() >= 0) {
                usage.put("actualInputVideoSeconds", taskResult.getInputVideoSeconds());
            }
            if (Objects.nonNull(taskResult.getInputImageCount()) && taskResult.getInputImageCount() >= 0) {
                usage.put("actualInputImageCount", taskResult.getInputImageCount());
            }
            if (taskResult.getVideoBillingDurationSeconds() != null
                    && taskResult.getVideoBillingDurationSeconds().signum() > 0) {
                usage.put("actualDuration", taskResult.getVideoBillingDurationSeconds());
            }
            if (taskResult.getInputVideoBillingDurationSeconds() != null
                    && taskResult.getInputVideoBillingDurationSeconds().signum() >= 0) {
                usage.put("actualInputVideoSeconds", taskResult.getInputVideoBillingDurationSeconds());
            }
            if (Objects.nonNull(taskResult.getCompletionTokens()) && taskResult.getCompletionTokens() > 0) {
                usage.put("completion_tokens", taskResult.getCompletionTokens());
                usage.put("output_tokens", taskResult.getCompletionTokens());
            }
            if (Objects.nonNull(taskResult.getTotalTokens()) && taskResult.getTotalTokens() > 0) {
                usage.put("total_tokens", taskResult.getTotalTokens());
            }
            return usage.isEmpty() ? null : usage;
        }
        return null;
    }

    private String resolveComposeOssRelativePath(String resultUrl) {
        if (StrUtil.isBlank(resultUrl)) {
            return null;
        }
        if (resultUrl.startsWith("/")) {
            return resultUrl;
        }
        try {
            String path = java.net.URI.create(resultUrl).getPath();
            if (StrUtil.isBlank(path)) {
                return null;
            }
            return path.startsWith("/") ? path : "/" + path;
        } catch (Exception e) {
            log.error(Messages.get(
                    "log.application_core.media.service.impl.task_completion_service_impl.10",
                    resultUrl,
                    e.getMessage()));
            return null;
        }
    }

    private void registerAfterCommitOssPersisted(RightHandMediaTask task) {
        Long tid = task.getId();
        Long userId = task.getUserId();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    eventPublisher.publishEvent(new MediaTaskOssPersistedEvent(this, tid, userId));
                }
            });
        } else {
            eventPublisher.publishEvent(new MediaTaskOssPersistedEvent(this, tid, userId));
        }
    }

    private void registerAfterCommitRelease(RightHandMediaTask task) {
        Long userId = task.getUserId();
        Long tid = task.getId();
        String executionPermit = task.getExecutionPermitToken();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    concurrencyLimiter.releaseToken(executionPermit);
                    eventPublisher.publishEvent(new MediaTaskCompletedEvent(this, tid, userId));
                }
            });
        } else {
            concurrencyLimiter.releaseToken(executionPermit);
            eventPublisher.publishEvent(new MediaTaskCompletedEvent(this, tid, userId));
        }
    }

    private void registerAfterCommitReleaseForUnsubmitted(RightHandMediaTask task, boolean wasPending) {
        Long userId = task.getUserId();
        Long tid = task.getId();
        String executionPermit = task.getExecutionPermitToken();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    if (wasPending) {
                        concurrencyLimiter.releaseToken(executionPermit);
                    }
                    eventPublisher.publishEvent(new MediaTaskCompletedEvent(this, tid, userId));
                }
            });
        } else {
            if (wasPending) {
                concurrencyLimiter.releaseToken(executionPermit);
            }
            eventPublisher.publishEvent(new MediaTaskCompletedEvent(this, tid, userId));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean closeUnsubmittedTask(Long taskId, String errorMessage) {
        RightHandMediaTask task = rightHandMediaTaskMapper.selectById(taskId);
        if (task == null) return false;
        var reconciliation = submissionReconciliations.getObject();
        if (reconciliation.hasRecoverableReceipt(task)) return reconciliation.reconcileSubmissionNow(taskId);
        return completeSynchronousExecutionFailure(taskId, task.getExecutionPermitToken());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean cancelQueuedTask(Long taskId, Long userId, String errorMessage) {
        RightHandMediaTask task = rightHandMediaTaskMapper.selectById(taskId);
        if (Objects.isNull(task)) {
            log.info(Messages.get("log.application_core.media.service.impl.task_completion_service_impl.11", taskId));
            return false;
        }
        if (BillingBudgetContext.isBudgetManagedBizTaskType(task.getBizTaskType())) {
            log.info(
                    "budget-managed queued task requires runtime cancellation evidence, taskId={}, bizTaskType={}",
                    taskId,
                    task.getBizTaskType());
            return false;
        }
        if (!Objects.equals(userId, task.getUserId())) {
            log.warn(Messages.get(
                    "log.application_core.media.service.impl.task_completion_service_impl.12", taskId, userId));
            return false;
        }
        if (!MediaTaskStatus.QUEUED.name().equals(task.getStatus())) {
            log.info(Messages.get(
                    "log.application_core.media.service.impl.task_completion_service_impl.13",
                    taskId,
                    task.getStatus()));
            return false;
        }

        String userStr = String.valueOf(userId);
        String safeMessage = MediaTaskPayloadSanitizer.sanitizeForStorage(errorMessage);
        LambdaUpdateWrapper<RightHandMediaTask> casWrapper = new LambdaUpdateWrapper<>();
        casWrapper.eq(RightHandMediaTask::getId, taskId);
        casWrapper.eq(RightHandMediaTask::getUserId, userId);
        casWrapper.eq(RightHandMediaTask::getStatus, MediaTaskStatus.QUEUED.name());
        casWrapper.isNull(RightHandMediaTask::getExecutionPermitToken);
        casWrapper.isNull(RightHandMediaTask::getUpstreamAcceptTime);
        casWrapper.and(neverAccepted -> neverAccepted
                .isNull(RightHandMediaTask::getProviderTaskId)
                .or()
                .eq(RightHandMediaTask::getProviderTaskId, ""));
        casWrapper.set(RightHandMediaTask::getStatus, MediaTaskStatus.FAILED.name());
        casWrapper.set(RightHandMediaTask::getTerminalTime, new Date());
        casWrapper.set(RightHandMediaTask::getErrorMessage, safeMessage);
        casWrapper.set(RightHandMediaTask::getErrorDetailJson, TaskErrorSnapshot.fromMessage(safeMessage));
        MediaTaskArchiveService.PreparedTerminalPayload preparedPayload =
                mediaTaskArchiveService.prepareTerminalPayload(
                        task, MediaTaskStatus.FAILED.name(), task.getResponseJson());
        if (!Objects.equals(preparedPayload.getRequestJson(), task.getRequestJson())) {
            casWrapper.set(RightHandMediaTask::getRequestJson, preparedPayload.getRequestJson());
        }
        casWrapper.set(RightHandMediaTask::getResponseJson, preparedPayload.getResponseJson());
        casWrapper.set(RightHandMediaTask::getUpdateBy, userStr);
        casWrapper.set(RightHandMediaTask::getUpdateTime, new Date());
        if (rightHandMediaTaskMapper.update(null, casWrapper) == 0) {
            log.info(Messages.get("log.application_core.media.service.impl.task_completion_service_impl.14", taskId));
            return false;
        }

        mediaTaskArchiveService.archiveAfterCommit(preparedPayload);
        task = rightHandMediaTaskMapper.selectById(taskId);
        boolean billingWon = billingFacadeService.refundBilling(task);
        if (billingWon) {
            LambdaUpdateWrapper<RightHandMediaTask> billingUpdate = new LambdaUpdateWrapper<>();
            billingUpdate.eq(RightHandMediaTask::getId, taskId);
            billingUpdate.set(RightHandMediaTask::getBillingStatus, task.getBillingStatus());
            billingUpdate.set(RightHandMediaTask::getFrozenAmount, task.getFrozenAmount());
            billingUpdate.set(RightHandMediaTask::getUpdateBy, userStr);
            billingUpdate.set(RightHandMediaTask::getUpdateTime, new Date());
            rightHandMediaTaskMapper.update(null, billingUpdate);
        }
        registerAfterCommitReleaseForUnsubmitted(task, false);
        log.info(Messages.get(
                "log.application_core.media.service.impl.task_completion_service_impl.15", taskId, billingWon));
        return billingWon;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String cancelQueuedUserTask(Long taskId, Long userId) {
        if (taskId == null || taskId <= 0 || userId == null || userId <= 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.13"));
        }
        RightHandMediaTask task = rightHandMediaTaskMapper.selectById(taskId);
        if (task == null || !Objects.equals(task.getUserId(), userId)) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.task_completion_service_impl.15"));
        }
        boolean heartAsync = DispatchMode.HEART_ASYNC.name().equals(task.getDispatchMode());
        if (!MediaType.IMAGE.name().equals(task.getMediaType())
                && !MediaType.VIDEO.name().equals(task.getMediaType())
                && !(heartAsync && MediaType.AUDIO.name().equals(task.getMediaType()))) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.task_completion_service_impl.16"));
        }
        if (!"canvas_node".equals(task.getBizTaskType()) && !"GENERIC_GENERATION".equals(task.getBizTaskType())) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.task_completion_service_impl.17"));
        }
        if (MediaTaskStatus.CANCELLED.name().equals(task.getStatus())) return "ALREADY_CANCELLED";
        if (MediaTaskStatus.QUEUED.name().equals(task.getStatus())) return cancelUnsubmittedUserTask(task, userId);
        if (CanvasMediaTaskCancelPolicy.isHeartAsyncCancelable(task)) return cancelHeartAcceptedUserTask(task);
        return MediaTaskStatus.SUCCEEDED.name().equals(task.getStatus())
                        || MediaTaskStatus.FAILED.name().equals(task.getStatus())
                ? "FINISHED"
                : "IN_PROGRESS";
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String cancelQueuedRuntimeTask(Long taskId, Long userId, Long runId) {
        if (taskId == null || taskId <= 0 || userId == null || userId <= 0 || runId == null || runId <= 0)
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.13"));
        RightHandMediaTask task = rightHandMediaTaskMapper.selectById(taskId);
        if (task == null
                || !Objects.equals(task.getUserId(), userId)
                || !"RUNTIME_RUN".equals(task.getBizTaskType())
                || !Objects.equals(task.getBizTaskId(), runId)) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.task_completion_service_impl.18"));
        }
        return cancelUnsubmittedUserTask(task, userId);
    }

    private String cancelUnsubmittedUserTask(RightHandMediaTask task, Long userId) {
        Long taskId = task.getId();
        String state = task.getStatus();
        if (MediaTaskStatus.CANCELLED.name().equals(state)) return "ALREADY_CANCELLED";
        if (!MediaTaskStatus.QUEUED.name().equals(state)) {
            return MediaTaskStatus.SUCCEEDED.name().equals(state)
                            || MediaTaskStatus.FAILED.name().equals(state)
                    ? "FINISHED"
                    : "IN_PROGRESS";
        }
        if (StrUtil.isNotBlank(task.getProviderTaskId()) || task.getUpstreamAcceptTime() != null) {
            return "IN_PROGRESS";
        }

        String reason = "用户取消，尚未提交上游";
        MediaTaskArchiveService.PreparedTerminalPayload payload = mediaTaskArchiveService.prepareTerminalPayload(
                task, MediaTaskStatus.CANCELLED.name(), task.getResponseJson());
        LambdaUpdateWrapper<RightHandMediaTask> update = new LambdaUpdateWrapper<>();
        update.eq(RightHandMediaTask::getId, taskId)
                .eq(RightHandMediaTask::getUserId, userId)
                .eq(RightHandMediaTask::getBizTaskType, task.getBizTaskType())
                .eq(RightHandMediaTask::getStatus, MediaTaskStatus.QUEUED.name())
                .and(w -> w.isNull(RightHandMediaTask::getProviderTaskId)
                        .or()
                        .eq(RightHandMediaTask::getProviderTaskId, ""))
                .isNull(RightHandMediaTask::getUpstreamAcceptTime);
        update.set(RightHandMediaTask::getStatus, MediaTaskStatus.CANCELLED.name());
        update.set(RightHandMediaTask::getTerminalTime, new Date());
        update.set(RightHandMediaTask::getErrorMessage, reason);
        update.set(RightHandMediaTask::getErrorDetailJson, null);
        update.set(RightHandMediaTask::getRequestJson, payload.getRequestJson());
        update.set(RightHandMediaTask::getResponseJson, payload.getResponseJson());
        update.set(RightHandMediaTask::getUpdateBy, String.valueOf(userId));
        update.set(RightHandMediaTask::getUpdateTime, new Date());
        if (rightHandMediaTaskMapper.update(null, update) == 0) {
            RightHandMediaTask current = rightHandMediaTaskMapper.selectById(taskId);
            if (current != null && MediaTaskStatus.CANCELLED.name().equals(current.getStatus()))
                return "ALREADY_CANCELLED";
            return current != null
                            && (MediaTaskStatus.SUCCEEDED.name().equals(current.getStatus())
                                    || MediaTaskStatus.FAILED.name().equals(current.getStatus()))
                    ? "FINISHED"
                    : "IN_PROGRESS";
        }
        mediaTaskArchiveService.archiveAfterCommit(payload);
        task = rightHandMediaTaskMapper.selectById(taskId);
        boolean billingWon = billingFacadeService.refundBilling(task);
        if (billingWon) {
            rightHandMediaTaskMapper.update(
                    null,
                    new LambdaUpdateWrapper<RightHandMediaTask>()
                            .eq(RightHandMediaTask::getId, taskId)
                            .set(RightHandMediaTask::getBillingStatus, task.getBillingStatus())
                            .set(RightHandMediaTask::getFrozenAmount, task.getFrozenAmount())
                            .set(RightHandMediaTask::getUpdateTime, new Date()));
        }
        registerAfterCommitReleaseForUnsubmitted(task, false);
        return "CANCELLED";
    }

    private String cancelHeartAcceptedUserTask(RightHandMediaTask task) {
        HeartTaskCancellationService.CancelResult result = heartTaskCancellationService.cancel(task);
        if (result.providerResult() != null) {
            completeTask(task.getId(), result.providerResult());
        }
        RightHandMediaTask current = rightHandMediaTaskMapper.selectById(task.getId());
        if (current != null && MediaTaskStatus.CANCELLED.name().equals(current.getStatus())) {
            return result.outcome() == HeartTaskCancellationService.Outcome.CANCELED
                    ? "CANCELLED"
                    : "ALREADY_CANCELLED";
        }
        if (current != null
                && (MediaTaskStatus.SUCCEEDED.name().equals(current.getStatus())
                        || MediaTaskStatus.FAILED.name().equals(current.getStatus()))) return "FINISHED";
        if (result.providerResult() != null) {
            completeTask(task.getId(), result.providerResult());
            current = rightHandMediaTaskMapper.selectById(task.getId());
            if (current != null && MediaTaskStatus.CANCELLED.name().equals(current.getStatus())) {
                return result.outcome() == HeartTaskCancellationService.Outcome.CANCELED
                        ? "CANCELLED"
                        : "ALREADY_CANCELLED";
            }
            if (current != null
                    && (MediaTaskStatus.SUCCEEDED.name().equals(current.getStatus())
                            || MediaTaskStatus.FAILED.name().equals(current.getStatus()))) return "FINISHED";
        }
        log.warn(Messages.get(
                "log.application_core.media.service.impl.task_completion_service_impl.17",
                task.getId(),
                task.getStatus()));
        return "IN_PROGRESS";
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean requeueUnsubmittedTask(Long taskId) {
        RightHandMediaTask task = rightHandMediaTaskMapper.selectById(taskId);
        if (task == null
                || !MediaTaskStatus.PENDING.name().equals(task.getStatus())
                || StrUtil.isNotBlank(task.getProviderTaskId())) {
            return false;
        }
        LambdaUpdateWrapper<RightHandMediaTask> update = new LambdaUpdateWrapper<>();
        update.eq(RightHandMediaTask::getId, taskId);
        update.eq(RightHandMediaTask::getStatus, MediaTaskStatus.PENDING.name());
        update.and(w ->
                w.isNull(RightHandMediaTask::getProviderTaskId).or().eq(RightHandMediaTask::getProviderTaskId, ""));
        update.set(RightHandMediaTask::getStatus, MediaTaskStatus.QUEUED.name());
        update.set(RightHandMediaTask::getErrorMessage, null);
        update.set(RightHandMediaTask::getErrorDetailJson, null);
        Date now = new Date();
        update.set(RightHandMediaTask::getNextPollTime, new Date(now.getTime() + 60_000L));
        update.set(RightHandMediaTask::getRetryCount, Objects.requireNonNullElse(task.getRetryCount(), 0) + 1);
        update.set(RightHandMediaTask::getUpdateTime, now);
        if (rightHandMediaTaskMapper.update(null, update) == 0) {
            return false;
        }
        registerAfterCommitReleaseForUnsubmitted(task, true);
        log.info(Messages.get("log.application_core.media.service.impl.task_completion_service_impl.16", taskId));
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deferUnsubmittedTask(Long taskId) {
        RightHandMediaTask task = rightHandMediaTaskMapper.selectById(taskId);
        if (task == null
                || !BillingBudgetContext.isBudgetManagedBizTaskType(task.getBizTaskType())
                || StrUtil.isNotBlank(task.getProviderTaskId())
                || task.getUpstreamAcceptTime() != null) return false;
        if (MediaTaskStatus.QUEUED.name().equals(task.getStatus())) return true;
        if (!MediaTaskStatus.PENDING.name().equals(task.getStatus())) return false;
        LambdaUpdateWrapper<RightHandMediaTask> update = new LambdaUpdateWrapper<>();
        update.eq(RightHandMediaTask::getId, taskId);
        update.eq(RightHandMediaTask::getStatus, MediaTaskStatus.PENDING.name());
        update.and(w ->
                w.isNull(RightHandMediaTask::getProviderTaskId).or().eq(RightHandMediaTask::getProviderTaskId, ""));
        update.isNull(RightHandMediaTask::getUpstreamAcceptTime);
        update.set(RightHandMediaTask::getStatus, MediaTaskStatus.QUEUED.name());
        update.set(RightHandMediaTask::getNextPollTime, new Date(System.currentTimeMillis() + 60_000L));
        update.set(RightHandMediaTask::getUpdateTime, new Date());
        if (rightHandMediaTaskMapper.update(null, update) == 0) return false;
        registerAfterCommitReleaseForUnsubmitted(task, true);
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deferCanvasVideoForProviderCapacity(Long taskId, String executionPermit) {
        RightHandMediaTask task = rightHandMediaTaskMapper.selectById(taskId);
        if (task == null
                || StrUtil.isBlank(executionPermit)
                || !Objects.equals(task.getExecutionPermitToken(), executionPermit)) return false;
        Date now = new Date();
        int changed = rightHandMediaTaskMapper.update(
                null,
                new LambdaUpdateWrapper<RightHandMediaTask>()
                        .eq(RightHandMediaTask::getId, taskId)
                        .eq(RightHandMediaTask::getBizTaskType, "canvas_node")
                        .eq(RightHandMediaTask::getMediaType, MediaType.VIDEO.name())
                        .eq(RightHandMediaTask::getStatus, MediaTaskStatus.PENDING.name())
                        .eq(RightHandMediaTask::getExecutionPermitToken, executionPermit)
                        .eq(RightHandMediaTask::getBillingStatus, MediaBillingStatus.FROZEN.name())
                        .and(w -> w.isNull(RightHandMediaTask::getProviderTaskId)
                                .or()
                                .eq(RightHandMediaTask::getProviderTaskId, ""))
                        .isNull(RightHandMediaTask::getUpstreamAcceptTime)
                        .set(RightHandMediaTask::getStatus, MediaTaskStatus.QUEUED.name())
                        .set(RightHandMediaTask::getExecutionPermitToken, null)
                        .set(
                                RightHandMediaTask::getNextPollTime,
                                new Date(now.getTime() + CANVAS_PROVIDER_CAPACITY_DELAY_MS))
                        .set(RightHandMediaTask::getUpdateTime, now));
        if (changed == 0) return false;
        Runnable wakeQueue = () -> {
            concurrencyLimiter.releaseToken(executionPermit);
            eventPublisher.publishEvent(new MediaQueueSlotReleasedEvent(taskId));
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    wakeQueue.run();
                }
            });
        } else {
            wakeQueue.run();
        }
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MediaTaskCancellationResult cancelBudgetManagedUnsubmittedTask(Long taskId) {
        return cancelBudgetManagedUnsubmittedTask(MediaTaskCancellationRequest.stop(taskId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MediaTaskCancellationResult cancelBudgetManagedUnsubmittedTask(MediaTaskCancellationRequest request) {
        Long taskId = request == null ? null : request.taskId();
        if (taskId == null || taskId <= 0) {
            throw new ServiceException("MEDIA_TASK_CANCELLATION_TASK_INVALID");
        }
        if (request.purpose() == null
                || (request.isReplan()
                        && (request.expectedRuntimeRunId() == null
                                || request.expectedRuntimeRunFencingToken() == null
                                || StrUtil.isBlank(request.leaseOwner())
                                || request.replanIntentId() == null
                                || request.replanIntentStateRevision() == null
                                || request.replanCommandId() == null))) {
            throw new ServiceException("MEDIA_TASK_CANCELLATION_TICKET_INVALID");
        }
        RightHandMediaTask task = rightHandMediaTaskMapper.selectById(taskId);
        if (task == null || !BillingBudgetContext.isBudgetManagedBizTaskType(task.getBizTaskType())) {
            return MediaTaskCancellationResult.RECONCILE_ONLY;
        }
        if (MediaTaskStatus.CANCELLED.name().equals(task.getStatus())
                || MediaTaskStatus.SUCCEEDED.name().equals(task.getStatus())
                || MediaTaskStatus.FAILED.name().equals(task.getStatus())) {
            return MediaTaskCancellationResult.ALREADY_TERMINAL;
        }
        if (!Set.of(MediaTaskStatus.QUEUED.name(), MediaTaskStatus.PENDING.name())
                        .contains(task.getStatus())
                || StrUtil.isNotBlank(task.getProviderTaskId())
                || task.getUpstreamAcceptTime() != null
                || !MediaBillingStatus.FROZEN.name().equals(task.getBillingStatus())) {
            return MediaTaskCancellationResult.RECONCILE_ONLY;
        }
        MediaTaskCancellationAdmissionDecision decision =
                mediaTaskCancellationAdmissionGate.claimCancellation(task, request);
        if (decision != MediaTaskCancellationAdmissionDecision.CANCEL_NOT_SUBMITTED) {
            return MediaTaskCancellationResult.RECONCILE_ONLY;
        }

        boolean wasPending = MediaTaskStatus.PENDING.name().equals(task.getStatus());
        String reason = request.purpose() == MediaTaskCancellationPurpose.REPLAN
                ? "RUNTIME_REPLAN_CANCELLED_BEFORE_PROVIDER_ENTRY"
                : "RUNTIME_STOPPED_BEFORE_PROVIDER_ENTRY";
        MediaTaskArchiveService.PreparedTerminalPayload payload = mediaTaskArchiveService.prepareTerminalPayload(
                task, MediaTaskStatus.CANCELLED.name(), task.getResponseJson());
        LambdaUpdateWrapper<RightHandMediaTask> update = new LambdaUpdateWrapper<>();
        update.eq(RightHandMediaTask::getId, task.getId())
                .eq(RightHandMediaTask::getBizTaskType, task.getBizTaskType())
                .eq(RightHandMediaTask::getBizTaskId, task.getBizTaskId())
                .eq(RightHandMediaTask::getBillingSnapshotJson, task.getBillingSnapshotJson())
                .eq(RightHandMediaTask::getBillingStatus, MediaBillingStatus.FROZEN.name())
                .in(RightHandMediaTask::getStatus, MediaTaskStatus.QUEUED.name(), MediaTaskStatus.PENDING.name())
                .and(w -> w.isNull(RightHandMediaTask::getProviderTaskId)
                        .or()
                        .eq(RightHandMediaTask::getProviderTaskId, ""))
                .isNull(RightHandMediaTask::getUpstreamAcceptTime);
        Date now = new Date();
        update.set(RightHandMediaTask::getStatus, MediaTaskStatus.CANCELLED.name());
        update.set(RightHandMediaTask::getTerminalTime, now);
        update.set(RightHandMediaTask::getErrorMessage, reason);
        update.set(RightHandMediaTask::getErrorDetailJson, null);
        update.set(RightHandMediaTask::getRequestJson, payload.getRequestJson());
        update.set(RightHandMediaTask::getResponseJson, payload.getResponseJson());
        update.set(
                RightHandMediaTask::getUpdateBy,
                request.purpose() == MediaTaskCancellationPurpose.REPLAN ? "runtime-replan" : "runtime-stop");
        update.set(RightHandMediaTask::getUpdateTime, now);
        if (rightHandMediaTaskMapper.update(null, update) != 1) {
            return MediaTaskCancellationResult.RECONCILE_ONLY;
        }

        RightHandMediaTask cancelled = rightHandMediaTaskMapper.selectById(taskId);
        if (cancelled == null
                || !MediaTaskStatus.CANCELLED.name().equals(cancelled.getStatus())
                || !billingFacadeService.refundBilling(cancelled)) {
            throw new ServiceException("MEDIA_TASK_CANCELLATION_REFUND_INCOMPLETE");
        }
        rightHandMediaTaskMapper.update(
                null,
                new LambdaUpdateWrapper<RightHandMediaTask>()
                        .eq(RightHandMediaTask::getId, taskId)
                        .set(RightHandMediaTask::getBillingStatus, cancelled.getBillingStatus())
                        .set(RightHandMediaTask::getFrozenAmount, cancelled.getFrozenAmount())
                        .set(RightHandMediaTask::getActualCost, cancelled.getActualCost())
                        .set(RightHandMediaTask::getUpdateTime, new Date()));
        mediaTaskArchiveService.archiveAfterCommit(payload);
        registerAfterCommitReleaseForUnsubmitted(cancelled, wasPending);
        return MediaTaskCancellationResult.CANCELLED;
    }
}
