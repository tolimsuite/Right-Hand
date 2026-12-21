package cn.tolim.righthand.application.core.rps.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.convert.Convert;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.agent.IRightHandAgentService;
import cn.tolim.righthand.application.core.billing.dto.BillingCalcResult;
import cn.tolim.righthand.application.core.billing.dto.BillingInput;
import cn.tolim.righthand.application.core.billing.enums.BillingConstants;
import cn.tolim.righthand.application.core.billing.model.BillingSnapshot;
import cn.tolim.righthand.application.core.billing.service.BillingAmountCalculator;
import cn.tolim.righthand.application.core.billing.service.BillingQuoteAssembler;
import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.common.error.TaskErrorPresentation;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.enums.CreationModeEnum;
import cn.tolim.righthand.application.core.media.dto.MediaTaskResponse;
import cn.tolim.righthand.application.core.model.service.IAiModelBusinessService;
import cn.tolim.righthand.application.core.model.vo.AiModelVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandAgent;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropScene;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneForm;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneFormImage;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicEpisodeService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormImageService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneService;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardService;
import cn.tolim.righthand.application.core.rps.assembler.StoryboardSceneContextAssembler;
import cn.tolim.righthand.application.core.rps.assembler.StoryboardVideoPromptContinuityAssembler;
import cn.tolim.righthand.application.core.rps.assembler.StoryboardVideoPromptContinuityAssembler.ContinuityContext;
import cn.tolim.righthand.application.core.rps.dto.AssetExtractTaskVO;
import cn.tolim.righthand.application.core.rps.dto.StoryboardVideoPromptBatchRequest;
import cn.tolim.righthand.application.core.rps.dto.StoryboardVideoPromptImageBatchRequest;
import cn.tolim.righthand.application.core.rps.dto.StoryboardVideoWithPromptRequest;
import cn.tolim.righthand.application.core.rps.enums.VideoPromptContinuityMode;
import cn.tolim.righthand.application.core.rps.helper.AssetExtractHelper;
import cn.tolim.righthand.application.core.rps.helper.ProjectGenerateLockGuard;
import cn.tolim.righthand.application.core.rps.model.StoryboardSceneContext;
import cn.tolim.righthand.application.core.rps.queue.BatchParentSubmissionGuard;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskLocalOrchestrator;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskLogicalType;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskSlotReservation;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskSlotService;
import cn.tolim.righthand.application.core.rps.queue.TaskQueueService;
import cn.tolim.righthand.application.core.rps.resolver.ReferenceAssetSanitizer;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardImageReferenceResolver;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardPromptBatchAligner;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardRoleAudioReferenceResolver;
import cn.tolim.righthand.application.core.rps.service.IAssetExtractService;
import cn.tolim.righthand.application.core.rps.service.IExtractBillingService;
import cn.tolim.righthand.application.core.rps.service.IExtractBillingService.ResumeBillingContext;
import cn.tolim.righthand.application.core.rps.service.IExtractBillingService.ResumeTaskMutation;
import cn.tolim.righthand.application.core.rps.service.IStoryboardVideoPromptService;
import cn.tolim.righthand.application.core.rps.sse.AssetExtractSseManager;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import cn.tolim.righthand.application.core.storyboard.dto.ChainTriggerResult;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoFromImageGenerateRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoGenerateRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoGridGenerateRequest;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardVideoGenerationService;
import cn.tolim.righthand.application.core.storyboard.service.impl.StoryboardStepChainService;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
public class StoryboardVideoPromptServiceImpl implements IStoryboardVideoPromptService {
    private static final String DEL_FLAG_NORMAL = "0";
    private static final String TASK_STATUS_PENDING = "PENDING";
    private static final String TASK_STATUS_QUEUED = "QUEUED";
    private static final String TASK_STATUS_PROCESSING = "PROCESSING";
    private static final String TASK_STATUS_FINALIZING = "FINALIZING";
    private static final String TASK_STATUS_RECOVERING = "RECOVERING";
    private static final String TASK_STATUS_SUCCEEDED = "SUCCEEDED";
    private static final String TASK_STATUS_FAILED = "FAILED";
    private static final String TASK_STATUS_PARTIAL_FAILED = "PARTIAL_FAILED";
    private static final String TASK_STATUS_CANCELLED = "CANCELLED";

    private static final Set<String> RECONNECTABLE_STATUS =
            Set.of("PENDING", "QUEUED", "PROCESSING", "SUCCEEDED", "PARTIAL_FAILED");
    private static final Set<String> ACTIVE_TASK_STATUS = Set.of(
            TASK_STATUS_PENDING,
            TASK_STATUS_QUEUED,
            TASK_STATUS_PROCESSING,
            TASK_STATUS_FINALIZING,
            TASK_STATUS_RECOVERING);

    private static final String BILLING_STATUS_FROZEN = "FROZEN";
    private static final String BILLING_STATUS_SUCCESS = "SUCCESS";
    private static final String BILLING_STATUS_REFUNDED = "FAILED";

    public static final String TASK_TYPE_STORYBOARD_VIDEO_PROMPT_BATCH = "storyboard_video_prompt_batch";

    private static final int MISSING_STORYBOARD_LABEL_LIMIT = 10;

    private static final String DEFAULT_AGENT_CODE = "right_hand_visual_director";

    private static final String BIZ_CATEGORY = "main_storyboard_video_prompt";

    private static final String DEFAULT_AGENT_CODE_IMAGE = "right_hand_visual_director_image";

    private static final String BIZ_CATEGORY_IMAGE = "main_storyboard_video_prompt_image";

    private static final String DEFAULT_AGENT_CODE_GRID = "right_hand_visual_director_grid";

    private static final String AGENT_CODE_MULTIREF = "right_hand_visual_director_multiref";

    private static final String FIELD_BIZ_NO_SHOT = "镜号";
    private static final String FIELD_BIZ_NO_GROUP = "镜头组";

    private static final String FIELD_PROMPT = "prompt";
    private static final String FIELD_DURATION = "duration";

    private static final int OUTPUT_ENVELOPE_MAX_DEPTH = 3;

    private static final int OUTPUT_TOKENS_PER_STORYBOARD = 2048;

    private static final String FAILURE_BATCH_CONTRACT = "模型返回异常";
    private static final String FAILURE_OUTPUT_FORMAT = "输出格式异常";
    private static final String FAILURE_IDENTITY_CONFLICT = "镜头编号冲突";
    private static final String FAILURE_SCENE_CONFLICT = "场景约束冲突";
    private static final String FAILURE_PROVIDER_REJECTED = "模型拒绝输出";

    private static final Pattern VIDEO_SHOT_BEAT_PATTERN =
            Pattern.compile("(?:^|\\s)(\\d+(?:\\.\\d+)?\\s*[-~～至]\\s*\\d+(?:\\.\\d+)?\\s*秒[：:])");
    private static final Pattern VIDEO_SHOT_FACT_PATTERN =
            Pattern.compile("(?:^|[；;])\\s*(景别|动作|台词|画面文字)[：:]\\s*([^；;]*)");

    private static final String FAILURE_DURATION_MISSING = "缺少视频时长";

    private static final String UNIT_LABEL_SHOT = "镜头";
    private static final String UNIT_LABEL_GROUP = "镜头组";

    private static final String DIRECTION_MULTI = "multi";
    private static final String DIRECTION_IMAGE = "image";
    private static final String DIRECTION_GRID = "grid";

    private static final int CHAIN_CHILD_BATCH_SIZE = 20;

    private static final String MODEL_TYPE_TEXT = "text";

    private static final String MQ_TOPIC = "ASSET_EXTRACT_TOPIC";
    private static final String MQ_TAG = "extract";

    private static final String BIZ_TASK_TYPE = "storyboard_video_prompt";

    private static final long RESUME_WINDOW_HOURS = 24L;

    private static final int ESTIMATED_OUTPUT_CHARS = 600;

    private static final int INPUT_SNAPSHOT_MAX_BYTES = 65_535;

    private static final String[] VIDEO_PROMPT_REQUIRED_TOKENS = {"# 主题", "# 运镜", "# 风格"};

    private static final String[] VIDEO_PROMPT_MULTIREF_REQUIRED_TOKENS = {"场景：", "全局风格："};

    private static final String[] VIDEO_PROMPT_IMAGE_REQUIRED_TOKENS = {"镜头运动：", "画面描述："};

    private static final String[] VIDEO_PROMPT_GRID_REQUIRED_TOKENS = {"切换镜头", "参考分镜图"};

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private record VideoPromptWrite(
            RightHandStoryboard storyboard, String prompt, String mergedScriptParams, int index) {}

    private static final Pattern IMAGE_REFERENCE_PATTERN = Pattern.compile("@图片(\\d+)\\[([^\\]]+)\\]");

    @Autowired
    private IRightHandStoryboardService storyboardService;

    @Autowired
    private IRightHandComicProjectService projectService;

    @Autowired
    private IRightHandComicEpisodeService rightHandComicEpisodeService;

    @Autowired
    private IRightHandExtractTaskService extractTaskService;

    @Autowired
    private BatchTaskSlotService batchTaskSlotService;

    @Autowired
    private BatchParentSubmissionGuard batchParentSubmissionGuard;

    @Autowired
    private IRightHandAgentService rightHandAgentService;

    @Autowired
    private StoryboardVideoPromptContinuityAssembler continuityAssembler;

    @Autowired
    private IAiModelConfigService aiModelConfigService;

    @Autowired
    private cn.tolim.righthand.application.core.projectgenconfig.service.IProjectGenConfigResolver
            projectGenConfigResolver;

    @Autowired
    private IAiModelBusinessService aiModelBusinessService;

    @Autowired
    private IExtractBillingService extractBillingService;

    @Autowired
    private BillingAmountCalculator billingAmountCalculator;

    @Autowired
    private BillingQuoteAssembler billingQuoteAssembler;

    @Autowired
    private cn.tolim.righthand.application.core.billing.service.IAccountUpdateService accountUpdateService;

    @Autowired
    private IAssetExtractService assetExtractService;

    @Autowired
    private AssetExtractHelper helper;

    @Autowired
    private RedisCache redisCache;

    @Autowired
    private ProjectGenerateLockGuard projectLockGuard;

    @Autowired
    private TaskQueueService taskQueueService;

    @Autowired
    private cn.tolim.righthand.application.core.rps.queue.DualModeTaskDispatcher dualModeTaskDispatcher;

    @Autowired
    private BatchTaskLocalOrchestrator batchTaskLocalOrchestrator;

    @Autowired
    private StoryboardStepChainService storyboardStepChainService;

    @Autowired
    private IStoryboardVideoGenerationService storyboardVideoGenerationService;

    private static final BatchTaskLocalOrchestrator.Spec LOCAL_SPEC = new BatchTaskLocalOrchestrator.Spec(
            "storyboard_video_prompt",
            "初始化视频提示词批量生成...",
            "剩余镜头已取消",
            "部分镜头生成失败，可续生",
            TASK_TYPE_STORYBOARD_VIDEO_PROMPT_BATCH);

    @Autowired
    private AssetExtractSseManager sseManager;

    @Autowired
    private IRightHandRolePropSceneService rolePropSceneService;

    @Autowired
    private IRightHandRolePropSceneFormService rolePropSceneFormService;

    @Autowired
    private IRightHandRolePropSceneFormImageService rolePropSceneFormImageService;

    @Autowired
    private StoryboardRoleAudioReferenceResolver roleAudioReferenceResolver;

    @Autowired
    private StoryboardSceneContextAssembler storyboardSceneContextAssembler;

    @Autowired
    private RightHandMediaTaskMapper rightHandMediaTaskMapper;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private boolean isVideoPromptFormatValid(String videoPrompt, String direction, String agentCode) {
        String[] tokens;
        if (DIRECTION_GRID.equals(direction)) {
            tokens = VIDEO_PROMPT_GRID_REQUIRED_TOKENS;
        } else if (DIRECTION_IMAGE.equals(direction)) {
            tokens = VIDEO_PROMPT_IMAGE_REQUIRED_TOKENS;
        } else if (Objects.equals(AGENT_CODE_MULTIREF, agentCode)) {
            tokens = VIDEO_PROMPT_MULTIREF_REQUIRED_TOKENS;
        } else {
            tokens = VIDEO_PROMPT_REQUIRED_TOKENS;
        }
        return matchesAllTokens(videoPrompt, tokens);
    }

    private boolean matchesAllTokens(String text, String[] tokens) {
        if (StrUtil.isBlank(text)) {
            return false;
        }
        for (String token : tokens) {
            if (!text.contains(token)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void saveManualVideoPrompt(Long storyboardId, String videoPrompt, Long userId) {
        if (Objects.isNull(storyboardId) || Objects.isNull(userId)) {
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        if (StrUtil.isBlank(videoPrompt)) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.1",
                    storyboardId,
                    userId));
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_EMPTY,
                    Messages.get("error.application_core.asset.service.impl.user_comic_asset_service_impl.7"));
        }

        RightHandStoryboard storyboard = storyboardService
                .list(Wrappers.<RightHandStoryboard>lambdaQuery()
                        .select(
                                RightHandStoryboard::getId,
                                RightHandStoryboard::getProjectId,
                                RightHandStoryboard::getEpisodeId)
                        .eq(RightHandStoryboard::getId, storyboardId)
                        .eq(RightHandStoryboard::getUserId, userId)
                        .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL)
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(storyboard)) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.2",
                    storyboardId,
                    userId));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.5"));
        }

        CreationModeEnum creationMode = CreationModeEnum.getByValue(
                resolveCreationMode(storyboard.getProjectId(), storyboard.getEpisodeId(), userId));
        String formatAgentCode =
                Objects.equals(CreationModeEnum.PRO, creationMode) ? AGENT_CODE_MULTIREF : DEFAULT_AGENT_CODE;
        if (!isVideoPromptFormatValid(videoPrompt, DIRECTION_MULTI, formatAgentCode)) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.3",
                    storyboardId,
                    userId,
                    creationMode));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_video_prompt_service_impl.1"));
        }

        LambdaUpdateWrapper<RightHandStoryboard> upd = Wrappers.lambdaUpdate();
        upd.eq(RightHandStoryboard::getId, storyboardId);
        upd.eq(RightHandStoryboard::getUserId, userId);
        upd.eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL);
        upd.set(RightHandStoryboard::getVideoPrompt, videoPrompt);
        upd.set(RightHandStoryboard::getUpdateTime, DateUtils.getNowDate());
        upd.set(RightHandStoryboard::getUpdateBy, String.valueOf(userId));
        boolean updated = storyboardService.update(upd);
        if (!updated) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.4",
                    storyboardId,
                    userId));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.5"));
        }
        log.info(Messages.get(
                "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.5", storyboardId, userId));
    }

    @Override
    public AssetExtractTaskVO batchGenerateVideoPrompt(
            Long projectId,
            Long episodeId,
            Long userId,
            List<Long> storyboardIds,
            String agentCode,
            String modelCode,
            Boolean overwrite,
            String continuityMode,
            Long previousStoryboardId,
            Map<String, Object> chainNext) {
        return batchGenerateInternal(
                DIRECTION_MULTI,
                projectId,
                episodeId,
                userId,
                storyboardIds,
                agentCode,
                modelCode,
                overwrite,
                continuityMode,
                previousStoryboardId,
                chainNext);
    }

    @Override
    public AssetExtractTaskVO batchGenerateVideoPromptImage(
            Long projectId,
            Long episodeId,
            Long userId,
            List<Long> storyboardIds,
            String agentCode,
            String modelCode,
            Boolean overwrite,
            String continuityMode,
            Long previousStoryboardId) {
        return batchGenerateInternal(
                DIRECTION_IMAGE,
                projectId,
                episodeId,
                userId,
                storyboardIds,
                agentCode,
                modelCode,
                overwrite,
                continuityMode,
                previousStoryboardId,
                null);
    }

    @Override
    public AssetExtractTaskVO batchGenerateVideoPromptGrid(
            Long projectId,
            Long episodeId,
            Long userId,
            List<Long> storyboardIds,
            String agentCode,
            String modelCode,
            Boolean overwrite,
            String continuityMode,
            Long previousStoryboardId) {
        return batchGenerateInternal(
                DIRECTION_GRID,
                projectId,
                episodeId,
                userId,
                storyboardIds,
                agentCode,
                modelCode,
                overwrite,
                continuityMode,
                previousStoryboardId,
                null);
    }

    @Override
    public BillingQuoteVO quoteVideoPrompt(StoryboardVideoPromptBatchRequest request, Long userId) {
        return quoteVideoPromptPlan(
                "STORYBOARD_VIDEO_PROMPT",
                DIRECTION_MULTI,
                request.getProjectId(),
                request.getEpisodeId(),
                userId,
                request.getStoryboardIds(),
                request.getAgentCode(),
                request.getModelCode(),
                request.getOverwrite(),
                request.getContinuityMode(),
                request.getPreviousStoryboardId());
    }

    @Override
    public BillingQuoteVO quoteVideoPromptImage(StoryboardVideoPromptImageBatchRequest request, Long userId) {
        return quoteVideoPromptPlan(
                "STORYBOARD_VIDEO_PROMPT_IMAGE",
                DIRECTION_IMAGE,
                request.getProjectId(),
                request.getEpisodeId(),
                userId,
                request.getStoryboardIds(),
                request.getAgentCode(),
                request.getModelCode(),
                request.getOverwrite(),
                request.getContinuityMode(),
                request.getPreviousStoryboardId());
    }

    @Override
    public BillingQuoteVO quoteVideoPromptGrid(StoryboardVideoPromptImageBatchRequest request, Long userId) {
        return quoteVideoPromptPlan(
                "STORYBOARD_VIDEO_PROMPT_GRID",
                DIRECTION_GRID,
                request.getProjectId(),
                request.getEpisodeId(),
                userId,
                request.getStoryboardIds(),
                request.getAgentCode(),
                request.getModelCode(),
                request.getOverwrite(),
                request.getContinuityMode(),
                request.getPreviousStoryboardId());
    }

    @Override
    public BillingQuoteVO quoteVideoWithPrompt(StoryboardVideoWithPromptRequest request, Long userId) {
        if (request == null || request.getProjectId() == null || request.getEpisodeId() == null) {
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        AutoVideoRoute route =
                resolveAutoVideoRoute(resolveCreationMode(request.getProjectId(), request.getEpisodeId(), userId));
        VideoPromptBillingPlan plan = prepareVideoPromptBillingPlan(
                route.direction(),
                request.getProjectId(),
                request.getEpisodeId(),
                userId,
                request.getStoryboardIds(),
                request.getAgentCode(),
                request.getModelCode(),
                request.getOverwrite(),
                request.getContinuityMode(),
                request.getPreviousStoryboardId());
        BillingQuoteVO promptQuote = assembleVideoPromptQuote(quoteTypeForDirection(route.direction()), plan);
        BillingQuoteVO mediaQuote = quotePlannedVideoBatches(
                route,
                request,
                plan.targetList().stream().map(RightHandStoryboard::getId).toList(),
                userId);
        return billingQuoteAssembler.aggregate("STORYBOARD_VIDEO_WITH_PROMPT", List.of(promptQuote, mediaQuote));
    }

    private BillingQuoteVO quoteVideoPromptPlan(
            String quoteType,
            String direction,
            Long projectId,
            Long episodeId,
            Long userId,
            List<Long> storyboardIds,
            String agentCode,
            String modelCode,
            Boolean overwrite,
            String continuityMode,
            Long previousStoryboardId) {
        VideoPromptBillingPlan plan = prepareVideoPromptBillingPlan(
                direction,
                projectId,
                episodeId,
                userId,
                storyboardIds,
                agentCode,
                modelCode,
                overwrite,
                continuityMode,
                previousStoryboardId);
        return assembleVideoPromptQuote(quoteType, plan);
    }

    private BillingQuoteVO assembleVideoPromptQuote(String quoteType, VideoPromptBillingPlan plan) {
        if (plan.noTargets()) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_video_prompt_service_impl.2"));
        }
        if (plan.billingResult() == null || !plan.billingResult().isMatched()) {
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.billing_facade_service_impl.4"));
        }
        return billingQuoteAssembler.single(quoteType, plan.modelConfig(), plan.billingResult(), 1);
    }

    private BillingQuoteVO quotePlannedVideoBatches(
            AutoVideoRoute route, StoryboardVideoWithPromptRequest source, List<Long> targetIds, Long userId) {
        List<BillingQuoteVO> quotes = new ArrayList<>();
        for (int start = 0; start < targetIds.size(); start += CHAIN_CHILD_BATCH_SIZE) {
            List<Long> ids = new ArrayList<>(
                    targetIds.subList(start, Math.min(start + CHAIN_CHILD_BATCH_SIZE, targetIds.size())));
            if (DIRECTION_IMAGE.equals(route.direction())) {
                StoryboardVideoFromImageGenerateRequest request = new StoryboardVideoFromImageGenerateRequest();
                copyPlannedVideoOptions(source, request, ids);
                quotes.add(storyboardVideoGenerationService.quotePlannedVideoFromImage(request, userId));
            } else if (DIRECTION_GRID.equals(route.direction())) {
                StoryboardVideoGridGenerateRequest request = new StoryboardVideoGridGenerateRequest();
                copyPlannedVideoOptions(source, request, ids);
                quotes.add(storyboardVideoGenerationService.quotePlannedVideoFromGrid(request, userId));
            } else {
                StoryboardVideoGenerateRequest request = new StoryboardVideoGenerateRequest();
                request.setStoryboardIds(ids);
                request.setModelName(source.getGenModelName());
                request.setAspectRatio(source.getGenAspectRatio());
                request.setResolution(source.getGenResolution());
                request.setDurationSeconds(source.getGenDurationSeconds());
                request.setGenerateAudio(source.getGenGenerateAudio());
                quotes.add(storyboardVideoGenerationService.quotePlannedVideo(request, userId));
            }
        }
        return billingQuoteAssembler.aggregate(quoteTypeForMediaRoute(route), quotes);
    }

    void preflightVideoChain(String direction, Map<String, Object> chainNext, List<Long> targetIds, Long userId) {
        if (chainNext == null || chainNext.isEmpty()) return;
        StoryboardVideoWithPromptRequest source = new StoryboardVideoWithPromptRequest();
        source.setGenModelName(Convert.toStr(chainNext.get("modelName"), null));
        source.setGenAspectRatio(Convert.toStr(chainNext.get("aspectRatio"), null));
        source.setGenResolution(Convert.toStr(chainNext.get("resolution"), null));
        if (chainNext.get("durationSeconds") instanceof Number n) source.setGenDurationSeconds(n.intValue());
        if (chainNext.get("generateAudio") instanceof Boolean b) source.setGenGenerateAudio(b);
        quotePlannedVideoBatches(
                new AutoVideoRoute(direction, Convert.toStr(chainNext.get("type"), null)), source, targetIds, userId);
    }

    private void copyPlannedVideoOptions(
            StoryboardVideoWithPromptRequest source, StoryboardVideoFromImageGenerateRequest target, List<Long> ids) {
        target.setStoryboardIds(ids);
        target.setModelName(source.getGenModelName());
        target.setAspectRatio(source.getGenAspectRatio());
        target.setResolution(source.getGenResolution());
        target.setDurationSeconds(source.getGenDurationSeconds());
        target.setGenerateAudio(source.getGenGenerateAudio());
    }

    private void copyPlannedVideoOptions(
            StoryboardVideoWithPromptRequest source, StoryboardVideoGridGenerateRequest target, List<Long> ids) {
        target.setStoryboardIds(ids);
        target.setModelName(source.getGenModelName());
        target.setAspectRatio(source.getGenAspectRatio());
        target.setResolution(source.getGenResolution());
        target.setDurationSeconds(source.getGenDurationSeconds());
        target.setGenerateAudio(source.getGenGenerateAudio());
    }

    private String quoteTypeForDirection(String direction) {
        if (DIRECTION_IMAGE.equals(direction)) return "STORYBOARD_VIDEO_PROMPT_IMAGE";
        if (DIRECTION_GRID.equals(direction)) return "STORYBOARD_VIDEO_PROMPT_GRID";
        return "STORYBOARD_VIDEO_PROMPT";
    }

    private String quoteTypeForMediaRoute(AutoVideoRoute route) {
        if (CHAIN_TYPE_VIDEO_IMAGE.equals(route.chainType())) return "STORYBOARD_VIDEO_IMAGE";
        if (CHAIN_TYPE_VIDEO_GRID.equals(route.chainType())) return "STORYBOARD_VIDEO_GRID";
        return "STORYBOARD_VIDEO";
    }

    private static final String CHAIN_TYPE_VIDEO = "video";
    private static final String CHAIN_TYPE_VIDEO_IMAGE = "video_image";
    private static final String CHAIN_TYPE_VIDEO_GRID = "video_grid";

    @Override
    public AssetExtractTaskVO batchGenerateVideoWithPromptAuto(StoryboardVideoWithPromptRequest request, Long userId) {
        if (Objects.isNull(request)
                || Objects.isNull(request.getProjectId())
                || Objects.isNull(request.getEpisodeId())) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.6", userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        String creationMode = resolveCreationMode(request.getProjectId(), request.getEpisodeId(), userId);
        AutoVideoRoute route = resolveAutoVideoRoute(creationMode);
        String direction = route.direction();
        String chainType = route.chainType();
        Map<String, Object> chainNext = new LinkedHashMap<>();
        chainNext.put("type", chainType);
        chainNext.put("modelName", request.getGenModelName());
        chainNext.put("aspectRatio", request.getGenAspectRatio());
        chainNext.put("resolution", request.getGenResolution());
        chainNext.put("durationSeconds", request.getGenDurationSeconds());
        chainNext.put("generateAudio", request.getGenGenerateAudio());
        log.info(Messages.get(
                "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.7",
                userId,
                request.getProjectId(),
                request.getEpisodeId(),
                creationMode,
                direction,
                chainType));
        return batchGenerateInternal(
                direction,
                request.getProjectId(),
                request.getEpisodeId(),
                userId,
                request.getStoryboardIds(),
                request.getAgentCode(),
                request.getModelCode(),
                request.getOverwrite(),
                request.getContinuityMode(),
                request.getPreviousStoryboardId(),
                chainNext);
    }

    private AutoVideoRoute resolveAutoVideoRoute(String creationMode) {
        CreationModeEnum mode = CreationModeEnum.getByValue(creationMode);
        if (CreationModeEnum.I2V.equals(mode)) {
            return new AutoVideoRoute(DIRECTION_IMAGE, CHAIN_TYPE_VIDEO_IMAGE);
        }
        if (CreationModeEnum.AUTO_GRID.equals(mode)) {
            return new AutoVideoRoute(DIRECTION_GRID, CHAIN_TYPE_VIDEO_GRID);
        }
        return new AutoVideoRoute(DIRECTION_MULTI, CHAIN_TYPE_VIDEO);
    }

    private record AutoVideoRoute(String direction, String chainType) {}

    private String resolveCreationMode(Long projectId, Long episodeId, Long userId) {
        if (Objects.nonNull(episodeId) && episodeId > 0) {
            RightHandComicEpisode episode = rightHandComicEpisodeService
                    .list(Wrappers.<RightHandComicEpisode>lambdaQuery()
                            .select(RightHandComicEpisode::getId, RightHandComicEpisode::getCreationMode)
                            .eq(RightHandComicEpisode::getId, episodeId)
                            .eq(RightHandComicEpisode::getProjectId, projectId)
                            .eq(RightHandComicEpisode::getUserId, userId)
                            .eq(RightHandComicEpisode::getDelFlag, DEL_FLAG_NORMAL)
                            .last("limit 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (Objects.nonNull(episode) && StrUtil.isNotBlank(episode.getCreationMode())) {
                return episode.getCreationMode().trim();
            }
        }
        RightHandComicProject project = projectService.selectRightHandComicProjectById(projectId);
        return Objects.isNull(project) ? "" : StrUtil.trimToEmpty(project.getDefaultCreationMode());
    }

    private AssetExtractTaskVO batchGenerateInternal(
            String direction,
            Long projectId,
            Long episodeId,
            Long userId,
            List<Long> storyboardIds,
            String agentCode,
            String modelCode,
            Boolean overwrite,
            String continuityMode,
            Long previousStoryboardId,
            Map<String, Object> chainNext) {
        VideoPromptBillingPlan plan = prepareVideoPromptBillingPlan(
                direction,
                projectId,
                episodeId,
                userId,
                storyboardIds,
                agentCode,
                modelCode,
                overwrite,
                continuityMode,
                previousStoryboardId);
        if (plan.noTargets()) {
            AssetExtractTaskVO reconnect = findReconnectableTask(projectId, episodeId, userId);
            if (reconnect != null) {
                return reconnect;
            }
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_video_prompt_service_impl.2"));
        }
        preflightVideoChain(
                direction,
                chainNext,
                plan.targetList().stream().map(RightHandStoryboard::getId).toList(),
                userId);
        agentCode = plan.agentCode();
        String resolvedModelCode = plan.modelCode();
        List<RightHandStoryboard> targetList = plan.targetList();
        boolean overwriteFlag = plan.overwrite();
        boolean singleSelection = plan.singleSelection();
        ContinuityContext continuityContext = plan.continuityContext();
        BillingCalcResult calc = plan.billingResult();
        BigDecimal totalFrozen = plan.preHoldAmount();
        accountUpdateService.precheckBalance(userId, totalFrozen);

        long lockTtlSeconds = Math.max(1800L, (long) targetList.size() * 30L);
        String lockKey = buildLockKey(projectId, episodeId);
        ProjectGenerateLockGuard.AcquireResult lockResult = projectLockGuard.tryAcquireWithStaleClean(
                lockKey, lockTtlSeconds, TASK_TYPE_STORYBOARD_VIDEO_PROMPT_BATCH, projectId, episodeId);
        if (!lockResult.isAcquired()) {
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.14"));
        }
        BatchTaskSlotReservation slotReservation;
        try {
            slotReservation = batchTaskSlotService.acquireTaskSlots(
                    projectId, episodeId, List.of(BatchTaskLogicalType.STORYBOARD_VIDEO_WORKFLOW));
        } catch (RuntimeException ex) {
            projectLockGuard.releaseIfMatch(lockKey, lockResult.getToken());
            throw ex;
        }

        RightHandExtractTask task = null;
        try {
            task = new RightHandExtractTask();
            task.setProjectId(projectId);
            task.setEpisodeId(episodeId);
            task.setUserId(userId);
            task.setTaskType(TASK_TYPE_STORYBOARD_VIDEO_PROMPT_BATCH);
            task.setStatus(TASK_STATUS_PENDING);
            task.setModelCode(resolvedModelCode);
            task.setTotalCount(targetList.size());
            Map<String, Object> inputMap = new LinkedHashMap<>();
            inputMap.put("projectId", projectId);
            inputMap.put("episodeId", episodeId);
            inputMap.put("direction", direction);
            inputMap.put("agentCode", agentCode);
            inputMap.put("modelCode", resolvedModelCode);
            inputMap.put("overwrite", overwriteFlag);
            inputMap.put("projectLockToken", lockResult.getToken());
            inputMap.put(
                    "storyboardIds",
                    targetList.stream().map(RightHandStoryboard::getId).collect(Collectors.toList()));
            if (continuityContext.enabled()) {
                inputMap.put("continuityMode", VideoPromptContinuityMode.PREVIOUS_PROMPT.getValue());
                inputMap.put("continuitySingleSelection", singleSelection);
                inputMap.put("continuityContext", continuityContext);
                if (singleSelection) {
                    inputMap.put("previousStoryboardId", previousStoryboardId);
                }
            }
            if (chainNext != null && !chainNext.isEmpty()) {
                inputMap.put("chainNext", chainNext);
            }
            batchTaskSlotService.attachSnapshotMetadata(inputMap, slotReservation);
            try {
                String inputSnapshot = OBJECT_MAPPER.writeValueAsString(inputMap);
                assertContinuitySnapshotCapacity(inputSnapshot, continuityContext.enabled(), projectId, episodeId);
                task.setInputSnapshot(inputSnapshot);
            } catch (ServiceException e) {
                throw e;
            } catch (Exception e) {
                log.error(
                        Messages.get(
                                "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.8",
                                projectId,
                                episodeId),
                        e);
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
            }
            task.setDelFlag(DEL_FLAG_NORMAL);
            task.setCreateTime(DateUtils.getNowDate());
            task.setCreateBy(String.valueOf(userId));
            task.setUpdateTime(DateUtils.getNowDate());
            task.setUpdateBy(String.valueOf(userId));
            extractTaskService.save(task);

            String billingSnapshotJson = null;
            if (calc != null && calc.getSnapshot() != null) {
                attachUsageWatermark(
                        calc.getSnapshot(), extractBillingService.findLatestBillingMediaTaskId(task.getId()));
                try {
                    billingSnapshotJson = JSONUtil.toJsonStr(calc.getSnapshot());
                } catch (Exception ignore) {
                }
            }
            extractBillingService.prepareBilling(task.getId(), userId, totalFrozen, billingSnapshotJson);
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.9",
                    task.getId(),
                    targetList.size(),
                    totalFrozen));

            sendMqMessage(task.getId(), projectId, episodeId, userId, resolvedModelCode);

            return AssetExtractTaskVO.builder()
                    .taskId(task.getId())
                    .status(TASK_STATUS_PENDING)
                    .totalShots(targetList.size())
                    .build();
        } catch (Exception e) {
            projectLockGuard.releaseIfMatch(lockKey, lockResult.getToken());
            if (task != null && task.getId() != null) {
                RightHandExtractTask current = extractTaskService.selectRightHandExtractTaskById(task.getId());
                String expectedTraceId = current == null ? null : current.getBillingTraceId();
                int failedRows = 0;
                try {
                    LambdaUpdateWrapper<RightHandExtractTask> upd = Wrappers.lambdaUpdate();
                    upd.eq(RightHandExtractTask::getId, task.getId());
                    upd.eq(RightHandExtractTask::getUserId, userId);
                    upd.eq(RightHandExtractTask::getStatus, TASK_STATUS_PENDING);
                    if (expectedTraceId == null) {
                        upd.isNull(RightHandExtractTask::getBillingTraceId);
                    } else {
                        upd.eq(RightHandExtractTask::getBillingTraceId, expectedTraceId);
                    }
                    upd.set(RightHandExtractTask::getStatus, "FAILED");
                    upd.set(RightHandExtractTask::getErrorMessage, "提交失败")
                            .set(
                                    RightHandExtractTask::getErrorDetailJson,
                                    TaskErrorSnapshot.fromMessage(
                                            Messages.get(
                                                    "error.application_core.rps.service.impl.form_edit_chat_image_service_impl.12")));
                    upd.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
                    failedRows = extractTaskService.getBaseMapper().update(null, upd);
                } catch (Exception updateEx) {
                    log.error(
                            Messages.get(
                                    "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.10",
                                    task.getId(),
                                    expectedTraceId),
                            updateEx);
                }
                if (failedRows > 0) {
                    try {
                        extractBillingService.refundBilling(task.getId(), userId, expectedTraceId);
                    } catch (Exception refundEx) {
                        log.error(
                                Messages.get(
                                        "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.11",
                                        task.getId(),
                                        expectedTraceId),
                                refundEx);
                    }
                }
            }
            if (task != null && task.getId() != null) {
                batchTaskSlotService.releaseForTask(task);
            } else {
                batchTaskSlotService.release(slotReservation);
            }
            if (e instanceof ServiceException) {
                throw (ServiceException) e;
            }
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
        }
    }

    private VideoPromptBillingPlan prepareVideoPromptBillingPlan(
            String direction,
            Long projectId,
            Long episodeId,
            Long userId,
            List<Long> storyboardIds,
            String requestedAgentCode,
            String requestedModelCode,
            Boolean overwrite,
            String continuityMode,
            Long previousStoryboardId) {
        boolean imageDir = DIRECTION_IMAGE.equals(direction);
        boolean gridDir = DIRECTION_GRID.equals(direction);
        boolean imageColumn = imageDir || gridDir;
        if (Objects.isNull(projectId) || Objects.isNull(episodeId) || Objects.isNull(userId)) {
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        if (storyboardIds != null && storyboardIds.size() > 100) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.16"));
        }
        List<Long> uniqueIds = CollectionUtil.isEmpty(storyboardIds)
                ? new ArrayList<>()
                : storyboardIds.stream().filter(Objects::nonNull).distinct().collect(Collectors.toList());
        boolean explicitShots = CollectionUtil.isNotEmpty(uniqueIds);
        boolean overwriteFlag = explicitShots || Boolean.TRUE.equals(overwrite);

        RightHandComicProject project = projectService.selectRightHandComicProjectById(projectId);
        if (Objects.isNull(project)
                || !Objects.equals(userId, project.getUserId())
                || !DEL_FLAG_NORMAL.equals(project.getDelFlag())) {
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.1"));
        }
        cn.tolim.righthand.application.core.projectgenconfig.enums.ProjectGenConfigScene scene = gridDir
                ? cn.tolim.righthand.application.core.projectgenconfig.enums.ProjectGenConfigScene
                        .STORYBOARD_VIDEO_PROMPT_GRID
                : (imageDir
                        ? cn.tolim.righthand.application.core.projectgenconfig.enums.ProjectGenConfigScene
                                .STORYBOARD_VIDEO_PROMPT_IMAGE
                        : cn.tolim.righthand.application.core.projectgenconfig.enums.ProjectGenConfigScene
                                .STORYBOARD_VIDEO_PROMPT);
        cn.tolim.righthand.application.core.projectgenconfig.service.ResolvedSceneConfig resolved =
                projectGenConfigResolver.resolve(
                        projectId, episodeId, userId, scene, requestedAgentCode, requestedModelCode, null, null);
        String agentCode = resolved.getAgentCode();
        String modelCode = resolved.getModelCode();
        RightHandAgent agent = rightHandAgentService.getByAgentCode(agentCode);
        if (Objects.isNull(agent) || StrUtil.isBlank(agent.getPromptContent())) {
            throw new ServiceException(Messages.get(
                    "error.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.2"));
        }
        AiModelConfigVo modelConfig =
                aiModelConfigService.selectForBusiness(modelCode, helper.businessFunctionForAgent(agentCode), null);
        if (Objects.isNull(modelConfig)) {
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.3"));
        }

        List<RightHandStoryboard> storyboardList = explicitShots
                ? loadTargetStoryboards(projectId, episodeId, userId, uniqueIds)
                : loadEpisodeStoryboards(projectId, episodeId, userId);
        if (CollectionUtil.isEmpty(storyboardList)) {
            throw new ServiceException(Messages.get(
                    "error.application_core.rps.assembler.storyboard_video_prompt_continuity_assembler.1"));
        }
        List<RightHandStoryboard> targetList = overwriteFlag
                ? storyboardList
                : storyboardList.stream()
                        .filter(item ->
                                StrUtil.isBlank(imageColumn ? item.getVideoPromptImage() : item.getVideoPrompt()))
                        .collect(Collectors.toList());
        if (CollectionUtil.isEmpty(targetList)) {
            return new VideoPromptBillingPlan(
                    agentCode,
                    modelCode,
                    modelConfig,
                    List.of(),
                    overwriteFlag,
                    false,
                    null,
                    null,
                    BigDecimal.ZERO,
                    true);
        }
        if (targetList.size() > 100) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.16"));
        }

        boolean groupStructure = gridDir || AGENT_CODE_MULTIREF.equals(agentCode);
        if (imageColumn) {
            assertImagePromptReadyForVideoPrompt(targetList);
        }
        for (RightHandStoryboard storyboard : targetList) {
            validateShotForVideoPrompt(storyboard, imageColumn, groupStructure);
        }
        boolean singleSelection = explicitShots && uniqueIds.size() == 1;
        ContinuityContext continuityContext = continuityAssembler.resolve(
                projectId,
                episodeId,
                userId,
                targetList,
                continuityMode,
                previousStoryboardId,
                singleSelection,
                imageColumn);
        int batchInputChars = estimateBatchInputChars(
                direction,
                agentCode,
                modelCode,
                StrUtil.nullToEmpty(project.getVideoStyleType()),
                StrUtil.nullToEmpty(project.getVideoStyleValue()),
                targetList,
                projectId,
                episodeId,
                userId,
                continuityContext);
        int batchOutputChars = ESTIMATED_OUTPUT_CHARS * targetList.size();
        Map<String, Object> billingParams = new HashMap<>();
        billingParams.put("inputChars", batchInputChars);
        billingParams.put("inputTokens", BillingConstants.charsToTokens(batchInputChars));
        billingParams.put("outputTokens", BillingConstants.charsToTokens(batchOutputChars));
        billingParams.put("totalChars", batchInputChars + batchOutputChars);
        helper.applyLlmBillingLimits(billingParams, 1);
        BillingCalcResult result =
                billingAmountCalculator.calculatePreHoldAmount(modelConfig, new BillingInput("TEXT", billingParams));
        BigDecimal preHoldAmount = result != null && result.isMatched() && result.getAmount() != null
                ? result.getAmount()
                : BigDecimal.ZERO;
        return new VideoPromptBillingPlan(
                agentCode,
                modelCode,
                modelConfig,
                List.copyOf(targetList),
                overwriteFlag,
                singleSelection,
                continuityContext,
                result,
                preHoldAmount,
                false);
    }

    private record VideoPromptBillingPlan(
            String agentCode,
            String modelCode,
            AiModelConfigVo modelConfig,
            List<RightHandStoryboard> targetList,
            boolean overwrite,
            boolean singleSelection,
            ContinuityContext continuityContext,
            BillingCalcResult billingResult,
            BigDecimal preHoldAmount,
            boolean noTargets) {}

    private record VideoPromptResumePlan(
            RightHandExtractTask task,
            Map<String, Object> input,
            String direction,
            VideoPromptBillingPlan billingPlan,
            String billingSnapshotJson) {}

    @Override
    public BillingQuoteVO quoteResumeVideoPrompt(Long taskId, Long userId) {
        VideoPromptResumePlan plan = prepareVideoPromptResumePlan(taskId, userId);
        return assembleVideoPromptQuote("TASK_RESUME", plan.billingPlan());
    }

    @SuppressWarnings("unchecked")
    private VideoPromptResumePlan prepareVideoPromptResumePlan(Long taskId, Long userId) {
        RightHandExtractTask task = requireVideoPromptResumeTask(taskId, userId);
        Map<String, Object> input;
        try {
            input = OBJECT_MAPPER.readValue(task.getInputSnapshot(), Map.class);
        } catch (Exception e) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.49"));
        }
        String direction = String.valueOf(input.getOrDefault("direction", DIRECTION_MULTI));
        boolean imageColumn = DIRECTION_IMAGE.equals(direction) || DIRECTION_GRID.equals(direction);
        Object rawStoryboardIds = input.get("storyboardIds");
        List<Long> originalIds = rawStoryboardIds instanceof List<?> rawIds
                ? rawIds.stream()
                        .map(Convert::toLong)
                        .filter(Objects::nonNull)
                        .distinct()
                        .toList()
                : List.of();
        if (originalIds.isEmpty()) {
            throw new ServiceException(Messages.get(
                    "error.application_core.rps.assembler.storyboard_video_prompt_continuity_assembler.1"));
        }
        List<RightHandStoryboard> stored = storyboardService.list(Wrappers.<RightHandStoryboard>lambdaQuery()
                .select(
                        RightHandStoryboard::getId,
                        RightHandStoryboard::getVideoPrompt,
                        RightHandStoryboard::getVideoPromptImage)
                .in(RightHandStoryboard::getId, originalIds)
                .eq(RightHandStoryboard::getProjectId, task.getProjectId())
                .eq(RightHandStoryboard::getEpisodeId, task.getEpisodeId())
                .eq(RightHandStoryboard::getUserId, userId)
                .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL));
        List<Long> remainingIds = restoreSnapshotOrder(stored, originalIds).stream()
                .filter(storyboard ->
                        StrUtil.isBlank(imageColumn ? storyboard.getVideoPromptImage() : storyboard.getVideoPrompt()))
                .map(RightHandStoryboard::getId)
                .toList();
        if (remainingIds.isEmpty()) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.5"));
        }
        boolean gridDirection = DIRECTION_GRID.equals(direction);
        boolean imageDirection = DIRECTION_IMAGE.equals(direction);
        String defaultAgent = gridDirection
                ? DEFAULT_AGENT_CODE_GRID
                : (imageDirection ? DEFAULT_AGENT_CODE_IMAGE : DEFAULT_AGENT_CODE);
        String agentCode =
                StrUtil.blankToDefault(String.valueOf(input.getOrDefault("agentCode", defaultAgent)), defaultAgent);
        String modelCode = StrUtil.blankToDefault(
                String.valueOf(input.getOrDefault("modelCode", task.getModelCode())), task.getModelCode());
        VideoPromptBillingPlan billingPlan = prepareVideoPromptBillingPlan(
                direction,
                task.getProjectId(),
                task.getEpisodeId(),
                userId,
                remainingIds,
                agentCode,
                modelCode,
                Boolean.TRUE,
                Convert.toStr(input.get("continuityMode"), null),
                Convert.toLong(input.get("previousStoryboardId")));
        BillingCalcResult result = billingPlan.billingResult();
        String billingSnapshotJson = null;
        if (result != null && result.getSnapshot() != null) {
            attachUsageWatermark(result.getSnapshot(), extractBillingService.findLatestBillingMediaTaskId(taskId));
            billingSnapshotJson = JSONUtil.toJsonStr(result.getSnapshot());
        }
        return new VideoPromptResumePlan(task, new LinkedHashMap<>(input), direction, billingPlan, billingSnapshotJson);
    }

    private RightHandExtractTask requireVideoPromptResumeTask(Long taskId, Long userId) {
        if (taskId == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.17"));
        }
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (task == null || !DEL_FLAG_NORMAL.equals(task.getDelFlag()) || !Objects.equals(userId, task.getUserId())) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_task_access.1"));
        }
        if (!TASK_TYPE_STORYBOARD_VIDEO_PROMPT_BATCH.equals(task.getTaskType())) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.43"));
        }
        if (!TASK_STATUS_PARTIAL_FAILED.equals(task.getStatus())
                && !TASK_STATUS_FAILED.equals(task.getStatus())
                && !TASK_STATUS_CANCELLED.equals(task.getStatus())) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.50"));
        }
        boolean refundedTerminal = BILLING_STATUS_REFUNDED.equals(task.getBillingStatus());
        if (!BILLING_STATUS_SUCCESS.equals(task.getBillingStatus()) && !refundedTerminal) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.extract_billing_service_impl.1"));
        }
        if (task.getCreateTime() != null
                && System.currentTimeMillis() - task.getCreateTime().getTime() > RESUME_WINDOW_HOURS * 3600_000L) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_video_prompt_service_impl.3"));
        }
        return task;
    }

    private AssetExtractTaskVO findReconnectableTask(Long projectId, Long episodeId, Long userId) {
        RightHandExtractTask latest = extractTaskService
                .list(Wrappers.<RightHandExtractTask>lambdaQuery()
                        .select(
                                RightHandExtractTask::getId,
                                RightHandExtractTask::getStatus,
                                RightHandExtractTask::getTotalCount,
                                RightHandExtractTask::getInputSnapshot,
                                RightHandExtractTask::getResultData)
                        .eq(RightHandExtractTask::getProjectId, projectId)
                        .eq(RightHandExtractTask::getEpisodeId, episodeId)
                        .eq(RightHandExtractTask::getUserId, userId)
                        .eq(RightHandExtractTask::getTaskType, TASK_TYPE_STORYBOARD_VIDEO_PROMPT_BATCH)
                        .eq(RightHandExtractTask::getDelFlag, DEL_FLAG_NORMAL)
                        .orderByDesc(RightHandExtractTask::getId)
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(latest) || StrUtil.isBlank(latest.getStatus())) {
            return null;
        }
        String status = latest.getStatus();
        if (ACTIVE_TASK_STATUS.contains(status)) {
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.14"));
        }
        if (!RECONNECTABLE_STATUS.contains(status)) {
            return null;
        }
        boolean chainTask = hasChainNext(latest.getInputSnapshot());
        if (!chainTask) {
            return null;
        }
        if ((TASK_STATUS_SUCCEEDED.equals(status) || TASK_STATUS_PARTIAL_FAILED.equals(status))
                && (!hasChainChildTaskId(latest.getResultData()) || isChainFailedResult(latest.getResultData()))) {
            AssetExtractTaskVO chainRetry = retryChainAfterPromptsReady(latest);
            if (Objects.nonNull(chainRetry)) {
                return chainRetry;
            }
        }
        log.info(Messages.get(
                "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.12",
                projectId,
                episodeId,
                latest.getId(),
                status));
        return AssetExtractTaskVO.builder()
                .taskId(latest.getId())
                .status(status)
                .totalShots(latest.getTotalCount())
                .build();
    }

    @Override
    public String doStoryboardVideoPromptBatch(Long taskId, Long userId, String dispatchToken) {
        RightHandExtractTask cycleTask = extractTaskService.selectRightHandExtractTaskById(taskId);
        String executionTraceId = cycleTask == null ? null : cycleTask.getBillingTraceId();
        if (StrUtil.isBlank(dispatchToken)
                || StrUtil.isBlank(executionTraceId)
                || !Objects.equals(dispatchToken, executionTraceId)) {
            throw new TextTaskExecutionRejectedException();
        }
        try {
            return doStoryboardVideoPromptBatchInternal(taskId, userId, executionTraceId);
        } catch (RuntimeException e) {
            try {
                extractBillingService.refundBilling(taskId, userId, executionTraceId);
            } catch (Exception refundEx) {
                log.error(
                        Messages.get(
                                "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.13",
                                taskId,
                                executionTraceId),
                        refundEx);
            }
            throw e;
        }
    }

    private String doStoryboardVideoPromptBatchInternal(Long taskId, Long userId, String executionTraceId) {
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (Objects.isNull(task) || StrUtil.isBlank(task.getInputSnapshot())) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_task_access.1"));
        }
        Map<String, Object> input;
        try {
            input = OBJECT_MAPPER.readValue(task.getInputSnapshot(), Map.class);
        } catch (Exception e) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.49"));
        }

        Long projectId = Convert.toLong(input.get("projectId"));
        Long episodeId = Convert.toLong(input.get("episodeId"));
        String direction = String.valueOf(input.getOrDefault("direction", DIRECTION_MULTI));
        boolean imageDir = DIRECTION_IMAGE.equals(direction);
        boolean gridDir = DIRECTION_GRID.equals(direction);
        boolean imageColumn = imageDir || gridDir;
        String defaultAgent =
                gridDir ? DEFAULT_AGENT_CODE_GRID : (imageDir ? DEFAULT_AGENT_CODE_IMAGE : DEFAULT_AGENT_CODE);
        String agentCode =
                StrUtil.blankToDefault(String.valueOf(input.getOrDefault("agentCode", defaultAgent)), defaultAgent);
        String modelCode = String.valueOf(input.getOrDefault("modelCode", task.getModelCode()));
        boolean overwriteFlag = Boolean.TRUE.equals(input.get("overwrite"));
        String continuityMode = Convert.toStr(input.get("continuityMode"), null);
        String projectLockToken = StrUtil.trim(String.valueOf(input.getOrDefault("projectLockToken", "")));

        @SuppressWarnings("unchecked")
        List<Object> rawIds = (List<Object>) input.get("storyboardIds");
        List<Long> storyboardIds = CollectionUtil.isEmpty(rawIds)
                ? new ArrayList<>()
                : rawIds.stream()
                        .map(Convert::toLong)
                        .filter(Objects::nonNull)
                        .distinct()
                        .collect(Collectors.toList());
        if (CollectionUtil.isEmpty(storyboardIds)) {
            throw new ServiceException(Messages.get(
                    "error.application_core.rps.assembler.storyboard_video_prompt_continuity_assembler.1"));
        }

        String systemPrompt = helper.loadPromptByName(agentCode);

        List<RightHandStoryboard> storyboardList = storyboardService.list(Wrappers.<RightHandStoryboard>lambdaQuery()
                .select(
                        RightHandStoryboard::getId,
                        RightHandStoryboard::getProjectId,
                        RightHandStoryboard::getEpisodeId,
                        RightHandStoryboard::getSourceSceneId,
                        RightHandStoryboard::getUserId,
                        RightHandStoryboard::getSortOrder,
                        RightHandStoryboard::getScriptParams,
                        RightHandStoryboard::getImagePrompt,
                        RightHandStoryboard::getVideoPrompt,
                        RightHandStoryboard::getVideoPromptImage,
                        RightHandStoryboard::getDelFlag)
                .in(RightHandStoryboard::getId, storyboardIds)
                .eq(RightHandStoryboard::getProjectId, projectId)
                .eq(RightHandStoryboard::getEpisodeId, episodeId)
                .eq(RightHandStoryboard::getUserId, userId)
                .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL));
        storyboardList = restoreSnapshotOrder(storyboardList, storyboardIds);
        if (CollectionUtil.isEmpty(storyboardList)) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.4"));
        }

        RightHandComicProject project = projectService.selectRightHandComicProjectById(projectId);
        String styleType = project == null ? "" : StrUtil.nullToEmpty(project.getVideoStyleType());
        String styleValue = project == null ? "" : StrUtil.nullToEmpty(project.getVideoStyleValue());

        int total = storyboardList.size();
        int successCount = 0;
        int failCount = 0;
        int skipCount = 0;
        long totalInputChars = 0;
        long totalOutputChars = 0;
        List<Map<String, Object>> successItems = new ArrayList<>();
        List<Map<String, Object>> failedItems = new ArrayList<>();
        String firstFailureMessage = null;
        Map<String, Object> realUsage = null;

        sseManager.sendStepProgress(
                taskId,
                "storyboard_video_prompt",
                10,
                "init",
                Messages.get("error.application_core.rps.service.impl.storyboard_video_prompt_service_impl.8"),
                0,
                total);

        List<RightHandStoryboard> targetList = new ArrayList<>();
        for (RightHandStoryboard sb : storyboardList) {
            if (!overwriteFlag && StrUtil.isNotBlank(imageColumn ? sb.getVideoPromptImage() : sb.getVideoPrompt())) {
                skipCount++;
                successItems.add(Map.of("storyboardId", sb.getId(), "reason", "已有视频提示词，跳过"));
                continue;
            }
            targetList.add(sb);
        }

        if (CollectionUtil.isNotEmpty(targetList) && !assetExtractService.isTaskCancelled(taskId)) {
            ContinuityContext continuityContext =
                    continuityAssembler.restore(continuityMode, input.get("continuityContext"), targetList);
            List<String> referenceAssetNames = loadReferenceableAssetNames(projectId, userId);
            List<String> referenceAudioNames =
                    roleAudioReferenceResolver.loadAvailableReferenceNames(projectId, episodeId, userId);
            Map<Long, StoryboardSceneContext> sceneContexts =
                    storyboardSceneContextAssembler.assemble(targetList, projectId, userId);
            String userContent;
            String unitLabel;
            if (gridDir) {
                userContent = buildBatchLlmInputGroup(
                        styleType,
                        styleValue,
                        targetList,
                        true,
                        referenceAssetNames,
                        referenceAudioNames,
                        sceneContexts);
                unitLabel = UNIT_LABEL_GROUP;
            } else if (imageDir) {
                userContent = buildBatchLlmInputImage(
                        styleType,
                        styleValue,
                        targetList,
                        projectId,
                        episodeId,
                        userId,
                        referenceAssetNames,
                        referenceAudioNames,
                        sceneContexts);
                unitLabel = UNIT_LABEL_SHOT;
            } else if (AGENT_CODE_MULTIREF.equals(agentCode)) {
                userContent = buildBatchLlmInputGroup(
                        styleType,
                        styleValue,
                        targetList,
                        false,
                        referenceAssetNames,
                        referenceAudioNames,
                        sceneContexts);
                unitLabel = UNIT_LABEL_GROUP;
            } else {
                userContent = buildBatchLlmInput(
                        styleType, styleValue, targetList, referenceAssetNames, referenceAudioNames, sceneContexts);
                unitLabel = UNIT_LABEL_SHOT;
            }
            userContent = continuityAssembler.appendContext(userContent, continuityContext);
            userContent = appendBatchOutputContract(userContent, targetList, unitLabel);
            String finalUserContent = userContent;
            String finalUnitLabel = unitLabel;
            totalInputChars = helper.estimateLlmInputChars(systemPrompt, userContent, modelCode);

            String llmRaw = null;
            Long llmMediaTaskId = null;
            try {
                if (!isCurrentExecutionCycle(taskId, executionTraceId)) {
                    throw new TextTaskExecutionRejectedException();
                }
                int outputTokenCap =
                        helper.resolveStructuredOutputTokens(targetList.size(), OUTPUT_TOKENS_PER_STORYBOARD);
                MediaTaskResponse llmResp = batchParentSubmissionGuard.executeManagedTask(
                        taskId,
                        executionTraceId,
                        () -> helper.callLlmStructuredForResponse(
                                systemPrompt,
                                finalUserContent,
                                modelCode,
                                taskId,
                                userId,
                                null,
                                BIZ_TASK_TYPE,
                                "stage=video_prompt,direction=" + direction + ",item=batch",
                                raw -> isReplayVideoOutputValid(
                                        raw, targetList, finalUnitLabel, direction, agentCode, styleType, styleValue),
                                executionTraceId,
                                outputTokenCap,
                                helper.businessFunctionForAgent(agentCode)),
                        TextTaskExecutionRejectedException::new);
                if (llmResp != null) {
                    llmRaw = llmResp.getTextContent();
                    llmMediaTaskId = llmResp.getTaskId();
                }
            } catch (TextTaskExecutionRejectedException e) {
                throw e;
            } catch (Exception e) {
                log.error(
                        Messages.get(
                                "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.14",
                                taskId,
                                e.getMessage()),
                        e);
                firstFailureMessage = StrUtil.sub(
                        StrUtil.blankToDefault(
                                e.getMessage(),
                                Messages.get(
                                        "error.application_core.rps.service.impl.storyboard_video_prompt_service_impl.9")),
                        0,
                        500);
            }
            totalOutputChars = StrUtil.length(StrUtil.nullToEmpty(llmRaw));

            realUsage = aggregateActualTokenUsage(llmMediaTaskId);

            String providerRejectionMessage = providerRejectionMessage(llmRaw);
            List<JsonNode> elems = parseLlmOutputArray(llmRaw);
            StoryboardPromptBatchAligner.AlignmentResult alignment =
                    alignLlmElementsToShots(elems, targetList, unitLabel);
            List<JsonNode> aligned = alignment.valid()
                    ? alignment.elements()
                    : new ArrayList<>(java.util.Collections.nCopies(targetList.size(), null));
            if (!alignment.valid()) {
                log.error(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.15",
                        taskId,
                        alignment.reason(),
                        targetList.size(),
                        elems.size(),
                        StrUtil.length(llmRaw)));
                if (StrUtil.isBlank(firstFailureMessage)) {
                    firstFailureMessage = StrUtil.blankToDefault(providerRejectionMessage, FAILURE_BATCH_CONTRACT);
                }
            }
            List<VideoPromptWrite> promptWrites = new ArrayList<>();
            for (int i = 0; i < targetList.size(); i++) {
                RightHandStoryboard sb = targetList.get(i);
                JsonNode elem = aligned.get(i);
                String prompt =
                        Objects.isNull(elem) ? "" : elem.path(FIELD_PROMPT).asText("");
                prompt = normalizeMultirefGlobalStyle(prompt, direction, agentCode, styleType, styleValue);
                if (StrUtil.isBlank(prompt) || !isVideoPromptFormatValid(prompt, direction, agentCode)) {
                    failCount++;
                    if (StrUtil.isBlank(firstFailureMessage)) {
                        firstFailureMessage = FAILURE_OUTPUT_FORMAT;
                    }
                    failedItems.add(Map.of(
                            "storyboardId",
                            sb.getId(),
                            "errorMessage",
                            StrUtil.blankToDefault(providerRejectionMessage, FAILURE_OUTPUT_FORMAT)));
                    continue;
                }
                prompt = sanitizeVideoPromptReferences(prompt, referenceAssetNames, taskId, sb.getId());
                Map<String, Object> shotParams = parseScriptParams(sb.getScriptParams());
                String dialogueText = Convert.toStr(shotParams.get("台词"), "");
                prompt = roleAudioReferenceResolver.normalizeGeneratedVideoPrompt(
                        prompt, dialogueText, referenceAudioNames);
                int suggestDuration = elem.path(FIELD_DURATION).asInt(0);
                boolean durationRequired =
                        Objects.equals(DIRECTION_MULTI, direction) || Objects.equals(DIRECTION_GRID, direction);
                if (durationRequired && suggestDuration <= 0) {
                    failCount++;
                    if (StrUtil.isBlank(firstFailureMessage)) {
                        firstFailureMessage = FAILURE_OUTPUT_FORMAT;
                    }
                    failedItems.add(Map.of("storyboardId", sb.getId(), "errorMessage", FAILURE_DURATION_MISSING));
                    continue;
                }
                if (!isCurrentExecutionCycle(taskId, executionTraceId)) {
                    throw new TextTaskExecutionRejectedException();
                }
                String mergedParams = null;
                if (suggestDuration > 0) {
                    mergedParams = mergeVideoDurationIntoScriptParams(sb.getScriptParams(), suggestDuration);
                }
                promptWrites.add(new VideoPromptWrite(sb, prompt, mergedParams, i));
            }

            if (!promptWrites.isEmpty()) {
                transactionTemplate.executeWithoutResult(status -> {
                    extractBillingService.assertTextTaskBusinessCommit(taskId, userId, executionTraceId);
                    for (VideoPromptWrite write : promptWrites) {
                        LambdaUpdateWrapper<RightHandStoryboard> upd = Wrappers.lambdaUpdate();
                        upd.eq(RightHandStoryboard::getId, write.storyboard().getId());
                        upd.eq(RightHandStoryboard::getProjectId, projectId);
                        upd.eq(RightHandStoryboard::getEpisodeId, episodeId);
                        upd.eq(RightHandStoryboard::getUserId, userId);
                        upd.eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL);
                        if (imageColumn) {
                            upd.set(RightHandStoryboard::getVideoPromptImage, write.prompt());
                        } else {
                            upd.set(RightHandStoryboard::getVideoPrompt, write.prompt());
                        }
                        if (StrUtil.isNotBlank(write.mergedScriptParams())) {
                            upd.set(RightHandStoryboard::getScriptParams, write.mergedScriptParams());
                        }
                        upd.set(RightHandStoryboard::getUpdateTime, DateUtils.getNowDate());
                        upd.set(RightHandStoryboard::getUpdateBy, String.valueOf(userId));
                        if (!storyboardService.update(upd)) {
                            throw new ServiceException(Messages.get(
                                    "error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.9"));
                        }
                    }
                });
            }
            for (VideoPromptWrite write : promptWrites) {
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.16",
                        taskId,
                        write.storyboard().getId(),
                        write.index() + 1,
                        StoryboardPromptBatchAligner.buildShotKey(
                                write.storyboard().getId()),
                        StrUtil.length(write.prompt())));
                successCount++;
                successItems.add(Map.of(
                        "storyboardId", write.storyboard().getId(), "promptLength", StrUtil.length(write.prompt())));
            }
            sseManager.sendStepProgress(
                    taskId,
                    "generating",
                    98,
                    "batch",
                    Messages.get("error.application_core.rps.service.impl.storyboard_video_prompt_service_impl.10"),
                    skipCount + successCount + failCount,
                    total);
        }

        try {
            Map<String, Object> usageData = extractBillingService.aggregateTokenUsage(taskId);
            if (!Objects.equals(Boolean.TRUE, usageData.get("aggregation_complete"))) {
                log.warn(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.17", taskId));
            } else if (hasBillableUsage(usageData)) {
                extractBillingService.settleBilling(taskId, userId, usageData, executionTraceId);
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.18",
                        taskId,
                        successCount,
                        skipCount,
                        failCount));
            } else {
                extractBillingService.refundBilling(taskId, userId, executionTraceId);
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.19", taskId));
            }
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.20", taskId),
                    e);
        }

        try {
            projectLockGuard.releaseIfMatch(buildLockKey(task.getProjectId(), task.getEpisodeId()), projectLockToken);
        } catch (Exception ignore) {
        }

        if (failCount == total && total > 0) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.21",
                    taskId,
                    firstFailureMessage));
            if (FAILURE_IDENTITY_CONFLICT.equals(firstFailureMessage)
                    || FAILURE_SCENE_CONFLICT.equals(firstFailureMessage)
                    || FAILURE_PROVIDER_REJECTED.equals(firstFailureMessage)) {
                throw TaskErrorPresentation.fromCode(TaskErrorCode.RESULT_FORMAT_INVALID, firstFailureMessage);
            }
            throw TaskErrorPresentation.toServiceException(
                    firstFailureMessage,
                    Messages.get("error.application_core.rps.service.impl.storyboard_video_prompt_service_impl.11"));
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalCount", total);
        result.put("successCount", successCount);
        result.put("skipCount", skipCount);
        result.put("failCount", failCount);
        result.put("successItems", successItems);
        result.put("failedItems", failedItems);
        try {
            return OBJECT_MAPPER.writeValueAsString(result);
        } catch (Exception e) {
            return "{}";
        }
    }

    @Override
    public AssetExtractTaskVO resumeVideoPrompt(Long taskId, Long userId) {
        if (Objects.isNull(taskId)) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.17"));
        }
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (Objects.isNull(task) || !DEL_FLAG_NORMAL.equals(task.getDelFlag())) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_task_access.1"));
        }
        if (!Objects.equals(userId, task.getUserId())) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_task_access.1"));
        }
        if (!TASK_TYPE_STORYBOARD_VIDEO_PROMPT_BATCH.equals(task.getTaskType())) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.43"));
        }
        if (isActiveTaskStatus(task.getStatus())) {
            return AssetExtractTaskVO.builder()
                    .taskId(taskId)
                    .status(task.getStatus())
                    .totalShots(task.getTotalCount())
                    .build();
        }
        if (!TASK_STATUS_PARTIAL_FAILED.equals(task.getStatus())
                && !TASK_STATUS_FAILED.equals(task.getStatus())
                && !TASK_STATUS_CANCELLED.equals(task.getStatus())) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.50"));
        }
        VideoPromptResumePlan preparedResume = prepareVideoPromptResumePlan(taskId, userId);
        String originalStatus = task.getStatus();
        boolean refundedTerminal = (TASK_STATUS_PARTIAL_FAILED.equals(task.getStatus())
                        || TASK_STATUS_CANCELLED.equals(task.getStatus())
                        || TASK_STATUS_FAILED.equals(task.getStatus()))
                && BILLING_STATUS_REFUNDED.equals(task.getBillingStatus());
        if (!BILLING_STATUS_SUCCESS.equals(task.getBillingStatus()) && !refundedTerminal) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.22",
                    taskId,
                    task.getBillingStatus()));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.extract_billing_service_impl.1"));
        }
        if (Objects.nonNull(task.getCreateTime())) {
            long ageHours = (System.currentTimeMillis() - task.getCreateTime().getTime()) / 3600_000L;
            if (ageHours > RESUME_WINDOW_HOURS) {
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.storyboard_video_prompt_service_impl.3"));
            }
        }

        String resumeLockKey = "storyboard:video_prompt:resume:lock:" + taskId;
        String resumeLockToken = IdUtil.fastSimpleUUID();
        Boolean resumeLocked = redisCache
                .redisTemplate
                .opsForValue()
                .setIfAbsent(resumeLockKey, resumeLockToken, 30L * 60L, TimeUnit.SECONDS);
        if (resumeLocked == null || !resumeLocked) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.8"));
        }

        try {
            String projectLockKey = buildLockKey(task.getProjectId(), task.getEpisodeId());
            ProjectGenerateLockGuard.AcquireResult resumeProjectLockResult = projectLockGuard.tryAcquireWithStaleClean(
                    projectLockKey,
                    30L * 60L,
                    TASK_TYPE_STORYBOARD_VIDEO_PROMPT_BATCH,
                    task.getProjectId(),
                    task.getEpisodeId());
            if (!resumeProjectLockResult.isAcquired()) {
                throw new ServiceException(Messages.get(
                        "error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.10"));
            }

            Map<String, Object> input;
            try {
                input = OBJECT_MAPPER.readValue(task.getInputSnapshot(), Map.class);
            } catch (Exception e) {
                projectLockGuard.releaseIfMatch(projectLockKey, resumeProjectLockResult.getToken());
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.49"));
            }

            String direction = String.valueOf(input.getOrDefault("direction", DIRECTION_MULTI));
            boolean imageDir = DIRECTION_IMAGE.equals(direction);
            boolean gridDir = DIRECTION_GRID.equals(direction);
            boolean imageColumn = imageDir || gridDir;
            String resumeAgentCode = String.valueOf(input.getOrDefault(
                    "agentCode",
                    gridDir ? DEFAULT_AGENT_CODE_GRID : (imageDir ? DEFAULT_AGENT_CODE_IMAGE : DEFAULT_AGENT_CODE)));
            boolean groupStructure = gridDir || AGENT_CODE_MULTIREF.equals(resumeAgentCode);
            String modelCode = StrUtil.blankToDefault(
                    String.valueOf(input.getOrDefault("modelCode", task.getModelCode())), task.getModelCode());
            String continuityMode = Convert.toStr(input.get("continuityMode"), null);
            Long previousStoryboardId = Convert.toLong(input.get("previousStoryboardId"));
            boolean continuitySingleSelection = Boolean.TRUE.equals(input.get("continuitySingleSelection"));
            @SuppressWarnings("unchecked")
            List<Object> rawIds = (List<Object>) input.get("storyboardIds");
            List<Long> originalIds = CollectionUtil.isEmpty(rawIds)
                    ? new ArrayList<>()
                    : rawIds.stream()
                            .map(Convert::toLong)
                            .filter(Objects::nonNull)
                            .distinct()
                            .collect(Collectors.toList());
            if (CollectionUtil.isEmpty(originalIds)) {
                projectLockGuard.releaseIfMatch(projectLockKey, resumeProjectLockResult.getToken());
                throw new ServiceException(Messages.get(
                        "error.application_core.rps.assembler.storyboard_video_prompt_continuity_assembler.1"));
            }

            List<RightHandStoryboard> loadedStoryboards =
                    storyboardService.list(Wrappers.<RightHandStoryboard>lambdaQuery()
                            .select(
                                    RightHandStoryboard::getId, RightHandStoryboard::getScriptParams,
                                    RightHandStoryboard::getImagePrompt, RightHandStoryboard::getVideoPrompt,
                                    RightHandStoryboard::getVideoPromptImage, RightHandStoryboard::getDelFlag)
                            .in(RightHandStoryboard::getId, originalIds)
                            .eq(RightHandStoryboard::getProjectId, task.getProjectId())
                            .eq(RightHandStoryboard::getEpisodeId, task.getEpisodeId())
                            .eq(RightHandStoryboard::getUserId, userId)
                            .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL));
            List<RightHandStoryboard> remaining = restoreSnapshotOrder(loadedStoryboards, originalIds).stream()
                    .filter(s -> StrUtil.isBlank(imageColumn ? s.getVideoPromptImage() : s.getVideoPrompt()))
                    .collect(Collectors.toList());
            if (CollectionUtil.isEmpty(remaining)) {
                try {
                    AssetExtractTaskVO chainRetry = retryChainAfterPromptsReady(task);
                    if (Objects.nonNull(chainRetry)) {
                        return chainRetry;
                    }
                    throw new ServiceException(Messages.get(
                            "error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.5"));
                } finally {
                    projectLockGuard.releaseIfMatch(projectLockKey, resumeProjectLockResult.getToken());
                }
            }

            try {
                for (RightHandStoryboard sb : remaining) {
                    validateShotForVideoPrompt(sb, imageColumn, groupStructure);
                }
            } catch (ServiceException ve) {
                projectLockGuard.releaseIfMatch(projectLockKey, resumeProjectLockResult.getToken());
                throw ve;
            }

            ContinuityContext continuityContext;
            try {
                continuityContext = continuityAssembler.resolve(
                        task.getProjectId(),
                        task.getEpisodeId(),
                        userId,
                        remaining,
                        continuityMode,
                        previousStoryboardId,
                        continuitySingleSelection,
                        imageColumn);
            } catch (ServiceException ve) {
                projectLockGuard.releaseIfMatch(projectLockKey, resumeProjectLockResult.getToken());
                throw ve;
            }

            AiModelConfigVo modelConfig = aiModelConfigService.selectForBusiness(
                    modelCode, helper.businessFunctionForAgent(resumeAgentCode), null);
            if (Objects.isNull(modelConfig)) {
                projectLockGuard.releaseIfMatch(projectLockKey, resumeProjectLockResult.getToken());
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.model.canvas_model_library_service.2"));
            }
            RightHandComicProject project = projectService.selectRightHandComicProjectById(task.getProjectId());
            String styleType = Objects.isNull(project) ? "" : StrUtil.nullToEmpty(project.getVideoStyleType());
            String styleValue = Objects.isNull(project) ? "" : StrUtil.nullToEmpty(project.getVideoStyleValue());
            int batchInputChars = estimateBatchInputChars(
                    direction,
                    resumeAgentCode,
                    modelCode,
                    styleType,
                    styleValue,
                    remaining,
                    task.getProjectId(),
                    task.getEpisodeId(),
                    userId,
                    continuityContext);
            int batchOutputChars = ESTIMATED_OUTPUT_CHARS * remaining.size();
            Map<String, Object> billingParams = new HashMap<>();
            billingParams.put("inputChars", batchInputChars);
            billingParams.put("inputTokens", BillingConstants.charsToTokens(batchInputChars));
            billingParams.put("outputTokens", BillingConstants.charsToTokens(batchOutputChars));
            billingParams.put("totalChars", batchInputChars + batchOutputChars);
            helper.applyLlmBillingLimits(billingParams, 1);
            BillingInput billingInput = new BillingInput("TEXT", billingParams);
            BillingCalcResult calc = billingAmountCalculator.calculatePreHoldAmount(modelConfig, billingInput);
            BigDecimal totalRetryFrozen =
                    (calc != null && calc.isMatched() && calc.getAmount() != null) ? calc.getAmount() : BigDecimal.ZERO;
            String resumeSnapshotJson = null;
            if (calc != null && calc.getSnapshot() != null) {
                attachUsageWatermark(calc.getSnapshot(), extractBillingService.findLatestBillingMediaTaskId(taskId));
                try {
                    resumeSnapshotJson = JSONUtil.toJsonStr(calc.getSnapshot());
                } catch (Exception ignore) {
                }
            }

            List<Long> remainingIds =
                    remaining.stream().map(RightHandStoryboard::getId).collect(Collectors.toList());
            Map<String, Object> resumeInput = new LinkedHashMap<>(input);
            resumeInput.put("storyboardIds", remainingIds);
            resumeInput.put("overwrite", Boolean.TRUE);
            resumeInput.put("modelCode", modelCode);
            resumeInput.put("projectLockToken", resumeProjectLockResult.getToken());
            if (continuityContext.enabled()) {
                resumeInput.put("continuityContext", continuityContext);
            }
            String resumeInputJson;
            try {
                resumeInputJson = OBJECT_MAPPER.writeValueAsString(resumeInput);
                assertContinuitySnapshotCapacity(
                        resumeInputJson, continuityContext.enabled(), task.getProjectId(), task.getEpisodeId());
            } catch (ServiceException e) {
                projectLockGuard.releaseIfMatch(projectLockKey, resumeProjectLockResult.getToken());
                throw e;
            } catch (Exception e) {
                log.error(
                        Messages.get(
                                "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.23",
                                taskId),
                        e);
                projectLockGuard.releaseIfMatch(projectLockKey, resumeProjectLockResult.getToken());
                throw new ServiceException(Messages.get(
                        "error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.11"));
            }

            BigDecimal retryFrozenAmount = preparedResume.billingPlan().preHoldAmount();
            String retryBillingSnapshotJson = preparedResume.billingSnapshotJson();
            String dispatchMode = dualModeTaskDispatcher.resolveDispatchMode();
            try {
                taskQueueService.executeWithTaskDispatchLock(taskId, () -> {
                    taskQueueService.clearCancelRequested(taskId, task.getBillingTraceId());
                    assetExtractService.clearCancelFlag(taskId, task.getBillingTraceId());

                    ResumeBillingContext billingContext = null;
                    try {
                        billingContext = extractBillingService.rearmBillingForResume(
                                taskId,
                                userId,
                                retryFrozenAmount,
                                retryBillingSnapshotJson,
                                originalStatus,
                                new ResumeTaskMutation(true, null, true, resumeInputJson, true, remaining.size()),
                                dispatchMode);
                        taskQueueService.assertTaskDispatchLockHeld(taskId);
                        billingContext = extractBillingService.markResumeBillingDispatchIntent(taskId, billingContext);
                        taskQueueService.assertTaskDispatchLockHeld(taskId);
                        sendMqMessageNow(
                                taskId,
                                task.getProjectId(),
                                task.getEpisodeId(),
                                userId,
                                modelCode,
                                dispatchMode,
                                billingContext.resumeTraceId());
                        return Boolean.TRUE;
                    } catch (RuntimeException submitEx) {
                        if (billingContext != null) {
                            rollbackVideoPromptResumeSubmission(taskId, userId, billingContext);
                        }
                        throw submitEx;
                    }
                });
            } catch (RuntimeException submitEx) {
                projectLockGuard.releaseIfMatch(projectLockKey, resumeProjectLockResult.getToken());
                log.error(
                        Messages.get(
                                "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.24",
                                taskId),
                        submitEx);
                throw (submitEx instanceof ServiceException)
                        ? submitEx
                        : new ServiceException(Messages.get(
                                "error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.11"));
            }

            return AssetExtractTaskVO.builder()
                    .taskId(taskId)
                    .status(TASK_STATUS_PENDING)
                    .totalShots(remaining.size())
                    .build();
        } catch (RuntimeException e) {
            if (e instanceof ServiceException) {
                throw e;
            }
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.11"));
        } finally {
            projectLockGuard.releaseIfMatch(resumeLockKey, resumeLockToken);
        }
    }

    private void attachUsageWatermark(BillingSnapshot snapshot, long usageStartMediaTaskId) {
        if (snapshot == null) {
            return;
        }
        Map<String, Object> requestParams = snapshot.getRequestParams() == null
                ? new LinkedHashMap<>()
                : new LinkedHashMap<>(snapshot.getRequestParams());
        requestParams.put("usageStartMediaTaskId", Math.max(0L, usageStartMediaTaskId));
        snapshot.setRequestParams(requestParams);
    }

    private boolean hasBillableUsage(Map<String, Object> usageData) {
        return usageCount(usageData.get("billable_call_count")) > 0
                || usageCount(usageData.get("successful_call_count")) > 0
                || usageCount(usageData.get("usage_call_count")) > 0;
    }

    private int usageCount(Object value) {
        return value instanceof Number number ? Math.max(0, number.intValue()) : 0;
    }

    private boolean isCurrentExecutionCycle(Long taskId, String executionTraceId) {
        if (Objects.isNull(taskId) || StrUtil.isBlank(executionTraceId)) {
            return false;
        }
        return Objects.nonNull(extractTaskService
                .list(Wrappers.<RightHandExtractTask>lambdaQuery()
                        .select(RightHandExtractTask::getId)
                        .eq(RightHandExtractTask::getId, taskId)
                        .in(RightHandExtractTask::getStatus, TASK_STATUS_PROCESSING, TASK_STATUS_FINALIZING)
                        .eq(RightHandExtractTask::getBillingStatus, BILLING_STATUS_FROZEN)
                        .eq(RightHandExtractTask::getBillingTraceId, executionTraceId)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null));
    }

    private boolean isActiveTaskStatus(String status) {
        return TASK_STATUS_PENDING.equals(status)
                || TASK_STATUS_QUEUED.equals(status)
                || TASK_STATUS_PROCESSING.equals(status);
    }

    private AssetExtractTaskVO retryChainAfterPromptsReady(RightHandExtractTask task) {
        if (!hasChainNext(task.getInputSnapshot())
                || (hasChainChildTaskId(task.getResultData()) && !isChainFailedResult(task.getResultData()))) {
            return null;
        }
        ChainTriggerResult chain = storyboardStepChainService.onPromptBatchTerminal(
                task.getId(), TASK_TYPE_STORYBOARD_VIDEO_PROMPT_BATCH, TASK_STATUS_SUCCEEDED);
        if (Objects.isNull(chain) || chain.isChainFailed() || CollectionUtil.isEmpty(chain.getChildTaskIds())) {
            ChainTriggerResult failed = Objects.isNull(chain)
                    ? ChainTriggerResult.failed(Messages.get(
                            "error.application_core.rps.service.impl.form_edit_chat_image_service_impl.12"))
                    : chain;
            String resultJson = appendChainFailure(task.getResultData(), failed);
            List<Long> chainChildTaskIds = chainChildTaskIdsFromResult(resultJson);
            updatePromptChainTerminal(
                    task.getId(),
                    task.getBillingTraceId(),
                    TASK_STATUS_PARTIAL_FAILED,
                    resultJson,
                    chainMessage(
                            failed,
                            Messages.get(
                                    "error.application_core.rps.service.impl.form_edit_chat_image_service_impl.12")));
            sendPartialFailedSafely(
                    task.getId(),
                    resultJson,
                    chainMessage(
                            failed,
                            Messages.get(
                                    "error.application_core.rps.service.impl.form_edit_chat_image_service_impl.12")),
                    chainChildTaskIds,
                    failed.getChildTaskType());
            throw new ServiceException(chainMessage(
                    failed,
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.12")));
        }

        String resultJson = appendChainSuccess(task.getResultData(), chain);
        List<Long> chainChildTaskIds = chainChildTaskIdsFromResult(resultJson);
        String nextStatus = hasPromptFailedItems(resultJson) ? TASK_STATUS_PARTIAL_FAILED : TASK_STATUS_SUCCEEDED;
        updatePromptChainTerminal(task.getId(), task.getBillingTraceId(), nextStatus, resultJson, null);
        if (TASK_STATUS_SUCCEEDED.equals(nextStatus)) {
            sendCompleteSafely(task.getId(), resultJson, chainChildTaskIds, chain.getChildTaskType());
        } else {
            sendPartialFailedSafely(
                    task.getId(),
                    resultJson,
                    Messages.get("error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.21"),
                    chainChildTaskIds,
                    chain.getChildTaskType());
        }
        log.info(Messages.get(
                "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.25",
                task.getId(),
                chain.getChildTaskId(),
                chain.getChildTaskType()));
        return AssetExtractTaskVO.builder()
                .taskId(task.getId())
                .status(nextStatus)
                .totalShots(task.getTotalCount())
                .resultData(resultJson)
                .chainChildTaskId(firstChainChildTaskId(chainChildTaskIds))
                .chainChildTaskIds(chainChildTaskIds)
                .chainChildTaskType(chain.getChildTaskType())
                .build();
    }

    private boolean hasChainNext(String inputSnapshot) {
        if (StrUtil.isBlank(inputSnapshot)) {
            return false;
        }
        try {
            JsonNode chainNode = OBJECT_MAPPER.readTree(inputSnapshot).path("chainNext");
            return !chainNode.isMissingNode() && !chainNode.isNull() && !chainNode.isEmpty();
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.26", e.getMessage()));
            return false;
        }
    }

    private boolean hasChainChildTaskId(String resultData) {
        Map<String, Object> result = parseResultMap(resultData);
        Object listVal = result.get("chainChildTaskIds");
        if (listVal instanceof List<?> list) {
            return CollectionUtil.isNotEmpty(list);
        }
        Object val = result.get("chainChildTaskId");
        if (val instanceof Number n) {
            return n.longValue() > 0L;
        }
        if (val != null) {
            try {
                return Long.parseLong(String.valueOf(val)) > 0L;
            } catch (Exception ignore) {
                return false;
            }
        }
        return false;
    }

    private boolean isChainFailedResult(String resultData) {
        Map<String, Object> result = parseResultMap(resultData);
        Object val = result.get("chainFailed");
        return Boolean.TRUE.equals(val) || "true".equalsIgnoreCase(String.valueOf(val));
    }

    private boolean hasPromptFailedItems(String resultData) {
        Map<String, Object> result = parseResultMap(resultData);
        int total = numberValue(result.get("totalCount"));
        int success = numberValue(result.get("successCount"));
        int skip = numberValue(result.get("skipCount"));
        return total > 0 && success + skip < total;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseResultMap(String resultData) {
        if (StrUtil.isBlank(resultData)) {
            return new LinkedHashMap<>();
        }
        try {
            return OBJECT_MAPPER.readValue(resultData, Map.class);
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.27", e.getMessage()));
            return new LinkedHashMap<>();
        }
    }

    private int numberValue(Object value) {
        return value instanceof Number n ? n.intValue() : 0;
    }

    private String appendChainSuccess(String resultData, ChainTriggerResult chain) {
        Map<String, Object> result = parseResultMap(resultData);
        List<Long> chainChildTaskIds = mergeChainChildTaskIds(result, chain);
        result.remove("chainFailed");
        result.remove("chainMessage");
        if (CollectionUtil.isNotEmpty(chainChildTaskIds)) {
            result.put("chainChildTaskId", chainChildTaskIds.get(0));
            result.put("chainChildTaskIds", chainChildTaskIds);
        }
        result.put("chainChildTaskType", chain.getChildTaskType());
        try {
            return OBJECT_MAPPER.writeValueAsString(result);
        } catch (Exception e) {
            return resultData;
        }
    }

    private String appendChainFailure(String resultData, ChainTriggerResult chain) {
        Map<String, Object> result = parseResultMap(resultData);
        result.put("chainFailed", true);
        result.put(
                "chainMessage",
                chainMessage(
                        chain,
                        Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.12")));
        if (StrUtil.isNotBlank(chain.getChildTaskType())) {
            result.put("chainChildTaskType", chain.getChildTaskType());
        }
        List<Long> chainChildTaskIds = mergeChainChildTaskIds(result, chain);
        if (CollectionUtil.isNotEmpty(chainChildTaskIds)) {
            result.put("chainChildTaskId", chainChildTaskIds.get(0));
            result.put("chainChildTaskIds", chainChildTaskIds);
        }
        try {
            return OBJECT_MAPPER.writeValueAsString(result);
        } catch (Exception e) {
            return resultData;
        }
    }

    private List<Long> mergeChainChildTaskIds(Map<String, Object> result, ChainTriggerResult chain) {
        List<Long> merged = new ArrayList<>();
        addChainChildTaskIds(merged, result.get("chainChildTaskIds"));
        addChainChildTaskId(merged, result.get("chainChildTaskId"));
        if (Objects.nonNull(chain)) {
            addChainChildTaskIds(merged, chain.getChildTaskIds());
            addChainChildTaskId(merged, chain.getChildTaskId());
        }
        return merged;
    }

    private List<Long> chainChildTaskIdsFromResult(String resultData) {
        return mergeChainChildTaskIds(parseResultMap(resultData), null);
    }

    private Long firstChainChildTaskId(List<Long> taskIds) {
        return CollectionUtil.isEmpty(taskIds) ? null : taskIds.get(0);
    }

    private void addChainChildTaskIds(List<Long> target, Object value) {
        if (value instanceof List<?> values) {
            for (Object item : values) {
                addChainChildTaskId(target, item);
            }
        }
    }

    private void addChainChildTaskId(List<Long> target, Object value) {
        if (Objects.isNull(value)) {
            return;
        }
        Long taskId = null;
        if (value instanceof Number n) {
            taskId = n.longValue();
        } else if (StrUtil.isNotBlank(String.valueOf(value))) {
            try {
                taskId = Long.parseLong(String.valueOf(value));
            } catch (Exception ignore) {
                return;
            }
        }
        if (Objects.nonNull(taskId) && taskId > 0L && !target.contains(taskId)) {
            target.add(taskId);
        }
    }

    private String chainMessage(ChainTriggerResult chain, String fallback) {
        return Objects.nonNull(chain) ? StrUtil.blankToDefault(chain.getMessage(), fallback) : fallback;
    }

    private void updatePromptChainTerminal(
            Long taskId, String expectedTraceId, String status, String resultJson, String errorMessage) {
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.eq(RightHandExtractTask::getBillingTraceId, expectedTraceId);
        update.set(RightHandExtractTask::getStatus, status);
        update.set(RightHandExtractTask::getResultData, resultJson);
        update.set(RightHandExtractTask::getErrorMessage, errorMessage)
                .set(RightHandExtractTask::getErrorDetailJson, TaskErrorSnapshot.fromMessage(errorMessage));
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        if (!extractTaskService.update(update)) {
            throw new TextTaskExecutionRejectedException();
        }
    }

    private void sendCompleteSafely(
            Long taskId, String resultJson, List<Long> chainChildTaskIds, String chainChildTaskType) {
        try {
            sseManager.sendComplete(
                    taskId, OBJECT_MAPPER.readValue(resultJson, Map.class), chainChildTaskIds, chainChildTaskType);
        } catch (Exception e) {
            sseManager.sendComplete(taskId, resultJson, chainChildTaskIds, chainChildTaskType);
        }
    }

    private void sendPartialFailedSafely(
            Long taskId, String resultJson, String message, List<Long> chainChildTaskIds, String chainChildTaskType) {
        try {
            sseManager.sendPartialFailed(
                    taskId,
                    OBJECT_MAPPER.readValue(resultJson, Map.class),
                    message,
                    chainChildTaskIds,
                    chainChildTaskType);
        } catch (Exception e) {
            sseManager.sendPartialFailed(taskId, resultJson, message, chainChildTaskIds, chainChildTaskType);
        }
    }

    private void rollbackVideoPromptResumeSubmission(Long taskId, Long userId, ResumeBillingContext billingContext) {
        if (!extractBillingService.requestResumeBillingRollback(taskId, userId, billingContext)) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.28", taskId));
            return;
        }
        taskQueueService.releaseSlots(taskId, billingContext.resumeTraceId());
        try {
            extractBillingService.rollbackResumeBilling(taskId, userId, billingContext);
        } catch (Exception rollbackEx) {
            log.error(
                    Messages.get(
                            "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.29", taskId),
                    rollbackEx);
        }
        taskQueueService.clearCancelRequested(taskId, billingContext.resumeTraceId());
        assetExtractService.clearCancelFlag(taskId, billingContext.resumeTraceId());
    }

    private String buildLockKey(Long projectId, Long episodeId) {
        return "storyboard:video_prompt:lock:" + projectId + ":" + episodeId;
    }

    private void assertModelInFuncPool(String modelCode, Long modelId, String funcCode) {
        List<AiModelVO> pool = aiModelBusinessService.listAvailableModelsByFuncCode(funcCode);
        if (CollectionUtil.isEmpty(pool)) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.30",
                    funcCode,
                    modelCode));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.2"));
        }
        boolean inPool = pool.stream().anyMatch(m -> Objects.equals(modelId, m.getId()));
        if (!inPool) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.31",
                    funcCode,
                    modelCode,
                    pool.size()));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.3"));
        }
    }

    private String firstModelInPool(String funcCode) {
        List<AiModelVO> pool = aiModelBusinessService.listAvailableModelsByFuncCode(funcCode);
        if (CollectionUtil.isEmpty(pool)) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.32", funcCode));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.2"));
        }
        return pool.get(0).getModelCode();
    }

    private Map<String, Object> aggregateActualTokenUsage(Long mediaTaskId) {
        if (Objects.isNull(mediaTaskId)) {
            return new HashMap<>();
        }
        RightHandMediaTask mt = rightHandMediaTaskMapper
                .selectList(Wrappers.<RightHandMediaTask>lambdaQuery()
                        .select(RightHandMediaTask::getId, RightHandMediaTask::getBillingSnapshotJson)
                        .eq(RightHandMediaTask::getId, mediaTaskId)
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        Map<String, Object> usage = new HashMap<>();
        if (Objects.isNull(mt) || StrUtil.isBlank(mt.getBillingSnapshotJson())) {
            return usage;
        }
        try {
            BillingSnapshot snapshot = JSONUtil.toBean(mt.getBillingSnapshotJson(), BillingSnapshot.class);
            int inputTokens = snapshot.getActualInputTokens() == null ? 0 : snapshot.getActualInputTokens();
            int outputTokens = snapshot.getActualOutputTokens() == null ? 0 : snapshot.getActualOutputTokens();
            if (inputTokens > 0 || outputTokens > 0) {
                usage.put("input_tokens", inputTokens);
                usage.put("output_tokens", outputTokens);
            }
        } catch (Exception e) {
            log.warn(
                    Messages.get(
                            "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.33",
                            mediaTaskId),
                    e);
        }
        return usage;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseScriptParams(String scriptParams) {
        if (StrUtil.isBlank(scriptParams)) {
            return new LinkedHashMap<>();
        }
        try {
            return OBJECT_MAPPER.readValue(scriptParams, Map.class);
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }

    private String mergeVideoDurationIntoScriptParams(String scriptParamsJson, int durationSeconds) {
        try {
            Map<String, Object> params = parseScriptParams(scriptParamsJson);
            params.put("视频时长建议秒", durationSeconds);
            return OBJECT_MAPPER.writeValueAsString(params);
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.34", e.getMessage()));
            return null;
        }
    }

    private List<RightHandStoryboard> loadTargetStoryboards(
            Long projectId, Long episodeId, Long userId, List<Long> ids) {
        if (CollectionUtil.isEmpty(ids)) {
            return new ArrayList<>();
        }
        List<RightHandStoryboard> matched = storyboardService.list(Wrappers.<RightHandStoryboard>lambdaQuery()
                .select(
                        RightHandStoryboard::getId,
                        RightHandStoryboard::getProjectId,
                        RightHandStoryboard::getEpisodeId,
                        RightHandStoryboard::getSourceSceneId,
                        RightHandStoryboard::getUserId,
                        RightHandStoryboard::getSortOrder,
                        RightHandStoryboard::getScriptParams,
                        RightHandStoryboard::getImagePrompt,
                        RightHandStoryboard::getVideoPrompt,
                        RightHandStoryboard::getVideoPromptImage,
                        RightHandStoryboard::getDelFlag)
                .in(RightHandStoryboard::getId, ids)
                .eq(RightHandStoryboard::getProjectId, projectId)
                .eq(RightHandStoryboard::getEpisodeId, episodeId)
                .eq(RightHandStoryboard::getUserId, userId)
                .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL)
                .orderByAsc(RightHandStoryboard::getSortOrder)
                .orderByAsc(RightHandStoryboard::getId));
        if (matched.size() != ids.size()) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.12"));
        }
        return matched;
    }

    private List<RightHandStoryboard> loadEpisodeStoryboards(Long projectId, Long episodeId, Long userId) {
        return storyboardService.list(Wrappers.<RightHandStoryboard>lambdaQuery()
                .select(
                        RightHandStoryboard::getId,
                        RightHandStoryboard::getProjectId,
                        RightHandStoryboard::getEpisodeId,
                        RightHandStoryboard::getSourceSceneId,
                        RightHandStoryboard::getUserId,
                        RightHandStoryboard::getSortOrder,
                        RightHandStoryboard::getScriptParams,
                        RightHandStoryboard::getImagePrompt,
                        RightHandStoryboard::getVideoPrompt,
                        RightHandStoryboard::getVideoPromptImage,
                        RightHandStoryboard::getDelFlag)
                .eq(RightHandStoryboard::getProjectId, projectId)
                .eq(RightHandStoryboard::getEpisodeId, episodeId)
                .eq(RightHandStoryboard::getUserId, userId)
                .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL)
                .orderByAsc(RightHandStoryboard::getSortOrder)
                .orderByAsc(RightHandStoryboard::getId));
    }

    private List<RightHandStoryboard> restoreSnapshotOrder(List<RightHandStoryboard> loaded, List<Long> snapshotIds) {
        if (CollectionUtil.isEmpty(loaded)
                || CollectionUtil.isEmpty(snapshotIds)
                || loaded.size() != snapshotIds.size()) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.35",
                    CollectionUtil.isEmpty(snapshotIds) ? 0 : snapshotIds.size(),
                    CollectionUtil.isEmpty(loaded) ? 0 : loaded.size()));
            throw new ServiceException(Messages.get(
                    "error.application_core.rps.assembler.storyboard_video_prompt_continuity_assembler.2"));
        }
        Map<Long, RightHandStoryboard> byId = loaded.stream()
                .collect(Collectors.toMap(
                        RightHandStoryboard::getId,
                        storyboard -> storyboard,
                        (first, duplicate) -> first,
                        LinkedHashMap::new));
        List<RightHandStoryboard> ordered = new ArrayList<>(snapshotIds.size());
        for (Long storyboardId : snapshotIds) {
            RightHandStoryboard storyboard = byId.get(storyboardId);
            if (Objects.isNull(storyboard)) {
                log.error(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.36", storyboardId));
                throw new ServiceException(Messages.get(
                        "error.application_core.rps.assembler.storyboard_video_prompt_continuity_assembler.2"));
            }
            ordered.add(storyboard);
        }
        return ordered;
    }

    private void assertContinuitySnapshotCapacity(
            String inputSnapshot, boolean continuityEnabled, Long projectId, Long episodeId) {
        if (!continuityEnabled) {
            return;
        }
        int snapshotBytes = StrUtil.nullToEmpty(inputSnapshot).getBytes(StandardCharsets.UTF_8).length;
        if (snapshotBytes > INPUT_SNAPSHOT_MAX_BYTES) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.37",
                    projectId,
                    episodeId,
                    snapshotBytes,
                    INPUT_SNAPSHOT_MAX_BYTES));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_video_prompt_service_impl.4"));
        }
    }

    private void validateShotForVideoPrompt(RightHandStoryboard sb, boolean needImagePrompt, boolean groupStructure) {
        Map<String, Object> shot = parseScriptParams(sb.getScriptParams());
        if (shot.isEmpty()) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.38", sb.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_video_prompt_service_impl.5"));
        }
        String pictureKey = groupStructure ? "画面说明" : "画面描述";
        if (StrUtil.isBlank(Convert.toStr(shot.get(pictureKey)))) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.39",
                    pictureKey,
                    sb.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_video_prompt_service_impl.6"));
        }
        if (needImagePrompt && StrUtil.isBlank(sb.getImagePrompt())) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.40", sb.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_video_prompt_service_impl.7"));
        }
    }

    private void assertImagePromptReadyForVideoPrompt(List<RightHandStoryboard> storyboards) {
        List<String> missingLabels = storyboards.stream()
                .filter(storyboard -> StrUtil.isBlank(storyboard.getImagePrompt()))
                .limit(MISSING_STORYBOARD_LABEL_LIMIT + 1L)
                .map(this::storyboardLabel)
                .collect(Collectors.toList());
        if (CollectionUtil.isEmpty(missingLabels)) {
            return;
        }
        boolean truncated = missingLabels.size() > MISSING_STORYBOARD_LABEL_LIMIT;
        List<String> shownLabels = truncated ? missingLabels.subList(0, MISSING_STORYBOARD_LABEL_LIMIT) : missingLabels;
        String message = String.join("、", shownLabels) + (truncated ? "等" : "") + "图脚本为空";
        log.info(
                Messages.get("log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.41", message));
        throw new ServiceException(message);
    }

    private String storyboardLabel(RightHandStoryboard storyboard) {
        if (Objects.nonNull(storyboard) && Objects.nonNull(storyboard.getSortOrder())) {
            return "第" + storyboard.getSortOrder() + "镜";
        }
        if (Objects.nonNull(storyboard) && Objects.nonNull(storyboard.getId())) {
            return "分镜" + storyboard.getId();
        }
        return "当前分镜";
    }

    private int estimateBatchInputChars(
            String direction,
            String agentCode,
            String modelCode,
            String styleType,
            String styleValue,
            List<RightHandStoryboard> shots,
            Long projectId,
            Long episodeId,
            Long userId,
            ContinuityContext continuityContext) {
        boolean imageDir = DIRECTION_IMAGE.equals(direction);
        boolean gridDir = DIRECTION_GRID.equals(direction);
        List<String> referenceAssetNames = loadReferenceableAssetNames(projectId, userId);
        List<String> referenceAudioNames =
                roleAudioReferenceResolver.loadAvailableReferenceNames(projectId, episodeId, userId);
        Map<Long, StoryboardSceneContext> sceneContexts =
                storyboardSceneContextAssembler.assemble(shots, projectId, userId);
        String userContent;
        String unitLabel;
        if (gridDir) {
            userContent = buildBatchLlmInputGroup(
                    styleType, styleValue, shots, true, referenceAssetNames, referenceAudioNames, sceneContexts);
            unitLabel = UNIT_LABEL_GROUP;
        } else if (imageDir) {
            userContent = buildBatchLlmInputImage(
                    styleType,
                    styleValue,
                    shots,
                    projectId,
                    episodeId,
                    userId,
                    referenceAssetNames,
                    referenceAudioNames,
                    sceneContexts);
            unitLabel = UNIT_LABEL_SHOT;
        } else if (AGENT_CODE_MULTIREF.equals(agentCode)) {
            userContent = buildBatchLlmInputGroup(
                    styleType, styleValue, shots, false, referenceAssetNames, referenceAudioNames, sceneContexts);
            unitLabel = UNIT_LABEL_GROUP;
        } else {
            userContent = buildBatchLlmInput(
                    styleType, styleValue, shots, referenceAssetNames, referenceAudioNames, sceneContexts);
            unitLabel = UNIT_LABEL_SHOT;
        }
        userContent = continuityAssembler.appendContext(userContent, continuityContext);
        userContent = appendBatchOutputContract(userContent, shots, unitLabel);
        String systemPrompt = helper.loadPromptByNameReadOnly(agentCode);
        return helper.estimateLlmInputChars(systemPrompt, userContent, modelCode);
    }

    private String buildBatchLlmInput(
            String styleType,
            String styleValue,
            List<RightHandStoryboard> shots,
            List<String> referenceAssetNames,
            List<String> referenceAudioNames,
            Map<Long, StoryboardSceneContext> sceneContexts) {
        StringBuilder out = new StringBuilder(16384);
        out.append("【全局风格】\n");
        out.append("风格名称：").append(StrUtil.nullToEmpty(styleType)).append('\n');
        out.append("风格内容：").append(StrUtil.nullToEmpty(styleValue)).append('\n').append('\n');
        out.append("【分镜脚本表】\n");
        for (RightHandStoryboard sb : shots) {
            Map<String, Object> shot = parseScriptParams(sb.getScriptParams());
            StoryboardSceneContext sceneContext = sceneContexts.get(sb.getId());
            storyboardSceneContextAssembler.applyReferenceInfo(shot, sceneContext);
            sanitizeReferenceInfoInPlace(shot, referenceAssetNames, referenceAudioNames, sb.getId());
            out.append("--- ")
                    .append(UNIT_LABEL_SHOT)
                    .append(' ')
                    .append(StoryboardPromptBatchAligner.buildShotKey(sb.getId()))
                    .append(" ---\n");
            appendSceneContext(out, sceneContext);
            appendShotField(out, shot, FIELD_BIZ_NO_SHOT);
            appendShotField(out, shot, "剧本内容");
            appendShotField(out, shot, "画面描述");
            appendShotField(out, shot, "台词");
            appendShotField(out, shot, "动作状态");
            appendShotField(out, shot, "叙事功能");
            appendShotField(out, shot, "时间坐标");
            appendShotField(out, shot, "年代坐标");
            appendShotField(out, shot, "日期坐标");
            appendShotField(out, shot, "气候天象");
            appendShotField(out, shot, "引用信息");
            appendShotField(out, shot, "景别");
            appendShotField(out, shot, "拍摄角度");
            appendShotField(out, shot, "镜头焦距");
            appendShotField(out, shot, "镜头运动");
            appendShotField(out, shot, "构图");
            appendShotField(out, shot, "画面氛围");
            appendShotField(out, shot, "音效");
            out.append('\n');
        }
        return out.toString();
    }

    private void appendShotField(StringBuilder out, Map<String, Object> shot, String key) {
        String v = Convert.toStr(shot.get(key), "");
        out.append(key).append('：').append(StrUtil.nullToEmpty(v)).append('\n');
    }

    private List<String> loadReferenceableAssetNames(Long projectId, Long userId) {
        if (Objects.isNull(projectId) || Objects.isNull(userId)) {
            return new ArrayList<>();
        }
        List<RightHandRolePropSceneFormImage> images =
                rolePropSceneFormImageService.list(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                        .select(
                                RightHandRolePropSceneFormImage::getName,
                                RightHandRolePropSceneFormImage::getImageUrl,
                                RightHandRolePropSceneFormImage::getSortOrder)
                        .eq(RightHandRolePropSceneFormImage::getProjectId, projectId)
                        .eq(RightHandRolePropSceneFormImage::getUserId, userId)
                        .eq(RightHandRolePropSceneFormImage::getIsUse, 1)
                        .eq(RightHandRolePropSceneFormImage::getIsSplitSource, 0)
                        .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL)
                        .orderByAsc(RightHandRolePropSceneFormImage::getSortOrder));
        if (CollectionUtil.isEmpty(images)) {
            return new ArrayList<>();
        }
        return images.stream()
                .filter(image -> StrUtil.isNotBlank(image.getName()) && StrUtil.isNotBlank(image.getImageUrl()))
                .map(image -> StrUtil.trim(image.getName()))
                .distinct()
                .collect(Collectors.toList());
    }

    private void sanitizeReferenceInfoInPlace(
            Map<String, Object> shot, List<String> imageWhitelist, List<String> audioWhitelist, Long storyboardId) {
        if (Objects.isNull(shot)) {
            return;
        }
        String refText = Convert.toStr(shot.get("引用信息"), "");
        String dialogueText = Convert.toStr(shot.get("台词"), "");
        refText = roleAudioReferenceResolver.ensureReferenceInfo(refText, dialogueText, audioWhitelist);
        if (StrUtil.isBlank(refText)) {
            shot.remove("引用信息");
            return;
        }
        List<String> effectiveWhitelist = buildReferenceWhitelist(refText, imageWhitelist, audioWhitelist);
        if (CollectionUtil.isEmpty(effectiveWhitelist)) {
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.42", storyboardId));
            shot.remove("引用信息");
            return;
        }
        ReferenceAssetSanitizer.Result result = ReferenceAssetSanitizer.sanitize(refText, effectiveWhitelist);
        if (result.hasRemoval()) {
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.43",
                    storyboardId,
                    result.getRemoved()));
        }
        if (StrUtil.isBlank(result.getText())) {
            shot.remove("引用信息");
        } else {
            shot.put("引用信息", result.getText());
        }
    }

    private List<String> buildReferenceWhitelist(
            String refText, List<String> imageWhitelist, List<String> audioWhitelist) {
        List<String> result = new ArrayList<>();
        if (CollectionUtil.isNotEmpty(imageWhitelist)) {
            result.addAll(imageWhitelist);
        }
        if (CollectionUtil.isNotEmpty(audioWhitelist)) {
            result.addAll(audioWhitelist);
        }
        appendBracketNamesInSection(refText, result, "视频");
        return result;
    }

    private void appendBracketNamesInSection(String text, List<String> target, String sectionName) {
        if (StrUtil.isBlank(text) || Objects.isNull(target) || StrUtil.isBlank(sectionName)) {
            return;
        }
        int start = text.indexOf(sectionName + "：");
        if (start < 0) {
            start = text.indexOf(sectionName + ":");
        }
        if (start < 0) {
            return;
        }
        int sectionStart = start + sectionName.length() + 1;
        int sectionEnd = text.length();
        for (String label : List.of("场景", "角色", "道具", "视频", "音频")) {
            if (Objects.equals(label, sectionName)) {
                continue;
            }
            int full = text.indexOf(label + "：", sectionStart);
            int half = text.indexOf(label + ":", sectionStart);
            int next = full >= 0 && half >= 0 ? Math.min(full, half) : Math.max(full, half);
            if (next >= 0) {
                sectionEnd = Math.min(sectionEnd, next);
            }
        }
        Matcher matcher = Pattern.compile("\\[([^\\]]+)\\]").matcher(text.substring(sectionStart, sectionEnd));
        while (matcher.find()) {
            String name = StrUtil.trimToEmpty(matcher.group(1));
            if (StrUtil.isNotBlank(name)) {
                target.add(name);
            }
        }
    }

    private String sanitizeVideoPromptReferences(
            String prompt, List<String> whitelist, Long taskId, Long storyboardId) {
        Set<String> normalizedWhitelist = CollectionUtil.isEmpty(whitelist)
                ? java.util.Collections.emptySet()
                : whitelist.stream()
                        .filter(StrUtil::isNotBlank)
                        .map(StoryboardImageReferenceResolver::normalizeAssetRefName)
                        .collect(Collectors.toSet());
        Matcher matcher = IMAGE_REFERENCE_PATTERN.matcher(prompt);
        StringBuffer rewritten = new StringBuffer();
        List<String> degraded = new ArrayList<>();
        while (matcher.find()) {
            String name = StrUtil.trimToEmpty(matcher.group(2));
            boolean valid = false;
            for (String candidate : StoryboardImageReferenceResolver.candidateLookupKeys(name)) {
                if (normalizedWhitelist.contains(candidate)) {
                    valid = true;
                    break;
                }
            }
            String replacement = valid ? matcher.group() : name;
            if (!valid) {
                degraded.add(name);
            }
            matcher.appendReplacement(rewritten, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(rewritten);
        if (CollectionUtil.isNotEmpty(degraded)) {
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.44",
                    taskId,
                    storyboardId,
                    degraded));
        }
        return rewritten.toString();
    }

    private String buildBatchLlmInputGroup(
            String styleType,
            String styleValue,
            List<RightHandStoryboard> shots,
            boolean includeImagePrompt,
            List<String> referenceAssetNames,
            List<String> referenceAudioNames,
            Map<Long, StoryboardSceneContext> sceneContexts) {
        StringBuilder out = new StringBuilder(16384);
        out.append("【全局风格】\n");
        out.append("风格名称：").append(StrUtil.nullToEmpty(styleType)).append('\n');
        out.append("风格内容：").append(StrUtil.nullToEmpty(styleValue)).append('\n').append('\n');
        out.append("【分镜脚本表（镜头组）】\n");
        for (RightHandStoryboard sb : shots) {
            Map<String, Object> group = parseScriptParams(sb.getScriptParams());
            StoryboardSceneContext sceneContext = sceneContexts.get(sb.getId());
            storyboardSceneContextAssembler.applyReferenceInfo(group, sceneContext);
            sanitizeReferenceInfoInPlace(group, referenceAssetNames, referenceAudioNames, sb.getId());
            out.append("--- ")
                    .append(UNIT_LABEL_GROUP)
                    .append(' ')
                    .append(StoryboardPromptBatchAligner.buildShotKey(sb.getId()))
                    .append(" ---\n");
            if (includeImagePrompt) {
                appendSceneContext(out, sceneContext);
            } else {
                appendVideoSceneContext(out, sceneContext);
            }
            appendShotField(out, group, FIELD_BIZ_NO_GROUP);
            appendShotField(out, group, "剧本内容");
            appendShotField(out, group, "画面说明");
            appendShotField(out, group, "台词");
            appendShotField(out, group, "时空环境");
            appendShotField(out, group, "引用信息");
            appendShotField(out, group, "镜头模式");
            appendShotField(out, group, "运镜等级");
            appendShotField(out, group, "时长估算");
            if (includeImagePrompt) {
                appendShotField(out, group, "镜头脚本");
            } else {
                out.append("镜头脚本：")
                        .append(summarizeVideoShotScript(Convert.toStr(group.get("镜头脚本"), "")))
                        .append('\n');
            }
            if (includeImagePrompt) {
                out.append("宫格图提示词：")
                        .append(StrUtil.nullToEmpty(sb.getImagePrompt()))
                        .append('\n');
            }
            out.append('\n');
        }
        return out.toString();
    }

    static String summarizeVideoShotScript(String raw) {
        if (StrUtil.isBlank(raw)) {
            return "";
        }
        Matcher beatMatcher = VIDEO_SHOT_BEAT_PATTERN.matcher(raw);
        List<Integer> starts = new ArrayList<>();
        List<Integer> ends = new ArrayList<>();
        while (beatMatcher.find()) {
            starts.add(beatMatcher.start());
            ends.add(beatMatcher.end());
        }
        StringBuilder facts = new StringBuilder();
        int beatCount = starts.isEmpty() ? 1 : starts.size();
        for (int i = 0; i < beatCount; i++) {
            String beat = starts.isEmpty()
                    ? raw
                    : raw.substring(ends.get(i), i + 1 < beatCount ? starts.get(i + 1) : raw.length());
            Matcher factMatcher = VIDEO_SHOT_FACT_PATTERN.matcher(beat);
            StringBuilder selected = new StringBuilder();
            while (factMatcher.find()) {
                if (!selected.isEmpty()) {
                    selected.append('；');
                }
                selected.append(factMatcher.group(1))
                        .append('：')
                        .append(factMatcher.group(2).trim());
            }
            if (!selected.isEmpty()) {
                if (!facts.isEmpty()) {
                    facts.append(" | ");
                }
                facts.append("第").append(i + 1).append("段 ").append(selected);
            }
        }
        return facts.toString();
    }

    private static String bizNoFieldOf(String unitLabel) {
        return UNIT_LABEL_GROUP.equals(unitLabel) ? FIELD_BIZ_NO_GROUP : FIELD_BIZ_NO_SHOT;
    }

    private String appendBatchOutputContract(String userContent, List<RightHandStoryboard> shots, String unitLabel) {
        int shotCount = CollectionUtil.isEmpty(shots) ? 0 : shots.size();
        String bizNoField = bizNoFieldOf(unitLabel);
        String exampleKey = shotCount == 0
                ? "SB-分镜ID"
                : StoryboardPromptBatchAligner.buildShotKey(shots.get(0).getId());
        return StrUtil.nullToEmpty(userContent)
                + "\n【输出对齐要求】\n"
                + "上文共 " + shotCount + " 个" + unitLabel + "，每段标题形如「--- " + unitLabel + " "
                + exampleKey + " ---」，其中 " + exampleKey + " 是该" + unitLabel + "的唯一身份标识。\n"
                + "必须返回长度为 " + shotCount + " 的 JSON 数组，每个元素额外包含两个字符串字段：\n"
                + StoryboardPromptBatchAligner.FIELD_SHOT_KEY + "：原样照抄该元素所对应" + unitLabel
                + "标题里的身份标识，不得改写、不得自行编号；\n"
                + bizNoField + "：原样照抄该" + unitLabel + "「" + bizNoField + "」字段的值。\n"
                + "shotKey 是系统内部身份，" + bizNoField + " 是业务编号；两者的字符串允许不同，例如 SB-3 与 001。"
                + "只需分别照抄同一输入段中的两个值，不得互相推算或要求数值相等。\n"
                + "禁止合并、省略、截断或调整顺序，内容相似也必须逐个输出。\n";
    }

    private StoryboardPromptBatchAligner.AlignmentResult alignLlmElementsToShots(
            List<JsonNode> elems, List<RightHandStoryboard> shots, String unitLabel) {
        String bizNoField = bizNoFieldOf(unitLabel);
        List<StoryboardPromptBatchAligner.Target> targets = shots.stream()
                .map(shot -> new StoryboardPromptBatchAligner.Target(
                        shot.getId(),
                        Convert.toStr(parseScriptParams(shot.getScriptParams()).get(bizNoField), "")))
                .collect(Collectors.toList());
        return StoryboardPromptBatchAligner.align(elems, targets, bizNoField);
    }

    private String buildBatchLlmInputImage(
            String styleType,
            String styleValue,
            List<RightHandStoryboard> shots,
            Long projectId,
            Long episodeId,
            Long userId,
            List<String> referenceAssetNames,
            List<String> referenceAudioNames,
            Map<Long, StoryboardSceneContext> sceneContexts) {
        StringBuilder out = new StringBuilder(16384);
        out.append("【全局风格】\n");
        out.append("风格名称：").append(StrUtil.nullToEmpty(styleType)).append('\n');
        out.append("风格内容：").append(StrUtil.nullToEmpty(styleValue)).append('\n').append('\n');
        out.append(buildRoleSettingsSection(projectId, episodeId, userId));
        out.append("【分镜脚本表】\n");
        for (RightHandStoryboard sb : shots) {
            Map<String, Object> shot = parseScriptParams(sb.getScriptParams());
            StoryboardSceneContext sceneContext = sceneContexts.get(sb.getId());
            storyboardSceneContextAssembler.applyReferenceInfo(shot, sceneContext);
            sanitizeReferenceInfoInPlace(shot, referenceAssetNames, referenceAudioNames, sb.getId());
            out.append("--- ")
                    .append(UNIT_LABEL_SHOT)
                    .append(' ')
                    .append(StoryboardPromptBatchAligner.buildShotKey(sb.getId()))
                    .append(" ---\n");
            appendSceneContext(out, sceneContext);
            appendShotField(out, shot, FIELD_BIZ_NO_SHOT);
            appendShotField(out, shot, "画面描述");
            appendShotField(out, shot, "台词");
            appendShotField(out, shot, "动作状态");
            appendShotField(out, shot, "镜头运动");
            appendShotField(out, shot, "引用信息");
            out.append("分镜画面生图提示词：")
                    .append(StrUtil.nullToEmpty(sb.getImagePrompt()))
                    .append('\n');
            out.append('\n');
        }
        return out.toString();
    }

    private void appendSceneContext(StringBuilder out, StoryboardSceneContext context) {
        String text = storyboardSceneContextAssembler.formatPromptContext(context);
        if (StrUtil.isNotBlank(text)) {
            out.append("【确定性场景上下文】\n").append(text);
        }
    }

    private void appendVideoSceneContext(StringBuilder out, StoryboardSceneContext context) {
        String text = storyboardSceneContextAssembler.formatPromptContext(context);
        if (StrUtil.isBlank(text)) {
            return;
        }
        String description = context.sceneDescription();
        if (StrUtil.isNotBlank(description)) {
            String videoFacts = videoSceneFacts(description);
            text = text.replace(
                    "场景描述：" + description + '\n', StrUtil.isBlank(videoFacts) ? "" : "场景描述：" + videoFacts + '\n');
        }
        out.append("【确定性场景上下文】\n").append(text);
    }

    static String videoSceneFacts(String description) {
        String source = StrUtil.trimToEmpty(description);
        if (source.isEmpty()) {
            return "";
        }
        String featureLabel = source.contains("场景特征描述：") ? "场景特征描述：" : "场景特征描述:";
        int featureStart = source.indexOf(featureLabel);
        if (featureStart >= 0) {
            String facts = source.substring(featureStart + featureLabel.length());
            for (String boundary : List.of("；四个视角", ";四个视角", "；图片风格", "；图像风格", "；画面风格", "；镜头视角", "；左上角")) {
                int end = facts.indexOf(boundary);
                if (end >= 0) {
                    facts = facts.substring(0, end);
                }
            }
            return facts.trim();
        }
        for (String imageRule : List.of("宫格", "分割线", "焦距", "相机高度", "输出一张", "生成一张", "画幅比例", "图片风格", "图像风格")) {
            if (source.contains(imageRule)) {
                return "";
            }
        }
        return source;
    }

    private String buildRoleSettingsSection(Long projectId, Long episodeId, Long userId) {
        StringBuilder sb = new StringBuilder(4096);
        sb.append("【角色设定】\n");
        List<RightHandRolePropScene> roles = rolePropSceneService.list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                .select(
                        RightHandRolePropScene::getId,
                        RightHandRolePropScene::getName,
                        RightHandRolePropScene::getGender,
                        RightHandRolePropScene::getAssetType,
                        RightHandRolePropScene::getDelFlag)
                .eq(RightHandRolePropScene::getProjectId, projectId)
                .eq(RightHandRolePropScene::getUserId, userId)
                .eq(RightHandRolePropScene::getAssetType, "character")
                .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL));
        if (CollectionUtil.isEmpty(roles)) {
            sb.append("（暂无角色设定）\n\n");
            return sb.toString();
        }
        for (RightHandRolePropScene role : roles) {
            String gender = StrUtil.blankToDefault(
                    role.getGender(),
                    Messages.get("error.application_core.rps.service.impl.storyboard_video_prompt_service_impl.12"));
            sb.append("- 角色：")
                    .append(StrUtil.nullToEmpty(role.getName()))
                    .append("（性别：")
                    .append(gender)
                    .append("）\n");
            List<RightHandRolePropSceneForm> forms =
                    rolePropSceneFormService.list(Wrappers.<RightHandRolePropSceneForm>lambdaQuery()
                            .select(
                                    RightHandRolePropSceneForm::getId,
                                    RightHandRolePropSceneForm::getName,
                                    RightHandRolePropSceneForm::getChangeReason,
                                    RightHandRolePropSceneForm::getPromptText,
                                    RightHandRolePropSceneForm::getDelFlag)
                            .eq(RightHandRolePropSceneForm::getAssetId, role.getId())
                            .eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL));
            if (CollectionUtil.isEmpty(forms)) {
                continue;
            }
            for (RightHandRolePropSceneForm form : forms) {
                sb.append("  · 形态：").append(StrUtil.nullToEmpty(form.getName()));
                if (StrUtil.isNotBlank(form.getChangeReason())) {
                    sb.append("（").append(form.getChangeReason()).append("）");
                }
                sb.append("｜特征：")
                        .append(StrUtil.nullToEmpty(form.getPromptText()))
                        .append('\n');
            }
        }
        sb.append('\n');
        return sb.toString();
    }

    private List<JsonNode> parseLlmOutputArray(String llmRaw) {
        List<JsonNode> result = new ArrayList<>();
        String text = StrUtil.trimToEmpty(llmRaw);
        if (text.startsWith("```")) {
            int firstNl = text.indexOf('\n');
            int lastFence = text.lastIndexOf("```");
            if (firstNl > 0 && lastFence > firstNl) {
                text = text.substring(firstNl + 1, lastFence).trim();
            }
        }
        if (StrUtil.isBlank(text)) {
            return result;
        }
        try {
            collectOutputElements(OBJECT_MAPPER.readTree(text), OUTPUT_ENVELOPE_MAX_DEPTH, result);
        } catch (Exception e) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.45",
                    text.length(),
                    e.getMessage()));
        }
        return result;
    }

    private String providerRejectionMessage(String llmRaw) {
        if (StrUtil.isBlank(llmRaw)) {
            return "";
        }
        try {
            JsonNode root = OBJECT_MAPPER.readTree(llmRaw.trim());
            if (Objects.isNull(root) || !root.isObject() || !root.hasNonNull("error")) {
                return "";
            }
            JsonNode error = root.path("error");
            String reason = error.isTextual()
                    ? error.asText("")
                    : error.path("message").asText(error.path("reason").asText(""));
            if (StrUtil.isBlank(reason)) {
                return "";
            }
            String code;
            String message;
            if (reason.contains("shotKey") || reason.contains("镜头组") || reason.contains("业务编号")) {
                code = "PROVIDER_OUTPUT_REJECTED_IDENTITY_CONFLICT";
                message = FAILURE_IDENTITY_CONFLICT;
            } else if (reason.contains("方向")
                    || reason.contains("焦距")
                    || reason.contains("距离")
                    || reason.contains("量化")) {
                code = "PROVIDER_OUTPUT_REJECTED_SCENE_CONFLICT";
                message = FAILURE_SCENE_CONFLICT;
            } else {
                code = "PROVIDER_OUTPUT_REJECTED";
                message = FAILURE_PROVIDER_REJECTED;
            }
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.46", code));
            return message;
        } catch (Exception ignored) {
            return "";
        }
    }

    private String normalizeMultirefGlobalStyle(
            String prompt, String direction, String agentCode, String styleType, String styleValue) {
        if (!DIRECTION_MULTI.equals(direction)
                || !AGENT_CODE_MULTIREF.equals(agentCode)
                || StrUtil.isBlank(prompt)
                || !prompt.contains("场景：")
                || prompt.contains("全局风格：")) {
            return prompt;
        }
        String style = StrUtil.blankToDefault(styleValue, styleType);
        return StrUtil.isBlank(style) ? prompt : prompt.stripTrailing() + "\n全局风格：" + style.trim();
    }

    private boolean isReplayVideoOutputValid(
            String llmRaw,
            List<RightHandStoryboard> targetList,
            String unitLabel,
            String direction,
            String agentCode,
            String styleType,
            String styleValue) {
        List<JsonNode> elements = parseLlmOutputArray(llmRaw);
        StoryboardPromptBatchAligner.AlignmentResult alignment =
                alignLlmElementsToShots(elements, targetList, unitLabel);
        if (!alignment.valid()) {
            return false;
        }
        boolean durationRequired =
                Objects.equals(DIRECTION_MULTI, direction) || Objects.equals(DIRECTION_GRID, direction);
        for (JsonNode element : alignment.elements()) {
            String prompt =
                    Objects.isNull(element) ? "" : element.path(FIELD_PROMPT).asText("");
            prompt = normalizeMultirefGlobalStyle(prompt, direction, agentCode, styleType, styleValue);
            if (StrUtil.isBlank(prompt)
                    || !isVideoPromptFormatValid(prompt, direction, agentCode)
                    || (durationRequired && element.path(FIELD_DURATION).asInt(0) <= 0)) {
                return false;
            }
        }
        return true;
    }

    private void collectOutputElements(JsonNode node, int depthLeft, List<JsonNode> out) {
        if (Objects.isNull(node) || node.isNull()) {
            return;
        }
        if (node.isArray()) {
            for (JsonNode elem : node) {
                out.add(elem);
            }
            return;
        }
        if (!node.isObject()) {
            return;
        }
        if (isOutputElement(node)) {
            out.add(node);
            return;
        }
        if (depthLeft <= 0) {
            return;
        }
        for (JsonNode child : node) {
            List<JsonNode> nested = new ArrayList<>();
            collectOutputElements(child, depthLeft - 1, nested);
            if (nested.stream().anyMatch(this::isOutputElement)) {
                out.addAll(nested);
                return;
            }
        }
    }

    private boolean isOutputElement(JsonNode node) {
        return Objects.nonNull(node)
                && node.isObject()
                && StrUtil.isNotBlank(node.path(FIELD_PROMPT).asText(""));
    }

    private void sendMqMessage(Long taskId, Long projectId, Long episodeId, Long userId, String modelCode) {
        boolean enqueued = dualModeTaskDispatcher.dispatch(
                taskId,
                projectId,
                episodeId,
                userId,
                modelCode,
                TASK_TYPE_STORYBOARD_VIDEO_PROMPT_BATCH,
                () -> batchTaskLocalOrchestrator.run(
                        taskId,
                        userId,
                        LOCAL_SPEC,
                        () -> doStoryboardVideoPromptBatch(
                                taskId, userId, taskQueueService.currentLocalDispatchToken(taskId)),
                        () -> assetExtractService.releaseBatchFormLocks(
                                taskId,
                                TASK_TYPE_STORYBOARD_VIDEO_PROMPT_BATCH,
                                taskQueueService.currentLocalDispatchToken(taskId))));
        if (!enqueued) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.47", taskId));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
        }
    }

    private void sendMqMessageNow(
            Long taskId,
            Long projectId,
            Long episodeId,
            Long userId,
            String modelCode,
            String dispatchMode,
            String dispatchToken) {
        boolean enqueued = dualModeTaskDispatcher.dispatchNow(
                taskId,
                projectId,
                episodeId,
                userId,
                modelCode,
                TASK_TYPE_STORYBOARD_VIDEO_PROMPT_BATCH,
                () -> batchTaskLocalOrchestrator.run(
                        taskId,
                        userId,
                        LOCAL_SPEC,
                        () -> doStoryboardVideoPromptBatch(
                                taskId, userId, taskQueueService.currentLocalDispatchToken(taskId)),
                        () -> assetExtractService.releaseBatchFormLocks(
                                taskId,
                                TASK_TYPE_STORYBOARD_VIDEO_PROMPT_BATCH,
                                taskQueueService.currentLocalDispatchToken(taskId))),
                dispatchMode,
                dispatchToken);
        if (!enqueued) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_video_prompt_service_impl.48", taskId));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
        }
    }
}
