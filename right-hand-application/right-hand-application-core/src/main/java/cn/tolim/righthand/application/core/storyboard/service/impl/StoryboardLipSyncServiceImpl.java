package cn.tolim.righthand.application.core.storyboard.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.billing.dto.BillingCalcResult;
import cn.tolim.righthand.application.core.billing.service.BillingPreHoldCalculationService;
import cn.tolim.righthand.application.core.billing.service.BillingQuoteAssembler;
import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.common.error.ErrorNormalizer;
import cn.tolim.righthand.application.core.common.error.TaskErrorPresentation;
import cn.tolim.righthand.application.core.common.error.TaskErrorResult;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.enums.CreationStepEnum;
import cn.tolim.righthand.application.core.enums.GenTypeEnum;
import cn.tolim.righthand.application.core.media.dto.MediaTaskResponse;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.PreparedMediaBillingInput;
import cn.tolim.righthand.application.core.media.dto.ReferenceAudioInput;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.enums.MediaType;
import cn.tolim.righthand.application.core.media.service.AudioSilencePaddingService;
import cn.tolim.righthand.application.core.media.service.IMediaGenerationService;
import cn.tolim.righthand.application.core.media.service.MediaBillingQuotePreparer;
import cn.tolim.righthand.application.core.media.util.WavAudioSupport;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiVoiceLibrary;
import cn.tolim.righthand.application.core.platform.domain.RightHandAudioRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropScene;
import cn.tolim.righthand.application.core.platform.domain.RightHandRoleVoiceBinding;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiVoiceLibraryService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAudioRecordService;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskService;
import cn.tolim.righthand.application.core.platform.service.IRightHandGenRecordService;
import cn.tolim.righthand.application.core.platform.service.IRightHandMediaTaskService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRoleVoiceBindingService;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardService;
import cn.tolim.righthand.application.core.rps.dto.AssetExtractTaskVO;
import cn.tolim.righthand.application.core.rps.queue.BatchParentSubmissionGuard;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskExecutionRejectedException;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskLogicalType;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskSlotReservation;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskSlotService;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardAudioReferenceResolver;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardAudioReferenceResolver.DialogueSegment;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardImageReferenceResolver;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardPromptAudioReferenceResolver;
import cn.tolim.righthand.application.core.rps.service.IAssetExtractService;
import cn.tolim.righthand.application.core.rps.sse.AssetExtractSseManager;
import cn.tolim.righthand.application.core.step.service.ICreationStepService;
import cn.tolim.righthand.application.core.storyboard.dto.GenerateAudioRequest;
import cn.tolim.righthand.application.core.storyboard.dto.LipSyncRequest;
import cn.tolim.righthand.application.core.storyboard.dto.SetFinalSelectionRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardLipSyncBatchRequest;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardLipSyncService;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardWorkbenchService;
import cn.tolim.righthand.application.core.storyboard.vo.AudioTaskVO;
import cn.tolim.righthand.application.core.voice.util.DialogueTextSanitizer;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class StoryboardLipSyncServiceImpl implements IStoryboardLipSyncService {

    private static final String TASK_TYPE_LIP_SYNC_BATCH = "storyboard_lip_sync_generate";

    private static final String TASK_TYPE_LIP_SYNC_SINGLE = "storyboard_lip_sync_single";

    private static final String TASK_STATUS_PENDING = "PENDING";
    private static final String TASK_STATUS_PROCESSING = "PROCESSING";
    private static final String TASK_STATUS_SUCCEEDED = "SUCCEEDED";
    private static final String TASK_STATUS_FAILED = "FAILED";
    private static final String TASK_STATUS_PARTIAL_FAILED = "PARTIAL_FAILED";
    private static final String TASK_STATUS_CANCELLED = "CANCELLED";

    private static final int AUDIO_SOURCE_UPLOADED = 2;

    private static final String BILLING_STATUS_SUCCESS = "SUCCESS";

    private static final int MAX_BATCH_SIZE = 50;

    private static final int PROGRESS_DUB_BASE = 5;
    private static final int PROGRESS_DUB_SPAN = 55;
    private static final int PROGRESS_LIP_SYNC_BASE = 60;
    private static final int PROGRESS_LIP_SYNC_SPAN = 40;

    private static final String STEP_ID_DUB = "dub";

    private static final String STEP_ID_LIP_SYNC = "lipSync";

    private static final String STEP_TITLE_DUB = "配音生成";

    private static final String STEP_TITLE_LIP_SYNC = "对口型合成";

    private static final int STEP_TOTAL = 2;

    private static final String RECORD_TYPE_VIDEO = "video";

    private static final int LIP_SYNC_ENABLED = 1;

    private static final String BIZ_TASK_TYPE_LIP_SYNC = "lip_sync_record";

    private static final String CAPABILITY_LIP_SYNC = "lipSync";
    private static final String FUNC_LIP_SYNC = "storyboard_lip_sync";
    private static final String LIP_SYNC_CAPABILITY_CODE = "lip_sync";

    private static final String MODEL_TYPE_VIDEO = "video";

    private static final String LIP_SYNC_TASK_PROMPT = "分镜对口型合成";

    private static final String OPTIONS_KEY_VIDEO_URL = "video_url";

    private static final String OPTIONS_KEY_AUDIO_URL = "audio_url";

    private static final int LIP_SYNC_BILLING_GRANULARITY_SECONDS = 5;

    private static final int LIP_SYNC_PAD_THRESHOLD_MS = 200;

    private static final double MS_PER_SECOND = 1000.0;

    private static final String DEL_FLAG_NORMAL = "0";

    private static final String STATUS_NORMAL = "0";

    private static final String LIP_SYNC_RUNNING_PREFIX = "storyboard:lip_sync:running:";

    private static final long LIP_SYNC_RUNNING_TTL_SECONDS = 6L * 60L * 60L;

    private static final String RUNNING_HOLDER_TASK_PREFIX = "task:";

    private static final String RUNNING_HOLDER_PENDING_PREFIX = "pending:";

    private static final String WORKFLOW_DUB_SUBMITTING = "DUB_SUBMITTING";

    private static final String WORKFLOW_DUB_PROCESSING = "DUB_PROCESSING";

    private static final String WORKFLOW_VIDEO_SUBMITTING = "VIDEO_SUBMITTING";

    private static final String WORKFLOW_VIDEO_PROCESSING = "VIDEO_PROCESSING";

    private static final String WORKFLOW_FINALIZING = "FINALIZING";

    private static final String WORKFLOW_LOCK_PREFIX = "storyboard:lip_sync:workflow:";

    private static final long WORKFLOW_LOCK_WAIT_SECONDS = 5L;
    private static final long WORKFLOW_LOCK_LEASE_SECONDS = 30L;

    private static final String ASSET_TYPE_CHARACTER = "character";

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Resource
    private IRightHandStoryboardService rightHandStoryboardService;

    @Resource
    private IRightHandExtractTaskService extractTaskService;

    @Resource
    private IRightHandAudioRecordService rightHandAudioRecordService;

    @Resource
    private IRightHandGenRecordService rightHandGenRecordService;

    @Resource
    private IRightHandMediaTaskService mediaTaskService;

    @Resource
    private IRightHandRolePropSceneService rpsService;

    @Resource
    private IRightHandRoleVoiceBindingService roleVoiceBindingService;

    @Resource
    private IRightHandAiVoiceLibraryService rightHandAiVoiceLibraryService;

    @Resource
    private IRightHandAiModelService rightHandAiModelService;

    @Resource
    private cn.tolim.righthand.application.core.heart.HeartModelCapabilityHydrator modelCapabilities;

    @Resource
    private cn.tolim.righthand.application.core.platform.service.IRightHandAiModelFuncConfigService modelFunctions;

    @Resource
    private cn.tolim.righthand.application.core.model.definition.ModelBusinessBindingService modelBusinessBindings;

    @Resource
    private cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService modelProviders;

    @Resource
    private IStoryboardWorkbenchService storyboardWorkbenchService;

    @Resource
    private ICreationStepService creationStepService;

    @Resource
    private StoryboardAudioReferenceResolver audioReferenceResolver;

    @Resource
    private StoryboardPromptAudioReferenceResolver promptAudioReferenceResolver;

    @Resource
    private AssetExtractSseManager sseManager;

    @Resource
    private IMediaGenerationService mediaGenerationService;

    @Resource
    private MediaBillingQuotePreparer mediaBillingQuotePreparer;

    @Resource
    private BillingPreHoldCalculationService billingPreHoldCalculationService;

    @Resource
    private BillingQuoteAssembler billingQuoteAssembler;

    @Resource
    private AudioSilencePaddingService audioSilencePaddingService;

    @Resource
    private MediaUrlResolver mediaUrlResolver;

    @Resource
    private IAssetExtractService assetExtractService;

    @Resource
    private BatchTaskSlotService batchTaskSlotService;

    @Resource
    private BatchParentSubmissionGuard batchParentSubmissionGuard;

    @Resource
    private ThreadPoolTaskExecutor threadPoolTaskExecutor;

    @Resource
    private RedisCache redisCache;

    @Resource
    private RedissonClient redissonClient;

    private enum LipSyncMode {
        SINGLE(TASK_TYPE_LIP_SYNC_SINGLE, false),

        BATCH(TASK_TYPE_LIP_SYNC_BATCH, true);

        private final String taskType;

        private final boolean autoSelect;

        LipSyncMode(String taskType, boolean autoSelect) {
            this.taskType = taskType;
            this.autoSelect = autoSelect;
        }

        String taskType() {
            return taskType;
        }

        String sseStage() {
            return taskType;
        }

        boolean autoSelect() {
            return autoSelect;
        }
    }

    private record LipSyncTtsParams(
            Long voiceLibraryId,
            Long voiceModelId,
            String timbreCode,
            String emotion,
            Integer emotionScale,
            Integer speechRate,
            Integer loudnessRate,
            Integer pitch) {

        boolean hasFallbackVoice() {
            return Objects.nonNull(voiceLibraryId) || (Objects.nonNull(voiceModelId) && StrUtil.isNotBlank(timbreCode));
        }
    }

    private static final class ItemContext {
        Long storyboardId;
        Long sourceVideoRecordId;
        List<String> speakerRoles;
        Long voiceLibraryId;
        Long audioRecordId;
        Long audioMediaTaskId;
        String audioUrl;
        Integer audioDurationMs;
        Long lipSyncMediaTaskId;
        String workflowStage;
        Long lipSyncVideoRecordId;
        String lipSyncVideoUrl;
        String status;
        String errorMessage;
        String errorDetailJson;

        boolean finished() {
            return Objects.nonNull(status);
        }
    }

    @Override
    public BillingQuoteVO quoteLipSync(LipSyncRequest request, Long userId) {
        return quoteLipSyncPlan("STORYBOARD_LIP_SYNC", prepareSingleLipSyncBillingPlan(request, userId), userId);
    }

    @Override
    public BillingQuoteVO quoteBatchLipSync(StoryboardLipSyncBatchRequest request, Long userId) {
        return quoteLipSyncPlan("STORYBOARD_LIP_SYNC_BATCH", prepareBatchLipSyncBillingPlan(request, userId), userId);
    }

    private BillingQuoteVO quoteLipSyncPlan(String quoteType, LipSyncBillingPlan plan, Long userId) {
        List<BillingQuoteVO> items = new ArrayList<>();
        for (RightHandStoryboard storyboard : plan.targets()) {
            Long boundVoice = plan.voiceByStoryboardId().get(storyboard.getId());
            if (plan.recording() == null) {
                items.add(storyboardWorkbenchService.quoteAudio(
                        buildLipSyncAudioRequest(storyboard, boundVoice, plan.tts()), userId));
            }
            items.add(quoteLipSyncVideo(
                    storyboard,
                    plan.sourceVideoByStoryboardId().get(storyboard.getId()),
                    plan.lipSyncModel(),
                    plan.recording(),
                    userId));
        }
        return billingQuoteAssembler.aggregate(quoteType, items);
    }

    private BillingQuoteVO quoteLipSyncVideo(
            RightHandStoryboard storyboard,
            RightHandGenRecord videoRecord,
            RightHandAiModel lipSyncModel,
            ReferenceAudioInput recording,
            Long userId) {
        MediaVideoGenerateRequest request = new MediaVideoGenerateRequest();
        request.setUserId(userId);
        request.setProjectId(storyboard.getProjectId());
        request.setEpisodeId(storyboard.getEpisodeId());
        request.setModelName(lipSyncModel.getModelCode());
        if (lipSyncPool() != null) {
            request.setBusinessFuncCode(FUNC_LIP_SYNC);
            request.setCapabilityCode(LIP_SYNC_CAPABILITY_CODE);
        }
        request.setPrompt(LIP_SYNC_TASK_PROMPT);
        request.setDurationSeconds(
                resolveLipSyncDurationSeconds(videoRecord, recording == null ? null : recording.getDurationMs()));
        Map<String, Object> options = new LinkedHashMap<>();
        options.put(OPTIONS_KEY_VIDEO_URL, mediaUrlResolver.toFullUrl(videoRecord.getFileUrl()));
        options.put(OPTIONS_KEY_AUDIO_URL, recording == null ? "quote://pending-audio" : recording.getSampleUrl());
        request.setOptions(options);

        PreparedMediaBillingInput prepared = mediaBillingQuotePreparer.prepareVideoBilling(request);
        BillingCalcResult result =
                billingPreHoldCalculationService.calculate(prepared.modelConfig(), prepared.billingInput());
        if (result == null || !result.isMatched()) {
            throw new ServiceException(
                    result == null
                            ? Messages.get("error.application_core.billing.service.impl.billing_facade_service_impl.4")
                            : result.getErrorMessage());
        }
        BillingQuoteVO quote =
                billingQuoteAssembler.single("STORYBOARD_LIP_SYNC_VIDEO", prepared.modelConfig(), result, 1);
        if (!Boolean.TRUE.equals(quote.getIsFree())) {
            quote.setEstimated(Boolean.TRUE);
            quote.setDetermined(Boolean.FALSE);
            quote.setDisplayText(
                    "预扣约 " + quote.getPreHoldAmount().stripTrailingZeros().toPlainString() + " Credits");
        }
        return quote;
    }

    private LipSyncBillingPlan prepareSingleLipSyncBillingPlan(LipSyncRequest request, Long userId) {
        if (request == null || userId == null) {
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        RightHandStoryboard storyboard = getStoryboardWithOwnerCheck(request.getStoryboardId(), userId);
        creationStepService.checkStepUnlocked(
                storyboard.getProjectId(), storyboard.getEpisodeId(), userId, CreationStepEnum.AUDIO.getValue());
        if (request.getReferenceAudioId() != null) {
            ReferenceAudioInput recording = promptAudioReferenceResolver
                    .resolve(
                            "",
                            storyboard.getProjectId(),
                            storyboard.getEpisodeId(),
                            userId,
                            List.of(),
                            List.of(request.getReferenceAudioId()))
                    .getAudioReferences()
                    .stream()
                    .findFirst()
                    .orElseThrow(() -> new ServiceException(Messages.get(
                            "error.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.1")));
            validateSingleSpeaker(storyboard);
            return new LipSyncBillingPlan(
                    List.of(storyboard),
                    Map.of(),
                    Map.of(storyboard.getId(), loadStoryboardVideo(storyboard, userId)),
                    toTtsParams(request),
                    resolveLipSyncModel(),
                    recording);
        }

        assertFallbackVoicePaired(request.getVoiceLibraryId(), request.getVoiceModelId(), request.getTimbreCode());
        if (StrUtil.isBlank(DialogueTextSanitizer.sanitize(storyboard.getDialogueText()))) {
            throw new ServiceException(
                    Messages.get("error.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.2"));
        }
        RightHandGenRecord videoRecord = loadStoryboardVideo(storyboard, userId);
        List<RightHandStoryboard> targets = List.of(storyboard);
        LipSyncTtsParams tts = toTtsParams(request);
        Map<Long, Long> voices =
                resolveVoiceBindings(targets, storyboard.getProjectId(), storyboard.getEpisodeId(), userId);
        if (!voices.containsKey(storyboard.getId()) && !tts.hasFallbackVoice()) {
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.3"));
        }
        validateVoicesUsable(voices, tts.voiceLibraryId(), tts.voiceModelId());
        validateSingleSpeaker(storyboard);
        return new LipSyncBillingPlan(
                targets, Map.copyOf(voices), Map.of(storyboard.getId(), videoRecord), tts, resolveLipSyncModel(), null);
    }

    private LipSyncBillingPlan prepareBatchLipSyncBillingPlan(StoryboardLipSyncBatchRequest request, Long userId) {
        if (request == null || request.getProjectId() == null || request.getEpisodeId() == null || userId == null) {
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        Long projectId = request.getProjectId();
        Long episodeId = request.getEpisodeId();
        assertFallbackVoicePaired(request.getVoiceLibraryId(), request.getVoiceModelId(), request.getTimbreCode());
        creationStepService.checkStepUnlocked(projectId, episodeId, userId, CreationStepEnum.AUDIO.getValue());
        List<RightHandStoryboard> targets =
                loadDialogueStoryboards(projectId, episodeId, request.getStoryboardIds(), userId);
        if (CollectionUtil.isEmpty(targets)) {
            throw new ServiceException(
                    Messages.get("error.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.3"));
        }
        if (!Boolean.TRUE.equals(request.getOverwrite())) {
            Set<Long> completed = loadLipSyncedStoryboardIds(targets, userId);
            targets = targets.stream()
                    .filter(item -> !completed.contains(item.getId()))
                    .toList();
            if (targets.isEmpty()) {
                throw new ServiceException(Messages.get(
                        "error.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.4"));
            }
        }
        if (targets.size() > MAX_BATCH_SIZE) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.16"));
        }
        Map<Long, RightHandGenRecord> videos = loadAndValidateFinalVideos(targets, userId);
        Map<Long, Long> voices = resolveVoiceBindings(targets, projectId, episodeId, userId);
        LipSyncTtsParams tts = toTtsParams(request);
        boolean hasFallback = tts.hasFallbackVoice();
        boolean missingVoice = targets.stream().map(RightHandStoryboard::getId).anyMatch(id -> !voices.containsKey(id));
        if (!hasFallback && missingVoice) {
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.3"));
        }
        validateVoicesUsable(voices, tts.voiceLibraryId(), tts.voiceModelId());
        targets.forEach(this::validateSingleSpeaker);
        return new LipSyncBillingPlan(
                List.copyOf(targets), Map.copyOf(voices), Map.copyOf(videos), tts, resolveLipSyncModel(), null);
    }

    private record LipSyncBillingPlan(
            List<RightHandStoryboard> targets,
            Map<Long, Long> voiceByStoryboardId,
            Map<Long, RightHandGenRecord> sourceVideoByStoryboardId,
            LipSyncTtsParams tts,
            RightHandAiModel lipSyncModel,
            ReferenceAudioInput recording) {}

    @Override
    public AssetExtractTaskVO lipSync(LipSyncRequest request, Long userId) {
        LipSyncBillingPlan plan = prepareSingleLipSyncBillingPlan(request, userId);
        RightHandStoryboard storyboard = plan.targets().get(0);
        RightHandGenRecord videoRecord = plan.sourceVideoByStoryboardId().get(storyboard.getId());
        List<RightHandStoryboard> targets = plan.targets();
        LipSyncTtsParams tts = plan.tts();
        Map<Long, Long> voiceByStoryboardId = plan.voiceByStoryboardId();
        RightHandAiModel lipSyncModel = plan.lipSyncModel();

        String pendingHolder = RUNNING_HOLDER_PENDING_PREFIX + IdUtil.fastSimpleUUID();
        if (!tryMarkStoryboardRunning(storyboard.getId(), pendingHolder)) {
            AssetExtractTaskVO reconnect = resolveRunningTaskForReconnect(storyboard.getId(), userId);
            if (Objects.nonNull(reconnect)) {
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.1",
                        reconnect.getTaskId(),
                        storyboard.getId()));
                return reconnect;
            }
            if (!tryMarkStoryboardRunning(storyboard.getId(), pendingHolder)) {
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.2",
                        storyboard.getId()));
                throw new ServiceException(Messages.get(
                        "error.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.5"));
            }
        }

        Long taskId = null;
        try {
            assertNoRunningLipSync(storyboard.getId(), userId);

            Map<Long, RightHandGenRecord> sourceVideoByStoryboardId = new HashMap<>();
            sourceVideoByStoryboardId.put(storyboard.getId(), videoRecord);

            taskId = createParentTask(
                    LipSyncMode.SINGLE,
                    storyboard.getProjectId(),
                    storyboard.getEpisodeId(),
                    userId,
                    lipSyncModel,
                    targets,
                    tts,
                    false,
                    voiceByStoryboardId,
                    sourceVideoByStoryboardId,
                    null);
            bindStoryboardRunningToTask(storyboard.getId(), taskId);

            Long dispatchTaskId = taskId;
            threadPoolTaskExecutor.execute(() -> executeLipSync(
                    dispatchTaskId,
                    LipSyncMode.SINGLE,
                    tts,
                    targets,
                    voiceByStoryboardId,
                    sourceVideoByStoryboardId,
                    plan.recording(),
                    userId));
        } catch (ServiceException se) {
            releaseStoryboardRunning(storyboard.getId(), taskId, pendingHolder);
            if (Objects.nonNull(taskId)) {
                failTask(
                        taskId,
                        TaskErrorPresentation.toUserMessage(
                                StrUtil.blankToDefault(se.getDetailMessage(), se.getMessage()),
                                Messages.get(
                                        "error.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.13")));
            }
            throw se;
        } catch (Exception ex) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.3",
                            storyboard.getId(),
                            taskId),
                    ex);
            releaseStoryboardRunning(storyboard.getId(), taskId, pendingHolder);
            if (Objects.nonNull(taskId)) {
                failTask(taskId, Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
            }
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
        }

        log.info(Messages.get(
                "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.4",
                taskId,
                storyboard.getId()));
        return AssetExtractTaskVO.builder()
                .taskId(taskId)
                .status(TASK_STATUS_PENDING)
                .totalCount(targets.size())
                .build();
    }

    private LipSyncTtsParams toTtsParams(LipSyncRequest request) {
        return new LipSyncTtsParams(
                request.getVoiceLibraryId(),
                request.getVoiceModelId(),
                request.getTimbreCode(),
                request.getEmotion(),
                request.getEmotionScale(),
                request.getSpeechRate(),
                request.getLoudnessRate(),
                request.getPitch());
    }

    private LipSyncTtsParams toTtsParams(StoryboardLipSyncBatchRequest request) {
        return new LipSyncTtsParams(
                request.getVoiceLibraryId(),
                request.getVoiceModelId(),
                request.getTimbreCode(),
                request.getEmotion(),
                request.getEmotionScale(),
                request.getSpeechRate(),
                request.getLoudnessRate(),
                request.getPitch());
    }

    private boolean tryMarkStoryboardRunning(Long storyboardId, String holder) {
        try {
            Boolean ok = redisCache
                    .redisTemplate
                    .opsForValue()
                    .setIfAbsent(
                            LIP_SYNC_RUNNING_PREFIX + storyboardId,
                            holder,
                            LIP_SYNC_RUNNING_TTL_SECONDS,
                            TimeUnit.SECONDS);
            return Boolean.TRUE.equals(ok);
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.2",
                            storyboardId),
                    e);
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
        }
    }

    private boolean acquireStoryboardRunning(Long storyboardId, Long taskId) {
        String holder = RUNNING_HOLDER_TASK_PREFIX + taskId;
        if (tryMarkStoryboardRunning(storyboardId, holder)) {
            return true;
        }
        String currentHolder = getStoryboardRunningHolder(storyboardId);
        if (Objects.equals(holder, currentHolder)) {
            return true;
        }
        if (StrUtil.isBlank(currentHolder) || !currentHolder.startsWith(RUNNING_HOLDER_TASK_PREFIX)) {
            return false;
        }
        Long holderTaskId;
        try {
            holderTaskId = Long.valueOf(currentHolder.substring(RUNNING_HOLDER_TASK_PREFIX.length()));
        } catch (NumberFormatException ex) {
            return false;
        }
        RightHandExtractTask holderTask = extractTaskService.getOne(
                Wrappers.<RightHandExtractTask>lambdaQuery()
                        .select(RightHandExtractTask::getId, RightHandExtractTask::getStatus)
                        .eq(RightHandExtractTask::getId, holderTaskId)
                        .eq(RightHandExtractTask::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1"),
                false);
        if (holderTask != null
                && (TASK_STATUS_PENDING.equals(holderTask.getStatus())
                        || TASK_STATUS_PROCESSING.equals(holderTask.getStatus()))) {
            return false;
        }
        releaseStoryboardRunningByHolder(storyboardId, currentHolder);
        return tryMarkStoryboardRunning(storyboardId, holder);
    }

    private String getStoryboardRunningHolder(Long storyboardId) {
        try {
            Object holder = redisCache.redisTemplate.opsForValue().get(LIP_SYNC_RUNNING_PREFIX + storyboardId);
            return Objects.isNull(holder) ? null : String.valueOf(holder);
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.5",
                    storyboardId,
                    e.getMessage()));
            return null;
        }
    }

    private void bindStoryboardRunningToTask(Long storyboardId, Long taskId) {
        try {
            redisCache
                    .redisTemplate
                    .opsForValue()
                    .set(
                            LIP_SYNC_RUNNING_PREFIX + storyboardId,
                            RUNNING_HOLDER_TASK_PREFIX + taskId,
                            LIP_SYNC_RUNNING_TTL_SECONDS,
                            TimeUnit.SECONDS);
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.6",
                            storyboardId,
                            taskId),
                    e);
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
        }
    }

    private void releaseStoryboardRunning(Long storyboardId, Long taskId, String pendingHolder) {
        if (Objects.nonNull(taskId)) {
            releaseStoryboardRunningByHolder(storyboardId, RUNNING_HOLDER_TASK_PREFIX + taskId);
        }
        if (StrUtil.isNotBlank(pendingHolder)) {
            releaseStoryboardRunningByHolder(storyboardId, pendingHolder);
        }
    }

    private void releaseStoryboardRunningByHolder(Long storyboardId, String holder) {
        try {
            String script =
                    "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end";
            redisCache.redisTemplate.execute(
                    new DefaultRedisScript<>(script, Long.class),
                    Collections.singletonList(LIP_SYNC_RUNNING_PREFIX + storyboardId),
                    holder);
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.7",
                    storyboardId,
                    e.getMessage()));
        }
    }

    private AssetExtractTaskVO resolveRunningTaskForReconnect(Long storyboardId, Long userId) {
        String holder = getStoryboardRunningHolder(storyboardId);
        if (StrUtil.isBlank(holder) || !holder.startsWith(RUNNING_HOLDER_TASK_PREFIX)) {
            return null;
        }
        Long runningTaskId;
        try {
            runningTaskId = Long.valueOf(holder.substring(RUNNING_HOLDER_TASK_PREFIX.length()));
        } catch (NumberFormatException e) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.8",
                    storyboardId,
                    holder));
            return null;
        }
        RightHandExtractTask task = extractTaskService.getOne(
                Wrappers.<RightHandExtractTask>lambdaQuery()
                        .select(
                                RightHandExtractTask::getId, RightHandExtractTask::getStatus,
                                RightHandExtractTask::getTotalCount, RightHandExtractTask::getUserId)
                        .eq(RightHandExtractTask::getId, runningTaskId)
                        .eq(RightHandExtractTask::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1"),
                false);
        if (Objects.isNull(task) || !Objects.equals(userId, task.getUserId())) {
            return null;
        }
        boolean running =
                TASK_STATUS_PENDING.equals(task.getStatus()) || TASK_STATUS_PROCESSING.equals(task.getStatus());
        if (!running) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.9",
                    storyboardId,
                    runningTaskId,
                    task.getStatus()));
            releaseStoryboardRunningByHolder(storyboardId, holder);
            return null;
        }
        return AssetExtractTaskVO.builder()
                .taskId(task.getId())
                .status(task.getStatus())
                .totalCount(task.getTotalCount())
                .build();
    }

    @Override
    public AssetExtractTaskVO batchLipSync(StoryboardLipSyncBatchRequest request, Long userId) {
        if (Objects.isNull(request)
                || Objects.isNull(request.getProjectId())
                || Objects.isNull(request.getEpisodeId())
                || Objects.isNull(userId)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.10", userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        Long projectId = request.getProjectId();
        Long episodeId = request.getEpisodeId();

        assertFallbackVoicePaired(request.getVoiceLibraryId(), request.getVoiceModelId(), request.getTimbreCode());

        creationStepService.checkStepUnlocked(projectId, episodeId, userId, CreationStepEnum.AUDIO.getValue());

        RightHandExtractTask active = findActiveTask(projectId, episodeId, userId);
        if (Objects.nonNull(active)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.11",
                    active.getId(),
                    projectId,
                    episodeId));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.14"));
        }

        LipSyncBillingPlan plan = prepareBatchLipSyncBillingPlan(request, userId);
        List<RightHandStoryboard> targets = plan.targets();
        Map<Long, RightHandGenRecord> finalVideoByStoryboardId = plan.sourceVideoByStoryboardId();
        Map<Long, Long> voiceByStoryboardId = plan.voiceByStoryboardId();
        LipSyncTtsParams tts = plan.tts();
        RightHandAiModel lipSyncModel = plan.lipSyncModel();
        BatchTaskSlotReservation slotReservation = batchTaskSlotService.acquireTaskSlots(
                projectId, episodeId, List.of(BatchTaskLogicalType.STORYBOARD_LIP_SYNC_GENERATE));

        Long taskId = createParentTask(
                LipSyncMode.BATCH,
                projectId,
                episodeId,
                userId,
                lipSyncModel,
                targets,
                tts,
                Boolean.TRUE.equals(request.getOverwrite()),
                voiceByStoryboardId,
                finalVideoByStoryboardId,
                slotReservation);

        List<RightHandStoryboard> finalTargets = targets;
        try {
            threadPoolTaskExecutor.execute(() -> executeLipSync(
                    taskId,
                    LipSyncMode.BATCH,
                    tts,
                    finalTargets,
                    voiceByStoryboardId,
                    finalVideoByStoryboardId,
                    null,
                    userId));
        } catch (Exception rejectEx) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.12", taskId),
                    rejectEx);
            failTask(taskId, Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
        }

        log.info(Messages.get(
                "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.13",
                taskId,
                projectId,
                episodeId,
                targets.size()));
        return AssetExtractTaskVO.builder()
                .taskId(taskId)
                .status(TASK_STATUS_PENDING)
                .totalCount(targets.size())
                .build();
    }

    private Long createParentTask(
            LipSyncMode mode,
            Long projectId,
            Long episodeId,
            Long userId,
            RightHandAiModel lipSyncModel,
            List<RightHandStoryboard> targets,
            LipSyncTtsParams tts,
            boolean overwrite,
            Map<Long, Long> voiceByStoryboardId,
            Map<Long, RightHandGenRecord> sourceVideoByStoryboardId,
            BatchTaskSlotReservation slotReservation) {
        RightHandExtractTask task = new RightHandExtractTask();
        try {
            task.setProjectId(projectId);
            task.setEpisodeId(episodeId);
            task.setUserId(userId);
            task.setTaskType(mode.taskType());
            task.setStatus(TASK_STATUS_PENDING);
            task.setBillingTraceId(java.util.UUID.randomUUID().toString().replace("-", ""));
            task.setModelCode(lipSyncModel.getModelCode());
            task.setTotalCount(targets.size());
            task.setBillingStatus(BILLING_STATUS_SUCCESS);
            task.setFrozenAmount(java.math.BigDecimal.ZERO);
            task.setActualCost(java.math.BigDecimal.ZERO);
            task.setInputSnapshot(buildInputSnapshot(
                    projectId,
                    episodeId,
                    targets,
                    tts,
                    overwrite,
                    voiceByStoryboardId,
                    sourceVideoByStoryboardId,
                    slotReservation));
            task.setResultData(
                    serializeItems(buildInitialItems(targets, tts, voiceByStoryboardId, sourceVideoByStoryboardId)));
            task.setDelFlag(DEL_FLAG_NORMAL);
            task.setCreateTime(DateUtils.getNowDate());
            task.setCreateBy(String.valueOf(userId));
            task.setUpdateTime(DateUtils.getNowDate());
            task.setUpdateBy(String.valueOf(userId));
            extractTaskService.save(task);
        } catch (RuntimeException ex) {
            batchTaskSlotService.release(slotReservation);
            throw ex;
        }
        return task.getId();
    }

    private List<ItemContext> buildInitialItems(
            List<RightHandStoryboard> targets,
            LipSyncTtsParams tts,
            Map<Long, Long> voiceByStoryboardId,
            Map<Long, RightHandGenRecord> sourceVideoByStoryboardId) {
        List<ItemContext> items = new ArrayList<>(targets.size());
        for (RightHandStoryboard storyboard : targets) {
            ItemContext item = new ItemContext();
            item.storyboardId = storyboard.getId();
            RightHandGenRecord sourceVideo = sourceVideoByStoryboardId.get(storyboard.getId());
            item.sourceVideoRecordId = Objects.isNull(sourceVideo) ? null : sourceVideo.getId();
            item.speakerRoles = resolveSpeakerRoles(storyboard.getDialogueText());
            Long boundVoice = voiceByStoryboardId.get(storyboard.getId());
            item.voiceLibraryId = Objects.nonNull(boundVoice) ? boundVoice : tts.voiceLibraryId();
            item.workflowStage = WORKFLOW_DUB_SUBMITTING;
            items.add(item);
        }
        return items;
    }

    private void executeLipSync(
            Long taskId,
            LipSyncMode mode,
            LipSyncTtsParams tts,
            List<RightHandStoryboard> targets,
            Map<Long, Long> voiceByStoryboardId,
            Map<Long, RightHandGenRecord> sourceVideoByStoryboardId,
            ReferenceAudioInput recording,
            Long userId) {
        boolean started = extractTaskService.update(Wrappers.<RightHandExtractTask>lambdaUpdate()
                .eq(RightHandExtractTask::getId, taskId)
                .eq(RightHandExtractTask::getStatus, TASK_STATUS_PENDING)
                .set(RightHandExtractTask::getStatus, TASK_STATUS_PROCESSING)
                .set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate())
                .set(RightHandExtractTask::getUpdateBy, "system"));
        if (!started) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.14", taskId));
            releaseTargetRunningMarks(targets, taskId);
            return;
        }
        int total = targets.size();
        List<ItemContext> items = new ArrayList<>(total);
        assetExtractService.markTaskProcessing(taskId);
        try {
            for (int i = 0; i < total; i++) {
                if (mode == LipSyncMode.BATCH && cancelBatchParentIfRequested(taskId)) {
                    return;
                }
                RightHandStoryboard storyboard = targets.get(i);
                ItemContext ctx = new ItemContext();
                ctx.storyboardId = storyboard.getId();
                RightHandGenRecord sourceVideo = sourceVideoByStoryboardId.get(storyboard.getId());
                ctx.sourceVideoRecordId = Objects.isNull(sourceVideo) ? null : sourceVideo.getId();
                ctx.speakerRoles = resolveSpeakerRoles(storyboard.getDialogueText());
                Long boundVoice = voiceByStoryboardId.get(storyboard.getId());
                ctx.voiceLibraryId = Objects.nonNull(boundVoice) ? boundVoice : tts.voiceLibraryId();
                items.add(ctx);
                try {
                    if (!acquireStoryboardRunning(storyboard.getId(), taskId)) {
                        log.info(Messages.get(
                                "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.15",
                                taskId,
                                storyboard.getId()));
                        throw new ServiceException(Messages.get(
                                "error.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.5"));
                    }
                    assertNoRunningLipSync(storyboard.getId(), userId);
                    ctx.workflowStage = WORKFLOW_DUB_SUBMITTING;
                } catch (Exception e) {
                    if (mode == LipSyncMode.BATCH && cancelBatchParentIfRequested(taskId)) {
                        return;
                    }
                    String rawReason = e instanceof ServiceException serviceException
                            ? StrUtil.blankToDefault(serviceException.getDetailMessage(), serviceException.getMessage())
                            : e.getMessage();
                    String reason = TaskErrorPresentation.toUserMessage(
                            rawReason,
                            Messages.get(
                                    "error.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.13"));
                    ctx.status = TASK_STATUS_FAILED;
                    TaskErrorResult error = ErrorNormalizer.normalize(e);
                    ctx.errorMessage = error.getUserMessage();
                    ctx.errorDetailJson = TaskErrorSnapshot.write(error);
                    log.error(
                            Messages.get(
                                    "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.16",
                                    taskId,
                                    storyboard.getId(),
                                    rawReason),
                            e);
                }
            }
            writeResultData(taskId, TASK_STATUS_PROCESSING, items, null);

            for (int i = 0; i < total; i++) {
                if (mode == LipSyncMode.BATCH && cancelBatchParentIfRequested(taskId)) {
                    return;
                }
                ItemContext ctx = items.get(i);
                if (ctx.finished()) {
                    releaseStoryboardRunningByHolder(ctx.storyboardId, RUNNING_HOLDER_TASK_PREFIX + taskId);
                    continue;
                }
                RightHandStoryboard storyboard = targets.get(i);
                Long boundVoice = voiceByStoryboardId.get(storyboard.getId());
                try {
                    if (recording != null) {
                        RightHandAudioRecord audioRecord = saveUploadedLipSyncAudio(storyboard, recording, userId);
                        recordAudioSubmission(taskId, storyboard.getId(), audioRecord);
                        submitVideoChild(loadWorkflowParent(taskId), audioRecord);
                        continue;
                    }
                    RightHandAudioRecord audioRecord = submitDubForLipSync(taskId, storyboard, boundVoice, tts, userId);
                    recordAudioSubmission(taskId, storyboard.getId(), audioRecord);
                    if (Objects.nonNull(audioRecord.getTtsMediaTaskId())) {
                        onChildMediaTaskChanged(audioRecord.getTtsMediaTaskId());
                    }
                } catch (Exception e) {
                    if (mode == LipSyncMode.BATCH && cancelBatchParentIfRequested(taskId)) {
                        return;
                    }
                    String rawReason = e instanceof ServiceException serviceException
                            ? StrUtil.blankToDefault(serviceException.getDetailMessage(), serviceException.getMessage())
                            : e.getMessage();
                    markItemFailed(taskId, storyboard.getId(), ErrorNormalizer.normalize(e));
                    log.error(
                            Messages.get(
                                    "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.17",
                                    taskId,
                                    storyboard.getId()),
                            e);
                }
            }
            finalizeParentIfComplete(taskId);
        } catch (Exception ex) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.18", taskId),
                    ex);
            failUnsubmittedItems(
                    taskId,
                    Messages.get("error.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.14"));
            finalizeParentIfComplete(taskId);
        } finally {
            assetExtractService.deactivateTaskProcessingHeartbeat(taskId);
        }
    }

    private void sendDubProgress(Long taskId, LipSyncMode mode, ItemContext ctx, int index, int total) {
        int progress = PROGRESS_DUB_BASE + (index + 1) * PROGRESS_DUB_SPAN / total;
        if (LipSyncMode.SINGLE == mode && Objects.nonNull(ctx.audioRecordId)) {
            Map<String, Object> extras = new LinkedHashMap<>();
            extras.put("storyboardId", ctx.storyboardId);
            extras.put("audioRecordId", ctx.audioRecordId);
            extras.put("audioUrl", ctx.audioUrl);
            extras.put("durationMs", ctx.audioDurationMs);
            sseManager.sendStepProgressWithData(
                    taskId, mode.sseStage(), progress, STEP_ID_DUB, STEP_TITLE_DUB, 1, STEP_TOTAL, extras);
            return;
        }
        if (LipSyncMode.SINGLE == mode) {
            sseManager.sendStepProgress(taskId, mode.sseStage(), progress, STEP_ID_DUB, STEP_TITLE_DUB, 1, STEP_TOTAL);
            return;
        }
        sseManager.sendProgress(taskId, mode.sseStage(), progress, String.format("配音中 %d/%d", index + 1, total));
    }

    private void releaseTargetRunningMarks(List<RightHandStoryboard> targets, Long taskId) {
        for (RightHandStoryboard storyboard : targets) {
            releaseStoryboardRunningByHolder(storyboard.getId(), RUNNING_HOLDER_TASK_PREFIX + taskId);
        }
    }

    private boolean cancelBatchParentIfRequested(Long taskId) {
        RightHandExtractTask current = loadWorkflowParent(taskId);
        if (Objects.isNull(current) || !Objects.equals(TASK_TYPE_LIP_SYNC_BATCH, current.getTaskType())) {
            return false;
        }
        if (Objects.equals(TASK_STATUS_CANCELLED, current.getStatus())) {
            releaseCancelledRunningMarks(current);
            batchTaskSlotService.releaseForTask(extractTaskService.selectRightHandExtractTaskById(taskId));
            return true;
        }
        if (!assetExtractService.isTaskCancelled(taskId)) {
            return false;
        }
        return batchParentSubmissionGuard.execute(taskId, () -> {
            RightHandExtractTask lockedTask = loadWorkflowParent(taskId);
            if (Objects.isNull(lockedTask) || !Objects.equals(TASK_TYPE_LIP_SYNC_BATCH, lockedTask.getTaskType())) {
                return false;
            }
            boolean cancelled = Objects.equals(TASK_STATUS_CANCELLED, lockedTask.getStatus());
            boolean updated = false;
            if (!cancelled && assetExtractService.isTaskCancelled(taskId)) {
                updated = extractTaskService.update(Wrappers.<RightHandExtractTask>lambdaUpdate()
                        .eq(RightHandExtractTask::getId, taskId)
                        .in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_PROCESSING)
                        .set(RightHandExtractTask::getStatus, TASK_STATUS_CANCELLED)
                        .set(RightHandExtractTask::getErrorMessage, "用户取消")
                        .set(
                                RightHandExtractTask::getErrorDetailJson,
                                TaskErrorSnapshot.fromMessage(
                                        Messages.get(
                                                "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6")))
                        .set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate())
                        .set(RightHandExtractTask::getUpdateBy, "system"));
                lockedTask = loadWorkflowParent(taskId);
                cancelled =
                        Objects.nonNull(lockedTask) && Objects.equals(TASK_STATUS_CANCELLED, lockedTask.getStatus());
            }
            if (!cancelled) {
                return false;
            }
            releaseCancelledRunningMarks(lockedTask);
            batchTaskSlotService.releaseForTask(extractTaskService.selectRightHandExtractTaskById(taskId));
            if (updated) {
                try {
                    sseManager.sendCancelled(
                            taskId,
                            Messages.get(
                                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
                } catch (Exception ex) {
                    log.warn(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.19",
                            taskId,
                            ex.getMessage()));
                }
            }
            return true;
        });
    }

    private void releaseCancelledRunningMarks(RightHandExtractTask task) {
        for (ItemContext item : parseItems(task.getResultData())) {
            if (Objects.nonNull(item.storyboardId)) {
                releaseStoryboardRunningByHolder(item.storyboardId, RUNNING_HOLDER_TASK_PREFIX + task.getId());
            }
        }
    }

    private RightHandAudioRecord saveUploadedLipSyncAudio(
            RightHandStoryboard storyboard, ReferenceAudioInput recording, Long userId) {
        RightHandAudioRecord audio = new RightHandAudioRecord();
        audio.setUserId(userId);
        audio.setProjectId(storyboard.getProjectId());
        audio.setEpisodeId(storyboard.getEpisodeId());
        audio.setStoryboardId(storyboard.getId());
        audio.setAudioSource(AUDIO_SOURCE_UPLOADED);
        audio.setAudioUrl(recording.getSampleUrl());
        audio.setDurationMs(recording.getDurationMs());
        audio.setEnableLipSync(LIP_SYNC_ENABLED);
        audio.setStatus(MediaTaskStatus.SUCCEEDED.name());
        audio.setDelFlag(DEL_FLAG_NORMAL);
        audio.setCreateBy(String.valueOf(userId));
        audio.setCreateTime(DateUtils.getNowDate());
        rightHandAudioRecordService.save(audio);
        return audio;
    }

    private RightHandAudioRecord submitDubForLipSync(
            Long parentTaskId,
            RightHandStoryboard storyboard,
            Long boundVoiceLibraryId,
            LipSyncTtsParams tts,
            Long userId) {
        GenerateAudioRequest single = buildLipSyncAudioRequest(storyboard, boundVoiceLibraryId, tts);
        String executionTraceId = requireLipSubmissionTrace(parentTaskId);
        AudioTaskVO vo = batchParentSubmissionGuard.executeManagedTask(parentTaskId, executionTraceId, () -> {
            requireLipSubmissionActive(parentTaskId);
            return storyboardWorkbenchService.generateAudioForParent(single, userId, parentTaskId, executionTraceId);
        });
        if (Objects.isNull(vo) || Objects.isNull(vo.getId())) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.20",
                    storyboard.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.7"));
        }
        RightHandAudioRecord record = rightHandAudioRecordService.getById(vo.getId());
        if (Objects.isNull(record)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.21",
                    storyboard.getId(),
                    vo.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.7"));
        }
        return record;
    }

    private GenerateAudioRequest buildLipSyncAudioRequest(
            RightHandStoryboard storyboard, Long boundVoiceLibraryId, LipSyncTtsParams tts) {
        GenerateAudioRequest single = new GenerateAudioRequest();
        single.setStoryboardId(storyboard.getId());
        single.setTtsText(storyboard.getDialogueText());
        if (Objects.nonNull(boundVoiceLibraryId)) {
            single.setVoiceLibraryId(boundVoiceLibraryId);
        } else if (Objects.nonNull(tts.voiceLibraryId())) {
            single.setVoiceLibraryId(tts.voiceLibraryId());
        } else {
            single.setVoiceModelId(tts.voiceModelId());
            single.setTimbreCode(tts.timbreCode());
        }
        single.setEmotion(tts.emotion());
        single.setEmotionScale(tts.emotionScale());
        single.setSpeechRate(tts.speechRate());
        single.setLoudnessRate(tts.loudnessRate());
        single.setPitch(tts.pitch());
        single.setAudioFormat(WavAudioSupport.FORMAT_WAV);
        return single;
    }

    private Long submitLipSyncTask(
            Long parentTaskId,
            RightHandStoryboard storyboard,
            RightHandGenRecord videoRecord,
            RightHandAudioRecord audioRecord,
            RightHandAiModel lipSyncModel,
            Long userId) {
        String videoUrl = mediaUrlResolver.toFullUrl(videoRecord.getFileUrl());
        LipSyncDrivingAudio driving = Objects.equals(AUDIO_SOURCE_UPLOADED, audioRecord.getAudioSource())
                ? new LipSyncDrivingAudio(
                        mediaUrlResolver.toFullUrl(audioRecord.getAudioUrl()), audioRecord.getDurationMs())
                : resolveDrivingAudio(videoRecord, audioRecord);

        MediaVideoGenerateRequest mediaReq = new MediaVideoGenerateRequest();
        mediaReq.setUserId(userId);
        mediaReq.setProjectId(storyboard.getProjectId());
        mediaReq.setEpisodeId(storyboard.getEpisodeId());
        mediaReq.setModelName(lipSyncModel.getModelCode());
        if (lipSyncPool() != null) {
            mediaReq.setBusinessFuncCode(FUNC_LIP_SYNC);
            mediaReq.setCapabilityCode(LIP_SYNC_CAPABILITY_CODE);
        }
        mediaReq.setPrompt(LIP_SYNC_TASK_PROMPT);
        mediaReq.setDurationSeconds(resolveLipSyncDurationSeconds(videoRecord, driving.durationMs()));
        Map<String, Object> options = new LinkedHashMap<>();
        options.put(OPTIONS_KEY_VIDEO_URL, videoUrl);
        options.put(OPTIONS_KEY_AUDIO_URL, driving.url());
        String executionTraceId = requireLipSubmissionTrace(parentTaskId);
        options.put("parentExecutionTraceId", executionTraceId);
        mediaReq.setOptions(options);
        mediaReq.setBizTaskId(audioRecord.getId());
        mediaReq.setBizTaskType(BIZ_TASK_TYPE_LIP_SYNC);
        mediaReq.setParentTaskId(parentTaskId);

        MediaTaskResponse mediaResp;
        try {
            mediaResp = batchParentSubmissionGuard.executeManagedTask(parentTaskId, executionTraceId, () -> {
                requireLipSubmissionActive(parentTaskId);
                return mediaGenerationService.generateVideo(mediaReq);
            });
        } catch (ServiceException se) {
            throw se;
        } catch (Exception ex) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.22",
                            audioRecord.getId()),
                    ex);
            throw new ServiceException(
                    Messages.get("error.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.6"));
        }

        batchParentSubmissionGuard.executeManagedBusinessCommit(parentTaskId, executionTraceId, () -> {
            audioRecord.setEnableLipSync(LIP_SYNC_ENABLED);
            audioRecord.setSyncMediaTaskId(mediaResp.getTaskId());
            if (MediaTaskStatus.SUCCEEDED.name().equals(mediaResp.getStatus())
                    && StrUtil.isNotBlank(mediaResp.getOssUrl())) {
                audioRecord.setSyncVideoUrl(mediaResp.getOssUrl());
            }
            audioRecord.setUpdateTime(DateUtils.getNowDate());
            audioRecord.setUpdateBy(String.valueOf(userId));
            rightHandAudioRecordService.updateById(audioRecord);
            return null;
        });
        return mediaResp.getTaskId();
    }

    @Override
    public void onChildMediaTaskChanged(Long mediaTaskId) {
        if (Objects.isNull(mediaTaskId)) {
            return;
        }
        RightHandMediaTask mediaTask = mediaTaskService.getOne(
                Wrappers.<RightHandMediaTask>lambdaQuery()
                        .select(
                                RightHandMediaTask::getId,
                                RightHandMediaTask::getParentTaskId,
                                RightHandMediaTask::getMediaType,
                                RightHandMediaTask::getBizTaskId,
                                RightHandMediaTask::getBizTaskType,
                                RightHandMediaTask::getStatus,
                                RightHandMediaTask::getOssUrl,
                                RightHandMediaTask::getModelName,
                                RightHandMediaTask::getErrorMessage,
                                RightHandMediaTask::getErrorDetailJson,
                                RightHandMediaTask::getRequestJson)
                        .eq(RightHandMediaTask::getId, mediaTaskId)
                        .last("LIMIT 1"),
                false);
        if (Objects.isNull(mediaTask) || Objects.isNull(mediaTask.getParentTaskId())) {
            return;
        }
        String executionTraceId = extractParentExecutionTrace(mediaTask);
        try {
            batchParentSubmissionGuard.executeManagedBusinessCommit(
                    mediaTask.getParentTaskId(), executionTraceId, () -> {
                        handleChildMediaTaskChanged(mediaTask);
                        return null;
                    });
        } catch (BatchTaskExecutionRejectedException rejected) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.23",
                    mediaTaskId,
                    mediaTask.getParentTaskId()));
        }
    }

    private void handleChildMediaTaskChanged(RightHandMediaTask mediaTask) {
        RightHandExtractTask parent = loadWorkflowParent(mediaTask.getParentTaskId());
        if (Objects.nonNull(parent)
                && Objects.equals(TASK_TYPE_LIP_SYNC_BATCH, parent.getTaskType())
                && cancelBatchParentIfRequested(parent.getId())) {
            return;
        }
        if (!isActiveLipSyncParent(parent)) {
            return;
        }
        if (Objects.equals(MediaType.AUDIO.name(), mediaTask.getMediaType())
                && Objects.equals("audio_record", mediaTask.getBizTaskType())) {
            advanceAudioTask(parent, mediaTask);
            return;
        }
        if (Objects.equals(MediaType.VIDEO.name(), mediaTask.getMediaType())
                && Objects.equals(BIZ_TASK_TYPE_LIP_SYNC, mediaTask.getBizTaskType())) {
            advanceVideoTask(parent, mediaTask);
        }
    }

    private String extractParentExecutionTrace(RightHandMediaTask mediaTask) {
        if (Objects.isNull(mediaTask) || StrUtil.isBlank(mediaTask.getRequestJson())) {
            return null;
        }
        try {
            JSONObject request = JSON.parseObject(mediaTask.getRequestJson());
            JSONObject options = request.getJSONObject("options");
            return Objects.isNull(options) ? null : options.getString("parentExecutionTraceId");
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.24",
                    mediaTask.getId()));
            return null;
        }
    }

    private void advanceAudioTask(RightHandExtractTask parent, RightHandMediaTask mediaTask) {
        RightHandAudioRecord audioRecord = rightHandAudioRecordService.getOne(
                Wrappers.<RightHandAudioRecord>lambdaQuery()
                        .select(
                                RightHandAudioRecord::getId,
                                RightHandAudioRecord::getUserId,
                                RightHandAudioRecord::getProjectId,
                                RightHandAudioRecord::getEpisodeId,
                                RightHandAudioRecord::getStoryboardId,
                                RightHandAudioRecord::getAudioUrl,
                                RightHandAudioRecord::getDurationMs,
                                RightHandAudioRecord::getTtsMediaTaskId,
                                RightHandAudioRecord::getSyncMediaTaskId,
                                RightHandAudioRecord::getStatus,
                                RightHandAudioRecord::getErrorMessage)
                        .eq(RightHandAudioRecord::getId, mediaTask.getBizTaskId())
                        .last("LIMIT 1"),
                false);
        if (Objects.isNull(audioRecord) || Objects.isNull(audioRecord.getStoryboardId())) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.25",
                    parent.getId(),
                    mediaTask.getId()));
            return;
        }

        Long existingVideoTaskId = null;
        boolean submitVideo = false;
        boolean audioFailed = false;
        RLock lock = acquireWorkflowLock(parent.getId());
        try {
            RightHandExtractTask current = loadWorkflowParent(parent.getId());
            if (!isActiveLipSyncParent(current)) {
                return;
            }
            List<ItemContext> items = parseItems(current.getResultData());
            ItemContext item = findItem(items, audioRecord.getStoryboardId());
            if (Objects.isNull(item) || item.finished()) {
                return;
            }
            item.audioRecordId = audioRecord.getId();
            item.audioMediaTaskId = mediaTask.getId();
            item.audioUrl = StrUtil.blankToDefault(audioRecord.getAudioUrl(), mediaTask.getOssUrl());
            item.audioDurationMs = audioRecord.getDurationMs();

            if (MediaTaskStatus.FAILED.name().equals(mediaTask.getStatus())) {
                item.status = TASK_STATUS_FAILED;
                item.errorMessage = TaskErrorSnapshot.fromTask(mediaTask).getUserMessage();
                item.errorDetailJson = TaskErrorSnapshot.write(TaskErrorSnapshot.fromTask(mediaTask));
                audioFailed = true;
                persistProcessingItems(current.getId(), items);
            } else if (!MediaTaskStatus.SUCCEEDED.name().equals(mediaTask.getStatus())
                    || StrUtil.isBlank(mediaTask.getOssUrl())) {
                item.workflowStage = WORKFLOW_DUB_PROCESSING;
                persistProcessingItems(current.getId(), items);
                return;
            } else {
                RightHandMediaTask existingVideo = findVideoChild(current.getId(), audioRecord.getId());
                if (Objects.isNull(existingVideo) && Objects.nonNull(audioRecord.getSyncMediaTaskId())) {
                    attachMediaChild(current.getId(), audioRecord.getSyncMediaTaskId());
                    existingVideo = mediaTaskService.getOne(
                            Wrappers.<RightHandMediaTask>lambdaQuery()
                                    .select(RightHandMediaTask::getId, RightHandMediaTask::getStatus)
                                    .eq(RightHandMediaTask::getId, audioRecord.getSyncMediaTaskId())
                                    .last("LIMIT 1"),
                            false);
                }
                if (Objects.nonNull(existingVideo)) {
                    item.lipSyncMediaTaskId = existingVideo.getId();
                    item.workflowStage = WORKFLOW_VIDEO_PROCESSING;
                    existingVideoTaskId = existingVideo.getId();
                } else if (!WORKFLOW_VIDEO_SUBMITTING.equals(item.workflowStage)) {
                    item.workflowStage = WORKFLOW_VIDEO_SUBMITTING;
                    submitVideo = true;
                }
                persistProcessingItems(current.getId(), items);
            }
        } finally {
            releaseWorkflowLock(lock);
        }

        if (audioFailed) {
            releaseStoryboardRunningByHolder(
                    audioRecord.getStoryboardId(), RUNNING_HOLDER_TASK_PREFIX + parent.getId());
            finalizeParentIfComplete(parent.getId());
            return;
        }
        sendDubSuccessProgress(parent.getId(), audioRecord);
        if (Objects.nonNull(existingVideoTaskId)) {
            onChildMediaTaskChanged(existingVideoTaskId);
            return;
        }
        if (!submitVideo) {
            return;
        }
        if (Objects.equals(TASK_TYPE_LIP_SYNC_BATCH, parent.getTaskType())
                && cancelBatchParentIfRequested(parent.getId())) {
            return;
        }
        submitVideoChild(parent, audioRecord);
    }

    private void submitVideoChild(RightHandExtractTask parent, RightHandAudioRecord audioRecord) {
        try {
            RightHandExtractTask currentParent = loadWorkflowParent(parent.getId());
            if (Objects.nonNull(currentParent)
                    && Objects.equals(TASK_TYPE_LIP_SYNC_BATCH, currentParent.getTaskType())
                    && cancelBatchParentIfRequested(currentParent.getId())) {
                return;
            }
            if (!isActiveLipSyncParent(currentParent)) {
                return;
            }
            parent = currentParent;
            RightHandStoryboard storyboard = rightHandStoryboardService.getById(audioRecord.getStoryboardId());
            ItemContext item = loadItem(parent.getId(), audioRecord.getStoryboardId());
            RightHandGenRecord sourceVideo = Objects.isNull(item) || Objects.isNull(item.sourceVideoRecordId)
                    ? null
                    : rightHandGenRecordService.getById(item.sourceVideoRecordId);
            if (Objects.isNull(storyboard) || Objects.isNull(sourceVideo)) {
                log.error(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.26",
                        parent.getId(),
                        audioRecord.getStoryboardId()));
                markItemFailed(
                        parent.getId(),
                        audioRecord.getStoryboardId(),
                        Messages.get(
                                "error.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.15"));
                return;
            }
            if (StrUtil.isBlank(audioRecord.getAudioUrl())) {
                RightHandAudioRecord latest = rightHandAudioRecordService.getById(audioRecord.getId());
                if (Objects.isNull(latest) || StrUtil.isBlank(latest.getAudioUrl())) {
                    return;
                }
                audioRecord = latest;
            }
            if (Objects.equals(TASK_TYPE_LIP_SYNC_BATCH, parent.getTaskType())
                    && cancelBatchParentIfRequested(parent.getId())) {
                return;
            }
            RightHandAiModel model = new RightHandAiModel();
            model.setModelCode(parent.getModelCode());
            Long videoTaskId =
                    submitLipSyncTask(parent.getId(), storyboard, sourceVideo, audioRecord, model, parent.getUserId());
            recordVideoSubmission(parent.getId(), audioRecord.getStoryboardId(), videoTaskId);
            onChildMediaTaskChanged(videoTaskId);
        } catch (Exception ex) {
            if (cancelBatchParentIfRequested(parent.getId())) {
                return;
            }
            String rawReason = ex instanceof ServiceException serviceException
                    ? StrUtil.blankToDefault(serviceException.getDetailMessage(), serviceException.getMessage())
                    : ex.getMessage();
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.27",
                            parent.getId(),
                            audioRecord.getId()),
                    ex);
            markItemFailed(parent.getId(), audioRecord.getStoryboardId(), ErrorNormalizer.normalize(ex));
        }
    }

    private void advanceVideoTask(RightHandExtractTask parent, RightHandMediaTask mediaTask) {
        RightHandAudioRecord audioRecord = rightHandAudioRecordService.getOne(
                Wrappers.<RightHandAudioRecord>lambdaQuery()
                        .select(RightHandAudioRecord::getId, RightHandAudioRecord::getStoryboardId)
                        .eq(RightHandAudioRecord::getId, mediaTask.getBizTaskId())
                        .last("LIMIT 1"),
                false);
        if (Objects.isNull(audioRecord) || Objects.isNull(audioRecord.getStoryboardId())) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.28",
                    parent.getId(),
                    mediaTask.getId()));
            return;
        }

        boolean readyToFinalize = false;
        RLock lock = acquireWorkflowLock(parent.getId());
        try {
            RightHandExtractTask current = loadWorkflowParent(parent.getId());
            if (!isActiveLipSyncParent(current)) {
                return;
            }
            List<ItemContext> items = parseItems(current.getResultData());
            ItemContext item = findItem(items, audioRecord.getStoryboardId());
            if (Objects.isNull(item) || item.finished()) {
                return;
            }
            item.audioRecordId = audioRecord.getId();
            item.lipSyncMediaTaskId = mediaTask.getId();
            if (MediaTaskStatus.FAILED.name().equals(mediaTask.getStatus())) {
                item.status = TASK_STATUS_FAILED;
                item.errorMessage = TaskErrorSnapshot.fromTask(mediaTask).getUserMessage();
                item.errorDetailJson = TaskErrorSnapshot.write(TaskErrorSnapshot.fromTask(mediaTask));
            } else if (MediaTaskStatus.SUCCEEDED.name().equals(mediaTask.getStatus())
                    && StrUtil.isNotBlank(mediaTask.getOssUrl())) {
                item.workflowStage = WORKFLOW_FINALIZING;
                readyToFinalize = true;
            } else {
                item.workflowStage = WORKFLOW_VIDEO_PROCESSING;
            }
            persistProcessingItems(current.getId(), items);
        } finally {
            releaseWorkflowLock(lock);
        }

        if (MediaTaskStatus.FAILED.name().equals(mediaTask.getStatus())) {
            releaseStoryboardRunningByHolder(
                    audioRecord.getStoryboardId(), RUNNING_HOLDER_TASK_PREFIX + parent.getId());
            sendLipSyncProgress(parent.getId());
            finalizeParentIfComplete(parent.getId());
            return;
        }
        if (!readyToFinalize) {
            return;
        }

        RightHandGenRecord lipSyncRecord = rightHandGenRecordService.getOne(
                Wrappers.<RightHandGenRecord>lambdaQuery()
                        .select(RightHandGenRecord::getId, RightHandGenRecord::getFileUrl)
                        .eq(RightHandGenRecord::getStoryboardId, audioRecord.getStoryboardId())
                        .eq(RightHandGenRecord::getGenType, GenTypeEnum.COMPOSE.getValue())
                        .eq(RightHandGenRecord::getFileUrl, mediaTask.getOssUrl())
                        .eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL)
                        .orderByDesc(RightHandGenRecord::getId)
                        .last("LIMIT 1"),
                false);
        if (Objects.isNull(lipSyncRecord)) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.29",
                    parent.getId(),
                    mediaTask.getId()));
            return;
        }

        try {
            if (Objects.equals(TASK_TYPE_LIP_SYNC_BATCH, parent.getTaskType())) {
                SetFinalSelectionRequest select = new SetFinalSelectionRequest();
                select.setStoryboardId(audioRecord.getStoryboardId());
                select.setRecordId(lipSyncRecord.getId());
                select.setRecordType(RECORD_TYPE_VIDEO);
                storyboardWorkbenchService.setFinalSelection(select, parent.getUserId());
            }
            markItemSucceeded(parent.getId(), audioRecord.getStoryboardId(), mediaTask.getId(), lipSyncRecord);
        } catch (Exception ex) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.30",
                            parent.getId(),
                            audioRecord.getStoryboardId()),
                    ex);
            markItemFailed(
                    parent.getId(),
                    audioRecord.getStoryboardId(),
                    Messages.get("error.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.16"));
        }
    }

    @Override
    public void reconcileParentTask(Long parentTaskId) {
        RightHandExtractTask parent = loadWorkflowParent(parentTaskId);
        if (Objects.nonNull(parent)
                && Objects.equals(TASK_TYPE_LIP_SYNC_BATCH, parent.getTaskType())
                && cancelBatchParentIfRequested(parentTaskId)) {
            return;
        }
        if (!isActiveLipSyncParent(parent)) {
            return;
        }
        List<RightHandMediaTask> children = mediaTaskService.list(Wrappers.<RightHandMediaTask>lambdaQuery()
                .select(RightHandMediaTask::getId)
                .eq(RightHandMediaTask::getParentTaskId, parentTaskId)
                .orderByAsc(RightHandMediaTask::getId));
        for (RightHandMediaTask child : children) {
            onChildMediaTaskChanged(child.getId());
        }

        parent = loadWorkflowParent(parentTaskId);
        if (!isActiveLipSyncParent(parent)) {
            return;
        }
        List<ItemContext> items = parseItems(parent.getResultData());
        for (ItemContext item : items) {
            if (item.finished()) {
                continue;
            }
            if (Objects.nonNull(item.lipSyncMediaTaskId)) {
                onChildMediaTaskChanged(item.lipSyncMediaTaskId);
                continue;
            }
            if (Objects.nonNull(item.audioMediaTaskId)) {
                if (WORKFLOW_VIDEO_SUBMITTING.equals(item.workflowStage) && Objects.isNull(item.lipSyncMediaTaskId)) {
                    resetVideoSubmissionForRecovery(parentTaskId, item.storyboardId);
                }
                onChildMediaTaskChanged(item.audioMediaTaskId);
                continue;
            }
            if (Objects.nonNull(item.audioRecordId)) {
                RightHandAudioRecord audio = rightHandAudioRecordService.getById(item.audioRecordId);
                if (Objects.nonNull(audio) && Objects.nonNull(audio.getTtsMediaTaskId())) {
                    attachMediaChild(parentTaskId, audio.getTtsMediaTaskId());
                    if (Objects.nonNull(audio.getSyncMediaTaskId())) {
                        attachMediaChild(parentTaskId, audio.getSyncMediaTaskId());
                    }
                    onChildMediaTaskChanged(audio.getTtsMediaTaskId());
                    continue;
                }
                if (audio != null && Objects.equals(AUDIO_SOURCE_UPLOADED, audio.getAudioSource())) {
                    submitVideoChild(parent, audio);
                    continue;
                }
            }
            markItemFailed(
                    parentTaskId,
                    item.storyboardId,
                    Messages.get("error.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.14"));
        }
        finalizeParentIfComplete(parentTaskId);
    }

    private void resetVideoSubmissionForRecovery(Long taskId, Long storyboardId) {
        RLock lock = acquireWorkflowLock(taskId);
        try {
            RightHandExtractTask parent = loadWorkflowParent(taskId);
            if (!isActiveLipSyncParent(parent)) {
                return;
            }
            List<ItemContext> items = parseItems(parent.getResultData());
            ItemContext item = findItem(items, storyboardId);
            if (Objects.nonNull(item)
                    && !item.finished()
                    && WORKFLOW_VIDEO_SUBMITTING.equals(item.workflowStage)
                    && Objects.isNull(item.lipSyncMediaTaskId)
                    && (Objects.isNull(item.audioRecordId)
                            || Objects.isNull(findVideoChild(taskId, item.audioRecordId)))) {
                item.workflowStage = WORKFLOW_DUB_PROCESSING;
                persistProcessingItems(taskId, items);
            }
        } finally {
            releaseWorkflowLock(lock);
        }
    }

    private void recordAudioSubmission(Long taskId, Long storyboardId, RightHandAudioRecord audioRecord) {
        String executionTraceId = requireLipSubmissionTrace(taskId);
        batchParentSubmissionGuard.executeManagedBusinessCommit(taskId, executionTraceId, () -> {
            recordAudioSubmissionGuarded(taskId, storyboardId, audioRecord);
            return null;
        });
    }

    private void recordAudioSubmissionGuarded(Long taskId, Long storyboardId, RightHandAudioRecord audioRecord) {
        RLock lock = acquireWorkflowLock(taskId);
        try {
            RightHandExtractTask parent = loadWorkflowParent(taskId);
            if (!isActiveLipSyncParent(parent)) {
                return;
            }
            List<ItemContext> items = parseItems(parent.getResultData());
            ItemContext item = findItem(items, storyboardId);
            if (Objects.isNull(item) || item.finished()) {
                return;
            }
            item.audioRecordId = audioRecord.getId();
            item.audioMediaTaskId = audioRecord.getTtsMediaTaskId();
            item.audioUrl = audioRecord.getAudioUrl();
            item.audioDurationMs = audioRecord.getDurationMs();
            if (WORKFLOW_DUB_SUBMITTING.equals(item.workflowStage)) {
                item.workflowStage = WORKFLOW_DUB_PROCESSING;
            }
            persistProcessingItems(taskId, items);
        } finally {
            releaseWorkflowLock(lock);
        }
    }

    private void recordVideoSubmission(Long taskId, Long storyboardId, Long mediaTaskId) {
        String executionTraceId = requireLipSubmissionTrace(taskId);
        batchParentSubmissionGuard.executeManagedBusinessCommit(taskId, executionTraceId, () -> {
            recordVideoSubmissionGuarded(taskId, storyboardId, mediaTaskId);
            return null;
        });
    }

    private void recordVideoSubmissionGuarded(Long taskId, Long storyboardId, Long mediaTaskId) {
        RLock lock = acquireWorkflowLock(taskId);
        try {
            RightHandExtractTask parent = loadWorkflowParent(taskId);
            if (!isActiveLipSyncParent(parent)) {
                return;
            }
            List<ItemContext> items = parseItems(parent.getResultData());
            ItemContext item = findItem(items, storyboardId);
            if (Objects.nonNull(item) && !item.finished()) {
                item.lipSyncMediaTaskId = mediaTaskId;
                item.workflowStage = WORKFLOW_VIDEO_PROCESSING;
                persistProcessingItems(taskId, items);
            }
        } finally {
            releaseWorkflowLock(lock);
        }
    }

    private void markItemSucceeded(Long taskId, Long storyboardId, Long mediaTaskId, RightHandGenRecord record) {
        String executionTraceId = requireLipSubmissionTrace(taskId);
        batchParentSubmissionGuard.executeManagedBusinessCommit(taskId, executionTraceId, () -> {
            markItemSucceededGuarded(taskId, storyboardId, mediaTaskId, record);
            return null;
        });
    }

    private void markItemSucceededGuarded(Long taskId, Long storyboardId, Long mediaTaskId, RightHandGenRecord record) {
        RLock lock = acquireWorkflowLock(taskId);
        try {
            RightHandExtractTask parent = loadWorkflowParent(taskId);
            if (!isActiveLipSyncParent(parent)) {
                return;
            }
            List<ItemContext> items = parseItems(parent.getResultData());
            ItemContext item = findItem(items, storyboardId);
            if (Objects.nonNull(item) && !item.finished()) {
                item.lipSyncMediaTaskId = mediaTaskId;
                item.lipSyncVideoRecordId = record.getId();
                item.lipSyncVideoUrl = record.getFileUrl();
                item.status = TASK_STATUS_SUCCEEDED;
                item.errorMessage = null;
                persistProcessingItems(taskId, items);
            }
        } finally {
            releaseWorkflowLock(lock);
        }
        releaseStoryboardRunningByHolder(storyboardId, RUNNING_HOLDER_TASK_PREFIX + taskId);
        sendLipSyncProgress(taskId);
        finalizeParentIfComplete(taskId);
    }

    private void markItemFailed(Long taskId, Long storyboardId, String errorMessage) {
        markItemFailed(taskId, storyboardId, ErrorNormalizer.normalizeByMessage(errorMessage));
    }

    private void markItemFailed(Long taskId, Long storyboardId, TaskErrorResult error) {
        String executionTraceId = requireLipSubmissionTrace(taskId);
        batchParentSubmissionGuard.executeManagedBusinessCommit(taskId, executionTraceId, () -> {
            markItemFailedGuarded(taskId, storyboardId, error);
            return null;
        });
    }

    private void markItemFailedGuarded(Long taskId, Long storyboardId, TaskErrorResult error) {
        RLock lock = acquireWorkflowLock(taskId);
        try {
            RightHandExtractTask parent = loadWorkflowParent(taskId);
            if (!isActiveLipSyncParent(parent)) {
                return;
            }
            List<ItemContext> items = parseItems(parent.getResultData());
            ItemContext item = findItem(items, storyboardId);
            if (Objects.nonNull(item) && !item.finished()) {
                item.status = TASK_STATUS_FAILED;
                item.errorMessage = error.getUserMessage();
                item.errorDetailJson = TaskErrorSnapshot.write(error);
                persistProcessingItems(taskId, items);
            }
        } finally {
            releaseWorkflowLock(lock);
        }
        releaseStoryboardRunningByHolder(storyboardId, RUNNING_HOLDER_TASK_PREFIX + taskId);
        sendLipSyncProgress(taskId);
        finalizeParentIfComplete(taskId);
    }

    private void failUnsubmittedItems(Long taskId, String errorMessage) {
        reconcileParentTask(taskId);
        log.warn(Messages.get(
                "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.31",
                taskId,
                errorMessage));
    }

    private void finalizeParentIfComplete(Long taskId) {
        String executionTraceId = requireLipSubmissionTrace(taskId);
        batchParentSubmissionGuard.executeManagedBusinessCommit(taskId, executionTraceId, () -> {
            finalizeParentIfCompleteGuarded(taskId);
            return null;
        });
    }

    private void finalizeParentIfCompleteGuarded(Long taskId) {
        List<ItemContext> terminalItems;
        String finalStatus;
        String errorMessage = null;
        TaskErrorResult representativeError = null;
        long succeeded;
        long failed;
        RLock lock = acquireWorkflowLock(taskId);
        try {
            RightHandExtractTask parent = loadWorkflowParent(taskId);
            if (!isActiveLipSyncParent(parent)) {
                return;
            }
            terminalItems = parseItems(parent.getResultData());
            if (CollectionUtil.isEmpty(terminalItems) || terminalItems.stream().anyMatch(item -> !item.finished())) {
                return;
            }
            succeeded = terminalItems.stream()
                    .filter(item -> TASK_STATUS_SUCCEEDED.equals(item.status))
                    .count();
            failed = terminalItems.size() - succeeded;
            if (failed == 0) {
                finalStatus = TASK_STATUS_SUCCEEDED;
            } else if (succeeded > 0) {
                finalStatus = TASK_STATUS_PARTIAL_FAILED;
                errorMessage = String.format("%d 条对口型失败", failed);
            } else {
                finalStatus = TASK_STATUS_FAILED;
                for (ItemContext item : terminalItems) {
                    TaskErrorResult error =
                            TaskErrorSnapshot.resolve(item.errorDetailJson, parent.getModelCode(), item.errorMessage);
                    if (Objects.isNull(representativeError)
                            || TaskErrorPresentation.specificity(error)
                                    > TaskErrorPresentation.specificity(representativeError)) {
                        representativeError = error;
                    }
                }
                errorMessage = Objects.isNull(representativeError) ? "对口型失败" : representativeError.getUserMessage();
            }
            boolean updated = extractTaskService.update(Wrappers.<RightHandExtractTask>lambdaUpdate()
                    .eq(RightHandExtractTask::getId, taskId)
                    .in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_PROCESSING)
                    .set(RightHandExtractTask::getResultData, serializeItems(terminalItems))
                    .set(RightHandExtractTask::getStatus, finalStatus)
                    .set(RightHandExtractTask::getErrorMessage, errorMessage)
                    .set(
                            RightHandExtractTask::getErrorDetailJson,
                            Objects.isNull(representativeError)
                                    ? TaskErrorSnapshot.fromMessage(errorMessage)
                                    : TaskErrorSnapshot.write(representativeError))
                    .set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate())
                    .set(RightHandExtractTask::getUpdateBy, "system"));
            if (!updated) {
                return;
            }
            batchTaskSlotService.releaseForTask(extractTaskService.selectRightHandExtractTaskById(taskId));
        } finally {
            releaseWorkflowLock(lock);
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("totalCount", terminalItems.size());
        payload.put("successCount", (int) succeeded);
        payload.put("failCount", (int) failed);
        payload.put("items", toItemMaps(terminalItems));
        try {
            if (TASK_STATUS_SUCCEEDED.equals(finalStatus)) {
                sseManager.sendComplete(taskId, payload);
            } else if (TASK_STATUS_PARTIAL_FAILED.equals(finalStatus)) {
                sseManager.sendPartialFailed(taskId, payload, errorMessage);
            } else {
                sseManager.sendError(taskId, errorMessage);
            }
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.32",
                    taskId,
                    ex.getMessage()));
        }
        log.info(Messages.get(
                "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.34",
                taskId,
                finalStatus,
                succeeded,
                failed));
    }

    private void sendLipSyncProgress(Long taskId) {
        RightHandExtractTask parent = loadWorkflowParent(taskId);
        if (!isActiveLipSyncParent(parent)) {
            return;
        }
        List<ItemContext> items = parseItems(parent.getResultData());
        int total = items.size();
        long done = items.stream().filter(ItemContext::finished).count();
        int progress = total == 0
                ? PROGRESS_LIP_SYNC_BASE
                : PROGRESS_LIP_SYNC_BASE + (int) (done * PROGRESS_LIP_SYNC_SPAN / total);
        LipSyncMode mode = Objects.equals(TASK_TYPE_LIP_SYNC_SINGLE, parent.getTaskType())
                ? LipSyncMode.SINGLE
                : LipSyncMode.BATCH;
        if (LipSyncMode.SINGLE == mode) {
            sseManager.sendStepProgress(
                    taskId, mode.sseStage(), progress, STEP_ID_LIP_SYNC, STEP_TITLE_LIP_SYNC, STEP_TOTAL, STEP_TOTAL);
        } else {
            sseManager.sendProgress(taskId, mode.sseStage(), progress, String.format("对口型合成中 %d/%d", done, total));
        }
    }

    private void sendDubSuccessProgress(Long taskId, RightHandAudioRecord audioRecord) {
        RightHandExtractTask parent = loadWorkflowParent(taskId);
        if (!isActiveLipSyncParent(parent)) {
            return;
        }
        List<ItemContext> items = parseItems(parent.getResultData());
        ItemContext item = findItem(items, audioRecord.getStoryboardId());
        if (Objects.isNull(item)) {
            return;
        }
        LipSyncMode mode = Objects.equals(TASK_TYPE_LIP_SYNC_SINGLE, parent.getTaskType())
                ? LipSyncMode.SINGLE
                : LipSyncMode.BATCH;
        int completedDubCount = (int) items.stream()
                .filter(current -> StrUtil.isNotBlank(current.audioUrl)
                        || (current.finished() && Objects.nonNull(current.audioMediaTaskId)))
                .count();
        int index = LipSyncMode.SINGLE == mode ? 0 : Math.max(completedDubCount - 1, 0);
        sendDubProgress(taskId, mode, item, index, items.size());
    }

    private RightHandMediaTask findVideoChild(Long parentTaskId, Long audioRecordId) {
        return mediaTaskService.getOne(
                Wrappers.<RightHandMediaTask>lambdaQuery()
                        .select(RightHandMediaTask::getId, RightHandMediaTask::getStatus)
                        .eq(RightHandMediaTask::getParentTaskId, parentTaskId)
                        .eq(RightHandMediaTask::getBizTaskType, BIZ_TASK_TYPE_LIP_SYNC)
                        .eq(RightHandMediaTask::getBizTaskId, audioRecordId)
                        .orderByDesc(RightHandMediaTask::getId)
                        .last("LIMIT 1"),
                false);
    }

    private void attachMediaChild(Long parentTaskId, Long mediaTaskId) {
        if (Objects.isNull(parentTaskId) || Objects.isNull(mediaTaskId)) {
            return;
        }
        mediaTaskService.update(Wrappers.<RightHandMediaTask>lambdaUpdate()
                .eq(RightHandMediaTask::getId, mediaTaskId)
                .isNull(RightHandMediaTask::getParentTaskId)
                .set(RightHandMediaTask::getParentTaskId, parentTaskId)
                .set(RightHandMediaTask::getUpdateTime, DateUtils.getNowDate())
                .set(RightHandMediaTask::getUpdateBy, "system"));
    }

    private RightHandExtractTask loadWorkflowParent(Long taskId) {
        if (Objects.isNull(taskId)) {
            return null;
        }
        return extractTaskService.getOne(
                Wrappers.<RightHandExtractTask>lambdaQuery()
                        .select(
                                RightHandExtractTask::getId,
                                RightHandExtractTask::getUserId,
                                RightHandExtractTask::getProjectId,
                                RightHandExtractTask::getEpisodeId,
                                RightHandExtractTask::getTaskType,
                                RightHandExtractTask::getStatus,
                                RightHandExtractTask::getModelCode,
                                RightHandExtractTask::getResultData,
                                RightHandExtractTask::getBillingTraceId,
                                RightHandExtractTask::getErrorDetailJson,
                                RightHandExtractTask::getTotalCount)
                        .eq(RightHandExtractTask::getId, taskId)
                        .eq(RightHandExtractTask::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1"),
                false);
    }

    private boolean isActiveLipSyncParent(RightHandExtractTask parent) {
        return Objects.nonNull(parent)
                && (Objects.equals(TASK_TYPE_LIP_SYNC_SINGLE, parent.getTaskType())
                        || Objects.equals(TASK_TYPE_LIP_SYNC_BATCH, parent.getTaskType()))
                && (Objects.equals(TASK_STATUS_PENDING, parent.getStatus())
                        || Objects.equals(TASK_STATUS_PROCESSING, parent.getStatus()));
    }

    private void requireLipSubmissionActive(Long parentTaskId) {
        RightHandExtractTask parent = loadWorkflowParent(parentTaskId);
        if (Objects.nonNull(parent)
                && Objects.equals(TASK_TYPE_LIP_SYNC_BATCH, parent.getTaskType())
                && cancelBatchParentIfRequested(parentTaskId)) {
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
        }
        if (!isActiveLipSyncParent(loadWorkflowParent(parentTaskId))) {
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
        }
    }

    private String requireLipSubmissionTrace(Long parentTaskId) {
        RightHandExtractTask parent = loadWorkflowParent(parentTaskId);
        if (!isActiveLipSyncParent(parent)) {
            throw new BatchTaskExecutionRejectedException();
        }
        if (StrUtil.isBlank(parent.getBillingTraceId())) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.35", parentTaskId));
            throw new ServiceException(Messages.get("error.application_core.rps.queue.batch_task_slot_service.2"));
        }
        return parent.getBillingTraceId();
    }

    private ItemContext loadItem(Long taskId, Long storyboardId) {
        RightHandExtractTask parent = loadWorkflowParent(taskId);
        return Objects.isNull(parent) ? null : findItem(parseItems(parent.getResultData()), storyboardId);
    }

    private ItemContext findItem(List<ItemContext> items, Long storyboardId) {
        for (ItemContext item : items) {
            if (Objects.equals(item.storyboardId, storyboardId)) {
                return item;
            }
        }
        return null;
    }

    private List<ItemContext> parseItems(String resultData) {
        List<ItemContext> items = new ArrayList<>();
        if (StrUtil.isBlank(resultData)) {
            return items;
        }
        try {
            JSONArray array = JSON.parseObject(resultData).getJSONArray("items");
            if (Objects.isNull(array)) {
                return items;
            }
            for (int i = 0; i < array.size(); i++) {
                JSONObject raw = array.getJSONObject(i);
                ItemContext item = new ItemContext();
                item.storyboardId = raw.getLong("storyboardId");
                item.sourceVideoRecordId = raw.getLong("sourceVideoRecordId");
                item.speakerRoles = raw.getList("speakerRoles", String.class);
                item.voiceLibraryId = raw.getLong("voiceLibraryId");
                item.audioRecordId = raw.getLong("audioRecordId");
                item.audioMediaTaskId = raw.getLong("audioMediaTaskId");
                item.audioUrl = raw.getString("audioUrl");
                item.audioDurationMs = raw.getInteger("durationMs");
                item.lipSyncMediaTaskId = raw.getLong("lipSyncMediaTaskId");
                item.lipSyncVideoRecordId = raw.getLong("lipSyncVideoRecordId");
                item.lipSyncVideoUrl = raw.getString("lipSyncVideoUrl");
                item.workflowStage = raw.getString("workflowStage");
                String status = raw.getString("status");
                item.status = TASK_STATUS_PROCESSING.equals(status) ? null : status;
                item.errorMessage = raw.getString("errorMessage");
                item.errorDetailJson = Objects.nonNull(TaskErrorSnapshot.read(raw.toJSONString()))
                        ? TaskErrorSnapshot.write(TaskErrorSnapshot.read(raw.toJSONString()))
                        : null;
                items.add(item);
            }
        } catch (Exception ex) {
            log.error(
                    Messages.get("log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.36"),
                    ex);
        }
        return items;
    }

    private String serializeItems(List<ItemContext> items) {
        try {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("items", toItemMaps(items));
            return OBJECT_MAPPER.writeValueAsString(data);
        } catch (Exception ex) {
            log.error(
                    Messages.get("log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.37"),
                    ex);
            throw new ServiceException(
                    Messages.get("error.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.7"));
        }
    }

    private void persistProcessingItems(Long taskId, List<ItemContext> items) {
        extractTaskService.update(Wrappers.<RightHandExtractTask>lambdaUpdate()
                .eq(RightHandExtractTask::getId, taskId)
                .in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_PROCESSING)
                .set(RightHandExtractTask::getResultData, serializeItems(items))
                .set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate())
                .set(RightHandExtractTask::getUpdateBy, "system"));
    }

    private RLock acquireWorkflowLock(Long taskId) {
        RLock lock = redissonClient.getLock(WORKFLOW_LOCK_PREFIX + taskId);
        try {
            if (!lock.tryLock(WORKFLOW_LOCK_WAIT_SECONDS, WORKFLOW_LOCK_LEASE_SECONDS, TimeUnit.SECONDS)) {
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.38", taskId));
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.8"));
            }
            return lock;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.8"));
        }
    }

    private void releaseWorkflowLock(RLock lock) {
        if (Objects.nonNull(lock) && lock.isHeldByCurrentThread()) {
            lock.unlock();
        }
    }

    private RightHandStoryboard getStoryboardWithOwnerCheck(Long storyboardId, Long userId) {
        RightHandStoryboard storyboard = rightHandStoryboardService.getById(storyboardId);
        if (Objects.isNull(storyboard) || !Objects.equals(DEL_FLAG_NORMAL, storyboard.getDelFlag())) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.39", storyboardId));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.5"));
        }
        if (!Objects.equals(storyboard.getUserId(), userId)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.40",
                    storyboardId,
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.compose.service.impl.episode_final_video_download_service_impl.4"));
        }
        return storyboard;
    }

    private RightHandGenRecord loadStoryboardVideo(RightHandStoryboard storyboard, Long userId) {
        if (Objects.isNull(storyboard.getFinalVideoId())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.41",
                    storyboard.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.8"));
        }
        RightHandGenRecord record = rightHandGenRecordService.getOne(
                Wrappers.<RightHandGenRecord>lambdaQuery()
                        .select(
                                RightHandGenRecord::getId,
                                RightHandGenRecord::getUserId,
                                RightHandGenRecord::getGenType,
                                RightHandGenRecord::getFileUrl,
                                RightHandGenRecord::getVideoDuration,
                                RightHandGenRecord::getDelFlag)
                        .eq(RightHandGenRecord::getId, storyboard.getFinalVideoId())
                        .last("LIMIT 1"),
                false);
        if (Objects.isNull(record)
                || !Objects.equals(DEL_FLAG_NORMAL, record.getDelFlag())
                || !Objects.equals(record.getUserId(), userId)
                || !GenTypeEnum.originalVideoValues().contains(record.getGenType())
                || StrUtil.isBlank(record.getFileUrl())) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.42",
                    storyboard.getId(),
                    storyboard.getFinalVideoId()));
            throw new ServiceException(
                    Messages.get("error.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.8"));
        }
        return record;
    }

    private void assertNoRunningLipSync(Long storyboardId, Long userId) {
        RightHandAudioRecord latest = rightHandAudioRecordService.getOne(
                Wrappers.<RightHandAudioRecord>lambdaQuery()
                        .select(RightHandAudioRecord::getId, RightHandAudioRecord::getSyncMediaTaskId)
                        .eq(RightHandAudioRecord::getStoryboardId, storyboardId)
                        .eq(RightHandAudioRecord::getUserId, userId)
                        .eq(RightHandAudioRecord::getDelFlag, DEL_FLAG_NORMAL)
                        .isNotNull(RightHandAudioRecord::getSyncMediaTaskId)
                        .orderByDesc(RightHandAudioRecord::getId)
                        .last("LIMIT 1"),
                false);
        if (Objects.isNull(latest) || Objects.isNull(latest.getSyncMediaTaskId())) {
            return;
        }
        MediaTaskResponse prevTask = mediaGenerationService.queryTaskLocal(latest.getSyncMediaTaskId());
        if (Objects.nonNull(prevTask)
                && !MediaTaskStatus.SUCCEEDED.name().equals(prevTask.getStatus())
                && !MediaTaskStatus.FAILED.name().equals(prevTask.getStatus())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.43",
                    storyboardId,
                    latest.getSyncMediaTaskId(),
                    prevTask.getStatus()));
            throw new ServiceException(
                    Messages.get("error.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.5"));
        }
    }

    private cn.tolim.righthand.application.core.platform.domain.RightHandAiModelFuncConfig lipSyncPool() {
        return modelFunctions.getOne(
                Wrappers.<cn.tolim.righthand.application.core.platform.domain.RightHandAiModelFuncConfig>lambdaQuery()
                        .eq(
                                cn.tolim.righthand.application.core.platform.domain.RightHandAiModelFuncConfig
                                        ::getFuncCode,
                                FUNC_LIP_SYNC)
                        .eq(
                                cn.tolim.righthand.application.core.platform.domain.RightHandAiModelFuncConfig
                                        ::getDelFlag,
                                DEL_FLAG_NORMAL));
    }

    private RightHandAiModel resolveLipSyncModel() {
        var pool = lipSyncPool();
        if (pool != null) {
            List<Long> ids = JSON.parseArray(pool.getModelIds(), Long.class);
            if (!STATUS_NORMAL.equals(pool.getStatus()) || ids == null || ids.isEmpty()) {
                throw new ServiceException(Messages.get(
                        "error.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.9"));
            }
            var permitted = modelBusinessBindings.forFunction(FUNC_LIP_SYNC).stream()
                    .filter(binding -> LIP_SYNC_CAPABILITY_CODE.equals(binding.getCapabilityCode()))
                    .map(
                            cn.tolim.righthand.application.core.platform.domain.RightHandAiBusinessModelBinding
                                    ::getModelId)
                    .collect(java.util.stream.Collectors.toSet());
            var candidates = rightHandAiModelService.list(Wrappers.<RightHandAiModel>lambdaQuery()
                    .in(RightHandAiModel::getId, ids)
                    .eq(RightHandAiModel::getStatus, STATUS_NORMAL)
                    .eq(RightHandAiModel::getDelFlag, DEL_FLAG_NORMAL)
                    .orderByDesc(RightHandAiModel::getPriority)
                    .orderByAsc(RightHandAiModel::getId));
            var owners = candidates.stream()
                    .map(RightHandAiModel::getProviderId)
                    .distinct()
                    .toList();
            var enabledOwners = owners.isEmpty()
                    ? java.util.Set.<Long>of()
                    : modelProviders.listByIds(owners).stream()
                            .filter(owner -> STATUS_NORMAL.equals(owner.getStatus())
                                    && DEL_FLAG_NORMAL.equals(owner.getDelFlag()))
                            .map(cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider::getId)
                            .collect(java.util.stream.Collectors.toSet());
            return candidates.stream()
                    .filter(model -> permitted.contains(model.getId()) && enabledOwners.contains(model.getProviderId()))
                    .findFirst()
                    .orElseThrow(() -> new ServiceException(Messages.get(
                            "error.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.10")));
        }
        LambdaQueryWrapper<RightHandAiModel> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandAiModel::getId,
                RightHandAiModel::getModelCode,
                RightHandAiModel::getModelName,
                RightHandAiModel::getPriority,
                RightHandAiModel::getHeartRouteKey);
        wrapper.eq(RightHandAiModel::getModelType, MODEL_TYPE_VIDEO);
        wrapper.eq(RightHandAiModel::getStatus, STATUS_NORMAL);
        wrapper.eq(RightHandAiModel::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.orderByDesc(RightHandAiModel::getPriority);
        List<RightHandAiModel> candidates = rightHandAiModelService.list(wrapper);
        modelCapabilities.hydrate(candidates);
        for (RightHandAiModel model : candidates) {
            try {
                JSONObject capability = JSON.parseObject(model.getCapabilityJson());
                if (Objects.nonNull(capability) && capability.getBooleanValue(CAPABILITY_LIP_SYNC)) {
                    return model;
                }
            } catch (Exception ex) {
                log.warn(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.44",
                        model.getId(),
                        ex.getMessage()));
            }
        }
        log.error(Messages.get("log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.45"));
        throw new ServiceException(
                Messages.get("error.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.11"));
    }

    private LipSyncDrivingAudio resolveDrivingAudio(RightHandGenRecord videoRecord, RightHandAudioRecord audioRecord) {
        String originUrl = mediaUrlResolver.toFullUrl(audioRecord.getAudioUrl());
        Integer audioDurationMs = audioRecord.getDurationMs();
        Integer targetMs = resolvePaddedAudioDurationMs(videoRecord, audioDurationMs);
        if (Objects.equals(targetMs, audioDurationMs)) {
            return new LipSyncDrivingAudio(originUrl, audioDurationMs);
        }
        String paddedUrl = audioSilencePaddingService.padWithSilence(originUrl, targetMs);
        if (StrUtil.isBlank(paddedUrl)) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.46",
                    audioRecord.getId(),
                    audioDurationMs,
                    targetMs));
            return new LipSyncDrivingAudio(originUrl, audioDurationMs);
        }
        log.info(Messages.get(
                "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.47",
                audioRecord.getId(),
                audioDurationMs,
                targetMs));
        return new LipSyncDrivingAudio(paddedUrl, targetMs);
    }

    private Integer resolvePaddedAudioDurationMs(RightHandGenRecord videoRecord, Integer audioDurationMs) {
        if (audioDurationMs == null
                || audioDurationMs <= 0
                || videoRecord.getVideoDuration() == null
                || videoRecord.getVideoDuration() <= 0) {
            return audioDurationMs;
        }
        int targetMs = (int) (videoRecord.getVideoDuration() * MS_PER_SECOND);
        return targetMs - audioDurationMs >= LIP_SYNC_PAD_THRESHOLD_MS ? targetMs : audioDurationMs;
    }

    private record LipSyncDrivingAudio(String url, Integer durationMs) {}

    private Integer resolveLipSyncDurationSeconds(RightHandGenRecord videoRecord, Integer audioDurationMs) {
        Integer seconds = null;
        if (Objects.nonNull(audioDurationMs) && audioDurationMs > 0) {
            seconds = (int) Math.ceil(audioDurationMs / MS_PER_SECOND);
        } else if (Objects.nonNull(videoRecord.getVideoDuration()) && videoRecord.getVideoDuration() > 0) {
            seconds = videoRecord.getVideoDuration().intValue();
        }
        if (Objects.isNull(seconds) || seconds <= 0) {
            return seconds;
        }
        int granularity = LIP_SYNC_BILLING_GRANULARITY_SECONDS;
        return ((seconds + granularity - 1) / granularity) * granularity;
    }

    private void assertFallbackVoicePaired(Long voiceLibraryId, Long voiceModelId, String timbreCode) {
        if (Objects.nonNull(voiceLibraryId)) {
            return;
        }
        boolean hasModelId = Objects.nonNull(voiceModelId);
        boolean hasTimbre = StrUtil.isNotBlank(timbreCode);
        if (hasModelId != hasTimbre) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.48",
                    voiceModelId,
                    timbreCode));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.9"));
        }
    }

    private List<RightHandStoryboard> loadDialogueStoryboards(
            Long projectId, Long episodeId, List<Long> storyboardIds, Long userId) {
        List<Long> ids = null;
        if (CollectionUtil.isNotEmpty(storyboardIds)) {
            ids = storyboardIds.stream().filter(Objects::nonNull).distinct().collect(Collectors.toList());
            if (CollectionUtil.isEmpty(ids)) {
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.49",
                        projectId,
                        episodeId));
                throw new ServiceException(Messages.get(
                        "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
            }
        }
        List<RightHandStoryboard> storyboards =
                rightHandStoryboardService.list(Wrappers.<RightHandStoryboard>lambdaQuery()
                        .select(
                                RightHandStoryboard::getId,
                                RightHandStoryboard::getDialogueText,
                                RightHandStoryboard::getSortOrder,
                                RightHandStoryboard::getFinalVideoId,
                                RightHandStoryboard::getProjectId,
                                RightHandStoryboard::getEpisodeId)
                        .eq(RightHandStoryboard::getProjectId, projectId)
                        .eq(RightHandStoryboard::getEpisodeId, episodeId)
                        .eq(RightHandStoryboard::getUserId, userId)
                        .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL)
                        .in(CollectionUtil.isNotEmpty(ids), RightHandStoryboard::getId, ids)
                        .orderByAsc(RightHandStoryboard::getSortOrder)
                        .orderByAsc(RightHandStoryboard::getId));
        if (CollectionUtil.isNotEmpty(ids) && storyboards.size() != ids.size()) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.50",
                    projectId,
                    episodeId,
                    ids.size(),
                    storyboards.size()));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.5"));
        }
        if (CollectionUtil.isEmpty(storyboards)) {
            return new ArrayList<>();
        }
        return storyboards.stream()
                .filter(s -> StrUtil.isNotBlank(DialogueTextSanitizer.sanitize(s.getDialogueText())))
                .collect(Collectors.toList());
    }

    private Set<Long> loadLipSyncedStoryboardIds(List<RightHandStoryboard> targets, Long userId) {
        Set<Long> storyboardIds =
                targets.stream().map(RightHandStoryboard::getId).collect(Collectors.toSet());
        List<RightHandAudioRecord> lipSynced =
                rightHandAudioRecordService.list(Wrappers.<RightHandAudioRecord>lambdaQuery()
                        .select(RightHandAudioRecord::getStoryboardId)
                        .in(RightHandAudioRecord::getStoryboardId, storyboardIds)
                        .eq(RightHandAudioRecord::getUserId, userId)
                        .eq(RightHandAudioRecord::getDelFlag, DEL_FLAG_NORMAL)
                        .isNotNull(RightHandAudioRecord::getSyncVideoUrl)
                        .ne(RightHandAudioRecord::getSyncVideoUrl, ""));
        return lipSynced.stream()
                .map(RightHandAudioRecord::getStoryboardId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    private Map<Long, RightHandGenRecord> loadAndValidateFinalVideos(List<RightHandStoryboard> targets, Long userId) {
        List<Long> missingVideo = targets.stream()
                .filter(s -> Objects.isNull(s.getFinalVideoId()))
                .map(RightHandStoryboard::getId)
                .collect(Collectors.toList());
        if (CollectionUtil.isNotEmpty(missingVideo)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.51", missingVideo));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.10"));
        }
        Set<Long> videoRecordIds =
                targets.stream().map(RightHandStoryboard::getFinalVideoId).collect(Collectors.toSet());
        List<RightHandGenRecord> records = rightHandGenRecordService.list(Wrappers.<RightHandGenRecord>lambdaQuery()
                .select(
                        RightHandGenRecord::getId, RightHandGenRecord::getUserId,
                        RightHandGenRecord::getFileUrl, RightHandGenRecord::getVideoDuration,
                        RightHandGenRecord::getGenType, RightHandGenRecord::getDelFlag)
                .in(RightHandGenRecord::getId, videoRecordIds));
        Map<Long, RightHandGenRecord> recordById =
                records.stream().collect(Collectors.toMap(RightHandGenRecord::getId, r -> r, (a, b) -> a));

        List<Long> composePointedIds = new ArrayList<>();
        for (RightHandStoryboard storyboard : targets) {
            RightHandGenRecord record = recordById.get(storyboard.getFinalVideoId());
            if (Objects.nonNull(record) && GenTypeEnum.COMPOSE.getValue().equals(record.getGenType())) {
                composePointedIds.add(storyboard.getId());
            }
        }
        Map<Long, RightHandGenRecord> fallbackOriginals = loadLatestOriginalVideos(composePointedIds, userId);

        Map<Long, RightHandGenRecord> result = new HashMap<>();
        for (RightHandStoryboard storyboard : targets) {
            RightHandGenRecord record = recordById.get(storyboard.getFinalVideoId());
            if (Objects.nonNull(record) && GenTypeEnum.COMPOSE.getValue().equals(record.getGenType())) {
                record = fallbackOriginals.get(storyboard.getId());
                if (Objects.isNull(record)) {
                    log.info(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.52",
                            storyboard.getId()));
                    throw new ServiceException(Messages.get(
                            "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.10"));
                }
            }
            if (Objects.isNull(record)
                    || !Objects.equals(DEL_FLAG_NORMAL, record.getDelFlag())
                    || !Objects.equals(userId, record.getUserId())
                    || StrUtil.isBlank(record.getFileUrl())) {
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.53",
                        storyboard.getId(),
                        storyboard.getFinalVideoId()));
                throw new ServiceException(Messages.get(
                        "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.11"));
            }
            if (Objects.isNull(record.getVideoDuration()) || record.getVideoDuration() <= 0) {
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.54",
                        storyboard.getId(),
                        record.getId()));
                throw new ServiceException(
                        Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.8"));
            }
            result.put(storyboard.getId(), record);
        }
        return result;
    }

    private Map<Long, RightHandGenRecord> loadLatestOriginalVideos(List<Long> storyboardIds, Long userId) {
        Map<Long, RightHandGenRecord> result = new HashMap<>();
        if (CollectionUtil.isEmpty(storyboardIds)) {
            return result;
        }
        List<RightHandGenRecord> records = rightHandGenRecordService.list(Wrappers.<RightHandGenRecord>lambdaQuery()
                .select(
                        RightHandGenRecord::getId,
                        RightHandGenRecord::getStoryboardId,
                        RightHandGenRecord::getUserId,
                        RightHandGenRecord::getFileUrl,
                        RightHandGenRecord::getVideoDuration,
                        RightHandGenRecord::getGenType,
                        RightHandGenRecord::getDelFlag)
                .in(RightHandGenRecord::getStoryboardId, storyboardIds)
                .eq(RightHandGenRecord::getUserId, userId)
                .in(RightHandGenRecord::getGenType, GenTypeEnum.originalVideoValues())
                .eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL)
                .isNotNull(RightHandGenRecord::getFileUrl)
                .orderByAsc(RightHandGenRecord::getId));
        for (RightHandGenRecord record : records) {
            if (StrUtil.isNotBlank(record.getFileUrl())) {
                result.put(record.getStoryboardId(), record);
            }
        }
        return result;
    }

    private Map<Long, Long> resolveVoiceBindings(
            List<RightHandStoryboard> targets, Long projectId, Long episodeId, Long userId) {
        Map<Long, Long> result = new HashMap<>();
        List<RightHandRolePropScene> assets = rpsService.list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                .select(RightHandRolePropScene::getId, RightHandRolePropScene::getName)
                .eq(RightHandRolePropScene::getProjectId, projectId)
                .eq(RightHandRolePropScene::getUserId, userId)
                .eq(RightHandRolePropScene::getAssetType, ASSET_TYPE_CHARACTER)
                .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL));
        if (CollectionUtil.isEmpty(assets)) {
            return result;
        }
        Map<String, Long> assetIdByKey = new HashMap<>();
        for (RightHandRolePropScene asset : assets) {
            if (StrUtil.isNotBlank(asset.getName())) {
                assetIdByKey.putIfAbsent(
                        StoryboardImageReferenceResolver.normalizeAssetRefName(asset.getName()), asset.getId());
            }
        }
        Set<Long> assetIds = new LinkedHashSet<>(assetIdByKey.values());
        List<RightHandRoleVoiceBinding> bindings =
                roleVoiceBindingService.list(Wrappers.<RightHandRoleVoiceBinding>lambdaQuery()
                        .select(
                                RightHandRoleVoiceBinding::getAssetId,
                                RightHandRoleVoiceBinding::getEpisodeId,
                                RightHandRoleVoiceBinding::getVoiceLibraryId)
                        .in(RightHandRoleVoiceBinding::getAssetId, assetIds)
                        .eq(RightHandRoleVoiceBinding::getUserId, userId)
                        .and(wrapper -> wrapper.eq(RightHandRoleVoiceBinding::getEpisodeId, episodeId)
                                .or()
                                .eq(RightHandRoleVoiceBinding::getEpisodeId, 0L)
                                .or()
                                .isNull(RightHandRoleVoiceBinding::getEpisodeId))
                        .eq(RightHandRoleVoiceBinding::getStatus, STATUS_NORMAL)
                        .eq(RightHandRoleVoiceBinding::getDelFlag, DEL_FLAG_NORMAL));
        Map<Long, Long> voiceByAssetId = new HashMap<>();
        Map<Long, Boolean> exactByAssetId = new HashMap<>();
        for (RightHandRoleVoiceBinding binding : bindings) {
            if (Objects.isNull(binding.getAssetId()) || Objects.isNull(binding.getVoiceLibraryId())) {
                continue;
            }
            boolean exact = Objects.equals(binding.getEpisodeId(), episodeId);
            if (!voiceByAssetId.containsKey(binding.getAssetId())
                    || (exact && !Boolean.TRUE.equals(exactByAssetId.get(binding.getAssetId())))) {
                voiceByAssetId.put(binding.getAssetId(), binding.getVoiceLibraryId());
                exactByAssetId.put(binding.getAssetId(), exact);
            }
        }
        for (RightHandStoryboard storyboard : targets) {
            List<DialogueSegment> segments = audioReferenceResolver.parse(storyboard.getDialogueText());
            for (DialogueSegment segment : segments) {
                if (segment.isNarration()) {
                    continue;
                }
                Long assetId = lookupAssetId(assetIdByKey, segment);
                if (Objects.nonNull(assetId) && voiceByAssetId.containsKey(assetId)) {
                    result.put(storyboard.getId(), voiceByAssetId.get(assetId));
                }
                break;
            }
        }
        return result;
    }

    private Long lookupAssetId(Map<String, Long> assetIdByKey, DialogueSegment segment) {
        Long hit = null;
        if (StrUtil.isNotBlank(segment.getRoleName())) {
            hit = assetIdByKey.get(StoryboardImageReferenceResolver.normalizeAssetRefName(segment.getRoleName()));
        }
        if (Objects.isNull(hit) && StrUtil.isNotBlank(segment.getRoleRef())) {
            hit = assetIdByKey.get(StoryboardImageReferenceResolver.normalizeAssetRefName(segment.getRoleRef()));
        }
        return hit;
    }

    private void validateVoicesUsable(
            Map<Long, Long> voiceByStoryboardId, Long fallbackVoiceLibraryId, Long fallbackVoiceModelId) {
        Set<Long> voiceIds = new LinkedHashSet<>(voiceByStoryboardId.values());
        if (Objects.nonNull(fallbackVoiceLibraryId)) {
            voiceIds.add(fallbackVoiceLibraryId);
        }
        voiceIds.remove(null);
        Set<Long> modelIds = new LinkedHashSet<>();
        if (CollectionUtil.isNotEmpty(voiceIds)) {
            List<RightHandAiVoiceLibrary> voices =
                    rightHandAiVoiceLibraryService.list(Wrappers.<RightHandAiVoiceLibrary>lambdaQuery()
                            .select(
                                    RightHandAiVoiceLibrary::getId,
                                    RightHandAiVoiceLibrary::getStatus,
                                    RightHandAiVoiceLibrary::getDelFlag,
                                    RightHandAiVoiceLibrary::getOfflineTime,
                                    RightHandAiVoiceLibrary::getModelId)
                            .in(RightHandAiVoiceLibrary::getId, voiceIds));
            Map<Long, RightHandAiVoiceLibrary> voiceById =
                    voices.stream().collect(Collectors.toMap(RightHandAiVoiceLibrary::getId, v -> v, (a, b) -> a));
            long now = System.currentTimeMillis();
            for (Long voiceId : voiceIds) {
                RightHandAiVoiceLibrary voice = voiceById.get(voiceId);
                if (Objects.isNull(voice)
                        || !Objects.equals(DEL_FLAG_NORMAL, voice.getDelFlag())
                        || !Objects.equals(STATUS_NORMAL, voice.getStatus())) {
                    log.info(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.55",
                            voiceId));
                    throw new ServiceException(
                            Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.3"));
                }
                if (Objects.nonNull(voice.getOfflineTime())
                        && voice.getOfflineTime().getTime() <= now) {
                    log.info(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.56",
                            voiceId,
                            voice.getOfflineTime()));
                    throw new ServiceException(
                            Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.27"));
                }
                if (Objects.nonNull(voice.getModelId())) {
                    modelIds.add(voice.getModelId());
                }
            }
        }
        if (Objects.nonNull(fallbackVoiceModelId)) {
            modelIds.add(fallbackVoiceModelId);
        }
        if (CollectionUtil.isEmpty(modelIds)) {
            return;
        }
        List<RightHandAiModel> models = rightHandAiModelService.list(Wrappers.<RightHandAiModel>lambdaQuery()
                .select(RightHandAiModel::getId, RightHandAiModel::getStatus, RightHandAiModel::getModelCode)
                .in(RightHandAiModel::getId, modelIds));
        Map<Long, RightHandAiModel> modelById = models.stream()
                .filter(m -> Objects.equals(STATUS_NORMAL, m.getStatus()))
                .collect(Collectors.toMap(RightHandAiModel::getId, m -> m, (a, b) -> a));
        for (Long modelId : modelIds) {
            if (Objects.isNull(modelById.get(modelId))) {
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.57", modelId));
                throw new ServiceException(Messages.get(
                        "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.12"));
            }
        }
    }

    private List<String> resolveSpeakerRoles(String dialogueText) {
        List<String> roles = new ArrayList<>();
        if (StrUtil.isBlank(dialogueText)) {
            return roles;
        }
        try {
            List<DialogueSegment> segments = audioReferenceResolver.parse(dialogueText);
            Set<String> seen = new LinkedHashSet<>();
            for (DialogueSegment segment : segments) {
                if (segment.isNarration() || StrUtil.isBlank(segment.getRoleName())) {
                    continue;
                }
                seen.add(segment.getRoleName().trim());
            }
            roles.addAll(seen);
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.24",
                    ex.getMessage()));
        }
        return roles;
    }

    private void validateSingleSpeaker(RightHandStoryboard storyboard) {
        List<DialogueSegment> segments = audioReferenceResolver.parse(storyboard.getDialogueText());
        Set<String> speakers = new LinkedHashSet<>();
        for (DialogueSegment segment : segments) {
            String speaker = segment.isNarration()
                    ? "__narration__"
                    : StoryboardImageReferenceResolver.normalizeAssetRefName(
                            StrUtil.blankToDefault(segment.getRoleName(), segment.getRoleRef()));
            speakers.add(speaker);
        }
        if (speakers.size() > 1) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.58",
                    storyboard.getId(),
                    speakers));
            throw new ServiceException(
                    Messages.get("error.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.12"));
        }
    }

    private RightHandExtractTask findActiveTask(Long projectId, Long episodeId, Long userId) {
        return extractTaskService.getOne(
                Wrappers.<RightHandExtractTask>lambdaQuery()
                        .select(
                                RightHandExtractTask::getId,
                                RightHandExtractTask::getStatus,
                                RightHandExtractTask::getTotalCount)
                        .eq(RightHandExtractTask::getProjectId, projectId)
                        .eq(RightHandExtractTask::getEpisodeId, episodeId)
                        .eq(RightHandExtractTask::getUserId, userId)
                        .eq(RightHandExtractTask::getTaskType, TASK_TYPE_LIP_SYNC_BATCH)
                        .in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_PROCESSING)
                        .eq(RightHandExtractTask::getDelFlag, DEL_FLAG_NORMAL)
                        .orderByDesc(RightHandExtractTask::getId)
                        .last("LIMIT 1"),
                false);
    }

    private void failTask(Long taskId, String errorMessage) {
        boolean updated = extractTaskService.update(Wrappers.<RightHandExtractTask>lambdaUpdate()
                .eq(RightHandExtractTask::getId, taskId)
                .in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_PROCESSING)
                .set(RightHandExtractTask::getStatus, TASK_STATUS_FAILED)
                .set(RightHandExtractTask::getErrorMessage, errorMessage)
                .set(RightHandExtractTask::getErrorDetailJson, TaskErrorSnapshot.fromMessage(errorMessage))
                .set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate())
                .set(RightHandExtractTask::getUpdateBy, "system"));
        if (updated) {
            batchTaskSlotService.releaseForTask(extractTaskService.selectRightHandExtractTaskById(taskId));
        }
    }

    private String buildInputSnapshot(
            Long projectId,
            Long episodeId,
            List<RightHandStoryboard> targets,
            LipSyncTtsParams tts,
            boolean overwrite,
            Map<Long, Long> voiceByStoryboardId,
            Map<Long, RightHandGenRecord> sourceVideoByStoryboardId,
            BatchTaskSlotReservation slotReservation) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("projectId", projectId);
        snapshot.put("episodeId", episodeId);
        snapshot.put(
                "storyboardIds",
                targets.stream().map(RightHandStoryboard::getId).collect(Collectors.toList()));
        snapshot.put("fallbackVoiceLibraryId", tts.voiceLibraryId());
        snapshot.put("overwrite", overwrite);
        snapshot.put("resolvedVoices", voiceByStoryboardId);
        Map<Long, Long> sourceVideoIds = new LinkedHashMap<>();
        for (RightHandStoryboard s : targets) {
            RightHandGenRecord record = sourceVideoByStoryboardId.get(s.getId());
            sourceVideoIds.put(s.getId(), Objects.isNull(record) ? null : record.getId());
        }
        snapshot.put("sourceVideoRecordIds", sourceVideoIds);
        batchTaskSlotService.attachSnapshotMetadata(snapshot, slotReservation);
        try {
            return OBJECT_MAPPER.writeValueAsString(snapshot);
        } catch (Exception e) {
            log.error(
                    Messages.get("log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.59"),
                    e);
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
        }
    }

    private List<Map<String, Object>> toItemMaps(List<ItemContext> items) {
        List<Map<String, Object>> result = new ArrayList<>(items.size());
        for (ItemContext ctx : items) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("storyboardId", ctx.storyboardId);
            item.put("speakerRoles", Objects.isNull(ctx.speakerRoles) ? new ArrayList<>() : ctx.speakerRoles);
            item.put("voiceLibraryId", ctx.voiceLibraryId);
            item.put("audioRecordId", ctx.audioRecordId);
            item.put("audioMediaTaskId", ctx.audioMediaTaskId);
            item.put("audioUrl", ctx.audioUrl);
            item.put("durationMs", ctx.audioDurationMs);
            item.put("sourceVideoRecordId", ctx.sourceVideoRecordId);
            item.put("lipSyncMediaTaskId", ctx.lipSyncMediaTaskId);
            item.put("lipSyncVideoRecordId", ctx.lipSyncVideoRecordId);
            item.put("lipSyncVideoUrl", ctx.lipSyncVideoUrl);
            item.put("workflowStage", ctx.workflowStage);
            item.put("status", Objects.isNull(ctx.status) ? TASK_STATUS_PROCESSING : ctx.status);
            item.put("errorMessage", ctx.errorMessage);
            TaskErrorResult error = TaskErrorSnapshot.read(ctx.errorDetailJson);
            if (Objects.nonNull(error)) {
                item.put("errorCode", error.getErrorCode());
                item.put("userMessage", error.getUserMessage());
                item.put("errorType", error.getErrorType());
                item.put("errorSource", error.getErrorSource());
                item.put("retryable", error.isRetryable());
            }
            result.add(item);
        }
        return result;
    }

    private void writeResultData(Long taskId, String status, List<ItemContext> items, String errorMessage) {
        String json;
        try {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("items", toItemMaps(items));
            json = OBJECT_MAPPER.writeValueAsString(data);
        } catch (Exception e) {
            log.warn(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_lip_sync_service_impl.60", taskId),
                    e);
            return;
        }
        String executionTraceId = requireLipSubmissionTrace(taskId);
        batchParentSubmissionGuard.executeManagedBusinessCommit(taskId, executionTraceId, () -> {
            LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
            update.eq(RightHandExtractTask::getId, taskId);
            update.in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_PROCESSING);
            update.set(RightHandExtractTask::getResultData, json);
            if (!TASK_STATUS_PROCESSING.equals(status)) {
                update.set(RightHandExtractTask::getStatus, status);
                update.set(RightHandExtractTask::getErrorMessage, errorMessage)
                        .set(RightHandExtractTask::getErrorDetailJson, TaskErrorSnapshot.fromMessage(errorMessage));
            }
            update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            update.set(RightHandExtractTask::getUpdateBy, "system");
            extractTaskService.update(update);
            return null;
        });
    }
}
