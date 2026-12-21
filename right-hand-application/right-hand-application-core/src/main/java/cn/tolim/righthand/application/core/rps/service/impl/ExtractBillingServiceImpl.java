package cn.tolim.righthand.application.core.rps.service.impl;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.billing.dto.BillingCalcResult;
import cn.tolim.righthand.application.core.billing.enums.BillingConstants;
import cn.tolim.righthand.application.core.billing.enums.BillingMode;
import cn.tolim.righthand.application.core.billing.enums.MeterType;
import cn.tolim.righthand.application.core.billing.model.BillingSnapshot;
import cn.tolim.righthand.application.core.billing.service.BillingAmountCalculator;
import cn.tolim.righthand.application.core.billing.service.BillingRecordMetadataService;
import cn.tolim.righthand.application.core.billing.service.IAccountUpdateService;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.media.enums.MediaBillingStatus;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.provider.TextFailureBillingPolicy;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTaskBillingSnapshot;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskBillingSnapshotService;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskService;
import cn.tolim.righthand.application.core.rps.enums.ExtractBillingStatus;
import cn.tolim.righthand.application.core.rps.service.IExtractBillingService;
import cn.tolim.righthand.application.core.rps.service.IExtractBillingService.ResumeBillingContext;
import cn.tolim.righthand.application.core.rps.service.IExtractBillingService.ResumeBillingRecovery;
import cn.tolim.righthand.application.core.rps.service.IExtractBillingService.ResumeTaskMutation;
import cn.tolim.righthand.application.core.rps.service.IExtractBillingService.ResumeTaskState;
import cn.tolim.righthand.application.core.rps.service.IExtractBillingService.TextCallBillingContext;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
public class ExtractBillingServiceImpl implements IExtractBillingService {
    private static final String SNAPSHOT_STAGE_FROZEN = "FROZEN";
    private static final String SNAPSHOT_STAGE_SETTLED = "SETTLED";
    private static final String SNAPSHOT_STAGE_SETTLE_PLAN = "SETTLE_PLAN";
    private static final String RESUME_ROLLBACK_STATE_PREPARED = "PREPARED";
    private static final String RESUME_ROLLBACK_STATE_FUNDS_FROZEN = "FUNDS_FROZEN";
    private static final String RESUME_ROLLBACK_STATE_DISPATCH_INTENT = "DISPATCH_INTENT";
    private static final String RESUME_ROLLBACK_STATE_DISPATCH_CONFIRMED = "DISPATCH_CONFIRMED";
    private static final String RESUME_ROLLBACK_STATE_REQUIRED = "ROLLBACK_REQUIRED";
    private static final String SNAPSHOT_STAGE_RESUME_PREPARED = "RESUME_PREPARED";
    private static final String SNAPSHOT_STAGE_RESUME_FUNDS_FROZEN = "RESUME_FUNDS_FROZEN";
    private static final String SNAPSHOT_STAGE_RESUME_DISPATCH_INTENT = "RESUME_DISPATCH_INTENT";
    private static final String SNAPSHOT_STAGE_RESUME_DISPATCH_CONFIRMED = "RESUME_DISPATCH_CONFIRMED";
    private static final String SNAPSHOT_STAGE_RESUME_ROLLBACK_REQUIRED = "RESUME_ROLLBACK_REQUIRED";
    private static final List<String> RESUME_SNAPSHOT_STAGES = List.of(
            SNAPSHOT_STAGE_RESUME_PREPARED,
            SNAPSHOT_STAGE_RESUME_FUNDS_FROZEN,
            SNAPSHOT_STAGE_RESUME_DISPATCH_INTENT,
            SNAPSHOT_STAGE_RESUME_DISPATCH_CONFIRMED,
            SNAPSHOT_STAGE_RESUME_ROLLBACK_REQUIRED);
    private static final List<String> STALE_RESUME_RECOVERY_STAGES = List.of(
            SNAPSHOT_STAGE_RESUME_PREPARED,
            SNAPSHOT_STAGE_RESUME_FUNDS_FROZEN,
            SNAPSHOT_STAGE_RESUME_DISPATCH_INTENT,
            SNAPSHOT_STAGE_RESUME_ROLLBACK_REQUIRED);
    private static final long RESUME_RECOVERY_STALE_MILLIS = 60_000L;
    private static final String BILLING_BATCH_TYPE_MULTI_MODEL_EXTRACT = "asset_extract_multi_model";
    private static final String TASK_TYPE_ASSET_EXTRACT = "asset_extract";
    private static final String TASK_TYPE_FORM_GENERATE = "form_generate";
    private static final String TASK_TYPE_FORM_GENERATE_BATCH = "form_generate_batch";
    private static final String TASK_TYPE_FORM_IMAGE_BATCH = "form_image_batch";
    private static final String TASK_TYPE_FORM_CARD_IMAGE_BATCH = "form_card_image_batch";
    private static final String TASK_TYPE_STORYBOARD_IMAGE_PROMPT = "storyboard_image_prompt_batch";
    private static final String TASK_TYPE_STORYBOARD_VIDEO_PROMPT = "storyboard_video_prompt_batch";
    private static final String TASK_TYPE_STORYBOARD_SCRIPT = "storyboard_script_batch";
    private static final String SNAPSHOT_KEY_BILLING_OWNER = "billingOwner";
    private static final String BILLING_OWNER_PARENT_TASK = "PARENT_TASK";
    private static final String BILLING_OWNER_MEDIA_TASK = "MEDIA_TASK";
    private static final String SNAPSHOT_KEY_BILLING_POLICY = "billingPolicy";
    private static final String BILLING_POLICY_ROLLING_TEXT_CALL = "ROLLING_TEXT_CALL";
    private static final Set<String> ROLLING_TEXT_TASK_TYPES = Set.of(
            TASK_TYPE_ASSET_EXTRACT,
            TASK_TYPE_FORM_GENERATE,
            TASK_TYPE_FORM_GENERATE_BATCH,
            TASK_TYPE_STORYBOARD_SCRIPT,
            TASK_TYPE_STORYBOARD_IMAGE_PROMPT,
            TASK_TYPE_STORYBOARD_VIDEO_PROMPT);
    private static final String TASK_STATUS_PROCESSING = "PROCESSING";
    private static final String TASK_STATUS_FINALIZING = "FINALIZING";
    private static final String TASK_STATUS_RECOVERING = "RECOVERING";
    private static final String TASK_STATUS_FAILED = "FAILED";
    private static final String TASK_STATUS_SUCCEEDED = "SUCCEEDED";
    private static final String TASK_STATUS_PARTIAL_FAILED = "PARTIAL_FAILED";
    private static final String TASK_STATUS_CANCELLED = "CANCELLED";
    private static final String MEDIA_BIZ_TYPE_EXTRACT = "extract";
    private static final String MEDIA_BIZ_TYPE_STORYBOARD_SCRIPT = "storyboard_script";
    private static final String MEDIA_BIZ_TYPE_IMAGE_PROMPT = "storyboard_image_prompt";
    private static final String MEDIA_BIZ_TYPE_VIDEO_PROMPT = "storyboard_video_prompt";
    private static final String USAGE_KEY_MODEL_USAGES = "model_usages";
    private static final String USAGE_KEY_AGGREGATION_COMPLETE = "aggregation_complete";
    private static final String USAGE_KEY_SUCCESSFUL_CALL_COUNT = "successful_call_count";
    private static final String USAGE_KEY_USAGE_CALL_COUNT = "usage_call_count";
    private static final String USAGE_KEY_SUCCESSFUL_USAGE_CALL_COUNT = "successful_usage_call_count";
    private static final String USAGE_KEY_COMPLETE_USAGE_CALL_COUNT = "complete_usage_call_count";
    private static final String USAGE_KEY_OBSERVED_COMPLETE_USAGE_CALL_COUNT = "observed_complete_usage_call_count";
    private static final String USAGE_KEY_SUCCESSFUL_COMPLETE_USAGE_CALL_COUNT = "successful_complete_usage_call_count";
    private static final String USAGE_KEY_BILLABLE_CALL_COUNT = "billable_call_count";
    private static final String USAGE_KEY_PROVIDER_STARTED_CALL_COUNT = "provider_started_call_count";
    private static final String USAGE_KEY_INPUT_TOKENS = "input_tokens";
    private static final String USAGE_KEY_OUTPUT_TOKENS = "output_tokens";
    private static final String USAGE_KEY_UNCACHED_INPUT_TOKENS = "uncached_input_tokens";
    private static final String USAGE_KEY_CACHED_INPUT_TOKENS = "cached_input_tokens";
    private static final String USAGE_KEY_CACHE_READ_INPUT_TOKENS = "cache_read_input_tokens";
    private static final String USAGE_KEY_CACHE_WRITE_INPUT_TOKENS = "cache_write_input_tokens";
    private static final String USAGE_KEY_VISIBLE_OUTPUT_TOKENS = "visible_output_tokens";
    private static final String USAGE_KEY_REASONING_TOKENS = "reasoning_tokens";
    private static final String USAGE_KEY_PROVIDER_CAPTURED = "provider_usage_captured";
    private static final String USAGE_KEY_INPUT_COMPLETE = "input_usage_complete";
    private static final String USAGE_KEY_OUTPUT_COMPLETE = "output_usage_complete";
    private static final String USAGE_KEY_INPUT_BUCKETS_COMPLETE = "input_token_buckets_complete";
    private static final String USAGE_KEY_OUTPUT_BUCKETS_COMPLETE = "output_token_buckets_complete";
    private static final String USAGE_KEY_CALL_USAGES = "call_usages";
    private static final String CALL_USAGE_KEY_MEDIA_TASK_ID = "media_task_id";
    private static final String CALL_USAGE_KEY_MODEL_CODE = "model_code";
    private static final String CALL_USAGE_KEY_SUCCESSFUL = "successful";
    private static final String CALL_USAGE_KEY_HAS_USAGE = "has_usage";
    private static final String CALL_USAGE_KEY_HAS_ANY_PROVIDER_USAGE = "has_any_provider_usage";
    private static final String CALL_USAGE_KEY_COMPLETE_PARENT_USAGE = "complete_parent_usage";
    private static final String CALL_USAGE_KEY_PROVIDER_STARTED = "provider_started";
    private static final String CALL_USAGE_KEY_BILLABLE = "billable";
    private static final String CALL_USAGE_KEY_CALL_SLOT = "call_slot";
    private static final String CALL_IDENTITY_INPUT_SHA_MARKER = ",inputSha=";
    private static final String SNAPSHOT_KEY_USAGE_START_MEDIA_TASK_ID = "usageStartMediaTaskId";
    private static final String SETTLE_PLAN_KEY_TRACE_ID = "traceId";
    private static final String SETTLE_PLAN_KEY_USAGE_DATA = "usageData";
    private static final String SNAPSHOT_KEY_EXPECTED_CALL_COUNT = "expectedCallCount";
    private static final String SNAPSHOT_KEY_UNIT_PRE_HOLD_AMOUNT = "unitPreHoldAmount";
    private static final String SNAPSHOT_KEY_CALL_ESTIMATES = "callEstimates";
    private static final String SNAPSHOT_KEY_SETTLED_CALLS = "settledCalls";
    private static final String MEDIA_TASK_STATUS_SUCCEEDED = "SUCCEEDED";
    private static final String MEDIA_TASK_STATUS_FAILED = "FAILED";

    @Autowired
    private IRightHandExtractTaskService extractTaskService;

    @Autowired
    private IRightHandComicProjectService comicProjectService;

    @Autowired
    private RightHandMediaTaskMapper rightHandMediaTaskMapper;

    @Autowired
    private IRightHandExtractTaskBillingSnapshotService billingSnapshotService;

    @Autowired
    private IAccountUpdateService accountUpdateService;

    @Autowired
    private BillingAmountCalculator billingAmountCalculator;

    @Autowired
    private BillingRecordMetadataService billingRecordMetadataService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Value("${right-hand.billing.text.rolling-enabled:true}")
    private boolean rollingTextBillingEnabled;

    @Override
    public void prepareBilling(Long taskId, Long userId, BigDecimal frozenAmount, String billingSnapshotJson) {
        frozenAmount = Objects.isNull(frozenAmount) ? null : BillingConstants.normalizeAccountAmount(frozenAmount);
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (task == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_task_access.1"));
        }
        if (task.getBillingTraceId() != null) {
            return;
        }

        boolean persistOwner = ROLLING_TEXT_TASK_TYPES.contains(task.getTaskType());
        boolean mediaTaskOwner = persistOwner && rollingTextBillingEnabled;
        if (persistOwner) {
            billingSnapshotJson = withBillingOwner(billingSnapshotJson, mediaTaskOwner);
            if (mediaTaskOwner) {
                frozenAmount = BillingConstants.normalizeAccountAmount(BigDecimal.ZERO);
            }
        }

        String traceId = IdUtil.fastSimpleUUID();
        String priorSnapshotRef = task.getBillingSnapshotJson();
        String priorSnapshotJson = resolveBillingSnapshotJson(taskId, priorSnapshotRef);

        if (frozenAmount == null || frozenAmount.compareTo(BigDecimal.ZERO) <= 0) {
            boolean reserved = reserveBillingCycle(taskId, traceId, BigDecimal.ZERO, billingSnapshotJson);
            if (!reserved) {
                RightHandExtractTask reloaded = extractTaskService.selectRightHandExtractTaskById(taskId);
                if (reloaded != null && reloaded.getBillingTraceId() != null) {
                    log.info(Messages.get(
                            "log.application_core.rps.service.impl.extract_billing_service_impl.1",
                            taskId,
                            reloaded.getBillingTraceId()));
                    return;
                }
                log.warn(Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.2", taskId));
                throw new ServiceException(
                        Messages.get("error.application_core.billing.service.impl.account_update_service_impl.1"));
            }
            return;
        }

        boolean reserved = reserveBillingCycle(taskId, traceId, frozenAmount, billingSnapshotJson);
        if (!reserved) {
            RightHandExtractTask reloaded = extractTaskService.selectRightHandExtractTaskById(taskId);
            if (reloaded != null && reloaded.getBillingTraceId() != null) {
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.extract_billing_service_impl.1",
                        taskId,
                        reloaded.getBillingTraceId()));
                return;
            }
            log.warn(Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.3", taskId));
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.account_update_service_impl.1"));
        }

        try {
            String bizName = billingRecordMetadataService.buildExtractBizName(task, false);
            String modelCodes = billingRecordMetadataService.resolveExtractModelCodes(task);
            accountUpdateService.freeze(userId, frozenAmount, traceId, "extract", bizName, modelCodes);

            log.info(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.4",
                    taskId,
                    userId,
                    traceId,
                    frozenAmount));
        } catch (RuntimeException freezeEx) {
            if (!hasFreezeRecordFailClosed(traceId)) {
                try {
                    rollbackBillingTraceOnFreezeFail(taskId, traceId, priorSnapshotJson, priorSnapshotRef);
                } catch (Exception rollbackEx) {
                    log.error(
                            Messages.get(
                                    "log.application_core.rps.service.impl.extract_billing_service_impl.5",
                                    taskId,
                                    traceId),
                            rollbackEx);
                }
            } else {
                log.error(Messages.get(
                        "log.application_core.rps.service.impl.extract_billing_service_impl.6", taskId, traceId));
            }
            throw freezeEx;
        }
    }

    private boolean reserveBillingCycle(
            Long taskId, String traceId, BigDecimal frozenAmount, String billingSnapshotJson) {
        Boolean reserved = transactionTemplate.execute(status -> {
            if (casReserveBillingTrace(taskId, traceId, frozenAmount, billingSnapshotJson) == 0) {
                return Boolean.FALSE;
            }
            saveBillingSnapshot(taskId, SNAPSHOT_STAGE_FROZEN, billingSnapshotJson);
            return Boolean.TRUE;
        });
        return Boolean.TRUE.equals(reserved);
    }

    private int casReserveBillingTrace(
            Long taskId, String traceId, BigDecimal frozenAmount, String billingSnapshotJson) {
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.isNull(RightHandExtractTask::getBillingTraceId);
        update.set(RightHandExtractTask::getBillingTraceId, traceId);
        update.set(RightHandExtractTask::getBillingStatus, ExtractBillingStatus.FROZEN.name());
        if (frozenAmount != null) {
            update.set(RightHandExtractTask::getFrozenAmount, frozenAmount);
        }
        update.set(
                RightHandExtractTask::getBillingSnapshotJson,
                StrUtil.isBlank(billingSnapshotJson) ? null : buildSnapshotRefJson(SNAPSHOT_STAGE_FROZEN));
        return extractTaskService.getBaseMapper().update(null, update);
    }

    private void rollbackBillingTraceOnFreezeFail(
            Long taskId, String traceId, String priorSnapshotJson, String priorSnapshotRef) {
        String priorSnapshotStage = resolveSnapshotStage(priorSnapshotRef);
        if (StrUtil.isBlank(priorSnapshotStage) && StrUtil.isNotBlank(priorSnapshotJson)) {
            priorSnapshotStage = SNAPSHOT_STAGE_FROZEN;
        }
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.eq(RightHandExtractTask::getBillingTraceId, traceId);
        update.eq(RightHandExtractTask::getBillingStatus, ExtractBillingStatus.FROZEN.name());
        update.set(RightHandExtractTask::getBillingTraceId, null);
        update.set(RightHandExtractTask::getBillingStatus, (Object) null);
        update.set(RightHandExtractTask::getFrozenAmount, null);
        update.set(
                RightHandExtractTask::getBillingSnapshotJson,
                buildRestoredSnapshotRefJson(priorSnapshotStage, priorSnapshotJson));
        int rows = extractTaskService.getBaseMapper().update(null, update);
        if (rows > 0) {
            restoreSnapshotAfterRollback(taskId, priorSnapshotStage, priorSnapshotJson);
        }
    }

    @Override
    public ResumeBillingContext rearmBillingForResume(
            Long taskId,
            Long userId,
            BigDecimal frozenAmount,
            String billingSnapshotJson,
            String expectedTerminalStatus,
            ResumeTaskMutation taskMutation,
            String dispatchMode) {
        if (StrUtil.isBlank(expectedTerminalStatus) || !("MQ".equals(dispatchMode) || "LOCAL".equals(dispatchMode))) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.7",
                    taskId,
                    expectedTerminalStatus,
                    dispatchMode));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.50"));
        }
        BigDecimal requestedFrozen = frozenAmount == null
                ? BillingConstants.normalizeAccountAmount(BigDecimal.ZERO)
                : BillingConstants.normalizeAccountAmount(frozenAmount);
        String traceId = IdUtil.fastSimpleUUID();
        RightHandExtractTask preflightTask = extractTaskService.selectRightHandExtractTaskById(taskId);
        Long assetExtractProjectId =
                Objects.nonNull(preflightTask) && Objects.equals(TASK_TYPE_ASSET_EXTRACT, preflightTask.getTaskType())
                        ? preflightTask.getProjectId()
                        : null;
        RightHandExtractTask[] metadataTask = new RightHandExtractTask[1];
        BigDecimal[] cycleFrozenAmount = new BigDecimal[1];
        ResumeBillingContext preparedContext;
        try {
            preparedContext = transactionTemplate.execute(status -> {
                if (Objects.nonNull(assetExtractProjectId)) {
                    RightHandComicProject lockedProject = comicProjectService
                            .list(Wrappers.<RightHandComicProject>lambdaQuery()
                                    .select(RightHandComicProject::getId)
                                    .eq(RightHandComicProject::getId, assetExtractProjectId)
                                    .eq(RightHandComicProject::getUserId, userId)
                                    .eq(RightHandComicProject::getDelFlag, "0")
                                    .last("FOR UPDATE"))
                            .stream()
                            .findFirst()
                            .orElse(null);
                    if (Objects.isNull(lockedProject)) {
                        throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.1"));
                    }
                }
                RightHandExtractTask lockedTask = selectTaskForUpdate(taskId);
                if (lockedTask == null
                        || !Objects.equals(userId, lockedTask.getUserId())
                        || !"0".equals(lockedTask.getDelFlag())) {
                    throw new ServiceException(
                            Messages.get("error.application_core.media.provider.audio.official_audio_task_access.1"));
                }
                if (!Objects.equals(expectedTerminalStatus, lockedTask.getStatus())) {
                    log.info(Messages.get(
                            "log.application_core.rps.service.impl.extract_billing_service_impl.8",
                            taskId,
                            expectedTerminalStatus,
                            lockedTask.getStatus()));
                    throw new ServiceException(
                            Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.50"));
                }
                assertResumeContextReadyForNewCycle(lockedTask);

                String oldBillingStatus = lockedTask.getBillingStatus();
                String oldTraceId = lockedTask.getBillingTraceId();
                BigDecimal oldFrozen = lockedTask.getFrozenAmount();
                String oldSnapshotRef = lockedTask.getBillingSnapshotJson();
                String oldSnapshotJson = resolveBillingSnapshotJson(taskId, oldSnapshotRef);
                String oldSnapshotStage = resolvePriorSnapshotStage(oldBillingStatus, oldSnapshotRef, oldSnapshotJson);
                boolean persistOwner = ROLLING_TEXT_TASK_TYPES.contains(lockedTask.getTaskType());
                boolean mediaTaskOwner = persistOwner && isMediaTaskBillingOwner(lockedTask);
                BigDecimal frozen =
                        mediaTaskOwner ? BillingConstants.normalizeAccountAmount(BigDecimal.ZERO) : requestedFrozen;
                String cycleSnapshotJson =
                        persistOwner ? withBillingOwner(billingSnapshotJson, mediaTaskOwner) : billingSnapshotJson;
                if (mediaTaskOwner) {
                    long usageStartMediaTaskId =
                            findLatestMediaTaskId(taskId, resolveMediaBizTaskType(lockedTask.getTaskType()));
                    cycleSnapshotJson = withUsageStartMediaTaskId(cycleSnapshotJson, usageStartMediaTaskId);
                }
                boolean settledCycle = ExtractBillingStatus.SUCCESS.name().equals(oldBillingStatus)
                        || ExtractBillingStatus.FAILED.name().equals(oldBillingStatus);
                boolean dispatchOnlyTask = Objects.equals(TASK_TYPE_FORM_IMAGE_BATCH, lockedTask.getTaskType())
                        || Objects.equals(TASK_TYPE_FORM_CARD_IMAGE_BATCH, lockedTask.getTaskType());
                boolean dispatchOnlyCycle = (StrUtil.isBlank(oldBillingStatus) || "INIT".equals(oldBillingStatus))
                        && (oldFrozen == null || oldFrozen.compareTo(BigDecimal.ZERO) <= 0)
                        && (StrUtil.isBlank(oldTraceId) || dispatchOnlyTask);
                if (!settledCycle && !dispatchOnlyCycle) {
                    log.info(Messages.get(
                            "log.application_core.rps.service.impl.extract_billing_service_impl.9",
                            taskId,
                            oldBillingStatus));
                    throw new ServiceException(
                            Messages.get("error.application_core.rps.service.impl.extract_billing_service_impl.1"));
                }

                ResumeTaskState actualTaskState = new ResumeTaskState(
                        lockedTask.getStatus(),
                        lockedTask.getErrorMessage(),
                        lockedTask.getRemark(),
                        lockedTask.getInputSnapshot(),
                        lockedTask.getTotalCount());
                ResumeBillingContext context = new ResumeBillingContext(
                        oldBillingStatus,
                        oldTraceId,
                        oldFrozen,
                        oldSnapshotJson,
                        oldSnapshotRef,
                        oldSnapshotStage,
                        traceId,
                        actualTaskState,
                        dispatchMode,
                        null,
                        RESUME_ROLLBACK_STATE_PREPARED);
                saveResumeRollbackContext(lockedTask, context);

                LambdaUpdateWrapper<RightHandExtractTask> reset = Wrappers.lambdaUpdate();
                reset.eq(RightHandExtractTask::getId, taskId);
                reset.eq(RightHandExtractTask::getUserId, userId);
                reset.eq(RightHandExtractTask::getStatus, expectedTerminalStatus);
                appendNullableEquals(reset, RightHandExtractTask::getBillingStatus, oldBillingStatus);
                appendNullableEquals(reset, RightHandExtractTask::getBillingTraceId, oldTraceId);
                appendNullableEquals(reset, RightHandExtractTask::getFrozenAmount, oldFrozen);
                appendNullableEquals(reset, RightHandExtractTask::getBillingSnapshotJson, oldSnapshotRef);
                reset.set(RightHandExtractTask::getStatus, "PENDING");
                reset.set(RightHandExtractTask::getErrorMessage, null)
                        .set(RightHandExtractTask::getErrorDetailJson, null);
                if (taskMutation != null && taskMutation.replaceRemark()) {
                    reset.set(RightHandExtractTask::getRemark, taskMutation.remark());
                }
                if (taskMutation != null && taskMutation.replaceInputSnapshot()) {
                    reset.set(RightHandExtractTask::getInputSnapshot, taskMutation.inputSnapshot());
                }
                if (taskMutation != null && taskMutation.replaceTotalCount()) {
                    reset.set(RightHandExtractTask::getTotalCount, taskMutation.totalCount());
                }
                reset.set(RightHandExtractTask::getBillingTraceId, traceId);
                reset.set(RightHandExtractTask::getFrozenAmount, frozen);
                reset.set(
                        RightHandExtractTask::getBillingSnapshotJson,
                        StrUtil.isBlank(cycleSnapshotJson) ? null : buildSnapshotRefJson(SNAPSHOT_STAGE_FROZEN));
                reset.set(RightHandExtractTask::getBillingStatus, ExtractBillingStatus.FROZEN.name());
                reset.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
                reset.set(RightHandExtractTask::getUpdateBy, String.valueOf(userId));
                if (extractTaskService.getBaseMapper().update(null, reset) == 0) {
                    throw new ServiceException(
                            Messages.get("error.application_core.rps.service.impl.extract_billing_service_impl.1"));
                }
                saveBillingSnapshot(taskId, SNAPSHOT_STAGE_FROZEN, cycleSnapshotJson);
                metadataTask[0] = lockedTask;
                cycleFrozenAmount[0] = frozen;
                return context;
            });
        } catch (RuntimeException reserveEx) {
            log.info(Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.10", taskId));
            throw reserveEx;
        }

        if (preparedContext == null || metadataTask[0] == null) {
            log.error(Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.11", taskId));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.extract_billing_service_impl.2"));
        }
        BigDecimal frozen = cycleFrozenAmount[0];
        if (frozen == null) {
            log.error(Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.12", taskId));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.extract_billing_service_impl.2"));
        }

        try {
            if (frozen.compareTo(BigDecimal.ZERO) > 0) {
                String bizName = billingRecordMetadataService.buildExtractBizName(metadataTask[0], true);
                String modelCodes = billingRecordMetadataService.resolveExtractModelCodes(metadataTask[0]);
                accountUpdateService.freeze(userId, frozen, traceId, "extract", bizName, modelCodes);
            }
            ResumeBillingContext frozenContext = transitionResumeRollbackState(
                    taskId, preparedContext, RESUME_ROLLBACK_STATE_PREPARED, RESUME_ROLLBACK_STATE_FUNDS_FROZEN);
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.13",
                    taskId,
                    userId,
                    traceId,
                    frozen));
            return frozenContext;
        } catch (RuntimeException rearmEx) {
            if (requestResumeBillingRollback(taskId, userId, preparedContext)) {
                rollbackResumeBilling(taskId, userId, preparedContext);
            }
            log.error(
                    Messages.get(
                            "log.application_core.rps.service.impl.extract_billing_service_impl.14", taskId, traceId),
                    rearmEx);
            throw rearmEx;
        }
    }

    @Override
    public TextCallBillingContext resolveTextCallBillingContext(Long taskId) {
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (task == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_task_access.1"));
        }
        boolean mediaTaskBilling = isMediaTaskBillingOwner(task);
        if (StrUtil.isBlank(task.getBillingTraceId())) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.extract_billing_service_impl.2"));
        }
        ResumeBillingContext resumeContext = loadResumeRollbackContext(taskId);
        String priorTraceId =
                resumeContext != null && Objects.equals(task.getBillingTraceId(), resumeContext.resumeTraceId())
                        ? resumeContext.priorTraceId()
                        : null;
        return new TextCallBillingContext(
                mediaTaskBilling,
                task.getBillingTraceId(),
                task.getTaskType(),
                priorTraceId,
                task.getProjectId(),
                task.getEpisodeId());
    }

    @Override
    public void assertRollingTextCallExecution(Long taskId, Long userId, String expectedTraceId) {
        if (Objects.isNull(taskId) || Objects.isNull(userId) || StrUtil.isBlank(expectedTraceId)) {
            throw new TextTaskExecutionRejectedException();
        }
        RightHandExtractTask lockedTask = selectTaskForUpdate(taskId);
        boolean mediaOwner;
        try {
            mediaOwner = Objects.nonNull(lockedTask) && isMediaTaskBillingOwner(lockedTask);
        } catch (RuntimeException e) {
            log.info(
                    Messages.get(
                            "log.application_core.rps.service.impl.extract_billing_service_impl.15",
                            taskId,
                            expectedTraceId),
                    e);
            throw new TextTaskExecutionRejectedException();
        }
        if (Objects.isNull(lockedTask)
                || !Objects.equals(userId, lockedTask.getUserId())
                || !Objects.equals(expectedTraceId, lockedTask.getBillingTraceId())
                || !ROLLING_TEXT_TASK_TYPES.contains(lockedTask.getTaskType())
                || !mediaOwner
                || !ExtractBillingStatus.FROZEN.name().equals(lockedTask.getBillingStatus())
                || !isWorkerSettlementStatus(lockedTask.getStatus())) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.16",
                    taskId,
                    expectedTraceId,
                    lockedTask == null ? null : lockedTask.getStatus(),
                    lockedTask == null ? null : lockedTask.getBillingStatus()));
            throw new TextTaskExecutionRejectedException();
        }
    }

    @Override
    public void assertTextTaskBusinessCommit(Long taskId, Long userId, String expectedTraceId) {
        if (Objects.isNull(taskId) || Objects.isNull(userId) || StrUtil.isBlank(expectedTraceId)) {
            throw new TextTaskExecutionRejectedException();
        }
        RightHandExtractTask lockedTask = selectTaskForUpdate(taskId);
        boolean validIdentity = Objects.nonNull(lockedTask)
                && Objects.equals(userId, lockedTask.getUserId())
                && Objects.equals(expectedTraceId, lockedTask.getBillingTraceId())
                && isWorkerSettlementStatus(lockedTask.getStatus());
        boolean mediaOwner;
        try {
            mediaOwner = validIdentity && isMediaTaskBillingOwner(lockedTask);
        } catch (RuntimeException e) {
            log.info(
                    Messages.get(
                            "log.application_core.rps.service.impl.extract_billing_service_impl.17",
                            taskId,
                            expectedTraceId),
                    e);
            throw new TextTaskExecutionRejectedException();
        }
        boolean frozenCycle =
                validIdentity && ExtractBillingStatus.FROZEN.name().equals(lockedTask.getBillingStatus());
        boolean legacyStoryboardResume = validIdentity
                && !mediaOwner
                && TASK_TYPE_STORYBOARD_SCRIPT.equals(lockedTask.getTaskType())
                && StrUtil.startWith(lockedTask.getRemark(), "RESUME_TRACE:")
                && (ExtractBillingStatus.SUCCESS.name().equals(lockedTask.getBillingStatus())
                        || ExtractBillingStatus.FAILED.name().equals(lockedTask.getBillingStatus()));
        boolean validOwner = (frozenCycle || legacyStoryboardResume)
                && (!mediaOwner || ROLLING_TEXT_TASK_TYPES.contains(lockedTask.getTaskType()));
        if (!validOwner) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.18",
                    taskId,
                    expectedTraceId,
                    lockedTask == null ? null : lockedTask.getStatus(),
                    lockedTask == null ? null : lockedTask.getBillingStatus()));
            throw new TextTaskExecutionRejectedException();
        }
    }

    private String withBillingOwner(String snapshotJson, boolean mediaTaskOwner) {
        JSONObject snapshot = StrUtil.isBlank(snapshotJson) ? new JSONObject() : JSONUtil.parseObj(snapshotJson);
        snapshot.set(SNAPSHOT_KEY_BILLING_OWNER, mediaTaskOwner ? BILLING_OWNER_MEDIA_TASK : BILLING_OWNER_PARENT_TASK);
        if (mediaTaskOwner) {
            snapshot.set(SNAPSHOT_KEY_BILLING_POLICY, BILLING_POLICY_ROLLING_TEXT_CALL);
        } else {
            snapshot.remove(SNAPSHOT_KEY_BILLING_POLICY);
        }
        return snapshot.toString();
    }

    private String withUsageStartMediaTaskId(String snapshotJson, long usageStartMediaTaskId) {
        JSONObject snapshot = StrUtil.isBlank(snapshotJson) ? new JSONObject() : JSONUtil.parseObj(snapshotJson);
        snapshot.set(SNAPSHOT_KEY_USAGE_START_MEDIA_TASK_ID, Math.max(0L, usageStartMediaTaskId));
        return snapshot.toString();
    }

    private String resolveBillingOwner(String snapshotJson) {
        if (StrUtil.isBlank(snapshotJson)) {
            return null;
        }
        try {
            return JSONUtil.parseObj(snapshotJson).getStr(SNAPSHOT_KEY_BILLING_OWNER);
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.19"), e);
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.extract_billing_service_impl.2"));
        }
    }

    private boolean isMediaTaskBillingOwner(RightHandExtractTask task) {
        if (task == null) {
            return false;
        }
        String snapshotRef = task.getBillingSnapshotJson();
        boolean snapshotReference = isSnapshotRefJson(snapshotRef);
        String snapshotStage = resolveSnapshotStage(snapshotRef);
        String snapshotJson = getBillingSnapshotJson(task, SNAPSHOT_STAGE_FROZEN);
        if (ROLLING_TEXT_TASK_TYPES.contains(task.getTaskType())
                && snapshotReference
                && (StrUtil.isBlank(snapshotStage) || StrUtil.isBlank(snapshotJson))) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.20",
                    task.getId(),
                    task.getBillingTraceId(),
                    snapshotStage));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.extract_billing_service_impl.2"));
        }
        String owner = resolveBillingOwner(snapshotJson);
        if (ROLLING_TEXT_TASK_TYPES.contains(task.getTaskType()) && snapshotReference && StrUtil.isBlank(owner)) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.21",
                    task.getId(),
                    task.getBillingTraceId(),
                    snapshotStage));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.extract_billing_service_impl.2"));
        }
        if (ROLLING_TEXT_TASK_TYPES.contains(task.getTaskType())
                && StrUtil.isNotBlank(owner)
                && !BILLING_OWNER_MEDIA_TASK.equals(owner)
                && !BILLING_OWNER_PARENT_TASK.equals(owner)) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.22",
                    task.getId(),
                    task.getBillingTraceId(),
                    owner));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.extract_billing_service_impl.2"));
        }
        return BILLING_OWNER_MEDIA_TASK.equals(owner);
    }

    private boolean closeMediaTaskOwnedParent(RightHandExtractTask task) {
        if (task == null || ExtractBillingStatus.SUCCESS.name().equals(task.getBillingStatus())) {
            return true;
        }
        MediaOwnedBillingAggregate aggregate = aggregateMediaOwnedBilling(task);
        if (!aggregate.ready()) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.23",
                    task.getId(),
                    task.getBillingTraceId()));
            return false;
        }
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, task.getId());
        update.eq(RightHandExtractTask::getBillingTraceId, task.getBillingTraceId());
        update.in(
                RightHandExtractTask::getBillingStatus,
                ExtractBillingStatus.FROZEN.name(),
                ExtractBillingStatus.SETTLING.name(),
                ExtractBillingStatus.REFUNDING.name());
        update.set(RightHandExtractTask::getBillingStatus, ExtractBillingStatus.SUCCESS.name());
        update.set(RightHandExtractTask::getFrozenAmount, BigDecimal.ZERO);
        update.set(RightHandExtractTask::getActualCost, aggregate.actualCost());
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        int rows = extractTaskService.getBaseMapper().update(null, update);
        if (rows > 0) {
            clearResumeContextAfterTerminal(task.getId(), task.getBillingTraceId());
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.24",
                    task.getId(),
                    task.getBillingTraceId()));
            return true;
        }
        RightHandExtractTask reloaded = extractTaskService.selectRightHandExtractTaskById(task.getId());
        return reloaded != null
                && Objects.equals(task.getBillingTraceId(), reloaded.getBillingTraceId())
                && ExtractBillingStatus.SUCCESS.name().equals(reloaded.getBillingStatus());
    }

    private MediaOwnedBillingAggregate aggregateMediaOwnedBilling(RightHandExtractTask parent) {
        if (parent == null || parent.getId() == null || StrUtil.isBlank(parent.getBillingTraceId())) {
            return new MediaOwnedBillingAggregate(false, BigDecimal.ZERO);
        }
        long usageStartMediaTaskId = resolveUsageStartMediaTaskId(parent.getId());
        LambdaQueryWrapper<RightHandMediaTask> query = Wrappers.<RightHandMediaTask>lambdaQuery()
                .select(
                        RightHandMediaTask::getId, RightHandMediaTask::getRequestJson,
                        RightHandMediaTask::getStatus, RightHandMediaTask::getBillingStatus,
                        RightHandMediaTask::getFrozenAmount, RightHandMediaTask::getActualCost)
                .eq(RightHandMediaTask::getBizTaskId, parent.getId())
                .eq(RightHandMediaTask::getBizTaskType, resolveMediaBizTaskType(parent.getTaskType()))
                .eq(RightHandMediaTask::getMediaType, "TEXT");
        if (usageStartMediaTaskId > 0L) {
            query.gt(RightHandMediaTask::getId, usageStartMediaTaskId);
        }
        List<RightHandMediaTask> children = rightHandMediaTaskMapper.selectList(query);
        BigDecimal total = BigDecimal.ZERO;
        for (RightHandMediaTask child : children) {
            if (StrUtil.isBlank(child.getRequestJson())) {
                log.error(Messages.get(
                        "log.application_core.rps.service.impl.extract_billing_service_impl.25",
                        parent.getId(),
                        child.getId(),
                        parent.getBillingTraceId()));
                return new MediaOwnedBillingAggregate(false, BigDecimal.ZERO);
            }
            try {
                String attemptId = JSONUtil.parseObj(child.getRequestJson()).getStr("billingAttemptId");
                if (Objects.equals(parent.getBillingTraceId(), attemptId)) {
                    boolean taskTerminal = MediaTaskStatus.SUCCEEDED.name().equals(child.getStatus())
                            || MediaTaskStatus.FAILED.name().equals(child.getStatus());
                    boolean billingTerminal = MediaBillingStatus.SUCCESS.name().equals(child.getBillingStatus())
                            || MediaBillingStatus.FAILED.name().equals(child.getBillingStatus());
                    if (!taskTerminal || !billingTerminal) {
                        return new MediaOwnedBillingAggregate(false, BigDecimal.ZERO);
                    }
                    BigDecimal childActual = child.getActualCost();
                    if (childActual == null && MediaBillingStatus.SUCCESS.name().equals(child.getBillingStatus())) {
                        childActual = child.getFrozenAmount();
                    }
                    if (childActual == null) {
                        childActual = BigDecimal.ZERO;
                    }
                    total = total.add(childActual);
                }
            } catch (Exception parseEx) {
                log.error(
                        Messages.get(
                                "log.application_core.rps.service.impl.extract_billing_service_impl.26",
                                parent.getId(),
                                child.getId(),
                                parent.getBillingTraceId()),
                        parseEx);
                return new MediaOwnedBillingAggregate(false, BigDecimal.ZERO);
            }
        }
        return new MediaOwnedBillingAggregate(true, BillingConstants.normalizeAccountAmount(total));
    }

    private record MediaOwnedBillingAggregate(boolean ready, BigDecimal actualCost) {}

    @Override
    public boolean requestResumeBillingRollback(Long taskId, Long userId, ResumeBillingContext context) {
        return requestResumeBillingRollback(taskId, userId, context, false, false);
    }

    private boolean requestResumeBillingRollback(
            Long taskId, Long userId, ResumeBillingContext context, boolean allowConfirmed, boolean allowClaimed) {
        if (!isValidResumeContext(context) || context.resumeTaskState() == null) {
            return false;
        }
        Boolean requested = transactionTemplate.execute(status -> {
            RightHandExtractTask lockedTask = selectTaskForUpdate(taskId);
            if (!matchesActiveResumeCycle(lockedTask, userId, context)) {
                return false;
            }
            ResumeBillingContext persisted = loadResumeRollbackContext(taskId);
            if (!isSameResumeCycle(persisted, context)) {
                return false;
            }
            ResumeTaskState priorTask = context.resumeTaskState();

            if (RESUME_ROLLBACK_STATE_REQUIRED.equals(persisted.rollbackState())) {
                return isIdempotentResumeRollbackRequest(
                        persisted.rollbackState(), lockedTask.getStatus(), priorTask.status());
            }

            if (!canTransitionResumeRollbackToRequired(
                    persisted.rollbackState(), lockedTask.getStatus(), allowConfirmed, allowClaimed)) {
                return false;
            }
            if (isMediaTaskBillingOwner(lockedTask)) {
                BigDecimal frozen = lockedTask.getFrozenAmount();
                if (frozen == null
                        || frozen.compareTo(BigDecimal.ZERO) != 0
                        || !ExtractBillingStatus.FROZEN.name().equals(lockedTask.getBillingStatus())
                        || hasMediaChildForBillingAttempt(lockedTask, context.resumeTraceId())) {
                    log.warn(Messages.get(
                            "log.application_core.rps.service.impl.extract_billing_service_impl.27",
                            taskId,
                            context.resumeTraceId()));
                    return false;
                }
            }
            LambdaUpdateWrapper<RightHandExtractTask> restoreTask = Wrappers.lambdaUpdate();
            restoreTask.eq(RightHandExtractTask::getId, taskId);
            restoreTask.eq(RightHandExtractTask::getUserId, userId);
            if (allowClaimed) {
                restoreTask.in(RightHandExtractTask::getStatus, "PENDING", "QUEUED", "PROCESSING");
            } else {
                restoreTask.in(RightHandExtractTask::getStatus, "PENDING", "QUEUED");
            }
            restoreTask.eq(RightHandExtractTask::getBillingTraceId, context.resumeTraceId());
            restoreTask.in(
                    RightHandExtractTask::getBillingStatus,
                    ExtractBillingStatus.FROZEN.name(),
                    ExtractBillingStatus.REFUNDING.name(),
                    ExtractBillingStatus.FAILED.name());
            restoreTask.set(RightHandExtractTask::getStatus, priorTask.status());
            restoreTask
                    .set(RightHandExtractTask::getErrorMessage, priorTask.errorMessage())
                    .set(
                            RightHandExtractTask::getErrorDetailJson,
                            TaskErrorSnapshot.fromMessage(priorTask.errorMessage()));
            restoreTask.set(RightHandExtractTask::getRemark, priorTask.remark());
            restoreTask.set(RightHandExtractTask::getInputSnapshot, priorTask.inputSnapshot());
            restoreTask.set(RightHandExtractTask::getTotalCount, priorTask.totalCount());
            restoreTask.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            restoreTask.set(RightHandExtractTask::getUpdateBy, String.valueOf(userId));
            int updated = extractTaskService.getBaseMapper().update(null, restoreTask);
            if (updated == 0) {
                return false;
            }
            saveResumeRollbackContext(lockedTask, withRollbackState(persisted, RESUME_ROLLBACK_STATE_REQUIRED));
            return true;
        });
        return Boolean.TRUE.equals(requested);
    }

    boolean canTransitionResumeRollbackToRequired(String rollbackState, String taskStatus, boolean allowConfirmed) {
        return canTransitionResumeRollbackToRequired(rollbackState, taskStatus, allowConfirmed, false);
    }

    private boolean canTransitionResumeRollbackToRequired(
            String rollbackState, String taskStatus, boolean allowConfirmed, boolean allowClaimed) {
        boolean sourceStateAllowed = RESUME_ROLLBACK_STATE_PREPARED.equals(rollbackState)
                || RESUME_ROLLBACK_STATE_FUNDS_FROZEN.equals(rollbackState)
                || RESUME_ROLLBACK_STATE_DISPATCH_INTENT.equals(rollbackState)
                || (allowConfirmed && RESUME_ROLLBACK_STATE_DISPATCH_CONFIRMED.equals(rollbackState));
        return sourceStateAllowed
                && ("PENDING".equals(taskStatus)
                        || "QUEUED".equals(taskStatus)
                        || (allowClaimed && "PROCESSING".equals(taskStatus)));
    }

    boolean isIdempotentResumeRollbackRequest(String rollbackState, String taskStatus, String priorStatus) {
        return RESUME_ROLLBACK_STATE_REQUIRED.equals(rollbackState) && Objects.equals(priorStatus, taskStatus);
    }

    @Override
    public ResumeBillingContext markResumeBillingDispatchIntent(Long taskId, ResumeBillingContext context) {
        ResumeBillingContext intentContext = new ResumeBillingContext(
                context.priorBillingStatus(),
                context.priorTraceId(),
                context.priorFrozenAmount(),
                context.priorBillingSnapshotJson(),
                context.priorBillingSnapshotRefJson(),
                context.priorBillingSnapshotStage(),
                context.resumeTraceId(),
                context.resumeTaskState(),
                context.dispatchMode(),
                System.currentTimeMillis(),
                RESUME_ROLLBACK_STATE_DISPATCH_INTENT);
        return transitionResumeRollbackContext(taskId, context, intentContext, RESUME_ROLLBACK_STATE_FUNDS_FROZEN);
    }

    @Override
    public void confirmResumeBillingSubmission(Long taskId, ResumeBillingContext context) {
        if (!isValidResumeContext(context)) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.extract_billing_service_impl.2"));
        }
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        ResumeBillingContext persisted = loadResumeRollbackContext(taskId);
        if (task != null && Objects.equals(context.resumeTraceId(), task.getBillingTraceId()) && persisted == null) {
            return;
        }
        if (task == null
                || !Objects.equals(context.resumeTraceId(), task.getBillingTraceId())
                || !isSameResumeCycle(persisted, context)) {
            log.error(Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.28", taskId));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.extract_billing_service_impl.2"));
        }
        if (RESUME_ROLLBACK_STATE_DISPATCH_CONFIRMED.equals(persisted.rollbackState())) {
            return;
        }
        if (!RESUME_ROLLBACK_STATE_DISPATCH_INTENT.equals(persisted.rollbackState())) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.29",
                    taskId,
                    persisted.rollbackState()));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.extract_billing_service_impl.2"));
        }
        transitionResumeRollbackState(
                taskId, persisted, RESUME_ROLLBACK_STATE_DISPATCH_INTENT, RESUME_ROLLBACK_STATE_DISPATCH_CONFIRMED);
    }

    @Override
    public void confirmResumeBillingSubmission(Long taskId, String dispatchToken) {
        if (Objects.isNull(taskId) || StrUtil.isBlank(dispatchToken)) {
            return;
        }
        ResumeBillingContext context = loadResumeRollbackContext(taskId);
        if (context == null) {
            return;
        }
        if (!Objects.equals(dispatchToken, context.resumeTraceId())) {
            log.info(Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.30", taskId));
            return;
        }
        confirmResumeBillingSubmission(taskId, context);
    }

    @Override
    public boolean rollbackResumeBilling(Long taskId, Long userId, ResumeBillingContext context) {
        if (!isValidResumeContext(context) || context.resumeTaskState() == null) {
            return false;
        }
        RightHandExtractTask currentTask = extractTaskService.selectRightHandExtractTaskById(taskId);
        ResumeBillingContext currentContext = loadResumeRollbackContext(taskId);
        if (!matchesActiveResumeCycle(currentTask, userId, context)
                || !Objects.equals(context.resumeTaskState().status(), currentTask.getStatus())
                || !isSameResumeCycle(currentContext, context)
                || !RESUME_ROLLBACK_STATE_REQUIRED.equals(currentContext.rollbackState())) {
            return false;
        }

        BigDecimal resumeFrozen =
                currentTask.getFrozenAmount() == null ? BigDecimal.ZERO : currentTask.getFrozenAmount();
        boolean mediaTaskOwner = isMediaTaskBillingOwner(currentTask);
        if (mediaTaskOwner) {
            return rollbackMediaTaskOwnedResume(taskId, userId, context);
        }
        boolean freezeRecorded =
                resumeFrozen.compareTo(BigDecimal.ZERO) <= 0 || hasFreezeRecordFailClosed(context.resumeTraceId());
        if (freezeRecorded) {
            try {
                if (!refundBilling(taskId, userId, context.resumeTraceId())) {
                    return false;
                }
            } catch (RuntimeException refundEx) {
                log.error(
                        Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.31", taskId),
                        refundEx);
                return false;
            }
        }

        Boolean restored = transactionTemplate.execute(status -> {
            RightHandExtractTask lockedTask = selectTaskForUpdate(taskId);
            ResumeBillingContext persisted = loadResumeRollbackContext(taskId);
            if (!matchesActiveResumeCycle(lockedTask, userId, context)
                    || !Objects.equals(context.resumeTaskState().status(), lockedTask.getStatus())
                    || !isSameResumeCycle(persisted, context)
                    || !RESUME_ROLLBACK_STATE_REQUIRED.equals(persisted.rollbackState())) {
                return false;
            }
            if (freezeRecorded && !ExtractBillingStatus.FAILED.name().equals(lockedTask.getBillingStatus())) {
                return false;
            }
            if (!freezeRecorded
                    && !(ExtractBillingStatus.FROZEN.name().equals(lockedTask.getBillingStatus())
                            || ExtractBillingStatus.REFUNDING.name().equals(lockedTask.getBillingStatus())
                            || ExtractBillingStatus.FAILED.name().equals(lockedTask.getBillingStatus()))) {
                return false;
            }

            LambdaUpdateWrapper<RightHandExtractTask> restoreBilling = Wrappers.lambdaUpdate();
            restoreBilling.eq(RightHandExtractTask::getId, taskId);
            restoreBilling.eq(
                    RightHandExtractTask::getStatus, context.resumeTaskState().status());
            restoreBilling.eq(RightHandExtractTask::getBillingTraceId, context.resumeTraceId());
            if (freezeRecorded) {
                restoreBilling.eq(RightHandExtractTask::getBillingStatus, ExtractBillingStatus.FAILED.name());
            } else {
                restoreBilling.in(
                        RightHandExtractTask::getBillingStatus,
                        ExtractBillingStatus.FROZEN.name(),
                        ExtractBillingStatus.REFUNDING.name(),
                        ExtractBillingStatus.FAILED.name());
            }
            restoreBilling.set(RightHandExtractTask::getBillingStatus, context.priorBillingStatus());
            restoreBilling.set(RightHandExtractTask::getBillingTraceId, context.priorTraceId());
            restoreBilling.set(RightHandExtractTask::getFrozenAmount, context.priorFrozenAmount());
            restoreBilling.set(
                    RightHandExtractTask::getBillingSnapshotJson,
                    buildRestoredSnapshotRefJson(
                            context.priorBillingSnapshotStage(), context.priorBillingSnapshotJson()));
            restoreBilling.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            int updated = extractTaskService.getBaseMapper().update(null, restoreBilling);
            if (updated == 0) {
                return false;
            }
            restoreSnapshotAfterRollback(
                    taskId, context.priorBillingSnapshotStage(), context.priorBillingSnapshotJson());
            deleteAllResumeRollbackContexts(taskId);
            return true;
        });
        if (Boolean.TRUE.equals(restored)) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.32",
                    taskId,
                    context.priorBillingStatus()));
            return true;
        }
        log.warn(Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.33", taskId));
        return false;
    }

    private boolean rollbackMediaTaskOwnedResume(Long taskId, Long userId, ResumeBillingContext context) {
        Boolean restored = transactionTemplate.execute(status -> {
            RightHandExtractTask lockedTask = selectTaskForUpdate(taskId);
            ResumeBillingContext persisted = loadResumeRollbackContext(taskId);
            if (!matchesActiveResumeCycle(lockedTask, userId, context)
                    || !Objects.equals(context.resumeTaskState().status(), lockedTask.getStatus())
                    || !isSameResumeCycle(persisted, context)
                    || !RESUME_ROLLBACK_STATE_REQUIRED.equals(persisted.rollbackState())
                    || !isMediaTaskBillingOwner(lockedTask)
                    || lockedTask.getFrozenAmount() == null
                    || lockedTask.getFrozenAmount().compareTo(BigDecimal.ZERO) != 0
                    || !ExtractBillingStatus.FROZEN.name().equals(lockedTask.getBillingStatus())) {
                return false;
            }
            if (hasMediaChildForBillingAttempt(lockedTask, context.resumeTraceId())) {
                log.warn(Messages.get(
                        "log.application_core.rps.service.impl.extract_billing_service_impl.34",
                        taskId,
                        context.resumeTraceId()));
                return false;
            }

            LambdaUpdateWrapper<RightHandExtractTask> restoreBilling = Wrappers.lambdaUpdate();
            restoreBilling.eq(RightHandExtractTask::getId, taskId);
            restoreBilling.eq(
                    RightHandExtractTask::getStatus, context.resumeTaskState().status());
            restoreBilling.eq(RightHandExtractTask::getBillingTraceId, context.resumeTraceId());
            restoreBilling.eq(RightHandExtractTask::getBillingStatus, ExtractBillingStatus.FROZEN.name());
            restoreBilling.eq(RightHandExtractTask::getFrozenAmount, BigDecimal.ZERO);
            restoreBilling.set(RightHandExtractTask::getBillingStatus, context.priorBillingStatus());
            restoreBilling.set(RightHandExtractTask::getBillingTraceId, context.priorTraceId());
            restoreBilling.set(RightHandExtractTask::getFrozenAmount, context.priorFrozenAmount());
            restoreBilling.set(
                    RightHandExtractTask::getBillingSnapshotJson,
                    buildRestoredSnapshotRefJson(
                            context.priorBillingSnapshotStage(), context.priorBillingSnapshotJson()));
            restoreBilling.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            if (extractTaskService.getBaseMapper().update(null, restoreBilling) == 0) {
                return false;
            }
            restoreSnapshotAfterRollback(
                    taskId, context.priorBillingSnapshotStage(), context.priorBillingSnapshotJson());
            deleteAllResumeRollbackContexts(taskId);
            return true;
        });
        if (Boolean.TRUE.equals(restored)) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.35",
                    taskId,
                    context.resumeTraceId()));
            return true;
        }
        log.warn(Messages.get(
                "log.application_core.rps.service.impl.extract_billing_service_impl.36",
                taskId,
                context.resumeTraceId()));
        return false;
    }

    private boolean hasMediaChildForBillingAttempt(RightHandExtractTask parent, String billingAttemptId) {
        if (parent == null || parent.getId() == null || StrUtil.isBlank(billingAttemptId)) {
            return true;
        }
        List<RightHandMediaTask> children =
                rightHandMediaTaskMapper.selectList(Wrappers.<RightHandMediaTask>lambdaQuery()
                        .select(RightHandMediaTask::getId, RightHandMediaTask::getRequestJson)
                        .eq(RightHandMediaTask::getBizTaskId, parent.getId())
                        .eq(RightHandMediaTask::getBizTaskType, resolveMediaBizTaskType(parent.getTaskType()))
                        .eq(RightHandMediaTask::getMediaType, "TEXT"));
        for (RightHandMediaTask child : children) {
            if (StrUtil.isBlank(child.getRequestJson())) {
                log.warn(Messages.get(
                        "log.application_core.rps.service.impl.extract_billing_service_impl.37",
                        parent.getId(),
                        child.getId()));
                return true;
            }
            try {
                String attemptId = JSONUtil.parseObj(child.getRequestJson()).getStr("billingAttemptId");
                if (Objects.equals(billingAttemptId, attemptId)) {
                    return true;
                }
            } catch (Exception parseEx) {
                log.warn(Messages.get(
                        "log.application_core.rps.service.impl.extract_billing_service_impl.38",
                        parent.getId(),
                        child.getId()));
                return true;
            }
        }
        return false;
    }

    @Override
    public List<ResumeBillingRecovery> listStaleResumeBillingRecoveries(int batchSize) {
        int safeBatchSize = Math.max(1, Math.min(batchSize, 500));
        List<RightHandExtractTaskBillingSnapshot> snapshots =
                billingSnapshotService.list(Wrappers.<RightHandExtractTaskBillingSnapshot>lambdaQuery()
                        .select(
                                RightHandExtractTaskBillingSnapshot::getId,
                                RightHandExtractTaskBillingSnapshot::getTaskId,
                                RightHandExtractTaskBillingSnapshot::getUserId,
                                RightHandExtractTaskBillingSnapshot::getSnapshotStage,
                                RightHandExtractTaskBillingSnapshot::getSnapshotJson,
                                RightHandExtractTaskBillingSnapshot::getUpdateTime)
                        .in(RightHandExtractTaskBillingSnapshot::getSnapshotStage, STALE_RESUME_RECOVERY_STAGES)
                        .eq(RightHandExtractTaskBillingSnapshot::getDelFlag, "0")
                        .lt(
                                RightHandExtractTaskBillingSnapshot::getUpdateTime,
                                new Date(System.currentTimeMillis() - RESUME_RECOVERY_STALE_MILLIS))
                        .orderByAsc(
                                RightHandExtractTaskBillingSnapshot::getUpdateTime,
                                RightHandExtractTaskBillingSnapshot::getId)
                        .last("LIMIT " + safeBatchSize));
        List<ResumeBillingRecovery> recoveries = new java.util.ArrayList<>(snapshots.size());
        for (RightHandExtractTaskBillingSnapshot snapshot : snapshots) {
            ResumeBillingContext context = deserializeResumeBillingContext(
                    snapshot.getTaskId(), snapshot.getSnapshotJson(), snapshot.getSnapshotStage());
            if (context != null) {
                recoveries.add(new ResumeBillingRecovery(snapshot.getTaskId(), snapshot.getUserId(), context));
            }
        }
        return recoveries;
    }

    @Override
    public boolean recoverResumeBillingIfNeeded(Long taskId, Long userId) {
        ResumeBillingContext context = loadResumeRollbackContext(taskId);
        if (context == null) {
            return false;
        }
        if (RESUME_ROLLBACK_STATE_DISPATCH_INTENT.equals(context.rollbackState())
                || RESUME_ROLLBACK_STATE_DISPATCH_CONFIRMED.equals(context.rollbackState())) {
            return true;
        }
        ResumeBillingContext effective = context;
        if (!RESUME_ROLLBACK_STATE_REQUIRED.equals(effective.rollbackState())) {
            if (!requestResumeBillingRollback(taskId, userId, effective)) {
                return true;
            }
            effective = loadResumeRollbackContext(taskId);
        }
        rollbackResumeBilling(taskId, userId, effective);
        return true;
    }

    @Override
    public boolean hasActiveResumeBilling(Long taskId, String billingTraceId) {
        ResumeBillingContext context = loadResumeRollbackContext(taskId);
        return context != null && Objects.equals(billingTraceId, context.resumeTraceId());
    }

    @Override
    public boolean rollbackResumeAfterQueueFailure(Long taskId, Long userId) {
        ResumeBillingContext context = loadResumeRollbackContext(taskId);
        if (context == null
                || !(RESUME_ROLLBACK_STATE_DISPATCH_INTENT.equals(context.rollbackState())
                        || RESUME_ROLLBACK_STATE_DISPATCH_CONFIRMED.equals(context.rollbackState()))) {
            return false;
        }
        if (!requestResumeBillingRollback(taskId, userId, context, true, false)) {
            return false;
        }
        return rollbackResumeBilling(taskId, userId, loadResumeRollbackContext(taskId));
    }

    @Override
    public boolean rollbackDeadResumeExecution(Long taskId, Long userId, String dispatchToken) {
        ResumeBillingContext context = loadResumeRollbackContext(taskId);
        if (context == null
                || StrUtil.isBlank(dispatchToken)
                || !Objects.equals(dispatchToken, context.resumeTraceId())) {
            return false;
        }
        if (!requestResumeBillingRollback(taskId, userId, context, true, true)) {
            return false;
        }
        return rollbackResumeBilling(taskId, userId, loadResumeRollbackContext(taskId));
    }

    @Override
    public String resolveBillingSnapshotJson(Long taskId, String billingSnapshotJson) {
        String snapshotStage = resolveSnapshotStage(billingSnapshotJson);
        if (StrUtil.isBlank(snapshotStage)) {
            return billingSnapshotJson;
        }
        return billingSnapshotService.getSnapshotJson(taskId, snapshotStage);
    }

    @Override
    public void restoreBillingSnapshotJson(Long taskId, String billingSnapshotJson, String billingSnapshotRefJson) {
        String snapshotStage = resolveSnapshotStage(billingSnapshotRefJson);
        if (StrUtil.isBlank(snapshotStage) && StrUtil.isNotBlank(billingSnapshotJson)) {
            snapshotStage = SNAPSHOT_STAGE_FROZEN;
        }
        restoreSnapshotAfterRollback(taskId, snapshotStage, billingSnapshotJson);
    }

    private void restoreSnapshotAfterRollback(Long taskId, String snapshotStage, String snapshotJson) {
        if (StrUtil.isBlank(snapshotStage)) {
            billingSnapshotService.deleteSnapshot(taskId, SNAPSHOT_STAGE_FROZEN);
            billingSnapshotService.deleteSnapshot(taskId, SNAPSHOT_STAGE_SETTLED);
            return;
        }
        if (!SNAPSHOT_STAGE_FROZEN.equals(snapshotStage)) {
            billingSnapshotService.deleteSnapshot(taskId, SNAPSHOT_STAGE_FROZEN);
        }
        if (StrUtil.isBlank(snapshotJson)) {
            if (SNAPSHOT_STAGE_FROZEN.equals(snapshotStage)) {
                billingSnapshotService.deleteSnapshot(taskId, SNAPSHOT_STAGE_FROZEN);
            } else if (SNAPSHOT_STAGE_SETTLED.equals(snapshotStage)) {
                billingSnapshotService.deleteSnapshot(taskId, SNAPSHOT_STAGE_SETTLED);
            }
            return;
        }
        saveBillingSnapshot(taskId, snapshotStage, snapshotJson);
    }

    @Override
    public long findLatestExtractMediaTaskId(Long taskId) {
        return findLatestMediaTaskId(taskId, MEDIA_BIZ_TYPE_EXTRACT);
    }

    @Override
    public long findLatestBillingMediaTaskId(Long taskId) {
        if (taskId == null) {
            return 0L;
        }
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        return task == null ? 0L : findLatestMediaTaskId(taskId, resolveMediaBizTaskType(task.getTaskType()));
    }

    private long findLatestMediaTaskId(Long taskId, String mediaBizTaskType) {
        if (taskId == null || StrUtil.isBlank(mediaBizTaskType)) {
            return 0L;
        }
        List<RightHandMediaTask> mediaTasks =
                rightHandMediaTaskMapper.selectList(Wrappers.<RightHandMediaTask>lambdaQuery()
                        .select(RightHandMediaTask::getId)
                        .eq(RightHandMediaTask::getBizTaskId, taskId)
                        .eq(RightHandMediaTask::getBizTaskType, mediaBizTaskType)
                        .eq(RightHandMediaTask::getMediaType, "TEXT")
                        .orderByDesc(RightHandMediaTask::getId)
                        .last("LIMIT 1"));
        if (mediaTasks == null || mediaTasks.isEmpty() || mediaTasks.get(0).getId() == null) {
            return 0L;
        }
        return mediaTasks.get(0).getId();
    }

    private String resolveMediaBizTaskType(String taskType) {
        if (Objects.equals(TASK_TYPE_STORYBOARD_SCRIPT, taskType)) {
            return MEDIA_BIZ_TYPE_STORYBOARD_SCRIPT;
        }
        if (Objects.equals(TASK_TYPE_STORYBOARD_IMAGE_PROMPT, taskType)) {
            return MEDIA_BIZ_TYPE_IMAGE_PROMPT;
        }
        if (Objects.equals(TASK_TYPE_STORYBOARD_VIDEO_PROMPT, taskType)) {
            return MEDIA_BIZ_TYPE_VIDEO_PROMPT;
        }
        return MEDIA_BIZ_TYPE_EXTRACT;
    }

    @Override
    public Map<String, Object> aggregateTokenUsage(Long taskId) {
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        String mediaBizTaskType = task == null ? null : resolveMediaBizTaskType(task.getTaskType());
        long usageStartMediaTaskId = resolveUsageStartMediaTaskId(taskId);
        boolean includeCallIdentity = task != null && isMultiModelExtractSnapshot(task.getBillingSnapshotJson());
        LambdaQueryWrapper<RightHandMediaTask> query = Wrappers.<RightHandMediaTask>lambdaQuery()
                .select(
                        RightHandMediaTask::getId,
                        RightHandMediaTask::getModelName,
                        RightHandMediaTask::getStatus,
                        RightHandMediaTask::getBillingSnapshotJson,
                        RightHandMediaTask::getUpstreamAcceptTime,
                        RightHandMediaTask::getProtocol,
                        RightHandMediaTask::getErrorDetailJson)
                .eq(RightHandMediaTask::getBizTaskId, taskId)
                .eq(
                        RightHandMediaTask::getBizTaskType,
                        StrUtil.blankToDefault(mediaBizTaskType, MEDIA_BIZ_TYPE_EXTRACT))
                .eq(RightHandMediaTask::getMediaType, "TEXT")
                .orderByAsc(RightHandMediaTask::getId);
        if (includeCallIdentity) {
            query.select(
                    RightHandMediaTask::getId,
                    RightHandMediaTask::getModelName,
                    RightHandMediaTask::getStatus,
                    RightHandMediaTask::getBillingSnapshotJson,
                    RightHandMediaTask::getUpstreamAcceptTime,
                    RightHandMediaTask::getRequestJson,
                    RightHandMediaTask::getProtocol,
                    RightHandMediaTask::getErrorDetailJson);
        }
        if (usageStartMediaTaskId > 0L) {
            query.gt(RightHandMediaTask::getId, usageStartMediaTaskId);
        }
        List<RightHandMediaTask> mediaTasks = rightHandMediaTaskMapper.selectList(query);

        int totalInputTokens = 0;
        int totalOutputTokens = 0;
        int totalSuccessfulCalls = 0;
        int totalUsageCalls = 0;
        int totalSuccessfulUsageCalls = 0;
        int totalCompleteUsageCalls = 0;
        int totalObservedCompleteUsageCalls = 0;
        int totalSuccessfulCompleteUsageCalls = 0;
        int totalProviderStartedCalls = 0;
        int totalBillableCalls = 0;
        int totalUncachedInputTokens = 0;
        int totalCachedInputTokens = 0;
        int totalCacheWriteInputTokens = 0;
        int totalVisibleOutputTokens = 0;
        int totalReasoningTokens = 0;
        int totalInputBucketsCompleteCalls = 0;
        int totalOutputBucketsCompleteCalls = 0;
        boolean aggregationComplete = true;
        Map<String, int[]> usageByModel = new LinkedHashMap<>();
        List<Map<String, Object>> callUsages = new ArrayList<>();

        if (Objects.nonNull(mediaTasks)) {
            for (RightHandMediaTask mediaTask : mediaTasks) {
                String modelCode = StrUtil.trim(mediaTask.getModelName());
                boolean succeeded = Objects.equals(MEDIA_TASK_STATUS_SUCCEEDED, mediaTask.getStatus());
                boolean providerStarted = mediaTask.getUpstreamAcceptTime() != null;
                boolean terminal = succeeded || Objects.equals(MEDIA_TASK_STATUS_FAILED, mediaTask.getStatus());
                if (!terminal) {
                    aggregationComplete = false;
                }

                int inputTokens = 0;
                int outputTokens = 0;
                int uncachedInputTokens = 0;
                int cachedInputTokens = 0;
                int cacheWriteInputTokens = 0;
                int visibleOutputTokens = 0;
                int reasoningTokens = 0;
                boolean hasAnyProviderUsage = false;
                boolean completeParentUsage = false;
                boolean inputBucketsComplete = false;
                boolean outputBucketsComplete = false;
                if (StrUtil.isNotBlank(mediaTask.getBillingSnapshotJson())) {
                    try {
                        BillingSnapshot snapshot =
                                JSONUtil.toBean(mediaTask.getBillingSnapshotJson(), BillingSnapshot.class);
                        Integer actualInputTokens = snapshot.getActualInputTokens();
                        Integer actualOutputTokens = snapshot.getActualOutputTokens();
                        hasAnyProviderUsage = Boolean.TRUE.equals(snapshot.getHasAnyProviderUsage())
                                || actualInputTokens != null
                                || actualOutputTokens != null;
                        boolean inputComplete = snapshot.getInputUsageComplete() == null
                                ? actualInputTokens != null
                                : Boolean.TRUE.equals(snapshot.getInputUsageComplete());
                        boolean outputComplete = snapshot.getOutputUsageComplete() == null
                                ? actualOutputTokens != null
                                : Boolean.TRUE.equals(snapshot.getOutputUsageComplete());
                        completeParentUsage = inputComplete
                                && outputComplete
                                && !Boolean.FALSE.equals(snapshot.getProviderUsageCaptured());
                        inputTokens = actualInputTokens == null ? 0 : Math.max(0, actualInputTokens);
                        outputTokens = actualOutputTokens == null ? 0 : Math.max(0, actualOutputTokens);
                        uncachedInputTokens = nonNegative(snapshot.getActualUncachedInputTokens());
                        cachedInputTokens = nonNegative(snapshot.getActualCachedInputTokens());
                        cacheWriteInputTokens = nonNegative(snapshot.getActualCacheWriteInputTokens());
                        visibleOutputTokens = nonNegative(snapshot.getActualVisibleOutputTokens());
                        reasoningTokens = nonNegative(snapshot.getActualReasoningTokens());
                        inputBucketsComplete = completeParentUsage
                                && Boolean.TRUE.equals(snapshot.getInputTokenBucketsComplete())
                                && snapshot.getActualUncachedInputTokens() != null
                                && snapshot.getActualCachedInputTokens() != null
                                && snapshot.getActualCacheWriteInputTokens() != null
                                && saturatedSum(uncachedInputTokens, cachedInputTokens, cacheWriteInputTokens)
                                        == inputTokens;
                        outputBucketsComplete = completeParentUsage
                                && Boolean.TRUE.equals(snapshot.getOutputTokenBucketsComplete())
                                && snapshot.getActualVisibleOutputTokens() != null
                                && snapshot.getActualReasoningTokens() != null
                                && saturatedSum(visibleOutputTokens, reasoningTokens) == outputTokens;
                    } catch (Exception e) {
                        log.warn(
                                Messages.get(
                                        "log.application_core.rps.service.impl.extract_billing_service_impl.39",
                                        taskId,
                                        mediaTask.getId()),
                                e);
                    }
                }

                Map<String, Object> callUsage = new LinkedHashMap<>();
                callUsage.put(CALL_USAGE_KEY_MEDIA_TASK_ID, mediaTask.getId());
                callUsage.put(CALL_USAGE_KEY_MODEL_CODE, modelCode);
                callUsage.put(CALL_USAGE_KEY_SUCCESSFUL, succeeded);
                callUsage.put(CALL_USAGE_KEY_HAS_USAGE, completeParentUsage);
                callUsage.put(CALL_USAGE_KEY_HAS_ANY_PROVIDER_USAGE, hasAnyProviderUsage);
                callUsage.put(CALL_USAGE_KEY_COMPLETE_PARENT_USAGE, completeParentUsage);
                callUsage.put(CALL_USAGE_KEY_PROVIDER_STARTED, providerStarted);
                String callSlot = resolveStableCallSlot(mediaTask.getRequestJson());
                if (StrUtil.isNotBlank(callSlot)) {
                    callUsage.put(CALL_USAGE_KEY_CALL_SLOT, callSlot);
                }
                callUsage.put(USAGE_KEY_INPUT_TOKENS, inputTokens);
                callUsage.put(USAGE_KEY_OUTPUT_TOKENS, outputTokens);
                callUsage.put(USAGE_KEY_UNCACHED_INPUT_TOKENS, uncachedInputTokens);
                callUsage.put(USAGE_KEY_CACHED_INPUT_TOKENS, cachedInputTokens);
                callUsage.put(USAGE_KEY_CACHE_READ_INPUT_TOKENS, cachedInputTokens);
                callUsage.put(USAGE_KEY_CACHE_WRITE_INPUT_TOKENS, cacheWriteInputTokens);
                callUsage.put(USAGE_KEY_VISIBLE_OUTPUT_TOKENS, visibleOutputTokens);
                callUsage.put(USAGE_KEY_REASONING_TOKENS, reasoningTokens);
                callUsage.put(USAGE_KEY_PROVIDER_CAPTURED, completeParentUsage);
                callUsage.put(USAGE_KEY_INPUT_COMPLETE, completeParentUsage);
                callUsage.put(USAGE_KEY_OUTPUT_COMPLETE, completeParentUsage);
                callUsage.put(USAGE_KEY_INPUT_BUCKETS_COMPLETE, inputBucketsComplete);
                callUsage.put(USAGE_KEY_OUTPUT_BUCKETS_COMPLETE, outputBucketsComplete);
                boolean billableProviderCall = TextFailureBillingPolicy.shouldSettle(
                        succeeded,
                        providerStarted,
                        mediaTask.getProtocol(),
                        mediaTask.getErrorDetailJson(),
                        hasAnyProviderUsage ? callUsage : null);
                callUsage.put(CALL_USAGE_KEY_BILLABLE, billableProviderCall);
                callUsages.add(callUsage);

                if (succeeded) {
                    totalSuccessfulCalls++;
                }
                if (hasAnyProviderUsage) {
                    totalUsageCalls++;
                    if (succeeded) {
                        totalSuccessfulUsageCalls++;
                    }
                }
                if (completeParentUsage) {
                    totalObservedCompleteUsageCalls++;
                    if (billableProviderCall) {
                        totalCompleteUsageCalls++;
                        totalInputTokens = saturatedAdd(totalInputTokens, inputTokens);
                        totalOutputTokens = saturatedAdd(totalOutputTokens, outputTokens);
                        totalUncachedInputTokens = saturatedAdd(totalUncachedInputTokens, uncachedInputTokens);
                        totalCachedInputTokens = saturatedAdd(totalCachedInputTokens, cachedInputTokens);
                        totalCacheWriteInputTokens = saturatedAdd(totalCacheWriteInputTokens, cacheWriteInputTokens);
                        totalVisibleOutputTokens = saturatedAdd(totalVisibleOutputTokens, visibleOutputTokens);
                        totalReasoningTokens = saturatedAdd(totalReasoningTokens, reasoningTokens);
                        if (succeeded) {
                            totalSuccessfulCompleteUsageCalls++;
                        }
                        if (inputBucketsComplete) {
                            totalInputBucketsCompleteCalls++;
                        }
                        if (outputBucketsComplete) {
                            totalOutputBucketsCompleteCalls++;
                        }
                    }
                }
                if (providerStarted) {
                    totalProviderStartedCalls++;
                }
                if (billableProviderCall) {
                    totalBillableCalls++;
                }

                if (StrUtil.isBlank(modelCode)) {
                    aggregationComplete = false;
                    log.warn(Messages.get(
                            "log.application_core.rps.service.impl.extract_billing_service_impl.40",
                            taskId,
                            mediaTask.getId()));
                    continue;
                }
                int[] modelUsage = usageByModel.computeIfAbsent(modelCode, key -> new int[17]);
                if (succeeded) {
                    modelUsage[2]++;
                }
                if (hasAnyProviderUsage) {
                    modelUsage[3]++;
                    if (succeeded) {
                        modelUsage[4]++;
                    }
                }
                if (completeParentUsage) {
                    modelUsage[16]++;
                    if (billableProviderCall) {
                        modelUsage[0] = saturatedAdd(modelUsage[0], inputTokens);
                        modelUsage[1] = saturatedAdd(modelUsage[1], outputTokens);
                        modelUsage[5]++;
                        if (succeeded) {
                            modelUsage[6]++;
                        }
                        modelUsage[7] = saturatedAdd(modelUsage[7], uncachedInputTokens);
                        modelUsage[8] = saturatedAdd(modelUsage[8], cachedInputTokens);
                        modelUsage[9] = saturatedAdd(modelUsage[9], cacheWriteInputTokens);
                        modelUsage[10] = saturatedAdd(modelUsage[10], visibleOutputTokens);
                        modelUsage[11] = saturatedAdd(modelUsage[11], reasoningTokens);
                        if (inputBucketsComplete) {
                            modelUsage[12]++;
                        }
                        if (outputBucketsComplete) {
                            modelUsage[13]++;
                        }
                    }
                }
                if (providerStarted) {
                    modelUsage[14]++;
                }
                if (billableProviderCall) {
                    modelUsage[15]++;
                }
            }
        }

        Map<String, Object> modelUsages = new LinkedHashMap<>();
        usageByModel.forEach((modelCode, values) -> {
            Map<String, Object> modelUsage = new LinkedHashMap<>();
            int modelBillableCalls = values[15];
            modelUsage.put(USAGE_KEY_INPUT_TOKENS, values[0]);
            modelUsage.put(USAGE_KEY_OUTPUT_TOKENS, values[1]);
            modelUsage.put(USAGE_KEY_SUCCESSFUL_CALL_COUNT, values[2]);
            modelUsage.put(USAGE_KEY_USAGE_CALL_COUNT, values[3]);
            modelUsage.put(USAGE_KEY_SUCCESSFUL_USAGE_CALL_COUNT, values[4]);
            modelUsage.put(USAGE_KEY_COMPLETE_USAGE_CALL_COUNT, values[5]);
            modelUsage.put(USAGE_KEY_OBSERVED_COMPLETE_USAGE_CALL_COUNT, values[16]);
            modelUsage.put(USAGE_KEY_SUCCESSFUL_COMPLETE_USAGE_CALL_COUNT, values[6]);
            modelUsage.put(USAGE_KEY_BILLABLE_CALL_COUNT, modelBillableCalls);
            modelUsage.put(USAGE_KEY_PROVIDER_STARTED_CALL_COUNT, values[14]);
            modelUsage.put(USAGE_KEY_UNCACHED_INPUT_TOKENS, values[7]);
            modelUsage.put(USAGE_KEY_CACHED_INPUT_TOKENS, values[8]);
            modelUsage.put(USAGE_KEY_CACHE_READ_INPUT_TOKENS, values[8]);
            modelUsage.put(USAGE_KEY_CACHE_WRITE_INPUT_TOKENS, values[9]);
            modelUsage.put(USAGE_KEY_VISIBLE_OUTPUT_TOKENS, values[10]);
            modelUsage.put(USAGE_KEY_REASONING_TOKENS, values[11]);
            modelUsage.put(USAGE_KEY_PROVIDER_CAPTURED, values[5] > 0);
            modelUsage.put(USAGE_KEY_INPUT_COMPLETE, values[5] > 0);
            modelUsage.put(USAGE_KEY_OUTPUT_COMPLETE, values[5] > 0);
            modelUsage.put(
                    USAGE_KEY_INPUT_BUCKETS_COMPLETE,
                    values[5] > 0
                            && values[12] == values[5]
                            && saturatedSum(values[7], values[8], values[9]) == values[0]);
            modelUsage.put(
                    USAGE_KEY_OUTPUT_BUCKETS_COMPLETE,
                    values[5] > 0 && values[13] == values[5] && saturatedSum(values[10], values[11]) == values[1]);
            modelUsages.put(modelCode, modelUsage);
        });

        boolean allBillableParentUsageComplete =
                totalBillableCalls > 0 && totalCompleteUsageCalls == totalBillableCalls;
        Map<String, Object> usageData = new LinkedHashMap<>();
        usageData.put(USAGE_KEY_AGGREGATION_COMPLETE, aggregationComplete);
        usageData.put(USAGE_KEY_INPUT_TOKENS, totalInputTokens);
        usageData.put(USAGE_KEY_OUTPUT_TOKENS, totalOutputTokens);
        usageData.put(USAGE_KEY_SUCCESSFUL_CALL_COUNT, totalSuccessfulCalls);
        usageData.put(USAGE_KEY_USAGE_CALL_COUNT, totalUsageCalls);
        usageData.put(USAGE_KEY_SUCCESSFUL_USAGE_CALL_COUNT, totalSuccessfulUsageCalls);
        usageData.put(USAGE_KEY_COMPLETE_USAGE_CALL_COUNT, totalCompleteUsageCalls);
        usageData.put(USAGE_KEY_OBSERVED_COMPLETE_USAGE_CALL_COUNT, totalObservedCompleteUsageCalls);
        usageData.put(USAGE_KEY_SUCCESSFUL_COMPLETE_USAGE_CALL_COUNT, totalSuccessfulCompleteUsageCalls);
        usageData.put(USAGE_KEY_BILLABLE_CALL_COUNT, totalBillableCalls);
        usageData.put(USAGE_KEY_PROVIDER_STARTED_CALL_COUNT, totalProviderStartedCalls);
        usageData.put(USAGE_KEY_UNCACHED_INPUT_TOKENS, totalUncachedInputTokens);
        usageData.put(USAGE_KEY_CACHED_INPUT_TOKENS, totalCachedInputTokens);
        usageData.put(USAGE_KEY_CACHE_READ_INPUT_TOKENS, totalCachedInputTokens);
        usageData.put(USAGE_KEY_CACHE_WRITE_INPUT_TOKENS, totalCacheWriteInputTokens);
        usageData.put(USAGE_KEY_VISIBLE_OUTPUT_TOKENS, totalVisibleOutputTokens);
        usageData.put(USAGE_KEY_REASONING_TOKENS, totalReasoningTokens);
        usageData.put(USAGE_KEY_PROVIDER_CAPTURED, allBillableParentUsageComplete);
        usageData.put(USAGE_KEY_INPUT_COMPLETE, allBillableParentUsageComplete);
        usageData.put(USAGE_KEY_OUTPUT_COMPLETE, allBillableParentUsageComplete);
        usageData.put(
                USAGE_KEY_INPUT_BUCKETS_COMPLETE,
                allBillableParentUsageComplete
                        && totalInputBucketsCompleteCalls == totalCompleteUsageCalls
                        && saturatedSum(totalUncachedInputTokens, totalCachedInputTokens, totalCacheWriteInputTokens)
                                == totalInputTokens);
        usageData.put(
                USAGE_KEY_OUTPUT_BUCKETS_COMPLETE,
                allBillableParentUsageComplete
                        && totalOutputBucketsCompleteCalls == totalCompleteUsageCalls
                        && saturatedSum(totalVisibleOutputTokens, totalReasoningTokens) == totalOutputTokens);
        usageData.put(USAGE_KEY_MODEL_USAGES, modelUsages);
        usageData.put(USAGE_KEY_CALL_USAGES, callUsages);
        log.info(Messages.get(
                "log.application_core.rps.service.impl.extract_billing_service_impl.41",
                taskId,
                usageStartMediaTaskId,
                Objects.isNull(mediaTasks) ? 0 : mediaTasks.size(),
                aggregationComplete,
                modelUsages));
        return usageData;
    }

    private long resolveUsageStartMediaTaskId(Long taskId) {
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (task == null) {
            return 0L;
        }
        String snapshotJson = getBillingSnapshotJson(task, SNAPSHOT_STAGE_FROZEN);
        if (StrUtil.isBlank(snapshotJson)) {
            return 0L;
        }
        try {
            JSONObject root = JSONUtil.parseObj(snapshotJson);
            long rootWatermark = Math.max(0L, resolveLong(root.get(SNAPSHOT_KEY_USAGE_START_MEDIA_TASK_ID), 0L));
            if (rootWatermark > 0L || root.containsKey(SNAPSHOT_KEY_USAGE_START_MEDIA_TASK_ID)) {
                return rootWatermark;
            }
            if (Objects.equals(BILLING_BATCH_TYPE_MULTI_MODEL_EXTRACT, root.getStr("batchType"))) {
                return Math.max(0L, resolveLong(root.get(SNAPSHOT_KEY_USAGE_START_MEDIA_TASK_ID), 0L));
            }
            BillingSnapshot snapshot = JSONUtil.toBean(snapshotJson, BillingSnapshot.class);
            if (snapshot != null && snapshot.getRequestParams() != null) {
                return Math.max(
                        0L, resolveLong(snapshot.getRequestParams().get(SNAPSHOT_KEY_USAGE_START_MEDIA_TASK_ID), 0L));
            }
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.42", taskId), e);
        }
        return 0L;
    }

    private Map<String, Object> reserveOrLoadSettlePlan(
            Long taskId, Long userId, Map<String, Object> usageData, String expectedTraceId) {
        if (StrUtil.isBlank(expectedTraceId)) {
            return null;
        }
        return transactionTemplate.execute(status -> {
            RightHandExtractTask lockedTask = selectTaskForUpdate(taskId);
            if (lockedTask == null || !Objects.equals(userId, lockedTask.getUserId())) {
                return null;
            }
            if (!Objects.equals(expectedTraceId, lockedTask.getBillingTraceId())) {
                return null;
            }
            if (!isExpectedSettlementStatus(lockedTask.getStatus())) {
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.extract_billing_service_impl.43",
                        taskId,
                        lockedTask.getStatus()));
                return null;
            }
            String billingStatus = lockedTask.getBillingStatus();
            boolean canSettle = ExtractBillingStatus.FROZEN.name().equals(billingStatus)
                    || ExtractBillingStatus.PARTIAL_SUCCESS.name().equals(billingStatus)
                    || ExtractBillingStatus.SETTLING.name().equals(billingStatus);
            if (!canSettle || StrUtil.isBlank(lockedTask.getBillingTraceId())) {
                return null;
            }

            Map<String, Object> effectiveUsage = null;
            String existingJson = billingSnapshotService.getSnapshotJson(taskId, SNAPSHOT_STAGE_SETTLE_PLAN);
            if (StrUtil.isNotBlank(existingJson)) {
                try {
                    JSONObject existing = JSONUtil.parseObj(existingJson);
                    if (Objects.equals(lockedTask.getBillingTraceId(), existing.getStr(SETTLE_PLAN_KEY_TRACE_ID))) {
                        JSONObject storedUsage = existing.getJSONObject(SETTLE_PLAN_KEY_USAGE_DATA);
                        if (storedUsage == null) {
                            log.error(Messages.get(
                                    "log.application_core.rps.service.impl.extract_billing_service_impl.44", taskId));
                            return null;
                        }
                        effectiveUsage = new LinkedHashMap<>(storedUsage);
                    } else if (ExtractBillingStatus.SETTLING.name().equals(billingStatus)) {
                        log.error(Messages.get(
                                "log.application_core.rps.service.impl.extract_billing_service_impl.45", taskId));
                        return null;
                    }
                } catch (Exception planEx) {
                    log.error(
                            Messages.get(
                                    "log.application_core.rps.service.impl.extract_billing_service_impl.46", taskId),
                            planEx);
                    return null;
                }
            }

            if (effectiveUsage == null) {
                if (usageData == null) {
                    return null;
                }
                effectiveUsage = new LinkedHashMap<>(usageData);
                Map<String, Object> settlePlan = new LinkedHashMap<>();
                settlePlan.put(SETTLE_PLAN_KEY_TRACE_ID, lockedTask.getBillingTraceId());
                settlePlan.put(SETTLE_PLAN_KEY_USAGE_DATA, effectiveUsage);
                billingSnapshotService.saveOrUpdateSnapshot(
                        lockedTask, SNAPSHOT_STAGE_SETTLE_PLAN, JSONUtil.toJsonStr(settlePlan));
            }

            if (!ExtractBillingStatus.SETTLING.name().equals(billingStatus)) {
                LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
                update.eq(RightHandExtractTask::getId, taskId);
                update.eq(RightHandExtractTask::getUserId, userId);
                update.eq(RightHandExtractTask::getBillingTraceId, lockedTask.getBillingTraceId());
                update.eq(RightHandExtractTask::getBillingStatus, billingStatus);
                update.set(RightHandExtractTask::getBillingStatus, ExtractBillingStatus.SETTLING.name());
                update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
                if (extractTaskService.getBaseMapper().update(null, update) == 0) {
                    status.setRollbackOnly();
                    return null;
                }
            }
            return effectiveUsage;
        });
    }

    private Map<String, Object> loadSettlePlanUsage(RightHandExtractTask task) {
        if (task == null || StrUtil.isBlank(task.getBillingTraceId())) {
            return null;
        }
        String planJson = billingSnapshotService.getSnapshotJson(task.getId(), SNAPSHOT_STAGE_SETTLE_PLAN);
        if (StrUtil.isBlank(planJson)) {
            return null;
        }
        try {
            JSONObject plan = JSONUtil.parseObj(planJson);
            if (!Objects.equals(task.getBillingTraceId(), plan.getStr(SETTLE_PLAN_KEY_TRACE_ID))) {
                return null;
            }
            JSONObject usage = plan.getJSONObject(SETTLE_PLAN_KEY_USAGE_DATA);
            return usage == null ? null : new LinkedHashMap<>(usage);
        } catch (Exception e) {
            log.error(
                    Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.47", task.getId()),
                    e);
            return null;
        }
    }

    @Override
    public boolean settleBilling(Long taskId, Long userId, Map<String, Object> usageData, String expectedTraceId) {
        if (StrUtil.isBlank(expectedTraceId)) {
            log.error(Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.48", taskId));
            return false;
        }
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (task == null) {
            return true;
        }
        if (!Objects.equals(expectedTraceId, task.getBillingTraceId())) {
            log.info(Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.49", taskId));
            return false;
        }
        if (!isExpectedSettlementStatus(task.getStatus())) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.43", taskId, task.getStatus()));
            return false;
        }
        if (isMediaTaskBillingOwner(task)) {
            return closeMediaTaskOwnedParent(task);
        }

        String billingStatus = task.getBillingStatus();

        if (ExtractBillingStatus.SUCCESS.name().equals(billingStatus)) {
            clearResumeContextAfterTerminal(taskId, task.getBillingTraceId());
            return true;
        }
        if (!ExtractBillingStatus.FROZEN.name().equals(billingStatus)
                && !ExtractBillingStatus.PARTIAL_SUCCESS.name().equals(billingStatus)
                && !ExtractBillingStatus.SETTLING.name().equals(billingStatus)) {
            return true;
        }

        String frozenSnapshotJson = getBillingSnapshotJson(task, SNAPSHOT_STAGE_FROZEN);
        if (isMultiModelExtractSnapshot(frozenSnapshotJson)
                && usageData != null
                && usageData.containsKey(USAGE_KEY_AGGREGATION_COMPLETE)
                && !isCompleteMultiModelUsage(usageData)) {
            log.warn(Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.50", taskId));
            return false;
        }

        Map<String, Object> effectiveUsageData = reserveOrLoadSettlePlan(taskId, userId, usageData, expectedTraceId);
        if (effectiveUsageData == null) {
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.51", taskId, billingStatus));
            return false;
        }
        usageData = effectiveUsageData;
        if (isMultiModelExtractSnapshot(frozenSnapshotJson) && !isCompleteMultiModelUsage(usageData)) {
            log.warn(Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.52", taskId));
            return false;
        }
        task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (task == null
                || !ExtractBillingStatus.SETTLING.name().equals(task.getBillingStatus())
                || !Objects.equals(expectedTraceId, task.getBillingTraceId())
                || !isExpectedSettlementStatus(task.getStatus())) {
            return false;
        }

        BigDecimal frozenAmount = task.getFrozenAmount();
        if (frozenAmount == null || frozenAmount.compareTo(BigDecimal.ZERO) <= 0) {
            int rows = casUpdateBillingStatusForTrace(
                    taskId, expectedTraceId, ExtractBillingStatus.SETTLING.name(), ExtractBillingStatus.SUCCESS.name());
            if (rows > 0) {
                clearResumeContextAfterTerminal(taskId, task.getBillingTraceId());
            }
            return true;
        }

        BigDecimal actualAmount = frozenAmount;
        String snapshotJson = frozenSnapshotJson;
        String settledSnapshotJson = null;
        MeterType meterType = null;
        boolean allowTokenExtraCharge = false;

        MultiModelSettleResult multiModelResult = calculateMultiModelSettle(snapshotJson, frozenAmount, usageData);
        String settleSnapshotJson = null;
        if (multiModelResult != null) {
            actualAmount = multiModelResult.actualAmount();
            meterType = multiModelResult.tokenOverageAllowed() ? MeterType.TOKEN : null;
            allowTokenExtraCharge = multiModelResult.tokenOverageAllowed();
            settledSnapshotJson = multiModelResult.settledSnapshotJson();
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.53",
                    taskId,
                    frozenAmount,
                    actualAmount,
                    usageData == null ? null : usageData.get(USAGE_KEY_MODEL_USAGES)));
        } else {
            settleSnapshotJson = buildAggregateBatchSnapshotJson(snapshotJson, frozenAmount);
            if (settleSnapshotJson != null) {
                boolean incompleteAggregatedProviderUsage = usageData != null
                        && resolveInt(usageData.get(USAGE_KEY_BILLABLE_CALL_COUNT), 0) > 0
                        && usageData.containsKey(USAGE_KEY_PROVIDER_CAPTURED)
                        && !resolveBoolean(usageData.get(USAGE_KEY_PROVIDER_CAPTURED));
                if (incompleteAggregatedProviderUsage) {
                    log.warn(Messages.get(
                            "log.application_core.rps.service.impl.extract_billing_service_impl.54",
                            taskId,
                            usageData.get(USAGE_KEY_BILLABLE_CALL_COUNT),
                            usageData.get(USAGE_KEY_COMPLETE_USAGE_CALL_COUNT)));
                } else
                    try {
                        BillingCalcResult settleResult = billingAmountCalculator.calculateSettleAmount(
                                frozenAmount, settleSnapshotJson, usageData);
                        if (settleResult.getAmount() != null) {
                            actualAmount = settleResult.getAmount();
                        }
                        if (settleResult.getSnapshot() != null) {
                            settledSnapshotJson = JSONUtil.toJsonStr(settleResult.getSnapshot());
                            String mt = settleResult.getSnapshot().getMeterType();
                            if (mt != null) {
                                try {
                                    meterType = MeterType.valueOf(mt);
                                } catch (IllegalArgumentException ignored) {
                                }
                            }
                            allowTokenExtraCharge = meterType == MeterType.TOKEN
                                    && tokenUsageAllowsExtraCharge(settleResult.getSnapshot());
                        }
                        logTextExtractSettleSummary(
                                taskId, userId, frozenAmount, actualAmount, usageData, settleResult.getSnapshot());
                    } catch (Exception e) {
                        log.error(
                                Messages.get(
                                        "log.application_core.rps.service.impl.extract_billing_service_impl.55",
                                        taskId),
                                e);
                    }
            }
        }

        actualAmount =
                Objects.isNull(actualAmount) ? frozenAmount : BillingConstants.normalizeAccountAmount(actualAmount);

        BigDecimal settleAmount = actualAmount.compareTo(frozenAmount) > 0 ? frozenAmount : actualAmount;
        accountUpdateService.settle(userId, settleAmount, task.getBillingTraceId(), "settle", "资产提取任务结算");

        if (actualAmount.compareTo(frozenAmount) < 0) {
            BigDecimal consumedAmount =
                    accountUpdateService.resolveConsumedAmount(task.getBillingTraceId(), actualAmount);
            if (consumedAmount.compareTo(actualAmount) != 0) {
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.extract_billing_service_impl.56",
                        taskId,
                        actualAmount,
                        consumedAmount));
            }
            actualAmount = consumedAmount.min(frozenAmount);
            settleAmount = actualAmount;
        }

        BigDecimal extraRequired = BigDecimal.ZERO;
        BigDecimal extraCharged = BigDecimal.ZERO;
        boolean partialExtra = false;
        boolean canChargeExtra = meterType == MeterType.TOKEN && allowTokenExtraCharge;
        if (actualAmount.compareTo(frozenAmount) > 0 && !canChargeExtra) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.57",
                    taskId,
                    meterType,
                    allowTokenExtraCharge,
                    actualAmount,
                    frozenAmount));
            actualAmount = frozenAmount;
        }
        if (canChargeExtra && actualAmount.compareTo(frozenAmount) > 0) {
            extraRequired = actualAmount.subtract(frozenAmount);
            extraCharged = accountUpdateService.settleExtraCharge(
                    userId, extraRequired, task.getBillingTraceId(), "settle_extra", "提取TOKEN超预扣补扣");
            partialExtra = extraCharged.compareTo(extraRequired) < 0;
            BigDecimal finalSettled = frozenAmount.add(extraCharged);
            actualAmount = finalSettled;
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.58",
                    taskId,
                    userId,
                    frozenAmount,
                    settleAmount.add(extraRequired),
                    extraRequired,
                    extraCharged,
                    partialExtra,
                    finalSettled));
            if (partialExtra) {
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.extract_billing_service_impl.59",
                        taskId,
                        userId,
                        extraRequired,
                        extraCharged));
            }
        }

        BigDecimal refundAmount = frozenAmount.subtract(actualAmount);
        String amountAuditSource = StrUtil.isNotBlank(settledSnapshotJson) ? settledSnapshotJson : settleSnapshotJson;
        settledSnapshotJson = appendAmountAudit(amountAuditSource, actualAmount, refundAmount.max(BigDecimal.ZERO));
        if (refundAmount.compareTo(BigDecimal.ZERO) > 0) {
            try {
                accountUpdateService.settleRefundFromFrozen(
                        userId, refundAmount, task.getBillingTraceId(), "settle_refund", "资产提取差额退回");
                logTextExtractRefundSummary(taskId, userId, frozenAmount, actualAmount, refundAmount);
            } catch (RuntimeException refundEx) {
                log.error(
                        Messages.get(
                                "log.application_core.rps.service.impl.extract_billing_service_impl.60",
                                taskId,
                                userId,
                                frozenAmount,
                                actualAmount,
                                refundAmount,
                                task.getBillingTraceId()),
                        refundEx);
                return false;
            }
        }

        if (extraRequired.compareTo(BigDecimal.ZERO) > 0) {
            try {
                String auditSnapshotJson = settledSnapshotJson != null ? settledSnapshotJson : settleSnapshotJson;
                settledSnapshotJson = appendExtraChargeAudit(
                        auditSnapshotJson, extraRequired, extraCharged, partialExtra, actualAmount);
            } catch (Exception ex) {
                log.warn(
                        Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.61", taskId),
                        ex);
            }
        }

        String targetBillingStatus =
                partialExtra ? ExtractBillingStatus.PARTIAL_SUCCESS.name() : ExtractBillingStatus.SUCCESS.name();

        if (settledSnapshotJson != null) {
            saveBillingSnapshot(taskId, SNAPSHOT_STAGE_SETTLED, settledSnapshotJson);
        }

        LambdaUpdateWrapper<RightHandExtractTask> finalUpdate = Wrappers.lambdaUpdate();
        finalUpdate.eq(RightHandExtractTask::getId, taskId);
        finalUpdate.eq(RightHandExtractTask::getBillingTraceId, expectedTraceId);
        finalUpdate.eq(RightHandExtractTask::getBillingStatus, ExtractBillingStatus.SETTLING.name());
        finalUpdate.set(RightHandExtractTask::getBillingStatus, targetBillingStatus);
        finalUpdate.set(RightHandExtractTask::getActualCost, actualAmount);
        if (settledSnapshotJson != null) {
            finalUpdate.set(RightHandExtractTask::getBillingSnapshotJson, buildSnapshotRefJson(SNAPSHOT_STAGE_SETTLED));
        }
        int finalRows = extractTaskService.getBaseMapper().update(null, finalUpdate);

        if (finalRows > 0) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.62",
                    taskId,
                    frozenAmount,
                    actualAmount,
                    refundAmount,
                    targetBillingStatus));
            clearResumeContextAfterTerminal(taskId, task.getBillingTraceId());
            if (partialExtra) {
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.extract_billing_service_impl.63", taskId, userId));
            }
        } else {
            log.info(Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.64", taskId));
        }

        return true;
    }

    private int casUpdateBillingStatusForTrace(
            Long taskId, String billingTraceId, String expectedStatus, String targetStatus) {
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        appendNullableEquals(update, RightHandExtractTask::getBillingTraceId, billingTraceId);
        update.eq(RightHandExtractTask::getBillingStatus, expectedStatus);
        update.set(RightHandExtractTask::getBillingStatus, targetStatus);
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        return extractTaskService.getBaseMapper().update(null, update);
    }

    MultiModelSettleResult calculateMultiModelSettle(
            String snapshotJson, BigDecimal frozenAmount, Map<String, Object> usageData) {
        if (StrUtil.isBlank(snapshotJson)) {
            return null;
        }
        try {
            JSONObject root = JSONUtil.parseObj(snapshotJson);
            if (!Objects.equals(BILLING_BATCH_TYPE_MULTI_MODEL_EXTRACT, root.getStr("batchType"))) {
                return null;
            }
            JSONArray items = root.getJSONArray("items");
            if (items == null || items.isEmpty()) {
                log.warn(Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.65"));
                return new MultiModelSettleResult(frozenAmount, false, snapshotJson);
            }

            Object rawModelUsages = usageData == null ? null : usageData.get(USAGE_KEY_MODEL_USAGES);
            boolean modelUsagesValid = isModelUsagesValid(rawModelUsages);
            JSONObject modelUsages = modelUsagesValid ? JSONUtil.parseObj(rawModelUsages) : new JSONObject();
            boolean aggregationComplete = usageData != null
                    && usageData.containsKey(USAGE_KEY_AGGREGATION_COMPLETE)
                    && resolveBoolean(usageData.get(USAGE_KEY_AGGREGATION_COMPLETE))
                    && modelUsagesValid;
            JSONArray callUsages = resolveCallUsages(usageData == null ? null : usageData.get(USAGE_KEY_CALL_USAGES));
            boolean perCallUsageAvailable = Objects.nonNull(callUsages);

            List<String> itemModelCodes = new java.util.ArrayList<>();
            for (Object itemObj : items) {
                String itemModelCode = JSONUtil.parseObj(itemObj).getStr("modelCode");
                if (StrUtil.isNotBlank(itemModelCode)) {
                    itemModelCodes.add(itemModelCode);
                }
            }
            if (aggregationComplete) {
                for (String usageModelCode : modelUsages.keySet()) {
                    if (!itemModelCodes.contains(usageModelCode)) {
                        aggregationComplete = false;
                        log.error(Messages.get(
                                "log.application_core.rps.service.impl.extract_billing_service_impl.66",
                                usageModelCode,
                                itemModelCodes));
                        break;
                    }
                }
            }

            BigDecimal totalActual = BigDecimal.ZERO;
            boolean tokenOverageAllowed = false;
            JSONArray settledItems = new JSONArray();
            for (Object itemObj : items) {
                JSONObject item = JSONUtil.parseObj(itemObj);
                String modelCode = item.getStr("modelCode");
                BigDecimal itemPreHold = resolveDecimal(item.get("preHoldAmount"), BigDecimal.ZERO);
                BigDecimal itemActual = itemPreHold;
                int expectedCallCount = Math.max(1, resolveInt(item.get(SNAPSHOT_KEY_EXPECTED_CALL_COUNT), 1));
                BigDecimal unitPreHoldAmount = resolveDecimal(item.get(SNAPSHOT_KEY_UNIT_PRE_HOLD_AMOUNT), null);
                if (unitPreHoldAmount == null) {
                    unitPreHoldAmount = itemPreHold.divide(
                            BigDecimal.valueOf(expectedCallCount), 12, java.math.RoundingMode.HALF_UP);
                }
                Object snapshotObj = item.get("snapshot");
                JSONObject modelUsage = StrUtil.isBlank(modelCode) ? null : modelUsages.getJSONObject(modelCode);

                JSONArray callEstimates = item.getJSONArray(SNAPSHOT_KEY_CALL_ESTIMATES);
                if (aggregationComplete
                        && StrUtil.isNotBlank(modelCode)
                        && perCallUsageAvailable
                        && Objects.nonNull(callEstimates)
                        && !callEstimates.isEmpty()) {
                    PerCallItemSettleResult perCallResult = calculatePerCallItemSettle(
                            modelCode, itemPreHold, snapshotObj, callEstimates, callUsages, modelUsage);
                    itemActual = perCallResult.actualAmount();
                    tokenOverageAllowed = tokenOverageAllowed || perCallResult.tokenOverageAllowed();
                    item.set(SNAPSHOT_KEY_SETTLED_CALLS, perCallResult.settledCalls());
                    item.set("successfulCallCount", perCallResult.successfulCallCount());
                    item.set("usageCallCount", perCallResult.usageCallCount());
                    item.set("completeUsageCallCount", perCallResult.completeUsageCallCount());
                    item.set("actualAmount", itemActual);
                    totalActual = totalActual.add(itemActual);
                    settledItems.add(item);
                    continue;
                }

                if (aggregationComplete && StrUtil.isNotBlank(modelCode)) {
                    if (modelUsage == null || modelUsage.isEmpty()) {
                        itemActual = BigDecimal.ZERO;
                    } else {
                        int successfulCallCount =
                                Math.max(0, resolveInt(modelUsage.get(USAGE_KEY_SUCCESSFUL_CALL_COUNT), 0));
                        int usageCallCount = Math.max(0, resolveInt(modelUsage.get(USAGE_KEY_USAGE_CALL_COUNT), 0));
                        int successfulUsageCallCount =
                                Math.max(0, resolveInt(modelUsage.get(USAGE_KEY_SUCCESSFUL_USAGE_CALL_COUNT), 0));
                        int completeUsageCallCount =
                                Math.max(0, resolveInt(modelUsage.get(USAGE_KEY_COMPLETE_USAGE_CALL_COUNT), 0));
                        int billableCallCount =
                                Math.max(0, resolveInt(modelUsage.get(USAGE_KEY_BILLABLE_CALL_COUNT), 0));
                        int inputTokens = Math.max(0, resolveInt(modelUsage.get(USAGE_KEY_INPUT_TOKENS), 0));
                        int outputTokens = Math.max(0, resolveInt(modelUsage.get(USAGE_KEY_OUTPUT_TOKENS), 0));
                        MeterType itemMeterType = resolveMeterType(null, snapshotObj);

                        if (billableCallCount <= 0) {
                            itemActual = BigDecimal.ZERO;
                        } else if (snapshotObj != null
                                && isTokenUsagePriced(snapshotObj, itemMeterType)
                                && completeUsageCallCount > 0) {
                            BillingCalcResult itemResult = billingAmountCalculator.calculateSettleAmount(
                                    itemPreHold, JSONUtil.toJsonStr(snapshotObj), modelUsage);
                            BillingSnapshot settledSnapshot = itemResult.getSnapshot();
                            BigDecimal knownUsageAmount =
                                    Objects.nonNull(itemResult.getAmount()) ? itemResult.getAmount() : BigDecimal.ZERO;
                            int missingUsageCalls = Math.max(0, billableCallCount - completeUsageCallCount);
                            BigDecimal missingUsageFallback = unitPreHoldAmount.multiply(
                                    BigDecimal.valueOf(Math.min(expectedCallCount, missingUsageCalls)));
                            itemActual = knownUsageAmount.add(missingUsageFallback);

                            boolean exactTokenUsage = completeUsageCallCount == billableCallCount;
                            boolean allowExtraCharge = tokenUsageAllowsExtraCharge(snapshotObj);
                            if (exactTokenUsage && allowExtraCharge) {
                                tokenOverageAllowed = tokenOverageAllowed || itemActual.compareTo(itemPreHold) > 0;
                            } else {
                                itemActual = itemActual.min(itemPreHold);
                            }
                            if (settledSnapshot != null) {
                                item.set("settledSnapshot", settledSnapshot);
                            }
                        } else {
                            int chargedCalls = Math.min(expectedCallCount, billableCallCount);
                            itemActual = unitPreHoldAmount
                                    .multiply(BigDecimal.valueOf(chargedCalls))
                                    .min(itemPreHold);
                        }
                        item.set("successfulCallCount", successfulCallCount);
                        item.set("usageCallCount", usageCallCount);
                        item.set("completeUsageCallCount", completeUsageCallCount);
                    }
                }

                item.set("actualAmount", itemActual);
                totalActual = totalActual.add(itemActual);
                settledItems.add(item);
            }
            root.set("items", settledItems);
            root.set("preHoldAmount", frozenAmount);
            root.set("actualAmount", totalActual);
            root.set(USAGE_KEY_AGGREGATION_COMPLETE, aggregationComplete);
            return new MultiModelSettleResult(totalActual, tokenOverageAllowed, root.toString());
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.67"), e);
            return new MultiModelSettleResult(frozenAmount, false, snapshotJson);
        }
    }

    private PerCallItemSettleResult calculatePerCallItemSettle(
            String modelCode,
            BigDecimal itemPreHold,
            Object snapshotObj,
            JSONArray callEstimates,
            JSONArray callUsages,
            JSONObject modelUsage) {
        MeterType meterType = resolveMeterType(null, snapshotObj);
        boolean tokenUsagePriced = isTokenUsagePriced(snapshotObj, meterType);
        String snapshotJson = Objects.isNull(snapshotObj) ? null : JSONUtil.toJsonStr(snapshotObj);
        JSONArray settledCalls = new JSONArray();
        BigDecimal calculatedActual = BigDecimal.ZERO;
        int modelCallIndex = 0;
        int successfulCallCount = 0;
        int usageCallCount = 0;
        int successfulUsageCallCount = 0;
        int completeUsageCallCount = 0;
        int observedCompleteUsageCallCount = 0;
        int billableCallCount = 0;
        boolean hasUnestimatedBillableCall = false;
        boolean ambiguousLegacyCallMapping = false;
        Map<String, JSONObject> estimatesBySlot = new LinkedHashMap<>();
        boolean slotAwareEstimates = true;
        for (Object estimateObj : callEstimates) {
            JSONObject estimate = JSONUtil.parseObj(estimateObj);
            String callSlot = StrUtil.trim(estimate.getStr("callSlot"));
            if (StrUtil.isBlank(callSlot) || estimatesBySlot.putIfAbsent(callSlot, estimate) != null) {
                slotAwareEstimates = false;
                estimatesBySlot.clear();
                break;
            }
        }

        for (Object callUsageObj : callUsages) {
            JSONObject callUsage = JSONUtil.parseObj(callUsageObj);
            if (!Objects.equals(modelCode, callUsage.getStr(CALL_USAGE_KEY_MODEL_CODE))) {
                continue;
            }

            String callSlot = StrUtil.trim(callUsage.getStr(CALL_USAGE_KEY_CALL_SLOT));
            JSONObject expectedCall;
            if (slotAwareEstimates) {
                expectedCall = StrUtil.isBlank(callSlot) ? null : estimatesBySlot.remove(callSlot);
            } else {
                expectedCall = modelCallIndex < callEstimates.size()
                        ? JSONUtil.parseObj(callEstimates.get(modelCallIndex))
                        : null;
                modelCallIndex++;
            }
            BigDecimal expectedAmount = Objects.isNull(expectedCall)
                    ? BigDecimal.ZERO
                    : resolveDecimal(expectedCall.get("preHoldAmount"), BigDecimal.ZERO);
            boolean successful = resolveBoolean(callUsage.get(CALL_USAGE_KEY_SUCCESSFUL));
            boolean completeParentUsage = callUsage.containsKey(CALL_USAGE_KEY_COMPLETE_PARENT_USAGE)
                    ? resolveBoolean(callUsage.get(CALL_USAGE_KEY_COMPLETE_PARENT_USAGE))
                    : resolveBoolean(callUsage.get(CALL_USAGE_KEY_HAS_USAGE));
            boolean hasAnyProviderUsage = callUsage.containsKey(CALL_USAGE_KEY_HAS_ANY_PROVIDER_USAGE)
                    ? resolveBoolean(callUsage.get(CALL_USAGE_KEY_HAS_ANY_PROVIDER_USAGE))
                    : completeParentUsage;
            boolean providerStarted = resolveBoolean(callUsage.get(CALL_USAGE_KEY_PROVIDER_STARTED));
            boolean billable = callUsage.containsKey(CALL_USAGE_KEY_BILLABLE)
                    ? resolveBoolean(callUsage.get(CALL_USAGE_KEY_BILLABLE))
                    : successful || hasAnyProviderUsage || providerStarted;
            int inputTokens = Math.max(0, resolveInt(callUsage.get(USAGE_KEY_INPUT_TOKENS), 0));
            int outputTokens = Math.max(0, resolveInt(callUsage.get(USAGE_KEY_OUTPUT_TOKENS), 0));
            if (successful) {
                successfulCallCount++;
            }
            if (hasAnyProviderUsage) {
                usageCallCount++;
                if (successful) {
                    successfulUsageCallCount++;
                }
            }
            if (completeParentUsage) {
                observedCompleteUsageCallCount++;
                if (billable) {
                    completeUsageCallCount++;
                }
            }
            if (billable) {
                billableCallCount++;
                if (!completeParentUsage
                        && callEstimates.size() > 1
                        && (!slotAwareEstimates || StrUtil.isBlank(callSlot) || Objects.isNull(expectedCall))) {
                    ambiguousLegacyCallMapping = true;
                }
            }

            BigDecimal callActual = BigDecimal.ZERO;
            String billingSource = "NOT_BILLABLE";
            BillingSnapshot settledSnapshot = null;
            if (billable && tokenUsagePriced && completeParentUsage) {
                Map<String, Object> singleUsage = new LinkedHashMap<>();
                singleUsage.put(USAGE_KEY_INPUT_TOKENS, inputTokens);
                singleUsage.put(USAGE_KEY_OUTPUT_TOKENS, outputTokens);
                copyTokenUsageFields(callUsage, singleUsage);
                BillingCalcResult callResult =
                        billingAmountCalculator.calculateSettleAmount(expectedAmount, snapshotJson, singleUsage);
                callActual = defaultAmount(callResult.getAmount());
                settledSnapshot = callResult.getSnapshot();
                billingSource = "PROVIDER_USAGE";
            } else if (billable) {
                callActual = expectedAmount;
                if (Objects.isNull(expectedCall)) {
                    hasUnestimatedBillableCall = true;
                    billingSource = "UNESTIMATED_PRE_HOLD_FALLBACK";
                } else {
                    billingSource = "PRE_HOLD_FALLBACK";
                }
            }
            calculatedActual = calculatedActual.add(callActual);

            Map<String, Object> settledCall = new LinkedHashMap<>();
            settledCall.put(CALL_USAGE_KEY_MEDIA_TASK_ID, resolveLong(callUsage.get(CALL_USAGE_KEY_MEDIA_TASK_ID), 0L));
            settledCall.put(CALL_USAGE_KEY_SUCCESSFUL, successful);
            settledCall.put(CALL_USAGE_KEY_HAS_USAGE, completeParentUsage);
            settledCall.put(CALL_USAGE_KEY_HAS_ANY_PROVIDER_USAGE, hasAnyProviderUsage);
            settledCall.put(CALL_USAGE_KEY_COMPLETE_PARENT_USAGE, completeParentUsage);
            settledCall.put(CALL_USAGE_KEY_PROVIDER_STARTED, providerStarted);
            settledCall.put(CALL_USAGE_KEY_BILLABLE, billable);
            if (StrUtil.isNotBlank(callSlot)) {
                settledCall.put(CALL_USAGE_KEY_CALL_SLOT, callSlot);
            }
            settledCall.put(USAGE_KEY_INPUT_TOKENS, inputTokens);
            settledCall.put(USAGE_KEY_OUTPUT_TOKENS, outputTokens);
            copyTokenUsageFields(callUsage, settledCall);
            settledCall.put("billingSource", billingSource);
            settledCall.put("actualAmount", callActual);
            if (Objects.nonNull(settledSnapshot)) {
                settledCall.put("skuCode", settledSnapshot.getSkuCode());
                settledCall.put("skuName", settledSnapshot.getSkuName());
            }
            settledCalls.add(settledCall);
        }

        boolean exactTokenUsage = tokenUsagePriced && completeUsageCallCount == billableCallCount;
        boolean allowExtraCharge = tokenUsageAllowsExtraCharge(snapshotObj);
        BigDecimal actualAmount =
                exactTokenUsage && allowExtraCharge ? calculatedActual : calculatedActual.min(itemPreHold);
        boolean tokenOverageAllowed = exactTokenUsage && allowExtraCharge && actualAmount.compareTo(itemPreHold) > 0;
        if (hasUnestimatedBillableCall) {
            log.error(Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.68", modelCode));
            actualAmount = itemPreHold;
            tokenOverageAllowed = false;
        }
        if (ambiguousLegacyCallMapping) {
            log.error(Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.69", modelCode));
            actualAmount = itemPreHold;
            tokenOverageAllowed = false;
        }
        if (Objects.nonNull(modelUsage)) {
            int aggregatedSuccessful = Math.max(0, resolveInt(modelUsage.get(USAGE_KEY_SUCCESSFUL_CALL_COUNT), 0));
            int aggregatedUsage = Math.max(0, resolveInt(modelUsage.get(USAGE_KEY_USAGE_CALL_COUNT), 0));
            int aggregatedCompleteUsage =
                    Math.max(0, resolveInt(modelUsage.get(USAGE_KEY_COMPLETE_USAGE_CALL_COUNT), 0));
            int aggregatedObservedCompleteUsage = Math.max(
                    0,
                    resolveInt(modelUsage.get(USAGE_KEY_OBSERVED_COMPLETE_USAGE_CALL_COUNT), aggregatedCompleteUsage));
            int aggregatedBillable = Math.max(0, resolveInt(modelUsage.get(USAGE_KEY_BILLABLE_CALL_COUNT), 0));
            if (aggregatedSuccessful != successfulCallCount
                    || aggregatedUsage != usageCallCount
                    || aggregatedCompleteUsage != completeUsageCallCount
                    || aggregatedObservedCompleteUsage != observedCompleteUsageCallCount
                    || aggregatedBillable != billableCallCount) {
                log.error(Messages.get(
                        "log.application_core.rps.service.impl.extract_billing_service_impl.70",
                        modelCode,
                        successfulCallCount,
                        aggregatedSuccessful,
                        usageCallCount,
                        aggregatedUsage,
                        completeUsageCallCount,
                        aggregatedCompleteUsage,
                        observedCompleteUsageCallCount,
                        aggregatedObservedCompleteUsage,
                        billableCallCount,
                        aggregatedBillable));
                actualAmount = itemPreHold;
                tokenOverageAllowed = false;
            }
        }
        return new PerCallItemSettleResult(
                actualAmount,
                tokenOverageAllowed,
                settledCalls,
                successfulCallCount,
                usageCallCount,
                completeUsageCallCount);
    }

    private JSONArray resolveCallUsages(Object rawCallUsages) {
        if (Objects.isNull(rawCallUsages)) {
            return null;
        }
        try {
            return rawCallUsages instanceof JSONArray array ? array : JSONUtil.parseArray(rawCallUsages);
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.71"), e);
            return null;
        }
    }

    private String resolveStableCallSlot(String requestJson) {
        if (StrUtil.isBlank(requestJson)) {
            return null;
        }
        try {
            String callIdentity = JSONUtil.parseObj(requestJson).getStr("callIdentity");
            if (StrUtil.isBlank(callIdentity)) {
                return null;
            }
            int marker = callIdentity.lastIndexOf(CALL_IDENTITY_INPUT_SHA_MARKER);
            return marker >= 0 ? callIdentity.substring(0, marker) : callIdentity;
        } catch (Exception ignored) {
            return null;
        }
    }

    private void copyTokenUsageFields(JSONObject source, Map<String, Object> target) {
        String[] keys = {
            USAGE_KEY_UNCACHED_INPUT_TOKENS,
            USAGE_KEY_CACHED_INPUT_TOKENS,
            USAGE_KEY_CACHE_READ_INPUT_TOKENS,
            USAGE_KEY_CACHE_WRITE_INPUT_TOKENS,
            USAGE_KEY_VISIBLE_OUTPUT_TOKENS,
            USAGE_KEY_REASONING_TOKENS,
            USAGE_KEY_PROVIDER_CAPTURED,
            USAGE_KEY_INPUT_COMPLETE,
            USAGE_KEY_OUTPUT_COMPLETE,
            USAGE_KEY_INPUT_BUCKETS_COMPLETE,
            USAGE_KEY_OUTPUT_BUCKETS_COMPLETE
        };
        for (String key : keys) {
            if (source.containsKey(key)) {
                target.put(key, source.get(key));
            }
        }
    }

    private record PerCallItemSettleResult(
            BigDecimal actualAmount,
            boolean tokenOverageAllowed,
            JSONArray settledCalls,
            int successfulCallCount,
            int usageCallCount,
            int completeUsageCallCount) {}

    private MeterType resolveMeterType(BillingSnapshot settledSnapshot, Object originalSnapshot) {
        String meterType = Objects.nonNull(settledSnapshot) ? settledSnapshot.getMeterType() : null;
        if (StrUtil.isBlank(meterType) && originalSnapshot != null) {
            BillingSnapshot original = JSONUtil.toBean(JSONUtil.toJsonStr(originalSnapshot), BillingSnapshot.class);
            meterType = Objects.nonNull(original) ? original.getMeterType() : null;
        }
        if (StrUtil.isBlank(meterType)) {
            return null;
        }
        try {
            return MeterType.valueOf(meterType);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private boolean isTokenUsagePriced(Object snapshotObj, MeterType meterType) {
        if (snapshotObj == null || meterType != MeterType.TOKEN) {
            return false;
        }
        BillingSnapshot snapshot = JSONUtil.toBean(JSONUtil.toJsonStr(snapshotObj), BillingSnapshot.class);
        return snapshot != null
                && BillingMode.of(snapshot.getBillingMode()) != BillingMode.FIXED
                && StrUtil.isNotBlank(snapshot.getBillingRuleJson());
    }

    private boolean tokenUsageAllowsExtraCharge(Object snapshotObj) {
        if (snapshotObj == null) {
            return false;
        }
        try {
            BillingSnapshot snapshot = JSONUtil.toBean(JSONUtil.toJsonStr(snapshotObj), BillingSnapshot.class);
            if (snapshot == null || StrUtil.isBlank(snapshot.getBillingRuleJson())) {
                return false;
            }
            JSONObject settleRule =
                    JSONUtil.parseObj(snapshot.getBillingRuleJson()).getJSONObject("settleRule");
            return settleRule != null
                    && settleRule.containsKey("allowExtraCharge")
                    && resolveBoolean(settleRule.get("allowExtraCharge"));
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.72"));
            return false;
        }
    }

    private boolean isCompleteMultiModelUsage(Map<String, Object> usageData) {
        return usageData != null
                && usageData.containsKey(USAGE_KEY_AGGREGATION_COMPLETE)
                && resolveBoolean(usageData.get(USAGE_KEY_AGGREGATION_COMPLETE))
                && isModelUsagesValid(usageData.get(USAGE_KEY_MODEL_USAGES));
    }

    private boolean isModelUsagesValid(Object modelUsages) {
        return modelUsages instanceof Map<?, ?> || modelUsages instanceof JSONObject;
    }

    private boolean isMultiModelExtractSnapshot(String snapshotJson) {
        if (StrUtil.isBlank(snapshotJson)) {
            return false;
        }
        try {
            return Objects.equals(
                    BILLING_BATCH_TYPE_MULTI_MODEL_EXTRACT,
                    JSONUtil.parseObj(snapshotJson).getStr("batchType"));
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.73"), e);
            return false;
        }
    }

    private BigDecimal resolveDecimal(Object value, BigDecimal defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        try {
            return new BigDecimal(String.valueOf(value));
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private BigDecimal defaultAmount(BigDecimal amount) {
        return Objects.isNull(amount) ? BigDecimal.ZERO : amount;
    }

    private int resolveInt(Object value, int defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private static int nonNegative(Integer value) {
        return value == null ? 0 : Math.max(0, value);
    }

    private static int saturatedAdd(int left, int right) {
        return (int) Math.min(Integer.MAX_VALUE, (long) Math.max(0, left) + Math.max(0, right));
    }

    private static int saturatedSum(int... values) {
        long sum = 0L;
        if (values != null) {
            for (int value : values) {
                sum += value;
                if (sum >= Integer.MAX_VALUE) {
                    return Integer.MAX_VALUE;
                }
            }
        }
        return (int) Math.max(0L, sum);
    }

    private long resolveLong(Object value, long defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private boolean resolveBoolean(Object value) {
        return value instanceof Boolean booleanValue ? booleanValue : Boolean.parseBoolean(String.valueOf(value));
    }

    private String appendExtraChargeAudit(
            String snapshotJson,
            BigDecimal extraRequired,
            BigDecimal extraCharged,
            boolean partialExtra,
            BigDecimal actualAmount) {
        if (StrUtil.isBlank(snapshotJson)) {
            return null;
        }
        JSONObject root = JSONUtil.parseObj(snapshotJson);
        if (Objects.equals(BILLING_BATCH_TYPE_MULTI_MODEL_EXTRACT, root.getStr("batchType"))) {
            root.set("extraChargeRequired", extraRequired);
            root.set("extraChargeActual", extraCharged);
            root.set("partialExtraCharge", partialExtra);
            root.set("actualAmount", actualAmount);
            return root.toString();
        }

        BillingSnapshot snapshot = JSONUtil.toBean(snapshotJson, BillingSnapshot.class);
        snapshot.setExtraChargeRequired(extraRequired);
        snapshot.setExtraChargeActual(extraCharged);
        snapshot.setPartialExtraCharge(partialExtra);
        snapshot.setActualAmount(actualAmount);
        return JSONUtil.toJsonStr(snapshot);
    }

    private String appendAmountAudit(String snapshotJson, BigDecimal actualAmount, BigDecimal refundAmount) {
        if (StrUtil.isBlank(snapshotJson)) {
            return null;
        }
        JSONObject root = JSONUtil.parseObj(snapshotJson);
        if (Objects.equals(BILLING_BATCH_TYPE_MULTI_MODEL_EXTRACT, root.getStr("batchType"))) {
            root.set("actualAmount", actualAmount);
            root.set("refundAmount", refundAmount);
            return root.toString();
        }

        BillingSnapshot snapshot = JSONUtil.toBean(snapshotJson, BillingSnapshot.class);
        snapshot.setActualAmount(actualAmount);
        snapshot.setRefundAmount(refundAmount);
        return JSONUtil.toJsonStr(snapshot);
    }

    record MultiModelSettleResult(BigDecimal actualAmount, boolean tokenOverageAllowed, String settledSnapshotJson) {}

    private String buildAggregateBatchSnapshotJson(String snapshotJson, BigDecimal frozenAmount) {
        if (snapshotJson == null) {
            return null;
        }
        try {
            JSONObject root = JSONUtil.parseObj(snapshotJson);
            Object settleSnapshotObj = root.get("settleSnapshot");
            if (settleSnapshotObj != null) {
                BillingSnapshot aggregate =
                        JSONUtil.toBean(JSONUtil.toJsonStr(settleSnapshotObj), BillingSnapshot.class);
                if (aggregate == null) {
                    return null;
                }
                Map<String, Object> params = new LinkedHashMap<>();
                params.put("batchType", root.getStr("batchType"));
                Integer itemCount = root.getInt("itemCount");
                params.put("itemCount", itemCount == null ? 0 : itemCount);
                aggregate.setRequestParams(params);
                aggregate.setPreHoldAmount(frozenAmount);
                aggregate.setActualInputTokens(null);
                aggregate.setActualOutputTokens(null);
                aggregate.setActualAmount(null);
                aggregate.setRefundAmount(null);
                aggregate.setSettleTime(null);
                aggregate.setTextSettleDone(false);
                aggregate.setExtraChargeRequired(null);
                aggregate.setExtraChargeActual(null);
                aggregate.setPartialExtraCharge(null);
                return JSONUtil.toJsonStr(aggregate);
            }

            JSONArray items = root.getJSONArray("items");
            if (items == null || items.isEmpty()) {
                return root.containsKey("batchType") ? null : snapshotJson;
            }

            BillingSnapshot aggregate = null;
            int itemCount = 0;
            int estimatedInputTokens = 0;
            int estimatedOutputTokens = 0;
            for (Object itemObj : items) {
                JSONObject item = JSONUtil.parseObj(itemObj);
                Object snapshotObj = item.get("snapshot");
                if (snapshotObj == null) {
                    continue;
                }
                BillingSnapshot snapshot = JSONUtil.toBean(JSONUtil.toJsonStr(snapshotObj), BillingSnapshot.class);
                if (snapshot == null) {
                    continue;
                }
                if (aggregate == null) {
                    aggregate = snapshot;
                } else if (!isSameSettlePricing(aggregate, snapshot)) {
                    log.warn(Messages.get(
                            "log.application_core.rps.service.impl.extract_billing_service_impl.74",
                            root.getStr("batchType")));
                    return null;
                }
                estimatedInputTokens +=
                        Objects.isNull(snapshot.getEstimatedInputTokens()) ? 0 : snapshot.getEstimatedInputTokens();
                estimatedOutputTokens +=
                        Objects.isNull(snapshot.getEstimatedOutputTokens()) ? 0 : snapshot.getEstimatedOutputTokens();
                itemCount++;
            }
            if (aggregate == null || itemCount == 0) {
                return null;
            }

            Map<String, Object> params = new LinkedHashMap<>();
            params.put("batchType", root.getStr("batchType"));
            params.put("itemCount", itemCount);
            aggregate.setRequestParams(params);
            aggregate.setPreHoldAmount(frozenAmount);
            aggregate.setEstimatedInputTokens(estimatedInputTokens);
            aggregate.setEstimatedOutputTokens(estimatedOutputTokens);
            aggregate.setActualInputTokens(null);
            aggregate.setActualOutputTokens(null);
            aggregate.setActualAmount(null);
            aggregate.setRefundAmount(null);
            aggregate.setSettleTime(null);
            aggregate.setTextSettleDone(false);
            aggregate.setExtraChargeRequired(null);
            aggregate.setExtraChargeActual(null);
            aggregate.setPartialExtraCharge(null);
            return JSONUtil.toJsonStr(aggregate);
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.75", e.getMessage()));
            return null;
        }
    }

    private boolean isSameSettlePricing(BillingSnapshot left, BillingSnapshot right) {
        return Objects.equals(left.getMeterType(), right.getMeterType())
                && Objects.equals(left.getBillingMode(), right.getBillingMode())
                && Objects.equals(left.getBillingRuleJson(), right.getBillingRuleJson())
                && Objects.equals(left.getInputPricePerMillion(), right.getInputPricePerMillion())
                && Objects.equals(left.getOutputPricePerMillion(), right.getOutputPricePerMillion())
                && Objects.equals(left.getPricePerSecond(), right.getPricePerSecond())
                && Objects.equals(left.getSkuPackagePrice(), right.getSkuPackagePrice())
                && Objects.equals(left.getFinalBillingMultiplier(), right.getFinalBillingMultiplier());
    }

    @Override
    public boolean settleOrRefundAfterExecutionFailure(Long taskId, Long userId, String expectedTraceId) {
        if (StrUtil.isBlank(expectedTraceId)) {
            log.error(Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.76", taskId));
            return false;
        }
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (task == null) {
            return true;
        }
        if (!Objects.equals(expectedTraceId, task.getBillingTraceId())) {
            return false;
        }
        if (!isExpectedSettlementStatus(task.getStatus())) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.77", taskId, task.getStatus()));
            return false;
        }
        if (isMediaTaskBillingOwner(task)) {
            return closeMediaTaskOwnedParent(task);
        }
        Map<String, Object> usageData = aggregateTokenUsage(taskId);
        boolean aggregationComplete = usageData != null
                && resolveBoolean(usageData.get(USAGE_KEY_AGGREGATION_COMPLETE))
                && isModelUsagesValid(usageData.get(USAGE_KEY_MODEL_USAGES));
        if (!aggregationComplete) {
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.78", taskId, expectedTraceId));
            return false;
        }

        int successfulCalls = Math.max(0, resolveInt(usageData.get(USAGE_KEY_SUCCESSFUL_CALL_COUNT), 0));
        int usageCalls = Math.max(0, resolveInt(usageData.get(USAGE_KEY_USAGE_CALL_COUNT), 0));
        int billableCalls = Math.max(0, resolveInt(usageData.get(USAGE_KEY_BILLABLE_CALL_COUNT), 0));
        if (billableCalls > 0 || successfulCalls > 0 || usageCalls > 0) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.79",
                    taskId,
                    expectedTraceId,
                    successfulCalls,
                    usageCalls,
                    billableCalls));
            return settleBilling(taskId, userId, usageData, expectedTraceId);
        }

        log.info(Messages.get(
                "log.application_core.rps.service.impl.extract_billing_service_impl.80", taskId, expectedTraceId));
        return refundBilling(taskId, userId, expectedTraceId);
    }

    @Override
    public boolean refundBilling(Long taskId, Long userId, String expectedTraceId) {
        if (StrUtil.isBlank(expectedTraceId)) {
            log.error(Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.81", taskId));
            return false;
        }
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (task == null) {
            return true;
        }
        if (!Objects.equals(expectedTraceId, task.getBillingTraceId())) {
            log.info(Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.82", taskId));
            return false;
        }
        if (!isExpectedRefundStatus(task.getStatus())) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.83", taskId, task.getStatus()));
            return false;
        }
        if (isMediaTaskBillingOwner(task)) {
            return closeMediaTaskOwnedParent(task);
        }

        String billingStatus = task.getBillingStatus();

        if (ExtractBillingStatus.FAILED.name().equals(billingStatus)) {
            clearResumeContextAfterTerminal(taskId, task.getBillingTraceId());
            return true;
        }

        if (ExtractBillingStatus.FROZEN.name().equals(billingStatus)) {
            int rows = casUpdateBillingStatusForTrace(
                    taskId, expectedTraceId, ExtractBillingStatus.FROZEN.name(), ExtractBillingStatus.REFUNDING.name());
            if (rows == 0) {
                log.info(Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.84", taskId));
                return false;
            }
        } else if (!ExtractBillingStatus.REFUNDING.name().equals(billingStatus)) {
            return true;
        }

        BigDecimal frozenAmount = task.getFrozenAmount();
        if (frozenAmount == null || frozenAmount.compareTo(BigDecimal.ZERO) <= 0) {
            int fastRows = casUpdateBillingStatusForTrace(
                    taskId, expectedTraceId, ExtractBillingStatus.REFUNDING.name(), ExtractBillingStatus.FAILED.name());
            if (fastRows > 0) {
                log.info(Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.85", taskId));
                clearResumeContextAfterTerminal(taskId, task.getBillingTraceId());
            }
            return true;
        }

        if (StrUtil.isBlank(task.getBillingTraceId()) || !hasFreezeRecordFailClosed(task.getBillingTraceId())) {
            int noFundsRows = casUpdateBillingStatusForTrace(
                    taskId, expectedTraceId, ExtractBillingStatus.REFUNDING.name(), ExtractBillingStatus.FAILED.name());
            if (noFundsRows > 0) {
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.extract_billing_service_impl.86",
                        taskId,
                        task.getBillingTraceId()));
                clearResumeContextAfterTerminal(taskId, task.getBillingTraceId());
            }
            return true;
        }

        accountUpdateService.refund(userId, frozenAmount, task.getBillingTraceId(), "refund", "资产提取任务失败退回");

        int finalRows = casUpdateBillingStatusForTrace(
                taskId, expectedTraceId, ExtractBillingStatus.REFUNDING.name(), ExtractBillingStatus.FAILED.name());
        if (finalRows > 0) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.87",
                    taskId,
                    userId,
                    frozenAmount));
            clearResumeContextAfterTerminal(taskId, task.getBillingTraceId());
        } else {
            log.info(Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.88", taskId));
        }

        return true;
    }

    private boolean isWorkerSettlementStatus(String status) {
        return Objects.equals(TASK_STATUS_PROCESSING, status) || Objects.equals(TASK_STATUS_FINALIZING, status);
    }

    private boolean isExpectedSettlementStatus(String status) {
        return isWorkerSettlementStatus(status)
                || Objects.equals(TASK_STATUS_FAILED, status)
                || Objects.equals(TASK_STATUS_SUCCEEDED, status)
                || Objects.equals(TASK_STATUS_PARTIAL_FAILED, status)
                || Objects.equals(TASK_STATUS_CANCELLED, status);
    }

    private boolean isExpectedRefundStatus(String status) {
        return isWorkerSettlementStatus(status)
                || Objects.equals(TASK_STATUS_RECOVERING, status)
                || Objects.equals(TASK_STATUS_FAILED, status)
                || Objects.equals(TASK_STATUS_PARTIAL_FAILED, status)
                || Objects.equals(TASK_STATUS_CANCELLED, status);
    }

    private boolean isParentBusinessTerminal(String status) {
        return Objects.equals(TASK_STATUS_SUCCEEDED, status)
                || Objects.equals(TASK_STATUS_FAILED, status)
                || Objects.equals(TASK_STATUS_PARTIAL_FAILED, status)
                || Objects.equals(TASK_STATUS_CANCELLED, status);
    }

    @Override
    public int retryStaleFrozenBillings(int batchSize) {
        int processed = 0;

        processed += retryByBillingStatus(ExtractBillingStatus.SETTLING.name(), batchSize, true);

        processed += retryByBillingStatus(ExtractBillingStatus.REFUNDING.name(), batchSize, false);

        processed += retryFrozenBatch(batchSize);

        return processed;
    }

    private int retryByBillingStatus(String billingStatus, int batchSize, boolean isSettle) {
        LambdaQueryWrapper<RightHandExtractTask> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandExtractTask::getBillingStatus, billingStatus);
        wrapper.select(
                RightHandExtractTask::getId,
                RightHandExtractTask::getUserId,
                RightHandExtractTask::getStatus,
                RightHandExtractTask::getTaskType,
                RightHandExtractTask::getBillingStatus,
                RightHandExtractTask::getBillingTraceId,
                RightHandExtractTask::getBillingSnapshotJson);
        wrapper.lt(RightHandExtractTask::getUpdateTime, LocalDateTime.now().minusMinutes(2));
        wrapper.last("LIMIT " + batchSize);
        List<RightHandExtractTask> staleTasks = extractTaskService.list(wrapper);

        int processed = 0;
        for (RightHandExtractTask task : staleTasks) {
            try {
                boolean result;
                ResumeBillingContext resumeRollback = loadResumeRollbackContext(task.getId());
                Boolean resumeResult = retryResumeRollbackIfNeeded(task.getId(), task.getUserId(), resumeRollback);
                if (resumeResult != null) {
                    result = resumeResult;
                } else if (isMediaTaskBillingOwner(task) && !isParentBusinessTerminal(task.getStatus())) {
                    log.warn(Messages.get(
                            "log.application_core.rps.service.impl.extract_billing_service_impl.89",
                            task.getId(),
                            task.getStatus(),
                            task.getBillingStatus()));
                    result = false;
                } else if (isSettle) {
                    result = settleStaleBilling(task);
                } else {
                    result = refundBilling(task.getId(), task.getUserId(), task.getBillingTraceId());
                }
                if (result) {
                    processed++;
                }
            } catch (Exception e) {
                log.error(
                        Messages.get(
                                "log.application_core.rps.service.impl.extract_billing_service_impl.90",
                                billingStatus,
                                task.getId()),
                        e);
            }
        }
        return processed;
    }

    private int retryFrozenBatch(int batchSize) {
        LambdaQueryWrapper<RightHandExtractTask> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandExtractTask::getBillingStatus, ExtractBillingStatus.FROZEN.name());
        wrapper.and(group -> group.in(RightHandExtractTask::getStatus, "SUCCEEDED", "FAILED")
                .or(nested -> nested.eq(RightHandExtractTask::getTaskType, TASK_TYPE_ASSET_EXTRACT)
                        .in(RightHandExtractTask::getStatus, "PARTIAL_FAILED", "CANCELLED"))
                .or(nested -> nested.in(
                                RightHandExtractTask::getTaskType,
                                TASK_TYPE_FORM_GENERATE_BATCH,
                                TASK_TYPE_FORM_IMAGE_BATCH,
                                TASK_TYPE_FORM_CARD_IMAGE_BATCH)
                        .in(RightHandExtractTask::getStatus, TASK_STATUS_PARTIAL_FAILED, TASK_STATUS_CANCELLED))
                .or(nested -> nested.in(
                                RightHandExtractTask::getTaskType,
                                TASK_TYPE_STORYBOARD_SCRIPT,
                                TASK_TYPE_STORYBOARD_IMAGE_PROMPT,
                                TASK_TYPE_STORYBOARD_VIDEO_PROMPT)
                        .in(RightHandExtractTask::getStatus, TASK_STATUS_PARTIAL_FAILED, TASK_STATUS_CANCELLED)));
        wrapper.select(
                RightHandExtractTask::getId,
                RightHandExtractTask::getUserId,
                RightHandExtractTask::getStatus,
                RightHandExtractTask::getTaskType,
                RightHandExtractTask::getBillingStatus,
                RightHandExtractTask::getBillingTraceId,
                RightHandExtractTask::getBillingSnapshotJson);
        wrapper.lt(RightHandExtractTask::getUpdateTime, LocalDateTime.now().minusMinutes(2));
        wrapper.last("LIMIT " + batchSize);
        List<RightHandExtractTask> staleTasks = extractTaskService.list(wrapper);

        if (staleTasks.isEmpty()) {
            return 0;
        }

        int processed = 0;
        for (RightHandExtractTask task : staleTasks) {
            try {
                boolean result;
                ResumeBillingContext resumeRollback = loadResumeRollbackContext(task.getId());
                Boolean resumeResult = retryResumeRollbackIfNeeded(task.getId(), task.getUserId(), resumeRollback);
                if (resumeResult != null) {
                    result = resumeResult;
                } else if (Objects.equals(TASK_TYPE_FORM_IMAGE_BATCH, task.getTaskType())
                        || Objects.equals(TASK_TYPE_FORM_CARD_IMAGE_BATCH, task.getTaskType())) {
                    result = settleBilling(task.getId(), task.getUserId(), Map.of(), task.getBillingTraceId());
                } else if (!"FAILED".equals(task.getStatus())) {
                    result = settleStaleBilling(task);
                } else {
                    result = settleOrRefundAfterExecutionFailure(
                            task.getId(), task.getUserId(), task.getBillingTraceId());
                }
                if (result) {
                    processed++;
                }
            } catch (Exception e) {
                log.error(
                        Messages.get(
                                "log.application_core.rps.service.impl.extract_billing_service_impl.91", task.getId()),
                        e);
            }
        }

        log.info(Messages.get(
                "log.application_core.rps.service.impl.extract_billing_service_impl.92", staleTasks.size(), processed));
        return processed;
    }

    boolean settleStaleBilling(RightHandExtractTask task) {
        if (isMediaTaskBillingOwner(task)) {
            if (!isParentBusinessTerminal(task.getStatus())) {
                log.warn(Messages.get(
                        "log.application_core.rps.service.impl.extract_billing_service_impl.93",
                        task.getId(),
                        task.getStatus()));
                return false;
            }
            return closeMediaTaskOwnedParent(task);
        }
        Map<String, Object> plannedUsage = loadSettlePlanUsage(task);
        if (plannedUsage != null) {
            return settleBilling(task.getId(), task.getUserId(), plannedUsage, task.getBillingTraceId());
        }
        if (ExtractBillingStatus.SETTLING.name().equals(task.getBillingStatus())) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.94", task.getId()));
            return false;
        }

        String snapshotJson = getBillingSnapshotJson(task, SNAPSHOT_STAGE_FROZEN);
        boolean recoverUsage = isMultiModelExtractSnapshot(snapshotJson)
                || Objects.equals(TASK_TYPE_STORYBOARD_IMAGE_PROMPT, task.getTaskType())
                || Objects.equals(TASK_TYPE_STORYBOARD_VIDEO_PROMPT, task.getTaskType())
                || Objects.equals(TASK_TYPE_FORM_GENERATE, task.getTaskType())
                || Objects.equals(TASK_TYPE_FORM_GENERATE_BATCH, task.getTaskType());
        if (!recoverUsage) {
            return settleBilling(task.getId(), task.getUserId(), Map.of(), task.getBillingTraceId());
        }
        Map<String, Object> usageData = aggregateTokenUsage(task.getId());
        boolean complete = resolveBoolean(usageData.get(USAGE_KEY_AGGREGATION_COMPLETE));
        if (!complete || (isMultiModelExtractSnapshot(snapshotJson) && !isCompleteMultiModelUsage(usageData))) {
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.95", task.getId()));
            return false;
        }
        return settleBilling(task.getId(), task.getUserId(), usageData, task.getBillingTraceId());
    }

    private void saveBillingSnapshot(Long taskId, String snapshotStage, String snapshotJson) {
        if (StrUtil.isBlank(snapshotJson)) {
            billingSnapshotService.deleteSnapshot(taskId, snapshotStage);
            return;
        }
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (task == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_task_access.1"));
        }
        billingSnapshotService.saveOrUpdateSnapshot(task, snapshotStage, snapshotJson);
        String persistedSnapshotJson = billingSnapshotService.getSnapshotJson(taskId, snapshotStage);
        if (!Objects.equals(snapshotJson, persistedSnapshotJson)) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.96", taskId, snapshotStage));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.extract_billing_service_impl.3"));
        }
    }

    private String getBillingSnapshotJson(RightHandExtractTask task, String snapshotStage) {
        if (task == null) {
            return null;
        }
        String snapshotJson = billingSnapshotService.getSnapshotJson(task.getId(), snapshotStage);
        if (StrUtil.isNotBlank(snapshotJson)) {
            return snapshotJson;
        }
        return isSnapshotRefJson(task.getBillingSnapshotJson()) ? null : task.getBillingSnapshotJson();
    }

    private <T> void appendNullableEquals(
            LambdaUpdateWrapper<RightHandExtractTask> wrapper, SFunction<RightHandExtractTask, T> column, T value) {
        if (value == null) {
            wrapper.isNull(column);
        } else {
            wrapper.eq(column, value);
        }
    }

    String resolvePriorSnapshotStage(String priorBillingStatus, String priorSnapshotRef, String priorSnapshotJson) {
        String stage = resolveSnapshotStage(priorSnapshotRef);
        if (StrUtil.isNotBlank(stage) || StrUtil.isBlank(priorSnapshotJson)) {
            return stage;
        }
        return ExtractBillingStatus.SUCCESS.name().equals(priorBillingStatus)
                ? SNAPSHOT_STAGE_SETTLED
                : SNAPSHOT_STAGE_FROZEN;
    }

    private RightHandExtractTask selectTaskForUpdate(Long taskId) {
        return extractTaskService
                .getBaseMapper()
                .selectList(Wrappers.<RightHandExtractTask>lambdaQuery()
                        .select(
                                RightHandExtractTask::getId,
                                RightHandExtractTask::getProjectId,
                                RightHandExtractTask::getEpisodeId,
                                RightHandExtractTask::getUserId,
                                RightHandExtractTask::getTaskType,
                                RightHandExtractTask::getModelCode,
                                RightHandExtractTask::getStatus,
                                RightHandExtractTask::getDelFlag,
                                RightHandExtractTask::getErrorMessage,
                                RightHandExtractTask::getErrorDetailJson,
                                RightHandExtractTask::getRemark,
                                RightHandExtractTask::getInputSnapshot,
                                RightHandExtractTask::getTotalCount,
                                RightHandExtractTask::getBillingStatus,
                                RightHandExtractTask::getBillingTraceId,
                                RightHandExtractTask::getFrozenAmount,
                                RightHandExtractTask::getBillingSnapshotJson)
                        .eq(RightHandExtractTask::getId, taskId)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
    }

    private boolean matchesActiveResumeCycle(RightHandExtractTask task, Long userId, ResumeBillingContext context) {
        return task != null
                && Objects.equals(userId, task.getUserId())
                && Objects.equals(context.resumeTraceId(), task.getBillingTraceId());
    }

    private boolean isValidResumeContext(ResumeBillingContext context) {
        return context != null && StrUtil.isNotBlank(context.resumeTraceId());
    }

    private boolean isResumeRollbackPending(ResumeBillingContext context) {
        return isValidResumeContext(context)
                && (RESUME_ROLLBACK_STATE_PREPARED.equals(context.rollbackState())
                        || RESUME_ROLLBACK_STATE_FUNDS_FROZEN.equals(context.rollbackState())
                        || RESUME_ROLLBACK_STATE_REQUIRED.equals(context.rollbackState()));
    }

    private Boolean retryResumeRollbackIfNeeded(Long taskId, Long userId, ResumeBillingContext context) {
        if (!isResumeRollbackPending(context)) {
            return null;
        }
        return false;
    }

    private boolean isSameResumeCycle(ResumeBillingContext left, ResumeBillingContext right) {
        return isValidResumeContext(left)
                && isValidResumeContext(right)
                && Objects.equals(left.resumeTraceId(), right.resumeTraceId())
                && Objects.equals(left.priorBillingStatus(), right.priorBillingStatus())
                && Objects.equals(left.priorTraceId(), right.priorTraceId())
                && Objects.equals(left.priorBillingSnapshotStage(), right.priorBillingSnapshotStage())
                && Objects.equals(left.resumeTaskState(), right.resumeTaskState())
                && Objects.equals(left.dispatchMode(), right.dispatchMode());
    }

    private ResumeBillingContext withRollbackState(ResumeBillingContext context, String rollbackState) {
        return new ResumeBillingContext(
                context.priorBillingStatus(),
                context.priorTraceId(),
                context.priorFrozenAmount(),
                context.priorBillingSnapshotJson(),
                context.priorBillingSnapshotRefJson(),
                context.priorBillingSnapshotStage(),
                context.resumeTraceId(),
                context.resumeTaskState(),
                context.dispatchMode(),
                context.dispatchIntentMillis(),
                rollbackState);
    }

    private ResumeBillingContext transitionResumeRollbackState(
            Long taskId, ResumeBillingContext context, String expectedState, String targetState) {
        return transitionResumeRollbackContext(taskId, context, withRollbackState(context, targetState), expectedState);
    }

    private ResumeBillingContext transitionResumeRollbackContext(
            Long taskId, ResumeBillingContext context, ResumeBillingContext targetContext, String expectedState) {
        ResumeBillingContext transitioned = transactionTemplate.execute(status -> {
            RightHandExtractTask lockedTask = selectTaskForUpdate(taskId);
            ResumeBillingContext persisted = loadResumeRollbackContext(taskId);
            if (lockedTask == null
                    || !Objects.equals(context.resumeTraceId(), lockedTask.getBillingTraceId())
                    || !isSameResumeCycle(persisted, context)
                    || !Objects.equals(expectedState, persisted.rollbackState())) {
                return null;
            }
            if ((RESUME_ROLLBACK_STATE_PREPARED.equals(expectedState)
                            || RESUME_ROLLBACK_STATE_FUNDS_FROZEN.equals(expectedState))
                    && (!("PENDING".equals(lockedTask.getStatus()))
                            || !ExtractBillingStatus.FROZEN.name().equals(lockedTask.getBillingStatus()))) {
                return null;
            }
            ResumeBillingContext updated = new ResumeBillingContext(
                    targetContext.priorBillingStatus(),
                    targetContext.priorTraceId(),
                    targetContext.priorFrozenAmount(),
                    targetContext.priorBillingSnapshotJson(),
                    targetContext.priorBillingSnapshotRefJson(),
                    targetContext.priorBillingSnapshotStage(),
                    targetContext.resumeTraceId(),
                    targetContext.resumeTaskState(),
                    targetContext.dispatchMode(),
                    targetContext.dispatchIntentMillis(),
                    targetContext.rollbackState());
            saveResumeRollbackContext(lockedTask, updated);
            return updated;
        });
        if (transitioned == null) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.97",
                    taskId,
                    expectedState,
                    targetContext.rollbackState()));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.extract_billing_service_impl.2"));
        }
        return transitioned;
    }

    private boolean hasFreezeRecordFailClosed(String traceId) {
        try {
            return accountUpdateService.hasFreezeRecord(traceId);
        } catch (Exception e) {
            log.error(
                    Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.98", traceId), e);
            return true;
        }
    }

    private void saveResumeRollbackContext(RightHandExtractTask task, ResumeBillingContext context) {
        String targetStage = resumeSnapshotStage(context.rollbackState());
        if (StrUtil.isBlank(targetStage)) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.extract_billing_service_impl.2"));
        }
        billingSnapshotService.saveOrUpdateSnapshot(task, targetStage, serializeResumeBillingContext(context));
        for (String stage : RESUME_SNAPSHOT_STAGES) {
            if (!Objects.equals(stage, targetStage)) {
                billingSnapshotService.deleteSnapshot(task.getId(), stage);
            }
        }
    }

    private ResumeBillingContext loadResumeRollbackContext(Long taskId) {
        RightHandExtractTaskBillingSnapshot snapshot = billingSnapshotService
                .list(Wrappers.<RightHandExtractTaskBillingSnapshot>lambdaQuery()
                        .select(
                                RightHandExtractTaskBillingSnapshot::getId,
                                RightHandExtractTaskBillingSnapshot::getSnapshotStage,
                                RightHandExtractTaskBillingSnapshot::getSnapshotJson)
                        .eq(RightHandExtractTaskBillingSnapshot::getTaskId, taskId)
                        .in(RightHandExtractTaskBillingSnapshot::getSnapshotStage, RESUME_SNAPSHOT_STAGES)
                        .eq(RightHandExtractTaskBillingSnapshot::getDelFlag, "0")
                        .orderByDesc(
                                RightHandExtractTaskBillingSnapshot::getUpdateTime,
                                RightHandExtractTaskBillingSnapshot::getId)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (snapshot == null) {
            return null;
        }
        return deserializeResumeBillingContext(taskId, snapshot.getSnapshotJson(), snapshot.getSnapshotStage());
    }

    private ResumeBillingContext deserializeResumeBillingContext(Long taskId, String json, String snapshotStage) {
        if (StrUtil.isBlank(json)) {
            return null;
        }
        try {
            JSONObject root = JSONUtil.parseObj(json);
            JSONObject taskStateJson = root.getJSONObject("resumeTaskState");
            ResumeTaskState taskState = taskStateJson == null
                    ? null
                    : new ResumeTaskState(
                            taskStateJson.getStr("status"),
                            taskStateJson.getStr("errorMessage"),
                            taskStateJson.getStr("remark"),
                            taskStateJson.getStr("inputSnapshot"),
                            taskStateJson.getInt("totalCount"));
            BigDecimal priorFrozen = root.get("priorFrozenAmount") == null
                    ? null
                    : new BigDecimal(String.valueOf(root.get("priorFrozenAmount")));
            return new ResumeBillingContext(
                    root.getStr("priorBillingStatus"),
                    root.getStr("priorTraceId"),
                    priorFrozen,
                    root.getStr("priorBillingSnapshotJson"),
                    root.getStr("priorBillingSnapshotRefJson"),
                    root.getStr("priorBillingSnapshotStage"),
                    root.getStr("resumeTraceId"),
                    taskState,
                    root.getStr("dispatchMode"),
                    root.getLong("dispatchIntentMillis"),
                    resumeStateFromSnapshotStage(snapshotStage, root.getStr("rollbackState")));
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.99", taskId), e);
            return null;
        }
    }

    private String serializeResumeBillingContext(ResumeBillingContext context) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("priorBillingStatus", context.priorBillingStatus());
        root.put("priorTraceId", context.priorTraceId());
        root.put("priorFrozenAmount", context.priorFrozenAmount());
        root.put("priorBillingSnapshotJson", context.priorBillingSnapshotJson());
        root.put("priorBillingSnapshotRefJson", context.priorBillingSnapshotRefJson());
        root.put("priorBillingSnapshotStage", context.priorBillingSnapshotStage());
        root.put("resumeTraceId", context.resumeTraceId());
        root.put("dispatchMode", context.dispatchMode());
        root.put("dispatchIntentMillis", context.dispatchIntentMillis());
        root.put("rollbackState", context.rollbackState());
        ResumeTaskState taskState = context.resumeTaskState();
        if (taskState != null) {
            Map<String, Object> taskStateJson = new LinkedHashMap<>();
            taskStateJson.put("status", taskState.status());
            taskStateJson.put("errorMessage", taskState.errorMessage());
            taskStateJson.put("remark", taskState.remark());
            taskStateJson.put("inputSnapshot", taskState.inputSnapshot());
            taskStateJson.put("totalCount", taskState.totalCount());
            root.put("resumeTaskState", taskStateJson);
        }
        return JSONUtil.toJsonStr(root);
    }

    private void deleteResumeRollbackContextIfMatch(Long taskId, String resumeTraceId) {
        transactionTemplate.executeWithoutResult(status -> {
            selectTaskForUpdate(taskId);
            ResumeBillingContext persisted = loadResumeRollbackContext(taskId);
            if (persisted != null && Objects.equals(resumeTraceId, persisted.resumeTraceId())) {
                deleteAllResumeRollbackContexts(taskId);
            }
        });
    }

    private void deleteAllResumeRollbackContexts(Long taskId) {
        for (String stage : RESUME_SNAPSHOT_STAGES) {
            billingSnapshotService.deleteSnapshot(taskId, stage);
        }
    }

    private String resumeSnapshotStage(String rollbackState) {
        return switch (rollbackState) {
            case RESUME_ROLLBACK_STATE_PREPARED -> SNAPSHOT_STAGE_RESUME_PREPARED;
            case RESUME_ROLLBACK_STATE_FUNDS_FROZEN -> SNAPSHOT_STAGE_RESUME_FUNDS_FROZEN;
            case RESUME_ROLLBACK_STATE_DISPATCH_INTENT -> SNAPSHOT_STAGE_RESUME_DISPATCH_INTENT;
            case RESUME_ROLLBACK_STATE_DISPATCH_CONFIRMED -> SNAPSHOT_STAGE_RESUME_DISPATCH_CONFIRMED;
            case RESUME_ROLLBACK_STATE_REQUIRED -> SNAPSHOT_STAGE_RESUME_ROLLBACK_REQUIRED;
            default -> null;
        };
    }

    private String resumeStateFromSnapshotStage(String snapshotStage, String fallbackState) {
        return switch (snapshotStage) {
            case SNAPSHOT_STAGE_RESUME_PREPARED -> RESUME_ROLLBACK_STATE_PREPARED;
            case SNAPSHOT_STAGE_RESUME_FUNDS_FROZEN -> RESUME_ROLLBACK_STATE_FUNDS_FROZEN;
            case SNAPSHOT_STAGE_RESUME_DISPATCH_INTENT -> RESUME_ROLLBACK_STATE_DISPATCH_INTENT;
            case SNAPSHOT_STAGE_RESUME_DISPATCH_CONFIRMED -> RESUME_ROLLBACK_STATE_DISPATCH_CONFIRMED;
            case SNAPSHOT_STAGE_RESUME_ROLLBACK_REQUIRED -> RESUME_ROLLBACK_STATE_REQUIRED;
            default -> fallbackState;
        };
    }

    private void assertResumeContextReadyForNewCycle(RightHandExtractTask task) {
        ResumeBillingContext persisted = loadResumeRollbackContext(task.getId());
        if (persisted == null) {
            return;
        }
        if (!Objects.equals(persisted.resumeTraceId(), task.getBillingTraceId())) {
            deleteResumeRollbackContextIfMatch(task.getId(), persisted.resumeTraceId());
            return;
        }
        boolean completedDispatchCycle = RESUME_ROLLBACK_STATE_DISPATCH_INTENT.equals(persisted.rollbackState())
                || RESUME_ROLLBACK_STATE_DISPATCH_CONFIRMED.equals(persisted.rollbackState());
        boolean billingTerminal = ExtractBillingStatus.SUCCESS.name().equals(task.getBillingStatus())
                || ExtractBillingStatus.FAILED.name().equals(task.getBillingStatus());
        if (completedDispatchCycle && billingTerminal) {
            deleteResumeRollbackContextIfMatch(task.getId(), persisted.resumeTraceId());
            return;
        }
        log.info(Messages.get(
                "log.application_core.rps.service.impl.extract_billing_service_impl.100",
                task.getId(),
                persisted.rollbackState()));
        throw new ServiceException(
                Messages.get("error.application_core.rps.service.impl.extract_billing_service_impl.1"));
    }

    private void clearResumeContextAfterTerminal(Long taskId, String billingTraceId) {
        try {
            ResumeBillingContext persisted = loadResumeRollbackContext(taskId);
            if (persisted == null || !Objects.equals(billingTraceId, persisted.resumeTraceId())) {
                return;
            }
            if (!RESUME_ROLLBACK_STATE_REQUIRED.equals(persisted.rollbackState())) {
                deleteResumeRollbackContextIfMatch(taskId, billingTraceId);
            }
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.service.impl.extract_billing_service_impl.101", taskId), e);
        }
    }

    private String buildRestoredSnapshotRefJson(String snapshotStage, String snapshotJson) {
        return StrUtil.isBlank(snapshotStage) || StrUtil.isBlank(snapshotJson)
                ? null
                : buildSnapshotRefJson(snapshotStage);
    }

    private String buildSnapshotRefJson(String snapshotStage) {
        Map<String, Object> ref = new LinkedHashMap<>();
        ref.put("snapshotTable", "right_hand_extract_task_billing_snapshot");
        ref.put("snapshotStage", snapshotStage);
        return JSONUtil.toJsonStr(ref);
    }

    private boolean isSnapshotRefJson(String snapshotJson) {
        if (StrUtil.isBlank(snapshotJson)) {
            return false;
        }
        try {
            JSONObject json = JSONUtil.parseObj(snapshotJson);
            return json.containsKey("snapshotTable") || json.containsKey("snapshotStage");
        } catch (Exception e) {
            return false;
        }
    }

    private String resolveSnapshotStage(String snapshotJson) {
        if (StrUtil.isBlank(snapshotJson)) {
            return null;
        }
        try {
            JSONObject json = JSONUtil.parseObj(snapshotJson);
            String snapshotTable = json.getStr("snapshotTable");
            String snapshotStage = json.getStr("snapshotStage");
            if (!"right_hand_extract_task_billing_snapshot".equals(snapshotTable)) {
                return null;
            }
            if (SNAPSHOT_STAGE_FROZEN.equals(snapshotStage) || SNAPSHOT_STAGE_SETTLED.equals(snapshotStage)) {
                return snapshotStage;
            }
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    private void logTextExtractSettleSummary(
            Long taskId,
            Long userId,
            BigDecimal preHoldAmount,
            BigDecimal actualAmount,
            Map<String, Object> usageData,
            BillingSnapshot snapshot) {
        if (snapshot == null || !"TEXT".equalsIgnoreCase(snapshot.getModelType())) {
            return;
        }
        Object promptTokens = usageData == null ? null : usageData.get("prompt_tokens");
        Object completionTokens = usageData == null ? null : usageData.get("completion_tokens");
        Object inputTokens = usageData == null ? null : usageData.get("input_tokens");
        Object outputTokens = usageData == null ? null : usageData.get("output_tokens");
        Object totalTokens = usageData == null ? null : usageData.get("total_tokens");
        if (totalTokens == null) {
            totalTokens = sumTokensSafely(
                    promptTokens != null ? promptTokens : inputTokens,
                    completionTokens != null ? completionTokens : outputTokens);
        }
        BigDecimal refundAmount = preHoldAmount.subtract(actualAmount).max(BigDecimal.ZERO);
        log.info(Messages.get(
                "log.application_core.rps.service.impl.extract_billing_service_impl.102",
                taskId,
                userId,
                snapshot.getModelName(),
                snapshot.getBillingMode(),
                snapshot.getSkuCode(),
                snapshot.getSkuName(),
                resolveUsageSource(usageData)));
        log.info(Messages.get(
                "log.application_core.rps.service.impl.extract_billing_service_impl.103",
                taskId,
                promptTokens != null ? promptTokens : inputTokens,
                completionTokens != null ? completionTokens : outputTokens,
                inputTokens,
                outputTokens,
                totalTokens,
                snapshot.getActualInputTokens(),
                snapshot.getActualOutputTokens()));
        log.info(Messages.get(
                "log.application_core.rps.service.impl.extract_billing_service_impl.104",
                taskId,
                snapshot.getInputPricePerMillion(),
                snapshot.getOutputPricePerMillion(),
                snapshot.getBaseAmount(),
                snapshot.getModelBillingMultiplier(),
                snapshot.getGlobalBillingMultiplier(),
                snapshot.getFinalBillingMultiplier()));
        log.info(Messages.get(
                "log.application_core.rps.service.impl.extract_billing_service_impl.105",
                taskId,
                preHoldAmount,
                actualAmount,
                refundAmount));
    }

    private void logTextExtractRefundSummary(
            Long taskId, Long userId, BigDecimal preHoldAmount, BigDecimal actualAmount, BigDecimal refundAmount) {
        log.info(Messages.get(
                "log.application_core.rps.service.impl.extract_billing_service_impl.106",
                taskId,
                userId,
                refundAmount,
                preHoldAmount,
                actualAmount));
    }

    private String resolveUsageSource(Map<String, Object> usageData) {
        if (usageData == null || usageData.isEmpty()) {
            return "EMPTY";
        }
        if (usageData.get("input_tokens") != null
                || usageData.get("output_tokens") != null
                || usageData.get("prompt_tokens") != null
                || usageData.get("completion_tokens") != null) {
            return "PROVIDER_REAL_USAGE";
        }
        if (usageData.get("input_tokens_estimate") != null || usageData.get("output_tokens_estimate") != null) {
            return "TOKEN_ESTIMATE";
        }
        if (usageData.get("total_chars_estimate") != null || usageData.get("output_chars_estimate") != null) {
            return "CHAR_ESTIMATE";
        }
        return "UNKNOWN";
    }

    private static Long sumTokensSafely(Object inputLike, Object outputLike) {
        Long a = toLongOrNull(inputLike);
        Long b = toLongOrNull(outputLike);
        if (a == null && b == null) {
            return null;
        }
        return (a == null ? 0L : a) + (b == null ? 0L : b);
    }

    private static Long toLongOrNull(Object v) {
        if (v == null) {
            return null;
        }
        if (v instanceof Number) {
            return ((Number) v).longValue();
        }
        try {
            return Long.parseLong(v.toString().trim());
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public int retryPartialExtraCharges(int batchSize) {
        LambdaQueryWrapper<RightHandExtractTask> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandExtractTask::getBillingStatus, ExtractBillingStatus.PARTIAL_SUCCESS.name());
        wrapper.select(
                RightHandExtractTask::getId,
                RightHandExtractTask::getUserId,
                RightHandExtractTask::getBillingTraceId,
                RightHandExtractTask::getFrozenAmount,
                RightHandExtractTask::getActualCost);
        wrapper.last("LIMIT " + batchSize);
        List<RightHandExtractTask> tasks = extractTaskService.list(wrapper);

        int processed = 0;
        for (RightHandExtractTask task : tasks) {
            try {
                boolean ok = retryPartialForExtractTask(task);
                if (ok) {
                    processed++;
                }
            } catch (Exception e) {
                log.error(
                        Messages.get(
                                "log.application_core.rps.service.impl.extract_billing_service_impl.107", task.getId()),
                        e);
            }
        }
        if (processed > 0) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.108", tasks.size(), processed));
        }
        return processed;
    }

    private boolean retryPartialForExtractTask(RightHandExtractTask task) {
        String snapshotJson = getBillingSnapshotJson(task, SNAPSHOT_STAGE_SETTLED);
        if (StrUtil.isBlank(snapshotJson)) {
            snapshotJson = getBillingSnapshotJson(task, SNAPSHOT_STAGE_FROZEN);
        }
        if (snapshotJson == null) {
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.109", task.getId()));
            return false;
        }
        BillingSnapshot snapshot = JSONUtil.toBean(snapshotJson, BillingSnapshot.class);
        if (snapshot.getExtraChargeRequired() == null
                || snapshot.getExtraChargeRequired().compareTo(BigDecimal.ZERO) <= 0) {
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.110", task.getId()));
            return false;
        }
        BigDecimal extraRequired = snapshot.getExtraChargeRequired();

        BigDecimal totalCharged = accountUpdateService.settleExtraCharge(
                task.getUserId(), extraRequired, task.getBillingTraceId(), "settle_extra", "提取TOKEN追补");
        boolean fullyCharged = totalCharged.compareTo(extraRequired) >= 0;
        BigDecimal preHold = task.getFrozenAmount() != null ? task.getFrozenAmount() : BigDecimal.ZERO;
        BigDecimal finalSettled = preHold.add(totalCharged);

        String updatedSnapshotJson =
                appendExtraChargeAudit(snapshotJson, extraRequired, totalCharged, !fullyCharged, finalSettled);
        saveBillingSnapshot(task.getId(), SNAPSHOT_STAGE_SETTLED, updatedSnapshotJson);

        String targetStatus =
                fullyCharged ? ExtractBillingStatus.SUCCESS.name() : ExtractBillingStatus.PARTIAL_SUCCESS.name();
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, task.getId());
        update.eq(RightHandExtractTask::getUserId, task.getUserId());
        appendNullableEquals(update, RightHandExtractTask::getBillingTraceId, task.getBillingTraceId());
        update.eq(RightHandExtractTask::getBillingStatus, ExtractBillingStatus.PARTIAL_SUCCESS.name());
        update.set(RightHandExtractTask::getBillingStatus, targetStatus);
        update.set(RightHandExtractTask::getActualCost, finalSettled);
        update.set(RightHandExtractTask::getBillingSnapshotJson, buildSnapshotRefJson(SNAPSHOT_STAGE_SETTLED));
        int rows = extractTaskService.getBaseMapper().update(null, update);

        if (rows > 0) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.extract_billing_service_impl.111",
                    task.getId(),
                    task.getUserId(),
                    extraRequired,
                    totalCharged,
                    fullyCharged,
                    finalSettled));
        }
        return rows > 0;
    }
}
