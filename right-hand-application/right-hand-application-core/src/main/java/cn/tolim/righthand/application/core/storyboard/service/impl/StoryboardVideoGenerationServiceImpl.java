package cn.tolim.righthand.application.core.storyboard.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.billing.dto.BillingCalcResult;
import cn.tolim.righthand.application.core.billing.service.BillingPreHoldCalculationService;
import cn.tolim.righthand.application.core.billing.service.BillingQuoteAssembler;
import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.common.error.ErrorNormalizer;
import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.common.error.TaskErrorPresentation;
import cn.tolim.righthand.application.core.common.error.TaskErrorResult;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.enums.CreationModeEnum;
import cn.tolim.righthand.application.core.enums.GenTypeEnum;
import cn.tolim.righthand.application.core.media.constants.KlingConstants;
import cn.tolim.righthand.application.core.media.dto.MediaTaskResponse;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.PreparedMediaBillingInput;
import cn.tolim.righthand.application.core.media.dto.ReferenceAudioInput;
import cn.tolim.righthand.application.core.media.dto.ReferenceVideoInput;
import cn.tolim.righthand.application.core.media.provider.KlingVideoRequestBuilder;
import cn.tolim.righthand.application.core.media.provider.ReferenceImageLimiter;
import cn.tolim.righthand.application.core.media.resolver.ReferenceVideoRecordResolver;
import cn.tolim.righthand.application.core.media.service.IMediaGenerationService;
import cn.tolim.righthand.application.core.media.service.MediaBillingQuotePreparer;
import cn.tolim.righthand.application.core.media.service.MediaTaskArchiveService;
import cn.tolim.righthand.application.core.media.util.MediaTaskPayloadSanitizer;
import cn.tolim.righthand.application.core.media.util.ModelCapabilityResolver;
import cn.tolim.righthand.application.core.media.util.ModelCapabilityValidator;
import cn.tolim.righthand.application.core.media.util.ReferenceVideoTiming;
import cn.tolim.righthand.application.core.model.service.IAiModelBusinessService;
import cn.tolim.righthand.application.core.model.vo.AiModelVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropScene;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneFormImage;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicEpisodeService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskService;
import cn.tolim.righthand.application.core.platform.service.IRightHandGenRecordService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormImageService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneService;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardService;
import cn.tolim.righthand.application.core.rps.queue.BatchParentSubmissionGuard;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskExecutionRejectedException;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskLogicalType;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskSlotReservation;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskSlotService;
import cn.tolim.righthand.application.core.rps.queue.MediaGenFanInSupport;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardAudioPlaceholders;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardPromptAudioReferenceResolver;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardRoleAudioReferenceResolver;
import cn.tolim.righthand.application.core.rps.service.IAssetExtractService;
import cn.tolim.righthand.application.core.rps.service.IRpsFormImageBusinessService.ReferenceEnablePlan;
import cn.tolim.righthand.application.core.rps.sse.AssetExtractSseManager;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoEdgeGenerateRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoFromImageGenerateRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoGenerateRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoGenerateVO;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoGridGenerateRequest;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardVideoGenerationService;
import cn.tolim.righthand.application.core.storyboard.support.StoryboardDurationResolver;
import cn.tolim.righthand.application.core.storyboard.support.StoryboardDurationResolver.Resolution;
import cn.tolim.righthand.application.core.storyboard.support.StoryboardVideoAdvancedOptions;
import cn.tolim.righthand.application.core.storyboard.video.ResolvedReference;
import cn.tolim.righthand.application.core.storyboard.video.VideoReferenceContext;
import cn.tolim.righthand.application.core.storyboard.video.VideoReferencePlan;
import cn.tolim.righthand.application.core.storyboard.video.VideoReferencePlanner;
import cn.tolim.righthand.application.core.tokendance.provider.common.TokenDanceProtocols;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.communal.integration.image.ManagedImageResourceValidator;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class StoryboardVideoGenerationServiceImpl implements IStoryboardVideoGenerationService {
    private static final String FUNC_CODE_STORYBOARD_VIDEO = "main_storyboard_video";

    private static final String FUNC_CODE_STORYBOARD_VIDEO_IMAGE = "main_storyboard_video_image";

    private static final String FUNC_CODE_STORYBOARD_VIDEO_MULTI_PRO = "main_storyboard_video_multi_pro";

    private static final String FUNC_CODE_STORYBOARD_VIDEO_EDGE = "main_storyboard_video_edge";

    private static final String FUNC_CODE_STORYBOARD_VIDEO_GRID = "main_storyboard_video_grid";

    private static final String TASK_TYPE_STORYBOARD_VIDEO_GENERATE = "storyboard_video_generate";

    private static final String BIZ_TASK_TYPE = "storyboard_video_generate";

    private static final String SNAPSHOT_KEY_AUDIO_RECORD_IDS = "referenceAudioRecordIds";

    private static final String SNAPSHOT_KEY_REFERENCE_AUDIO_IDS = "referenceAudioIds";

    private static final String SNAPSHOT_KEY_VIDEO_RECORD_IDS = "referenceVideoRecordIds";

    private static final String TASK_STATUS_PENDING = "PENDING";
    private static final String TASK_STATUS_PROCESSING = "PROCESSING";
    private static final String TASK_STATUS_QUEUED = "QUEUED";
    private static final String TASK_STATUS_SUCCEEDED = "SUCCEEDED";
    private static final String TASK_STATUS_FAILED = "FAILED";
    private static final String TASK_STATUS_CANCELLED = "CANCELLED";
    private static final String TASK_STATUS_PARTIAL_FAILED = "PARTIAL_FAILED";

    private static final String DIRECTION_MULTI = "multi";
    private static final String DIRECTION_IMAGE = "image";
    private static final String DIRECTION_EDGE = "edge";
    private static final String DIRECTION_GRID = "grid";

    private static final String MODEL_TYPE_VIDEO = "video";

    private static final String DEL_FLAG_NORMAL = "0";

    private static final int SELECTED_NO = 0;
    private static final int SELECTED_YES = 1;

    private static final String GEN_TYPE_I2V = "i2v";

    private static final String GEN_TYPE_EDGE = "edge";

    private static final List<String> VIDEO_MUTEX_GEN_TYPES = List.of(
            GenTypeEnum.I2V.getValue(),
            GenTypeEnum.MULTI.getValue(),
            GenTypeEnum.EDGE.getValue(),
            GenTypeEnum.UPLOAD_VIDEO.getValue());

    private static final int MAX_PROMPT_LENGTH = 20_000;

    private static final int MAX_USER_INPUT_LENGTH = 500;

    private static final int MIN_COUNT = 1;
    private static final int MAX_COUNT = 4;

    private static final int MAX_BATCH_SHOTS = 20;

    private static final int MAX_RUN_NO = 999;

    private static final int MAX_REFERENCE_IMAGES = 8;

    private static final Pattern REF_PATTERN = Pattern.compile("@图片(\\d+)\\[([^\\]]+)\\]");

    private static final String FORM_LOCK_PREFIX = "asset:form:lock:";

    private static final long FORM_LOCK_TTL_SECONDS = 90L * 60L;

    private static final long LOCK_INFLIGHT_GRACE_MS = 120_000L;

    private static final Set<String> VIDEO_IN_PROGRESS_STATUSES =
            Set.of("INIT", "PENDING", "QUEUED", "PROCESSING", "WAIT_POLL", "WAIT_CALLBACK");

    private static final int PROGRESS_SUBMIT_BASE = 5;
    private static final int PROGRESS_SUBMIT_SPAN = 25;
    private static final int PROGRESS_FANIN_BASE = 30;
    private static final int PROGRESS_FANIN_SPAN = 69;
    private static final int PROGRESS_CAP = 99;

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final org.springframework.data.redis.core.script.DefaultRedisScript<Long> SHOT_LOCK_RELEASE_SCRIPT =
            new org.springframework.data.redis.core.script.DefaultRedisScript<>(
                    "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
                    Long.class);

    private static final org.springframework.data.redis.core.script.DefaultRedisScript<Long> SHOT_LOCK_RENEW_SCRIPT =
            new org.springframework.data.redis.core.script.DefaultRedisScript<>(
                    "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('expire', KEYS[1], "
                            + FORM_LOCK_TTL_SECONDS + ") else return 0 end",
                    Long.class);

    private static final class ShotLock {
        final String key;
        final String token;

        ShotLock(String key, String token) {
            this.key = key;
            this.token = token;
        }
    }

    @Autowired
    private cn.tolim.righthand.application.core.rps.assembler.StoryboardSceneContextAssembler
            plannedSceneContextAssembler;

    @Autowired
    private RedisCache redisCache;

    @Autowired
    private IRightHandExtractTaskService extractTaskService;

    @Autowired
    private IRightHandStoryboardService rightHandStoryboardService;

    @Autowired
    private IMediaGenerationService mediaGenerationService;

    @Autowired
    private MediaBillingQuotePreparer mediaBillingQuotePreparer;

    @Autowired
    private BillingPreHoldCalculationService billingPreHoldCalculationService;

    @Autowired
    private BillingQuoteAssembler billingQuoteAssembler;

    @Autowired
    private MediaTaskArchiveService mediaTaskArchiveService;

    @Autowired
    private IRightHandRolePropSceneFormImageService rolePropSceneFormImageService;

    @Autowired
    private IRightHandRolePropSceneFormService rolePropSceneFormService;

    @Autowired
    private IRightHandRolePropSceneService rolePropSceneService;

    @Autowired
    private StoryboardPromptAudioReferenceResolver promptAudioReferenceResolver;

    @Autowired
    private StoryboardRoleAudioReferenceResolver roleAudioReferenceResolver;

    @Autowired
    private VideoReferencePlanner videoReferencePlanner;

    @Autowired
    private IAiModelConfigService aiModelConfigService;

    @Autowired
    private IAiModelBusinessService aiModelBusinessService;

    @Autowired
    private IRightHandGenRecordService rightHandGenRecordService;

    @Autowired
    private ReferenceVideoRecordResolver referenceVideoRecordResolver;

    @Autowired
    private RightHandMediaTaskMapper rightHandMediaTaskMapper;

    @Autowired
    private IAssetExtractService assetExtractService;

    @Autowired
    private BatchTaskSlotService batchTaskSlotService;

    @Autowired
    private BatchParentSubmissionGuard batchParentSubmissionGuard;

    @Autowired
    private cn.tolim.righthand.application.core.rps.queue.TaskQueueService taskQueueService;

    @Autowired
    private AssetExtractSseManager sseManager;

    @Autowired
    private cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver mediaUrlResolver;

    @Autowired
    private ManagedImageResourceValidator managedImageResourceValidator;

    @Autowired
    private cn.tolim.righthand.application.core.rps.service.IRpsFormImageBusinessService rpsFormImageBusinessService;

    @Autowired
    private IRightHandComicEpisodeService rightHandComicEpisodeService;

    @Autowired
    private IRightHandComicProjectService rightHandComicProjectService;

    @Autowired
    private cn.tolim.righthand.application.core.billing.service.IAccountUpdateService accountUpdateService;

    @Override
    public StoryboardVideoGenerateVO generateVideo(StoryboardVideoGenerateRequest request, Long userId) {
        return generateVideo(request, userId, false);
    }

    @Override
    public StoryboardVideoGenerateVO generateVideo(
            StoryboardVideoGenerateRequest request, Long userId, boolean batchMode) {
        return generateVideo(request, userId, batchMode, null);
    }

    @Override
    public StoryboardVideoGenerateVO generateVideo(
            StoryboardVideoGenerateRequest request,
            Long userId,
            boolean batchMode,
            BatchTaskSlotReservation slotReservation) {
        validateUserId(userId);
        List<Long> ids = validateBatchRequestMulti(request);
        boolean single = ids.size() == 1;
        int perShotCount = single ? clampCount(request.getCount()) : 1;

        log.info(Messages.get(
                "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.1",
                userId,
                ids.size(),
                single,
                perShotCount,
                request.getModelName(),
                StrUtil.isNotBlank(request.getVideoPrompt())));

        String creationMode = resolveCreationModeForBatch(ids, userId);
        String funcCode = CreationModeEnum.PRO.getValue().equals(creationMode)
                ? FUNC_CODE_STORYBOARD_VIDEO_MULTI_PRO
                : FUNC_CODE_STORYBOARD_VIDEO;
        AiModelConfigVo modelConfig = requireMultiVideoModel(request, funcCode);
        String modelCode = modelConfig.getModelCode();
        Long modelId = modelConfig.getId();
        Integer requestedDuration =
                Boolean.TRUE.equals(modelConfig.getSupportsDuration()) ? request.getDurationSeconds() : null;
        String resolvedAspectRatio = resolveAspectRatioForBatch(request.getAspectRatio(), ids, userId, modelConfig);
        String resolvedResolution = resolveResolution(request.getResolution(), modelConfig);

        final boolean singleFinal = single;
        final int perShotCountFinal = perShotCount;
        boolean batchWorkflow = batchMode || !single;
        return submitBatch(
                userId,
                ids,
                single,
                perShotCount,
                batchWorkflow,
                batchWorkflow,
                modelCode,
                modelConfig,
                modelId,
                resolvedAspectRatio,
                resolvedResolution,
                requestedDuration,
                request.getGenerateAudio(),
                request.getUserInputText(),
                funcCode,
                DIRECTION_MULTI,
                slotReservation,
                sb -> prepareMultiShot(
                        sb, singleFinal, request, modelConfig, userId, perShotCountFinal, null, null, true, true));
    }

    @Override
    public BillingQuoteVO quoteVideo(StoryboardVideoGenerateRequest request, Long userId) {
        validateUserId(userId);
        List<Long> ids = validateBatchRequestMulti(request);
        boolean single = ids.size() == 1;
        String creationMode = resolveCreationModeForBatch(ids, userId);
        String funcCode = CreationModeEnum.PRO.getValue().equals(creationMode)
                ? FUNC_CODE_STORYBOARD_VIDEO_MULTI_PRO
                : FUNC_CODE_STORYBOARD_VIDEO;
        AiModelConfigVo modelConfig = requireMultiVideoModel(request, funcCode);
        int perShotCount = single ? clampCount(request.getCount()) : 1;
        return quotePreparedVideoBatch(
                "STORYBOARD_VIDEO",
                userId,
                ids,
                single,
                single ? clampCount(request.getCount()) : 1,
                modelConfig,
                resolveAspectRatioForBatch(request.getAspectRatio(), ids, userId, modelConfig),
                resolveResolution(request.getResolution(), modelConfig),
                Boolean.TRUE.equals(modelConfig.getSupportsDuration()) ? request.getDurationSeconds() : null,
                request.getGenerateAudio(),
                DIRECTION_MULTI,
                false,
                storyboard -> prepareMultiShot(
                        storyboard, single, request, modelConfig, userId, perShotCount, null, null, false, false));
    }

    @Override
    public BillingQuoteVO quotePlannedVideo(StoryboardVideoGenerateRequest request, Long userId) {
        validateUserId(userId);
        List<Long> ids = validateBatchRequestMulti(request);
        boolean single = ids.size() == 1;
        String creationMode = resolveCreationModeForBatch(ids, userId);
        String funcCode = CreationModeEnum.PRO.getValue().equals(creationMode)
                ? FUNC_CODE_STORYBOARD_VIDEO_MULTI_PRO
                : FUNC_CODE_STORYBOARD_VIDEO;
        AiModelConfigVo modelConfig = requireMultiVideoModel(request, funcCode);
        int perShotCount = single ? clampCount(request.getCount()) : 1;
        return quotePreparedVideoBatch(
                "STORYBOARD_VIDEO",
                userId,
                ids,
                single,
                perShotCount,
                modelConfig,
                resolveAspectRatioForBatch(request.getAspectRatio(), ids, userId, modelConfig),
                resolveResolution(request.getResolution(), modelConfig),
                Boolean.TRUE.equals(modelConfig.getSupportsDuration()) ? request.getDurationSeconds() : null,
                request.getGenerateAudio(),
                DIRECTION_MULTI,
                true,
                storyboard -> preparePlannedMultiShot(storyboard, single, request, modelConfig, userId, perShotCount));
    }

    @Override
    public BillingQuoteVO quoteVideoFromImage(StoryboardVideoFromImageGenerateRequest request, Long userId) {
        validateUserId(userId);
        List<Long> ids = validateBatchRequestImage(request);
        boolean single = ids.size() == 1;
        AiModelConfigVo modelConfig =
                requireVideoModel(request.getModelName(), FUNC_CODE_STORYBOARD_VIDEO_IMAGE, "image_to_video");
        if (!Boolean.TRUE.equals(modelConfig.getSupportsImageInput())) {
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.1"));
        }
        int perShotCount = single ? clampCount(request.getCount()) : 1;
        return quotePreparedVideoBatch(
                "STORYBOARD_VIDEO_IMAGE",
                userId,
                ids,
                single,
                perShotCount,
                modelConfig,
                resolveAspectRatioForBatch(request.getAspectRatio(), ids, userId, modelConfig),
                resolveResolution(request.getResolution(), modelConfig),
                Boolean.TRUE.equals(modelConfig.getSupportsDuration()) ? request.getDurationSeconds() : null,
                request.getGenerateAudio(),
                DIRECTION_IMAGE,
                false,
                storyboard -> prepareImageShot(
                        storyboard, single, request, modelConfig, userId, perShotCount, null, false, false));
    }

    @Override
    public BillingQuoteVO quotePlannedVideoFromImage(StoryboardVideoFromImageGenerateRequest request, Long userId) {
        validateUserId(userId);
        List<Long> ids = validateBatchRequestImage(request);
        boolean single = ids.size() == 1;
        AiModelConfigVo modelConfig =
                requireVideoModel(request.getModelName(), FUNC_CODE_STORYBOARD_VIDEO_IMAGE, "image_to_video");
        if (!Boolean.TRUE.equals(modelConfig.getSupportsImageInput())) {
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.1"));
        }
        int perShotCount = single ? clampCount(request.getCount()) : 1;
        return quotePreparedVideoBatch(
                "STORYBOARD_VIDEO_IMAGE",
                userId,
                ids,
                single,
                perShotCount,
                modelConfig,
                resolveAspectRatioForBatch(request.getAspectRatio(), ids, userId, modelConfig),
                resolveResolution(request.getResolution(), modelConfig),
                Boolean.TRUE.equals(modelConfig.getSupportsDuration()) ? request.getDurationSeconds() : null,
                request.getGenerateAudio(),
                DIRECTION_IMAGE,
                true,
                storyboard -> preparePlannedImageShot(storyboard, single, request, modelConfig, userId, perShotCount));
    }

    @Override
    public BillingQuoteVO quoteVideoFromGrid(StoryboardVideoGridGenerateRequest request, Long userId) {
        validateUserId(userId);
        List<Long> ids = validateBatchRequestGrid(request);
        boolean single = ids.size() == 1;
        String creationMode = resolveCreationModeForBatch(ids, userId);
        if (!CreationModeEnum.AUTO_GRID.getValue().equals(creationMode)) {
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.2"));
        }
        AiModelConfigVo modelConfig = requireVideoModel(request.getModelName(), FUNC_CODE_STORYBOARD_VIDEO_GRID);
        if (!Boolean.TRUE.equals(modelConfig.getSupportsImageInput())) {
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.1"));
        }
        int perShotCount = single ? clampCount(request.getCount()) : 1;
        StoryboardVideoFromImageGenerateRequest imageRequest = new StoryboardVideoFromImageGenerateRequest();
        imageRequest.setVideoPrompt(single ? request.getVideoPrompt() : null);
        imageRequest.setGenerateAudio(request.getGenerateAudio());
        imageRequest.setReferenceAudioRecordIds(single ? request.getReferenceAudioRecordIds() : null);
        imageRequest.setReferenceAudioIds(single ? request.getReferenceAudioIds() : null);
        imageRequest.setUserInputText(request.getUserInputText());
        imageRequest.setModelParameters(request.getModelParameters());
        return quotePreparedVideoBatch(
                "STORYBOARD_VIDEO_GRID",
                userId,
                ids,
                single,
                perShotCount,
                modelConfig,
                resolveAspectRatioForBatch(request.getAspectRatio(), ids, userId, modelConfig),
                resolveResolution(request.getResolution(), modelConfig),
                Boolean.TRUE.equals(modelConfig.getSupportsDuration()) ? request.getDurationSeconds() : null,
                request.getGenerateAudio(),
                DIRECTION_GRID,
                false,
                storyboard -> prepareImageShot(
                        storyboard, single, imageRequest, modelConfig, userId, perShotCount, null, false, false));
    }

    @Override
    public BillingQuoteVO quotePlannedVideoFromGrid(StoryboardVideoGridGenerateRequest request, Long userId) {
        validateUserId(userId);
        List<Long> ids = validateBatchRequestGrid(request);
        boolean single = ids.size() == 1;
        String creationMode = resolveCreationModeForBatch(ids, userId);
        if (!CreationModeEnum.AUTO_GRID.getValue().equals(creationMode)) {
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.2"));
        }
        AiModelConfigVo modelConfig = requireVideoModel(request.getModelName(), FUNC_CODE_STORYBOARD_VIDEO_GRID);
        if (!Boolean.TRUE.equals(modelConfig.getSupportsImageInput())) {
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.1"));
        }
        int perShotCount = single ? clampCount(request.getCount()) : 1;
        StoryboardVideoFromImageGenerateRequest imageRequest = new StoryboardVideoFromImageGenerateRequest();
        imageRequest.setGenerateAudio(request.getGenerateAudio());
        imageRequest.setReferenceAudioRecordIds(single ? request.getReferenceAudioRecordIds() : null);
        imageRequest.setReferenceAudioIds(single ? request.getReferenceAudioIds() : null);
        imageRequest.setModelParameters(request.getModelParameters());
        return quotePreparedVideoBatch(
                "STORYBOARD_VIDEO_GRID",
                userId,
                ids,
                single,
                perShotCount,
                modelConfig,
                resolveAspectRatioForBatch(request.getAspectRatio(), ids, userId, modelConfig),
                resolveResolution(request.getResolution(), modelConfig),
                Boolean.TRUE.equals(modelConfig.getSupportsDuration()) ? request.getDurationSeconds() : null,
                request.getGenerateAudio(),
                DIRECTION_GRID,
                true,
                storyboard ->
                        preparePlannedImageShot(storyboard, single, imageRequest, modelConfig, userId, perShotCount));
    }

    @Override
    public BillingQuoteVO quoteVideoFromEdge(StoryboardVideoEdgeGenerateRequest request, Long userId) {
        validateUserId(userId);
        List<Long> ids = validateBatchRequestEdge(request);
        boolean single = ids.size() == 1;
        AiModelConfigVo modelConfig =
                requireVideoModel(request.getModelName(), FUNC_CODE_STORYBOARD_VIDEO_EDGE, "start_end_to_video");
        if (!Boolean.TRUE.equals(modelConfig.getSupportsLastFrame())) {
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.3"));
        }
        Map<Long, EdgeResolved> edgeMap = buildEdgeResolvedMap(request);
        int perShotCount = single ? clampCount(request.getCount()) : 1;
        return quotePreparedVideoBatch(
                "STORYBOARD_VIDEO_EDGE",
                userId,
                ids,
                single,
                perShotCount,
                modelConfig,
                resolveAspectRatioForBatch(request.getAspectRatio(), ids, userId, modelConfig),
                resolveResolution(request.getResolution(), modelConfig),
                Boolean.TRUE.equals(modelConfig.getSupportsDuration()) ? request.getDurationSeconds() : null,
                request.getGenerateAudio(),
                DIRECTION_EDGE,
                false,
                storyboard -> prepareEdgeShot(
                        storyboard, single, request, edgeMap, modelConfig, userId, perShotCount, false, false));
    }

    private AiModelConfigVo requireVideoModel(String requestedModelCode, String funcCode) {
        return requireVideoModel(requestedModelCode, funcCode, null);
    }

    private AiModelConfigVo requireResumeVideoModel(
            String modelCode, String funcCode, String direction, String capability) {
        if (DIRECTION_GRID.equals(direction) && (StrUtil.isBlank(capability) || "image_to_video".equals(capability))) {
            return requireVideoModel(modelCode, funcCode);
        }
        return requireVideoModel(modelCode, funcCode, capability);
    }

    static boolean allowsImplicitRoleAudio(AiModelConfigVo model, Boolean generateAudio) {
        if (Boolean.FALSE.equals(generateAudio)) return false;
        JsonNode capability = ModelCapabilityResolver.parseCapability(model.getCapabilityJson());
        if (capability == null
                || !cn.tolim.righthand.application.core.media.provider.ReferenceAudioLimiter.readCapability(model)
                        .isSupported()) return false;
        if (capability.has("supportsReferenceAudio")
                && !capability.path("supportsReferenceAudio").asBoolean()) return false;
        if (capability.has("maxReferenceAudios")
                && capability.path("maxReferenceAudios").asInt(-1) == 0) return false;
        String scene = cn.tolim.righthand.application.core.media.util.ModelInputCapabilityValidator.videoScene(
                model, new MediaVideoGenerateRequest());
        for (JsonNode rule : List.of(capability, capability.path("sceneRules").path(scene))) {
            JsonNode allowed = rule.path("allowedInputs");
            if (allowed.isArray()) {
                boolean audioAllowed = false;
                for (JsonNode value : allowed) {
                    if (Set.of("audio", "referenceaudio", "reference_audio")
                            .contains(value.asText().toLowerCase(java.util.Locale.ROOT))) audioAllowed = true;
                }
                if (!audioAllowed) return false;
            }
        }
        return true;
    }

    static boolean sameEditorPrompt(String submitted, String stored) {
        return Objects.equals(normalizeEditorWhitespace(submitted), normalizeEditorWhitespace(stored));
    }

    private static String normalizeEditorWhitespace(String prompt) {
        return prompt == null ? null : prompt.replace('\u00a0', ' ').replace("\r\n", "\n");
    }

    private String normalizeStoredPromptForModel(
            String prompt, RightHandStoryboard storyboard, AiModelConfigVo model, Boolean generateAudio, Long userId) {
        if (allowsImplicitRoleAudio(model, generateAudio)) {
            String normalized =
                    roleAudioReferenceResolver.normalizeStoredVideoPrompt(prompt, storyboard.getDialogueText());
            return hasPersonalVoiceReferences(prompt, storyboard, userId) ? prompt : normalized;
        }
        if (hasPersonalVoiceReferences(prompt, storyboard, userId)) return prompt;
        return roleAudioReferenceResolver.alignPromptToResolvedRoleReferences(
                prompt, storyboard.getDialogueText(), List.of());
    }

    private boolean hasPersonalVoiceReferences(String prompt, RightHandStoryboard storyboard, Long userId) {
        if (!StoryboardAudioPlaceholders.contains(prompt)) return false;
        var resolved = promptAudioReferenceResolver.resolve(
                prompt, storyboard.getProjectId(), storyboard.getEpisodeId(), userId, List.of(), List.of());
        return !resolved.getUnavailablePersonalVoices().isEmpty()
                || resolved.getAudioReferences().stream()
                        .anyMatch(audio -> ReferenceAudioInput.SOURCE_PERSONAL_VOICE.equals(audio.getSourceType()));
    }

    private static String multiCapability(StoryboardVideoGenerateRequest request) {
        if (request != null && StrUtil.isNotBlank(request.getCapabilityCode())) {
            return StrUtil.trim(request.getCapabilityCode()).toLowerCase(java.util.Locale.ROOT);
        }
        String taskType = request == null ? null : request.getOmniReferenceTaskType();
        return "edit".equals(taskType) ? "video_edit" : "extend".equals(taskType) ? "video_extend" : null;
    }

    private AiModelConfigVo requireMultiVideoModel(StoryboardVideoGenerateRequest request, String funcCode) {
        String requested = multiCapability(request);
        AiModelConfigVo selected = requireVideoModel(request.getModelName(), funcCode, requested);
        boolean dmcH3 = "dmc-h3-video".equals(selected.getProtocol());
        boolean tokenDanceH3 = TokenDanceProtocols.isTokenDance(selected.getProviderCode())
                && TokenDanceProtocols.matches(TokenDanceProtocols.MINIMAX_VIDEO_GENERATION_V2, selected.getProtocol());
        boolean implicitReference = dmcH3 && hasMultiReferenceSelection(request)
                || tokenDanceH3 && hasTokenDanceReferenceSelection(request);
        if (requested != null || !implicitReference) {
            return selected;
        }
        return requireVideoModel(request.getModelName(), funcCode, "reference_to_video");
    }

    private static boolean hasMultiReferenceSelection(StoryboardVideoGenerateRequest request) {
        if (request == null) return false;
        if (request.getBaseImageRecordId() != null
                || request.getReferenceOverrides() != null
                        && !request.getReferenceOverrides().isEmpty()
                || request.getReferenceAudioRecordIds() != null
                        && !request.getReferenceAudioRecordIds().isEmpty()
                || request.getReferenceAudioIds() != null
                        && !request.getReferenceAudioIds().isEmpty()
                || request.getReferenceVideoRecordIds() != null
                        && !request.getReferenceVideoRecordIds().isEmpty()) {
            return true;
        }
        String prompt = request.getVideoPrompt();
        return StrUtil.isNotBlank(prompt)
                && (prompt.contains("@图片")
                        || prompt.contains("<Picture ")
                        || prompt.contains("<Video ")
                        || prompt.contains("<Audio "));
    }

    private static boolean hasTokenDanceReferenceSelection(StoryboardVideoGenerateRequest request) {
        if (request == null) return false;
        if (request.getReferenceOverrides() != null
                        && !request.getReferenceOverrides().isEmpty()
                || request.getReferenceAudioRecordIds() != null
                        && !request.getReferenceAudioRecordIds().isEmpty()
                || request.getReferenceAudioIds() != null
                        && !request.getReferenceAudioIds().isEmpty()
                || request.getReferenceVideoRecordIds() != null
                        && !request.getReferenceVideoRecordIds().isEmpty()) {
            return true;
        }
        String prompt = request.getVideoPrompt();
        return StrUtil.isNotBlank(prompt)
                && (prompt.contains("@图片")
                        || prompt.contains("<Picture ")
                        || prompt.contains("<Video ")
                        || prompt.contains("<Audio "));
    }

    private AiModelConfigVo requireVideoModel(String requestedModelCode, String funcCode, String capability) {
        String modelCode = resolveModelCode(requestedModelCode, funcCode);
        AiModelConfigVo modelConfig;
        try {
            modelConfig = aiModelConfigService.selectForBusiness(modelCode, funcCode, capability);
        } catch (ServiceException exception) {
            boolean compatibleVideoToVideoAlias = ("video_edit".equals(capability) || "video_extend".equals(capability))
                    && "业务未绑定此能力".equals(exception.getMessage());
            if (!compatibleVideoToVideoAlias) {
                throw exception;
            }
            modelConfig = aiModelConfigService.selectForBusiness(modelCode, funcCode, "video_to_video");
        }
        if (modelConfig == null && ("video_edit".equals(capability) || "video_extend".equals(capability))) {
            modelConfig = aiModelConfigService.selectForBusiness(modelCode, funcCode, "video_to_video");
        }
        if (modelConfig == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.model.canvas_model_library_service.2"));
        }
        cn.tolim.righthand.application.core.media.provider.VideoProviderConfigurationValidator.validate(modelConfig);
        return modelConfig;
    }

    private BillingQuoteVO quotePreparedVideoBatch(
            String quoteType,
            Long userId,
            List<Long> ids,
            boolean single,
            int perShotCount,
            AiModelConfigVo modelConfig,
            String aspectRatio,
            String resolution,
            Integer requestedDurationSeconds,
            Boolean requestedGenerateAudio,
            String direction,
            boolean plannedPrompt,
            ShotPreparer preparer) {
        Boolean generateAudio = resolveGenerateAudioOrDefault(modelConfig, requestedGenerateAudio);
        assertGenerateAudioAllowed(modelConfig, generateAudio);
        List<BillingQuoteVO> items = new ArrayList<>();
        try {
            for (Long id : ids) {
                RightHandStoryboard storyboard = loadAndCheckStoryboard(id, userId);
                PreparedShot shot = preparer.prepare(storyboard);
                boolean useRecommended = usesStoryboardRecommendedDuration(direction, storyboard);
                Integer recommended = useRecommended
                        ? StoryboardDurationResolver.parseRecommendedDuration(storyboard.getScriptParams())
                        : null;
                Resolution duration = Boolean.TRUE.equals(modelConfig.getSupportsDuration())
                        ? StoryboardDurationResolver.resolve(
                                requestedDurationSeconds, recommended, useRecommended, single, modelConfig)
                        : new Resolution(null, null);
                MediaVideoGenerateRequest media = buildVideoMediaRequest(
                        storyboard,
                        shot,
                        modelConfig,
                        userId,
                        aspectRatio,
                        resolution,
                        duration.durationSeconds(),
                        generateAudio,
                        Map.of());
                PreparedMediaBillingInput prepared = plannedPrompt
                        ? mediaBillingQuotePreparer.preparePlannedVideoBilling(media)
                        : mediaBillingQuotePreparer.prepareVideoBilling(media);
                BillingCalcResult result =
                        billingPreHoldCalculationService.calculate(prepared.modelConfig(), prepared.billingInput());
                if (result == null || !result.isMatched()) {
                    throw new ServiceException(
                            result == null
                                    ? Messages.get(
                                            "error.application_core.billing.service.impl.billing_facade_service_impl.4")
                                    : result.getErrorMessage());
                }
                BillingQuoteVO item =
                        billingQuoteAssembler.single(quoteType, prepared.modelConfig(), result, perShotCount);
                items.add(plannedPrompt ? billingQuoteAssembler.asEstimated(item) : item);
            }
        } catch (ReferenceAudioValidationException e) {
            throw new ServiceException(e.getMessage());
        }
        return billingQuoteAssembler.aggregate(quoteType, items);
    }

    private String resolveCreationMode(Long projectId, Long episodeId) {
        if (Objects.nonNull(episodeId) && episodeId > 0) {
            RightHandComicEpisode episode = rightHandComicEpisodeService
                    .list(Wrappers.<RightHandComicEpisode>lambdaQuery()
                            .select(RightHandComicEpisode::getId, RightHandComicEpisode::getCreationMode)
                            .eq(RightHandComicEpisode::getId, episodeId)
                            .last("limit 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (Objects.nonNull(episode) && StrUtil.isNotBlank(episode.getCreationMode())) {
                return episode.getCreationMode().trim();
            }
        }
        if (Objects.nonNull(projectId) && projectId > 0) {
            RightHandComicProject project = rightHandComicProjectService
                    .list(Wrappers.<RightHandComicProject>lambdaQuery()
                            .select(RightHandComicProject::getId, RightHandComicProject::getDefaultCreationMode)
                            .eq(RightHandComicProject::getId, projectId)
                            .last("limit 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (Objects.nonNull(project) && StrUtil.isNotBlank(project.getDefaultCreationMode())) {
                return project.getDefaultCreationMode().trim();
            }
        }
        return "";
    }

    private String resolveCreationModeForBatch(List<Long> ids, Long userId) {
        for (Long id : ids) {
            try {
                RightHandStoryboard sb = loadAndCheckStoryboard(id, userId);
                return resolveCreationMode(sb.getProjectId(), sb.getEpisodeId());
            } catch (RuntimeException ignore) {
            }
        }
        return "";
    }

    private boolean usesStoryboardRecommendedDuration(String direction, RightHandStoryboard storyboard) {
        if (!Objects.equals(DIRECTION_MULTI, direction) && !Objects.equals(DIRECTION_GRID, direction)) {
            return false;
        }
        String creationMode = resolveCreationMode(storyboard.getProjectId(), storyboard.getEpisodeId());
        if (Objects.equals(DIRECTION_GRID, direction)) {
            return Objects.equals(CreationModeEnum.AUTO_GRID.getValue(), creationMode);
        }
        return Objects.equals(CreationModeEnum.MULTI.getValue(), creationMode)
                || Objects.equals(CreationModeEnum.PRO.getValue(), creationMode);
    }

    private String resolveFuncCodeByDirection(String direction) {
        if (DIRECTION_IMAGE.equals(direction)) {
            return FUNC_CODE_STORYBOARD_VIDEO_IMAGE;
        }
        if (DIRECTION_GRID.equals(direction)) {
            return FUNC_CODE_STORYBOARD_VIDEO_GRID;
        }
        if (DIRECTION_EDGE.equals(direction)) {
            return FUNC_CODE_STORYBOARD_VIDEO_EDGE;
        }
        return FUNC_CODE_STORYBOARD_VIDEO;
    }

    private void validateUserId(Long userId) {
        if (Objects.isNull(userId) || userId <= 0) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.2", userId));
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.billing_quote_service_impl.1"));
        }
    }

    @Override
    public StoryboardVideoGenerateVO generateVideoFromImage(
            StoryboardVideoFromImageGenerateRequest request, Long userId) {
        return generateVideoFromImage(request, userId, false);
    }

    @Override
    public StoryboardVideoGenerateVO generateVideoFromImage(
            StoryboardVideoFromImageGenerateRequest request, Long userId, boolean batchMode) {
        return generateVideoFromImage(request, userId, batchMode, null);
    }

    @Override
    public StoryboardVideoGenerateVO generateVideoFromImage(
            StoryboardVideoFromImageGenerateRequest request,
            Long userId,
            boolean batchMode,
            BatchTaskSlotReservation slotReservation) {
        validateUserId(userId);
        List<Long> ids = validateBatchRequestImage(request);
        boolean single = ids.size() == 1;
        int perShotCount = single ? clampCount(request.getCount()) : 1;

        log.info(Messages.get(
                "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.3",
                userId,
                ids.size(),
                single,
                perShotCount,
                request.getModelName(),
                request.getImages() == null ? 0 : request.getImages().size()));

        AiModelConfigVo modelConfig =
                requireVideoModel(request.getModelName(), FUNC_CODE_STORYBOARD_VIDEO_IMAGE, "image_to_video");
        String modelCode = modelConfig.getModelCode();
        if (!Boolean.TRUE.equals(modelConfig.getSupportsImageInput())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.4",
                    modelCode));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.1"));
        }
        Long modelId = modelConfig.getId();
        Integer requestedDuration =
                Boolean.TRUE.equals(modelConfig.getSupportsDuration()) ? request.getDurationSeconds() : null;
        String resolvedAspectRatio = resolveAspectRatioForBatch(request.getAspectRatio(), ids, userId, modelConfig);
        String resolvedResolution = resolveResolution(request.getResolution(), modelConfig);

        final boolean singleFinal = single;
        final int perShotCountFinal = perShotCount;
        boolean batchWorkflow = batchMode || !single;
        return submitBatch(
                userId,
                ids,
                single,
                perShotCount,
                batchWorkflow,
                batchWorkflow,
                modelCode,
                modelConfig,
                modelId,
                resolvedAspectRatio,
                resolvedResolution,
                requestedDuration,
                request.getGenerateAudio(),
                request.getUserInputText(),
                FUNC_CODE_STORYBOARD_VIDEO_IMAGE,
                DIRECTION_IMAGE,
                slotReservation,
                sb -> prepareImageShot(
                        sb, singleFinal, request, modelConfig, userId, perShotCountFinal, null, true, true));
    }

    @Override
    public StoryboardVideoGenerateVO generateVideoFromGrid(StoryboardVideoGridGenerateRequest request, Long userId) {
        return generateVideoFromGrid(request, userId, false);
    }

    @Override
    public StoryboardVideoGenerateVO generateVideoFromGrid(
            StoryboardVideoGridGenerateRequest request, Long userId, boolean batchMode) {
        return generateVideoFromGrid(request, userId, batchMode, null);
    }

    @Override
    public StoryboardVideoGenerateVO generateVideoFromGrid(
            StoryboardVideoGridGenerateRequest request,
            Long userId,
            boolean batchMode,
            BatchTaskSlotReservation slotReservation) {
        validateUserId(userId);
        List<Long> ids = validateBatchRequestGrid(request);
        boolean single = ids.size() == 1;
        int perShotCount = single ? clampCount(request.getCount()) : 1;

        log.info(Messages.get(
                "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.5",
                userId,
                ids.size(),
                single,
                perShotCount,
                request.getModelName()));

        String creationMode = resolveCreationModeForBatch(ids, userId);
        if (!CreationModeEnum.AUTO_GRID.getValue().equals(creationMode)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.6",
                    creationMode));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.2"));
        }

        AiModelConfigVo modelConfig = requireVideoModel(request.getModelName(), FUNC_CODE_STORYBOARD_VIDEO_GRID);
        String modelCode = modelConfig.getModelCode();
        if (!Boolean.TRUE.equals(modelConfig.getSupportsImageInput())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.7",
                    modelCode));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.1"));
        }
        Long modelId = modelConfig.getId();
        Integer requestedDuration =
                Boolean.TRUE.equals(modelConfig.getSupportsDuration()) ? request.getDurationSeconds() : null;
        String resolvedAspectRatio = resolveAspectRatioForBatch(request.getAspectRatio(), ids, userId, modelConfig);
        String resolvedResolution = resolveResolution(request.getResolution(), modelConfig);

        final boolean singleFinal = single;
        final int perShotCountFinal = perShotCount;
        StoryboardVideoFromImageGenerateRequest imageReq = new StoryboardVideoFromImageGenerateRequest();
        imageReq.setVideoPrompt(single ? request.getVideoPrompt() : null);
        imageReq.setGenerateAudio(request.getGenerateAudio());
        imageReq.setReferenceAudioRecordIds(single ? request.getReferenceAudioRecordIds() : null);
        imageReq.setReferenceAudioIds(single ? request.getReferenceAudioIds() : null);
        imageReq.setUserInputText(request.getUserInputText());
        imageReq.setModelParameters(request.getModelParameters());
        boolean batchWorkflow = batchMode || !single;
        return submitBatch(
                userId,
                ids,
                single,
                perShotCount,
                batchWorkflow,
                batchWorkflow,
                modelCode,
                modelConfig,
                modelId,
                resolvedAspectRatio,
                resolvedResolution,
                requestedDuration,
                request.getGenerateAudio(),
                request.getUserInputText(),
                FUNC_CODE_STORYBOARD_VIDEO_GRID,
                DIRECTION_GRID,
                slotReservation,
                sb -> prepareImageShot(
                        sb, singleFinal, imageReq, modelConfig, userId, perShotCountFinal, null, true, true));
    }

    @Override
    public StoryboardVideoGenerateVO generateVideoFromEdge(StoryboardVideoEdgeGenerateRequest request, Long userId) {
        return generateVideoFromEdge(request, userId, false);
    }

    @Override
    public StoryboardVideoGenerateVO generateVideoFromEdge(
            StoryboardVideoEdgeGenerateRequest request, Long userId, boolean batchMode) {
        validateUserId(userId);
        List<Long> ids = validateBatchRequestEdge(request);
        boolean single = ids.size() == 1;
        int perShotCount = single ? clampCount(request.getCount()) : 1;

        log.info(Messages.get(
                "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.8",
                userId,
                ids.size(),
                single,
                perShotCount,
                request.getModelName()));

        AiModelConfigVo modelConfig =
                requireVideoModel(request.getModelName(), FUNC_CODE_STORYBOARD_VIDEO_EDGE, "start_end_to_video");
        String modelCode = modelConfig.getModelCode();
        if (!Boolean.TRUE.equals(modelConfig.getSupportsLastFrame())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.9",
                    modelCode));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.3"));
        }
        Long modelId = modelConfig.getId();
        Integer requestedDuration =
                Boolean.TRUE.equals(modelConfig.getSupportsDuration()) ? request.getDurationSeconds() : null;
        String resolvedAspectRatio = resolveAspectRatioForBatch(request.getAspectRatio(), ids, userId, modelConfig);
        String resolvedResolution = resolveResolution(request.getResolution(), modelConfig);

        Map<Long, EdgeResolved> edgeMap = buildEdgeResolvedMap(request);
        final boolean singleFinal = single;
        final int perShotCountFinal = perShotCount;
        boolean batchWorkflow = batchMode || !single;
        return submitBatch(
                userId,
                ids,
                single,
                perShotCount,
                batchWorkflow,
                batchWorkflow,
                modelCode,
                modelConfig,
                modelId,
                resolvedAspectRatio,
                resolvedResolution,
                requestedDuration,
                request.getGenerateAudio(),
                request.getUserInputText(),
                FUNC_CODE_STORYBOARD_VIDEO_EDGE,
                DIRECTION_EDGE,
                null,
                sb -> prepareEdgeShot(
                        sb, singleFinal, request, edgeMap, modelConfig, userId, perShotCountFinal, true, true));
    }

    private List<Long> validateBatchRequestImage(StoryboardVideoFromImageGenerateRequest request) {
        if (Objects.isNull(request)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.10"));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        List<Long> ids = distinctValidIds(request.getStoryboardIds());
        boolean single = ids.size() == 1;
        validateCountRule(single, request.getCount());
        long explicitImageCount = request.getImages() == null
                ? 0L
                : request.getImages().stream()
                        .filter(StrUtil::isNotBlank)
                        .map(StrUtil::trim)
                        .distinct()
                        .count();
        if (!single && explicitImageCount > 0) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.11",
                    explicitImageCount));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.4"));
        }
        if (explicitImageCount > 1) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.12",
                    explicitImageCount));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.5"));
        }
        if (StrUtil.isNotBlank(request.getVideoPrompt())
                && request.getVideoPrompt().length() > MAX_PROMPT_LENGTH) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.13",
                    request.getVideoPrompt().length()));
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_TOO_LONG,
                    Messages.get("error.application_core.common.error.error_normalizer.1"));
        }
        if (StrUtil.isNotBlank(request.getUserInputText())
                && request.getUserInputText().length() > MAX_USER_INPUT_LENGTH) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.14",
                    request.getUserInputText().length()));
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_TOO_LONG,
                    Messages.get(
                            "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.10"));
        }
        if (Objects.nonNull(request.getDurationSeconds()) && request.getDurationSeconds() <= 0) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.15",
                    request.getDurationSeconds()));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.6"));
        }
        return ids;
    }

    private void persistVideoPromptImage(Long storyboardId, Long userId, String videoPrompt) {
        LambdaUpdateWrapper<RightHandStoryboard> upd = Wrappers.lambdaUpdate();
        upd.eq(RightHandStoryboard::getId, storyboardId);
        upd.eq(RightHandStoryboard::getUserId, userId);
        upd.eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL);
        upd.set(RightHandStoryboard::getVideoPromptImage, videoPrompt);
        upd.set(RightHandStoryboard::getUpdateTime, DateUtils.getNowDate());
        upd.set(RightHandStoryboard::getUpdateBy, String.valueOf(userId));
        rightHandStoryboardService.update(upd);
    }

    private void persistVideoPrompt(Long storyboardId, Long userId, String videoPrompt) {
        LambdaUpdateWrapper<RightHandStoryboard> upd = Wrappers.lambdaUpdate();
        upd.eq(RightHandStoryboard::getId, storyboardId);
        upd.eq(RightHandStoryboard::getUserId, userId);
        upd.eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL);
        upd.set(RightHandStoryboard::getVideoPrompt, videoPrompt);
        upd.set(RightHandStoryboard::getUpdateTime, DateUtils.getNowDate());
        upd.set(RightHandStoryboard::getUpdateBy, String.valueOf(userId));
        rightHandStoryboardService.update(upd);
    }

    private List<Long> validateBatchRequestMulti(StoryboardVideoGenerateRequest request) {
        if (Objects.isNull(request)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.16"));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        List<Long> ids = distinctValidIds(request.getStoryboardIds());
        boolean single = ids.size() == 1;
        StoryboardVideoAdvancedOptions.normalize(request, single);
        validateCountRule(single, request.getCount());
        if (!single && CollectionUtil.isNotEmpty(request.getReferenceVideoRecordIds())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.17",
                    ids.size(),
                    request.getReferenceVideoRecordIds().size()));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.7"));
        }
        if (StrUtil.isNotBlank(request.getVideoPrompt())
                && request.getVideoPrompt().length() > MAX_PROMPT_LENGTH) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.18",
                    request.getVideoPrompt().length()));
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_TOO_LONG,
                    Messages.get("error.application_core.common.error.error_normalizer.1"));
        }
        if (StrUtil.isNotBlank(request.getUserInputText())
                && request.getUserInputText().length() > MAX_USER_INPUT_LENGTH) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.19",
                    request.getUserInputText().length()));
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_TOO_LONG,
                    Messages.get(
                            "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.10"));
        }
        if (Objects.nonNull(request.getDurationSeconds())
                && request.getDurationSeconds() <= 0
                && request.getDurationSeconds() != -1) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.20",
                    request.getDurationSeconds()));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.6"));
        }
        return ids;
    }

    private List<Long> validateBatchRequestGrid(StoryboardVideoGridGenerateRequest request) {
        if (Objects.isNull(request)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.21"));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        List<Long> ids = distinctValidIds(request.getStoryboardIds());
        boolean single = ids.size() == 1;
        validateCountRule(single, request.getCount());
        if (StrUtil.isNotBlank(request.getVideoPrompt())
                && request.getVideoPrompt().length() > MAX_PROMPT_LENGTH) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.22",
                    request.getVideoPrompt().length()));
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_TOO_LONG,
                    Messages.get("error.application_core.common.error.error_normalizer.1"));
        }
        if (StrUtil.isNotBlank(request.getUserInputText())
                && request.getUserInputText().length() > MAX_USER_INPUT_LENGTH) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.23",
                    request.getUserInputText().length()));
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_TOO_LONG,
                    Messages.get(
                            "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.10"));
        }
        if (Objects.nonNull(request.getDurationSeconds()) && request.getDurationSeconds() <= 0) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.24",
                    request.getDurationSeconds()));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.6"));
        }
        return ids;
    }

    private List<Long> validateBatchRequestEdge(StoryboardVideoEdgeGenerateRequest request) {
        if (Objects.isNull(request)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.25"));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        List<Long> ids = distinctValidIds(request.getStoryboardIds());
        boolean single = ids.size() == 1;
        validateCountRule(single, request.getCount());
        if (StrUtil.isNotBlank(request.getVideoPrompt())
                && request.getVideoPrompt().length() > MAX_PROMPT_LENGTH) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.26",
                    request.getVideoPrompt().length()));
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_TOO_LONG,
                    Messages.get("error.application_core.common.error.error_normalizer.1"));
        }
        if (StrUtil.isNotBlank(request.getUserInputText())
                && request.getUserInputText().length() > MAX_USER_INPUT_LENGTH) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.27",
                    request.getUserInputText().length()));
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_TOO_LONG,
                    Messages.get(
                            "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.10"));
        }
        if (Objects.nonNull(request.getDurationSeconds()) && request.getDurationSeconds() <= 0) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.28",
                    request.getDurationSeconds()));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.6"));
        }
        return ids;
    }

    private Map<Long, EdgeResolved> buildEdgeResolvedMap(StoryboardVideoEdgeGenerateRequest request) {
        Map<Long, EdgeResolved> map = new LinkedHashMap<>();
        if (Objects.isNull(request) || CollectionUtil.isEmpty(request.getItems())) {
            return map;
        }
        for (StoryboardVideoEdgeGenerateRequest.EdgeShotItem item : request.getItems()) {
            if (Objects.isNull(item) || Objects.isNull(item.getStoryboardId())) {
                continue;
            }
            map.put(
                    item.getStoryboardId(),
                    new EdgeResolved(
                            StrUtil.trimToNull(item.getFirstImageUrl()),
                            item.getFirstImageRecordId(),
                            StrUtil.trimToNull(item.getLastImageUrl()),
                            item.getLastImageRecordId(),
                            new ExplicitAudioSelection(
                                    item.getReferenceAudioRecordIds(), item.getReferenceAudioIds())));
        }
        return map;
    }

    private void putEdgeSnapshot(Map<String, Object> target, PreparedShot ps) {
        if (StrUtil.isNotBlank(ps.firstImageUrl)) {
            target.put("firstImageUrl", ps.firstImageUrl);
        }
        if (Objects.nonNull(ps.firstImageRecordId)) {
            target.put("firstImageRecordId", ps.firstImageRecordId);
        }
        if (StrUtil.isNotBlank(ps.lastImageUrl)) {
            target.put("lastImageUrl", ps.lastImageUrl);
        }
        if (Objects.nonNull(ps.lastImageRecordId)) {
            target.put("lastImageRecordId", ps.lastImageRecordId);
        }
        putAudioSelectionSnapshot(target, ps.referenceAudios);
        putVideoSelectionSnapshot(target, ps.referenceVideos);
        Map<String, Object> advanced =
                StoryboardVideoAdvancedOptions.snapshot(ps.providerExtraOptions, ps.submittedModelParameters);
        if (!advanced.isEmpty()) target.put("videoOptions", advanced);
    }

    private void putDurationSnapshot(Map<String, Object> target, PreparedShot ps) {
        target.put("recommendedDurationSeconds", ps.recommendedDurationSeconds);
        target.put("durationSeconds", ps.durationSeconds);
        target.put("durationSource", ps.durationSource);
    }

    private void putAudioSelectionSnapshot(Map<String, Object> target, List<ReferenceAudioInput> referenceAudios) {
        if (CollectionUtil.isEmpty(referenceAudios)) {
            return;
        }
        List<Long> recordIds = collectExplicitIds(
                referenceAudios, ReferenceAudioInput.SOURCE_AUDIO_RECORD, ReferenceAudioInput::getAudioRecordId);
        if (CollectionUtil.isNotEmpty(recordIds)) {
            target.put(SNAPSHOT_KEY_AUDIO_RECORD_IDS, recordIds);
        }
        List<Long> uploadIds = collectExplicitIds(
                referenceAudios, ReferenceAudioInput.SOURCE_UPLOAD, ReferenceAudioInput::getReferenceAudioId);
        if (CollectionUtil.isNotEmpty(uploadIds)) {
            target.put(SNAPSHOT_KEY_REFERENCE_AUDIO_IDS, uploadIds);
        }
    }

    private void putVideoSelectionSnapshot(Map<String, Object> target, List<ReferenceVideoInput> referenceVideos) {
        if (CollectionUtil.isEmpty(referenceVideos)) {
            return;
        }
        List<Long> recordIds = referenceVideos.stream()
                .filter(Objects::nonNull)
                .map(ReferenceVideoInput::getRecordId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (CollectionUtil.isNotEmpty(recordIds)) {
            target.put(SNAPSHOT_KEY_VIDEO_RECORD_IDS, recordIds);
        }
    }

    private List<Long> collectExplicitIds(
            List<ReferenceAudioInput> referenceAudios,
            String sourceType,
            Function<ReferenceAudioInput, Long> idGetter) {
        return referenceAudios.stream()
                .filter(Objects::nonNull)
                .filter(audio -> sourceType.equals(audio.getSourceType()))
                .map(idGetter)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    private ExplicitAudioSelection parseAudioSelectionSnapshot(JsonNode shotNode) {
        return new ExplicitAudioSelection(
                parseLongArraySnapshot(shotNode, SNAPSHOT_KEY_AUDIO_RECORD_IDS),
                parseLongArraySnapshot(shotNode, SNAPSHOT_KEY_REFERENCE_AUDIO_IDS));
    }

    private List<Long> parseLongArraySnapshot(JsonNode shotNode, String field) {
        List<Long> ids = new ArrayList<>();
        JsonNode node = shotNode.path(field);
        if (!node.isArray()) {
            return ids;
        }
        for (JsonNode value : node) {
            if (value.canConvertToLong()) {
                ids.add(value.longValue());
            }
        }
        return ids;
    }

    private Integer readPositiveSnapshotInt(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (Objects.isNull(value) || !value.isIntegralNumber() || !value.canConvertToInt()) {
            return null;
        }
        int parsed = value.intValue();
        return parsed > 0 || parsed == -1 && "durationSeconds".equals(field) ? parsed : null;
    }

    private String resolveEdgeFrameUrl(
            String uploadUrl, Long recordId, RightHandStoryboard sb, Long userId, boolean validateRemoteUrl) {
        if (StrUtil.isNotBlank(uploadUrl)) {
            return validateUploadedImageUrl(uploadUrl, sb, validateRemoteUrl);
        }
        if (Objects.nonNull(recordId) && recordId > 0) {
            return resolveBaseImageUrl(recordId, sb, userId);
        }
        return null;
    }

    private String validateUploadedImageUrl(String url, RightHandStoryboard sb, boolean validateRemoteUrl) {
        String u = StrUtil.trim(url);
        if (!mediaUrlResolver.isSiteImageUrl(u)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.29",
                    sb.getId(),
                    u));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.61"));
        }
        String full = mediaUrlResolver.toFullUrl(u);
        if (validateRemoteUrl && !managedImageResourceValidator.isReadableImage(full)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.30",
                    sb.getId(),
                    full));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.61"));
        }
        return full;
    }

    private static final class EdgeResolved {
        final String firstImageUrl;
        final Long firstImageRecordId;
        final String lastImageUrl;
        final Long lastImageRecordId;
        final ExplicitAudioSelection audioSelection;
        final List<Long> referenceVideoRecordIds;
        final Map<String, Object> videoOptions;

        EdgeResolved(
                String firstImageUrl,
                Long firstImageRecordId,
                String lastImageUrl,
                Long lastImageRecordId,
                ExplicitAudioSelection audioSelection) {
            this(firstImageUrl, firstImageRecordId, lastImageUrl, lastImageRecordId, audioSelection, null);
        }

        EdgeResolved(
                String firstImageUrl,
                Long firstImageRecordId,
                String lastImageUrl,
                Long lastImageRecordId,
                ExplicitAudioSelection audioSelection,
                List<Long> referenceVideoRecordIds) {
            this(
                    firstImageUrl,
                    firstImageRecordId,
                    lastImageUrl,
                    lastImageRecordId,
                    audioSelection,
                    referenceVideoRecordIds,
                    Map.of());
        }

        EdgeResolved(
                String firstImageUrl,
                Long firstImageRecordId,
                String lastImageUrl,
                Long lastImageRecordId,
                ExplicitAudioSelection audioSelection,
                List<Long> referenceVideoRecordIds,
                Map<String, Object> videoOptions) {
            this.firstImageUrl = firstImageUrl;
            this.firstImageRecordId = firstImageRecordId;
            this.lastImageUrl = lastImageUrl;
            this.lastImageRecordId = lastImageRecordId;
            this.audioSelection = (audioSelection == null) ? ExplicitAudioSelection.EMPTY : audioSelection;
            this.referenceVideoRecordIds =
                    referenceVideoRecordIds == null ? Collections.emptyList() : List.copyOf(referenceVideoRecordIds);
            this.videoOptions = Map.copyOf(videoOptions);
        }
    }

    private static final class ExplicitAudioSelection {
        static final ExplicitAudioSelection EMPTY = new ExplicitAudioSelection(null, null);

        final List<Long> audioRecordIds;

        final List<Long> referenceAudioIds;

        ExplicitAudioSelection(List<Long> audioRecordIds, List<Long> referenceAudioIds) {
            this.audioRecordIds = (audioRecordIds == null) ? Collections.emptyList() : audioRecordIds;
            this.referenceAudioIds = (referenceAudioIds == null) ? Collections.emptyList() : referenceAudioIds;
        }

        boolean isEmpty() {
            return CollectionUtil.isEmpty(audioRecordIds) && CollectionUtil.isEmpty(referenceAudioIds);
        }
    }

    private List<Long> distinctValidIds(List<Long> rawIds) {
        if (CollectionUtil.isEmpty(rawIds)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.31"));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        List<Long> ids = new ArrayList<>();
        for (Long id : rawIds) {
            if (Objects.nonNull(id) && id > 0 && !ids.contains(id)) {
                ids.add(id);
            }
        }
        if (ids.isEmpty()) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.32",
                    rawIds.size()));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        if (ids.size() > MAX_BATCH_SHOTS) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.33",
                    ids.size(),
                    MAX_BATCH_SHOTS));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.14"));
        }
        return ids;
    }

    private void validateCountRule(boolean single, Integer count) {
        if (Objects.isNull(count)) {
            return;
        }
        if (!single) {
            if (count > MIN_COUNT) {
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.34",
                        count));
                throw new ServiceException(Messages.get(
                        "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.8"));
            }
            return;
        }
        if (count < MIN_COUNT || count > MAX_COUNT) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.35", count));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
    }

    private int clampCount(Integer count) {
        if (Objects.isNull(count)) {
            return MIN_COUNT;
        }
        if (count < MIN_COUNT || count > MAX_COUNT) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.36",
                    MIN_COUNT,
                    MAX_COUNT,
                    count));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.9"));
        }
        return count;
    }

    private String shortReason(String message) {
        String safe = StrUtil.blankToDefault(
                message,
                Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.3"));
        return StrUtil.sub(safe, 0, 12);
    }

    private RightHandStoryboard loadAndCheckStoryboard(Long storyboardId, Long userId) {
        RightHandStoryboard storyboard = rightHandStoryboardService
                .list(Wrappers.<RightHandStoryboard>lambdaQuery()
                        .select(
                                RightHandStoryboard::getId,
                                RightHandStoryboard::getProjectId,
                                RightHandStoryboard::getEpisodeId,
                                RightHandStoryboard::getUserId,
                                RightHandStoryboard::getVideoPrompt,
                                RightHandStoryboard::getVideoPromptImage,
                                RightHandStoryboard::getImagePrompt,
                                RightHandStoryboard::getDialogueText,
                                RightHandStoryboard::getFinalImageId,
                                RightHandStoryboard::getScriptParams,
                                RightHandStoryboard::getDelFlag)
                        .eq(RightHandStoryboard::getId, storyboardId)
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(storyboard) || !DEL_FLAG_NORMAL.equals(storyboard.getDelFlag())) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.13",
                    storyboardId,
                    userId));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.5"));
        }
        if (!Objects.equals(userId, storyboard.getUserId())) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.14",
                    storyboardId,
                    storyboard.getUserId(),
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.3"));
        }
        return storyboard;
    }

    private String resolveVideoPrompt(String inputPrompt, RightHandStoryboard storyboard) {
        if (StrUtil.isNotBlank(inputPrompt)) {
            return inputPrompt;
        }
        String dbPrompt = storyboard.getVideoPrompt();
        if (StrUtil.isBlank(dbPrompt)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.37",
                    storyboard.getId(),
                    storyboard.getUserId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.10"));
        }
        return dbPrompt;
    }

    private String resolveModelCode(String requestModelCode, String funcCode) {
        List<AiModelVO> pool = aiModelBusinessService.listAvailableModelsByFuncCode(funcCode);
        if (CollectionUtil.isEmpty(pool)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.38",
                    funcCode));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.11"));
        }

        if (StrUtil.isNotBlank(requestModelCode)) {
            AiModelConfigVo modelConfig = aiModelConfigService.selectByModelCode(requestModelCode);
            if (Objects.isNull(modelConfig)) {
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.39",
                        requestModelCode));
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.model.canvas_model_library_service.2"));
            }
            if (!Objects.equals(MODEL_TYPE_VIDEO, modelConfig.getModelType())) {
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.asset_extract_service_impl.23",
                        requestModelCode,
                        modelConfig.getModelType()));
                throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.3"));
            }
            boolean inPool = pool.stream().anyMatch(m -> Objects.equals(modelConfig.getId(), m.getId()));
            if (!inPool) {
                log.error(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.40",
                        funcCode,
                        requestModelCode,
                        pool.size()));
                throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.3"));
            }
            return requestModelCode;
        }

        String fallback = pool.get(0).getModelCode();
        log.info(Messages.get(
                "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.41",
                funcCode,
                fallback));
        return fallback;
    }

    private ReferenceResolution resolveReferences(
            String videoPrompt,
            RightHandStoryboard storyboard,
            Long userId,
            Map<String, String> referenceOverrides,
            boolean applyReferenceEnable,
            boolean validateRemoteUrls) {
        Map<Integer, String> nameByN = parseAtReferences(videoPrompt);
        if (CollectionUtil.isEmpty(nameByN)) {
            return new ReferenceResolution(videoPrompt, new ArrayList<>());
        }
        Map<Integer, String> normalizedByN = new LinkedHashMap<>();
        for (Map.Entry<Integer, String> e : nameByN.entrySet()) {
            normalizedByN.put(e.getKey(), normalizeAssetRefName(e.getValue()));
        }
        nameByN = normalizedByN;

        Map<String, String> overrides = new java.util.HashMap<>();
        if (referenceOverrides != null) {
            for (Map.Entry<String, String> e : referenceOverrides.entrySet()) {
                String k = normalizeAssetRefName(e.getKey());
                String v = StrUtil.trim(e.getValue());
                if (StrUtil.isNotBlank(k) && StrUtil.isNotBlank(v)) {
                    overrides.put(k, v);
                }
            }
        }
        List<String> libraryNames = new ArrayList<>();
        for (String nm : nameByN.values()) {
            if (StrUtil.isBlank(overrides.get(nm))) {
                libraryNames.add(nm);
            }
        }

        Map<String, RightHandRolePropSceneFormImage> byName = new LinkedHashMap<>();
        Map<Long, RightHandRolePropScene> assetById = new java.util.HashMap<>();
        List<Long> additionallyEnabledIds = List.of();
        if (CollectionUtil.isNotEmpty(libraryNames)) {
            ReferenceEnablePlan enablePlan =
                    rpsFormImageBusinessService.planReferenceEnable(storyboard.getProjectId(), userId, libraryNames);
            java.util.List<String> missingNames = enablePlan.missingNames();
            if (CollectionUtil.isNotEmpty(missingNames)) {
                log.warn(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.42",
                        storyboard.getId(),
                        formatMissingRefs(nameByN, missingNames)));
                java.util.Set<String> missingSet = missingNames.stream()
                        .map(StoryboardVideoGenerationServiceImpl::normalizeAssetRefName)
                        .collect(java.util.stream.Collectors.toSet());
                libraryNames = libraryNames.stream()
                        .filter(name -> !missingSet.contains(normalizeAssetRefName(name)))
                        .collect(java.util.stream.Collectors.toList());
                if (CollectionUtil.isNotEmpty(libraryNames)) {
                    enablePlan = rpsFormImageBusinessService.planReferenceEnable(
                            storyboard.getProjectId(), userId, libraryNames);
                    java.util.List<String> unexpectedMissing = enablePlan.missingNames();
                    if (CollectionUtil.isNotEmpty(unexpectedMissing)) {
                        log.warn(Messages.get(
                                "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.43",
                                storyboard.getId(),
                                unexpectedMissing));
                    }
                }
            }
            additionallyEnabledIds = enablePlan.imageIdsToEnable();
            if (applyReferenceEnable) {
                rpsFormImageBusinessService.applyReferenceEnablePlan(enablePlan, userId);
            }

            List<RightHandRolePropSceneFormImage> imgs = java.util.Collections.emptyList();
            if (CollectionUtil.isNotEmpty(libraryNames)) {
                var query = Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                        .select(
                                RightHandRolePropSceneFormImage::getId,
                                RightHandRolePropSceneFormImage::getName,
                                RightHandRolePropSceneFormImage::getImageUrl,
                                RightHandRolePropSceneFormImage::getAssetId,
                                RightHandRolePropSceneFormImage::getSourceType,
                                RightHandRolePropSceneFormImage::getSortOrder)
                        .eq(RightHandRolePropSceneFormImage::getProjectId, storyboard.getProjectId())
                        .eq(RightHandRolePropSceneFormImage::getUserId, userId)
                        .eq(RightHandRolePropSceneFormImage::getIsSplitSource, 0)
                        .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL);
                if (CollectionUtil.isEmpty(additionallyEnabledIds)) {
                    query.eq(RightHandRolePropSceneFormImage::getIsUse, 1);
                } else {
                    List<Long> plannedEnableIds = additionallyEnabledIds;
                    query.and(w -> w.eq(RightHandRolePropSceneFormImage::getIsUse, 1)
                            .or()
                            .in(RightHandRolePropSceneFormImage::getId, plannedEnableIds));
                }
                query.orderByAsc(RightHandRolePropSceneFormImage::getSortOrder)
                        .orderByAsc(RightHandRolePropSceneFormImage::getId);
                imgs = rolePropSceneFormImageService.list(query);
            }

            for (RightHandRolePropSceneFormImage img : imgs) {
                if (StrUtil.isNotBlank(img.getImageUrl())) {
                    byName.putIfAbsent(normalizeAssetRefName(img.getName()), img);
                }
            }

            Set<Long> assetIds = new java.util.LinkedHashSet<>();
            for (RightHandRolePropSceneFormImage img : byName.values()) {
                if (Objects.nonNull(img.getAssetId())) {
                    assetIds.add(img.getAssetId());
                }
            }
            if (CollectionUtil.isNotEmpty(assetIds)) {
                List<RightHandRolePropScene> assets =
                        rolePropSceneService.list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                                .select(
                                        RightHandRolePropScene::getId,
                                        RightHandRolePropScene::getName,
                                        RightHandRolePropScene::getAssetType)
                                .in(RightHandRolePropScene::getId, assetIds)
                                .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL));
                for (RightHandRolePropScene a : assets) {
                    assetById.put(a.getId(), a);
                }
            }
        }

        List<Integer> orderedNs = new ArrayList<>(nameByN.keySet());
        orderedNs.sort(Integer::compareTo);
        List<ResolvedReference> refs = new ArrayList<>();
        List<String> unresolvedNames = new ArrayList<>();
        for (Integer n : orderedNs) {
            String formName = nameByN.get(n);
            String ovUrl = StrUtil.trim(overrides.get(formName));
            if (StrUtil.isNotBlank(ovUrl)) {
                if (!mediaUrlResolver.isSiteImageUrl(ovUrl)) {
                    log.info(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.44",
                            storyboard.getId(),
                            formName,
                            ovUrl));
                    throw new ServiceException(
                            Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.61"));
                }
                String ovFull = mediaUrlResolver.toFullUrl(ovUrl);
                if (validateRemoteUrls && !managedImageResourceValidator.isReadableImage(ovFull)) {
                    log.info(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.45",
                            storyboard.getId(),
                            formName,
                            ovFull));
                    throw new ServiceException(
                            Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.61"));
                }
                refs.add(new ResolvedReference(n, formName, formName, null, false, ovFull));
                continue;
            }
            RightHandRolePropSceneFormImage hit = null;
            for (String candidate :
                    cn.tolim.righthand.application.core.rps.resolver.StoryboardImageReferenceResolver
                            .candidateLookupKeys(formName)) {
                hit = byName.get(candidate);
                if (Objects.nonNull(hit)) {
                    break;
                }
            }
            if (Objects.isNull(hit) || StrUtil.isBlank(hit.getImageUrl())) {
                unresolvedNames.add(formName);
                continue;
            }
            RightHandRolePropScene asset = hit.getAssetId() == null ? null : assetById.get(hit.getAssetId());
            String assetName = asset == null ? null : asset.getName();
            String assetType = asset == null ? null : asset.getAssetType();
            boolean settingCard = isSettingCard(hit, formName);
            String fullUrl = mediaUrlResolver.toFullUrl(hit.getImageUrl());
            refs.add(new ResolvedReference(n, formName, assetName, assetType, settingCard, fullUrl));
        }
        if (CollectionUtil.isNotEmpty(unresolvedNames)) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.46",
                    storyboard.getId(),
                    unresolvedNames,
                    formatMissingRefs(nameByN, unresolvedNames),
                    nameByN.size()));
        }
        ReferenceResolution resolution = compactResolvedReferences(videoPrompt, refs);
        log.info(Messages.get(
                "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.47",
                storyboard.getId(),
                nameByN.size(),
                resolution.references.size(),
                nameByN.size() - resolution.references.size(),
                nameByN.size() - libraryNames.size()));
        return resolution;
    }

    private ReferenceResolution compactResolvedReferences(String prompt, List<ResolvedReference> resolved) {
        List<ResolvedReference> ordered = new ArrayList<>(resolved);
        ordered.sort(java.util.Comparator.comparingInt(ResolvedReference::getOriginalN));
        Map<Integer, ResolvedReference> compactByOriginal = new LinkedHashMap<>();
        List<ResolvedReference> compactRefs = new ArrayList<>();
        for (ResolvedReference ref : ordered) {
            int compactN = compactRefs.size() + 1;
            ResolvedReference compact = new ResolvedReference(
                    compactN,
                    ref.getFormName(),
                    ref.getAssetName(),
                    ref.getAssetType(),
                    ref.isSettingCard(),
                    ref.getUrl());
            compactByOriginal.put(ref.getOriginalN(), compact);
            compactRefs.add(compact);
        }
        Matcher matcher = REF_PATTERN.matcher(StrUtil.nullToEmpty(prompt));
        StringBuffer rewritten = new StringBuffer();
        while (matcher.find()) {
            int originalN;
            try {
                originalN = Integer.parseInt(matcher.group(1));
            } catch (NumberFormatException e) {
                matcher.appendReplacement(rewritten, Matcher.quoteReplacement(matcher.group()));
                continue;
            }
            ResolvedReference compact = compactByOriginal.get(originalN);
            String rawName = StrUtil.trimToEmpty(matcher.group(2));
            String replacement = Objects.nonNull(compact)
                    ? "@图片" + compact.getOriginalN() + "[" + compact.getFormName() + "]"
                    : rawName;
            matcher.appendReplacement(rewritten, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(rewritten);
        return new ReferenceResolution(rewritten.toString(), compactRefs);
    }

    private static final class ReferenceResolution {
        final String prompt;
        final List<ResolvedReference> references;

        ReferenceResolution(String prompt, List<ResolvedReference> references) {
            this.prompt = prompt;
            this.references = references;
        }
    }

    private boolean isSettingCard(RightHandRolePropSceneFormImage img, String formName) {
        if (img != null && "ai_builder".equalsIgnoreCase(StrUtil.trimToEmpty(img.getSourceType()))) {
            return true;
        }
        return StrUtil.endWith(formName, "_角色设定");
    }

    private String formatMissingRefs(Map<Integer, String> nameByN, java.util.Collection<String> missingNames) {
        java.util.Set<String> missing = new java.util.HashSet<>(missingNames);
        List<Integer> ns = new ArrayList<>(nameByN.keySet());
        ns.sort(Integer::compareTo);
        StringBuilder sb = new StringBuilder();
        for (Integer n : ns) {
            String name = nameByN.get(n);
            if (missing.contains(name)) {
                if (sb.length() > 0) {
                    sb.append('、');
                }
                sb.append("图片").append(n).append('[').append(name).append(']');
            }
        }
        return sb.toString();
    }

    private static String normalizeAssetRefName(String s) {
        if (s == null) {
            return "";
        }
        String t = StrUtil.trim(s);
        return t.replace('-', '_').replace('－', '_').replace('‐', '_').replace('–', '_');
    }

    private Map<Integer, String> parseAtReferences(String imagePrompt) {
        Map<Integer, String> nameByN = new LinkedHashMap<>();
        if (StrUtil.isBlank(imagePrompt)) {
            return nameByN;
        }
        Matcher m = REF_PATTERN.matcher(imagePrompt);
        while (m.find()) {
            int n;
            try {
                n = Integer.parseInt(m.group(1));
            } catch (NumberFormatException e) {
                continue;
            }
            String name = StrUtil.trimToEmpty(m.group(2));
            if (StrUtil.isBlank(name)) {
                continue;
            }
            nameByN.putIfAbsent(n, name);
        }
        return nameByN;
    }

    private String resolveBaseImageUrl(Long baseImageRecordId, RightHandStoryboard storyboard, Long userId) {
        Long recordId = Objects.nonNull(baseImageRecordId) ? baseImageRecordId : storyboard.getFinalImageId();
        if (Objects.isNull(recordId)) {
            return null;
        }
        RightHandGenRecord rec = rightHandGenRecordService
                .list(Wrappers.<RightHandGenRecord>lambdaQuery()
                        .select(
                                RightHandGenRecord::getId,
                                RightHandGenRecord::getUserId,
                                RightHandGenRecord::getStoryboardId,
                                RightHandGenRecord::getFileUrl,
                                RightHandGenRecord::getDelFlag)
                        .eq(RightHandGenRecord::getId, recordId)
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(rec) || !DEL_FLAG_NORMAL.equals(rec.getDelFlag())) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.48",
                    recordId,
                    storyboard.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.12"));
        }
        if (!Objects.equals(userId, rec.getUserId())) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.49",
                    recordId,
                    rec.getUserId(),
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.3"));
        }
        if (!Objects.equals(storyboard.getId(), rec.getStoryboardId())) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.50",
                    recordId,
                    rec.getStoryboardId(),
                    storyboard.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.12"));
        }
        if (StrUtil.isBlank(rec.getFileUrl())) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.51",
                    recordId));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.13"));
        }
        return mediaUrlResolver.toFullUrl(rec.getFileUrl());
    }

    private static final class PreparedShot {
        final RightHandStoryboard storyboard;
        final String finalPrompt;
        final String rawVideoPrompt;
        final List<String> referenceImages;
        final String baseImageUrl;
        final String userVideoPromptInput;
        final int takeCount;
        final String lastFrameImageUrl;
        final Long firstImageRecordId;
        final Long lastImageRecordId;
        final String firstImageUrl;
        final String lastImageUrl;
        final List<ReferenceAudioInput> referenceAudios;
        final List<ReferenceVideoInput> referenceVideos;
        final Map<String, Object> providerExtraOptions;
        final Map<String, Object> submittedModelParameters;
        final Integer recommendedDurationSeconds;
        final Integer durationSeconds;
        final String durationSource;

        PreparedShot(
                RightHandStoryboard storyboard,
                String finalPrompt,
                String rawVideoPrompt,
                List<String> referenceImages,
                String baseImageUrl,
                String userVideoPromptInput,
                int takeCount) {
            this(
                    storyboard,
                    finalPrompt,
                    rawVideoPrompt,
                    referenceImages,
                    baseImageUrl,
                    userVideoPromptInput,
                    takeCount,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null);
        }

        PreparedShot(
                RightHandStoryboard storyboard,
                String finalPrompt,
                String rawVideoPrompt,
                List<String> referenceImages,
                String baseImageUrl,
                String userVideoPromptInput,
                int takeCount,
                Map<String, Object> providerExtraOptions) {
            this(
                    storyboard,
                    finalPrompt,
                    rawVideoPrompt,
                    referenceImages,
                    baseImageUrl,
                    userVideoPromptInput,
                    takeCount,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    providerExtraOptions,
                    null,
                    null,
                    null);
        }

        PreparedShot(
                RightHandStoryboard storyboard,
                String finalPrompt,
                String rawVideoPrompt,
                List<String> referenceImages,
                String baseImageUrl,
                String userVideoPromptInput,
                int takeCount,
                String lastFrameImageUrl,
                Long firstImageRecordId,
                Long lastImageRecordId,
                String firstImageUrl,
                String lastImageUrl,
                List<ReferenceAudioInput> referenceAudios) {
            this(
                    storyboard,
                    finalPrompt,
                    rawVideoPrompt,
                    referenceImages,
                    baseImageUrl,
                    userVideoPromptInput,
                    takeCount,
                    lastFrameImageUrl,
                    firstImageRecordId,
                    lastImageRecordId,
                    firstImageUrl,
                    lastImageUrl,
                    referenceAudios,
                    null,
                    null,
                    null,
                    null);
        }

        PreparedShot(
                RightHandStoryboard storyboard,
                String finalPrompt,
                String rawVideoPrompt,
                List<String> referenceImages,
                String baseImageUrl,
                String userVideoPromptInput,
                int takeCount,
                String lastFrameImageUrl,
                Long firstImageRecordId,
                Long lastImageRecordId,
                String firstImageUrl,
                String lastImageUrl,
                List<ReferenceAudioInput> referenceAudios,
                Map<String, Object> providerExtraOptions,
                Integer recommendedDurationSeconds,
                Integer durationSeconds,
                String durationSource) {
            this(
                    storyboard,
                    finalPrompt,
                    rawVideoPrompt,
                    referenceImages,
                    baseImageUrl,
                    userVideoPromptInput,
                    takeCount,
                    lastFrameImageUrl,
                    firstImageRecordId,
                    lastImageRecordId,
                    firstImageUrl,
                    lastImageUrl,
                    referenceAudios,
                    providerExtraOptions,
                    recommendedDurationSeconds,
                    durationSeconds,
                    durationSource,
                    null);
        }

        PreparedShot(
                RightHandStoryboard storyboard,
                String finalPrompt,
                String rawVideoPrompt,
                List<String> referenceImages,
                String baseImageUrl,
                String userVideoPromptInput,
                int takeCount,
                String lastFrameImageUrl,
                Long firstImageRecordId,
                Long lastImageRecordId,
                String firstImageUrl,
                String lastImageUrl,
                List<ReferenceAudioInput> referenceAudios,
                Map<String, Object> providerExtraOptions,
                Integer recommendedDurationSeconds,
                Integer durationSeconds,
                String durationSource,
                List<ReferenceVideoInput> referenceVideos) {
            this(
                    storyboard,
                    finalPrompt,
                    rawVideoPrompt,
                    referenceImages,
                    baseImageUrl,
                    userVideoPromptInput,
                    takeCount,
                    lastFrameImageUrl,
                    firstImageRecordId,
                    lastImageRecordId,
                    firstImageUrl,
                    lastImageUrl,
                    referenceAudios,
                    providerExtraOptions,
                    recommendedDurationSeconds,
                    durationSeconds,
                    durationSource,
                    referenceVideos,
                    Map.of());
        }

        PreparedShot(
                RightHandStoryboard storyboard,
                String finalPrompt,
                String rawVideoPrompt,
                List<String> referenceImages,
                String baseImageUrl,
                String userVideoPromptInput,
                int takeCount,
                String lastFrameImageUrl,
                Long firstImageRecordId,
                Long lastImageRecordId,
                String firstImageUrl,
                String lastImageUrl,
                List<ReferenceAudioInput> referenceAudios,
                Map<String, Object> providerExtraOptions,
                Integer recommendedDurationSeconds,
                Integer durationSeconds,
                String durationSource,
                List<ReferenceVideoInput> referenceVideos,
                Map<String, Object> submittedModelParameters) {
            this.storyboard = storyboard;
            this.finalPrompt = finalPrompt;
            this.rawVideoPrompt = rawVideoPrompt;
            this.referenceImages = (referenceImages == null) ? java.util.Collections.emptyList() : referenceImages;
            this.baseImageUrl = baseImageUrl;
            this.userVideoPromptInput = userVideoPromptInput;
            this.takeCount = takeCount;
            this.lastFrameImageUrl = lastFrameImageUrl;
            this.firstImageRecordId = firstImageRecordId;
            this.lastImageRecordId = lastImageRecordId;
            this.firstImageUrl = firstImageUrl;
            this.lastImageUrl = lastImageUrl;
            this.referenceAudios = (referenceAudios == null) ? java.util.Collections.emptyList() : referenceAudios;
            this.referenceVideos =
                    (referenceVideos == null) ? java.util.Collections.emptyList() : List.copyOf(referenceVideos);
            this.providerExtraOptions =
                    (providerExtraOptions == null) ? java.util.Collections.emptyMap() : providerExtraOptions;
            this.submittedModelParameters = (submittedModelParameters == null)
                    ? java.util.Collections.emptyMap()
                    : new java.util.LinkedHashMap<>(submittedModelParameters);
            this.recommendedDurationSeconds = recommendedDurationSeconds;
            this.durationSeconds = durationSeconds;
            this.durationSource = durationSource;
        }

        PreparedShot withDuration(Integer recommendedDurationSeconds, Integer durationSeconds, String durationSource) {
            return new PreparedShot(
                    storyboard,
                    finalPrompt,
                    rawVideoPrompt,
                    referenceImages,
                    baseImageUrl,
                    userVideoPromptInput,
                    takeCount,
                    lastFrameImageUrl,
                    firstImageRecordId,
                    lastImageRecordId,
                    firstImageUrl,
                    lastImageUrl,
                    referenceAudios,
                    providerExtraOptions,
                    recommendedDurationSeconds,
                    durationSeconds,
                    durationSource,
                    referenceVideos,
                    submittedModelParameters);
        }
    }

    private List<ReferenceAudioInput> resolveAndValidateReferenceAudios(
            String prompt,
            RightHandStoryboard storyboard,
            Long userId,
            ExplicitAudioSelection selection,
            AiModelConfigVo modelConfig,
            Boolean generateAudio) {
        ExplicitAudioSelection effective = Objects.isNull(selection) ? ExplicitAudioSelection.EMPTY : selection;
        StoryboardPromptAudioReferenceResolver.ResolveResult resolved = promptAudioReferenceResolver.resolve(
                prompt,
                storyboard.getProjectId(),
                storyboard.getEpisodeId(),
                userId,
                effective.audioRecordIds,
                effective.referenceAudioIds);
        if (!resolved.getUnavailablePersonalVoices().isEmpty()) {
            throw new ReferenceAudioValidationException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.14"));
        }
        if (resolved.isInvalidAudioIndex()
                && resolved.getAudioReferences().stream()
                        .anyMatch(audio -> ReferenceAudioInput.SOURCE_PERSONAL_VOICE.equals(audio.getSourceType()))) {
            throw new ReferenceAudioValidationException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.15"));
        }
        if (resolved.isInvalidAudioIndex()) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.52",
                    storyboard.getId()));
        }
        if (CollectionUtil.isNotEmpty(resolved.getUnresolvedAudioRecordIds())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.53",
                    storyboard.getId(),
                    resolved.getUnresolvedAudioRecordIds()));
            throw new ReferenceAudioValidationException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.16"));
        }
        if (CollectionUtil.isNotEmpty(resolved.getUnresolvedReferenceAudioIds())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.54",
                    storyboard.getId(),
                    resolved.getUnresolvedReferenceAudioIds()));
            throw new ReferenceAudioValidationException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.16"));
        }
        if (CollectionUtil.isNotEmpty(resolved.getUnresolvedAudioNames())) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.55",
                    storyboard.getId(),
                    resolved.getUnresolvedAudioNames()));
        }
        if (CollectionUtil.isEmpty(resolved.getAudioReferences())) {
            return new ArrayList<>();
        }
        MediaVideoGenerateRequest validationRequest = new MediaVideoGenerateRequest();
        validationRequest.setAudio(generateAudio);
        validationRequest.setReferenceAudios(resolved.getAudioReferences());
        try {
            ModelCapabilityValidator.normalizeAndValidateVideoAudio(modelConfig, validationRequest);
            ModelCapabilityValidator.normalizeAndValidateReferenceAudios(modelConfig, validationRequest);
        } catch (ServiceException ex) {
            throw new ReferenceAudioValidationException(ex.getMessage());
        }
        return validationRequest.getReferenceAudios();
    }

    private String alignPromptWithResolvedRoleAudios(
            String prompt, RightHandStoryboard storyboard, List<ReferenceAudioInput> referenceAudios) {
        List<String> resolvedRoleNames = CollectionUtil.isEmpty(referenceAudios)
                ? Collections.emptyList()
                : referenceAudios.stream()
                        .filter(Objects::nonNull)
                        .filter(audio -> ReferenceAudioInput.SOURCE_VOICE_SAMPLE.equals(audio.getSourceType())
                                || ReferenceAudioInput.SOURCE_PERSONAL_VOICE.equals(audio.getSourceType()))
                        .map(ReferenceAudioInput::getName)
                        .filter(StrUtil::isNotBlank)
                        .toList();
        if (referenceAudios != null
                && referenceAudios.stream()
                        .anyMatch(audio -> ReferenceAudioInput.SOURCE_PERSONAL_VOICE.equals(audio.getSourceType()))) {
            return roleAudioReferenceResolver.alignPromptToOrderedRoleReferences(prompt, resolvedRoleNames);
        }
        return roleAudioReferenceResolver.alignPromptToResolvedRoleReferences(
                prompt, storyboard.getDialogueText(), resolvedRoleNames);
    }

    private ExplicitAudioSelection resolveShotAudioSelection(
            boolean single, ExplicitAudioSelection requestSelection, ExplicitAudioSelection snapshotSelection) {
        if (Objects.nonNull(snapshotSelection) && !snapshotSelection.isEmpty()) {
            return snapshotSelection;
        }
        return (single && Objects.nonNull(requestSelection)) ? requestSelection : ExplicitAudioSelection.EMPTY;
    }

    private List<ReferenceVideoInput> resolveReferenceVideos(
            RightHandStoryboard storyboard, Long userId, List<Long> referenceVideoRecordIds, boolean allowProbe) {
        if (CollectionUtil.isEmpty(referenceVideoRecordIds)) {
            return Collections.emptyList();
        }
        return referenceVideoRecordResolver.resolve(
                referenceVideoRecordIds, userId, storyboard.getProjectId(), allowProbe);
    }

    private static final class ReferenceAudioValidationException extends RuntimeException {
        ReferenceAudioValidationException(String message) {
            super(message);
        }
    }

    @FunctionalInterface
    private interface ShotPreparer {
        PreparedShot prepare(RightHandStoryboard storyboard);
    }

    private PreparedShot prepareMultiShot(
            RightHandStoryboard sb,
            boolean single,
            StoryboardVideoGenerateRequest request,
            AiModelConfigVo modelConfig,
            Long userId,
            int takeCount,
            ExplicitAudioSelection snapshotSelection,
            List<Long> snapshotVideoRecordIds,
            boolean applyMutations,
            boolean validateRemoteUrls) {
        StoryboardVideoAdvancedOptions.merge(Map.of(), request, modelConfig);
        String overridePrompt = single ? request.getVideoPrompt() : null;
        String videoPrompt = resolveVideoPrompt(overridePrompt, sb);
        if (StrUtil.isBlank(overridePrompt) || sameEditorPrompt(videoPrompt, sb.getVideoPrompt())) {
            videoPrompt =
                    normalizeStoredPromptForModel(videoPrompt, sb, modelConfig, request.getGenerateAudio(), userId);
        }
        List<ReferenceAudioInput> referenceAudios = resolveAndValidateReferenceAudios(
                videoPrompt,
                sb,
                userId,
                resolveShotAudioSelection(
                        single,
                        new ExplicitAudioSelection(
                                request.getReferenceAudioRecordIds(), request.getReferenceAudioIds()),
                        snapshotSelection),
                modelConfig,
                request.getGenerateAudio());
        List<Long> referenceVideoRecordIds = single ? request.getReferenceVideoRecordIds() : snapshotVideoRecordIds;
        List<ReferenceVideoInput> referenceVideos = resolveReferenceVideos(sb, userId, referenceVideoRecordIds, false);
        validateReferenceVideoCountBeforeSubmit(modelConfig, referenceVideos);
        videoPrompt = alignPromptWithResolvedRoleAudios(videoPrompt, sb, referenceAudios);
        if (applyMutations && single && StrUtil.isNotBlank(overridePrompt)) {
            persistVideoPrompt(sb.getId(), userId, videoPrompt);
        }
        ReferenceResolution resolution = resolveReferences(
                videoPrompt,
                sb,
                userId,
                single ? request.getReferenceOverrides() : null,
                applyMutations,
                validateRemoteUrls);
        boolean videoSourceOnly = "edit".equals(request.getOmniReferenceTaskType())
                || "extend".equals(request.getOmniReferenceTaskType());
        boolean forbidsImageInput = Boolean.FALSE.equals(modelConfig.getSupportsImageInput());
        String baseImageUrl = (videoSourceOnly || forbidsImageInput) && request.getBaseImageRecordId() == null
                ? null
                : resolveBaseImageUrl(single ? request.getBaseImageRecordId() : null, sb, userId);
        int maxRefImages = ReferenceImageLimiter.resolveMax(modelConfig, MAX_REFERENCE_IMAGES);
        int actualReferenceImages = countDistinctReferenceImages(resolution.references, baseImageUrl);
        if (maxRefImages == ReferenceImageLimiter.FORBID && actualReferenceImages > 0) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.56",
                    sb.getId(),
                    actualReferenceImages));
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.billing_quote_service_impl.10"));
        } else if (maxRefImages >= 0 && actualReferenceImages > maxRefImages) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.57",
                    sb.getId(),
                    maxRefImages,
                    actualReferenceImages));
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.billing_quote_service_impl.11"));
        }
        int minReferenceImages = ReferenceImageLimiter.readMinFromCapabilityJson(modelConfig.getCapabilityJson());
        boolean klingModel = KlingConstants.PROVIDER_CODE.equalsIgnoreCase(StrUtil.trim(modelConfig.getProviderCode()));
        if (actualReferenceImages < minReferenceImages) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.58",
                    sb.getId(),
                    minReferenceImages,
                    actualReferenceImages));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.2"));
        }
        if (CollectionUtil.isEmpty(resolution.references)
                && StrUtil.isBlank(baseImageUrl)
                && CollectionUtil.isEmpty(referenceVideos)
                && Boolean.FALSE.equals(modelConfig.getSupportsTextInput())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.59",
                    sb.getId(),
                    modelConfig.getModelCode()));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.2"));
        }
        VideoReferenceContext ctx = new VideoReferenceContext(
                resolution.prompt,
                request.getUserInputText(),
                resolution.references,
                baseImageUrl,
                modelConfig,
                request.getGenerateAudio(),
                maxRefImages);
        VideoReferencePlan plan = videoReferencePlanner.plan(ctx);
        if (klingModel) {
            validateKlingPlannedReferenceInputs(modelConfig, plan, referenceVideos);
        }
        String finalPrompt = plan.getFinalPrompt();
        if (StrUtil.length(finalPrompt) > MAX_PROMPT_LENGTH) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.60",
                    sb.getId(),
                    StrUtil.length(finalPrompt)));
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_TOO_LONG,
                    Messages.get("error.application_core.common.error.error_normalizer.1"));
        }
        return new PreparedShot(
                sb,
                finalPrompt,
                videoPrompt,
                plan.getReferenceImageUrls(),
                plan.getFirstFrameImageUrl(),
                overridePrompt,
                takeCount,
                null,
                null,
                null,
                null,
                null,
                referenceAudios,
                StoryboardVideoAdvancedOptions.merge(plan.getExtraOptions(), request, modelConfig),
                null,
                null,
                null,
                referenceVideos,
                request.getModelParameters());
    }

    private int countDistinctReferenceImages(List<ResolvedReference> references, String baseImageUrl) {
        Set<String> urls = new TreeSet<>();
        if (StrUtil.isNotBlank(baseImageUrl)) {
            urls.add(baseImageUrl.trim());
        }
        if (CollectionUtil.isNotEmpty(references)) {
            references.stream()
                    .filter(Objects::nonNull)
                    .map(ResolvedReference::getUrl)
                    .filter(StrUtil::isNotBlank)
                    .map(String::trim)
                    .forEach(urls::add);
        }
        return urls.size();
    }

    private void validateReferenceVideoCountBeforeSubmit(
            AiModelConfigVo modelConfig, List<ReferenceVideoInput> referenceVideos) {
        if (CollectionUtil.isEmpty(referenceVideos)) {
            return;
        }
        JsonNode capability =
                ModelCapabilityResolver.parseCapability(modelConfig == null ? null : modelConfig.getCapabilityJson());
        if (capability == null) {
            return;
        }
        JsonNode supportsVideo = capability.get("supportsVideoInput");
        if (supportsVideo != null && supportsVideo.isBoolean() && !supportsVideo.asBoolean()) {
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.17"));
        }
        Integer maximum = nonNegativeInteger(capability.get("maxReferenceVideos"));
        if (maximum == null && capability.path("sceneRules").isObject()) {
            int largestSceneMaximum = -1;
            java.util.Iterator<JsonNode> scenes = capability.path("sceneRules").elements();
            while (scenes.hasNext()) {
                Integer sceneMaximum = nonNegativeInteger(scenes.next().get("maxReferenceVideos"));
                if (sceneMaximum != null) {
                    largestSceneMaximum = Math.max(largestSceneMaximum, sceneMaximum);
                }
            }
            maximum = largestSceneMaximum < 0 ? null : largestSceneMaximum;
        }
        if (maximum != null && referenceVideos.size() > maximum) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.61",
                    modelConfig.getModelCode(),
                    maximum,
                    referenceVideos.size()));
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.configurable_async_video_provider_client.2"));
        }
    }

    private Integer nonNegativeInteger(JsonNode value) {
        return value != null && value.isIntegralNumber() && value.canConvertToInt() && value.intValue() >= 0
                ? value.intValue()
                : null;
    }

    private PreparedShot preparePlannedMultiShot(
            RightHandStoryboard storyboard,
            boolean single,
            StoryboardVideoGenerateRequest request,
            AiModelConfigVo modelConfig,
            Long userId,
            int takeCount) {
        StoryboardVideoAdvancedOptions.merge(Map.of(), request, modelConfig);
        List<ReferenceAudioInput> referenceAudios = resolveAndValidateReferenceAudios(
                "",
                storyboard,
                userId,
                resolveShotAudioSelection(
                        single,
                        new ExplicitAudioSelection(
                                request.getReferenceAudioRecordIds(), request.getReferenceAudioIds()),
                        null),
                modelConfig,
                request.getGenerateAudio());
        List<ReferenceVideoInput> referenceVideos =
                resolveReferenceVideos(storyboard, userId, single ? request.getReferenceVideoRecordIds() : null, false);
        validateReferenceVideoCountBeforeSubmit(modelConfig, referenceVideos);
        boolean videoSourceOnly = "edit".equals(request.getOmniReferenceTaskType())
                || "extend".equals(request.getOmniReferenceTaskType());
        boolean forbidsImageInput = Boolean.FALSE.equals(modelConfig.getSupportsImageInput());
        String baseImageUrl = (videoSourceOnly || forbidsImageInput) && request.getBaseImageRecordId() == null
                ? null
                : resolveBaseImageUrl(single ? request.getBaseImageRecordId() : null, storyboard, userId);
        int maxReferences = ReferenceImageLimiter.resolveMax(modelConfig, MAX_REFERENCE_IMAGES);
        String plannedPrompt = single ? StrUtil.blankToDefault(request.getVideoPrompt(), "") : "";
        if (StrUtil.isBlank(plannedPrompt) && !forbidsImageInput && !videoSourceOnly) {
            Map<String, Object> params =
                    cn.tolim.righthand.application.core.storyboard.video.StoryboardPlannedImageReferences.parseParams(
                            storyboard.getScriptParams());
            var contexts =
                    plannedSceneContextAssembler.assemble(List.of(storyboard), storyboard.getProjectId(), userId);
            plannedSceneContextAssembler.applyReferenceInfo(params, contexts.get(storyboard.getId()));
            plannedPrompt =
                    cn.tolim.righthand.application.core.storyboard.video.StoryboardPlannedImageReferences.buildPrompt(
                            params);
        }
        ReferenceResolution resolution = resolveReferences(
                plannedPrompt, storyboard, userId, single ? request.getReferenceOverrides() : null, false, false);
        int actualReferenceImages = countDistinctReferenceImages(resolution.references, baseImageUrl);
        if (maxReferences == ReferenceImageLimiter.FORBID && actualReferenceImages > 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.billing_quote_service_impl.10"));
        }
        if (maxReferences >= 0 && actualReferenceImages > maxReferences) {
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.billing_quote_service_impl.11"));
        }
        int minReferenceImages = ReferenceImageLimiter.readMinFromCapabilityJson(modelConfig.getCapabilityJson());
        if (actualReferenceImages < minReferenceImages) {
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.2"));
        }
        if (CollectionUtil.isEmpty(resolution.references)
                && StrUtil.isBlank(baseImageUrl)
                && CollectionUtil.isEmpty(referenceVideos)
                && Boolean.FALSE.equals(modelConfig.getSupportsTextInput())) {
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.2"));
        }
        VideoReferencePlan plan = videoReferencePlanner.plan(new VideoReferenceContext(
                resolution.prompt,
                null,
                resolution.references,
                baseImageUrl,
                modelConfig,
                request.getGenerateAudio(),
                maxReferences));
        if (KlingConstants.PROVIDER_CODE.equalsIgnoreCase(StrUtil.trim(modelConfig.getProviderCode()))) {
            validateKlingPlannedReferenceInputs(modelConfig, plan, referenceVideos);
        }
        return new PreparedShot(
                storyboard,
                null,
                null,
                plan.getReferenceImageUrls(),
                plan.getFirstFrameImageUrl(),
                null,
                takeCount,
                null,
                null,
                null,
                null,
                null,
                referenceAudios,
                StoryboardVideoAdvancedOptions.merge(plan.getExtraOptions(), request, modelConfig),
                null,
                null,
                null,
                referenceVideos,
                request.getModelParameters());
    }

    static void validateKlingPlannedReferenceInputs(AiModelConfigVo modelConfig, VideoReferencePlan plan) {
        validateKlingPlannedReferenceInputs(modelConfig, plan, Collections.emptyList());
    }

    static void validateKlingPlannedReferenceInputs(
            AiModelConfigVo modelConfig, VideoReferencePlan plan, List<ReferenceVideoInput> referenceVideos) {
        MediaVideoGenerateRequest plannedRequest = new MediaVideoGenerateRequest();
        plannedRequest.setImageUrl(plan.getFirstFrameImageUrl());
        Map<String, Object> options = new LinkedHashMap<>();
        if (CollectionUtil.isNotEmpty(plan.getReferenceImageUrls())) {
            options.put("referenceImages", new ArrayList<>(plan.getReferenceImageUrls()));
        }
        if (CollectionUtil.isNotEmpty(plan.getExtraOptions())) {
            options.putAll(plan.getExtraOptions());
        }
        if (CollectionUtil.isNotEmpty(referenceVideos)) {
            options.put(
                    "referenceVideos",
                    referenceVideos.stream()
                            .map(ReferenceVideoInput::getVideoUrl)
                            .toList());
        }
        plannedRequest.setOptions(options);
        KlingVideoRequestBuilder.validateRequestInputs(modelConfig, plannedRequest);
    }

    private PreparedShot prepareImageShot(
            RightHandStoryboard sb,
            boolean single,
            StoryboardVideoFromImageGenerateRequest request,
            AiModelConfigVo modelConfig,
            Long userId,
            int takeCount,
            ExplicitAudioSelection snapshotSelection,
            boolean applyMutations,
            boolean validateRemoteUrls) {
        boolean useFrontPrompt = single && StrUtil.isNotBlank(request.getVideoPrompt());
        String videoPrompt = useFrontPrompt ? request.getVideoPrompt() : sb.getVideoPromptImage();
        if (StrUtil.isBlank(videoPrompt)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.62",
                    sb.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.10"));
        }
        if (videoPrompt.length() > MAX_PROMPT_LENGTH) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.63",
                    sb.getId(),
                    videoPrompt.length()));
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_TOO_LONG,
                    Messages.get("error.application_core.common.error.error_normalizer.1"));
        }
        if (!useFrontPrompt || sameEditorPrompt(videoPrompt, sb.getVideoPromptImage())) {
            videoPrompt =
                    normalizeStoredPromptForModel(videoPrompt, sb, modelConfig, request.getGenerateAudio(), userId);
        }
        List<ReferenceAudioInput> referenceAudios = resolveAndValidateReferenceAudios(
                videoPrompt,
                sb,
                userId,
                resolveShotAudioSelection(
                        single,
                        new ExplicitAudioSelection(
                                request.getReferenceAudioRecordIds(), request.getReferenceAudioIds()),
                        snapshotSelection),
                modelConfig,
                request.getGenerateAudio());
        videoPrompt = alignPromptWithResolvedRoleAudios(videoPrompt, sb, referenceAudios);
        int maxRef = ReferenceImageLimiter.resolveMax(modelConfig, MAX_REFERENCE_IMAGES);
        if (maxRef == ReferenceImageLimiter.FORBID) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.64",
                    sb.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.1"));
        }
        String refImageUrl = resolveImageDirectionInput(sb, single, request, userId, validateRemoteUrls);
        if (StrUtil.isBlank(refImageUrl)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.65",
                    sb.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.2"));
        }
        if (applyMutations && useFrontPrompt) {
            persistVideoPromptImage(sb.getId(), userId, videoPrompt);
        }
        List<ResolvedReference> references = new ArrayList<>();
        String planningPrompt = videoPrompt;
        String resolvedBaseImageUrl = (single && Objects.nonNull(request.getBaseImageRecordId()))
                ? resolveBaseImageUrl(request.getBaseImageRecordId(), sb, userId)
                : refImageUrl;
        if (FUNC_CODE_STORYBOARD_VIDEO_GRID.equals(modelConfig.getBusinessFuncCode())
                && "reference_to_video".equals(modelConfig.getCapabilityCode())) {
            ReferenceResolution resolution =
                    resolveReferences(videoPrompt, sb, userId, null, applyMutations, validateRemoteUrls);
            references.add(new ResolvedReference(0, "分镜宫格图", "分镜宫格图", null, false, refImageUrl));
            references.addAll(resolution.references);
            planningPrompt = "@图片0[分镜宫格图]为参考分镜图，按格子顺序切换为连续全画幅。\n" + resolution.prompt;
            resolvedBaseImageUrl = null;
        }
        VideoReferenceContext ctx = new VideoReferenceContext(
                planningPrompt,
                request.getUserInputText(),
                references,
                resolvedBaseImageUrl,
                modelConfig,
                request.getGenerateAudio(),
                maxRef);
        VideoReferencePlan plan = videoReferencePlanner.plan(ctx);
        String finalPrompt = plan.getFinalPrompt();
        if (StrUtil.length(finalPrompt) > MAX_PROMPT_LENGTH) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.66",
                    sb.getId(),
                    StrUtil.length(finalPrompt)));
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_TOO_LONG,
                    Messages.get("error.application_core.common.error.error_normalizer.1"));
        }
        return new PreparedShot(
                sb,
                finalPrompt,
                videoPrompt,
                plan.getReferenceImageUrls(),
                plan.getFirstFrameImageUrl(),
                useFrontPrompt ? request.getVideoPrompt() : null,
                takeCount,
                null,
                null,
                null,
                null,
                null,
                referenceAudios,
                StoryboardVideoAdvancedOptions.mergeModelParameters(
                        plan.getExtraOptions(), request.getModelParameters(), modelConfig),
                null,
                null,
                null,
                null,
                request.getModelParameters());
    }

    private PreparedShot preparePlannedImageShot(
            RightHandStoryboard storyboard,
            boolean single,
            StoryboardVideoFromImageGenerateRequest request,
            AiModelConfigVo modelConfig,
            Long userId,
            int takeCount) {
        if (StrUtil.isNotBlank(storyboard.getVideoPromptImage())) {
            return prepareImageShot(storyboard, single, request, modelConfig, userId, takeCount, null, false, false);
        }
        int maxReferences = ReferenceImageLimiter.resolveMax(modelConfig, MAX_REFERENCE_IMAGES);
        if (maxReferences == ReferenceImageLimiter.FORBID) {
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.1"));
        }
        String referenceImageUrl = resolveImageDirectionInput(storyboard, single, request, userId, false);
        if (StrUtil.isBlank(referenceImageUrl)) {
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.2"));
        }
        List<ReferenceAudioInput> referenceAudios = resolveAndValidateReferenceAudios(
                "",
                storyboard,
                userId,
                resolveShotAudioSelection(
                        single,
                        new ExplicitAudioSelection(
                                request.getReferenceAudioRecordIds(), request.getReferenceAudioIds()),
                        null),
                modelConfig,
                request.getGenerateAudio());
        List<ResolvedReference> references =
                List.of(new ResolvedReference(1, "参考图1", "参考图1", null, false, referenceImageUrl));
        String baseImageUrl = single && Objects.nonNull(request.getBaseImageRecordId())
                ? resolveBaseImageUrl(request.getBaseImageRecordId(), storyboard, userId)
                : null;
        VideoReferencePlan plan = videoReferencePlanner.plan(new VideoReferenceContext(
                "", null, references, baseImageUrl, modelConfig, request.getGenerateAudio(), maxReferences));
        return new PreparedShot(
                storyboard,
                null,
                null,
                plan.getReferenceImageUrls(),
                plan.getFirstFrameImageUrl(),
                null,
                takeCount,
                null,
                null,
                null,
                null,
                null,
                referenceAudios,
                StoryboardVideoAdvancedOptions.mergeModelParameters(
                        plan.getExtraOptions(), request.getModelParameters(), modelConfig),
                null,
                null,
                null,
                null,
                request.getModelParameters());
    }

    private String resolveImageDirectionInput(
            RightHandStoryboard storyboard,
            boolean single,
            StoryboardVideoFromImageGenerateRequest request,
            Long userId,
            boolean validateRemoteUrl) {
        String referenceImageUrl = null;
        boolean fromUpload = false;
        if (single && CollectionUtil.isNotEmpty(request.getImages())) {
            for (String candidate : request.getImages()) {
                String url = StrUtil.trim(candidate);
                if (StrUtil.isNotBlank(url)) {
                    referenceImageUrl = url;
                    fromUpload = true;
                    break;
                }
            }
        }
        if (!fromUpload) {
            return resolveBaseImageUrl(null, storyboard, userId);
        }
        if (!mediaUrlResolver.isSiteImageUrl(referenceImageUrl)) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.61"));
        }
        String fullUrl = mediaUrlResolver.toFullUrl(referenceImageUrl);
        if (validateRemoteUrl && !managedImageResourceValidator.isReadableImage(fullUrl)) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.61"));
        }
        return fullUrl;
    }

    private PreparedShot prepareEdgeShot(
            RightHandStoryboard sb,
            boolean single,
            StoryboardVideoEdgeGenerateRequest request,
            Map<Long, EdgeResolved> edgeMap,
            AiModelConfigVo modelConfig,
            Long userId,
            int takeCount,
            boolean applyMutations,
            boolean validateRemoteUrls) {
        EdgeResolved er = edgeMap.get(sb.getId());
        boolean firstFromUpload = er != null && StrUtil.isNotBlank(er.firstImageUrl);
        String firstUrl = (er == null)
                ? null
                : resolveEdgeFrameUrl(er.firstImageUrl, er.firstImageRecordId, sb, userId, validateRemoteUrls);
        if (StrUtil.isBlank(firstUrl)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.67",
                    sb.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.18"));
        }
        Long firstRecId = firstFromUpload ? null : (er != null ? er.firstImageRecordId : null);
        boolean lastFromUpload = er != null && StrUtil.isNotBlank(er.lastImageUrl);
        String lastUrl = (er == null)
                ? null
                : resolveEdgeFrameUrl(er.lastImageUrl, er.lastImageRecordId, sb, userId, validateRemoteUrls);
        Long lastRecId = lastFromUpload ? null : (er != null ? er.lastImageRecordId : null);
        String overridePrompt = single ? request.getVideoPrompt() : null;
        String videoPrompt = resolveVideoPrompt(overridePrompt, sb);
        if (StrUtil.isBlank(overridePrompt) || sameEditorPrompt(videoPrompt, sb.getVideoPrompt())) {
            videoPrompt =
                    normalizeStoredPromptForModel(videoPrompt, sb, modelConfig, request.getGenerateAudio(), userId);
        }
        List<ReferenceAudioInput> referenceAudios = resolveAndValidateReferenceAudios(
                videoPrompt,
                sb,
                userId,
                er == null ? null : er.audioSelection,
                modelConfig,
                request.getGenerateAudio());
        videoPrompt = alignPromptWithResolvedRoleAudios(videoPrompt, sb, referenceAudios);
        if (applyMutations && single && StrUtil.isNotBlank(overridePrompt)) {
            persistVideoPrompt(sb.getId(), userId, videoPrompt);
        }
        VideoReferenceContext ctx = new VideoReferenceContext(
                videoPrompt,
                request.getUserInputText(),
                List.of(),
                firstUrl,
                lastUrl,
                modelConfig,
                request.getGenerateAudio(),
                0);
        VideoReferencePlan plan = videoReferencePlanner.plan(ctx);
        String finalPrompt = plan.getFinalPrompt();
        if (StrUtil.length(finalPrompt) > MAX_PROMPT_LENGTH) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.68",
                    sb.getId(),
                    StrUtil.length(finalPrompt)));
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_TOO_LONG,
                    Messages.get("error.application_core.common.error.error_normalizer.1"));
        }
        return new PreparedShot(
                sb,
                finalPrompt,
                videoPrompt,
                new ArrayList<>(),
                plan.getFirstFrameImageUrl(),
                overridePrompt,
                takeCount,
                lastUrl,
                firstRecId,
                lastRecId,
                firstFromUpload ? er.firstImageUrl : null,
                lastFromUpload ? er.lastImageUrl : null,
                referenceAudios);
    }

    private String acquireShotLock(String lockKey, Long storyboardId) {
        String token = newLockToken();
        Boolean locked = redisCache
                .redisTemplate
                .opsForValue()
                .setIfAbsent(lockKey, token, FORM_LOCK_TTL_SECONDS, TimeUnit.SECONDS);
        if (Boolean.TRUE.equals(locked)) {
            if (hasActiveTaskInDb(storyboardId)) {
                releaseLockIfMine(lockKey, token);
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.69",
                        storyboardId));
                return null;
            }
            return token;
        }
        if (hasActiveTaskInDb(storyboardId)) {
            return null;
        }
        Object existing = redisCache.getCacheObject(lockKey);
        long lockTs = parseLeadingTs(existing);
        if (lockTs > 0 && System.currentTimeMillis() - lockTs < LOCK_INFLIGHT_GRACE_MS) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.70",
                    storyboardId));
            return null;
        }
        log.warn(Messages.get(
                "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.71", lockKey));
        releaseLockIfMine(lockKey, existing);
        String newToken = newLockToken();
        Boolean re = redisCache
                .redisTemplate
                .opsForValue()
                .setIfAbsent(lockKey, newToken, FORM_LOCK_TTL_SECONDS, TimeUnit.SECONDS);
        if (!Boolean.TRUE.equals(re)) {
            return null;
        }
        if (hasActiveTaskInDb(storyboardId)) {
            releaseLockIfMine(lockKey, newToken);
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.72",
                    storyboardId));
            return null;
        }
        return newToken;
    }

    private String newLockToken() {
        return System.currentTimeMillis() + ":" + java.util.UUID.randomUUID();
    }

    private void releaseLockIfMine(String lockKey, Object expectedValue) {
        if (lockKey == null || expectedValue == null) {
            return;
        }
        try {
            redisCache.redisTemplate.execute(
                    SHOT_LOCK_RELEASE_SCRIPT, java.util.Collections.singletonList(lockKey), expectedValue);
        } catch (Exception ignore) {
        }
    }

    private void renewLockIfMine(String lockKey, String token) {
        if (lockKey == null || token == null) {
            return;
        }
        try {
            redisCache.redisTemplate.execute(
                    SHOT_LOCK_RENEW_SCRIPT, java.util.Collections.singletonList(lockKey), token);
        } catch (Exception ignore) {
        }
    }

    private long parseLeadingTs(Object v) {
        if (v == null) {
            return 0L;
        }
        String s = String.valueOf(v).trim();
        int idx = s.indexOf(':');
        String head = idx >= 0 ? s.substring(0, idx) : s;
        try {
            return Long.parseLong(head);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    private StoryboardVideoGenerateVO submitBatch(
            Long userId,
            List<Long> ids,
            boolean single,
            int perShotCount,
            boolean batchWorkflow,
            boolean overwriteExistingFinal,
            String modelCode,
            AiModelConfigVo modelConfig,
            Long modelId,
            String aspectRatio,
            String resolution,
            Integer requestedDurationSeconds,
            Boolean generateAudio,
            String userInputText,
            String funcCode,
            String direction,
            BatchTaskSlotReservation inheritedReservation,
            ShotPreparer preparer) {
        generateAudio = resolveGenerateAudioOrDefault(modelConfig, generateAudio);
        assertGenerateAudioAllowed(modelConfig, generateAudio);
        List<PreparedShot> prepared = new ArrayList<>();
        List<ShotLock> heldLocks = new ArrayList<>();
        List<StoryboardVideoGenerateVO.ShotResult> rejected = new ArrayList<>();
        Map<String, Boolean> recommendationPolicyByScope = new LinkedHashMap<>();
        BatchTaskSlotReservation slotReservation = null;
        boolean acquiredHere = false;
        Integer fallbackDurationSeconds = Boolean.TRUE.equals(modelConfig.getSupportsDuration())
                ? StoryboardDurationResolver.resolve(requestedDurationSeconds, null, false, single, modelConfig)
                        .durationSeconds()
                : null;
        try {
            for (Long id : ids) {
                String lockKey = FORM_LOCK_PREFIX + TASK_TYPE_STORYBOARD_VIDEO_GENERATE + ":" + id;
                ShotLock heldThis = null;
                try {
                    RightHandStoryboard sb = loadAndCheckStoryboard(id, userId);
                    String token = acquireShotLock(lockKey, id);
                    if (token == null) {
                        if (single) {
                            throw new ServiceException(Messages.get(
                                    "error.application_core.media.service.impl.media_generation_service_impl.8"));
                        }
                        rejected.add(new StoryboardVideoGenerateVO.ShotResult(id, false, "任务处理中"));
                        continue;
                    }
                    heldThis = new ShotLock(lockKey, token);
                    heldLocks.add(heldThis);
                    String scopeKey = direction + ":" + sb.getProjectId() + ":" + sb.getEpisodeId();
                    boolean useRecommendedDuration = recommendationPolicyByScope.computeIfAbsent(
                            scopeKey, key -> usesStoryboardRecommendedDuration(direction, sb));
                    PreparedShot shot = preparer.prepare(sb);
                    Integer recommendedDurationSeconds = useRecommendedDuration
                            ? StoryboardDurationResolver.parseRecommendedDuration(sb.getScriptParams())
                            : null;
                    if (useRecommendedDuration && Objects.isNull(recommendedDurationSeconds)) {
                        String creationMode = resolveCreationMode(sb.getProjectId(), sb.getEpisodeId());
                        log.warn(Messages.get(
                                "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.73",
                                sb.getId(),
                                creationMode,
                                StoryboardDurationResolver.explainRecommendedDurationMiss(sb.getScriptParams())));
                    }
                    Resolution duration = Boolean.TRUE.equals(modelConfig.getSupportsDuration())
                            ? StoryboardDurationResolver.resolve(
                                    requestedDurationSeconds,
                                    recommendedDurationSeconds,
                                    useRecommendedDuration,
                                    single,
                                    modelConfig)
                            : new Resolution(null, null);
                    prepared.add(shot.withDuration(
                            recommendedDurationSeconds, duration.durationSeconds(), duration.source()));
                } catch (RuntimeException e) {
                    if (heldThis != null) {
                        releaseLockIfMine(heldThis.key, heldThis.token);
                        heldLocks.remove(heldThis);
                    }
                    if (single) {
                        throw e;
                    }
                    log.info(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.74",
                            id,
                            e.getMessage()));
                    rejected.add(new StoryboardVideoGenerateVO.ShotResult(id, false, shortReason(e.getMessage())));
                }
            }
            if (prepared.isEmpty()) {
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.75",
                        ids,
                        rejected.size()));
                if (ids.stream().filter(Objects::nonNull).distinct().count() > 1
                        && CollectionUtil.isNotEmpty(rejected)
                        && rejected.stream().allMatch(item -> "任务处理中".equals(item.getReason()))) {
                    throw new ServiceException(
                            Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.14"));
                }
                String reason =
                        rejected.isEmpty() ? "没有可生成的分镜" : rejected.get(0).getReason();
                throw TaskErrorPresentation.toServiceException(
                        reason,
                        Messages.get(
                                "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.11"));
            }
            slotReservation = resolveWorkflowSlot(prepared, inheritedReservation, batchWorkflow);
            acquiredHere = inheritedReservation == null && slotReservation != null;
            return createBatchTaskAndEnqueue(
                    userId,
                    modelCode,
                    modelId,
                    modelConfig,
                    aspectRatio,
                    resolution,
                    fallbackDurationSeconds,
                    generateAudio,
                    userInputText,
                    perShotCount,
                    funcCode,
                    direction,
                    prepared,
                    heldLocks,
                    rejected,
                    overwriteExistingFinal,
                    slotReservation);
        } catch (RuntimeException e) {
            for (ShotLock l : heldLocks) {
                releaseLockIfMine(l.key, l.token);
            }
            if (acquiredHere) {
                batchTaskSlotService.release(slotReservation);
            }
            if (e instanceof ReferenceAudioValidationException) {
                throw new ServiceException(e.getMessage());
            }
            throw e;
        }
    }

    private BatchTaskSlotReservation resolveWorkflowSlot(
            List<PreparedShot> prepared, BatchTaskSlotReservation inheritedReservation, boolean batchWorkflow) {
        RightHandStoryboard first = prepared.get(0).storyboard;
        boolean sameScope = prepared.stream()
                .allMatch(item -> Objects.equals(first.getProjectId(), item.storyboard.getProjectId())
                        && Objects.equals(first.getEpisodeId(), item.storyboard.getEpisodeId()));
        if (!sameScope) {
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.9"));
        }
        if (inheritedReservation != null) {
            if (!Objects.equals(first.getProjectId(), inheritedReservation.projectId())
                    || !Objects.equals(first.getEpisodeId(), inheritedReservation.episodeId())
                    || !inheritedReservation.logicalTypes().contains(BatchTaskLogicalType.STORYBOARD_VIDEO_WORKFLOW)) {
                throw new ServiceException(Messages.get("error.application_core.rps.queue.batch_task_slot_service.3"));
            }
            batchTaskSlotService.requireOwned(inheritedReservation);
            return inheritedReservation;
        }
        if (!batchWorkflow) {
            return null;
        }
        return batchTaskSlotService.acquireTaskSlots(
                first.getProjectId(), first.getEpisodeId(), List.of(BatchTaskLogicalType.STORYBOARD_VIDEO_WORKFLOW));
    }

    private StoryboardVideoGenerateVO createBatchTaskAndEnqueue(
            Long userId,
            String modelCode,
            Long modelId,
            AiModelConfigVo modelConfig,
            String aspectRatio,
            String resolution,
            Integer durationSeconds,
            Boolean generateAudio,
            String userInputText,
            int perShotCount,
            String funcCode,
            String direction,
            List<PreparedShot> prepared,
            List<ShotLock> heldLocks,
            List<StoryboardVideoGenerateVO.ShotResult> rejected,
            boolean overwriteExistingFinal,
            BatchTaskSlotReservation slotReservation) {
        RightHandStoryboard firstSb = prepared.get(0).storyboard;
        Long projectId = firstSb.getProjectId();
        Long episodeId = firstSb.getEpisodeId();

        int newSubtasks = 0;
        List<Long> acceptedIds = new ArrayList<>();
        List<Map<String, Object>> shotsSnapshot = new ArrayList<>();
        List<Map<String, Object>> allShotsSnapshot = new ArrayList<>();
        for (int i = 0; i < prepared.size(); i++) {
            PreparedShot ps = prepared.get(i);
            newSubtasks += ps.takeCount;
            acceptedIds.add(ps.storyboard.getId());
            Map<String, Object> s = new LinkedHashMap<>();
            s.put("storyboardId", ps.storyboard.getId());
            s.put("takeCount", ps.takeCount);
            s.put("lockToken", heldLocks.get(i).token);
            putEdgeSnapshot(s, ps);
            putDurationSnapshot(s, ps);
            shotsSnapshot.add(s);
            Map<String, Object> a = new LinkedHashMap<>();
            a.put("storyboardId", ps.storyboard.getId());
            a.put("takeCount", ps.takeCount);
            putEdgeSnapshot(a, ps);
            putDurationSnapshot(a, ps);
            allShotsSnapshot.add(a);
        }

        RightHandExtractTask task = new RightHandExtractTask();
        task.setProjectId(projectId);
        task.setEpisodeId(episodeId);
        task.setUserId(userId);
        task.setTaskType(TASK_TYPE_STORYBOARD_VIDEO_GENERATE);
        task.setModelCode(modelCode);
        Map<String, Object> inputMap = new LinkedHashMap<>();
        inputMap.put("direction", direction);
        inputMap.put("funcCode", funcCode);
        inputMap.put("storyboardIds", acceptedIds);
        inputMap.put("modelCode", modelCode);
        inputMap.put("capabilityCode", modelConfig.getCapabilityCode());
        inputMap.put("aspectRatio", aspectRatio);
        inputMap.put("resolution", resolution);
        inputMap.put("durationSeconds", durationSeconds);
        inputMap.put("countPerShot", perShotCount);
        inputMap.put("generateAudio", generateAudio);
        inputMap.put("userInputText", userInputText);
        inputMap.put("overwriteExistingFinal", overwriteExistingFinal);
        inputMap.put("shots", shotsSnapshot);
        inputMap.put("allShots", allShotsSnapshot);
        inputMap.put("runNo", 0);
        batchTaskSlotService.attachSnapshotMetadata(inputMap, slotReservation);
        try {
            task.setInputSnapshot(OBJECT_MAPPER.writeValueAsString(inputMap));
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.76",
                            direction),
                    e);
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.12"));
        }
        task.setStatus(TASK_STATUS_PENDING);
        task.setTotalCount(newSubtasks);
        task.setDelFlag(DEL_FLAG_NORMAL);
        task.setCreateTime(DateUtils.getNowDate());
        task.setCreateBy(String.valueOf(userId));
        precheckVideoBatchBalance(userId, modelConfig, aspectRatio, resolution, generateAudio, prepared);
        extractTaskService.save(task);
        Long taskId = task.getId();

        boolean enqueued;
        try {
            Map<Long, Integer> shotOrdinalById = new LinkedHashMap<>();
            Map<Long, List<Integer>> takeSlotsByShot = new LinkedHashMap<>();
            for (int i = 0; i < prepared.size(); i++) {
                PreparedShot ps = prepared.get(i);
                Long sid = ps.storyboard.getId();
                shotOrdinalById.put(sid, i);
                List<Integer> slots = new ArrayList<>();
                for (int s = 0; s < ps.takeCount; s++) {
                    slots.add(s);
                }
                takeSlotsByShot.put(sid, slots);
            }
            enqueued = buildJobsAndEnqueue(
                    taskId,
                    projectId,
                    episodeId,
                    userId,
                    modelCode,
                    modelId,
                    modelConfig,
                    aspectRatio,
                    resolution,
                    generateAudio,
                    userInputText,
                    perShotCount,
                    direction,
                    prepared,
                    heldLocks,
                    newSubtasks,
                    prepared.size(),
                    0,
                    new ArrayList<>(),
                    new ArrayList<>(),
                    new ArrayList<>(),
                    java.util.Collections.emptyMap(),
                    0,
                    false,
                    overwriteExistingFinal,
                    shotOrdinalById,
                    takeSlotsByShot);
        } catch (RuntimeException ex) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.77",
                            taskId),
                    ex);
            updateTaskFailed(
                    taskId,
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.12"));
            for (ShotLock l : heldLocks) {
                releaseLockIfMine(l.key, l.token);
            }
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
        }
        if (!enqueued) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.78",
                    taskId));
            updateTaskFailed(
                    taskId,
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.12"));
            for (ShotLock l : heldLocks) {
                releaseLockIfMine(l.key, l.token);
            }
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
        }

        StoryboardVideoGenerateVO vo = new StoryboardVideoGenerateVO();
        vo.setTaskId(taskId);
        vo.setStatus(TASK_STATUS_PENDING);
        vo.setModelName(modelCode);
        vo.setTotalShots(prepared.size());
        vo.setCountPerShot(perShotCount);
        vo.setTotalSubtasks(newSubtasks);
        List<StoryboardVideoGenerateVO.ShotResult> items = new ArrayList<>();
        for (PreparedShot ps : prepared) {
            items.add(new StoryboardVideoGenerateVO.ShotResult(ps.storyboard.getId(), true, null));
        }
        items.addAll(rejected);
        vo.setItems(items);
        return vo;
    }

    private void precheckVideoBatchBalance(
            Long userId,
            AiModelConfigVo modelConfig,
            String aspectRatio,
            String resolution,
            Boolean generateAudio,
            List<PreparedShot> prepared) {
        try {
            java.math.BigDecimal total = java.math.BigDecimal.ZERO;
            for (PreparedShot shot : prepared) {
                MediaVideoGenerateRequest media = buildVideoMediaRequest(
                        shot.storyboard,
                        shot,
                        modelConfig,
                        userId,
                        aspectRatio,
                        resolution,
                        shot.durationSeconds,
                        generateAudio,
                        Map.of());
                PreparedMediaBillingInput billing = mediaBillingQuotePreparer.prepareVideoBilling(media);
                BillingCalcResult calc =
                        billingPreHoldCalculationService.calculate(billing.modelConfig(), billing.billingInput());
                if (Objects.isNull(calc) || !calc.isMatched() || Objects.isNull(calc.getAmount())) {
                    return;
                }
                total = total.add(calc.getAmount().multiply(java.math.BigDecimal.valueOf(Math.max(shot.takeCount, 1))));
            }
            accountUpdateService.precheckBalance(userId, total);
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.warn(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.79",
                            userId),
                    e);
        }
    }

    private boolean buildJobsAndEnqueue(
            Long taskId,
            Long projectId,
            Long episodeId,
            Long userId,
            String modelCode,
            Long modelId,
            AiModelConfigVo modelConfig,
            String aspectRatio,
            String resolution,
            Boolean generateAudio,
            String userInputText,
            int perShotCount,
            String direction,
            List<PreparedShot> prepared,
            List<ShotLock> heldLocks,
            int newSubtasks,
            int totalShots,
            int seedSuccessCount,
            List<Long> seedRecordIds,
            List<Map<String, Object>> seedItems,
            List<Map<String, Object>> seedShotResults,
            Map<Long, Map<String, Object>> seedShotPrior,
            int runNo,
            boolean forcePartial,
            boolean overwriteExistingFinal,
            Map<Long, Integer> shotOrdinalById,
            Map<Long, List<Integer>> takeSlotsByShot) {
        fanInSupport.cleanup(taskId);
        String genType = DIRECTION_EDGE.equals(direction) ? GEN_TYPE_EDGE : GEN_TYPE_I2V;
        List<VideoGenJob> shotJobs = new ArrayList<>();
        for (int i = 0; i < prepared.size(); i++) {
            PreparedShot ps = prepared.get(i);
            ShotLock lock = heldLocks.get(i);
            Long sid = ps.storyboard.getId();
            int ordinal = (shotOrdinalById != null && shotOrdinalById.get(sid) != null) ? shotOrdinalById.get(sid) : i;
            long bizSeqBase;
            try {
                bizSeqBase = Math.addExact(
                        Math.multiplyExact(taskId, MediaGenFanInSupport.BIZ_SEQ_PARENT_FACTOR), (long) ordinal * 1000L);
            } catch (ArithmeticException overflow) {
                log.error(
                        Messages.get(
                                "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.80",
                                taskId,
                                ordinal),
                        overflow);
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
            }
            List<Integer> takeSlots = (takeSlotsByShot != null) ? takeSlotsByShot.get(sid) : null;
            if (CollectionUtil.isEmpty(takeSlots)) {
                takeSlots = new ArrayList<>();
                for (int s = 0; s < ps.takeCount; s++) {
                    takeSlots.add(s);
                }
            }
            Integer jobDurationSeconds =
                    Boolean.TRUE.equals(modelConfig.getSupportsDuration()) ? ps.durationSeconds : null;
            shotJobs.add(new VideoGenJob(
                    taskId,
                    userId,
                    ps.storyboard,
                    modelCode,
                    modelId,
                    modelConfig,
                    ps.finalPrompt,
                    ps.rawVideoPrompt,
                    ps.referenceImages,
                    ps.baseImageUrl,
                    ps.takeCount,
                    aspectRatio,
                    resolution,
                    jobDurationSeconds,
                    generateAudio,
                    userInputText,
                    ps.userVideoPromptInput,
                    bizSeqBase,
                    takeSlots,
                    lock.key,
                    lock.token,
                    genType,
                    ps.lastFrameImageUrl,
                    ps.firstImageRecordId,
                    ps.lastImageRecordId,
                    ps.referenceAudios,
                    ps.referenceVideos,
                    ps.providerExtraOptions,
                    overwriteExistingFinal));
        }
        VideoBatchJob batchJob = new VideoBatchJob(
                taskId,
                userId,
                modelCode,
                perShotCount,
                totalShots,
                seedSuccessCount + newSubtasks,
                seedSuccessCount,
                runNo,
                shotJobs,
                new ArrayList<>(heldLocks),
                seedRecordIds,
                seedItems,
                seedShotResults,
                seedShotPrior,
                forcePartial);
        return taskQueueService.submitLocalTask(
                taskId,
                projectId,
                episodeId,
                userId,
                modelCode,
                TASK_TYPE_STORYBOARD_VIDEO_GENERATE,
                () -> runAsyncBatch(batchJob));
    }

    private Map<String, Object> buildShotResultEntry(
            VideoBatchJob batch,
            VideoGenJob shot,
            List<Long> shotRecordIds,
            int shotSuccess,
            List<Integer> failedTakes) {
        Long sid = shot.storyboard.getId();
        Map<String, Object> prior = batch.seedShotPrior.get(sid);
        int origTakeCount = shot.videoCount;
        int baseSuccess = 0;
        List<Long> mergedRecordIds = new ArrayList<>();
        if (prior != null) {
            if (prior.get("takeCount") instanceof Number n) {
                origTakeCount = n.intValue();
            }
            if (prior.get("successCount") instanceof Number n) {
                baseSuccess = n.intValue();
            }
            if (prior.get("recordIds") instanceof List<?> list) {
                for (Object o : list) {
                    if (o instanceof Number n) {
                        mergedRecordIds.add(n.longValue());
                    }
                }
            }
        }
        mergedRecordIds.addAll(shotRecordIds);
        Map<String, Object> sr = new LinkedHashMap<>();
        sr.put("storyboardId", sid);
        sr.put("takeCount", origTakeCount);
        sr.put("successCount", baseSuccess + shotSuccess);
        sr.put("recordIds", mergedRecordIds);
        if (!failedTakes.isEmpty()) {
            sr.put("failedTakes", failedTakes);
        }
        return sr;
    }

    private Map<String, Object> buildBatchResultMap(
            VideoBatchJob batch,
            int total,
            List<Long> recordIds,
            List<Map<String, Object>> items,
            List<Map<String, Object>> shotResults,
            List<Map<String, Object>> failedItems) {
        Map<String, Object> resultMap = new LinkedHashMap<>();
        resultMap.put("modelCode", batch.modelCode);
        resultMap.put("totalShots", batch.totalShots);
        resultMap.put("countPerShot", batch.countPerShot);
        resultMap.put("totalSubtasks", total);
        resultMap.put("successCount", recordIds.size());
        resultMap.put("failCount", failedItems.size());
        resultMap.put("recordIds", recordIds);
        resultMap.put("items", items);
        resultMap.put("shots", shotResults);
        if (!failedItems.isEmpty()) {
            resultMap.put("failedItems", failedItems);
        }
        return resultMap;
    }

    private String buildShotGenParamsJson(
            Long parentTaskId,
            Long storyboardId,
            String modelCode,
            String aspectRatio,
            String resolution,
            Integer durationSeconds,
            int takeCount,
            Boolean generateAudio,
            String userInputText,
            String videoPromptInput,
            int takeIndex,
            long bizSeq) {
        Map<String, Object> genParamsMap = new LinkedHashMap<>();
        genParamsMap.put("parentTaskId", parentTaskId);
        genParamsMap.put("storyboardId", storyboardId);
        genParamsMap.put("modelCode", modelCode);
        genParamsMap.put("aspectRatio", aspectRatio);
        genParamsMap.put("resolution", resolution);
        genParamsMap.put("durationSeconds", durationSeconds);
        genParamsMap.put("count", takeCount);
        genParamsMap.put("takeIndex", takeIndex);
        genParamsMap.put("bizSeq", bizSeq);
        genParamsMap.put("generateAudio", generateAudio);
        genParamsMap.put("userInputText", userInputText);
        genParamsMap.put("videoPromptInput", videoPromptInput);
        try {
            return OBJECT_MAPPER.writeValueAsString(genParamsMap);
        } catch (Exception e) {
            log.warn(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.81",
                            storyboardId),
                    e);
            return "{\"parentTaskId\":" + parentTaskId + ",\"storyboardId\":" + storyboardId + ",\"takeIndex\":"
                    + takeIndex + ",\"bizSeq\":" + bizSeq + "}";
        }
    }

    private void runAsyncBatch(VideoBatchJob batch) {
        Long taskId = batch.taskId;
        String dispatchToken = taskQueueService.currentLocalDispatchToken(taskId);
        boolean heartbeatActivated = false;
        try {
            if (assetExtractService.isTaskCancelled(taskId)) {
                if (updateTaskCancelled(taskId)) {
                    sseManager.sendCancelled(
                            taskId,
                            Messages.get(
                                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
                }
                releaseBatchLocksAndSlots(batch, dispatchToken);
                return;
            }
            if (!updateTaskStatus(taskId, TASK_STATUS_PROCESSING, null, TASK_STATUS_PENDING)) {
                log.warn(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.82",
                        taskId));
                return;
            }
            assetExtractService.markTaskProcessing(taskId);
            heartbeatActivated = true;
            if (assetExtractService.isTaskCancelled(taskId)) {
                if (updateTaskCancelled(taskId)) {
                    sseManager.sendCancelled(
                            taskId,
                            Messages.get(
                                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
                }
                releaseBatchLocksAndSlots(batch, dispatchToken);
                return;
            }

            int totalTakes = 0;
            for (VideoGenJob s : batch.shots) {
                totalTakes += s.takeSlots.size();
            }
            int submittedTakes = 0;
            pushSubmitProgress(taskId, totalTakes, 0);

            int asyncPending = 0;
            boolean cancelledMid = false;
            outer:
            for (VideoGenJob shot : batch.shots) {
                renewLockIfMine(shot.lockKey, shot.lockToken);
                try {
                    assetExtractService.touchTaskProcessing(taskId);
                } catch (Exception ignore) {
                }
                for (int idx = 0; idx < shot.takeSlots.size(); idx++) {
                    int slot = shot.takeSlots.get(idx);
                    if (assetExtractService.isTaskCancelled(taskId)) {
                        cancelledMid = true;
                        break outer;
                    }
                    long bizSeq = Math.addExact(shot.bizSeqBase, slot);
                    String genParamsJson = buildShotGenParamsJson(
                            shot.taskId,
                            shot.storyboard.getId(),
                            shot.modelCode,
                            shot.aspectRatio,
                            shot.resolution,
                            shot.durationSeconds,
                            shot.videoCount,
                            shot.generateAudio,
                            shot.userInputText,
                            shot.userVideoPromptInput,
                            slot,
                            bizSeq);
                    try {
                        String reused = reconcileExistingMediaUrl(bizSeq);
                        if (StrUtil.isNotBlank(reused)) {
                            batchParentSubmissionGuard.executeManagedBusinessCommit(taskId, dispatchToken, () -> {
                                persistGenRecordIdempotent(shot, bizSeq, reused, genParamsJson);
                                return null;
                            });
                            continue;
                        }
                        MediaTaskResponse resp = submitSingleVideoMedia(shot, bizSeq, genParamsJson, dispatchToken);
                        String st = Objects.isNull(resp) ? null : resp.getStatus();
                        if (TASK_STATUS_SUCCEEDED.equals(st)) {
                            if (Objects.nonNull(resp) && StrUtil.isNotBlank(resp.getOssUrl())) {
                                try {
                                    batchParentSubmissionGuard.executeManagedBusinessCommit(
                                            taskId, dispatchToken, () -> {
                                                persistGenRecordIdempotent(
                                                        shot, bizSeq, resp.getOssUrl(), genParamsJson);
                                                return null;
                                            });
                                } catch (Exception pe) {
                                    log.error(
                                            Messages.get(
                                                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.83",
                                                    taskId,
                                                    bizSeq),
                                            pe);
                                }
                            } else {
                                asyncPending++;
                            }
                        } else if (Objects.nonNull(st) && VIDEO_IN_PROGRESS_STATUSES.contains(st)) {
                            asyncPending++;
                        } else {
                            boolean contentRejected = Objects.nonNull(resp)
                                    && TaskErrorCode.UPSTREAM_CONTENT_FILTERED
                                            .name()
                                            .equals(resp.getErrorCode());
                            if (contentRejected) {
                                log.warn(Messages.get(
                                        "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.84",
                                        taskId,
                                        shot.storyboard.getId(),
                                        st));
                            } else {
                                log.error(Messages.get(
                                        "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.85",
                                        taskId,
                                        shot.storyboard.getId(),
                                        st));
                            }
                            if (Objects.nonNull(resp) && Objects.nonNull(resp.getTaskId())) {
                                onMediaVideoTaskTerminal(resp.getTaskId(), false, null);
                            } else {
                                batchParentSubmissionGuard.executeManagedBusinessCommit(taskId, dispatchToken, () -> {
                                    fanInSupport.incrFail(taskId, "媒体任务提交失败");
                                    return null;
                                });
                            }
                        }
                    } catch (ShotInFlightException inflight) {
                        asyncPending++;
                        log.info(
                                "storyboard video batch take has inflight media task: taskId={}, storyboardId={}, take={}",
                                taskId,
                                shot.storyboard.getId(),
                                slot + 1);
                    } catch (BatchTaskExecutionRejectedException rejected) {
                        cancelledMid = true;
                        break outer;
                    } catch (Exception perItemEx) {
                        log.error(Messages.get(
                                "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.86",
                                taskId,
                                shot.storyboard.getId(),
                                slot + 1,
                                perItemEx.getMessage()));
                        int takeNumber = slot + 1;
                        batchParentSubmissionGuard.executeManagedBusinessCommit(taskId, dispatchToken, () -> {
                            fanInSupport.incrFail(
                                    taskId, shot.storyboard.getId(), takeNumber, dispatchToken, perItemEx);
                            return null;
                        });
                    } finally {
                        submittedTakes++;
                        pushSubmitProgress(taskId, totalTakes, submittedTakes);
                    }
                }
            }

            if (cancelledMid || assetExtractService.isTaskCancelled(taskId)) {
                if (cancelVideoBatchAtCheckpointSerialized(taskId)) {
                    releaseBatchLocksAndSlots(batch, dispatchToken);
                }
                return;
            }
            if (asyncPending > 0) {
                assetExtractService.touchTaskProcessing(taskId);
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.87",
                        taskId,
                        asyncPending));
                return;
            }
            batchParentSubmissionGuard.executeManagedBusinessCommit(taskId, dispatchToken, () -> {
                finalizeVideoBatchIfDone(taskId);
                return null;
            });
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.88",
                            taskId),
                    e);
            TaskErrorResult errorResult = ErrorNormalizer.normalize(e);
            if (updateTaskFailed(taskId, errorResult)) {
                sseManager.sendError(taskId, errorResult);
            }
            releaseBatchLocksAndSlots(batch, dispatchToken);
        } finally {
            if (heartbeatActivated) {
                assetExtractService.deactivateTaskProcessingHeartbeat(taskId);
            }
        }
    }

    private void releaseBatchLocksAndSlots(VideoBatchJob batch, String dispatchToken) {
        for (ShotLock l : batch.shotLocks) {
            releaseLockIfMine(l.key, l.token);
        }
        try {
            assetExtractService.clearCancelFlag(batch.taskId, dispatchToken);
        } catch (Exception ignore) {
        }
        try {
            assetExtractService.releaseTaskSlots(batch.taskId, dispatchToken);
        } catch (Exception ignore) {
        }
    }

    private boolean cancelVideoBatchAtCheckpoint(Long taskId) {
        try {
            RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
            if (Objects.isNull(task) || !TASK_STATUS_PROCESSING.equals(task.getStatus())) {
                return false;
            }
            int total = task.getTotalCount() == null ? 0 : task.getTotalCount();
            List<Long> storyboardIds = fanInSupport.parseBatchStoryboardIds(task.getInputSnapshot());
            if (total > 0 && CollectionUtil.isEmpty(storyboardIds)) {
                log.error(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.89",
                        taskId));
                return false;
            }
            List<RightHandGenRecord> succ = loadSucceededRecordsByParentTask(taskId, storyboardIds);
            int successCount = succ.size();
            int failCount = fanInSupport.getFailCount(taskId);
            int pendingCount = Math.max(total - successCount - failCount, 0);
            Map<String, Object> resultMap = buildFinalizeResultMap(task, succ, total, successCount, failCount);
            resultMap.put("pendingCount", pendingCount);
            String resultJson = null;
            try {
                resultJson = OBJECT_MAPPER.writeValueAsString(resultMap);
            } catch (Exception e) {
                log.warn(
                        Messages.get(
                                "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.90",
                                taskId),
                        e);
            }
            boolean updated = updateTaskCancelledWithResult(taskId, resultJson);
            if (updated) {
                try {
                    sseManager.sendCancelled(
                            taskId,
                            Messages.get(
                                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
                } catch (Exception e) {
                    log.warn(
                            Messages.get(
                                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.91",
                                    taskId),
                            e);
                }
                try {
                    fanInSupport.cleanup(taskId);
                } catch (Exception e) {
                    log.warn(
                            Messages.get(
                                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.92",
                                    taskId),
                            e);
                }
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.93",
                        taskId,
                        total,
                        successCount,
                        failCount,
                        pendingCount));
            }
            return updated;
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.94",
                            taskId),
                    e);
            return false;
        }
    }

    private boolean cancelVideoBatchAtCheckpointSerialized(Long taskId) {
        try {
            return batchParentSubmissionGuard.execute(taskId, () -> cancelVideoBatchAtCheckpoint(taskId));
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.95",
                            taskId),
                    e);
            return false;
        }
    }

    private record VideoResumeBillingPlan(
            RightHandExtractTask task,
            AiModelConfigVo modelConfig,
            String direction,
            String aspectRatio,
            String resolution,
            Boolean generateAudio,
            List<PreparedShot> shots) {}

    @Override
    public BillingQuoteVO quoteResumeVideo(Long taskId, Long userId) {
        VideoResumeBillingPlan plan = prepareVideoResumeBillingPlan(taskId, userId);
        List<BillingQuoteVO> items = new ArrayList<>(plan.shots().size());
        for (PreparedShot shot : plan.shots()) {
            MediaVideoGenerateRequest request = buildVideoMediaRequest(
                    shot.storyboard,
                    shot,
                    plan.modelConfig(),
                    userId,
                    plan.aspectRatio(),
                    plan.resolution(),
                    shot.durationSeconds,
                    plan.generateAudio(),
                    Map.of());
            PreparedMediaBillingInput prepared = mediaBillingQuotePreparer.prepareVideoBilling(request);
            BillingCalcResult result =
                    billingPreHoldCalculationService.calculate(prepared.modelConfig(), prepared.billingInput());
            if (result == null || !result.isMatched()) {
                throw new ServiceException(
                        result == null
                                ? Messages.get(
                                        "error.application_core.billing.service.impl.billing_facade_service_impl.4")
                                : result.getErrorMessage());
            }
            items.add(billingQuoteAssembler.single("TASK_RESUME", prepared.modelConfig(), result, shot.takeCount));
        }
        return billingQuoteAssembler.aggregate("TASK_RESUME", items);
    }

    private VideoResumeBillingPlan prepareVideoResumeBillingPlan(Long taskId, Long userId) {
        validateUserId(userId);
        if (taskId == null || taskId <= 0) {
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        RightHandExtractTask task = extractTaskService.getById(taskId);
        if (task == null || !DEL_FLAG_NORMAL.equals(task.getDelFlag()) || !Objects.equals(userId, task.getUserId())) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_task_access.1"));
        }
        if (!TASK_TYPE_STORYBOARD_VIDEO_GENERATE.equals(task.getTaskType())) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.43"));
        }
        if (!TASK_STATUS_PARTIAL_FAILED.equals(task.getStatus())
                && !TASK_STATUS_FAILED.equals(task.getStatus())
                && !TASK_STATUS_CANCELLED.equals(task.getStatus())) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.50"));
        }
        JsonNode input;
        try {
            input = OBJECT_MAPPER.readTree(StrUtil.blankToDefault(task.getInputSnapshot(), "{}"));
        } catch (Exception e) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.21"));
        }
        if (input.path("runNo").asInt(0) >= MAX_RUN_NO) {
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.7"));
        }
        String direction = input.path("direction").asText(DIRECTION_MULTI);
        String modelCode = input.path("modelCode").asText(null);
        String funcCode = input.hasNonNull("funcCode") ? input.get("funcCode").asText() : null;
        if (StrUtil.isBlank(funcCode)) {
            funcCode = resolveFuncCodeByDirection(direction);
        }
        String resolvedModelCode = resolveModelCode(modelCode, funcCode);
        AiModelConfigVo modelConfig = requireResumeVideoModel(
                resolvedModelCode,
                funcCode,
                direction,
                input.path("capabilityCode").asText(null));
        if (modelConfig == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.model.canvas_model_library_service.2"));
        }
        Boolean generateAudio =
                input.hasNonNull("generateAudio") ? input.get("generateAudio").asBoolean() : null;
        generateAudio = resolveGenerateAudioOrDefault(modelConfig, generateAudio);
        assertGenerateAudioAllowed(modelConfig, generateAudio);

        LinkedHashMap<Long, Integer> takeByShot = new LinkedHashMap<>();
        Map<Long, Integer> recommendedDurationByShot = new LinkedHashMap<>();
        Map<Long, Integer> durationByShot = new LinkedHashMap<>();
        Map<Long, String> durationSourceByShot = new LinkedHashMap<>();
        Map<Long, EdgeResolved> edgeByShot = new LinkedHashMap<>();
        Integer legacyDuration = input.hasNonNull("durationSeconds")
                ? input.get("durationSeconds").asInt()
                : null;
        JsonNode allShots = input.path("allShots");
        if (!allShots.isArray() || allShots.isEmpty()) {
            allShots = input.path("shots");
        }
        if (allShots.isArray()) {
            for (JsonNode node : allShots) {
                long storyboardId = node.path("storyboardId").asLong(0L);
                int takeCount = node.path("takeCount").asInt(0);
                if (storyboardId <= 0L || takeCount <= 0) {
                    continue;
                }
                takeByShot.put(storyboardId, takeCount);
                Integer recommended = readPositiveSnapshotInt(node, "recommendedDurationSeconds");
                Integer duration = readPositiveSnapshotInt(node, "durationSeconds");
                String durationSource = node.path("durationSource").asText(null);
                if (duration == null && legacyDuration != null && legacyDuration > 0) {
                    duration = legacyDuration;
                    durationSource = StoryboardDurationResolver.SOURCE_LEGACY_FALLBACK;
                }
                recommendedDurationByShot.put(storyboardId, recommended);
                durationByShot.put(storyboardId, duration);
                durationSourceByShot.put(storyboardId, StrUtil.trimToNull(durationSource));
                String firstUrl = node.path("firstImageUrl").asText(null);
                String lastUrl = node.path("lastImageUrl").asText(null);
                long firstId = node.path("firstImageRecordId").asLong(0L);
                long lastId = node.path("lastImageRecordId").asLong(0L);
                ExplicitAudioSelection audioSelection = parseAudioSelectionSnapshot(node);
                List<Long> referenceVideoRecordIds = parseLongArraySnapshot(node, SNAPSHOT_KEY_VIDEO_RECORD_IDS);
                if (StrUtil.isNotBlank(firstUrl)
                        || StrUtil.isNotBlank(lastUrl)
                        || firstId > 0L
                        || lastId > 0L
                        || !audioSelection.isEmpty()
                        || CollectionUtil.isNotEmpty(referenceVideoRecordIds)
                        || !StoryboardVideoAdvancedOptions.read(node).isEmpty()) {
                    edgeByShot.put(
                            storyboardId,
                            new EdgeResolved(
                                    StrUtil.trimToNull(firstUrl),
                                    firstId > 0L ? firstId : null,
                                    StrUtil.trimToNull(lastUrl),
                                    lastId > 0L ? lastId : null,
                                    audioSelection,
                                    referenceVideoRecordIds,
                                    StoryboardVideoAdvancedOptions.read(node)));
                }
            }
        }
        if (takeByShot.isEmpty()) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.21"));
        }
        Map<Long, TreeSet<Integer>> succeeded = new LinkedHashMap<>();
        for (RightHandGenRecord record : loadSucceededRecordsByParentTask(taskId, takeByShot.keySet())) {
            Long storyboardId = record.getStoryboardId();
            int takeCount = takeByShot.getOrDefault(storyboardId, 0);
            if (takeCount <= 0) {
                continue;
            }
            TreeSet<Integer> slots = succeeded.computeIfAbsent(storyboardId, key -> new TreeSet<>());
            Integer slot = parseTakeIndexFromGenParams(record.getGenParams());
            if (slot != null) {
                if (slot < 0 || slot >= takeCount || slots.contains(slot)) {
                    continue;
                }
            } else {
                for (int index = 0; index < takeCount; index++) {
                    if (!slots.contains(index)) {
                        slot = index;
                        break;
                    }
                }
            }
            if (slot != null) {
                slots.add(slot);
            }
        }
        boolean imageLike = DIRECTION_IMAGE.equals(direction) || DIRECTION_GRID.equals(direction);
        boolean edge = DIRECTION_EDGE.equals(direction);
        String userInputText =
                input.hasNonNull("userInputText") ? input.get("userInputText").asText() : null;
        List<PreparedShot> shots = new ArrayList<>();
        for (Map.Entry<Long, Integer> entry : takeByShot.entrySet()) {
            int remaining = entry.getValue()
                    - succeeded.getOrDefault(entry.getKey(), new TreeSet<>()).size();
            if (remaining <= 0) {
                continue;
            }
            RightHandStoryboard storyboard = loadAndCheckStoryboard(entry.getKey(), userId);
            PreparedShot shot;
            if (edge) {
                StoryboardVideoEdgeGenerateRequest request = new StoryboardVideoEdgeGenerateRequest();
                request.setGenerateAudio(generateAudio);
                request.setUserInputText(userInputText);
                shot = prepareEdgeShot(
                        storyboard, false, request, edgeByShot, modelConfig, userId, remaining, false, false);
            } else if (imageLike) {
                StoryboardVideoFromImageGenerateRequest request = new StoryboardVideoFromImageGenerateRequest();
                request.setGenerateAudio(generateAudio);
                request.setUserInputText(userInputText);
                EdgeResolved snapshot = edgeByShot.get(entry.getKey());
                StoryboardVideoAdvancedOptions.restore(request, snapshot == null ? null : snapshot.videoOptions);
                shot = prepareImageShot(
                        storyboard,
                        false,
                        request,
                        modelConfig,
                        userId,
                        remaining,
                        snapshot == null ? null : snapshot.audioSelection,
                        false,
                        false);
            } else {
                StoryboardVideoGenerateRequest request = new StoryboardVideoGenerateRequest();
                request.setGenerateAudio(generateAudio);
                request.setUserInputText(userInputText);
                EdgeResolved snapshot = edgeByShot.get(entry.getKey());
                StoryboardVideoAdvancedOptions.restore(request, snapshot == null ? null : snapshot.videoOptions);
                shot = prepareMultiShot(
                        storyboard,
                        false,
                        request,
                        modelConfig,
                        userId,
                        remaining,
                        snapshot == null ? null : snapshot.audioSelection,
                        snapshot == null ? null : snapshot.referenceVideoRecordIds,
                        false,
                        false);
            }
            shots.add(shot.withDuration(
                    recommendedDurationByShot.get(entry.getKey()),
                    durationByShot.get(entry.getKey()),
                    durationSourceByShot.get(entry.getKey())));
        }
        if (shots.isEmpty()) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.51"));
        }
        return new VideoResumeBillingPlan(
                task,
                modelConfig,
                direction,
                input.hasNonNull("aspectRatio") ? input.get("aspectRatio").asText() : null,
                input.hasNonNull("resolution") ? input.get("resolution").asText() : null,
                generateAudio,
                List.copyOf(shots));
    }

    @Override
    public StoryboardVideoGenerateVO resumeVideo(Long taskId, Long userId) {
        validateUserId(userId);
        if (Objects.isNull(taskId) || taskId <= 0) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.96",
                    taskId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        RightHandExtractTask task = extractTaskService.getById(taskId);
        if (Objects.isNull(task) || !DEL_FLAG_NORMAL.equals(task.getDelFlag())) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_task_access.1"));
        }
        if (!Objects.equals(userId, task.getUserId())) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.97",
                    taskId,
                    task.getUserId(),
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.3"));
        }
        if (!TASK_TYPE_STORYBOARD_VIDEO_GENERATE.equals(task.getTaskType())) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.43"));
        }
        if (TASK_STATUS_PENDING.equals(task.getStatus())
                || TASK_STATUS_QUEUED.equals(task.getStatus())
                || TASK_STATUS_PROCESSING.equals(task.getStatus())) {
            StoryboardVideoGenerateVO vo = new StoryboardVideoGenerateVO();
            vo.setTaskId(taskId);
            vo.setStatus(task.getStatus());
            vo.setModelName(task.getModelCode());
            vo.setTotalSubtasks(task.getTotalCount());
            return vo;
        }
        if (!TASK_STATUS_PARTIAL_FAILED.equals(task.getStatus())
                && !TASK_STATUS_FAILED.equals(task.getStatus())
                && !TASK_STATUS_CANCELLED.equals(task.getStatus())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.98",
                    taskId,
                    task.getStatus()));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.50"));
        }
        VideoResumeBillingPlan preparedResume = prepareVideoResumeBillingPlan(taskId, userId);
        String originalStatus = task.getStatus();
        String originalInputSnapshot = task.getInputSnapshot();

        JsonNode input;
        try {
            input = OBJECT_MAPPER.readTree(StrUtil.blankToDefault(task.getInputSnapshot(), "{}"));
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.99",
                            taskId),
                    e);
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.21"));
        }
        String direction = input.path("direction").asText(DIRECTION_MULTI);
        String modelCode = input.path("modelCode").asText(null);
        String aspectRatio =
                input.hasNonNull("aspectRatio") ? input.get("aspectRatio").asText() : null;
        String resolution =
                input.hasNonNull("resolution") ? input.get("resolution").asText() : null;
        Integer durationSeconds = input.hasNonNull("durationSeconds")
                ? input.get("durationSeconds").asInt()
                : null;
        Boolean generateAudio =
                input.hasNonNull("generateAudio") ? input.get("generateAudio").asBoolean() : null;
        String userInputText =
                input.hasNonNull("userInputText") ? input.get("userInputText").asText() : null;
        int perShotCount = input.path("countPerShot").asInt(1);
        boolean overwriteExistingFinal = !input.has("overwriteExistingFinal")
                || input.path("overwriteExistingFinal").asBoolean(true);
        int priorRunNo = input.path("runNo").asInt(0);
        if (priorRunNo >= MAX_RUN_NO) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.100",
                    taskId,
                    priorRunNo));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.7"));
        }
        int newRunNo = priorRunNo + 1;
        Integer originalTotalCount = task.getTotalCount();

        List<Long> seedRecordIds = new ArrayList<>();
        List<Map<String, Object>> seedItems = new ArrayList<>();
        List<Map<String, Object>> seedShotResults = new ArrayList<>();
        Map<Long, Map<String, Object>> seedShotPrior = new LinkedHashMap<>();
        Map<Long, Map<String, Object>> priorShotFull = new LinkedHashMap<>();
        Map<Long, Integer> remainByShot = new LinkedHashMap<>();

        java.util.LinkedHashMap<Long, Integer> origTakeByShot = new java.util.LinkedHashMap<>();
        Map<Long, Integer> recommendedDurationByShot = new LinkedHashMap<>();
        Map<Long, Integer> durationByShot = new LinkedHashMap<>();
        Map<Long, String> durationSourceByShot = new LinkedHashMap<>();
        Map<Long, EdgeResolved> edgeResolvedByShot = new LinkedHashMap<>();
        JsonNode allShotsNode = input.path("allShots");
        if (!allShotsNode.isArray() || allShotsNode.isEmpty()) {
            allShotsNode = input.path("shots");
        }
        if (allShotsNode.isArray()) {
            for (JsonNode an : allShotsNode) {
                long sid = an.path("storyboardId").asLong(0);
                int tc = an.path("takeCount").asInt(0);
                if (sid > 0 && tc > 0) {
                    origTakeByShot.put(sid, tc);
                    Integer recommended = readPositiveSnapshotInt(an, "recommendedDurationSeconds");
                    Integer actualDuration = readPositiveSnapshotInt(an, "durationSeconds");
                    String durationSource = an.path("durationSource").asText(null);
                    if (Objects.isNull(actualDuration) && Objects.nonNull(durationSeconds) && durationSeconds > 0) {
                        actualDuration = durationSeconds;
                        durationSource = StoryboardDurationResolver.SOURCE_LEGACY_FALLBACK;
                    }
                    recommendedDurationByShot.put(sid, recommended);
                    durationByShot.put(sid, actualDuration);
                    durationSourceByShot.put(sid, StrUtil.trimToNull(durationSource));
                }
                String firstUrl = an.path("firstImageUrl").asText(null);
                String lastUrl = an.path("lastImageUrl").asText(null);
                long firstId = an.path("firstImageRecordId").asLong(0);
                long lastId = an.path("lastImageRecordId").asLong(0);
                ExplicitAudioSelection audioSelection = parseAudioSelectionSnapshot(an);
                List<Long> referenceVideoRecordIds = parseLongArraySnapshot(an, SNAPSHOT_KEY_VIDEO_RECORD_IDS);
                if (sid > 0
                        && (StrUtil.isNotBlank(firstUrl)
                                || StrUtil.isNotBlank(lastUrl)
                                || firstId > 0
                                || lastId > 0
                                || !audioSelection.isEmpty()
                                || CollectionUtil.isNotEmpty(referenceVideoRecordIds)
                                || !StoryboardVideoAdvancedOptions.read(an).isEmpty())) {
                    edgeResolvedByShot.put(
                            sid,
                            new EdgeResolved(
                                    StrUtil.trimToNull(firstUrl),
                                    firstId > 0 ? firstId : null,
                                    StrUtil.trimToNull(lastUrl),
                                    lastId > 0 ? lastId : null,
                                    audioSelection,
                                    referenceVideoRecordIds,
                                    StoryboardVideoAdvancedOptions.read(an)));
                }
            }
        }
        if (origTakeByShot.isEmpty()) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.101",
                    taskId));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.21"));
        }
        int originalTotalShots = origTakeByShot.size();

        Map<Long, List<Long>> recordsByShot = new LinkedHashMap<>();
        Map<Long, java.util.TreeSet<Integer>> succeededSlotsByShot = new LinkedHashMap<>();
        List<RightHandGenRecord> doneRecords = loadSucceededRecordsByParentTask(taskId, origTakeByShot.keySet());
        for (RightHandGenRecord rec : doneRecords) {
            Long sid = rec.getStoryboardId();
            if (Objects.isNull(sid)) {
                continue;
            }
            int takeCount = origTakeByShot.getOrDefault(sid, 0);
            recordsByShot.computeIfAbsent(sid, k -> new ArrayList<>()).add(rec.getId());
            seedRecordIds.add(rec.getId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("storyboardId", sid);
            m.put("recordId", rec.getId());
            if (StrUtil.isNotBlank(rec.getFileUrl())) {
                m.put("videoUrl", rec.getFileUrl());
            }
            seedItems.add(m);
            java.util.TreeSet<Integer> slots =
                    succeededSlotsByShot.computeIfAbsent(sid, k -> new java.util.TreeSet<>());
            Integer slot = parseTakeIndexFromGenParams(rec.getGenParams());
            if (slot == null || slot < 0 || slot >= takeCount || slots.contains(slot)) {
                slot = null;
                for (int j = 0; j < takeCount; j++) {
                    if (!slots.contains(j)) {
                        slot = j;
                        break;
                    }
                }
            }
            if (slot != null && slot >= 0 && slot < takeCount) {
                slots.add(slot);
            }
        }

        Map<Long, Integer> shotOrdinalById = new LinkedHashMap<>();
        int ordSeq = 0;
        for (Long sid : origTakeByShot.keySet()) {
            shotOrdinalById.put(sid, ordSeq++);
        }
        Map<Long, List<Integer>> missingSlotsByShot = new LinkedHashMap<>();

        for (Map.Entry<Long, Integer> en : origTakeByShot.entrySet()) {
            Long sid = en.getKey();
            int takeCount = en.getValue();
            java.util.TreeSet<Integer> succeeded = succeededSlotsByShot.getOrDefault(sid, new java.util.TreeSet<>());
            List<Integer> missing = new ArrayList<>();
            for (int j = 0; j < takeCount; j++) {
                if (!succeeded.contains(j)) {
                    missing.add(j);
                }
            }
            int successCount = takeCount - missing.size();
            List<Long> records = recordsByShot.getOrDefault(sid, java.util.Collections.emptyList());
            if (missing.isEmpty()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("storyboardId", sid);
                m.put("takeCount", takeCount);
                m.put("successCount", successCount);
                m.put("recordIds", new ArrayList<>(records));
                seedShotResults.add(m);
                continue;
            }
            remainByShot.put(sid, missing.size());
            missingSlotsByShot.put(sid, missing);
            Map<String, Object> full = new LinkedHashMap<>();
            full.put("storyboardId", sid);
            full.put("takeCount", takeCount);
            full.put("successCount", successCount);
            full.put("recordIds", new ArrayList<>(records));
            priorShotFull.put(sid, full);
            if (successCount > 0) {
                Map<String, Object> prior = new LinkedHashMap<>();
                prior.put("takeCount", takeCount);
                prior.put("successCount", successCount);
                prior.put("recordIds", new ArrayList<>(records));
                seedShotPrior.put(sid, prior);
            }
        }
        int seedSuccessCount = seedRecordIds.size();

        if (remainByShot.isEmpty()) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.102",
                    taskId));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.51"));
        }
        if (StrUtil.isBlank(modelCode)) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.21"));
        }

        String funcCode = input.hasNonNull("funcCode") ? input.get("funcCode").asText() : null;
        if (StrUtil.isBlank(funcCode)) {
            funcCode = resolveFuncCodeByDirection(direction);
        }
        boolean imageLike = DIRECTION_IMAGE.equals(direction) || DIRECTION_GRID.equals(direction);
        boolean edge = DIRECTION_EDGE.equals(direction);
        String resolvedModelCode = resolveModelCode(modelCode, funcCode);
        AiModelConfigVo modelConfig = requireResumeVideoModel(
                resolvedModelCode,
                funcCode,
                direction,
                input.path("capabilityCode").asText(null));
        if (Objects.isNull(modelConfig)) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.model.canvas_model_library_service.2"));
        }
        if (imageLike && !Boolean.TRUE.equals(modelConfig.getSupportsImageInput())) {
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.1"));
        }
        if (edge && !Boolean.TRUE.equals(modelConfig.getSupportsLastFrame())) {
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.3"));
        }
        generateAudio = resolveGenerateAudioOrDefault(modelConfig, generateAudio);
        assertGenerateAudioAllowed(modelConfig, generateAudio);
        Long modelId = modelConfig.getId();

        final Boolean genAudioF = generateAudio;
        final String userInputF = userInputText;
        Map<Long, PreparedShot> plannedShots = preparedResume.shots().stream()
                .collect(Collectors.toMap(
                        shot -> shot.storyboard.getId(), shot -> shot, (left, right) -> left, LinkedHashMap::new));
        List<PreparedShot> prepared = new ArrayList<>();
        List<ShotLock> heldLocks = new ArrayList<>();
        boolean forcePartial = false;
        Long projectId = null;
        Long episodeId = null;
        try {
            Map<Long, RightHandStoryboard> resumeStoryboards = new LinkedHashMap<>();
            try {
                for (Long id : remainByShot.keySet()) {
                    RightHandStoryboard sb = loadAndCheckStoryboard(id, userId);
                    resumeStoryboards.put(id, sb);
                    String lockKey = FORM_LOCK_PREFIX + TASK_TYPE_STORYBOARD_VIDEO_GENERATE + ":" + id;
                    String token = acquireShotLock(lockKey, id);
                    if (token == null) {
                        throw new ServiceException(Messages.get(
                                "error.application_core.media.service.impl.media_generation_service_impl.8"));
                    }
                    heldLocks.add(new ShotLock(lockKey, token));
                    if (projectId == null) {
                        projectId = sb.getProjectId();
                        episodeId = sb.getEpisodeId();
                    }
                }
                for (Map.Entry<Long, Integer> entry : remainByShot.entrySet()) {
                    Long id = entry.getKey();
                    int remain = entry.getValue();
                    RightHandStoryboard sb = resumeStoryboards.get(id);
                    PreparedShot ps;
                    if (edge) {
                        StoryboardVideoEdgeGenerateRequest r = new StoryboardVideoEdgeGenerateRequest();
                        r.setGenerateAudio(genAudioF);
                        r.setUserInputText(userInputF);
                        ps = prepareEdgeShot(sb, false, r, edgeResolvedByShot, modelConfig, userId, remain, true, true);
                    } else if (imageLike) {
                        StoryboardVideoFromImageGenerateRequest r = new StoryboardVideoFromImageGenerateRequest();
                        r.setGenerateAudio(genAudioF);
                        r.setUserInputText(userInputF);
                        EdgeResolved snapshot = edgeResolvedByShot.get(id);
                        StoryboardVideoAdvancedOptions.restore(
                                r, Objects.isNull(snapshot) ? null : snapshot.videoOptions);
                        ps = prepareImageShot(
                                sb,
                                false,
                                r,
                                modelConfig,
                                userId,
                                remain,
                                Objects.isNull(snapshot) ? null : snapshot.audioSelection,
                                true,
                                true);
                    } else {
                        StoryboardVideoGenerateRequest r = new StoryboardVideoGenerateRequest();
                        r.setGenerateAudio(genAudioF);
                        r.setUserInputText(userInputF);
                        EdgeResolved snapshot = edgeResolvedByShot.get(id);
                        StoryboardVideoAdvancedOptions.restore(
                                r, Objects.isNull(snapshot) ? null : snapshot.videoOptions);
                        ps = prepareMultiShot(
                                sb,
                                false,
                                r,
                                modelConfig,
                                userId,
                                remain,
                                Objects.isNull(snapshot) ? null : snapshot.audioSelection,
                                Objects.isNull(snapshot) ? null : snapshot.referenceVideoRecordIds,
                                true,
                                true);
                    }
                    ps = ps.withDuration(
                            recommendedDurationByShot.get(id), durationByShot.get(id), durationSourceByShot.get(id));
                    PreparedShot planned = plannedShots.get(id);
                    if (!samePreparedVideoBillingInputs(planned, ps) || planned.takeCount != remain) {
                        throw new ServiceException(
                                Messages.get(
                                        "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.8"));
                    }
                    prepared.add(ps);
                }
            } catch (RuntimeException e) {
                for (ShotLock held : heldLocks) {
                    releaseLockIfMine(held.key, held.token);
                }
                heldLocks.clear();
                throw e;
            }
            if (prepared.isEmpty()) {
                for (ShotLock l : heldLocks) {
                    releaseLockIfMine(l.key, l.token);
                }
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.51"));
            }
            int newSubtasks = prepared.stream().mapToInt(p -> p.takeCount).sum();
            Map<String, Object> newSnap = new LinkedHashMap<>();
            newSnap.put("direction", direction);
            newSnap.put("funcCode", funcCode);
            List<Long> resumeIds = new ArrayList<>();
            List<Map<String, Object>> resumeShots = new ArrayList<>();
            for (int i = 0; i < prepared.size(); i++) {
                PreparedShot ps = prepared.get(i);
                resumeIds.add(ps.storyboard.getId());
                Map<String, Object> s = new LinkedHashMap<>();
                s.put("storyboardId", ps.storyboard.getId());
                s.put("takeCount", ps.takeCount);
                s.put("lockToken", heldLocks.get(i).token);
                putEdgeSnapshot(s, ps);
                putDurationSnapshot(s, ps);
                resumeShots.add(s);
            }
            newSnap.put("storyboardIds", resumeIds);
            newSnap.put("modelCode", resolvedModelCode);
            newSnap.put("aspectRatio", aspectRatio);
            newSnap.put("resolution", resolution);
            newSnap.put("durationSeconds", durationSeconds);
            newSnap.put("countPerShot", perShotCount);
            newSnap.put("generateAudio", generateAudio);
            newSnap.put("userInputText", userInputText);
            newSnap.put("overwriteExistingFinal", overwriteExistingFinal);
            newSnap.put("shots", resumeShots);
            List<Map<String, Object>> allShotsOut = new ArrayList<>();
            for (Map.Entry<Long, Integer> e : origTakeByShot.entrySet()) {
                Map<String, Object> a = new LinkedHashMap<>();
                a.put("storyboardId", e.getKey());
                a.put("takeCount", e.getValue());
                a.put("recommendedDurationSeconds", recommendedDurationByShot.get(e.getKey()));
                a.put("durationSeconds", durationByShot.get(e.getKey()));
                a.put("durationSource", durationSourceByShot.get(e.getKey()));
                EdgeResolved er = edgeResolvedByShot.get(e.getKey());
                if (er != null) {
                    if (StrUtil.isNotBlank(er.firstImageUrl)) {
                        a.put("firstImageUrl", er.firstImageUrl);
                    }
                    if (Objects.nonNull(er.firstImageRecordId)) {
                        a.put("firstImageRecordId", er.firstImageRecordId);
                    }
                    if (StrUtil.isNotBlank(er.lastImageUrl)) {
                        a.put("lastImageUrl", er.lastImageUrl);
                    }
                    if (Objects.nonNull(er.lastImageRecordId)) {
                        a.put("lastImageRecordId", er.lastImageRecordId);
                    }
                    if (CollectionUtil.isNotEmpty(er.audioSelection.audioRecordIds)) {
                        a.put(SNAPSHOT_KEY_AUDIO_RECORD_IDS, er.audioSelection.audioRecordIds);
                    }
                    if (CollectionUtil.isNotEmpty(er.audioSelection.referenceAudioIds)) {
                        a.put(SNAPSHOT_KEY_REFERENCE_AUDIO_IDS, er.audioSelection.referenceAudioIds);
                    }
                    if (CollectionUtil.isNotEmpty(er.referenceVideoRecordIds)) {
                        a.put(SNAPSHOT_KEY_VIDEO_RECORD_IDS, er.referenceVideoRecordIds);
                    }
                    if (!er.videoOptions.isEmpty()) a.put("videoOptions", er.videoOptions);
                }
                allShotsOut.add(a);
            }
            newSnap.put("allShots", allShotsOut);
            newSnap.put("runNo", newRunNo);
            newSnap.put("priorTotalCount", originalTotalCount);
            batchTaskSlotService.attachSnapshotMetadata(newSnap, batchTaskSlotService.reservationFromTask(task));
            String newSnapJson;
            try {
                newSnapJson = OBJECT_MAPPER.writeValueAsString(newSnap);
            } catch (Exception e) {
                for (ShotLock l : heldLocks) {
                    releaseLockIfMine(l.key, l.token);
                }
                log.error(
                        Messages.get(
                                "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.103",
                                taskId),
                        e);
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
            }

            LambdaUpdateWrapper<RightHandExtractTask> toPending = Wrappers.lambdaUpdate();
            toPending.eq(RightHandExtractTask::getId, taskId);
            toPending.in(
                    RightHandExtractTask::getStatus,
                    TASK_STATUS_PARTIAL_FAILED,
                    TASK_STATUS_FAILED,
                    TASK_STATUS_CANCELLED);
            toPending.set(RightHandExtractTask::getStatus, TASK_STATUS_PENDING);
            toPending.set(RightHandExtractTask::getTotalCount, seedSuccessCount + newSubtasks);
            toPending.set(RightHandExtractTask::getInputSnapshot, newSnapJson);
            toPending
                    .set(RightHandExtractTask::getErrorMessage, null)
                    .set(RightHandExtractTask::getErrorDetailJson, null);
            toPending.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            int casRows;
            try {
                casRows = extractTaskService.getBaseMapper().update(null, toPending);
            } catch (RuntimeException ex) {
                for (ShotLock l : heldLocks) {
                    releaseLockIfMine(l.key, l.token);
                }
                log.error(
                        Messages.get(
                                "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.104",
                                taskId),
                        ex);
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
            }
            if (casRows == 0) {
                for (ShotLock l : heldLocks) {
                    releaseLockIfMine(l.key, l.token);
                }
                log.warn(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.105",
                        taskId));
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.50"));
            }

            boolean enqueued;
            try {
                try {
                    assetExtractService.clearCancelFlag(taskId, task.getBillingTraceId());
                } catch (Exception ignore) {
                }
                enqueued = buildJobsAndEnqueue(
                        taskId,
                        projectId,
                        episodeId,
                        userId,
                        resolvedModelCode,
                        modelId,
                        modelConfig,
                        aspectRatio,
                        resolution,
                        genAudioF,
                        userInputF,
                        perShotCount,
                        direction,
                        prepared,
                        heldLocks,
                        newSubtasks,
                        originalTotalShots,
                        seedSuccessCount,
                        seedRecordIds,
                        seedItems,
                        seedShotResults,
                        seedShotPrior,
                        newRunNo,
                        forcePartial,
                        overwriteExistingFinal,
                        shotOrdinalById,
                        missingSlotsByShot);
            } catch (RuntimeException ex) {
                log.error(
                        Messages.get(
                                "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.106",
                                taskId),
                        ex);
                releaseLocksAndRollbackResume(
                        taskId, heldLocks, originalTotalCount, originalStatus, originalInputSnapshot);
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
            }
            if (!enqueued) {
                releaseLocksAndRollbackResume(
                        taskId, heldLocks, originalTotalCount, originalStatus, originalInputSnapshot);
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
            }

            StoryboardVideoGenerateVO vo = new StoryboardVideoGenerateVO();
            vo.setTaskId(taskId);
            vo.setStatus(TASK_STATUS_PENDING);
            vo.setModelName(resolvedModelCode);
            vo.setTotalShots(prepared.size());
            vo.setCountPerShot(perShotCount);
            vo.setTotalSubtasks(newSubtasks);
            List<StoryboardVideoGenerateVO.ShotResult> voItems = new ArrayList<>();
            for (PreparedShot ps : prepared) {
                voItems.add(new StoryboardVideoGenerateVO.ShotResult(ps.storyboard.getId(), true, null));
            }
            vo.setItems(voItems);
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.107",
                    taskId,
                    prepared.size(),
                    newSubtasks,
                    seedSuccessCount));
            return vo;
        } catch (RuntimeException e) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.108",
                            taskId),
                    e);
            throw e;
        }
    }

    private String reconcileExistingMediaUrl(long bizTaskId) {
        List<RightHandMediaTask> tasks;
        try {
            tasks = rightHandMediaTaskMapper.selectList(Wrappers.<RightHandMediaTask>lambdaQuery()
                    .select(RightHandMediaTask::getId, RightHandMediaTask::getStatus, RightHandMediaTask::getOssUrl)
                    .eq(RightHandMediaTask::getBizTaskType, BIZ_TASK_TYPE)
                    .eq(RightHandMediaTask::getBizTaskId, bizTaskId));
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.109",
                            bizTaskId),
                    e);
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.9"));
        }
        if (CollectionUtil.isEmpty(tasks)) {
            return null;
        }
        boolean blockRegenerate = false;
        for (RightHandMediaTask t : tasks) {
            String st = t.getStatus();
            if (TASK_STATUS_SUCCEEDED.equals(st)) {
                if (StrUtil.isNotBlank(t.getOssUrl())) {
                    return t.getOssUrl();
                }
                blockRegenerate = true;
            } else if (!TASK_STATUS_FAILED.equals(st)) {
                blockRegenerate = true;
            }
        }
        if (blockRegenerate) {
            log.info("storyboard video batch slot has inflight media task, block regenerate: bizTaskId={}", bizTaskId);
            throw new ShotInFlightException();
        }
        return null;
    }

    private static final class ShotInFlightException extends RuntimeException {
        ShotInFlightException() {
            super("media task inflight");
        }
    }

    private MediaTaskResponse submitSingleVideoMedia(
            VideoGenJob job, long bizSeq, String genParamsJson, String dispatchToken) {
        RightHandStoryboard storyboard = job.storyboard;
        Map<String, Object> ctx = new LinkedHashMap<>();
        ctx.put("storyboardId", storyboard.getId());
        ctx.put("modelId", job.modelId);
        ctx.put("genType", job.genType);
        ctx.put("finalPrompt", job.finalPrompt);
        ctx.put("userInputText", StrUtil.blankToDefault(job.userVideoPromptInput, job.rawVideoPrompt));
        ctx.put("durationSeconds", job.durationSeconds);
        ctx.put("firstImageRecordId", job.firstImageRecordId);
        ctx.put("lastImageRecordId", job.lastImageRecordId);
        ctx.put("genParams", genParamsJson);
        ctx.put("bizSeq", bizSeq);
        ctx.put("overwriteExistingFinal", job.overwriteExistingFinal);
        ctx.put("executionTraceId", dispatchToken);
        MediaVideoGenerateRequest videoRequest = buildVideoMediaRequest(
                storyboard,
                job.finalPrompt,
                job.referenceImages,
                job.baseImageUrl,
                job.lastFrameImageUrl,
                job.referenceAudios,
                job.referenceVideos,
                job.providerExtraOptions,
                job.modelConfig,
                job.userId,
                job.aspectRatio,
                job.resolution,
                job.durationSeconds,
                job.generateAudio,
                Map.of(OPT_KEY_CTX, ctx));
        videoRequest.setBizTaskType(BIZ_TASK_TYPE);
        videoRequest.setBizTaskId(bizSeq);
        videoRequest.setParentTaskId(job.taskId);

        return batchParentSubmissionGuard.executeManagedTask(
                job.taskId, dispatchToken, () -> mediaGenerationService.generateVideo(videoRequest));
    }

    private MediaVideoGenerateRequest buildVideoMediaRequest(
            RightHandStoryboard storyboard,
            PreparedShot shot,
            AiModelConfigVo modelConfig,
            Long userId,
            String aspectRatio,
            String resolution,
            Integer durationSeconds,
            Boolean generateAudio,
            Map<String, Object> extraOptions) {
        return buildVideoMediaRequest(
                storyboard,
                shot.finalPrompt,
                shot.referenceImages,
                shot.baseImageUrl,
                shot.lastFrameImageUrl,
                shot.referenceAudios,
                shot.referenceVideos,
                shot.providerExtraOptions,
                modelConfig,
                userId,
                aspectRatio,
                resolution,
                durationSeconds,
                generateAudio,
                extraOptions);
    }

    private boolean samePreparedVideoBillingInputs(PreparedShot planned, PreparedShot actual) {
        return planned != null
                && actual != null
                && Objects.equals(planned.finalPrompt, actual.finalPrompt)
                && Objects.equals(planned.referenceImages, actual.referenceImages)
                && Objects.equals(planned.baseImageUrl, actual.baseImageUrl)
                && Objects.equals(planned.lastFrameImageUrl, actual.lastFrameImageUrl)
                && Objects.equals(planned.referenceAudios, actual.referenceAudios)
                && sameReferenceVideoSelection(planned.referenceVideos, actual.referenceVideos)
                && Objects.equals(planned.providerExtraOptions, actual.providerExtraOptions)
                && Objects.equals(planned.durationSeconds, actual.durationSeconds);
    }

    private boolean sameReferenceVideoSelection(List<ReferenceVideoInput> planned, List<ReferenceVideoInput> actual) {
        List<ReferenceVideoInput> quoted = planned == null ? Collections.emptyList() : planned;
        List<ReferenceVideoInput> verified = actual == null ? Collections.emptyList() : actual;
        if (quoted.size() != verified.size()) {
            return false;
        }
        for (int index = 0; index < quoted.size(); index++) {
            ReferenceVideoInput left = quoted.get(index);
            ReferenceVideoInput right = verified.get(index);
            if (left == null
                    || right == null
                    || !Objects.equals(left.getRecordId(), right.getRecordId())
                    || !Objects.equals(left.getVideoUrl(), right.getVideoUrl())
                    || !sameKnownValue(left.getDurationMs(), right.getDurationMs())
                    || !sameKnownValue(left.getFileSizeBytes(), right.getFileSizeBytes())
                    || !sameKnownValue(left.getWidth(), right.getWidth())
                    || !sameKnownValue(left.getHeight(), right.getHeight())
                    || !sameKnownValue(left.getFormat(), right.getFormat())
                    || !sameKnownDecimal(left.getFps(), right.getFps())) {
                return false;
            }
        }
        return true;
    }

    private boolean sameKnownValue(Object planned, Object actual) {
        return planned == null || Objects.equals(planned, actual);
    }

    private boolean sameKnownDecimal(BigDecimal planned, BigDecimal actual) {
        return planned == null || actual != null && planned.compareTo(actual) == 0;
    }

    private MediaVideoGenerateRequest buildVideoMediaRequest(
            RightHandStoryboard storyboard,
            String prompt,
            List<String> referenceImages,
            String baseImageUrl,
            String lastFrameImageUrl,
            List<ReferenceAudioInput> referenceAudios,
            List<ReferenceVideoInput> referenceVideos,
            Map<String, Object> providerExtraOptions,
            AiModelConfigVo modelConfig,
            Long userId,
            String aspectRatio,
            String resolution,
            Integer durationSeconds,
            Boolean generateAudio,
            Map<String, Object> extraOptions) {
        MediaVideoGenerateRequest request = new MediaVideoGenerateRequest();
        request.setPrompt(prompt);
        request.setModelName(modelConfig.getModelCode());
        request.setCapabilityCode(modelConfig.getCapabilityCode());
        request.setBusinessFuncCode(modelConfig.getBusinessFuncCode());
        request.setUserId(userId);
        request.setProjectId(storyboard.getProjectId());
        request.setEpisodeId(storyboard.getEpisodeId());
        request.setImageUrl(baseImageUrl);
        request.setAspectRatio(aspectRatio);
        request.setDurationSeconds(durationSeconds);
        Map<String, Object> options = new LinkedHashMap<>();
        if (CollectionUtil.isNotEmpty(referenceImages)) {
            options.put("referenceImages", new ArrayList<>(referenceImages));
        }
        if (CollectionUtil.isNotEmpty(providerExtraOptions)) {
            options.putAll(providerExtraOptions);
        }
        if (StrUtil.isNotBlank(resolution)) {
            options.put("resolution", resolution);
        }
        if (Objects.nonNull(generateAudio)) {
            request.setAudio(generateAudio);
            options.put("generate_audio", generateAudio);
        }
        if (StrUtil.isNotBlank(lastFrameImageUrl)) {
            options.put("lastFrameImageUrl", lastFrameImageUrl);
            options.put("endImageUrl", lastFrameImageUrl);
            options.put("end_image_url", lastFrameImageUrl);
            options.put("start_end", Boolean.TRUE);
        }
        if (CollectionUtil.isNotEmpty(referenceAudios)) {
            request.setReferenceAudios(new ArrayList<>(referenceAudios));
        }
        if (CollectionUtil.isNotEmpty(referenceVideos)) {
            request.setReferenceVideoRecordIds(referenceVideos.stream()
                    .map(ReferenceVideoInput::getRecordId)
                    .toList());
            request.setResolvedReferenceVideos(new ArrayList<>(referenceVideos));
            options.put(
                    "referenceVideos",
                    referenceVideos.stream()
                            .map(ReferenceVideoInput::getVideoUrl)
                            .toList());
        }
        if (extraOptions != null) {
            options.putAll(extraOptions);
        }
        if (CollectionUtil.isNotEmpty(referenceVideos)) {
            ReferenceVideoTiming.applyToOptions(options, referenceVideos);
        }
        request.setOptions(options);
        return request;
    }

    private static final class VideoGenJob {
        final Long taskId;
        final Long userId;
        final RightHandStoryboard storyboard;
        final String modelCode;
        final Long modelId;
        final AiModelConfigVo modelConfig;
        final String finalPrompt;
        final String rawVideoPrompt;
        final List<String> referenceImages;
        final String baseImageUrl;
        final int videoCount;
        final String aspectRatio;
        final String resolution;
        final Integer durationSeconds;
        final Boolean generateAudio;
        final String userInputText;
        final String userVideoPromptInput;
        final long bizSeqBase;
        final List<Integer> takeSlots;
        final String lockKey;
        final String lockToken;
        final String genType;
        final String lastFrameImageUrl;
        final Long firstImageRecordId;
        final Long lastImageRecordId;
        final List<ReferenceAudioInput> referenceAudios;
        final List<ReferenceVideoInput> referenceVideos;
        final Map<String, Object> providerExtraOptions;
        final boolean overwriteExistingFinal;

        VideoGenJob(
                Long taskId,
                Long userId,
                RightHandStoryboard storyboard,
                String modelCode,
                Long modelId,
                AiModelConfigVo modelConfig,
                String finalPrompt,
                String rawVideoPrompt,
                List<String> referenceImages,
                String baseImageUrl,
                int videoCount,
                String aspectRatio,
                String resolution,
                Integer durationSeconds,
                Boolean generateAudio,
                String userInputText,
                String userVideoPromptInput,
                long bizSeqBase,
                List<Integer> takeSlots,
                String lockKey,
                String lockToken,
                String genType,
                String lastFrameImageUrl,
                Long firstImageRecordId,
                Long lastImageRecordId,
                List<ReferenceAudioInput> referenceAudios,
                List<ReferenceVideoInput> referenceVideos,
                Map<String, Object> providerExtraOptions,
                boolean overwriteExistingFinal) {
            this.taskId = taskId;
            this.userId = userId;
            this.storyboard = storyboard;
            this.modelCode = modelCode;
            this.modelId = modelId;
            this.modelConfig = modelConfig;
            this.finalPrompt = finalPrompt;
            this.rawVideoPrompt = rawVideoPrompt;
            this.referenceImages = (referenceImages == null)
                    ? java.util.Collections.emptyList()
                    : java.util.Collections.unmodifiableList(new ArrayList<>(referenceImages));
            this.baseImageUrl = baseImageUrl;
            this.videoCount = videoCount;
            this.aspectRatio = aspectRatio;
            this.resolution = resolution;
            this.durationSeconds = durationSeconds;
            this.generateAudio = generateAudio;
            this.userInputText = userInputText;
            this.userVideoPromptInput = userVideoPromptInput;
            this.bizSeqBase = bizSeqBase;
            this.takeSlots = (takeSlots == null)
                    ? java.util.Collections.emptyList()
                    : java.util.Collections.unmodifiableList(new ArrayList<>(takeSlots));
            this.lockKey = lockKey;
            this.lockToken = lockToken;
            this.genType = StrUtil.blankToDefault(genType, GEN_TYPE_I2V);
            this.lastFrameImageUrl = lastFrameImageUrl;
            this.firstImageRecordId = firstImageRecordId;
            this.lastImageRecordId = lastImageRecordId;
            this.referenceAudios = (referenceAudios == null)
                    ? java.util.Collections.emptyList()
                    : java.util.Collections.unmodifiableList(new ArrayList<>(referenceAudios));
            this.referenceVideos = (referenceVideos == null)
                    ? java.util.Collections.emptyList()
                    : java.util.Collections.unmodifiableList(new ArrayList<>(referenceVideos));
            this.providerExtraOptions = (providerExtraOptions == null)
                    ? java.util.Collections.emptyMap()
                    : java.util.Collections.unmodifiableMap(new LinkedHashMap<>(providerExtraOptions));
            this.overwriteExistingFinal = overwriteExistingFinal;
        }
    }

    private static final class VideoBatchJob {
        final Long taskId;
        final Long userId;
        final String modelCode;
        final int countPerShot;
        final int totalShots;
        final int totalSubtasks;
        final int seedSuccessCount;
        final int runNo;
        final List<VideoGenJob> shots;
        final List<ShotLock> shotLocks;
        final List<Long> seedRecordIds;
        final List<Map<String, Object>> seedItems;
        final List<Map<String, Object>> seedShotResults;
        final Map<Long, Map<String, Object>> seedShotPrior;
        final boolean forcePartial;

        VideoBatchJob(
                Long taskId,
                Long userId,
                String modelCode,
                int countPerShot,
                int totalShots,
                int totalSubtasks,
                int seedSuccessCount,
                int runNo,
                List<VideoGenJob> shots,
                List<ShotLock> shotLocks,
                List<Long> seedRecordIds,
                List<Map<String, Object>> seedItems,
                List<Map<String, Object>> seedShotResults,
                Map<Long, Map<String, Object>> seedShotPrior,
                boolean forcePartial) {
            this.taskId = taskId;
            this.userId = userId;
            this.modelCode = modelCode;
            this.countPerShot = countPerShot;
            this.totalShots = totalShots;
            this.totalSubtasks = totalSubtasks;
            this.seedSuccessCount = seedSuccessCount;
            this.runNo = runNo;
            this.shots = (shots == null) ? java.util.Collections.emptyList() : shots;
            this.shotLocks = (shotLocks == null) ? new ArrayList<>() : shotLocks;
            this.seedRecordIds = (seedRecordIds == null) ? new ArrayList<>() : seedRecordIds;
            this.seedItems = (seedItems == null) ? new ArrayList<>() : seedItems;
            this.seedShotResults = (seedShotResults == null) ? new ArrayList<>() : seedShotResults;
            this.seedShotPrior = (seedShotPrior == null) ? java.util.Collections.emptyMap() : seedShotPrior;
            this.forcePartial = forcePartial;
        }
    }

    private Long persistGenRecord(VideoGenJob job, long bizSeq, String videoUrl, String genParamsJson) {
        RightHandStoryboard storyboard = job.storyboard;
        RightHandGenRecord record = new RightHandGenRecord();
        record.setUserId(job.userId);
        record.setProjectId(storyboard.getProjectId());
        record.setEpisodeId(storyboard.getEpisodeId());
        record.setStoryboardId(storyboard.getId());
        record.setGenType(job.genType);
        record.setModelId(job.modelId);
        if (Objects.nonNull(job.firstImageRecordId)) {
            record.setFirstImageId(job.firstImageRecordId);
        }
        if (Objects.nonNull(job.lastImageRecordId)) {
            record.setLastImageId(job.lastImageRecordId);
        }
        record.setPromptText(job.finalPrompt);
        record.setUserInputText(StrUtil.blankToDefault(job.userVideoPromptInput, job.rawVideoPrompt));
        record.setFileUrl(videoUrl);
        if (Objects.nonNull(job.durationSeconds)) {
            record.setVideoDuration(Long.valueOf(job.durationSeconds));
        }
        record.setGenParams(genParamsJson);
        record.setBizSeq(bizSeq);
        record.setStatus(1);
        record.setIsSelected(job.overwriteExistingFinal ? SELECTED_YES : SELECTED_NO);
        record.setDelFlag(DEL_FLAG_NORMAL);
        record.setCreateTime(DateUtils.getNowDate());
        record.setCreateBy(String.valueOf(job.userId));
        record.setCostCredits(resolveSettledVideoCost(bizSeq, job.userId, videoUrl));
        try {
            rightHandGenRecordService.save(record);
        } catch (DuplicateKeyException dup) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.110",
                    bizSeq,
                    storyboard.getId()));
            markExistingVideoRecordAsFinal(bizSeq, job.userId, job.overwriteExistingFinal);
            return null;
        }
        markStoryboardFinalVideo(storyboard.getId(), record.getId(), job.userId, job.overwriteExistingFinal);
        return record.getId();
    }

    private static final String OPT_KEY_CTX = "sbzVideoGenCtx";

    @Autowired
    private MediaGenFanInSupport fanInSupport;

    private void persistGenRecordIdempotent(VideoGenJob shot, long bizSeq, String videoUrl, String genParamsJson) {
        RightHandGenRecord existing = loadGenRecordByBizSeq(bizSeq);
        if (Objects.nonNull(existing)) {
            syncSettledVideoCost(existing.getId(), bizSeq, shot.userId, videoUrl);
            Long recordUserId = Objects.nonNull(existing.getUserId()) ? existing.getUserId() : shot.userId;
            markStoryboardFinalVideo(
                    existing.getStoryboardId(), existing.getId(), recordUserId, shot.overwriteExistingFinal);
            return;
        }
        persistGenRecord(shot, bizSeq, videoUrl, genParamsJson);
    }

    private RightHandGenRecord loadGenRecordByBizSeq(long bizSeq) {
        try {
            return rightHandGenRecordService
                    .list(Wrappers.<RightHandGenRecord>lambdaQuery()
                            .select(
                                    RightHandGenRecord::getId,
                                    RightHandGenRecord::getStoryboardId,
                                    RightHandGenRecord::getUserId)
                            .eq(RightHandGenRecord::getBizSeq, bizSeq)
                            .eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL)
                            .last("limit 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
        } catch (Exception e) {
            log.warn(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.111",
                            bizSeq),
                    e);
            return null;
        }
    }

    private void markExistingVideoRecordAsFinal(long bizSeq, Long fallbackUserId, boolean overwriteExistingFinal) {
        RightHandGenRecord existing = loadGenRecordByBizSeq(bizSeq);
        if (Objects.isNull(existing)) {
            return;
        }
        Long userId = Objects.nonNull(existing.getUserId()) ? existing.getUserId() : fallbackUserId;
        markStoryboardFinalVideo(existing.getStoryboardId(), existing.getId(), userId, overwriteExistingFinal);
    }

    private BigDecimal resolveSettledVideoCost(long bizSeq, Long userId, String videoUrl) {
        RightHandMediaTask settled = rightHandMediaTaskMapper
                .selectList(Wrappers.<RightHandMediaTask>lambdaQuery()
                        .select(RightHandMediaTask::getActualCost)
                        .eq(RightHandMediaTask::getBizTaskType, BIZ_TASK_TYPE)
                        .eq(RightHandMediaTask::getBizTaskId, bizSeq)
                        .eq(RightHandMediaTask::getUserId, userId)
                        .eq(RightHandMediaTask::getStatus, TASK_STATUS_SUCCEEDED)
                        .eq(RightHandMediaTask::getOssUrl, videoUrl)
                        .isNotNull(RightHandMediaTask::getActualCost)
                        .orderByDesc(RightHandMediaTask::getId)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        return settled == null ? null : settled.getActualCost();
    }

    private void syncSettledVideoCost(Long recordId, long bizSeq, Long userId, String videoUrl) {
        BigDecimal cost = resolveSettledVideoCost(bizSeq, userId, videoUrl);
        if (cost == null || recordId == null) return;
        rightHandGenRecordService.update(Wrappers.<RightHandGenRecord>lambdaUpdate()
                .eq(RightHandGenRecord::getId, recordId)
                .eq(RightHandGenRecord::getUserId, userId)
                .eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL)
                .and(query -> query.isNull(RightHandGenRecord::getCostCredits)
                        .or()
                        .ne(RightHandGenRecord::getCostCredits, cost))
                .set(RightHandGenRecord::getCostCredits, cost)
                .set(RightHandGenRecord::getUpdateTime, DateUtils.getNowDate())
                .set(RightHandGenRecord::getUpdateBy, String.valueOf(userId)));
    }

    @Override
    public void onMediaVideoTaskTerminal(Long mediaTaskId, boolean success, String ossUrl) {
        RightHandMediaTask mt = rightHandMediaTaskMapper.selectById(mediaTaskId);
        if (Objects.isNull(mt) || Objects.isNull(mt.getBizTaskId())) {
            return;
        }
        long bizSeq = mt.getBizTaskId();
        Long parentTaskId = fanInSupport.decodeParentTaskId(bizSeq);
        Map<String, Object> ctx = extractCtxFromMediaTask(mt);
        String executionTraceId = ctx.get("executionTraceId") instanceof String trace ? trace : null;
        try {
            batchParentSubmissionGuard.executeManagedBusinessCommit(parentTaskId, executionTraceId, () -> {
                boolean contextConsumed = false;
                try {
                    if (success && StrUtil.isNotBlank(ossUrl)) {
                        contextConsumed = persistGenRecordFromCtx(mt, bizSeq, ossUrl);
                    } else if (!success) {
                        fanInSupport.incrFail(parentTaskId);
                        contextConsumed = true;
                    }
                } catch (Exception e) {
                    log.error(
                            Messages.get(
                                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.112",
                                    mediaTaskId,
                                    bizSeq),
                            e);
                    fanInSupport.incrFail(parentTaskId, "任务数据处理异常: " + e.getMessage());
                }
                finalizeVideoBatchIfDone(parentTaskId);
                if (contextConsumed) {
                    mediaTaskArchiveService.removeConsumedFanInContext(mediaTaskId, OPT_KEY_CTX);
                }
                return null;
            });
        } catch (BatchTaskExecutionRejectedException rejected) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.113",
                    mediaTaskId,
                    parentTaskId));
        }
    }

    private boolean persistGenRecordFromCtx(RightHandMediaTask mt, long bizSeq, String ossUrl) {
        RightHandGenRecord existing = loadGenRecordByBizSeq(bizSeq);
        Map<String, Object> ctx = extractCtxFromMediaTask(mt);
        if (Objects.nonNull(existing)) {
            syncSettledVideoCost(existing.getId(), bizSeq, mt.getUserId(), ossUrl);
            if (CollectionUtil.isNotEmpty(ctx)) {
                Long recordUserId = Objects.nonNull(existing.getUserId()) ? existing.getUserId() : mt.getUserId();
                markStoryboardFinalVideo(
                        existing.getStoryboardId(), existing.getId(), recordUserId, resolveOverwriteExistingFinal(ctx));
            }
            return true;
        }
        if (CollectionUtil.isEmpty(ctx)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.114",
                    mt.getId(),
                    bizSeq));
            fanInSupport.incrFail(fanInSupport.decodeParentTaskId(bizSeq), "任务数据处理异常: 媒体上下文缺失");
            return false;
        }
        Long storyboardId = ctx.get("storyboardId") instanceof Number n ? n.longValue() : null;
        if (Objects.isNull(storyboardId)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.115",
                    mt.getId(),
                    bizSeq));
            fanInSupport.incrFail(fanInSupport.decodeParentTaskId(bizSeq), "任务数据处理异常: 分镜标识缺失");
            return false;
        }
        RightHandGenRecord record = new RightHandGenRecord();
        record.setUserId(mt.getUserId());
        record.setProjectId(mt.getProjectId());
        record.setEpisodeId(mt.getEpisodeId());
        record.setStoryboardId(storyboardId);
        record.setGenType((String) ctx.get("genType"));
        record.setModelId(ctx.get("modelId") instanceof Number n ? n.longValue() : null);
        if (ctx.get("firstImageRecordId") instanceof Number n) {
            record.setFirstImageId(n.longValue());
        }
        if (ctx.get("lastImageRecordId") instanceof Number n) {
            record.setLastImageId(n.longValue());
        }
        record.setPromptText((String) ctx.get("finalPrompt"));
        record.setUserInputText((String) ctx.get("userInputText"));
        record.setFileUrl(ossUrl);
        if (ctx.get("durationSeconds") instanceof Number n) {
            record.setVideoDuration(n.longValue());
        }
        record.setGenParams((String) ctx.get("genParams"));
        record.setBizSeq(bizSeq);
        record.setStatus(1);
        boolean overwriteExistingFinal = resolveOverwriteExistingFinal(ctx);
        record.setIsSelected(overwriteExistingFinal ? SELECTED_YES : SELECTED_NO);
        record.setDelFlag(DEL_FLAG_NORMAL);
        record.setCreateTime(DateUtils.getNowDate());
        record.setCreateBy(String.valueOf(mt.getUserId()));
        record.setCostCredits(resolveSettledVideoCost(bizSeq, mt.getUserId(), ossUrl));
        try {
            rightHandGenRecordService.save(record);
        } catch (DuplicateKeyException dup) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.116",
                    bizSeq,
                    storyboardId));
            markExistingVideoRecordAsFinal(bizSeq, mt.getUserId(), overwriteExistingFinal);
            return true;
        }
        markStoryboardFinalVideo(storyboardId, record.getId(), mt.getUserId(), overwriteExistingFinal);
        return true;
    }

    private void markStoryboardFinalVideo(
            Long storyboardId, Long recordId, Long userId, boolean overwriteExistingFinal) {
        if (Objects.isNull(storyboardId) || Objects.isNull(recordId) || Objects.isNull(userId)) {
            return;
        }
        try {
            RightHandStoryboard currentStoryboard = rightHandStoryboardService
                    .list(Wrappers.<RightHandStoryboard>lambdaQuery()
                            .select(RightHandStoryboard::getId, RightHandStoryboard::getFinalVideoId)
                            .eq(RightHandStoryboard::getId, storyboardId)
                            .eq(RightHandStoryboard::getUserId, userId)
                            .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL)
                            .last("LIMIT 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (Objects.isNull(currentStoryboard)) {
                log.warn(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.117",
                        storyboardId,
                        recordId,
                        userId));
                return;
            }
            if (!overwriteExistingFinal
                    && Objects.nonNull(currentStoryboard.getFinalVideoId())
                    && !Objects.equals(currentStoryboard.getFinalVideoId(), recordId)) {
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.118",
                        storyboardId,
                        currentStoryboard.getFinalVideoId(),
                        recordId));
                return;
            }

            if (!overwriteExistingFinal && Objects.isNull(currentStoryboard.getFinalVideoId())) {
                LambdaUpdateWrapper<RightHandStoryboard> reserveFinal = Wrappers.lambdaUpdate();
                reserveFinal.eq(RightHandStoryboard::getId, storyboardId);
                reserveFinal.eq(RightHandStoryboard::getUserId, userId);
                reserveFinal.eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL);
                reserveFinal.isNull(RightHandStoryboard::getFinalVideoId);
                reserveFinal.set(RightHandStoryboard::getFinalVideoId, recordId);
                reserveFinal.set(RightHandStoryboard::getUpdateTime, DateUtils.getNowDate());
                reserveFinal.set(RightHandStoryboard::getUpdateBy, String.valueOf(userId));
                if (!rightHandStoryboardService.update(reserveFinal)) {
                    log.info(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.119",
                            storyboardId,
                            recordId,
                            userId));
                    return;
                }
            }
            boolean originalSourceChanged = !Objects.equals(currentStoryboard.getFinalVideoId(), recordId);
            LambdaUpdateWrapper<RightHandGenRecord> resetWrapper = Wrappers.lambdaUpdate();
            resetWrapper.eq(RightHandGenRecord::getStoryboardId, storyboardId);
            resetWrapper.eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL);
            resetWrapper.in(RightHandGenRecord::getGenType, VIDEO_MUTEX_GEN_TYPES);
            resetWrapper.ne(RightHandGenRecord::getId, recordId);
            resetWrapper.eq(RightHandGenRecord::getIsSelected, SELECTED_YES);
            resetWrapper.set(RightHandGenRecord::getIsSelected, SELECTED_NO);
            resetWrapper.set(RightHandGenRecord::getUpdateBy, String.valueOf(userId));
            resetWrapper.set(RightHandGenRecord::getUpdateTime, DateUtils.getNowDate());
            rightHandGenRecordService.update(resetWrapper);
            if (originalSourceChanged) {
                LambdaUpdateWrapper<RightHandGenRecord> invalidateComposeWrapper = Wrappers.lambdaUpdate();
                invalidateComposeWrapper.eq(RightHandGenRecord::getStoryboardId, storyboardId);
                invalidateComposeWrapper.eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL);
                invalidateComposeWrapper.eq(RightHandGenRecord::getGenType, GenTypeEnum.COMPOSE.getValue());
                invalidateComposeWrapper.eq(RightHandGenRecord::getIsSelected, SELECTED_YES);
                invalidateComposeWrapper.set(RightHandGenRecord::getIsSelected, SELECTED_NO);
                invalidateComposeWrapper.set(RightHandGenRecord::getUpdateBy, String.valueOf(userId));
                invalidateComposeWrapper.set(RightHandGenRecord::getUpdateTime, DateUtils.getNowDate());
                rightHandGenRecordService.update(invalidateComposeWrapper);
            }
            LambdaUpdateWrapper<RightHandGenRecord> selectWrapper = Wrappers.lambdaUpdate();
            selectWrapper.eq(RightHandGenRecord::getId, recordId);
            selectWrapper.set(RightHandGenRecord::getIsSelected, SELECTED_YES);
            selectWrapper.set(RightHandGenRecord::getUpdateBy, String.valueOf(userId));
            selectWrapper.set(RightHandGenRecord::getUpdateTime, DateUtils.getNowDate());
            rightHandGenRecordService.update(selectWrapper);

            if (overwriteExistingFinal) {
                LambdaUpdateWrapper<RightHandStoryboard> update = Wrappers.lambdaUpdate();
                update.eq(RightHandStoryboard::getId, storyboardId);
                update.eq(RightHandStoryboard::getUserId, userId);
                update.eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL);
                update.set(RightHandStoryboard::getFinalVideoId, recordId);
                update.set(RightHandStoryboard::getUpdateTime, DateUtils.getNowDate());
                update.set(RightHandStoryboard::getUpdateBy, String.valueOf(userId));
                boolean updated = rightHandStoryboardService.update(update);
                if (!updated) {
                    log.warn(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.117",
                            storyboardId,
                            recordId,
                            userId));
                }
            }
        } catch (Exception e) {
            log.warn(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.120",
                            storyboardId,
                            recordId),
                    e);
        }
    }

    private boolean resolveOverwriteExistingFinal(Map<String, Object> ctx) {
        Object value = ctx.get("overwriteExistingFinal");
        return !(value instanceof Boolean flag) || flag;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> extractCtxFromMediaTask(RightHandMediaTask mt) {
        if (Objects.isNull(mt) || StrUtil.isBlank(mt.getRequestJson())) {
            return java.util.Collections.emptyMap();
        }
        try {
            JsonNode opt =
                    OBJECT_MAPPER.readTree(mt.getRequestJson()).path("options").path(OPT_KEY_CTX);
            if (opt.isMissingNode() || opt.isNull()) {
                return java.util.Collections.emptyMap();
            }
            return OBJECT_MAPPER.convertValue(opt, Map.class);
        } catch (Exception e) {
            log.warn(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.121",
                            mt.getId()),
                    e);
            return java.util.Collections.emptyMap();
        }
    }

    @Override
    public void finalizeVideoBatchIfDone(Long taskId) {
        if (Objects.isNull(taskId)) {
            return;
        }
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (Objects.isNull(task) || !TASK_STATUS_PROCESSING.equals(task.getStatus())) {
            return;
        }
        int total = task.getTotalCount() == null ? 0 : task.getTotalCount();
        List<Long> storyboardIds = fanInSupport.parseBatchStoryboardIds(task.getInputSnapshot());
        List<RightHandGenRecord> succ = loadSucceededRecordsByParentTask(taskId, storyboardIds);
        int successCount = succ.size();
        int failCount = fanInSupport.getFailCount(taskId);
        int processed = successCount + failCount;
        if (processed < total) {
            pushBatchProgress(taskId, total, processed, successCount, failCount);
            return;
        }
        if (!fanInSupport.tryWinFinalize(taskId)) {
            return;
        }
        try {
            Map<String, Object> resultMap = buildFinalizeResultMap(task, succ, total, successCount, failCount);
            String resultJson;
            try {
                resultJson = OBJECT_MAPPER.writeValueAsString(resultMap);
            } catch (Exception e) {
                resultJson = null;
            }
            if (assetExtractService.isTaskCancelled(taskId)) {
                if (updateTaskCancelledWithResult(taskId, resultJson)) {
                    sseManager.sendCancelled(
                            taskId,
                            Messages.get(
                                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
                }
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.122",
                        taskId,
                        total,
                        successCount,
                        failCount));
                return;
            }

            if (successCount == 0) {
                TaskErrorResult errorResult =
                        fanInSupport.resolveRepresentativeFailure(taskId, BIZ_TASK_TYPE, task.getModelCode());
                if (updateTaskFailed(taskId, errorResult, resultJson)) {
                    sseManager.sendError(taskId, errorResult);
                }
            } else if (failCount > 0) {
                if (updateTaskPartialFailed(taskId, total, resultJson)) {
                    sseManager.sendPartialFailed(
                            taskId,
                            resultMap,
                            Messages.get("error.application_core.rps.sse.asset_extract_sse_manager.1"));
                }
            } else {
                if (updateTaskSuccess(taskId, total, resultJson)) {
                    sseManager.sendComplete(taskId, resultMap);
                }
            }
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.123",
                    taskId,
                    total,
                    successCount,
                    failCount));
        } finally {
            releaseShotLocksFromSnapshot(task);
            try {
                assetExtractService.clearCancelFlag(taskId, task.getBillingTraceId());
            } catch (Exception ignore) {
            }
            try {
                assetExtractService.releaseTaskSlots(taskId, task.getBillingTraceId());
            } catch (Exception ignore) {
            }
            fanInSupport.cleanup(taskId);
        }
    }

    private void releaseShotLocksFromSnapshot(RightHandExtractTask task) {
        if (Objects.isNull(task)) {
            return;
        }
        for (MediaGenFanInSupport.ShotLockRef ref : fanInSupport.parseShotLocks(task.getInputSnapshot())) {
            releaseLockIfMine(
                    FORM_LOCK_PREFIX + TASK_TYPE_STORYBOARD_VIDEO_GENERATE + ":" + ref.storyboardId, ref.lockToken);
        }
    }

    private Map<String, Object> buildFinalizeResultMap(
            RightHandExtractTask task, List<RightHandGenRecord> succ, int total, int successCount, int failCount) {
        List<Map<String, Object>> items = new ArrayList<>();
        List<Long> recordIds = new ArrayList<>();
        Map<Long, List<Long>> byShot = new LinkedHashMap<>();
        for (RightHandGenRecord r : succ) {
            recordIds.add(r.getId());
            Map<String, Object> it = new LinkedHashMap<>();
            it.put("storyboardId", r.getStoryboardId());
            it.put("recordId", r.getId());
            it.put("videoUrl", r.getFileUrl());
            items.add(it);
            byShot.computeIfAbsent(r.getStoryboardId(), k -> new ArrayList<>()).add(r.getId());
        }
        List<Map<String, Object>> shots = new ArrayList<>();
        for (Map.Entry<Long, List<Long>> e : byShot.entrySet()) {
            Map<String, Object> sr = new LinkedHashMap<>();
            sr.put("storyboardId", e.getKey());
            sr.put("successCount", e.getValue().size());
            sr.put("recordIds", e.getValue());
            shots.add(sr);
        }
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("modelCode", task.getModelCode());
        map.put("totalSubtasks", total);
        map.put("successCount", successCount);
        map.put("failCount", failCount);
        map.put("failedItems", fanInSupport.resolveFailureItems(task, BIZ_TASK_TYPE));
        map.put("recordIds", recordIds);
        map.put("items", items);
        map.put("shots", shots);
        return map;
    }

    private List<RightHandGenRecord> loadSucceededRecordsByParentTask(
            Long taskId, java.util.Collection<Long> storyboardIds) {
        if (Objects.isNull(taskId) || CollectionUtil.isEmpty(storyboardIds)) {
            return new ArrayList<>();
        }
        try {
            long lowerBizSeq = Math.multiplyExact(taskId, MediaGenFanInSupport.BIZ_SEQ_PARENT_FACTOR);
            long upperBizSeq = Math.addExact(lowerBizSeq, MediaGenFanInSupport.BIZ_SEQ_PARENT_FACTOR);
            return rightHandGenRecordService.list(Wrappers.<RightHandGenRecord>lambdaQuery()
                    .select(
                            RightHandGenRecord::getId,
                            RightHandGenRecord::getStoryboardId,
                            RightHandGenRecord::getFileUrl,
                            RightHandGenRecord::getGenParams,
                            RightHandGenRecord::getCreateTime)
                    .in(RightHandGenRecord::getStoryboardId, storyboardIds)
                    .eq(RightHandGenRecord::getStatus, 1)
                    .eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL)
                    .ge(RightHandGenRecord::getBizSeq, lowerBizSeq)
                    .lt(RightHandGenRecord::getBizSeq, upperBizSeq)
                    .orderByAsc(RightHandGenRecord::getBizSeq));
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.124",
                            taskId),
                    e);
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.21"));
        }
    }

    private Integer parseTakeIndexFromGenParams(String genParams) {
        if (StrUtil.isBlank(genParams)) {
            return null;
        }
        try {
            JsonNode node = OBJECT_MAPPER.readTree(genParams);
            JsonNode ti = node.get("takeIndex");
            if (ti != null && ti.isInt()) {
                return ti.asInt();
            }
            if (ti != null && ti.canConvertToInt()) {
                return ti.asInt();
            }
            return null;
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.125",
                    e.getMessage()));
            return null;
        }
    }

    private String resolveAspectRatioForBatch(
            String requestValue, List<Long> storyboardIds, Long userId, AiModelConfigVo modelConfig) {
        if (StrUtil.isNotBlank(requestValue)) {
            return resolveAspectRatio(requestValue, modelConfig);
        }
        String projectValue = resolveProjectAspectRatioForBatch(storyboardIds, userId);
        return ModelCapabilityResolver.resolveVideoAspectRatioForProjectDefault(modelConfig, projectValue);
    }

    private String resolveProjectAspectRatioForBatch(List<Long> storyboardIds, Long userId) {
        if (CollectionUtil.isEmpty(storyboardIds)) {
            return null;
        }
        for (Long storyboardId : storyboardIds) {
            RightHandStoryboard storyboard;
            try {
                storyboard = loadAndCheckStoryboard(storyboardId, userId);
            } catch (ServiceException ignore) {
                continue;
            }
            Long projectId = storyboard.getProjectId();
            if (Objects.isNull(projectId) || projectId <= 0) {
                return null;
            }
            RightHandComicProject project = rightHandComicProjectService
                    .list(Wrappers.<RightHandComicProject>lambdaQuery()
                            .select(RightHandComicProject::getId, RightHandComicProject::getAspectRatio)
                            .eq(RightHandComicProject::getId, projectId)
                            .eq(RightHandComicProject::getUserId, userId)
                            .eq(RightHandComicProject::getDelFlag, DEL_FLAG_NORMAL)
                            .last("limit 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            return Objects.isNull(project) ? null : StrUtil.trimToNull(project.getAspectRatio());
        }
        return null;
    }

    private String resolveAspectRatio(String userValue, AiModelConfigVo modelConfig) {
        return ModelCapabilityResolver.resolveVideoAspectRatio(modelConfig, userValue);
    }

    private String resolveResolution(String userValue, AiModelConfigVo modelConfig) {
        return ModelCapabilityResolver.resolveSize(modelConfig, userValue);
    }

    private Boolean resolveGenerateAudioOrDefault(AiModelConfigVo modelConfig, Boolean generateAudio) {
        if (Objects.nonNull(generateAudio)) {
            return generateAudio;
        }
        JsonNode flag = readField(modelConfig == null ? null : modelConfig.getCapabilityJson(), "supportsAudio");
        if (flag != null && flag.asBoolean(false)) {
            JsonNode configuredDefault =
                    readField(modelConfig == null ? null : modelConfig.getCapabilityJson(), "defaultAudio");
            return configuredDefault != null && configuredDefault.isBoolean()
                    ? configuredDefault.asBoolean()
                    : Boolean.TRUE;
        }
        return null;
    }

    private void assertGenerateAudioAllowed(AiModelConfigVo modelConfig, Boolean generateAudio) {
        if (!Boolean.TRUE.equals(generateAudio)) {
            return;
        }
        JsonNode flag = readField(modelConfig == null ? null : modelConfig.getCapabilityJson(), "supportsAudio");
        boolean supports = flag != null && flag.asBoolean(false);
        if (!supports) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.126",
                    modelConfig == null ? null : modelConfig.getModelCode(),
                    generateAudio));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.19"));
        }
    }

    private JsonNode readField(String capabilityJson, String key) {
        if (StrUtil.isBlank(capabilityJson)) {
            return null;
        }
        try {
            JsonNode root = OBJECT_MAPPER.readTree(capabilityJson);
            return root.get(key);
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.127",
                    key,
                    e.getMessage()));
            return null;
        }
    }

    private void pushBatchProgress(Long taskId, int total, int processed, int successCount, int failCount) {
        if (Objects.isNull(taskId) || total <= 0) {
            return;
        }
        int progress = PROGRESS_FANIN_BASE + (int) Math.floor(processed * (double) PROGRESS_FANIN_SPAN / total);
        if (progress > PROGRESS_CAP) {
            progress = PROGRESS_CAP;
        }
        String progressText = processed + "/" + total;
        String stepId = "video_gen_" + processed + "_of_" + total;
        String stepTitle = "已处理 " + progressText;

        Map<String, Object> extras = new LinkedHashMap<>();
        extras.put("taskType", TASK_TYPE_STORYBOARD_VIDEO_GENERATE);
        extras.put("status", TASK_STATUS_PROCESSING);
        extras.put("processedCount", processed);
        extras.put("successCount", successCount);
        extras.put("failCount", failCount);
        extras.put("totalCount", total);
        extras.put("progressText", progressText);
        extras.put("currentCount", processed);

        try {
            sseManager.sendStepProgressWithData(
                    taskId, "video_gen", progress, stepId, stepTitle, processed, total, extras);
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.128",
                    taskId,
                    processed,
                    total));
        }
    }

    private void pushSubmitProgress(Long taskId, int total, int submitted) {
        if (Objects.isNull(taskId) || total <= 0) {
            return;
        }
        int progress = PROGRESS_SUBMIT_BASE + (int) Math.floor(submitted * (double) PROGRESS_SUBMIT_SPAN / total);
        String progressText = submitted + "/" + total;
        String stepId = "video_submit_" + submitted + "_of_" + total;
        String stepTitle = "已提交 " + progressText;

        Map<String, Object> extras = new LinkedHashMap<>();
        extras.put("taskType", TASK_TYPE_STORYBOARD_VIDEO_GENERATE);
        extras.put("status", TASK_STATUS_PROCESSING);
        extras.put("submittedCount", submitted);
        extras.put("totalCount", total);
        extras.put("progressText", progressText);

        try {
            sseManager.sendStepProgressWithData(
                    taskId, "video_gen", progress, stepId, stepTitle, submitted, total, extras);
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.129",
                    taskId,
                    submitted,
                    total));
        }
    }

    private boolean hasActiveTaskInDb(Long storyboardId) {
        if (Objects.isNull(storyboardId)) {
            return false;
        }
        LambdaQueryWrapper<RightHandExtractTask> w = Wrappers.lambdaQuery();
        w.eq(RightHandExtractTask::getTaskType, TASK_TYPE_STORYBOARD_VIDEO_GENERATE)
                .in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_QUEUED, TASK_STATUS_PROCESSING)
                .eq(RightHandExtractTask::getDelFlag, DEL_FLAG_NORMAL)
                .apply(
                        "EXISTS (SELECT 1 FROM jsonb_array_elements_text("
                                + "(CASE WHEN pg_input_is_valid(input_snapshot,'jsonb') THEN input_snapshot::jsonb ELSE '{}'::jsonb END) -> 'storyboardIds') AS _sb(v) WHERE _sb.v = CAST({0} AS TEXT))",
                        storyboardId);
        Long cnt = extractTaskService.getBaseMapper().selectCount(w);
        return Objects.nonNull(cnt) && cnt > 0;
    }

    private boolean updateTaskStatus(Long taskId, String newStatus, String errorMessage, String expectedStatus) {
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.eq(RightHandExtractTask::getStatus, expectedStatus);
        update.set(RightHandExtractTask::getStatus, newStatus);
        if (StrUtil.isNotBlank(errorMessage)) {
            update.set(RightHandExtractTask::getErrorMessage, errorMessage)
                    .set(RightHandExtractTask::getErrorDetailJson, TaskErrorSnapshot.fromMessage(errorMessage));
        }
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        int rows = extractTaskService.getBaseMapper().update(null, update);
        return rows > 0;
    }

    private boolean updateTaskSuccess(Long taskId, int totalCount, String resultJson) {
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.eq(RightHandExtractTask::getStatus, TASK_STATUS_PROCESSING);
        update.set(RightHandExtractTask::getStatus, TASK_STATUS_SUCCEEDED);
        update.set(RightHandExtractTask::getTotalCount, totalCount);
        update.set(RightHandExtractTask::getErrorMessage, null).set(RightHandExtractTask::getErrorDetailJson, null);
        if (StrUtil.isNotBlank(resultJson)) {
            update.set(RightHandExtractTask::getResultData, resultJson);
        }
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        int rows = extractTaskService.getBaseMapper().update(null, update);
        if (rows == 0) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.130",
                    taskId));
            return false;
        }
        releaseWorkflowSlot(taskId);
        return true;
    }

    private boolean updateTaskPartialFailed(Long taskId, int totalCount, String resultJson) {
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.eq(RightHandExtractTask::getStatus, TASK_STATUS_PROCESSING);
        update.set(RightHandExtractTask::getStatus, TASK_STATUS_PARTIAL_FAILED);
        update.set(RightHandExtractTask::getTotalCount, totalCount);
        update.set(RightHandExtractTask::getErrorMessage, null).set(RightHandExtractTask::getErrorDetailJson, null);
        if (StrUtil.isNotBlank(resultJson)) {
            update.set(RightHandExtractTask::getResultData, resultJson);
        }
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        int rows = extractTaskService.getBaseMapper().update(null, update);
        if (rows == 0) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.131",
                    taskId));
            return false;
        }
        releaseWorkflowSlot(taskId);
        return true;
    }

    private void releaseLocksAndRollbackResume(
            Long taskId,
            List<ShotLock> heldLocks,
            Integer originalTotalCount,
            String originalStatus,
            String originalInputSnapshot) {
        try {
            LambdaUpdateWrapper<RightHandExtractTask> u = Wrappers.lambdaUpdate();
            u.eq(RightHandExtractTask::getId, taskId);
            u.eq(RightHandExtractTask::getStatus, TASK_STATUS_PENDING);
            u.set(RightHandExtractTask::getStatus, StrUtil.blankToDefault(originalStatus, TASK_STATUS_PARTIAL_FAILED));
            if (Objects.nonNull(originalTotalCount)) {
                u.set(RightHandExtractTask::getTotalCount, originalTotalCount);
            }
            u.set(RightHandExtractTask::getInputSnapshot, originalInputSnapshot);
            u.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            extractTaskService.getBaseMapper().update(null, u);
        } catch (Exception e) {
            log.warn(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.132",
                            taskId),
                    e);
        }
        for (ShotLock l : heldLocks) {
            releaseLockIfMine(l.key, l.token);
        }
    }

    private boolean updateTaskFailed(Long taskId, String errorMessage) {
        return updateTaskFailed(taskId, ErrorNormalizer.normalizeByMessage(errorMessage));
    }

    private boolean updateTaskFailed(Long taskId, TaskErrorResult errorResult) {
        return updateTaskFailed(taskId, errorResult, null);
    }

    private boolean updateTaskFailed(Long taskId, TaskErrorResult errorResult, String resultJson) {
        String safeMsg = StrUtil.blankToDefault(errorResult.getRawMessage(), errorResult.getUserMessage());
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_PROCESSING);
        update.set(RightHandExtractTask::getStatus, TASK_STATUS_FAILED);
        update.set(
                        RightHandExtractTask::getErrorMessage,
                        StrUtil.sub(MediaTaskPayloadSanitizer.sanitizeForStorage(safeMsg), 0, 255))
                .set(RightHandExtractTask::getErrorDetailJson, TaskErrorSnapshot.write(errorResult));
        if (StrUtil.isNotBlank(resultJson)) {
            update.set(RightHandExtractTask::getResultData, resultJson);
        }
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        int rows = extractTaskService.getBaseMapper().update(null, update);
        if (rows == 0) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.133",
                    taskId));
            return false;
        }
        releaseWorkflowSlot(taskId);
        return true;
    }

    private boolean updateTaskCancelled(Long taskId) {
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_PROCESSING);
        update.set(RightHandExtractTask::getStatus, TASK_STATUS_CANCELLED);
        update.set(RightHandExtractTask::getErrorMessage, "用户取消")
                .set(
                        RightHandExtractTask::getErrorDetailJson,
                        TaskErrorSnapshot.fromMessage(
                                Messages.get(
                                        "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6")));
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        int rows = extractTaskService.getBaseMapper().update(null, update);
        if (rows == 0) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.134",
                    taskId));
            return false;
        }
        releaseWorkflowSlot(taskId);
        return true;
    }

    private boolean updateTaskCancelledWithResult(Long taskId, String resultJson) {
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_PROCESSING);
        update.set(RightHandExtractTask::getStatus, TASK_STATUS_CANCELLED);
        update.set(RightHandExtractTask::getErrorMessage, "用户取消")
                .set(
                        RightHandExtractTask::getErrorDetailJson,
                        TaskErrorSnapshot.fromMessage(
                                Messages.get(
                                        "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6")));
        if (StrUtil.isNotBlank(resultJson)) {
            update.set(RightHandExtractTask::getResultData, resultJson);
        }
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        int rows = extractTaskService.getBaseMapper().update(null, update);
        if (rows == 0) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_video_generation_service_impl.135",
                    taskId));
            return false;
        }
        releaseWorkflowSlot(taskId);
        return true;
    }

    private void releaseWorkflowSlot(Long taskId) {
        batchTaskSlotService.releaseForTask(extractTaskService.selectRightHandExtractTaskById(taskId));
    }
}
