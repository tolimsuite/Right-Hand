package cn.tolim.righthand.application.core.rps.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.agent.AgentDefaultParamsApplier;
import cn.tolim.righthand.application.core.agent.AgentModelDefault;
import cn.tolim.righthand.application.core.agent.IRightHandAgentService;
import cn.tolim.righthand.application.core.billing.dto.BillingCalcResult;
import cn.tolim.righthand.application.core.billing.dto.BillingInput;
import cn.tolim.righthand.application.core.billing.enums.BillingConstants;
import cn.tolim.righthand.application.core.billing.enums.BillingMode;
import cn.tolim.righthand.application.core.billing.enums.MeterType;
import cn.tolim.righthand.application.core.billing.error.BillingBalanceErrors;
import cn.tolim.righthand.application.core.billing.model.BillingSnapshot;
import cn.tolim.righthand.application.core.billing.service.BillingAmountCalculator;
import cn.tolim.righthand.application.core.billing.service.BillingPriceMultiplierService;
import cn.tolim.righthand.application.core.billing.service.BillingQuoteAssembler;
import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.common.error.ErrorNormalizer;
import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.common.error.TaskErrorPresentation;
import cn.tolim.righthand.application.core.common.error.TaskErrorResult;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaTaskResponse;
import cn.tolim.righthand.application.core.media.service.IMediaGenerationService;
import cn.tolim.righthand.application.core.media.service.MediaBillingQuoteService;
import cn.tolim.righthand.application.core.media.util.ModelCapabilityResolver;
import cn.tolim.righthand.application.core.model.service.IAiModelBusinessService;
import cn.tolim.righthand.application.core.model.vo.AiModelVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandAgent;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.domain.RightHandPromptLib;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropScene;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneForm;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneFormImage;
import cn.tolim.righthand.application.core.platform.domain.RightHandRoleVoiceBinding;
import cn.tolim.righthand.application.core.platform.domain.RightHandScenePlot;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskService;
import cn.tolim.righthand.application.core.platform.service.IRightHandPromptLibService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRoleVoiceBindingService;
import cn.tolim.righthand.application.core.platform.service.IRightHandScenePlotService;
import cn.tolim.righthand.application.core.project.service.ProjectStyleSnapshotService;
import cn.tolim.righthand.application.core.projectgenconfig.enums.ProjectGenConfigScene;
import cn.tolim.righthand.application.core.rps.dto.AssetExtractRequest;
import cn.tolim.righthand.application.core.rps.dto.AssetExtractTaskVO;
import cn.tolim.righthand.application.core.rps.dto.CancelBatchResult;
import cn.tolim.righthand.application.core.rps.dto.ExtractTaskMessage;
import cn.tolim.righthand.application.core.rps.dto.FormCardImageGenerateRequest;
import cn.tolim.righthand.application.core.rps.dto.FormGenerateRequest;
import cn.tolim.righthand.application.core.rps.dto.FormImageGenerateRequest;
import cn.tolim.righthand.application.core.rps.exception.PartialExtractionException;
import cn.tolim.righthand.application.core.rps.helper.AssetExtractHelper;
import cn.tolim.righthand.application.core.rps.helper.SceneExtractionNormalizer;
import cn.tolim.righthand.application.core.rps.helper.SceneExtractionNormalizer.NormalizedScene;
import cn.tolim.righthand.application.core.rps.model.ExistingAssetLib;
import cn.tolim.righthand.application.core.rps.queue.BatchParentResourceCleaner;
import cn.tolim.righthand.application.core.rps.queue.BatchParentSubmissionGuard;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskExecutionRejectedException;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskLogicalType;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskSlotReservation;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskSlotService;
import cn.tolim.righthand.application.core.rps.service.IAssetExtractService;
import cn.tolim.righthand.application.core.rps.service.IExtractBillingService;
import cn.tolim.righthand.application.core.rps.service.IExtractBillingService.ResumeBillingContext;
import cn.tolim.righthand.application.core.rps.service.IExtractBillingService.ResumeTaskMutation;
import cn.tolim.righthand.application.core.rps.service.IExtractBillingService.TextCallBillingContext;
import cn.tolim.righthand.application.core.rps.service.IFormImageSelectionService;
import cn.tolim.righthand.application.core.rps.sse.AssetExtractSseManager;
import cn.tolim.righthand.application.core.rps.vo.RpsAssetVO;
import cn.tolim.righthand.application.core.rps.vo.RpsFormVO;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.communal.integration.rocketmq.config.RocketMqConfigManager;
import cn.tolim.righthand.communal.integration.rocketmq.core.MqTemplateFactory;
import cn.tolim.righthand.communal.integration.rocketmq.entity.MqResult;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.annotation.PreDestroy;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
public class AssetExtractServiceImpl
        implements IAssetExtractService, cn.tolim.righthand.application.core.rps.queue.QueueTaskFinalizer {
    private static final String DEL_FLAG_NORMAL = "0";
    private static final String DEL_FLAG_DELETED = "2";
    private static final String DELETE_REASON_AUTO_OVERWRITE = "auto_overwrite";

    private static final String TASK_STATUS_PENDING = "PENDING";
    private static final String TASK_STATUS_PROCESSING = "PROCESSING";
    private static final String TASK_STATUS_FINALIZING = "FINALIZING";
    private static final String TASK_STATUS_RECOVERING = "RECOVERING";
    private static final String TASK_STATUS_SUCCEEDED = "SUCCEEDED";
    private static final String TASK_STATUS_FAILED = "FAILED";
    private static final String TASK_STATUS_PARTIAL_FAILED = "PARTIAL_FAILED";
    private static final String TASK_STATUS_CANCELLED = "CANCELLED";
    private static final String TASK_STATUS_QUEUED = "QUEUED";
    private static final String BILLING_BATCH_TYPE_MULTI_MODEL_EXTRACT = "asset_extract_multi_model";
    private static final String CANCEL_FLAG_PREFIX = "asset:extract:cancel:";
    private static final long CANCEL_FLAG_TTL_SECONDS = 6L * 60L * 60L;

    private static final Set<String> IMAGE_IN_PROGRESS_STATUSES =
            Set.of("INIT", "PENDING", "QUEUED", "PROCESSING", "WAIT_POLL", "WAIT_CALLBACK");

    private static final String TASK_TYPE_ASSET_EXTRACT = "asset_extract";
    private static final String TASK_TYPE_FORM_GENERATE = "form_generate";
    private static final String TASK_TYPE_FORM_IMAGE = "form_image";
    private static final String TASK_TYPE_IMAGE_UPSCALE = "image_upscale";
    private static final String TASK_TYPE_FORM_GENERATE_BATCH = "form_generate_batch";
    private static final String TASK_TYPE_FORM_IMAGE_BATCH = "form_image_batch";
    private static final String TASK_TYPE_FORM_MULTI_VIEW = "form_multi_view";
    private static final String TASK_TYPE_FORM_EDIT_CHAT = "form_edit_chat";
    private static final String TASK_TYPE_FORM_CARD_IMAGE = "form_card_image";
    private static final String TASK_TYPE_FORM_CARD_IMAGE_BATCH = "form_card_image_batch";
    private static final String TASK_TYPE_STORYBOARD_SCRIPT_BATCH = "storyboard_script_batch";
    private static final String TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH = "storyboard_image_prompt_batch";
    private static final String TASK_TYPE_STORYBOARD_VIDEO_PROMPT_BATCH = "storyboard_video_prompt_batch";
    private static final String TASK_TYPE_STORYBOARD_EDIT_IMAGE = "storyboard_edit_image";
    private static final String TASK_TYPE_STORYBOARD_IMAGE_UPSCALE = "storyboard_image_upscale";
    private static final String TASK_TYPE_STORYBOARD_MULTI_VIEW_IMAGE = "storyboard_multi_view_image";
    private static final String TASK_TYPE_STORYBOARD_MULTI_GRID_IMAGE = "storyboard_multi_grid_image";
    private static final String TASK_TYPE_STORYBOARD_IMAGE_GENERATE = "storyboard_image_generate";
    private static final String TASK_TYPE_STORYBOARD_VIDEO_GENERATE = "storyboard_video_generate";
    private static final String TASK_TYPE_STORYBOARD_AUDIO_GENERATE = "storyboard_audio_generate";
    private static final String TASK_TYPE_STORYBOARD_LIP_SYNC_GENERATE = "storyboard_lip_sync_generate";
    private static final String PROMPT_NAME_STORYBOARD_SCRIPT = "right_hand_storyboard_script_extractor";
    private static final String BIZ_CATEGORY_MAIN_STORYBOARD_SCRIPT = "main_storyboard_script";

    private static final int SERIES_EPISODE_GROUP_SIZE = 10;
    private static final String ASSET_TYPE_CHARACTER = "character";
    private static final String ASSET_TYPE_SCENE = "scene";
    private static final String ASSET_TYPE_PROP = "prop";

    private static final Set<String> CARD_IMAGE_SOURCE_TYPES = Set.of("ai_auto", "upload", "ai_edit_chat");

    private static final String EXTRACT_TYPE_CHARACTER = "character";
    private static final String EXTRACT_TYPE_SCENE = "scene";
    private static final String EXTRACT_TYPE_PROP = "prop";

    private static final String ROLLING_TEXT_CALL_RESULTS_KEY = "rollingTextCallResults";

    private static final String EXTRACT_SCOPE_EPISODE_INCREMENTAL = "EPISODE_INCREMENTAL";

    private static final String EXTRACT_SCOPE_PROJECT_FULL = "PROJECT_FULL";

    private static final Long CHARACTER_GLOBAL_EPISODE_ID = 0L;

    private static final String PROJECT_TYPE_MOVIE = "movie";
    private static final String PROJECT_TYPE_SERIES = "series";
    private static final String MODEL_TYPE_TEXT = "text";
    private static final String MODEL_TYPE_IMAGE = "image";

    private static final String MQ_TOPIC = "ASSET_EXTRACT_TOPIC";
    private static final String MQ_TAG = "extract";

    private static final String PROMPT_NAME_CASTING = "right_hand_casting_director";
    private static final String PROMPT_NAME_SCENE = "right_hand_scene_extractor";
    private static final String PROMPT_NAME_PROP = "right_hand_prop_extractor";
    private static final String PROMPT_NAME_VISUAL_STYLIST = "right_hand_visual_stylist";
    private static final String BIZ_CATEGORY_MAIN_CHARACTER_EXTRACT = "main_character_extract";
    private static final String BIZ_CATEGORY_MAIN_SCENE_EXTRACT = "main_scene_extract";
    private static final String BIZ_CATEGORY_MAIN_PROP_EXTRACT = "main_prop_extract";

    private static final String BIZ_CATEGORY_MAIN_CHARACTER_FORM = "main_character_form";

    private static final String BIZ_CATEGORY_MAIN_CHARACTER_IMAGE = "main_character_image";
    private static final String BIZ_CATEGORY_MAIN_SCENE_IMAGE = "main_scene_image";
    private static final String BIZ_CATEGORY_MAIN_PROP_IMAGE = "main_prop_image";

    private static final String BIZ_CATEGORY_MAIN_CHARACTER_CARD_IMAGE = "main_character_card_image";

    private static final String PROMPT_NAME_CHARACTER_IMAGE = "right_hand_persona_blueprint";
    private static final String PROMPT_NAME_CHARACTER_FORM_IMAGE_BUILDER = "right_hand_character_form_image_builder";
    private static final String PROMPT_NAME_CHARACTER_FORM_IMAGE = "right_hand_character_form_image_background_white";
    private static final String PROMPT_NAME_SCENE_IMAGE = "right_hand_scene_image_builder";
    private static final String PROMPT_NAME_PROP_IMAGE = "right_hand_prop_image_builder";
    private static final String CHARACTER_FORM_IMAGE_NAME_SUFFIX = "_角色设定";

    private static final String CHARACTER_PROMPT_SUFFIX = "，角色设定图，白色纯色背景，全身正面站姿，清晰可辨的服装与配饰细节，无文字水印";
    private static final String LOCATION_SPATIAL_SUFFIX = "，场景设定图，保留可落位位置的空间布局，透视关系准确，空间比例合理，镜头稍微俯视，无人物，无文字水印";
    private static final String PROP_PROMPT_SUFFIX = "，道具设定图，白色纯色背景，单品居中展示，主体完整不裁切，细节清晰，无文字水印";
    private static final String CHARACTER_FORM_IMAGE_LAYOUT_CONSTRAINT = "\n角色形态图布局要求：\n"
            + "必须在同一白色背景画布中展示同一角色的正面、侧面和背面等完整视图。\n"
            + "各视图的人物身份、服装、配饰、颜色和材质必须一致，主体完整且互不遮挡。\n"
            + "智能体模板或人物描述中的单视图、禁止多视角等历史要求不适用于本次生成。";

    private static final String VISUAL_DESC_STATUS_PENDING = "pending";
    private static final String VISUAL_DESC_STATUS_COMPLETED = "completed";
    private static final String INITIAL_FORM_CHANGE_REASON = "初始形象";
    private static final int IS_USE_YES = 1;
    private static final int IS_SPLIT_SOURCE_NO = 0;
    private static final String IMAGE_STATUS_COMPLETED = "completed";
    private static final String CHARACTER_CONSISTENCY_CONSTRAINT = "\n角色一致性约束：\n"
            + "必须与参考图中的人物保持为同一角色。\n"
            + "保持五官、脸型、发型、发色、胡须、体型、年龄感、身份气质一致。\n"
            + "未明确要求修改的部分，一律以参考图为准。\n"
            + "仅允许按上方「人物提示词」改变服装、配饰、姿态、表情、局部状态。";

    private static final int CHUNK_SIZE_CHARACTER = 30000;
    private static final int CHUNK_SIZE_SCENE_PROP = 3000;

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final class RollingExtractProgress {
        private final boolean enabled;
        private final String billingTraceId;
        private final Map<String, List<Long>> assetIdsByCall;

        private RollingExtractProgress(boolean enabled, String billingTraceId, Map<String, List<Long>> assetIdsByCall) {
            this.enabled = enabled;
            this.billingTraceId = billingTraceId;
            this.assetIdsByCall = assetIdsByCall;
        }

        private boolean isCompleted(String stableSlot) {
            return enabled && assetIdsByCall.containsKey(stableSlot);
        }

        private void recordCompleted(String stableSlot, List<Long> assetIds) {
            assetIdsByCall.put(stableSlot, assetIds);
        }
    }

    @org.springframework.beans.factory.annotation.Value("${right-hand.extract.executor.core-size:6}")
    private int extractExecutorCoreSize;

    @org.springframework.beans.factory.annotation.Value("${right-hand.extract.executor.max-size:12}")
    private int extractExecutorMaxSize;

    @org.springframework.beans.factory.annotation.Value("${right-hand.extract.executor.queue-capacity:50}")
    private int extractExecutorQueueCapacity;

    private volatile ExecutorService extractExecutor;

    private ExecutorService getExtractExecutor() {
        ExecutorService exec = extractExecutor;
        if (exec != null) {
            return exec;
        }
        synchronized (this) {
            if (extractExecutor == null) {
                int core = extractExecutorCoreSize > 0 ? extractExecutorCoreSize : 6;
                int max = Math.max(extractExecutorMaxSize, core);
                int queueCap = extractExecutorQueueCapacity > 0 ? extractExecutorQueueCapacity : 50;
                extractExecutor = new java.util.concurrent.ThreadPoolExecutor(
                        core,
                        max,
                        60L,
                        TimeUnit.SECONDS,
                        new java.util.concurrent.LinkedBlockingQueue<>(queueCap),
                        r -> {
                            Thread t = new Thread(r, "asset-extract-worker");
                            t.setDaemon(true);
                            return t;
                        },
                        new java.util.concurrent.ThreadPoolExecutor.CallerRunsPolicy());
                log.info("资产提取线程池初始化: core={}, max={}, queueCap={}", core, max, queueCap);
            }
            return extractExecutor;
        }
    }

    private static final String EXTRACT_LOCK_PREFIX = "asset:extract:lock:";

    private static final org.springframework.data.redis.core.script.DefaultRedisScript<Long>
            EXTRACT_LOCK_RELEASE_SCRIPT = new org.springframework.data.redis.core.script.DefaultRedisScript<>(
                    "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
                    Long.class);

    @Autowired
    private RedisCache redisCache;

    @Autowired
    private IRightHandExtractTaskService extractTaskService;

    @Autowired
    private BatchTaskSlotService batchTaskSlotService;

    @Autowired
    private BatchParentSubmissionGuard batchParentSubmissionGuard;

    @Autowired
    private BatchParentResourceCleaner batchParentResourceCleaner;

    @Autowired
    private IRightHandComicProjectService projectService;

    @Autowired
    private IRightHandPromptLibService promptLibService;

    @Autowired
    private IRightHandRolePropSceneService rpsService;

    @Autowired
    private IRightHandRolePropSceneFormService rpsFormService;

    @Autowired
    private IRightHandScenePlotService scenePlotService;

    @Autowired
    private IRightHandRoleVoiceBindingService roleVoiceBindingService;

    @Autowired
    private cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormImageService
            rpsFormImageService;

    @Autowired
    private IFormImageSelectionService formImageSelectionService;

    @Autowired
    private RocketMqConfigManager rocketMqConfigManager;

    @Autowired
    private cn.tolim.righthand.application.core.rps.queue.BatchTaskLocalOrchestrator batchTaskLocalOrchestrator;

    @Autowired
    private cn.tolim.righthand.application.core.rps.queue.DualModeTaskDispatcher dualModeTaskDispatcher;

    @Autowired
    private cn.tolim.righthand.application.core.rps.queue.MediaGenFanInSupport mediaGenFanInSupport;

    @Autowired
    private java.util.List<cn.tolim.righthand.application.core.rps.queue.BatchTaskRestartRecovery>
            batchTaskRestartRecoveries;

    @Autowired
    private cn.tolim.righthand.application.core.rps.queue.TaskCancelFlagManager taskCancelFlagManager;

    private static final cn.tolim.righthand.application.core.rps.queue.BatchTaskLocalOrchestrator.Spec
            LOCAL_SPEC_FORM_GENERATE =
                    new cn.tolim.righthand.application.core.rps.queue.BatchTaskLocalOrchestrator.Spec(
                            "form_generate",
                            "初始化批量形态生成...",
                            "剩余任务已取消",
                            "部分生成失败，可续生",
                            TASK_TYPE_FORM_GENERATE_BATCH,
                            true,
                            true);

    private static final cn.tolim.righthand.application.core.rps.queue.BatchTaskLocalOrchestrator.Spec
            LOCAL_SPEC_FORM_IMAGE = new cn.tolim.righthand.application.core.rps.queue.BatchTaskLocalOrchestrator.Spec(
                    "form_image_gen", "初始化批量形态图生成...", "剩余任务已取消", "部分生成失败，可续生", TASK_TYPE_FORM_IMAGE_BATCH, true, true);

    private static final cn.tolim.righthand.application.core.rps.queue.BatchTaskLocalOrchestrator.Spec
            LOCAL_SPEC_FORM_CARD = new cn.tolim.righthand.application.core.rps.queue.BatchTaskLocalOrchestrator.Spec(
                    "form_card_image_gen",
                    "初始化批量角色设定卡生成...",
                    "剩余任务已取消",
                    "部分设定卡生成失败，可续生",
                    TASK_TYPE_FORM_CARD_IMAGE_BATCH,
                    true);

    @Autowired
    private MqTemplateFactory mqTemplateFactory;

    @Autowired
    private AssetExtractSseManager sseManager;

    @Autowired
    private AssetExtractHelper helper;

    @Autowired
    private IAiModelConfigService aiModelConfigService;

    @Autowired
    private IAiModelBusinessService aiModelBusinessService;

    @Autowired
    private cn.tolim.righthand.application.core.projectgenconfig.service.IProjectGenConfigResolver
            projectGenConfigResolver;

    @Autowired
    private IMediaGenerationService mediaGenerationService;

    @Autowired
    private MediaBillingQuoteService mediaBillingQuoteService;

    @Autowired
    private IExtractBillingService extractBillingService;

    @Autowired
    private AgentDefaultParamsApplier agentDefaultParamsApplier;

    @Autowired
    private IRightHandAgentService rightHandAgentService;

    @Autowired
    private BillingAmountCalculator billingAmountCalculator;

    @Autowired
    private BillingQuoteAssembler billingQuoteAssembler;

    @Autowired
    private BillingPriceMultiplierService billingPriceMultiplierService;

    @Autowired
    private cn.tolim.righthand.application.core.rps.queue.TaskQueueService taskQueueService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private ProjectStyleSnapshotService projectStyleSnapshotService;

    @Autowired
    private MediaUrlResolver mediaUrlResolver;

    @Autowired
    private cn.tolim.righthand.application.core.rps.voice.service.IRoleVoiceAutoBindService roleVoiceAutoBindService;

    @PreDestroy
    public void shutdown() {
        log.info("关闭资产提取线程池...");
        ExecutorService exec = extractExecutor;
        if (exec == null) {
            return;
        }
        exec.shutdown();
        try {
            if (!exec.awaitTermination(30, TimeUnit.SECONDS)) {
                exec.shutdownNow();
                log.warn("资产提取线程池强制关闭");
            }
        } catch (InterruptedException e) {
            exec.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    private ExtractSubmissionPlan prepareExtractSubmissionPlan(AssetExtractRequest request, Long userId) {
        if (request == null || userId == null) {
            throw new ServiceException("参数错误");
        }
        RightHandComicProject project = validateProject(request.getProjectId(), userId);
        requireProjectStyle(project);
        List<String> requestedTypes = request.getExtractTypes();
        if (CollectionUtil.isEmpty(requestedTypes)) {
            throw new ServiceException("提取类型不能为空");
        }
        if (requestedTypes.size() > 3) {
            throw new ServiceException("提取类型过多");
        }
        validateAgentCodesAgainstExtractTypes(requestedTypes, request.getAgentCodes());
        Map<String, String> modelCodesByType = resolveExtractModelCodesByType(
                request.getProjectId(), userId, requestedTypes, request.getAgentCodes(), request.getModelCodes());
        String primaryModelCode = pickPrimaryModelCode(modelCodesByType);
        List<String> extractTypes = resolveExtractTypesFromRequest(requestedTypes);
        String extractScope = resolveExtractScope(request.getExtractScope(), project.getProjectType(), extractTypes);
        Long episodeId = resolveEpisodeId(request.getEpisodeId(), project, extractTypes, extractScope);
        if (Objects.equals(EXTRACT_SCOPE_PROJECT_FULL, extractScope)) {
            if (StrUtil.isBlank(helper.loadAllScriptsContent(request.getProjectId(), userId))) {
                throw new ServiceException("剧本内容不能为空");
            }
        } else if (StrUtil.isBlank(helper.loadScriptContent(request.getProjectId(), episodeId, userId))) {
            throw new ServiceException("剧本内容不能为空");
        }
        ExtractPlanningContext context = new ExtractPlanningContext(
                request.getProjectId(), episodeId, userId, extractScope, Map.copyOf(request.getAgentCodes()));
        ExtractBillingPlan billingPlan =
                buildExtractBillingPlan(context, List.copyOf(extractTypes), Map.copyOf(modelCodesByType));
        return new ExtractSubmissionPlan(
                project,
                List.copyOf(extractTypes),
                Map.copyOf(modelCodesByType),
                primaryModelCode,
                extractScope,
                episodeId,
                context,
                billingPlan);
    }

    private record ExtractSubmissionPlan(
            RightHandComicProject project,
            List<String> extractTypes,
            Map<String, String> modelCodesByType,
            String primaryModelCode,
            String extractScope,
            Long episodeId,
            ExtractPlanningContext planningContext,
            ExtractBillingPlan billingPlan) {}

    @Override
    public BillingQuoteVO quoteExtractAssets(AssetExtractRequest request, Long userId) {
        ExtractSubmissionPlan submission = prepareExtractSubmissionPlan(request, userId);
        List<BillingQuoteVO> items = new ArrayList<>();
        for (ExtractModelBillingPlan model : submission.billingPlan().models()) {
            for (ExtractCallBillingEstimate call : model.calls()) {
                items.add(billingQuoteAssembler.single("ASSET_EXTRACT", call.modelConfig(), call.result(), 1));
            }
        }
        return billingQuoteAssembler.aggregate("ASSET_EXTRACT", items);
    }

    @Override
    public AssetExtractTaskVO extractAssets(AssetExtractRequest request, Long userId) {
        ExtractSubmissionPlan submission = prepareExtractSubmissionPlan(request, userId);
        List<String> extractTypes = submission.extractTypes();
        Map<String, String> modelCodesByType = submission.modelCodesByType();
        String primaryModelCode = submission.primaryModelCode();
        String extractScope = submission.extractScope();
        Long episodeId = submission.episodeId();
        ExtractBillingPlan billingPlan = submission.billingPlan();

        BatchTaskSlotReservation slotReservation = batchTaskSlotService.acquireTaskSlots(
                request.getProjectId(), episodeId, logicalExtractTypes(extractTypes));

        RightHandExtractTask task = null;
        boolean billingPrepared = false;
        try {
            List<String> committedExtractTypes = extractTypes;
            task = transactionTemplate.execute(status -> {
                RightHandComicProject lockedProject = lockProjectForExtract(request.getProjectId(), userId);
                requireProjectStyle(lockedProject);
                return createTaskRecord(
                        request.getProjectId(),
                        episodeId,
                        userId,
                        committedExtractTypes,
                        request.getAgentCodes(),
                        modelCodesByType,
                        primaryModelCode,
                        extractScope,
                        slotReservation,
                        Boolean.TRUE.equals(request.getOverwrite()));
            });
            if (task == null) {
                throw new ServiceException("任务创建失败");
            }

            long usageStartMediaTaskId = extractBillingService.findLatestExtractMediaTaskId(task.getId());
            ExtractBillingEstimate billingEstimate = serializeExtractBillingPlan(billingPlan, usageStartMediaTaskId);
            extractBillingService.prepareBilling(
                    task.getId(), userId, billingEstimate.amount(), billingEstimate.snapshotJson());
            billingPrepared = true;

            boolean enqueued = enqueueExtractAfterCommit(
                    task.getId(), request.getProjectId(), episodeId, userId, primaryModelCode, isMqEnabled());
            if (!enqueued) {
                RightHandExtractTask current = extractTaskService.selectRightHandExtractTaskById(task.getId());
                return AssetExtractTaskVO.builder()
                        .taskId(task.getId())
                        .status(current == null ? TASK_STATUS_FAILED : current.getStatus())
                        .build();
            }

            return AssetExtractTaskVO.builder()
                    .taskId(task.getId())
                    .status(TASK_STATUS_PENDING)
                    .build();
        } catch (RuntimeException e) {
            if (task != null) {
                log.error("提取任务提交异常, taskId={}", task.getId(), e);
                RightHandExtractTask current = extractTaskService.selectRightHandExtractTaskById(task.getId());
                String expectedTraceId = current == null ? null : current.getBillingTraceId();
                if (StrUtil.isNotBlank(expectedTraceId)) {
                    updateTaskFailed(task.getId(), expectedTraceId, e.getMessage());
                } else {
                    updateTaskFailed(task.getId(), null, e.getMessage());
                }
                batchTaskSlotService.releaseForTask(extractTaskService.selectRightHandExtractTaskById(task.getId()));
                if (billingPrepared) {
                    try {
                        extractBillingService.refundBilling(task.getId(), userId, expectedTraceId);
                    } catch (Exception refundEx) {
                        log.error("退款失败，等待补偿, taskId={}", task.getId(), refundEx);
                    }
                    return AssetExtractTaskVO.builder()
                            .taskId(task.getId())
                            .status(TASK_STATUS_FAILED)
                            .build();
                }
            } else {
                batchTaskSlotService.release(slotReservation);
            }
            throw e;
        }
    }

    private List<String> logicalExtractTypes(List<String> extractTypes) {
        List<String> logicalTypes = new ArrayList<>();
        for (String extractType : extractTypes) {
            if (Objects.equals(EXTRACT_TYPE_CHARACTER, extractType)) {
                logicalTypes.add(BatchTaskLogicalType.ASSET_EXTRACT_CHARACTER);
            } else if (Objects.equals(EXTRACT_TYPE_SCENE, extractType)) {
                logicalTypes.add(BatchTaskLogicalType.ASSET_EXTRACT_SCENE);
            } else if (Objects.equals(EXTRACT_TYPE_PROP, extractType)) {
                logicalTypes.add(BatchTaskLogicalType.ASSET_EXTRACT_PROP);
            }
        }
        return logicalTypes;
    }

    @Override
    public List<RpsAssetVO> doExtract(Long taskId, Long projectId, Long episodeId, Long userId) {
        return doExtract(taskId, projectId, episodeId, userId, null);
    }

    @Override
    public List<RpsAssetVO> doExtract(Long taskId, Long projectId, Long episodeId, Long userId, String dispatchToken) {
        List<String> extractTypes = resolveExtractTypes(taskId);
        applyOverwriteOnce(taskId, projectId, episodeId, extractTypes, dispatchToken);
        boolean needCharacter = extractTypes.contains(EXTRACT_TYPE_CHARACTER);
        boolean needScene = extractTypes.contains(EXTRACT_TYPE_SCENE);
        boolean needProp = extractTypes.contains(EXTRACT_TYPE_PROP);

        String fallbackModelCode = resolveModelCode(taskId);
        Map<String, String> modelCodesByType = resolveExtractModelCodesByTypeFromSnapshot(taskId, fallbackModelCode);
        String characterModelCode = modelCodesByType.getOrDefault(EXTRACT_TYPE_CHARACTER, fallbackModelCode);
        String sceneModelCode = modelCodesByType.getOrDefault(EXTRACT_TYPE_SCENE, fallbackModelCode);
        String propModelCode = modelCodesByType.getOrDefault(EXTRACT_TYPE_PROP, fallbackModelCode);

        Map<String, String> agentCodes = resolveAgentCodes(taskId);

        sseManager.sendStepProgress(taskId, "init", 5, "init", "初始化提取任务", 1, 3);

        RightHandComicProject project = projectService.selectRightHandComicProjectById(projectId);

        sseManager.sendStepProgress(taskId, "loading_assets", 10, "load_assets", "加载已有资产库", 1, 1);
        ExistingAssetLib lib = helper.loadExistingAssets(projectId, null);

        RollingExtractProgress rollingProgress = loadRollingExtractProgress(taskId, dispatchToken);
        List<RpsAssetVO> allAssets = rollingProgress.enabled
                ? loadRollingCompletedAssets(rollingProgress, projectId, userId)
                : new ArrayList<>();

        if (needCharacter && !isTaskCancelled(taskId)) {
            String characterAgentCode = resolveAgentCodeForType(agentCodes, EXTRACT_TYPE_CHARACTER);
            if (Objects.equals(PROJECT_TYPE_SERIES, project.getProjectType())) {
                String extractScope = resolveExtractScopeFromTask(taskId);
                if (Objects.equals(EXTRACT_SCOPE_PROJECT_FULL, extractScope)) {
                    extractSeriesCharacters(
                            taskId,
                            projectId,
                            CHARACTER_GLOBAL_EPISODE_ID,
                            userId,
                            allAssets,
                            characterModelCode,
                            lib,
                            characterAgentCode,
                            rollingProgress);
                } else {
                    extractEpisodeIncrementalCharacters(
                            taskId,
                            projectId,
                            episodeId,
                            userId,
                            allAssets,
                            characterModelCode,
                            lib,
                            characterAgentCode,
                            rollingProgress);
                }
            } else {
                sseManager.sendStepProgress(taskId, "loading_script_char", 12, "load_script_char", "加载角色剧本", 1, 1);
                String characterScript = resolveCharacterScript(project, userId);
                if (StrUtil.isBlank(characterScript)) {
                    throw new ServiceException("剧本内容不能为空");
                }
                extractCharacters(
                        taskId,
                        characterScript,
                        lib,
                        projectId,
                        episodeId,
                        userId,
                        allAssets,
                        characterModelCode,
                        characterAgentCode,
                        rollingProgress);
            }
        }

        if (needCharacter && !isTaskCancelled(taskId)) {
            try {
                roleVoiceAutoBindService.autoBindForEpisode(projectId, episodeId, userId);
            } catch (Exception autoBindEx) {
                log.error(
                        "角色音色自动绑定失败（不影响提取）: projectId={}, episodeId={}, userId={}, err={}",
                        projectId,
                        episodeId,
                        userId,
                        autoBindEx.getMessage(),
                        autoBindEx);
            }
        }

        if (isTaskCancelled(taskId)) {
            log.info("提取任务被用户取消（角色阶段后），已提取{}个资产: taskId={}", allAssets.size(), taskId);
            return allAssets;
        }

        boolean extractScenesAndPropsSuccess = true;
        if (needScene || needProp) {
            sseManager.sendStepProgress(taskId, "loading_script_sp", 53, "load_script_sp", "加载场景道具剧本", 1, 1);
            String scenePropScript = helper.loadScriptContent(projectId, episodeId, userId);
            if (StrUtil.isBlank(scenePropScript)) {
                throw new ServiceException("剧本内容不能为空");
            }
            String sceneAgentCode = needScene ? resolveAgentCodeForType(agentCodes, EXTRACT_TYPE_SCENE) : null;
            String propAgentCode = needProp ? resolveAgentCodeForType(agentCodes, EXTRACT_TYPE_PROP) : null;
            extractScenesAndPropsSuccess = extractScenesAndProps(
                    taskId,
                    scenePropScript,
                    lib,
                    projectId,
                    episodeId,
                    userId,
                    allAssets,
                    needScene,
                    needProp,
                    sceneModelCode,
                    propModelCode,
                    sceneAgentCode,
                    propAgentCode,
                    rollingProgress);
        }

        if (isTaskCancelled(taskId)) {
            log.info("提取任务被用户取消（场景道具阶段后），已提取{}个资产: taskId={}", allAssets.size(), taskId);
            return allAssets;
        }

        if (!extractScenesAndPropsSuccess) {
            log.warn(
                    "资产提取部分完成（场景道具阶段有 chunk 失败）: projectId={}, 已提取{}个资产, 类型={}",
                    projectId,
                    allAssets.size(),
                    extractTypes);
            sseManager.sendProgress(taskId, "partial", 85, "提取部分完成，可继续生成");
            throw new PartialExtractionException("提取部分完成，可继续生成", allAssets);
        }

        helper.markScriptExtracted(projectId, episodeId, userId);

        sseManager.sendProgress(taskId, "done", 98, "提取完成");
        log.info("资产提取完成: projectId={}, 共提取{}个资产, 类型={}", projectId, allAssets.size(), extractTypes);
        return allAssets;
    }

    private String resolveExtractScope(String requestScope, String projectType, List<String> extractTypes) {
        if (!Objects.equals(PROJECT_TYPE_SERIES, projectType)) {
            return EXTRACT_SCOPE_EPISODE_INCREMENTAL;
        }
        String scope = StrUtil.blankToDefault(requestScope, EXTRACT_SCOPE_EPISODE_INCREMENTAL)
                .trim()
                .toUpperCase();
        if (!Objects.equals(EXTRACT_SCOPE_EPISODE_INCREMENTAL, scope)
                && !Objects.equals(EXTRACT_SCOPE_PROJECT_FULL, scope)) {
            log.info("提取范围非法: scope={}", requestScope);
            throw new ServiceException("提取范围有误");
        }
        boolean hasSceneOrProp = extractTypes.contains(EXTRACT_TYPE_SCENE) || extractTypes.contains(EXTRACT_TYPE_PROP);
        if (Objects.equals(EXTRACT_SCOPE_PROJECT_FULL, scope) && hasSceneOrProp) {
            log.info("全量扫描仅支持角色: extractTypes={}", extractTypes);
            throw new ServiceException("全量仅支持角色");
        }
        return scope;
    }

    private void validateAgentCodesAgainstExtractTypes(List<String> extractTypes, Map<String, String> agentCodes) {
        if (agentCodes == null || agentCodes.isEmpty()) {
            log.error("公用并行提取参数校验失败: agentCodes 为空");
            throw new ServiceException("智能体编码不能为空");
        }
        Set<String> typeSet = new TreeSet<>(extractTypes);
        Set<String> codeKeySet = new TreeSet<>(agentCodes.keySet());
        if (!Objects.equals(typeSet, codeKeySet)) {
            log.error("公用并行提取参数校验失败: extractTypes 与 agentCodes 不匹配, types={}, codes={}", typeSet, codeKeySet);
            throw new ServiceException("智能体与类型不匹配");
        }
        for (String type : extractTypes) {
            String agentCode = agentCodes.get(type);
            if (StrUtil.isBlank(agentCode)) {
                log.error("公用并行提取参数校验失败: type={} 对应 agentCode 为空", type);
                throw new ServiceException("智能体编码不能为空");
            }
            String expectedCategory = mapExtractTypeToBizCategory(type);
            if (StrUtil.isBlank(expectedCategory)) {
                log.error("公用并行提取参数校验失败: 未知 extractType={}", type);
                throw new ServiceException("提取类型无效: " + type);
            }
            RightHandAgent agent = rightHandAgentService.getByAgentCode(agentCode);
            if (Objects.isNull(agent)
                    || !Objects.equals(1, agent.getStatus())
                    || !Objects.equals(expectedCategory, agent.getBizCategoryCode())) {
                log.error(
                        "公用并行提取参数校验失败: 智能体业务分类不匹配, type={}, expected={}, agentCode={}, actualCategory={}",
                        type,
                        expectedCategory,
                        agentCode,
                        agent == null ? null : agent.getBizCategoryCode());
                throw new ServiceException("智能体业务分类不匹配: " + type + " -> " + agentCode);
            }
        }
    }

    private static String mapExtractTypeToBizCategory(String extractType) {
        if (EXTRACT_TYPE_CHARACTER.equals(extractType)) {
            return BIZ_CATEGORY_MAIN_CHARACTER_EXTRACT;
        }
        if (EXTRACT_TYPE_SCENE.equals(extractType)) {
            return BIZ_CATEGORY_MAIN_SCENE_EXTRACT;
        }
        if (EXTRACT_TYPE_PROP.equals(extractType)) {
            return BIZ_CATEGORY_MAIN_PROP_EXTRACT;
        }
        return null;
    }

    private void validateModel(String modelCode) {
        if (StrUtil.isBlank(modelCode)) {
            log.info("模型编码为空");
            throw new ServiceException("模型不能为空");
        }
        AiModelConfigVo modelConfig = aiModelConfigService.selectByModelCode(modelCode);
        if (Objects.isNull(modelConfig)) {
            log.info("模型不存在或不可用: modelCode={}", modelCode);
            throw new ServiceException("模型不存在");
        }
        if (!Objects.equals(MODEL_TYPE_TEXT, modelConfig.getModelType())) {
            log.info("模型类型不匹配: modelCode={}, modelType={}", modelCode, modelConfig.getModelType());
            throw new ServiceException("模型不可用");
        }
    }

    private Map<String, String> resolveExtractModelCodesByType(
            Long projectId,
            Long userId,
            List<String> extractTypes,
            Map<String, String> agentCodes,
            Map<String, String> requestedModels) {
        Map<String, String> result = new LinkedHashMap<>();
        for (String type : extractTypes) {
            ProjectGenConfigScene scene = mapExtractTypeToScene(type);
            if (scene == null) {
                log.error("提取模型解析失败: 未知 extractType={}", type);
                throw new ServiceException("提取类型不支持");
            }
            String reqAgent = agentCodes != null ? StrUtil.trim(agentCodes.get(type)) : null;
            String reqModel = requestedModels != null ? StrUtil.trim(requestedModels.get(type)) : null;
            cn.tolim.righthand.application.core.projectgenconfig.service.ResolvedSceneConfig resolved =
                    projectGenConfigResolver.resolve(projectId, userId, scene, reqAgent, reqModel, null, null);
            result.put(type, resolved.getModelCode());
        }
        return result;
    }

    private static ProjectGenConfigScene mapExtractTypeToScene(String extractType) {
        if (EXTRACT_TYPE_CHARACTER.equals(extractType)) {
            return ProjectGenConfigScene.CHARACTER_EXTRACT;
        }
        if (EXTRACT_TYPE_SCENE.equals(extractType)) {
            return ProjectGenConfigScene.SCENE_EXTRACT;
        }
        if (EXTRACT_TYPE_PROP.equals(extractType)) {
            return ProjectGenConfigScene.PROP_EXTRACT;
        }
        return null;
    }

    private String pickPrimaryModelCode(Map<String, String> modelCodesByType) {
        if (modelCodesByType == null || modelCodesByType.isEmpty()) {
            return "";
        }
        String c = modelCodesByType.get(EXTRACT_TYPE_CHARACTER);
        if (StrUtil.isNotBlank(c)) {
            return c;
        }
        String s = modelCodesByType.get(EXTRACT_TYPE_SCENE);
        if (StrUtil.isNotBlank(s)) {
            return s;
        }
        String p = modelCodesByType.get(EXTRACT_TYPE_PROP);
        if (StrUtil.isNotBlank(p)) {
            return p;
        }
        return "";
    }

    @Deprecated
    private String resolveExtractModelCode(String requestModelCode, Map<String, String> agentCodes) {
        RightHandAgent firstAgent = null;
        String firstAgentCode = null;
        if (agentCodes != null && !agentCodes.isEmpty()) {
            firstAgentCode = agentCodes.values().iterator().next();
            firstAgent = rightHandAgentService.getByAgentCode(firstAgentCode);
        }

        if (StrUtil.isNotBlank(requestModelCode)) {
            AiModelConfigVo modelConfig = aiModelConfigService.selectByModelCode(requestModelCode);
            if (Objects.isNull(modelConfig)) {
                log.info("用户指定模型不可用: requestModelCode={}", requestModelCode);
                throw new ServiceException("模型不存在");
            }
            if (!Objects.equals(MODEL_TYPE_TEXT, modelConfig.getModelType())) {
                log.info(
                        "用户指定模型类型不匹配: requestModelCode={}, actualType={}",
                        requestModelCode,
                        modelConfig.getModelType());
                throw new ServiceException("模型不可用");
            }
            assertModelInBizCategoryPool(requestModelCode, modelConfig.getId(), firstAgent, firstAgentCode);
            log.info("提取模型解析: 用户指定模型生效, modelCode={}", requestModelCode);
            return requestModelCode;
        }

        if (firstAgent != null && StrUtil.isNotBlank(firstAgent.getModelCode())) {
            String agentModelCode = firstAgent.getModelCode();
            AiModelConfigVo modelConfig = aiModelConfigService.selectByModelCode(agentModelCode);
            if (Objects.isNull(modelConfig)) {
                log.error("智能体配置的模型不可用: agentCode={}, modelCode={}", firstAgentCode, agentModelCode);
                throw new ServiceException("模型不存在");
            }
            if (!Objects.equals(MODEL_TYPE_TEXT, modelConfig.getModelType())) {
                log.error(
                        "智能体配置的模型类型不匹配: agentCode={}, modelCode={}, actualType={}",
                        firstAgentCode,
                        agentModelCode,
                        modelConfig.getModelType());
                throw new ServiceException("模型不可用");
            }
            assertModelInBizCategoryPool(agentModelCode, modelConfig.getId(), firstAgent, firstAgentCode);
            log.info("提取模型解析: 智能体默认模型生效, agentCode={}, modelCode={}", firstAgentCode, agentModelCode);
            return agentModelCode;
        }

        log.error("提取模型解析失败: 用户未传 modelCode 且智能体未配置默认模型, agentCodes={}", agentCodes);
        throw new ServiceException("模型未配置");
    }

    private void assertModelInBizCategoryPool(String modelCode, Long modelId, RightHandAgent agent, String agentCode) {
        if (agent == null || StrUtil.isBlank(agent.getBizCategoryCode())) {
            return;
        }
        String funcCode = agent.getBizCategoryCode();
        List<AiModelVO> pool = aiModelBusinessService.listAvailableModelsByFuncCode(funcCode);
        if (CollectionUtil.isEmpty(pool)) {
            log.error(
                    "提取模型解析失败: 业务分类对应的功能配置不存在或可选模型为空, agentCode={}, bizCategoryCode={}, modelCode={}",
                    agentCode,
                    funcCode,
                    modelCode);
            throw new ServiceException("模型未配置");
        }
        boolean inPool = pool.stream().anyMatch(m -> Objects.equals(modelId, m.getId()));
        if (!inPool) {
            log.error(
                    "提取模型解析失败: 模型不在业务分类可选池内, agentCode={}, bizCategoryCode={}, modelCode={}, poolSize={}",
                    agentCode,
                    funcCode,
                    modelCode,
                    pool.size());
            throw new ServiceException("模型不可用");
        }
    }

    private String resolveAgentScopedModel(String requestModelCode, RightHandAgent agent, String expectedType) {
        if (Objects.isNull(agent)) {
            log.error("解析智能体模型失败: agent 为空");
            throw new ServiceException("智能体不存在");
        }

        if (StrUtil.isNotBlank(requestModelCode)) {
            AiModelConfigVo modelConfig = aiModelConfigService.selectByModelCode(requestModelCode);
            if (Objects.isNull(modelConfig)) {
                log.info("用户指定模型不可用: agentCode={}, requestModelCode={}", agent.getAgentCode(), requestModelCode);
                throw new ServiceException("模型不存在");
            }
            if (!Objects.equals(expectedType, modelConfig.getModelType())) {
                log.info(
                        "用户指定模型类型不匹配: agentCode={}, requestModelCode={}, actualType={}, expected={}",
                        agent.getAgentCode(),
                        requestModelCode,
                        modelConfig.getModelType(),
                        expectedType);
                throw new ServiceException("模型不可用");
            }
            assertModelInBizCategoryPool(requestModelCode, modelConfig.getId(), agent, agent.getAgentCode());
            log.info("智能体模型解析: 用户指定模型生效, agentCode={}, modelCode={}", agent.getAgentCode(), requestModelCode);
            return requestModelCode;
        }

        String agentModelCode = agent.getModelCode();
        if (StrUtil.isBlank(agentModelCode)) {
            log.error("智能体未配置默认模型: agentCode={}", agent.getAgentCode());
            throw new ServiceException("模型未配置");
        }
        AiModelConfigVo modelConfig = aiModelConfigService.selectByModelCode(agentModelCode);
        if (Objects.isNull(modelConfig)) {
            log.error("智能体配置的模型不可用: agentCode={}, modelCode={}", agent.getAgentCode(), agentModelCode);
            throw new ServiceException("模型不存在");
        }
        if (!Objects.equals(expectedType, modelConfig.getModelType())) {
            log.error(
                    "智能体配置的模型类型不匹配: agentCode={}, modelCode={}, actualType={}, expected={}",
                    agent.getAgentCode(),
                    agentModelCode,
                    modelConfig.getModelType(),
                    expectedType);
            throw new ServiceException("模型不可用");
        }
        assertModelInBizCategoryPool(agentModelCode, modelConfig.getId(), agent, agent.getAgentCode());
        log.info("智能体模型解析: 智能体默认模型生效, agentCode={}, modelCode={}", agent.getAgentCode(), agentModelCode);
        return agentModelCode;
    }

    private void validateImageModel(String modelCode) {
        if (StrUtil.isBlank(modelCode)) {
            log.info("图片模型编码为空");
            throw new ServiceException("模型不能为空");
        }
        AiModelConfigVo modelConfig = aiModelConfigService.selectByModelCode(modelCode);
        if (Objects.isNull(modelConfig)) {
            log.info("图片模型不存在或不可用: modelCode={}", modelCode);
            throw new ServiceException("模型不存在");
        }
        if (!Objects.equals(MODEL_TYPE_IMAGE, modelConfig.getModelType())) {
            log.info("图片模型类型不匹配: modelCode={}, modelType={}", modelCode, modelConfig.getModelType());
            throw new ServiceException("模型不可用");
        }
    }

    private ExtractModelBillingEstimate estimateExtractCost(Long taskId, String modelCode, List<String> extractTypes) {
        AiModelConfigVo modelConfig = aiModelConfigService.selectByModelCode(modelCode);
        if (Objects.isNull(modelConfig)) {
            return new ExtractModelBillingEstimate(
                    BigDecimal.ZERO,
                    List.of(new ExtractCallBillingEstimate(
                            "unknown", null, BillingCalcResult.fixed(BigDecimal.ZERO, null), modelConfig)));
        }

        ExtractInputEstimate inputEstimate = estimateExtractInput(taskId, extractTypes, modelCode);
        return estimateExtractCostFromInput("taskId=" + taskId, modelConfig, inputEstimate);
    }

    private ExtractModelBillingEstimate estimateExtractCost(
            ExtractPlanningContext context, String modelCode, List<String> extractTypes) {
        AiModelConfigVo modelConfig = aiModelConfigService.selectByModelCode(modelCode);
        if (Objects.isNull(modelConfig)) {
            throw new ServiceException("模型不存在");
        }
        ExtractInputEstimate inputEstimate = estimateExtractInput(context, extractTypes, modelCode);
        return estimateExtractCostFromInput("quote", modelConfig, inputEstimate);
    }

    private ExtractModelBillingEstimate estimateExtractCostFromInput(
            String trace, AiModelConfigVo modelConfig, ExtractInputEstimate inputEstimate) {
        List<ExtractCallBillingEstimate> callEstimates = new ArrayList<>();
        BigDecimal totalAmount = BigDecimal.ZERO;
        for (ExtractCallInputEstimate callInput : inputEstimate.calls()) {
            AiModelConfigVo callModel = aiModelConfigService.selectForBusiness(
                    modelConfig.getModelCode(), mapExtractTypeToBizCategory(callInput.extractType()), null);
            if (callModel == null) {
                log.info(
                        "提取报价的业务模型不可用: modelCode={}, extractType={}",
                        modelConfig.getModelCode(),
                        callInput.extractType());
                throw new ServiceException("业务模型不可用");
            }
            BillingCalcResult result = estimateExtractCallCost(trace, callModel, callInput.inputChars());
            callEstimates.add(
                    new ExtractCallBillingEstimate(callInput.extractType(), callInput.callSlot(), result, callModel));
            totalAmount = totalAmount.add(defaultAmount(result.getAmount()));
        }
        log.info(
                "逐调用预估提取费用完成: trace={}, modelCode={}, calls={}, amount={}",
                trace,
                modelConfig.getModelCode(),
                callEstimates.size(),
                totalAmount);
        return new ExtractModelBillingEstimate(totalAmount, callEstimates);
    }

    private BillingCalcResult estimateExtractCallCost(String trace, AiModelConfigVo modelConfig, int inputChars) {
        int estimatedOutputChars = BillingConstants.DEFAULT_ESTIMATED_OUTPUT_CHARS;
        Map<String, Object> params = new HashMap<>();
        params.put("inputChars", inputChars);
        params.put("inputTokens", BillingConstants.charsToTokens(inputChars));
        params.put("outputTokens", BillingConstants.charsToTokens(estimatedOutputChars));
        params.put("estimatedOutputChars", estimatedOutputChars);
        params.put("totalChars", inputChars + estimatedOutputChars);
        helper.applyLlmBillingLimits(params, 1);
        BillingCalcResult result =
                billingAmountCalculator.calculatePreHoldAmount(modelConfig, new BillingInput("TEXT", params));
        if (result.isMatched()) {
            MeterType meterType = Objects.isNull(result.getSnapshot())
                    ? null
                    : MeterType.of(result.getSnapshot().getMeterType());
            boolean fixedBilling = BillingMode.of(modelConfig.getBillingMode()) == BillingMode.FIXED;
            if (!fixedBilling
                    && Objects.nonNull(meterType)
                    && meterType != MeterType.TOKEN
                    && meterType != MeterType.SKU_PACKAGE) {
                log.error(
                        "资产提取计费口径错误: trace={}, modelCode={}, meterType={}",
                        trace,
                        modelConfig.getModelCode(),
                        meterType);
                throw new ServiceException("计费配置错误");
            }
            return result;
        }

        BigDecimal rawUnitPrice =
                Objects.nonNull(modelConfig.getCostCredits()) ? modelConfig.getCostCredits() : BigDecimal.ZERO;
        BigDecimal unitPrice = billingPriceMultiplierService.apply(rawUnitPrice, modelConfig.getBillingMultiplier());
        if (Boolean.TRUE.equals(modelConfig.getIsFree())) {
            return buildFreeFixedFallback(modelConfig, params, rawUnitPrice, unitPrice, MeterType.TOKEN);
        }
        log.warn(
                "提取单次调用SKU未命中，按固定价兜底: trace={}, modelCode={}, inputChars={}, amount={}",
                trace,
                modelConfig.getModelCode(),
                inputChars,
                unitPrice);
        return BillingCalcResult.fixed(unitPrice, null);
    }

    private record ExtractCallBillingEstimate(
            String extractType, String callSlot, BillingCalcResult result, AiModelConfigVo modelConfig) {}

    private record ExtractModelBillingEstimate(BigDecimal amount, List<ExtractCallBillingEstimate> callEstimates) {}

    private ExtractBillingPlan buildExtractBillingPlan(
            ExtractPlanningContext context, List<String> extractTypes, Map<String, String> modelCodesByType) {
        Map<String, List<String>> extractTypesByModel = new LinkedHashMap<>();
        for (String extractType : extractTypes) {
            String modelCode = modelCodesByType.get(extractType);
            if (StrUtil.isBlank(modelCode)) {
                throw new ServiceException("模型不能为空");
            }
            extractTypesByModel
                    .computeIfAbsent(modelCode, key -> new ArrayList<>())
                    .add(extractType);
        }
        BigDecimal totalAmount = BigDecimal.ZERO;
        int totalCalls = 0;
        List<ExtractModelBillingPlan> models = new ArrayList<>(extractTypesByModel.size());
        for (Map.Entry<String, List<String>> entry : extractTypesByModel.entrySet()) {
            AiModelConfigVo modelConfig = aiModelConfigService.selectByModelCode(entry.getKey());
            if (modelConfig == null) {
                throw new ServiceException("模型不存在");
            }
            ExtractModelBillingEstimate estimate = estimateExtractCost(context, entry.getKey(), entry.getValue());
            totalCalls += estimate.callEstimates().size();
            if (totalCalls > 100) {
                throw new ServiceException("批量过多");
            }
            BigDecimal amount = defaultAmount(estimate.amount());
            totalAmount = totalAmount.add(amount);
            models.add(new ExtractModelBillingPlan(
                    entry.getKey(),
                    List.copyOf(entry.getValue()),
                    modelConfig,
                    List.copyOf(estimate.callEstimates()),
                    amount));
        }
        return new ExtractBillingPlan(List.copyOf(models), totalAmount);
    }

    private ExtractBillingEstimate serializeExtractBillingPlan(ExtractBillingPlan plan, long usageStartMediaTaskId) {
        List<Map<String, Object>> items = new ArrayList<>(plan.models().size());
        for (ExtractModelBillingPlan model : plan.models()) {
            int expectedCallCount = Math.max(1, model.calls().size());
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("modelCode", model.modelCode());
            item.put("extractTypes", model.extractTypes());
            item.put("billingGranularity", "PER_CALL");
            item.put("preHoldAmount", model.preHoldAmount());
            item.put("expectedCallCount", expectedCallCount);
            item.put(
                    "unitPreHoldAmount",
                    model.preHoldAmount()
                            .divide(BigDecimal.valueOf(expectedCallCount), 12, java.math.RoundingMode.HALF_UP));
            List<Map<String, Object>> calls = new ArrayList<>(model.calls().size());
            BillingSnapshot pricingSnapshot = null;
            int callIndex = 0;
            for (ExtractCallBillingEstimate call : model.calls()) {
                BillingCalcResult result = call.result();
                Map<String, Object> callItem = new LinkedHashMap<>();
                callItem.put("callIndex", callIndex++);
                callItem.put("extractType", call.extractType());
                if (StrUtil.isNotBlank(call.callSlot())) {
                    callItem.put("callSlot", call.callSlot());
                }
                callItem.put("preHoldAmount", defaultAmount(result.getAmount()));
                if (StrUtil.isNotBlank(result.getSkuCode())) {
                    callItem.put("skuCode", result.getSkuCode());
                    callItem.put("skuName", result.getSkuName());
                }
                BillingSnapshot snapshot = result.getSnapshot();
                if (snapshot != null) {
                    callItem.put("isFree", Boolean.TRUE.equals(snapshot.getIsFree()));
                    callItem.put("meterType", snapshot.getMeterType());
                    callItem.put("estimatedInputTokens", snapshot.getEstimatedInputTokens());
                    callItem.put("estimatedOutputTokens", snapshot.getEstimatedOutputTokens());
                    if (pricingSnapshot == null) {
                        pricingSnapshot = snapshot;
                    }
                }
                calls.add(callItem);
            }
            item.put("callEstimates", calls);
            if (pricingSnapshot != null) {
                item.put("isFree", Boolean.TRUE.equals(pricingSnapshot.getIsFree()));
                item.put("snapshot", pricingSnapshot);
            }
            items.add(item);
        }
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("batchType", BILLING_BATCH_TYPE_MULTI_MODEL_EXTRACT);
        snapshot.put("billingGranularity", "PER_CALL");
        snapshot.put("itemCount", items.size());
        snapshot.put("preHoldAmount", plan.preHoldAmount());
        snapshot.put("usageStartMediaTaskId", Math.max(0L, usageStartMediaTaskId));
        snapshot.put("items", items);
        return new ExtractBillingEstimate(plan.preHoldAmount(), JSONUtil.toJsonStr(snapshot));
    }

    private record ExtractModelBillingPlan(
            String modelCode,
            List<String> extractTypes,
            AiModelConfigVo modelConfig,
            List<ExtractCallBillingEstimate> calls,
            BigDecimal preHoldAmount) {}

    private record ExtractBillingPlan(List<ExtractModelBillingPlan> models, BigDecimal preHoldAmount) {}

    private record ExtractResumePlan(
            RightHandExtractTask task, ExtractBillingPlan billingPlan, ExtractBillingEstimate billingEstimate) {}

    private ExtractResumePlan prepareExtractResumePlan(Long taskId, Long userId) {
        RightHandExtractTask task = requireExtractResumeTask(taskId, userId);
        List<String> extractTypes = resolveExtractTypes(taskId);
        Map<String, String> modelCodesByType = resolveExtractModelCodesByTypeFromSnapshot(taskId, task.getModelCode());
        ExtractPlanningContext context = new ExtractPlanningContext(
                task.getProjectId(),
                task.getEpisodeId(),
                task.getUserId(),
                resolveExtractScopeFromTask(taskId),
                Map.copyOf(resolveAgentCodes(taskId)));
        ExtractBillingPlan fullPlan =
                buildExtractBillingPlan(context, List.copyOf(extractTypes), Map.copyOf(modelCodesByType));
        Set<String> completedSlots = readCompletedExtractCallSlots(task);
        List<ExtractModelBillingPlan> remainingModels = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (ExtractModelBillingPlan model : fullPlan.models()) {
            List<ExtractCallBillingEstimate> remainingCalls = model.calls().stream()
                    .filter(call -> StrUtil.isBlank(call.callSlot()) || !completedSlots.contains(call.callSlot()))
                    .toList();
            if (remainingCalls.isEmpty()) {
                continue;
            }
            BigDecimal amount = remainingCalls.stream()
                    .map(ExtractCallBillingEstimate::result)
                    .map(BillingCalcResult::getAmount)
                    .filter(Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            remainingModels.add(new ExtractModelBillingPlan(
                    model.modelCode(), model.extractTypes(), model.modelConfig(), List.copyOf(remainingCalls), amount));
            total = total.add(amount);
        }
        ExtractBillingPlan remainingPlan = new ExtractBillingPlan(List.copyOf(remainingModels), total);
        long watermark = extractBillingService.findLatestExtractMediaTaskId(taskId);
        return new ExtractResumePlan(task, remainingPlan, serializeExtractBillingPlan(remainingPlan, watermark));
    }

    private RightHandExtractTask requireExtractResumeTask(Long taskId, Long userId) {
        if (taskId == null) {
            throw new ServiceException("任务不能为空");
        }
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (task == null || !DEL_FLAG_NORMAL.equals(task.getDelFlag()) || !Objects.equals(userId, task.getUserId())) {
            throw new ServiceException("任务不存在");
        }
        if (!TASK_TYPE_ASSET_EXTRACT.equals(task.getTaskType())) {
            throw new ServiceException("任务类型不支持续生");
        }
        if (!TASK_STATUS_PARTIAL_FAILED.equals(task.getStatus()) && !TASK_STATUS_CANCELLED.equals(task.getStatus())) {
            throw new ServiceException("任务状态不支持续生");
        }
        if (task.getCreateTime() != null
                && System.currentTimeMillis() - task.getCreateTime().getTime() > 24L * 3600_000L) {
            throw new ServiceException("任务已过期，请重新发起");
        }
        return task;
    }

    private Set<String> readCompletedExtractCallSlots(RightHandExtractTask task) {
        if (StrUtil.isBlank(task.getInputSnapshot())
                || !task.getInputSnapshot().trim().startsWith("{")) {
            return Set.of();
        }
        try {
            JsonNode completed = OBJECT_MAPPER.readTree(task.getInputSnapshot()).get(ROLLING_TEXT_CALL_RESULTS_KEY);
            if (completed == null || !completed.isObject()) {
                return Set.of();
            }
            LinkedHashSet<String> slots = new LinkedHashSet<>();
            completed.fieldNames().forEachRemaining(slots::add);
            return Set.copyOf(slots);
        } catch (Exception e) {
            log.error("资产提取续跑水位解析失败: taskId={}", task.getId(), e);
            throw new ServiceException("任务数据异常");
        }
    }

    @Override
    public BillingQuoteVO quoteResumeExtract(Long taskId, Long userId) {
        ExtractResumePlan plan = prepareExtractResumePlan(taskId, userId);
        if (plan.billingPlan().models().isEmpty()) {
            return billingQuoteAssembler.zero("TASK_RESUME", "本轮无模型费用");
        }
        List<BillingQuoteVO> items = new ArrayList<>();
        for (ExtractModelBillingPlan model : plan.billingPlan().models()) {
            for (ExtractCallBillingEstimate call : model.calls()) {
                items.add(billingQuoteAssembler.single("TASK_RESUME", call.modelConfig(), call.result(), 1));
            }
        }
        return billingQuoteAssembler.aggregate("TASK_RESUME", items);
    }

    private BigDecimal defaultAmount(BigDecimal amount) {
        return Objects.nonNull(amount) ? amount : BigDecimal.ZERO;
    }

    private record ExtractBillingEstimate(BigDecimal amount, String snapshotJson) {}

    private static String formBusinessFunction(String assetType) {
        if (ASSET_TYPE_CHARACTER.equals(assetType)) return BIZ_CATEGORY_MAIN_CHARACTER_FORM;
        if (ASSET_TYPE_SCENE.equals(assetType)) return "main_scene_form";
        if (ASSET_TYPE_PROP.equals(assetType)) return "main_prop_form";
        throw new ServiceException("资产类型不支持");
    }

    private BillingCalcResult estimateFormGenerateCost(Long taskId, RightHandRolePropScene asset, String modelCode) {
        AiModelConfigVo modelConfig =
                aiModelConfigService.selectForBusiness(modelCode, formBusinessFunction(asset.getAssetType()), null);
        if (modelConfig == null) {
            log.info("形态报价的业务模型不可用: modelCode={}, assetType={}", modelCode, asset.getAssetType());
            throw new ServiceException("业务模型不可用");
        }

        int totalInputChars = estimateFormGenerateInputChars(asset, modelCode);
        if (totalInputChars <= 0) {
            log.info(
                    "形态生成费用预估: 资产数据不足, taskId={}, assetId={}, assetType={}",
                    taskId,
                    asset.getId(),
                    asset.getAssetType());
            return BillingCalcResult.fixed(BigDecimal.ZERO, null);
        }

        int expectedVariants = estimateFormAppearanceCount(asset);
        int estimatedOutputChars = Math.max(1, expectedVariants) * BillingConstants.DEFAULT_ESTIMATED_OUTPUT_CHARS;

        Map<String, Object> params = new HashMap<>();
        params.put("inputChars", totalInputChars);
        params.put("inputTokens", BillingConstants.charsToTokens(totalInputChars));
        params.put("outputTokens", BillingConstants.charsToTokens(estimatedOutputChars));
        params.put("estimatedOutputChars", estimatedOutputChars);
        params.put("totalChars", totalInputChars + estimatedOutputChars);
        helper.applyLlmBillingLimits(params, 1);
        BillingInput billingInput = new BillingInput("TEXT", params);

        BillingCalcResult result = billingAmountCalculator.calculatePreHoldAmount(modelConfig, billingInput);
        if (result.isMatched()) {
            log.info(
                    "形态生成SKU预估费用: taskId={}, assetId={}, assetType={}, skuCode={}, amount={}, inputChars={}, expectedVariants={}",
                    taskId,
                    asset.getId(),
                    asset.getAssetType(),
                    result.getSkuCode(),
                    result.getAmount(),
                    totalInputChars,
                    expectedVariants);
            return result;
        }

        BigDecimal rawUnitPrice =
                Objects.nonNull(modelConfig.getCostCredits()) ? modelConfig.getCostCredits() : BigDecimal.ZERO;
        BigDecimal unitPrice = billingPriceMultiplierService.apply(rawUnitPrice, modelConfig.getBillingMultiplier());
        if (Boolean.TRUE.equals(modelConfig.getIsFree())) {
            MeterType meterType = Objects.equals(MODEL_TYPE_IMAGE, modelConfig.getModelType())
                    ? MeterType.PER_IMAGE
                    : MeterType.TOKEN;
            return buildFreeFixedFallback(modelConfig, params, rawUnitPrice, unitPrice, meterType);
        }
        log.info(
                "形态生成FIXED预估费用: taskId={}, assetId={}, assetType={}, unitPrice={}, inputChars={}, expectedVariants={}",
                taskId,
                asset.getId(),
                asset.getAssetType(),
                unitPrice,
                totalInputChars,
                expectedVariants);
        return BillingCalcResult.fixed(unitPrice, null);
    }

    private BillingCalcResult buildFreeFixedFallback(
            AiModelConfigVo modelConfig,
            Map<String, Object> params,
            BigDecimal rawUnitPrice,
            BigDecimal displayUnitPrice,
            MeterType meterType) {
        BillingSnapshot snapshot = new BillingSnapshot();
        snapshot.setModelId(modelConfig.getId());
        snapshot.setModelName(modelConfig.getModelCode());
        snapshot.setModelType(StrUtil.blankToDefault(modelConfig.getModelType(), MODEL_TYPE_TEXT)
                .toUpperCase());
        snapshot.setMeterType(meterType.name());
        snapshot.setBillingMode(BillingMode.FIXED.name());
        snapshot.setBillingVersion(modelConfig.getBillingVersion());
        snapshot.setIsFree(Boolean.TRUE);
        snapshot.setRequestParams(params);
        snapshot.setUnitPrice(displayUnitPrice);
        snapshot.setBaseAmount(rawUnitPrice);
        snapshot.setModelBillingMultiplier(
                billingPriceMultiplierService.resolveModelMultiplier(modelConfig.getBillingMultiplier()));
        snapshot.setGlobalBillingMultiplier(billingPriceMultiplierService.getGlobalMultiplier());
        snapshot.setFinalBillingMultiplier(
                snapshot.getModelBillingMultiplier().multiply(snapshot.getGlobalBillingMultiplier()));
        snapshot.setPreHoldAmount(BigDecimal.ZERO);
        return BillingCalcResult.fixed(BigDecimal.ZERO, snapshot);
    }

    private int estimateFormAppearanceCount(RightHandRolePropScene asset) {
        String expectedAppearances = asset.getExpectedAppearances();
        if (StrUtil.isBlank(expectedAppearances)) {
            return 1;
        }
        try {
            JsonNode parsed = OBJECT_MAPPER.readTree(expectedAppearances);
            if (parsed != null && parsed.isArray() && !parsed.isEmpty()) {
                return parsed.size();
            }
        } catch (Exception e) {
            log.warn("形态生成预估appearance数量解析失败, assetId={}", asset.getId(), e);
        }
        return 1;
    }

    private int estimateFormGenerateInputChars(RightHandRolePropScene asset, String modelCode) {
        if (Objects.isNull(asset)) {
            return 0;
        }
        if (Objects.equals(ASSET_TYPE_CHARACTER, asset.getAssetType())) {
            if (StrUtil.isBlank(asset.getProfileData())) {
                return 0;
            }
            Map<String, String> inputs = buildVisualStylistInputs(asset);
            return helper.estimateLlmInputCharsWithInputs(
                    helper.loadPromptByNameReadOnly(PROMPT_NAME_VISUAL_STYLIST), inputs, modelCode);
        }
        if (Objects.equals(ASSET_TYPE_SCENE, asset.getAssetType())) {
            if (StrUtil.isNotBlank(asset.getIntroduction())) {
                return helper.estimateLlmInputCharsWithInputs(
                        helper.loadPromptByNameReadOnly("right_hand_scene_stylist"),
                        collectSceneStylistInputs(asset),
                        modelCode);
            }
        }
        if (Objects.equals(ASSET_TYPE_PROP, asset.getAssetType())) {
            if (StrUtil.isNotBlank(asset.getIntroduction())) {
                return helper.estimateLlmInputCharsWithInputs(
                        helper.loadPromptByNameReadOnly("right_hand_prop_stylist"),
                        collectPropStylistVariables(asset),
                        modelCode);
            }
        }
        if (StrUtil.isBlank(asset.getSummary())) {
            return 0;
        }
        return helper.estimateLlmInputChars(
                buildScenePropSystemPrompt(asset.getAssetType()), buildScenePropUserContent(asset), modelCode);
    }

    private String buildScenePropSystemPrompt(String assetType) {
        String typeLabel = Objects.equals(ASSET_TYPE_SCENE, assetType) ? "场景" : "道具";
        String focusHint =
                Objects.equals(ASSET_TYPE_SCENE, assetType) ? "空间布局、光线氛围、色调风格、关键物件摆放" : "外观特征、材质质感、颜色光泽、尺寸比例";
        return "你是一个专业的视觉描述生成器。请根据以下" + typeLabel + "信息，"
                + "生成一段适合用于AI绘图的详细视觉描述。"
                + "描述应包含" + typeLabel + "的" + focusHint + "等画面要素。"
                + "请直接输出描述文本，不要包含JSON格式。";
    }

    private String buildScenePropUserContent(RightHandRolePropScene asset) {
        String typeLabel = Objects.equals(ASSET_TYPE_SCENE, asset.getAssetType()) ? "场景" : "道具";
        StringBuilder sb = new StringBuilder();
        sb.append(typeLabel).append("名称: ").append(asset.getName()).append("\n");
        if (StrUtil.isNotBlank(asset.getSummary())) {
            sb.append(typeLabel).append("简要说明: ").append(asset.getSummary()).append("\n");
        }
        if (StrUtil.isNotBlank(asset.getIntroduction())) {
            sb.append(typeLabel)
                    .append("详细描述:\n")
                    .append(asset.getIntroduction())
                    .append("\n");
        }
        return sb.toString();
    }

    private ExtractInputEstimate estimateExtractInput(Long taskId, List<String> extractTypes, String modelCode) {
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (Objects.isNull(task)) {
            return new ExtractInputEstimate(List.of(new ExtractCallInputEstimate("unknown", null, 0)));
        }
        RightHandComicProject project = projectService.selectRightHandComicProjectById(task.getProjectId());
        if (Objects.isNull(project)) {
            return new ExtractInputEstimate(List.of(new ExtractCallInputEstimate("unknown", null, 0)));
        }
        ExtractPlanningContext context = new ExtractPlanningContext(
                task.getProjectId(),
                task.getEpisodeId(),
                task.getUserId(),
                resolveExtractScopeFromTask(taskId),
                Map.copyOf(resolveAgentCodes(taskId)));
        return estimateExtractInput(context, extractTypes, modelCode);
    }

    private ExtractInputEstimate estimateExtractInput(
            ExtractPlanningContext context, List<String> extractTypes, String modelCode) {
        RightHandComicProject project = projectService.selectRightHandComicProjectById(context.projectId());
        if (Objects.isNull(project)) {
            return new ExtractInputEstimate(List.of(new ExtractCallInputEstimate("unknown", null, 0)));
        }
        Map<String, String> agentCodes = context.agentCodes();
        ExistingAssetLib lib = helper.loadExistingAssets(context.projectId(), null);
        List<ExtractCallInputEstimate> calls = new ArrayList<>();

        if (extractTypes.contains(EXTRACT_TYPE_CHARACTER)) {
            String agentCode = resolveAgentCodeForType(agentCodes, EXTRACT_TYPE_CHARACTER);
            String promptTemplate =
                    helper.loadPromptByNameReadOnly(StrUtil.blankToDefault(agentCode, PROMPT_NAME_CASTING));
            String charactersLibInfo = helper.loadCharactersLibInfo(context.projectId());
            String charactersLibName = lib.getCharacterNamesJoined();
            boolean seriesFullScan = Objects.equals(PROJECT_TYPE_SERIES, project.getProjectType())
                    && Objects.equals(EXTRACT_SCOPE_PROJECT_FULL, context.extractScope());
            String characterStage = seriesFullScan
                    ? "character_series"
                    : Objects.equals(PROJECT_TYPE_SERIES, project.getProjectType())
                            ? "character_incremental"
                            : "character";
            List<String> characterScripts;
            if (seriesFullScan) {
                characterScripts = helper.loadGroupedScriptsContent(
                        context.projectId(), SERIES_EPISODE_GROUP_SIZE, context.userId());
            } else if (Objects.equals(PROJECT_TYPE_SERIES, project.getProjectType())) {
                characterScripts = List.of(StrUtil.nullToEmpty(
                        helper.loadScriptContent(context.projectId(), context.episodeId(), context.userId())));
            } else {
                characterScripts = List.of(StrUtil.nullToEmpty(resolveCharacterScript(project, context.userId())));
            }
            Map<String, Integer> sourceOccurrences = new HashMap<>();
            for (String script : characterScripts) {
                for (String chunk : helper.chunkContent(StrUtil.nullToEmpty(script), CHUNK_SIZE_CHARACTER)) {
                    Map<String, String> inputs = new LinkedHashMap<>();
                    inputs.put("input", chunk);
                    inputs.put("characters_lib_info", charactersLibInfo);
                    inputs.put("characters_lib_name", charactersLibName);
                    int inputChars = helper.estimateLlmInputCharsWithInputs(promptTemplate, inputs, modelCode);
                    String callSlot = buildStableAssetChunkSlot(characterStage, chunk, sourceOccurrences);
                    calls.add(new ExtractCallInputEstimate(EXTRACT_TYPE_CHARACTER, callSlot, inputChars));
                }
            }
        }

        if (extractTypes.contains(EXTRACT_TYPE_SCENE) || extractTypes.contains(EXTRACT_TYPE_PROP)) {
            String script = helper.loadScriptContent(context.projectId(), context.episodeId(), context.userId());
            List<String> chunks = helper.chunkContent(StrUtil.nullToEmpty(script), CHUNK_SIZE_SCENE_PROP);
            String sceneTemplate = extractTypes.contains(EXTRACT_TYPE_SCENE)
                    ? helper.loadPromptByNameReadOnly(StrUtil.blankToDefault(
                            resolveAgentCodeForType(agentCodes, EXTRACT_TYPE_SCENE), PROMPT_NAME_SCENE))
                    : null;
            String propTemplate = extractTypes.contains(EXTRACT_TYPE_PROP)
                    ? helper.loadPromptByNameReadOnly(StrUtil.blankToDefault(
                            resolveAgentCodeForType(agentCodes, EXTRACT_TYPE_PROP), PROMPT_NAME_PROP))
                    : null;
            Map<String, Integer> sourceOccurrences = new HashMap<>();
            for (String chunk : chunks) {
                String sourceSlot = buildStableAssetChunkSlot("source", chunk, sourceOccurrences);
                String sourceIdentity = sourceSlot.substring("stage=source,".length());
                if (StrUtil.isNotBlank(sceneTemplate)) {
                    Map<String, String> inputs = new LinkedHashMap<>();
                    inputs.put("input", chunk);
                    inputs.put("locations_lib_name", lib.getSceneNamesJoined());
                    int inputChars = helper.estimateLlmInputCharsWithInputs(sceneTemplate, inputs, modelCode);
                    calls.add(new ExtractCallInputEstimate(
                            EXTRACT_TYPE_SCENE, "stage=scene," + sourceIdentity, inputChars));
                }
                if (StrUtil.isNotBlank(propTemplate)) {
                    Map<String, String> inputs = new LinkedHashMap<>();
                    inputs.put("input", chunk);
                    inputs.put("props_lib_name", lib.getPropNamesJoined());
                    int inputChars = helper.estimateLlmInputCharsWithInputs(propTemplate, inputs, modelCode);
                    calls.add(new ExtractCallInputEstimate(
                            EXTRACT_TYPE_PROP, "stage=prop," + sourceIdentity, inputChars));
                }
            }
        }
        if (calls.isEmpty()) {
            calls.add(new ExtractCallInputEstimate("unknown", null, 0));
        }
        return new ExtractInputEstimate(List.copyOf(calls));
    }

    private record ExtractCallInputEstimate(String extractType, String callSlot, int inputChars) {}

    private record ExtractInputEstimate(List<ExtractCallInputEstimate> calls) {}

    private record ExtractPlanningContext(
            Long projectId, Long episodeId, Long userId, String extractScope, Map<String, String> agentCodes) {}

    private RightHandComicProject validateProject(Long projectId, Long userId) {
        RightHandComicProject project = projectService.getOne(Wrappers.<RightHandComicProject>lambdaQuery()
                .select(
                        RightHandComicProject::getId, RightHandComicProject::getProjectType,
                        RightHandComicProject::getVideoStyleType, RightHandComicProject::getVideoStyleValue)
                .eq(RightHandComicProject::getId, projectId)
                .eq(RightHandComicProject::getUserId, userId)
                .eq(RightHandComicProject::getDelFlag, DEL_FLAG_NORMAL));
        if (Objects.isNull(project)) {
            log.info("项目不存在或无权操作, projectId={}, userId={}", projectId, userId);
            throw new ServiceException("项目不存在");
        }
        return project;
    }

    private RightHandComicProject lockProjectForExtract(Long projectId, Long userId) {
        RightHandComicProject project = projectService.getOne(Wrappers.<RightHandComicProject>lambdaQuery()
                .select(
                        RightHandComicProject::getId, RightHandComicProject::getProjectType,
                        RightHandComicProject::getVideoStyleType, RightHandComicProject::getVideoStyleValue)
                .eq(RightHandComicProject::getId, projectId)
                .eq(RightHandComicProject::getUserId, userId)
                .eq(RightHandComicProject::getDelFlag, DEL_FLAG_NORMAL)
                .last("FOR UPDATE"));
        if (Objects.isNull(project)) {
            log.info("锁定提取项目失败，项目不存在: projectId={}, userId={}", projectId, userId);
            throw new ServiceException("项目不存在");
        }
        return project;
    }

    private void requireProjectStyle(RightHandComicProject project) {
        if (Objects.isNull(project)) {
            throw new ServiceException("项目不存在");
        }
        if (StrUtil.isBlank(project.getVideoStyleType()) || StrUtil.isBlank(project.getVideoStyleValue())) {
            log.info(
                    "项目未设置视频风格: projectId={}, styleType={}, styleValue={}",
                    project.getId(),
                    project.getVideoStyleType(),
                    project.getVideoStyleValue());
            throw new ServiceException("请选择风格");
        }
    }

    private Long resolveEpisodeId(
            Long requestEpisodeId, RightHandComicProject project, List<String> extractTypes, String extractScope) {
        if (Objects.equals(PROJECT_TYPE_MOVIE, project.getProjectType())) {
            return 0L;
        }
        if (Objects.equals(EXTRACT_SCOPE_PROJECT_FULL, extractScope)) {
            return 0L;
        }
        if (Objects.isNull(requestEpisodeId) || requestEpisodeId <= 0L) {
            log.info("剧集增量提取缺少剧集ID: projectId={}, extractTypes={}", project.getId(), extractTypes);
            throw new ServiceException("剧集不能为空");
        }
        return requestEpisodeId;
    }

    private String resolveCharacterScript(RightHandComicProject project, Long userId) {
        if (Objects.equals(PROJECT_TYPE_MOVIE, project.getProjectType())) {
            return helper.loadScriptContent(project.getId(), 0L, userId);
        }
        return helper.loadAllScriptsContent(project.getId(), userId);
    }

    private String resolveModelCode(Long taskId) {
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (Objects.isNull(task) || StrUtil.isBlank(task.getModelCode())) {
            log.info("任务模型编码为空: taskId={}", taskId);
            throw new ServiceException("模型不能为空");
        }
        return task.getModelCode();
    }

    private List<String> resolveExtractTypesFromRequest(List<String> extractTypes) {
        if (CollectionUtil.isEmpty(extractTypes)) {
            return Arrays.asList(EXTRACT_TYPE_CHARACTER, EXTRACT_TYPE_SCENE, EXTRACT_TYPE_PROP);
        }
        List<String> validTypes = new ArrayList<>();
        for (String type : extractTypes) {
            if (type != null
                    && !type.isBlank()
                    && (EXTRACT_TYPE_CHARACTER.equals(type)
                            || EXTRACT_TYPE_SCENE.equals(type)
                            || EXTRACT_TYPE_PROP.equals(type))) {
                validTypes.add(type);
            }
        }
        if (validTypes.isEmpty()) {
            throw new ServiceException("提取类型不支持");
        }
        return validTypes;
    }

    @SuppressWarnings("unchecked")
    private String resolveExtractScopeFromTask(Long taskId) {
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (Objects.isNull(task) || StrUtil.isBlank(task.getInputSnapshot())) {
            return EXTRACT_SCOPE_EPISODE_INCREMENTAL;
        }
        String snapshot = task.getInputSnapshot().trim();
        if (!snapshot.startsWith("{")) {
            return EXTRACT_SCOPE_EPISODE_INCREMENTAL;
        }
        try {
            Map<String, Object> map = OBJECT_MAPPER.readValue(snapshot, Map.class);
            Object scope = map.get("extractScope");
            if (Objects.nonNull(scope)
                    && EXTRACT_SCOPE_PROJECT_FULL.equals(String.valueOf(scope).trim())) {
                return EXTRACT_SCOPE_PROJECT_FULL;
            }
        } catch (Exception e) {
            log.warn("解析 inputSnapshot.extractScope 失败, 回退增量: taskId={}, err={}", taskId, e.getMessage());
        }
        return EXTRACT_SCOPE_EPISODE_INCREMENTAL;
    }

    @SuppressWarnings("unchecked")
    private List<String> resolveExtractTypes(Long taskId) {
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (Objects.isNull(task) || StrUtil.isBlank(task.getInputSnapshot())) {
            return Arrays.asList(EXTRACT_TYPE_CHARACTER, EXTRACT_TYPE_SCENE, EXTRACT_TYPE_PROP);
        }
        String snapshot = task.getInputSnapshot().trim();
        if (snapshot.startsWith("{")) {
            try {
                Map<String, Object> map = OBJECT_MAPPER.readValue(snapshot, Map.class);
                Object types = map.get("extractTypes");
                if (types instanceof List) {
                    List<String> result = new ArrayList<>();
                    for (Object o : (List<Object>) types) {
                        if (o != null) {
                            String trimmed = String.valueOf(o).trim();
                            if (StrUtil.isNotBlank(trimmed)) {
                                result.add(trimmed);
                            }
                        }
                    }
                    if (!result.isEmpty()) {
                        return result;
                    }
                }
            } catch (Exception e) {
                log.error(
                        "inputSnapshot JSON 解析失败，回退 CSV 路径: taskId={}, snapshotLen={}, error={}",
                        taskId,
                        StrUtil.length(snapshot),
                        e.getMessage());
            }
        }
        List<String> types = new ArrayList<>();
        for (String type : snapshot.split(",")) {
            String trimmed = type.trim();
            if (StrUtil.isNotBlank(trimmed)) {
                types.add(trimmed);
            }
        }
        return types.isEmpty() ? Arrays.asList(EXTRACT_TYPE_CHARACTER, EXTRACT_TYPE_SCENE, EXTRACT_TYPE_PROP) : types;
    }

    @SuppressWarnings("unchecked")
    private Map<String, String> resolveAgentCodes(Long taskId) {
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (Objects.isNull(task) || StrUtil.isBlank(task.getInputSnapshot())) {
            return new HashMap<>();
        }
        String snapshot = task.getInputSnapshot().trim();
        if (!snapshot.startsWith("{")) {
            return new HashMap<>();
        }
        try {
            Map<String, Object> map = OBJECT_MAPPER.readValue(snapshot, Map.class);
            Object codes = map.get("agentCodes");
            if (codes instanceof Map) {
                Map<String, String> result = new HashMap<>();
                for (Map.Entry<String, Object> e : ((Map<String, Object>) codes).entrySet()) {
                    if (e.getValue() != null) {
                        String v = String.valueOf(e.getValue()).trim();
                        if (StrUtil.isNotBlank(v)) {
                            result.put(e.getKey(), v);
                        }
                    }
                }
                return result;
            }
        } catch (Exception e) {
            log.error(
                    "inputSnapshot agentCodes 解析失败: taskId={}, snapshotLen={}, error={}",
                    taskId,
                    StrUtil.length(snapshot),
                    e.getMessage());
        }
        return new HashMap<>();
    }

    @SuppressWarnings("unchecked")
    Map<String, String> resolveExtractModelCodesByTypeFromSnapshot(Long taskId, String fallbackModelCode) {
        Map<String, String> result = new HashMap<>();
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (Objects.nonNull(task) && StrUtil.isNotBlank(task.getInputSnapshot())) {
            String snapshot = task.getInputSnapshot().trim();
            if (snapshot.startsWith("{")) {
                try {
                    Map<String, Object> map = OBJECT_MAPPER.readValue(snapshot, Map.class);
                    Object codes = map.get("modelCodes");
                    if (codes instanceof Map) {
                        for (Map.Entry<String, Object> entry : ((Map<String, Object>) codes).entrySet()) {
                            if (entry.getValue() == null) {
                                continue;
                            }
                            String modelCode = String.valueOf(entry.getValue()).trim();
                            if (StrUtil.isNotBlank(modelCode)) {
                                result.put(entry.getKey(), modelCode);
                            }
                        }
                    }
                } catch (Exception e) {
                    log.error(
                            "inputSnapshot modelCodes 解析失败: taskId={}, snapshotLen={}, error={}",
                            taskId,
                            StrUtil.length(snapshot),
                            e.getMessage());
                }
            }
        }

        if (StrUtil.isNotBlank(fallbackModelCode)) {
            for (String extractType : resolveExtractTypes(taskId)) {
                result.putIfAbsent(extractType, fallbackModelCode);
            }
        }
        return result;
    }

    private String resolveAgentCodeForType(Map<String, String> agentCodes, String extractType) {
        if (agentCodes != null) {
            String code = agentCodes.get(extractType);
            if (StrUtil.isNotBlank(code)) {
                return code;
            }
        }
        if (EXTRACT_TYPE_CHARACTER.equals(extractType)) {
            return PROMPT_NAME_CASTING;
        }
        if (EXTRACT_TYPE_SCENE.equals(extractType)) {
            return PROMPT_NAME_SCENE;
        }
        if (EXTRACT_TYPE_PROP.equals(extractType)) {
            return PROMPT_NAME_PROP;
        }
        return null;
    }

    private RollingExtractProgress loadRollingExtractProgress(Long taskId, String dispatchToken) {
        TextCallBillingContext billingContext = extractBillingService.resolveTextCallBillingContext(taskId);
        if (billingContext.mediaTaskBilling() && StrUtil.isBlank(dispatchToken)) {
            log.error("滚动提取缺少派发周期令牌: taskId={}", taskId);
            throw new TextTaskExecutionRejectedException();
        }
        if (StrUtil.isNotBlank(dispatchToken) && !Objects.equals(dispatchToken, billingContext.billingTraceId())) {
            log.warn(
                    "提取 worker 周期已变更: taskId={}, expectedTrace={}, currentTrace={}",
                    taskId,
                    dispatchToken,
                    billingContext.billingTraceId());
            throw new TextTaskExecutionRejectedException();
        }
        if (!billingContext.mediaTaskBilling()) {
            return new RollingExtractProgress(false, billingContext.billingTraceId(), new LinkedHashMap<>());
        }
        RightHandExtractTask task = extractTaskService.getOne(
                Wrappers.<RightHandExtractTask>lambdaQuery()
                        .select(
                                RightHandExtractTask::getId,
                                RightHandExtractTask::getBillingTraceId,
                                RightHandExtractTask::getInputSnapshot)
                        .eq(RightHandExtractTask::getId, taskId)
                        .last("LIMIT 1"),
                false);
        if (Objects.isNull(task)
                || !Objects.equals(billingContext.billingTraceId(), task.getBillingTraceId())
                || StrUtil.isBlank(task.getInputSnapshot())
                || !task.getInputSnapshot().trim().startsWith("{")) {
            log.error("滚动提取水位加载失败: taskId={}", taskId);
            throw new ServiceException("任务数据异常");
        }
        Map<String, List<Long>> completed = new LinkedHashMap<>();
        try {
            JsonNode root = OBJECT_MAPPER.readTree(task.getInputSnapshot());
            JsonNode callResults = root.get(ROLLING_TEXT_CALL_RESULTS_KEY);
            if (Objects.nonNull(callResults) && callResults.isObject()) {
                callResults.fields().forEachRemaining(entry -> {
                    List<Long> ids = new ArrayList<>();
                    if (entry.getValue().isArray()) {
                        entry.getValue().forEach(idNode -> {
                            if (idNode.canConvertToLong() && idNode.asLong() > 0L) {
                                ids.add(idNode.asLong());
                            }
                        });
                    }
                    completed.put(entry.getKey(), List.copyOf(new LinkedHashSet<>(ids)));
                });
            }
        } catch (Exception e) {
            log.error("滚动提取水位解析失败: taskId={}", taskId, e);
            throw new ServiceException("任务数据异常");
        }
        return new RollingExtractProgress(true, billingContext.billingTraceId(), completed);
    }

    private List<RpsAssetVO> loadRollingCompletedAssets(RollingExtractProgress progress, Long projectId, Long userId) {
        LinkedHashSet<Long> orderedIds = progress.assetIdsByCall.values().stream()
                .flatMap(List::stream)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (orderedIds.isEmpty()) {
            return new ArrayList<>();
        }
        List<RightHandRolePropScene> rows = rpsService.list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                .in(RightHandRolePropScene::getId, orderedIds)
                .eq(RightHandRolePropScene::getProjectId, projectId)
                .eq(RightHandRolePropScene::getUserId, userId)
                .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL));
        Map<Long, RightHandRolePropScene> rowsById = rows.stream()
                .collect(Collectors.toMap(RightHandRolePropScene::getId, row -> row, (left, right) -> left));
        List<RightHandRolePropSceneForm> forms = rpsFormService.list(Wrappers.<RightHandRolePropSceneForm>lambdaQuery()
                .select(
                        RightHandRolePropSceneForm::getId,
                        RightHandRolePropSceneForm::getAssetId,
                        RightHandRolePropSceneForm::getName,
                        RightHandRolePropSceneForm::getChangeReason,
                        RightHandRolePropSceneForm::getCreateSource,
                        RightHandRolePropSceneForm::getVisualDescStatus,
                        RightHandRolePropSceneForm::getPromptText)
                .in(RightHandRolePropSceneForm::getAssetId, orderedIds)
                .eq(RightHandRolePropSceneForm::getProjectId, projectId)
                .eq(RightHandRolePropSceneForm::getUserId, userId)
                .eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL)
                .orderByAsc(RightHandRolePropSceneForm::getId));
        Map<Long, List<RightHandRolePropSceneForm>> formsByAssetId = forms.stream()
                .collect(Collectors.groupingBy(
                        RightHandRolePropSceneForm::getAssetId, LinkedHashMap::new, Collectors.toList()));
        List<RpsAssetVO> result = new ArrayList<>();
        for (Long assetId : orderedIds) {
            RightHandRolePropScene row = rowsById.get(assetId);
            if (Objects.nonNull(row)) {
                result.add(buildAssetVO(row, formsByAssetId.getOrDefault(assetId, List.of())));
            }
        }
        return result;
    }

    private JsonNode callOrReplayExtractLlm(
            String promptTemplate,
            Map<String, String> userInputs,
            String modelCode,
            Long taskId,
            Long userId,
            String taskPromptDigest,
            String callIdentity,
            RollingExtractProgress progress,
            String businessFuncCode) {
        java.util.function.Predicate<JsonNode> replayValidator;
        if (callIdentity.startsWith("stage=scene,")) {
            replayValidator = this::isValidSceneExtractResult;
        } else if (callIdentity.startsWith("stage=prop,")) {
            replayValidator = this::isValidPropExtractResult;
        } else {
            replayValidator = this::isValidCharacterExtractResult;
        }
        int outputTokenCap = helper.resolveStructuredOutputTokens(StrUtil.length(userInputs.get("input")), 1);
        return batchParentSubmissionGuard.executeManagedTask(
                taskId,
                progress.billingTraceId,
                () -> helper.callLlmWithInputs(
                        promptTemplate,
                        userInputs,
                        modelCode,
                        taskId,
                        userId,
                        taskPromptDigest,
                        callIdentity,
                        replayValidator,
                        progress.billingTraceId,
                        outputTokenCap,
                        businessFuncCode),
                TextTaskExecutionRejectedException::new);
    }

    private boolean isValidCharacterExtractResult(JsonNode result) {
        if (Objects.isNull(result) || !result.isObject()) {
            return false;
        }
        JsonNode newCharacters = result.get("new_characters");
        JsonNode updatedCharacters = result.get("updated_characters");
        boolean hasNewArray = Objects.nonNull(newCharacters) && newCharacters.isArray();
        boolean hasUpdatedArray = Objects.nonNull(updatedCharacters) && updatedCharacters.isArray();
        if (!hasNewArray && !hasUpdatedArray) {
            return false;
        }
        if (hasNewArray) {
            for (JsonNode item : newCharacters) {
                if (!item.isObject() || StrUtil.isBlank(helper.getJsonText(item, "name"))) {
                    return false;
                }
            }
        }
        if (hasUpdatedArray) {
            for (JsonNode item : updatedCharacters) {
                if (!item.isObject() || StrUtil.isBlank(helper.getJsonText(item, "name"))) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean isValidSceneExtractResult(JsonNode result) {
        if (Objects.isNull(result) || !result.isObject()) {
            return false;
        }
        JsonNode locations = result.get("locations");
        if (Objects.isNull(locations) || !locations.isArray() || locations.isEmpty()) {
            return false;
        }
        try {
            for (JsonNode item : locations) {
                SceneExtractionNormalizer.normalize(item);
            }
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private boolean isValidPropExtractResult(JsonNode result) {
        if (Objects.isNull(result) || !result.isObject()) {
            return false;
        }
        JsonNode props = result.get("props");
        if (Objects.isNull(props) || !props.isArray()) {
            return false;
        }
        for (JsonNode item : props) {
            if (!item.isObject()
                    || StrUtil.isBlank(helper.getJsonText(item, "name"))
                    || StrUtil.isBlank(helper.getJsonText(item, "summary"))
                    || StrUtil.isBlank(helper.getJsonText(item, "description"))) {
                return false;
            }
        }
        return true;
    }

    private void persistExtractCallResult(
            Long taskId,
            Long userId,
            String stableSlot,
            JsonNode result,
            List<RpsAssetVO> allAssets,
            RollingExtractProgress progress,
            java.util.function.Consumer<JsonNode> parser) {
        if (!progress.enabled) {
            parser.accept(result);
            return;
        }
        int initialSize = allAssets.size();
        try {
            List<Long> committedIds = transactionTemplate.execute(status -> {
                extractBillingService.assertTextTaskBusinessCommit(taskId, userId, progress.billingTraceId);
                parser.accept(result);
                List<Long> newAssetIds = allAssets.subList(initialSize, allAssets.size()).stream()
                        .map(RpsAssetVO::getId)
                        .filter(Objects::nonNull)
                        .toList();
                return mergeRollingCallResultLocked(taskId, progress.billingTraceId, stableSlot, newAssetIds);
            });
            if (Objects.isNull(committedIds)) {
                throw new ServiceException("结果保存失败");
            }
            progress.recordCompleted(stableSlot, committedIds);
        } catch (RuntimeException e) {
            while (allAssets.size() > initialSize) {
                allAssets.remove(allAssets.size() - 1);
            }
            throw e;
        }
    }

    private List<Long> mergeRollingCallResultLocked(
            Long taskId, String expectedTraceId, String stableSlot, List<Long> newAssetIds) {
        RightHandExtractTask locked = extractTaskService.getOne(
                Wrappers.<RightHandExtractTask>lambdaQuery()
                        .select(
                                RightHandExtractTask::getId, RightHandExtractTask::getStatus,
                                RightHandExtractTask::getBillingTraceId, RightHandExtractTask::getInputSnapshot)
                        .eq(RightHandExtractTask::getId, taskId)
                        .last("FOR UPDATE"),
                false);
        if (Objects.isNull(locked)
                || !Objects.equals(TASK_STATUS_PROCESSING, locked.getStatus())
                || !Objects.equals(expectedTraceId, locked.getBillingTraceId())
                || StrUtil.isBlank(locked.getInputSnapshot())
                || !locked.getInputSnapshot().trim().startsWith("{")) {
            log.info("滚动提取水位写入跳过，任务周期已变化: taskId={}, callIdentity={}", taskId, stableSlot);
            throw new TextTaskExecutionRejectedException();
        }
        try {
            ObjectNode root = (ObjectNode) OBJECT_MAPPER.readTree(locked.getInputSnapshot());
            JsonNode existingNode = root.get(ROLLING_TEXT_CALL_RESULTS_KEY);
            ObjectNode callResults;
            if (Objects.nonNull(existingNode) && existingNode.isObject()) {
                callResults = (ObjectNode) existingNode;
            } else {
                callResults = OBJECT_MAPPER.createObjectNode();
                root.set(ROLLING_TEXT_CALL_RESULTS_KEY, callResults);
            }
            LinkedHashSet<Long> mergedIds = new LinkedHashSet<>();
            JsonNode storedIds = callResults.get(stableSlot);
            if (Objects.nonNull(storedIds) && storedIds.isArray()) {
                storedIds.forEach(idNode -> {
                    if (idNode.canConvertToLong() && idNode.asLong() > 0L) {
                        mergedIds.add(idNode.asLong());
                    }
                });
            }
            if (CollectionUtil.isNotEmpty(newAssetIds)) {
                mergedIds.addAll(newAssetIds);
            }
            ArrayNode persistedIds = callResults.putArray(stableSlot);
            mergedIds.forEach(persistedIds::add);

            LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
            update.eq(RightHandExtractTask::getId, taskId);
            update.eq(RightHandExtractTask::getStatus, TASK_STATUS_PROCESSING);
            update.eq(RightHandExtractTask::getBillingTraceId, expectedTraceId);
            update.set(RightHandExtractTask::getInputSnapshot, OBJECT_MAPPER.writeValueAsString(root));
            update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            if (extractTaskService.getBaseMapper().update(null, update) == 0) {
                throw new TextTaskExecutionRejectedException();
            }
            return List.copyOf(mergedIds);
        } catch (TextTaskExecutionRejectedException e) {
            throw e;
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("滚动提取水位写入失败: taskId={}, stableSlot={}", taskId, stableSlot, e);
            throw new ServiceException("结果保存失败");
        }
    }

    private String buildStableAssetChunkSlot(String stage, String sourceChunk, Map<String, Integer> sourceOccurrences) {
        String sourceSha = SecureUtil.sha256(StrUtil.nullToEmpty(sourceChunk));
        int occurrence = sourceOccurrences.merge(sourceSha, 1, Integer::sum) - 1;
        return "stage=" + stage + ",item=" + sourceSha + ",occurrence=" + occurrence;
    }

    private void extractCharacters(
            Long taskId,
            String scriptContent,
            ExistingAssetLib lib,
            Long projectId,
            Long episodeId,
            Long userId,
            List<RpsAssetVO> allAssets,
            String modelCode,
            String agentCode,
            RollingExtractProgress rollingProgress) {
        String promptTemplate = helper.loadPromptByName(StrUtil.blankToDefault(agentCode, PROMPT_NAME_CASTING));
        List<String> chunks = helper.chunkContent(scriptContent, CHUNK_SIZE_CHARACTER);
        int totalChunks = chunks.size();

        log.info("角色提取: 分为{}个切片, 总长度={}", totalChunks, scriptContent.length());

        int prevAssetCount = allAssets.size();
        Map<String, Integer> sourceOccurrences = new HashMap<>();

        for (int i = 0; i < totalChunks; i++) {
            if (isTaskCancelled(taskId)) {
                log.info("角色提取被用户取消，已完成{}/{}个切片: taskId={}", i, totalChunks, taskId);
                break;
            }

            int progress = calculateProgress(15, 30, i, totalChunks);
            String stepTitle = totalChunks == 1 ? "正在分析角色..." : "正在分析角色 " + (i + 1) + "/" + totalChunks + "...";
            sseManager.sendStepProgress(
                    taskId, "extracting_characters", progress, "char_chunk_" + i, stepTitle, i + 1, totalChunks);

            try {
                String chunk = chunks.get(i);
                String charactersLibInfo = helper.loadCharactersLibInfo(projectId);
                String charactersLibName = lib.getCharacterNamesJoined();
                Map<String, String> userInputs = new LinkedHashMap<>();
                userInputs.put("input", chunk);
                userInputs.put("characters_lib_info", charactersLibInfo);
                userInputs.put("characters_lib_name", charactersLibName);
                String digest = buildCharacterTaskDigest(chunk, charactersLibInfo, charactersLibName);
                String stableSlot = buildStableAssetChunkSlot("character", chunk, sourceOccurrences);
                String callIdentity = helper.buildLlmCallIdentity(stableSlot, promptTemplate, userInputs, modelCode);
                if (rollingProgress.isCompleted(stableSlot)) {
                    log.info("角色提取跳过已完成调用: taskId={}, stableSlot={}", taskId, stableSlot);
                    continue;
                }
                JsonNode result = callOrReplayExtractLlm(
                        promptTemplate,
                        userInputs,
                        modelCode,
                        taskId,
                        userId,
                        digest,
                        callIdentity,
                        rollingProgress,
                        BIZ_CATEGORY_MAIN_CHARACTER_EXTRACT);

                persistExtractCallResult(
                        taskId,
                        userId,
                        stableSlot,
                        result,
                        allAssets,
                        rollingProgress,
                        node -> parseAndPersistCharacters(
                                node, lib, projectId, episodeId, userId, allAssets, rollingProgress.enabled));

                int newCount = allAssets.size() - prevAssetCount;
                prevAssetCount = allAssets.size();
                if (newCount > 0) {
                    List<String> newNames = allAssets.subList(allAssets.size() - newCount, allAssets.size()).stream()
                            .map(RpsAssetVO::getAssetName)
                            .toList();
                    String namesStr = String.join("、", newNames);
                    int doneProgress = calculateProgress(15, 30, i + 1, totalChunks) - 1;
                    sseManager.sendStepProgress(
                            taskId,
                            "extracting_characters",
                            doneProgress,
                            "char_chunk_" + i + "_done",
                            "提取到角色: " + namesStr,
                            i + 1,
                            totalChunks);
                } else {
                    int doneProgress = calculateProgress(15, 30, i + 1, totalChunks) - 1;
                    sseManager.sendStepProgress(
                            taskId,
                            "extracting_characters",
                            doneProgress,
                            "char_chunk_" + i + "_done",
                            "本切片无新增角色",
                            i + 1,
                            totalChunks);
                }
            } catch (TextTaskExecutionRejectedException e) {
                throw e;
            } catch (Exception e) {
                log.error("角色提取切片{}失败: taskId={}", i, taskId, e);
                throw new RuntimeException("角色提取切片" + i + "失败: " + e.getMessage(), e);
            }
        }

        log.info("角色切片提取完成: 切片={}", totalChunks);
    }

    private void extractSeriesCharacters(
            Long taskId,
            Long projectId,
            Long episodeId,
            Long userId,
            List<RpsAssetVO> allAssets,
            String modelCode,
            ExistingAssetLib lib,
            String agentCode,
            RollingExtractProgress rollingProgress) {
        sseManager.sendStepProgress(taskId, "loading_script_char", 12, "load_script_char", "加载剧集剧本", 1, 1);

        List<String> groupedScripts = helper.loadGroupedScriptsContent(projectId, SERIES_EPISODE_GROUP_SIZE, userId);
        if (CollectionUtil.isEmpty(groupedScripts)) {
            throw new ServiceException("剧本内容不能为空");
        }

        String promptTemplate = helper.loadPromptByName(StrUtil.blankToDefault(agentCode, PROMPT_NAME_CASTING));
        int totalGroups = groupedScripts.size();

        log.info("剧集角色提取: 共{}组, 每组最多{}集", totalGroups, SERIES_EPISODE_GROUP_SIZE);

        int prevAssetCount = allAssets.size();
        Map<String, Integer> sourceOccurrences = new HashMap<>();

        for (int g = 0; g < totalGroups; g++) {
            if (isTaskCancelled(taskId)) {
                log.info("剧集角色提取被用户取消，已完成{}/{}组: taskId={}", g, totalGroups, taskId);
                break;
            }

            String groupScript = groupedScripts.get(g);
            List<String> chunks = helper.chunkContent(groupScript, CHUNK_SIZE_CHARACTER);
            int totalChunks = chunks.size();

            for (int i = 0; i < totalChunks; i++) {
                if (isTaskCancelled(taskId)) {
                    log.info("剧集角色提取被用户取消，第{}组已完成{}/{}个切片: taskId={}", g + 1, i, totalChunks, taskId);
                    break;
                }

                int baseProgress = 15 + (30 * g / totalGroups);
                int rangePerGroup = 30 / totalGroups;
                int progress = calculateProgress(baseProgress, rangePerGroup, i, totalChunks);
                String stepTitle = totalGroups == 1
                        ? "正在分析角色 " + (i + 1) + "/" + totalChunks + "..."
                        : "正在分析角色 第" + (g + 1) + "组 " + (i + 1) + "/" + totalChunks + "...";
                int globalStepIndex = g * totalChunks + i + 1;
                int globalStepTotal = totalGroups * totalChunks;
                sseManager.sendStepProgress(
                        taskId,
                        "extracting_characters",
                        progress,
                        "char_group_" + g + "_chunk_" + i,
                        stepTitle,
                        globalStepIndex,
                        globalStepTotal);

                try {
                    String chunk = chunks.get(i);
                    String charactersLibInfo = helper.loadCharactersLibInfo(projectId);
                    String charactersLibName = lib.getCharacterNamesJoined();
                    Map<String, String> userInputs = new LinkedHashMap<>();
                    userInputs.put("input", chunk);
                    userInputs.put("characters_lib_info", charactersLibInfo);
                    userInputs.put("characters_lib_name", charactersLibName);
                    String digest = buildCharacterTaskDigest(chunk, charactersLibInfo, charactersLibName);
                    String stableSlot = buildStableAssetChunkSlot("character_series", chunk, sourceOccurrences);
                    String callIdentity =
                            helper.buildLlmCallIdentity(stableSlot, promptTemplate, userInputs, modelCode);
                    if (rollingProgress.isCompleted(stableSlot)) {
                        log.info("剧集角色提取跳过已完成调用: taskId={}, stableSlot={}", taskId, stableSlot);
                        continue;
                    }
                    JsonNode result = callOrReplayExtractLlm(
                            promptTemplate,
                            userInputs,
                            modelCode,
                            taskId,
                            userId,
                            digest,
                            callIdentity,
                            rollingProgress,
                            BIZ_CATEGORY_MAIN_CHARACTER_EXTRACT);
                    persistExtractCallResult(
                            taskId,
                            userId,
                            stableSlot,
                            result,
                            allAssets,
                            rollingProgress,
                            node -> parseAndPersistCharacters(
                                    node, lib, projectId, episodeId, userId, allAssets, rollingProgress.enabled));

                    int newCount = allAssets.size() - prevAssetCount;
                    prevAssetCount = allAssets.size();
                    if (newCount > 0) {
                        List<String> newNames =
                                allAssets.subList(allAssets.size() - newCount, allAssets.size()).stream()
                                        .map(RpsAssetVO::getAssetName)
                                        .toList();
                        String namesStr = String.join("、", newNames);
                        int doneProgress = calculateProgress(baseProgress, rangePerGroup, i + 1, totalChunks) - 1;
                        sseManager.sendStepProgress(
                                taskId,
                                "extracting_characters",
                                doneProgress,
                                "char_group_" + g + "_chunk_" + i + "_done",
                                "提取到角色: " + namesStr,
                                globalStepIndex,
                                globalStepTotal);
                    }
                } catch (TextTaskExecutionRejectedException e) {
                    throw e;
                } catch (Exception e) {
                    log.error("剧集角色提取失败: group={}, chunk={}, taskId={}", g, i, taskId, e);
                    throw new RuntimeException("角色提取失败: " + e.getMessage(), e);
                }
            }

            log.info("剧集角色提取: 第{}/{}组完成", g + 1, totalGroups);
        }

        log.info("剧集角色提取全部完成: 共{}组, 提取{}个角色", totalGroups, allAssets.size());
    }

    private void extractEpisodeIncrementalCharacters(
            Long taskId,
            Long projectId,
            Long episodeId,
            Long userId,
            List<RpsAssetVO> allAssets,
            String modelCode,
            ExistingAssetLib lib,
            String agentCode,
            RollingExtractProgress rollingProgress) {
        sseManager.sendStepProgress(taskId, "loading_script_char", 12, "load_script_char", "加载本集剧本", 1, 1);
        String episodeScript = helper.loadScriptContent(projectId, episodeId, userId);
        if (StrUtil.isBlank(episodeScript)) {
            throw new ServiceException("剧本内容不能为空");
        }
        String promptTemplate = helper.loadPromptByName(StrUtil.blankToDefault(agentCode, PROMPT_NAME_CASTING));
        List<String> chunks = helper.chunkContent(episodeScript, CHUNK_SIZE_CHARACTER);
        int totalChunks = chunks.size();
        log.info("剧集角色增量提取: projectId={}, episodeId={}, chunks={}", projectId, episodeId, totalChunks);

        int prevAssetCount = allAssets.size();
        Map<String, Integer> sourceOccurrences = new HashMap<>();
        for (int i = 0; i < totalChunks; i++) {
            if (isTaskCancelled(taskId)) {
                log.info("剧集角色增量提取被用户取消，已完成{}/{}个切片: taskId={}", i, totalChunks, taskId);
                break;
            }
            int progress = calculateProgress(15, 30, i, totalChunks);
            sseManager.sendStepProgress(
                    taskId,
                    "extracting_characters",
                    progress,
                    "char_inc_chunk_" + i,
                    "正在分析本集角色 " + (i + 1) + "/" + totalChunks + "...",
                    i + 1,
                    totalChunks);
            try {
                String chunk = chunks.get(i);
                String charactersLibInfo = helper.loadCharactersLibInfo(projectId);
                String charactersLibName = lib.getCharacterNamesJoined();
                Map<String, String> userInputs = new LinkedHashMap<>();
                userInputs.put("input", chunk);
                userInputs.put("characters_lib_info", charactersLibInfo);
                userInputs.put("characters_lib_name", charactersLibName);
                String digest = buildCharacterTaskDigest(chunk, charactersLibInfo, charactersLibName);
                String stableSlot = buildStableAssetChunkSlot("character_incremental", chunk, sourceOccurrences);
                String callIdentity = helper.buildLlmCallIdentity(stableSlot, promptTemplate, userInputs, modelCode);
                if (rollingProgress.isCompleted(stableSlot)) {
                    log.info("剧集角色增量提取跳过已完成调用: taskId={}, stableSlot={}", taskId, stableSlot);
                    continue;
                }
                JsonNode result = callOrReplayExtractLlm(
                        promptTemplate,
                        userInputs,
                        modelCode,
                        taskId,
                        userId,
                        digest,
                        callIdentity,
                        rollingProgress,
                        BIZ_CATEGORY_MAIN_CHARACTER_EXTRACT);
                persistExtractCallResult(
                        taskId,
                        userId,
                        stableSlot,
                        result,
                        allAssets,
                        rollingProgress,
                        node -> parseAndPersistCharacters(
                                node,
                                lib,
                                projectId,
                                CHARACTER_GLOBAL_EPISODE_ID,
                                userId,
                                allAssets,
                                rollingProgress.enabled));

                int newCount = allAssets.size() - prevAssetCount;
                prevAssetCount = allAssets.size();
                if (newCount > 0) {
                    List<String> newNames = allAssets.subList(allAssets.size() - newCount, allAssets.size()).stream()
                            .map(RpsAssetVO::getAssetName)
                            .toList();
                    sseManager.sendStepProgress(
                            taskId,
                            "extracting_characters",
                            calculateProgress(15, 30, i + 1, totalChunks) - 1,
                            "char_inc_chunk_" + i + "_done",
                            "提取到角色: " + String.join("、", newNames),
                            i + 1,
                            totalChunks);
                }
            } catch (TextTaskExecutionRejectedException e) {
                throw e;
            } catch (Exception e) {
                log.error("剧集角色增量提取失败: chunk={}, taskId={}", i, taskId, e);
                throw new RuntimeException("角色提取失败: " + e.getMessage(), e);
            }
        }
        log.info("剧集角色增量提取完成: projectId={}, episodeId={}, 新增{}个角色", projectId, episodeId, allAssets.size());
    }

    @Override
    public Map<String, Object> estimateCost(AssetExtractRequest request, Long userId) {
        RightHandComicProject project = validateProject(request.getProjectId(), userId);

        List<String> extractTypes = resolveExtractTypesFromRequest(request.getExtractTypes());
        String extractScope = resolveExtractScope(request.getExtractScope(), project.getProjectType(), extractTypes);
        Long episodeId = resolveEpisodeId(request.getEpisodeId(), project, extractTypes, extractScope);

        boolean needCharacter = extractTypes.contains(EXTRACT_TYPE_CHARACTER);
        boolean needScene = extractTypes.contains(EXTRACT_TYPE_SCENE);
        boolean needProp = extractTypes.contains(EXTRACT_TYPE_PROP);
        boolean isSeries = Objects.equals(PROJECT_TYPE_SERIES, project.getProjectType());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("projectType", project.getProjectType());
        result.put("extractTypes", extractTypes);
        result.put("extractScope", isSeries ? extractScope : null);

        if (needCharacter) {
            if (isSeries && Objects.equals(EXTRACT_SCOPE_PROJECT_FULL, extractScope)) {
                int totalChars = helper.countScriptCharacters(request.getProjectId(), null, userId);
                int episodeCount = helper.countEpisodes(request.getProjectId());
                int groupCount = (int) Math.ceil((double) episodeCount / SERIES_EPISODE_GROUP_SIZE);
                result.put("characterTotalChars", totalChars);
                result.put("episodeCount", episodeCount);
                result.put("characterGroupCount", groupCount);
                result.put("characterGroupName", "每组最多" + SERIES_EPISODE_GROUP_SIZE + "集");
                result.put("characterEstimatedCallCount", estimateChunkCallCount(totalChars, CHUNK_SIZE_CHARACTER));
            } else {
                int totalChars = helper.countScriptCharacters(request.getProjectId(), episodeId, userId);
                result.put("characterTotalChars", totalChars);
                result.put("characterEstimatedCallCount", estimateChunkCallCount(totalChars, CHUNK_SIZE_CHARACTER));
            }
            result.put("existingCharacterCount", helper.countExistingCharacters(request.getProjectId()));
        }

        if (needScene || needProp) {
            int scenePropChars = helper.countScriptCharacters(request.getProjectId(), episodeId, userId);
            result.put("scenePropTotalChars", scenePropChars);
            result.put(
                    "scenePropTypes",
                    extractTypes.stream()
                            .filter(t -> "scene".equals(t) || "prop".equals(t))
                            .toList());
            int perTypeCalls = estimateChunkCallCount(scenePropChars, CHUNK_SIZE_SCENE_PROP);
            result.put(
                    "scenePropEstimatedCallCount",
                    perTypeCalls
                            * (int) extractTypes.stream()
                                    .filter(t -> EXTRACT_TYPE_SCENE.equals(t) || EXTRACT_TYPE_PROP.equals(t))
                                    .count());
        }

        return result;
    }

    private int estimateChunkCallCount(int totalChars, int chunkSize) {
        if (totalChars <= 0) {
            return 0;
        }
        return (int) Math.ceil((double) totalChars / chunkSize);
    }

    private boolean extractScenesAndProps(
            Long taskId,
            String scriptContent,
            ExistingAssetLib lib,
            Long projectId,
            Long episodeId,
            Long userId,
            List<RpsAssetVO> allAssets,
            boolean needScene,
            boolean needProp,
            String sceneModelCode,
            String propModelCode,
            String sceneAgentCode,
            String propAgentCode,
            RollingExtractProgress rollingProgress) {
        String scenePromptTemplate =
                needScene ? helper.loadPromptByName(StrUtil.blankToDefault(sceneAgentCode, PROMPT_NAME_SCENE)) : null;
        String propPromptTemplate =
                needProp ? helper.loadPromptByName(StrUtil.blankToDefault(propAgentCode, PROMPT_NAME_PROP)) : null;

        List<String> chunks = helper.chunkContent(scriptContent, CHUNK_SIZE_SCENE_PROP);
        int totalChunks = chunks.size();
        Map<String, Integer> sourceOccurrences = new HashMap<>();

        log.info("场景道具提取: 分为{}个切片", totalChunks);

        int prevAssetCount = allAssets.size();

        int extractionFailedChunk = -1;
        String extractionFailedReason = null;

        for (int i = 0; i < totalChunks; i++) {
            if (isTaskCancelled(taskId)) {
                log.info("场景道具提取被用户取消，已完成{}/{}个切片: taskId={}", i, totalChunks, taskId);
                break;
            }

            int progress = calculateProgress(55, 30, i, totalChunks);
            String stepTitle = totalChunks == 1 ? "正在分析场景道具..." : "正在分析场景道具 " + (i + 1) + "/" + totalChunks + "...";
            sseManager.sendStepProgress(
                    taskId,
                    "extracting_scenes_props",
                    progress,
                    "scene_prop_chunk_" + i,
                    stepTitle,
                    i + 1,
                    totalChunks);

            try {
                String chunk = chunks.get(i);
                final String spDigest = buildScenePropTaskDigest(chunk, lib);
                final Map<String, String> sceneInputs = new LinkedHashMap<>();
                sceneInputs.put("input", chunk);
                sceneInputs.put("locations_lib_name", lib.getSceneNamesJoined());
                final Map<String, String> propInputs = new LinkedHashMap<>();
                propInputs.put("input", chunk);
                propInputs.put("props_lib_name", lib.getPropNamesJoined());
                final String sourceSlot = buildStableAssetChunkSlot("source", chunk, sourceOccurrences);
                final String sourceIdentity = sourceSlot.substring("stage=source,".length());
                final String sceneStableSlot = "stage=scene," + sourceIdentity;
                final String propStableSlot = "stage=prop," + sourceIdentity;
                final String sceneCallIdentity = needScene
                        ? helper.buildLlmCallIdentity(sceneStableSlot, scenePromptTemplate, sceneInputs, sceneModelCode)
                        : null;
                final String propCallIdentity = needProp
                        ? helper.buildLlmCallIdentity(propStableSlot, propPromptTemplate, propInputs, propModelCode)
                        : null;
                boolean runScene = needScene && !rollingProgress.isCompleted(sceneStableSlot);
                boolean runProp = needProp && !rollingProgress.isCompleted(propStableSlot);

                if (!runScene && !runProp) {
                    log.info("场景道具提取跳过已完成切片: taskId={}, chunk={}", taskId, i);
                    continue;
                }
                if (runScene && runProp) {
                    final String _sceneTpl = scenePromptTemplate;
                    final String _propTpl = propPromptTemplate;
                    CompletableFuture<JsonNode> sceneFuture = CompletableFuture.supplyAsync(
                            () -> callOrReplayExtractLlm(
                                    _sceneTpl,
                                    sceneInputs,
                                    sceneModelCode,
                                    taskId,
                                    userId,
                                    spDigest,
                                    sceneCallIdentity,
                                    rollingProgress,
                                    BIZ_CATEGORY_MAIN_SCENE_EXTRACT),
                            getExtractExecutor());
                    CompletableFuture<JsonNode> propFuture = CompletableFuture.supplyAsync(
                            () -> callOrReplayExtractLlm(
                                    _propTpl,
                                    propInputs,
                                    propModelCode,
                                    taskId,
                                    userId,
                                    spDigest,
                                    propCallIdentity,
                                    rollingProgress,
                                    BIZ_CATEGORY_MAIN_PROP_EXTRACT),
                            getExtractExecutor());

                    AtomicBoolean balanceInsufficient = new AtomicBoolean(false);
                    AtomicReference<TextTaskExecutionRejectedException> executionRejected = new AtomicReference<>();
                    JsonNode sceneResult = safeGetFuture(sceneFuture, "场景提取", balanceInsufficient, executionRejected);
                    JsonNode propResult = safeGetFuture(propFuture, "道具提取", balanceInsufficient, executionRejected);
                    if (executionRejected.get() != null) {
                        throw executionRejected.get();
                    }

                    Exception sceneError = null;
                    Exception propError = null;
                    if (Objects.isNull(sceneResult)) {
                        sceneError = new ServiceException("场景提取失败");
                    } else {
                        try {
                            persistExtractCallResult(
                                    taskId,
                                    userId,
                                    sceneStableSlot,
                                    sceneResult,
                                    allAssets,
                                    rollingProgress,
                                    node -> parseAndPersistScenes(node, lib, projectId, episodeId, userId, allAssets));
                        } catch (Exception e) {
                            sceneError = e;
                        }
                    }
                    if (Objects.isNull(propResult)) {
                        propError = new ServiceException("道具提取失败");
                    } else {
                        try {
                            persistExtractCallResult(
                                    taskId,
                                    userId,
                                    propStableSlot,
                                    propResult,
                                    allAssets,
                                    rollingProgress,
                                    node -> parseAndPersistProps(
                                            node,
                                            lib,
                                            projectId,
                                            episodeId,
                                            userId,
                                            allAssets,
                                            rollingProgress.enabled));
                        } catch (Exception e) {
                            propError = e;
                        }
                    }

                    if (Objects.nonNull(sceneError) || Objects.nonNull(propError)) {
                        TextTaskExecutionRejectedException rejected =
                                TextTaskExecutionRejectedException.find(sceneError);
                        if (rejected == null) {
                            rejected = TextTaskExecutionRejectedException.find(propError);
                        }
                        if (rejected != null) {
                            throw rejected;
                        }
                        log.error(
                                "场景道具并行提取存在失败: taskId={}, sceneError={}, propError={}",
                                taskId,
                                Objects.nonNull(sceneError) ? sceneError.getMessage() : "无",
                                Objects.nonNull(propError) ? propError.getMessage() : "无");
                        if (balanceInsufficient.get()) {
                            throw BillingBalanceErrors.preholdNotEnough();
                        }
                        throw new ServiceException("提取结果异常");
                    }
                } else if (runScene) {
                    JsonNode sceneResult = callOrReplayExtractLlm(
                            scenePromptTemplate,
                            sceneInputs,
                            sceneModelCode,
                            taskId,
                            userId,
                            spDigest,
                            sceneCallIdentity,
                            rollingProgress,
                            BIZ_CATEGORY_MAIN_SCENE_EXTRACT);
                    persistExtractCallResult(
                            taskId,
                            userId,
                            sceneStableSlot,
                            sceneResult,
                            allAssets,
                            rollingProgress,
                            node -> parseAndPersistScenes(node, lib, projectId, episodeId, userId, allAssets));
                } else {
                    JsonNode propResult = callOrReplayExtractLlm(
                            propPromptTemplate,
                            propInputs,
                            propModelCode,
                            taskId,
                            userId,
                            spDigest,
                            propCallIdentity,
                            rollingProgress,
                            BIZ_CATEGORY_MAIN_PROP_EXTRACT);
                    persistExtractCallResult(
                            taskId,
                            userId,
                            propStableSlot,
                            propResult,
                            allAssets,
                            rollingProgress,
                            node -> parseAndPersistProps(
                                    node, lib, projectId, episodeId, userId, allAssets, rollingProgress.enabled));
                }

                int newCount = allAssets.size() - prevAssetCount;
                prevAssetCount = allAssets.size();
                if (newCount > 0) {
                    List<String> newNames = allAssets.subList(allAssets.size() - newCount, allAssets.size()).stream()
                            .map(RpsAssetVO::getAssetName)
                            .toList();
                    String namesStr = String.join("、", newNames);
                    int doneProgress = calculateProgress(55, 30, i + 1, totalChunks) - 1;
                    sseManager.sendStepProgress(
                            taskId,
                            "extracting_scenes_props",
                            doneProgress,
                            "scene_prop_chunk_" + i + "_done",
                            "提取到: " + namesStr,
                            i + 1,
                            totalChunks);
                }
            } catch (TextTaskExecutionRejectedException e) {
                throw e;
            } catch (Exception e) {
                log.error("场景道具提取切片{}失败: taskId={}", i, taskId, e);
                extractionFailedChunk = i;
                extractionFailedReason = StrUtil.sub(e.getMessage(), 0, 200);
                break;
            }
        }

        recordChunkProgress(taskId, totalChunks, extractionFailedChunk, extractionFailedReason, rollingProgress);

        if (extractionFailedChunk >= 0) {
            log.warn(
                    "场景道具提取部分完成: taskId={}, completedChunks={}/{}, failedChunk={}",
                    taskId,
                    extractionFailedChunk,
                    totalChunks,
                    extractionFailedChunk);
            return false;
        } else {
            log.info("场景道具切片提取完成: 切片={}", totalChunks);
            return true;
        }
    }

    private void recordChunkProgress(
            Long taskId,
            int totalChunks,
            int failedChunk,
            String failedReason,
            RollingExtractProgress rollingProgress) {
        try {
            com.fasterxml.jackson.databind.node.ObjectNode progress = OBJECT_MAPPER.createObjectNode();
            progress.put("totalChunks", totalChunks);
            if (failedChunk >= 0) {
                progress.put("failedChunk", failedChunk);
                progress.put("failedReason", StrUtil.blankToDefault(failedReason, ""));
                com.fasterxml.jackson.databind.node.ArrayNode completed = progress.putArray("completedChunks");
                for (int c = 0; c < failedChunk; c++) {
                    completed.add(c);
                }
            } else {
                com.fasterxml.jackson.databind.node.ArrayNode completed = progress.putArray("completedChunks");
                for (int c = 0; c < totalChunks; c++) {
                    completed.add(c);
                }
            }
            if (Objects.isNull(rollingProgress) || StrUtil.isBlank(rollingProgress.billingTraceId)) {
                throw new TextTaskExecutionRejectedException();
            }
            LambdaUpdateWrapper<RightHandExtractTask> upd = Wrappers.lambdaUpdate();
            upd.eq(RightHandExtractTask::getId, taskId);
            upd.eq(RightHandExtractTask::getBillingTraceId, rollingProgress.billingTraceId);
            upd.set(RightHandExtractTask::getRemark, progress.toString());
            upd.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            boolean updated = extractTaskService.update(upd);
            if (!updated) {
                throw new TextTaskExecutionRejectedException();
            }
        } catch (TextTaskExecutionRejectedException e) {
            throw e;
        } catch (Exception e) {
            log.warn("recordChunkProgress 失败: taskId={}, err={}", taskId, e.getMessage());
        }
    }

    @Override
    public AssetExtractTaskVO resumeExtract(Long taskId, Long userId) {
        ExtractResumePlan resumePlan = prepareExtractResumePlan(taskId, userId);
        RightHandExtractTask task = resumePlan.task();
        String originalStatus = task.getStatus();
        ExtractBillingEstimate billingEstimate = resumePlan.billingEstimate();

        boolean mqEnabled = isMqEnabled();
        String dispatchMode = mqEnabled ? "MQ" : "LOCAL";

        try {
            taskQueueService.executeWithTaskDispatchLock(taskId, () -> {
                taskQueueService.clearCancelRequested(taskId, task.getBillingTraceId());
                clearCancelFlag(taskId, task.getBillingTraceId());

                ResumeBillingContext billingContext = null;
                try {
                    billingContext = extractBillingService.rearmBillingForResume(
                            taskId,
                            userId,
                            billingEstimate.amount(),
                            billingEstimate.snapshotJson(),
                            originalStatus,
                            new ResumeTaskMutation(false, null, false, null, false, null),
                            dispatchMode);
                    taskQueueService.assertTaskDispatchLockHeld(taskId);
                    billingContext = extractBillingService.markResumeBillingDispatchIntent(taskId, billingContext);
                    taskQueueService.assertTaskDispatchLockHeld(taskId);

                    boolean enqueued;
                    if (mqEnabled) {
                        enqueued = taskQueueService.submitMqTaskNow(
                                taskId,
                                task.getProjectId(),
                                task.getEpisodeId(),
                                userId,
                                task.getModelCode(),
                                TASK_TYPE_ASSET_EXTRACT,
                                billingContext.resumeTraceId());
                    } else {
                        Long projectId = task.getProjectId();
                        Long episodeId = task.getEpisodeId();
                        Runnable job = () -> runExtractLocally(taskId, projectId, episodeId, userId);
                        enqueued = taskQueueService.submitLocalTaskNow(
                                taskId,
                                projectId,
                                episodeId,
                                userId,
                                task.getModelCode(),
                                TASK_TYPE_ASSET_EXTRACT,
                                job,
                                billingContext.resumeTraceId());
                    }
                    if (!enqueued) {
                        throw new ServiceException("任务提交失败");
                    }
                    return Boolean.TRUE;
                } catch (RuntimeException submitEx) {
                    if (billingContext != null) {
                        rollbackAssetExtractResumeSubmission(taskId, userId, billingContext);
                    }
                    throw submitEx;
                }
            });
        } catch (RuntimeException submitEx) {
            log.error("资产提取续跑提交失败: taskId={}", taskId, submitEx);
            if (submitEx instanceof ServiceException serviceException) {
                throw serviceException;
            }
            throw new ServiceException("任务提交失败");
        }

        log.info("资产提取续跑提交: taskId={}", taskId);
        return AssetExtractTaskVO.builder()
                .taskId(taskId)
                .status(TASK_STATUS_PENDING)
                .build();
    }

    private void rollbackAssetExtractResumeSubmission(Long taskId, Long userId, ResumeBillingContext billingContext) {
        if (!extractBillingService.requestResumeBillingRollback(taskId, userId, billingContext)) {
            log.error("资产提取续跑未能抢回任务，跳过退款: taskId={}", taskId);
            return;
        }
        releaseTaskSlots(taskId, billingContext.resumeTraceId());
        try {
            extractBillingService.rollbackResumeBilling(taskId, userId, billingContext);
        } catch (Exception rollbackEx) {
            log.error("资产提取续跑计费回滚失败: taskId={}", taskId, rollbackEx);
        }
        taskQueueService.clearCancelRequested(taskId, billingContext.resumeTraceId());
        clearCancelFlag(taskId, billingContext.resumeTraceId());
    }

    @Override
    public void releaseTaskSlots(Long taskId, String dispatchToken) {
        try {
            taskQueueService.releaseSlots(taskId, dispatchToken);
        } catch (Exception e) {
            log.warn("释放任务周期并发名额异常, taskId={}", taskId, e);
        }
    }

    @Override
    public void markTaskProcessing(Long taskId) {
        try {
            taskQueueService.markProcessing(taskId);
        } catch (Exception e) {
            log.warn("登记任务执行租约异常, taskId={}", taskId, e);
        }
    }

    @Override
    public void touchTaskProcessing(Long taskId) {
        try {
            taskQueueService.touchProcessing(taskId);
        } catch (Exception e) {
            log.warn("续租扇入任务执行租约异常, taskId={}", taskId, e);
        }
    }

    @Override
    public void deactivateTaskProcessingHeartbeat(Long taskId) {
        try {
            taskQueueService.deactivateProcessingHeartbeat(taskId);
        } catch (Exception e) {
            log.warn("停止扇入任务心跳续租异常, taskId={}", taskId, e);
        }
    }

    @Override
    public Integer getTaskQueuePosition(Long taskId) {
        try {
            return taskQueueService.getQueuePosition(taskId);
        } catch (Exception e) {
            log.warn("查询任务排队位次异常, taskId={}", taskId, e);
            return null;
        }
    }

    @Override
    public int resetLeaselessProcessingTasks(int batchSize, boolean clearLeasesFirst) {
        int limit = batchSize <= 0 ? 200 : batchSize;
        List<RightHandExtractTask> processing = extractTaskService.list(Wrappers.<RightHandExtractTask>lambdaQuery()
                .select(RightHandExtractTask::getId, RightHandExtractTask::getBillingTraceId)
                .in(
                        RightHandExtractTask::getStatus,
                        TASK_STATUS_PROCESSING,
                        TASK_STATUS_FINALIZING,
                        TASK_STATUS_RECOVERING)
                .eq(RightHandExtractTask::getDelFlag, DEL_FLAG_NORMAL)
                .last("ORDER BY COALESCE(update_time, create_time) ASC LIMIT " + limit));
        if (CollectionUtil.isEmpty(processing)) {
            return 0;
        }

        if (clearLeasesFirst) {
            for (RightHandExtractTask task : processing) {
                try {
                    taskQueueService.clearLease(task.getId(), task.getBillingTraceId());
                } catch (Exception clearEx) {
                    log.warn("启动自愈清理执行租约异常: taskId={}", task.getId(), clearEx);
                }
            }
            log.warn("启动清空 {} 条本实例遗留租约", processing.size());
        }

        int reset = 0;
        for (RightHandExtractTask task : processing) {
            try {
                Boolean handled = taskQueueService.executeWithTaskDispatchLock(
                        task.getId(),
                        () -> recoverInactiveCycle(
                                task.getId(),
                                Set.of(TASK_STATUS_PROCESSING, TASK_STATUS_FINALIZING, TASK_STATUS_RECOVERING),
                                "启动回收"));
                if (Boolean.TRUE.equals(handled)) {
                    reset++;
                }
            } catch (Exception e) {
                log.error("启动回收PROCESSING任务异常, taskId={}", task.getId(), e);
            }
        }
        return reset;
    }

    @Override
    public int resetStartupPendingQueuedTasks(int batchSize) {
        int limit = batchSize <= 0 ? 200 : batchSize;
        Date safetyThreshold = new Date(System.currentTimeMillis() - 120_000L);
        List<RightHandExtractTask> pendingQueued = extractTaskService.list(Wrappers.<RightHandExtractTask>lambdaQuery()
                .select(RightHandExtractTask::getId)
                .in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_QUEUED)
                .eq(RightHandExtractTask::getDelFlag, DEL_FLAG_NORMAL)
                .apply("COALESCE(update_time, create_time) < {0}", safetyThreshold)
                .last("ORDER BY COALESCE(update_time, create_time) ASC LIMIT " + limit));
        if (CollectionUtil.isEmpty(pendingQueued)) {
            return 0;
        }

        int reset = 0;
        Set<String> expectedStatuses = Set.of(TASK_STATUS_PENDING, TASK_STATUS_QUEUED);
        for (RightHandExtractTask task : pendingQueued) {
            try {
                Boolean handled = taskQueueService.executeWithTaskDispatchLock(
                        task.getId(), () -> recoverInactiveCycle(task.getId(), expectedStatuses, "启动回收"));
                if (Boolean.TRUE.equals(handled)) {
                    reset++;
                }
            } catch (Exception e) {
                log.error("启动回收PENDING/QUEUED任务异常, taskId={}", task.getId(), e);
            }
        }
        return reset;
    }

    private boolean recoverInactiveCycle(Long taskId, Set<String> expectedStatuses, String logTag) {
        RightHandExtractTask current = extractTaskService.getOne(
                Wrappers.<RightHandExtractTask>lambdaQuery()
                        .select(
                                RightHandExtractTask::getId,
                                RightHandExtractTask::getUserId,
                                RightHandExtractTask::getProjectId,
                                RightHandExtractTask::getEpisodeId,
                                RightHandExtractTask::getStatus,
                                RightHandExtractTask::getTaskType,
                                RightHandExtractTask::getBillingTraceId,
                                RightHandExtractTask::getInputSnapshot,
                                RightHandExtractTask::getDelFlag)
                        .eq(RightHandExtractTask::getId, taskId)
                        .last("LIMIT 1"),
                false);
        if (current == null
                || !DEL_FLAG_NORMAL.equals(current.getDelFlag())
                || !expectedStatuses.contains(current.getStatus())) {
            return false;
        }
        String dispatchToken = current.getBillingTraceId();
        if (taskQueueService.isCurrentCycleLive(taskId, current.getStatus(), dispatchToken)) {
            log.info("{} 当前周期仍存活，跳过: taskId={}, status={}", logTag, taskId, current.getStatus());
            return false;
        }

        if (extractBillingService.hasActiveResumeBilling(taskId, dispatchToken)) {
            boolean restored =
                    extractBillingService.rollbackDeadResumeExecution(taskId, current.getUserId(), dispatchToken);
            if (!restored) {
                restored = extractBillingService.recoverResumeBillingIfNeeded(taskId, current.getUserId());
                RightHandExtractTask afterResume = extractTaskService.selectRightHandExtractTaskById(taskId);
                restored = restored && afterResume != null && !expectedStatuses.contains(afterResume.getStatus());
            }
            if (!restored) {
                log.warn("{} 续跑周期尚未完成回滚: taskId={}", logTag, taskId);
                return false;
            }
            finishInactiveRecovery(current, dispatchToken);
            return true;
        }

        if (mediaGenFanInSupport.isFanInTaskType(current.getTaskType())) {
            if (mediaGenFanInSupport.hasInflightMedia(taskId)) {
                mediaGenFanInSupport.renewParentLease(taskId);
                return false;
            }
            try {
                mediaGenFanInSupport.reconcileFanInParent(taskId, current.getTaskType());
            } catch (Exception e) {
                log.warn("{} 扇入任务对账失败: taskId={}", logTag, taskId, e);
                return false;
            }
            RightHandExtractTask afterFanIn = extractTaskService.selectRightHandExtractTaskById(taskId);
            if (afterFanIn == null || !expectedStatuses.contains(afterFanIn.getStatus())) {
                return true;
            }
            if (mediaGenFanInSupport.isDurableWorkflowTaskType(current.getTaskType())) {
                mediaGenFanInSupport.renewParentLease(taskId);
                return false;
            }
            current = afterFanIn;
        }

        if (tryRecoverBatchTaskOnRestart(current, logTag)) {
            finishInactiveRecovery(current, dispatchToken);
            return true;
        }

        boolean partialOutput = false;
        Map<String, Object> usageData = null;
        if (TASK_TYPE_ASSET_EXTRACT.equals(current.getTaskType())) {
            try {
                usageData = extractBillingService.aggregateTokenUsage(taskId);
            } catch (Exception e) {
                log.warn("{} 聚合用量失败，等待下次回收: taskId={}", logTag, taskId, e);
                return false;
            }
            if (!isExtractUsageAggregationComplete(usageData)) {
                log.warn("{} 子任务用量尚未收敛: taskId={}", logTag, taskId);
                return false;
            }
            partialOutput = hasBillableExtractUsage(usageData);
        }

        String targetStatus = partialOutput ? TASK_STATUS_PARTIAL_FAILED : TASK_STATUS_FAILED;
        String errorMessage = partialOutput ? "服务中断，部分已完成" : "服务中断，已退回";
        if (!updateInactiveTaskStatus(current, targetStatus, errorMessage)) {
            return false;
        }
        try {
            if (partialOutput) {
                extractBillingService.settleBilling(
                        taskId, current.getUserId(), usageData, current.getBillingTraceId());
            } else {
                extractBillingService.refundBilling(taskId, current.getUserId(), current.getBillingTraceId());
            }
        } catch (Exception billingEx) {
            log.error("{} 计费收口失败，等待补偿: taskId={}", logTag, taskId, billingEx);
        }
        finishInactiveRecovery(current, dispatchToken);
        try {
            sseManager.sendError(taskId, errorMessage);
        } catch (Exception ignore) {
        }
        return true;
    }

    private boolean updateInactiveTaskStatus(RightHandExtractTask task, String targetStatus, String errorMessage) {
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, task.getId());
        update.eq(RightHandExtractTask::getStatus, task.getStatus());
        if (StrUtil.isBlank(task.getBillingTraceId())) {
            update.isNull(RightHandExtractTask::getBillingTraceId);
        } else {
            update.eq(RightHandExtractTask::getBillingTraceId, task.getBillingTraceId());
        }
        update.set(RightHandExtractTask::getStatus, targetStatus);
        update.set(RightHandExtractTask::getErrorMessage, errorMessage)
                .set(RightHandExtractTask::getErrorDetailJson, TaskErrorSnapshot.fromMessage(errorMessage));
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        return extractTaskService.getBaseMapper().update(null, update) > 0;
    }

    private void finishInactiveRecovery(RightHandExtractTask task, String dispatchToken) {
        try {
            releasePendingTaskSpecificLock(task, dispatchToken);
        } catch (Exception ignore) {
        }
        try {
            clearCancelFlag(task.getId(), dispatchToken);
        } catch (Exception ignore) {
        }
        try {
            taskQueueService.releaseSlots(task.getId(), dispatchToken);
        } catch (Exception ignore) {
        }
    }

    private boolean isExtractUsageAggregationComplete(Map<String, Object> usageData) {
        return usageData != null
                && Objects.equals(Boolean.TRUE, usageData.get("aggregation_complete"))
                && usageData.get("model_usages") instanceof Map<?, ?>;
    }

    private String requireCurrentBillingTrace(Long taskId, String dispatchToken) {
        if (StrUtil.isBlank(dispatchToken)) {
            throw new TextTaskExecutionRejectedException();
        }
        RightHandExtractTask current = extractTaskService.getOne(
                Wrappers.<RightHandExtractTask>lambdaQuery()
                        .select(RightHandExtractTask::getId, RightHandExtractTask::getBillingTraceId)
                        .eq(RightHandExtractTask::getId, taskId)
                        .last("LIMIT 1"),
                false);
        String currentTraceId = current == null ? null : current.getBillingTraceId();
        if (!Objects.equals(dispatchToken, currentTraceId)) {
            log.warn("任务周期令牌不匹配: taskId={}, expectedTrace={}, currentTrace={}", taskId, dispatchToken, currentTraceId);
            throw new TextTaskExecutionRejectedException();
        }
        return dispatchToken;
    }

    private boolean settleFormGenerateUsage(Long taskId, Long userId, String billingTraceId) {
        Map<String, Object> usageData = extractBillingService.aggregateTokenUsage(taskId);
        if (!isExtractUsageAggregationComplete(usageData) || !hasBillableExtractUsage(usageData)) {
            return false;
        }
        return extractBillingService.settleBilling(taskId, userId, usageData, billingTraceId);
    }

    private boolean hasBillableExtractUsage(Map<String, Object> usageData) {
        return resolveUsageCount(usageData.get("billable_call_count")) > 0
                || resolveUsageCount(usageData.get("successful_call_count")) > 0
                || resolveUsageCount(usageData.get("usage_call_count")) > 0;
    }

    private int resolveUsageCount(Object value) {
        if (value instanceof Number number) {
            return Math.max(0, number.intValue());
        }
        try {
            return Math.max(0, Integer.parseInt(String.valueOf(value)));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    @Override
    public boolean claimTaskForExecution(Long taskId, String dispatchToken) {
        return taskQueueService.claimTaskForExecution(taskId, dispatchToken);
    }

    private boolean tryRecoverBatchTaskOnRestart(RightHandExtractTask task, String logTag) {
        if (Objects.isNull(task) || Objects.isNull(task.getId())) {
            return false;
        }
        Long taskId = task.getId();
        for (cn.tolim.righthand.application.core.rps.queue.BatchTaskRestartRecovery recovery :
                batchTaskRestartRecoveries) {
            if (!recovery.supports(task.getTaskType())) {
                continue;
            }
            boolean handled = false;
            try {
                handled = recovery.recover(taskId);
            } catch (Exception ex) {
                log.error("{} 分镜批量任务专属回收异常, taskId={}, taskType={}", logTag, taskId, task.getTaskType(), ex);
            }
            if (handled) {
                try {
                    releasePendingTaskSpecificLock(task, task.getBillingTraceId());
                } catch (Exception ignore) {
                }
                try {
                    clearCancelFlag(taskId, task.getBillingTraceId());
                } catch (Exception ignore) {
                }
                try {
                    taskQueueService.releaseSlots(taskId, task.getBillingTraceId());
                } catch (Exception ignore) {
                }
                try {
                    sseManager.sendError(taskId, "服务重启中断");
                } catch (Exception ignore) {
                }
            }
            return handled;
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private void applyOverwriteOnce(
            Long taskId, Long projectId, Long episodeId, List<String> extractTypes, String dispatchToken) {
        transactionTemplate.executeWithoutResult(status -> {
            RightHandExtractTask current = extractTaskService.getOne(
                    Wrappers.<RightHandExtractTask>lambdaQuery()
                            .select(
                                    RightHandExtractTask::getId,
                                    RightHandExtractTask::getProjectId,
                                    RightHandExtractTask::getEpisodeId,
                                    RightHandExtractTask::getStatus,
                                    RightHandExtractTask::getBillingTraceId,
                                    RightHandExtractTask::getInputSnapshot)
                            .eq(RightHandExtractTask::getId, taskId)
                            .last("FOR UPDATE"),
                    false);
            if (current == null
                    || !Objects.equals(TASK_STATUS_PROCESSING, current.getStatus())
                    || !Objects.equals(projectId, current.getProjectId())
                    || !Objects.equals(episodeId, current.getEpisodeId())
                    || StrUtil.isBlank(dispatchToken)
                    || !Objects.equals(dispatchToken, current.getBillingTraceId())) {
                log.info("覆盖删除跳过，任务周期已变化: taskId={}", taskId);
                throw new TextTaskExecutionRejectedException();
            }
            String snapshotJson = current.getInputSnapshot();
            if (StrUtil.isBlank(snapshotJson) || !snapshotJson.trim().startsWith("{")) {
                return;
            }
            Map<String, Object> snapshot;
            try {
                snapshot = OBJECT_MAPPER.readValue(snapshotJson, Map.class);
            } catch (Exception e) {
                log.error("解析覆盖快照失败: taskId={}", taskId, e);
                throw new ServiceException("任务数据异常");
            }
            if (!Boolean.TRUE.equals(snapshot.get("overwrite"))
                    || Boolean.TRUE.equals(snapshot.get("overwriteApplied"))) {
                return;
            }

            softDeleteAutoExtractedAssets(projectId, episodeId, extractTypes, taskId);
            snapshot.put("overwriteApplied", true);
            String updatedSnapshot;
            try {
                updatedSnapshot = OBJECT_MAPPER.writeValueAsString(snapshot);
            } catch (Exception e) {
                log.error("更新覆盖快照失败: taskId={}", taskId, e);
                throw new ServiceException("任务数据异常");
            }
            LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
            update.eq(RightHandExtractTask::getId, taskId);
            update.eq(RightHandExtractTask::getStatus, TASK_STATUS_PROCESSING);
            if (StrUtil.isBlank(current.getBillingTraceId())) {
                update.isNull(RightHandExtractTask::getBillingTraceId);
            } else {
                update.eq(RightHandExtractTask::getBillingTraceId, current.getBillingTraceId());
            }
            update.set(RightHandExtractTask::getInputSnapshot, updatedSnapshot);
            update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            if (extractTaskService.getBaseMapper().update(null, update) == 0) {
                log.info("覆盖删除标记竞争失败: taskId={}", taskId);
                throw new TextTaskExecutionRejectedException();
            }
        });
    }

    private void softDeleteAutoExtractedAssets(Long projectId, Long episodeId, List<String> extractTypes, Long taskId) {
        LambdaQueryWrapper<RightHandRolePropScene> mainQuery = Wrappers.lambdaQuery();
        mainQuery.eq(RightHandRolePropScene::getProjectId, projectId);
        mainQuery.eq(RightHandRolePropScene::getEpisodeId, episodeId);
        mainQuery.eq(RightHandRolePropScene::getCreateSource, "auto");
        mainQuery.eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL);
        if (CollectionUtil.isNotEmpty(extractTypes)) {
            mainQuery.in(RightHandRolePropScene::getAssetType, extractTypes);
        }
        mainQuery.select(RightHandRolePropScene::getId, RightHandRolePropScene::getAssetType);
        List<RightHandRolePropScene> toDelete = rpsService.list(mainQuery);
        if (CollectionUtil.isEmpty(toDelete)) {
            log.info("重新生成：无需删除的自动提取资产: projectId={}, episodeId={}, types={}", projectId, episodeId, extractTypes);
            return;
        }
        List<Long> mainIds =
                toDelete.stream().map(RightHandRolePropScene::getId).collect(java.util.stream.Collectors.toList());
        List<Long> sceneIds = toDelete.stream()
                .filter(asset -> Objects.equals(ASSET_TYPE_SCENE, asset.getAssetType()))
                .map(RightHandRolePropScene::getId)
                .collect(java.util.stream.Collectors.toList());
        Date softDeleteTime = DateUtils.getNowDate();
        log.info(
                "重新生成：准备软删自动提取资产: projectId={}, episodeId={}, types={}, count={}",
                projectId,
                episodeId,
                extractTypes,
                mainIds.size());

        LambdaUpdateWrapper<RightHandRolePropSceneFormImage> imgDel = Wrappers.lambdaUpdate();
        imgDel.in(RightHandRolePropSceneFormImage::getAssetId, mainIds);
        imgDel.eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL);
        imgDel.set(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_DELETED);
        imgDel.set(RightHandRolePropSceneFormImage::getUpdateTime, softDeleteTime);
        rpsFormImageService.update(imgDel);

        LambdaUpdateWrapper<RightHandRolePropSceneForm> formDel = Wrappers.lambdaUpdate();
        formDel.in(RightHandRolePropSceneForm::getAssetId, mainIds);
        formDel.eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL);
        formDel.set(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_DELETED);
        formDel.set(RightHandRolePropSceneForm::getUpdateTime, softDeleteTime);
        rpsFormService.update(formDel);

        LambdaUpdateWrapper<RightHandRoleVoiceBinding> voiceDel = Wrappers.lambdaUpdate();
        voiceDel.in(RightHandRoleVoiceBinding::getAssetId, mainIds);
        voiceDel.eq(RightHandRoleVoiceBinding::getDelFlag, DEL_FLAG_NORMAL);
        voiceDel.set(RightHandRoleVoiceBinding::getDelFlag, DEL_FLAG_DELETED);
        voiceDel.set(RightHandRoleVoiceBinding::getUpdateTime, softDeleteTime);
        roleVoiceBindingService.update(voiceDel);

        LambdaUpdateWrapper<RightHandRolePropScene> mainDel = Wrappers.lambdaUpdate();
        mainDel.in(RightHandRolePropScene::getId, mainIds);
        mainDel.eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL);
        mainDel.set(RightHandRolePropScene::getDelFlag, DEL_FLAG_DELETED);
        mainDel.set(RightHandRolePropScene::getDeleteReason, DELETE_REASON_AUTO_OVERWRITE);
        mainDel.set(RightHandRolePropScene::getDeletedAt, softDeleteTime);
        mainDel.set(RightHandRolePropScene::getDeleteTaskId, taskId);
        mainDel.set(RightHandRolePropScene::getUpdateTime, softDeleteTime);
        rpsService.update(mainDel);

        if (CollectionUtil.isNotEmpty(sceneIds)) {
            LambdaUpdateWrapper<RightHandScenePlot> plotDel = Wrappers.lambdaUpdate();
            plotDel.in(RightHandScenePlot::getSceneId, sceneIds);
            plotDel.eq(RightHandScenePlot::getCreateSource, "auto");
            plotDel.eq(RightHandScenePlot::getDelFlag, DEL_FLAG_NORMAL);
            plotDel.set(RightHandScenePlot::getDelFlag, DEL_FLAG_DELETED);
            plotDel.set(RightHandScenePlot::getUpdateTime, softDeleteTime);
            plotDel.set(RightHandScenePlot::getUpdateBy, "system");
            scenePlotService.update(plotDel);
        }

        log.info("重新生成：软删完成: projectId={}, episodeId={}, deletedMainCount={}", projectId, episodeId, mainIds.size());
    }

    private void parseAndPersistCharacters(
            JsonNode result,
            ExistingAssetLib lib,
            Long projectId,
            Long episodeId,
            Long userId,
            List<RpsAssetVO> allAssets,
            boolean strictPersistence) {
        if (Objects.isNull(result)) {
            if (strictPersistence) {
                throw new ServiceException("角色结果异常");
            }
            return;
        }

        JsonNode newChars = result.get("new_characters");
        JsonNode updatedChars = result.get("updated_characters");
        if (strictPersistence
                && !((Objects.nonNull(newChars) && newChars.isArray())
                        || (Objects.nonNull(updatedChars) && updatedChars.isArray()))) {
            throw new ServiceException("角色结果异常");
        }
        if (Objects.nonNull(newChars) && newChars.isArray()) {
            for (JsonNode item : newChars) {
                try {
                    if (strictPersistence && (!item.isObject() || StrUtil.isBlank(helper.getJsonText(item, "name")))) {
                        throw new ServiceException("角色结果异常");
                    }
                    persistSingleCharacter(item, lib, projectId, episodeId, userId, allAssets);
                } catch (Exception e) {
                    String name = helper.getJsonText(item, "name");
                    log.error("持久化单条角色失败: name={}", name, e);
                    if (strictPersistence) {
                        throw new ServiceException("角色保存失败");
                    }
                }
            }
        }

        if (Objects.nonNull(updatedChars) && updatedChars.isArray()) {
            for (JsonNode item : updatedChars) {
                try {
                    String name = helper.getJsonText(item, "name");
                    if (StrUtil.isBlank(name)) {
                        if (strictPersistence) {
                            throw new ServiceException("角色结果异常");
                        }
                        continue;
                    }
                    String updatedIntroduction = helper.getJsonText(item, "updated_introduction");
                    List<String> updatedAliases = helper.getJsonTextArray(item, "updated_aliases");
                    Long matchedAssetId = updateCharacterInfo(
                            name, updatedIntroduction, updatedAliases, projectId, userId, strictPersistence);
                    if (Objects.nonNull(matchedAssetId)) {
                        mergeCharacterAppearances(matchedAssetId, item, projectId, userId, strictPersistence);
                    }
                } catch (Exception e) {
                    log.error("更新角色信息失败", e);
                    if (strictPersistence) {
                        throw new ServiceException("角色保存失败");
                    }
                }
            }
        }
    }

    private void mergeCharacterAppearances(
            Long assetId, JsonNode item, Long projectId, Long userId, boolean strictPersistence) {
        JsonNode appearances = item.get("new_appearances");
        if (Objects.isNull(appearances) || !appearances.isArray() || appearances.isEmpty()) {
            return;
        }
        List<RightHandRolePropSceneForm> existingForms =
                rpsFormService.list(Wrappers.<RightHandRolePropSceneForm>lambdaQuery()
                        .select(RightHandRolePropSceneForm::getId, RightHandRolePropSceneForm::getName)
                        .eq(RightHandRolePropSceneForm::getAssetId, assetId)
                        .eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL));
        Set<String> existingNames = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (RightHandRolePropSceneForm form : existingForms) {
            if (StrUtil.isNotBlank(form.getName())) {
                existingNames.add(form.getName().trim());
            }
        }
        RightHandRolePropScene asset = rpsService.getById(assetId);
        if (Objects.isNull(asset)) {
            return;
        }
        for (JsonNode appearance : appearances) {
            try {
                String appearanceName = helper.getJsonText(appearance, "name");
                if (StrUtil.isBlank(appearanceName)) {
                    continue;
                }
                String composedName = asset.getName() + "_" + appearanceName.trim();
                if (existingNames.contains(composedName)) {
                    log.info("形态增量命中已有形态,跳过创建: assetId={}, formName={}", assetId, composedName);
                    continue;
                }
                String changeReason = helper.getJsonText(appearance, "change_reason");
                JsonNode visualDelta = appearance.get("visual_delta");
                String promptText =
                        Objects.nonNull(visualDelta) && !visualDelta.isNull() ? visualDelta.toString() : null;

                RightHandRolePropSceneForm form = new RightHandRolePropSceneForm();
                form.setAssetId(assetId);
                form.setProjectId(projectId);
                form.setEpisodeId(asset.getEpisodeId());
                form.setUserId(userId);
                form.setName(composedName);
                form.setChangeReason(StrUtil.blankToDefault(changeReason, appearanceName.trim()));
                form.setPromptText(promptText);
                form.setVisualDescStatus(
                        StrUtil.isNotBlank(promptText) ? VISUAL_DESC_STATUS_COMPLETED : VISUAL_DESC_STATUS_PENDING);
                form.setCreateSource("auto");
                form.setDelFlag(DEL_FLAG_NORMAL);
                form.setCreateTime(DateUtils.getNowDate());
                form.setCreateBy(String.valueOf(userId));
                if (!rpsFormService.save(form)) {
                    throw new ServiceException("形态保存失败");
                }
                existingNames.add(composedName);
                log.info(
                        "形态增量新增: assetId={}, formId={}, formName={}, changeReason={}",
                        assetId,
                        form.getId(),
                        composedName,
                        changeReason);
            } catch (Exception e) {
                log.error("形态增量单条创建失败: assetId={}", assetId, e);
                if (strictPersistence) {
                    throw new ServiceException("形态保存失败");
                }
            }
        }
    }

    private void persistSingleCharacter(
            JsonNode item,
            ExistingAssetLib lib,
            Long projectId,
            Long episodeId,
            Long userId,
            List<RpsAssetVO> allAssets) {
        String name = helper.getJsonText(item, "name");
        if (StrUtil.isBlank(name)) {
            return;
        }

        List<String> newAliases = helper.parseAliases(name, helper.getJsonText(item, "aliases"));
        if (helper.matchesAnyAlias(name, newAliases, lib.getCharacterNames(), lib.getCharacterAliasMap())) {
            return;
        }

        String introduction = helper.getJsonText(item, "introduction");
        String gender = helper.getJsonText(item, "gender");
        String ageRange = helper.getJsonText(item, "age_range");
        String roleLevel = helper.getJsonText(item, "role_level");
        String expectedAppearances = buildExpectedAppearances(item);
        List<String> aliasesList = helper.getJsonTextArray(item, "aliases");
        String aliasesName = aliasesList.isEmpty() ? null : String.join(",", aliasesList);
        String profileData =
                buildCharacterProfileData(item, name, aliasesName, introduction, gender, ageRange, roleLevel);

        RightHandRolePropScene mainEntity = new RightHandRolePropScene();
        mainEntity.setProjectId(projectId);
        mainEntity.setEpisodeId(episodeId);
        mainEntity.setUserId(userId);
        mainEntity.setName(name);
        mainEntity.setAliasesName(aliasesName);
        mainEntity.setIntroduction(introduction);
        mainEntity.setGender(gender);
        mainEntity.setAgeRange(ageRange);
        mainEntity.setRoleLevel(roleLevel);
        mainEntity.setProfileData(profileData);
        mainEntity.setExpectedAppearances(expectedAppearances);
        mainEntity.setAssetType(ASSET_TYPE_CHARACTER);
        mainEntity.setDelFlag(DEL_FLAG_NORMAL);
        mainEntity.setCreateTime(DateUtils.getNowDate());
        mainEntity.setCreateBy(String.valueOf(userId));
        mainEntity.setCreateSource("auto");
        if (!rpsService.save(mainEntity) || Objects.isNull(mainEntity.getId())) {
            throw new ServiceException("角色保存失败");
        }

        allAssets.add(buildAssetVO(mainEntity, List.of()));
        lib.addCharacter(name, newAliases);
    }

    private void parseAndPersistScenes(
            JsonNode result,
            ExistingAssetLib lib,
            Long projectId,
            Long episodeId,
            Long userId,
            List<RpsAssetVO> allAssets) {
        if (Objects.isNull(result)) {
            log.error("场景提取结果为空: projectId={}, episodeId={}", projectId, episodeId);
            throw new ServiceException("场景结果异常");
        }

        JsonNode locations = result.get("locations");
        if (Objects.isNull(locations) || !locations.isArray() || locations.isEmpty()) {
            log.error("场景提取缺少有效 locations: projectId={}, episodeId={}", projectId, episodeId);
            throw new ServiceException("场景结果异常");
        }

        int successCount = 0;
        int failedCount = 0;

        for (JsonNode item : locations) {
            try {
                NormalizedScene normalizedScene = SceneExtractionNormalizer.normalize(item);
                if (normalizedScene.defaulted()) {
                    log.warn(
                            "场景时间缺失，使用统一默认时间: projectId={}, episodeId={}, sceneName={}",
                            projectId,
                            episodeId,
                            normalizedScene.canonicalName());
                }
                persistSingleScene(normalizedScene, lib, projectId, episodeId, userId, allAssets);
                successCount++;
            } catch (Exception e) {
                String name = helper.getJsonText(item, "name");
                log.error("持久化单条场景失败: name={}", name, e);
                failedCount++;
            }
        }

        if (failedCount > 0) {
            log.error(
                    "场景提取结果不完整: projectId={}, episodeId={}, total={}, success={}, failed={}",
                    projectId,
                    episodeId,
                    locations.size(),
                    successCount,
                    failedCount);
            throw new ServiceException("场景结果异常");
        }
    }

    private void persistSingleScene(
            NormalizedScene normalizedScene,
            ExistingAssetLib lib,
            Long projectId,
            Long episodeId,
            Long userId,
            List<RpsAssetVO> allAssets) {
        JsonNode item = normalizedScene.item();
        String sceneName = normalizedScene.canonicalName();

        Long sceneId = lib.findSceneIdByName(sceneName);
        RightHandRolePropScene mainEntity = null;
        if (Objects.nonNull(sceneId)) {
            log.info("场景资产复用: sceneName={}, sceneId={}", sceneName, sceneId);
        } else {
            String summary = helper.getJsonText(item, "summary");
            boolean hasCrowd = item.has("has_crowd") && item.get("has_crowd").asBoolean(false);
            String crowdDescription = helper.getJsonText(item, "crowd_description");
            List<String> availableSlots = helper.getJsonTextArray(item, "available_slots");
            String availableSlotsJson = availableSlots.isEmpty() ? null : helper.toJsonString(availableSlots);
            String introduction = helper.getJsonText(item, "introduction");

            mainEntity = new RightHandRolePropScene();
            mainEntity.setProjectId(projectId);
            mainEntity.setEpisodeId(episodeId);
            mainEntity.setUserId(userId);
            mainEntity.setName(sceneName);
            mainEntity.setIntroduction(StrUtil.isNotBlank(introduction) ? introduction : null);
            mainEntity.setSummary(summary);
            mainEntity.setAvailableSlots(availableSlotsJson);
            mainEntity.setHasCrowd(hasCrowd ? 1 : 0);
            mainEntity.setCrowdDescription(crowdDescription);

            mainEntity.setProfileData(buildSceneProfileData(
                    item, sceneName, introduction, summary, availableSlotsJson, hasCrowd, crowdDescription));
            mainEntity.setAssetType(ASSET_TYPE_SCENE);
            mainEntity.setDelFlag(DEL_FLAG_NORMAL);
            mainEntity.setCreateTime(DateUtils.getNowDate());
            mainEntity.setCreateBy(String.valueOf(userId));
            mainEntity.setUpdateTime(DateUtils.getNowDate());
            mainEntity.setUpdateBy(String.valueOf(userId));
            mainEntity.setCreateSource("auto");
            if (!rpsService.save(mainEntity) || Objects.isNull(mainEntity.getId())) {
                log.error("场景主资产保存失败: projectId={}, episodeId={}, sceneName={}", projectId, episodeId, sceneName);
                throw new ServiceException("场景保存失败");
            }
            sceneId = mainEntity.getId();
            lib.addScene(sceneName, sceneId);
            allAssets.add(buildAssetVO(mainEntity, List.of()));
        }
    }

    private void parseAndPersistProps(
            JsonNode result,
            ExistingAssetLib lib,
            Long projectId,
            Long episodeId,
            Long userId,
            List<RpsAssetVO> allAssets,
            boolean strictPersistence) {
        if (Objects.isNull(result)) {
            if (strictPersistence) {
                throw new ServiceException("道具结果异常");
            }
            return;
        }

        JsonNode props = result.get("props");
        if (Objects.isNull(props) || !props.isArray()) {
            if (strictPersistence) {
                throw new ServiceException("道具结果异常");
            }
            return;
        }

        for (JsonNode item : props) {
            try {
                if (strictPersistence
                        && (!item.isObject()
                                || StrUtil.isBlank(helper.getJsonText(item, "name"))
                                || StrUtil.isBlank(helper.getJsonText(item, "summary"))
                                || StrUtil.isBlank(helper.getJsonText(item, "description")))) {
                    throw new ServiceException("道具结果异常");
                }
                persistSingleProp(item, lib, projectId, episodeId, userId, allAssets);
            } catch (Exception e) {
                String name = helper.getJsonText(item, "name");
                log.error("持久化单条道具失败: name={}", name, e);
                if (strictPersistence) {
                    throw new ServiceException("道具保存失败");
                }
            }
        }
    }

    private void persistSingleProp(
            JsonNode item,
            ExistingAssetLib lib,
            Long projectId,
            Long episodeId,
            Long userId,
            List<RpsAssetVO> allAssets) {
        String name = helper.getJsonText(item, "name");
        String summary = helper.getJsonText(item, "summary");
        String description = helper.getJsonText(item, "description");
        if (StrUtil.isBlank(name) || StrUtil.isBlank(summary) || StrUtil.isBlank(description)) {
            return;
        }

        List<String> newAliases = helper.parseAliases(name, null);
        if (helper.matchesAnyAlias(name, newAliases, lib.getPropNames(), lib.getPropAliasMap())) {
            return;
        }

        String cleanDescription = helper.resolvePropVisualDescription(name, summary, description);

        RightHandRolePropScene mainEntity = new RightHandRolePropScene();
        mainEntity.setProjectId(projectId);
        mainEntity.setEpisodeId(episodeId);
        mainEntity.setUserId(userId);
        mainEntity.setName(name);
        mainEntity.setSummary(summary);
        mainEntity.setIntroduction(cleanDescription);
        mainEntity.setProfileData(buildPropProfileData(item, name, summary, cleanDescription));
        mainEntity.setAssetType(ASSET_TYPE_PROP);
        mainEntity.setDelFlag(DEL_FLAG_NORMAL);
        mainEntity.setCreateTime(DateUtils.getNowDate());
        mainEntity.setCreateSource("auto");
        if (!rpsService.save(mainEntity) || Objects.isNull(mainEntity.getId())) {
            throw new ServiceException("道具保存失败");
        }

        allAssets.add(buildAssetVO(mainEntity, List.of()));
        lib.addProp(name, newAliases);
    }

    private Long updateCharacterInfo(
            String name,
            String updatedIntroduction,
            List<String> updatedAliases,
            Long projectId,
            Long userId,
            boolean strictPersistence) {
        try {
            LambdaQueryWrapper<RightHandRolePropScene> query = Wrappers.lambdaQuery();
            query.select(
                    RightHandRolePropScene::getId,
                    RightHandRolePropScene::getIntroduction,
                    RightHandRolePropScene::getAliasesName);
            query.eq(RightHandRolePropScene::getProjectId, projectId);
            query.eq(RightHandRolePropScene::getUserId, userId);
            query.eq(RightHandRolePropScene::getName, name);
            query.eq(RightHandRolePropScene::getAssetType, ASSET_TYPE_CHARACTER);
            query.eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL);
            query.orderByAsc(RightHandRolePropScene::getId);
            query.last("LIMIT 1");
            RightHandRolePropScene existing = rpsService.getOne(query, false);

            if (Objects.isNull(existing)) {
                log.info("updated_characters 未命中已有角色: projectId={}, name={}", projectId, name);
                return null;
            }

            boolean hasIntroductionUpdate = StrUtil.isNotBlank(updatedIntroduction);
            boolean hasAliasUpdate = CollectionUtil.isNotEmpty(updatedAliases);
            if (!hasIntroductionUpdate && !hasAliasUpdate) {
                return existing.getId();
            }

            LambdaUpdateWrapper<RightHandRolePropScene> update = Wrappers.lambdaUpdate();
            update.eq(RightHandRolePropScene::getId, existing.getId());
            update.eq(RightHandRolePropScene::getProjectId, projectId);
            update.eq(RightHandRolePropScene::getUserId, userId);
            update.eq(RightHandRolePropScene::getAssetType, ASSET_TYPE_CHARACTER);
            update.eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL);
            update.set(RightHandRolePropScene::getUpdateTime, DateUtils.getNowDate());
            update.set(RightHandRolePropScene::getUpdateBy, String.valueOf(userId));

            if (hasIntroductionUpdate) {
                String existingIntro = StrUtil.blankToDefault(existing.getIntroduction(), "");
                String addText = updatedIntroduction.trim();
                if (existingIntro.isEmpty()) {
                    update.set(RightHandRolePropScene::getIntroduction, addText);
                } else if (!existingIntro.contains(addText)) {
                    update.set(RightHandRolePropScene::getIntroduction, existingIntro + " " + addText);
                }
            }

            if (hasAliasUpdate) {
                String existingAliases = StrUtil.blankToDefault(existing.getAliasesName(), "");
                Set<String> allAliases = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
                for (String a : existingAliases.split("[,，]")) {
                    String t = a.trim();
                    if (StrUtil.isNotBlank(t)) {
                        allAliases.add(t);
                    }
                }
                for (String a : updatedAliases) {
                    if (StrUtil.isNotBlank(a)) {
                        allAliases.add(a.trim());
                    }
                }
                update.set(RightHandRolePropScene::getAliasesName, String.join(",", allAliases));
            }

            if (!rpsService.update(update)) {
                throw new ServiceException("角色保存失败");
            }
            log.info(
                    "updated_characters 命中并更新: projectId={}, name={}, intro={}, aliases={}",
                    projectId,
                    name,
                    hasIntroductionUpdate,
                    hasAliasUpdate);
            return existing.getId();
        } catch (Exception e) {
            log.error("更新角色信息失败: name={}", name, e);
            if (strictPersistence) {
                throw e instanceof RuntimeException runtimeException
                        ? runtimeException
                        : new ServiceException("角色保存失败");
            }
            return null;
        }
    }

    private boolean isMqEnabled() {
        try {
            return rocketMqConfigManager.isEnabled();
        } catch (Exception e) {
            log.warn("读取MQ配置失败，默认不启用MQ: {}", e.getMessage());
            return false;
        }
    }

    private Runnable buildFormBatchLocalJob(
            Long taskId,
            Long userId,
            cn.tolim.righthand.application.core.rps.queue.BatchTaskLocalOrchestrator.Spec spec,
            java.util.function.Supplier<String> body) {
        return () -> batchTaskLocalOrchestrator.run(taskId, userId, spec, body, () -> {
            String dispatchToken = taskQueueService.currentLocalDispatchToken(taskId);
            if (Objects.equals(TASK_TYPE_FORM_GENERATE_BATCH, spec.taskType)) {
                try {
                    boolean billingClosed =
                            extractBillingService.settleOrRefundAfterExecutionFailure(taskId, userId, dispatchToken);
                    if (!billingClosed) {
                        log.warn("本地批量形态生成异常计费尚未收敛，保留冻结等待补偿: taskId={}", taskId);
                    }
                } catch (Exception billingEx) {
                    log.error("本地批量形态生成异常计费收口失败: taskId={}", taskId, billingEx);
                }
            } else {
                settleFormBatchDispatchCycle(taskId, userId, spec.taskType, dispatchToken);
            }
            releaseBatchFormLocks(taskId, spec.taskType, dispatchToken);
        });
    }

    private void settleFormBatchDispatchCycle(Long taskId, Long userId, String taskType, String dispatchToken) {
        if (Objects.equals(TASK_TYPE_FORM_GENERATE_BATCH, taskType) || StrUtil.isBlank(dispatchToken)) {
            return;
        }
        try {
            boolean closed = extractBillingService.settleBilling(
                    taskId, userId, Map.of("aggregation_complete", true), dispatchToken);
            if (!closed) {
                log.warn("图片批量父周期尚未收口: taskId={}, taskType={}", taskId, taskType);
            }
        } catch (Exception billingEx) {
            log.error("图片批量父周期收口失败: taskId={}, taskType={}", taskId, taskType, billingEx);
        }
    }

    private boolean enqueueExtractAfterCommit(
            Long taskId, Long projectId, Long episodeId, Long userId, String modelCode, boolean mqEnabled) {
        try {
            boolean enqueued;
            if (mqEnabled) {
                enqueued = taskQueueService.submitMqTaskNow(
                        taskId, projectId, episodeId, userId, modelCode, TASK_TYPE_ASSET_EXTRACT);
            } else {
                Runnable job = () -> runExtractLocally(taskId, projectId, episodeId, userId);
                enqueued = taskQueueService.submitLocalTaskNow(
                        taskId, projectId, episodeId, userId, modelCode, TASK_TYPE_ASSET_EXTRACT, job);
            }
            if (!enqueued) {
                log.warn("提取任务入队失败(已回滚PENDING/被取消推进)，走失败兜底: taskId={}", taskId);
                failExtractEnqueue(taskId, projectId, episodeId, userId);
                return false;
            }
            return true;
        } catch (Exception ex) {
            log.error("提取任务入队异常, 显式退款 + 标记FAILED, taskId={}", taskId, ex);
            failExtractEnqueue(taskId, projectId, episodeId, userId);
            return false;
        }
    }

    private void failExtractEnqueue(Long taskId, Long projectId, Long episodeId, Long userId) {
        RightHandExtractTask current = extractTaskService.getOne(
                Wrappers.<RightHandExtractTask>lambdaQuery()
                        .select(RightHandExtractTask::getId, RightHandExtractTask::getBillingTraceId)
                        .eq(RightHandExtractTask::getId, taskId)
                        .last("LIMIT 1"),
                false);
        String expectedTraceId = current == null ? null : current.getBillingTraceId();
        boolean failed;
        try {
            failed = updateTaskFailedBeforeExecution(taskId, expectedTraceId, "任务提交失败");
        } catch (Exception e) {
            log.error("提取任务入队失败兜底标记FAILED异常, taskId={}", taskId, e);
            failed = false;
        }
        if (!failed) {
            log.info("提取任务入队失败兜底跳过(任务已非PENDING/QUEUED/PROCESSING): taskId={}", taskId);
            return;
        }
        try {
            extractBillingService.refundBilling(taskId, userId, expectedTraceId);
        } catch (Exception refundEx) {
            log.error("提取任务入队失败退款异常，等待补偿收口: taskId={}, traceId={}", taskId, expectedTraceId, refundEx);
        }
        try {
            releaseExtractLockForTask(taskId, expectedTraceId);
        } catch (Exception ignore) {
        }
        try {
            taskQueueService.releaseSlots(taskId, expectedTraceId);
        } catch (Exception ignore) {
        }
        try {
            sseManager.sendError(taskId, "任务提交失败");
        } catch (Exception ignore) {
        }
    }

    private boolean updateTaskFailedBeforeExecution(Long taskId, String expectedTraceId, String errorMessage) {
        if (StrUtil.isBlank(expectedTraceId)) {
            return false;
        }
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_QUEUED);
        update.eq(RightHandExtractTask::getBillingTraceId, expectedTraceId);
        update.set(RightHandExtractTask::getStatus, TASK_STATUS_FAILED);
        update.set(RightHandExtractTask::getErrorMessage, errorMessage)
                .set(RightHandExtractTask::getErrorDetailJson, TaskErrorSnapshot.fromMessage(errorMessage));
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        return extractTaskService.getBaseMapper().update(null, update) > 0;
    }

    private void executeAsync(Long taskId, Long projectId, Long episodeId, Long userId, String modelCode) {
        CompletableFuture.runAsync(() -> runExtractLocally(taskId, projectId, episodeId, userId), getExtractExecutor());
    }

    private void runExtractLocally(Long taskId, Long projectId, Long episodeId, Long userId) {
        String dispatchToken = taskQueueService.currentLocalDispatchToken(taskId);
        try {
            if (StrUtil.isBlank(dispatchToken)) {
                throw new TextTaskExecutionRejectedException();
            }
            boolean claimed = isCurrentProcessingCycle(taskId, dispatchToken);
            if (!claimed) {
                log.info("本地提取任务周期已变化，跳过执行: taskId={}", taskId);
                return;
            }
            markTaskProcessing(taskId);
            List<RpsAssetVO> results = doExtract(taskId, projectId, episodeId, userId, dispatchToken);

            if (isTaskCancelled(taskId)) {
                if (!updateTaskCancelled(taskId, dispatchToken, results != null ? results.size() : 0)) {
                    log.info("本地提取消收口跳过，周期已变化: taskId={}", taskId);
                    return;
                }
                sseManager.sendCancelled(taskId, "用户取消");
                try {
                    Map<String, Object> usageData = extractBillingService.aggregateTokenUsage(taskId);
                    log.info("本地提取被取消，按实际用量结算: taskId={}, usageData={}", taskId, usageData);
                    extractBillingService.settleBilling(taskId, userId, usageData, dispatchToken);
                } catch (Exception billingEx) {
                    log.error("本地取消结算失败（不影响业务结果）, taskId={}", taskId, billingEx);
                }
                releaseExtractLockForTask(taskId, dispatchToken);
                clearCancelFlag(taskId, dispatchToken);
                releaseTaskSlots(taskId, dispatchToken);
                log.info("本地线程池提取被取消: taskId={}, partialCount={}", taskId, results != null ? results.size() : 0);
                return;
            }

            String resultJson = OBJECT_MAPPER.writeValueAsString(results);
            if (!updateTaskSuccess(taskId, dispatchToken, results.size(), resultJson)) {
                log.info("本地提取成功收口跳过，周期已变化: taskId={}", taskId);
                return;
            }
            try {
                Map<String, Object> usageData = extractBillingService.aggregateTokenUsage(taskId);
                log.info("提取主任务结算前usageData: taskId={}, usageData={}", taskId, usageData);
                extractBillingService.settleBilling(taskId, userId, usageData, dispatchToken);
            } catch (Exception billingEx) {
                log.error("本地线程池提取结算失败（不影响业务结果）, taskId={}", taskId, billingEx);
            }
            releaseExtractLockForTask(taskId, dispatchToken);
            releaseTaskSlots(taskId, dispatchToken);
            sseManager.sendComplete(taskId, results);
            log.info("本地线程池提取完成: taskId={}, count={}", taskId, results.size());
        } catch (BatchTaskExecutionRejectedException rejected) {
            log.info("本地提取在提交周期内取消: taskId={}", taskId);
            cancelManagedBatchTask(taskId, userId);
        } catch (PartialExtractionException partialEx) {
            List<RpsAssetVO> partialAssets =
                    partialEx.getPartialAssets() == null ? List.of() : partialEx.getPartialAssets();
            log.warn("本地线程池提取部分完成: taskId={}, partialCount={}", taskId, partialAssets.size());
            boolean terminalOwned = false;
            try {
                String partialResultJson = OBJECT_MAPPER.writeValueAsString(partialAssets);
                boolean updated = updateTaskPartialFailed(
                        taskId, dispatchToken, partialAssets.size(), partialResultJson, partialEx.getMessage());
                if (updated) {
                    terminalOwned = true;
                    try {
                        Map<String, Object> usageData = extractBillingService.aggregateTokenUsage(taskId);
                        log.info("本地提取部分完成结算: taskId={}, usageData={}", taskId, usageData);
                        extractBillingService.settleBilling(taskId, userId, usageData, dispatchToken);
                    } catch (Exception billingEx) {
                        log.error("本地提取部分完成结算失败: taskId={}", taskId, billingEx);
                    }
                    try {
                        sseManager.sendPartialFailed(
                                taskId, partialAssets, "提取部分完成，可继续生成（已提取" + partialAssets.size() + "个资产）");
                    } catch (Exception sseEx) {
                        log.warn("本地提取部分完成事件发送失败: taskId={}", taskId, sseEx);
                    }
                }
            } catch (Exception updateEx) {
                log.error("本地提取部分完成状态更新失败: taskId={}", taskId, updateEx);
            } finally {
                if (terminalOwned) {
                    releaseExtractLockForTask(taskId, dispatchToken);
                    releaseTaskSlots(taskId, dispatchToken);
                }
            }
        } catch (Exception e) {
            log.error("本地线程池提取失败: taskId={}", taskId, e);
            cn.tolim.righthand.application.core.common.error.TaskErrorResult errorResult =
                    cn.tolim.righthand.application.core.common.error.ErrorNormalizer.normalize(e);
            if (!updateTaskFailed(taskId, dispatchToken, errorResult)) {
                log.info("本地提取失败收口跳过，周期已变化: taskId={}", taskId);
                return;
            }
            try {
                boolean billingClosed =
                        extractBillingService.settleOrRefundAfterExecutionFailure(taskId, userId, dispatchToken);
                if (!billingClosed) {
                    log.warn("本地提取失败计费尚未收口，保留冻结等待补偿: taskId={}", taskId);
                }
            } catch (Exception billingEx) {
                log.error("本地提取失败计费收口异常，保留冻结等待补偿: taskId={}", taskId, billingEx);
            }
            releaseExtractLockForTask(taskId, dispatchToken);
            releaseTaskSlots(taskId, dispatchToken);
            sseManager.sendError(taskId, errorResult);
        }
    }

    private boolean updateTaskStatus(Long taskId, String targetStatus, String errorMessage, String currentStatus) {
        return updateTaskStatus(taskId, targetStatus, errorMessage, currentStatus, null);
    }

    private boolean updateTaskStatus(
            Long taskId, String targetStatus, String errorMessage, String currentStatus, String dispatchToken) {
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.eq(RightHandExtractTask::getStatus, currentStatus);
        if (StrUtil.isNotBlank(dispatchToken)) {
            update.eq(RightHandExtractTask::getBillingTraceId, dispatchToken);
        }
        update.set(RightHandExtractTask::getStatus, targetStatus);
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        if (errorMessage != null) {
            update.set(RightHandExtractTask::getErrorMessage, errorMessage)
                    .set(RightHandExtractTask::getErrorDetailJson, TaskErrorSnapshot.fromMessage(errorMessage));
        }
        int rows = extractTaskService.getBaseMapper().update(null, update);
        if (rows == 0) {
            log.warn("任务状态CAS失败, taskId={}, {}→{}", taskId, currentStatus, targetStatus);
        }
        return rows > 0;
    }

    private boolean updateTaskSuccess(Long taskId, String dispatchToken, int totalCount, String resultData) {
        if (StrUtil.isBlank(dispatchToken)) {
            throw new TextTaskExecutionRejectedException();
        }
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.eq(RightHandExtractTask::getStatus, TASK_STATUS_PROCESSING);
        update.eq(RightHandExtractTask::getBillingTraceId, dispatchToken);
        update.set(RightHandExtractTask::getStatus, TASK_STATUS_SUCCEEDED);
        update.set(RightHandExtractTask::getTotalCount, totalCount);
        update.set(RightHandExtractTask::getResultData, resultData);
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        int rows = extractTaskService.getBaseMapper().update(null, update);
        if (rows == 0) {
            log.warn("任务成功CAS失败, taskId={}", taskId);
        }
        return rows > 0;
    }

    private boolean isCurrentProcessingCycle(Long taskId, String dispatchToken) {
        RightHandExtractTask current = extractTaskService.getOne(
                Wrappers.<RightHandExtractTask>lambdaQuery()
                        .select(
                                RightHandExtractTask::getId,
                                RightHandExtractTask::getStatus,
                                RightHandExtractTask::getBillingTraceId)
                        .eq(RightHandExtractTask::getId, taskId)
                        .last("LIMIT 1"),
                false);
        return Objects.nonNull(current)
                && Objects.equals(TASK_STATUS_PROCESSING, current.getStatus())
                && Objects.equals(dispatchToken, current.getBillingTraceId());
    }

    private boolean updateTaskPartialFailed(
            Long taskId, String dispatchToken, int totalCount, String resultData, String errorMessage) {
        if (StrUtil.isBlank(dispatchToken)) {
            throw new TextTaskExecutionRejectedException();
        }
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.eq(RightHandExtractTask::getStatus, TASK_STATUS_PROCESSING);
        update.eq(RightHandExtractTask::getBillingTraceId, dispatchToken);
        update.set(RightHandExtractTask::getStatus, TASK_STATUS_PARTIAL_FAILED);
        update.set(RightHandExtractTask::getTotalCount, totalCount);
        update.set(RightHandExtractTask::getResultData, resultData);
        update.set(RightHandExtractTask::getErrorMessage, errorMessage)
                .set(RightHandExtractTask::getErrorDetailJson, TaskErrorSnapshot.fromMessage(errorMessage));
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        int rows = extractTaskService.getBaseMapper().update(null, update);
        if (rows == 0) {
            log.warn("任务部分完成CAS失败, taskId={}", taskId);
        }
        return rows > 0;
    }

    private boolean updateTaskFailed(Long taskId, String expectedTraceId, String errorMessage) {
        return updateTaskFailed(taskId, expectedTraceId, ErrorNormalizer.normalizeByMessage(errorMessage));
    }

    private boolean updateTaskFailed(Long taskId, String expectedTraceId, TaskErrorResult errorResult) {
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_QUEUED, TASK_STATUS_PROCESSING);
        if (StrUtil.isNotBlank(expectedTraceId)) {
            update.eq(RightHandExtractTask::getBillingTraceId, expectedTraceId);
        } else {
            update.isNull(RightHandExtractTask::getBillingTraceId);
        }
        update.set(RightHandExtractTask::getStatus, TASK_STATUS_FAILED);
        update.set(
                        RightHandExtractTask::getErrorMessage,
                        StrUtil.sub(
                                StrUtil.blankToDefault(errorResult.getRawMessage(), errorResult.getUserMessage()),
                                0,
                                500))
                .set(RightHandExtractTask::getErrorDetailJson, TaskErrorSnapshot.write(errorResult));
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        Integer rows = extractTaskService.getBaseMapper().update(null, update);
        return rows != null && rows > 0;
    }

    @SuppressWarnings("unchecked")
    private boolean casDeleteExtractLockIfMatch(String key, String existingToken) {
        if (StrUtil.isBlank(existingToken)) {
            return false;
        }
        try {
            Object ret = redisCache.redisTemplate.execute(
                    EXTRACT_LOCK_RELEASE_SCRIPT, java.util.Collections.singletonList(key), existingToken);
            return Objects.nonNull(ret) && ((Number) ret).longValue() > 0L;
        } catch (Exception e) {
            log.warn("提取僵尸锁 CAS 清理失败: key={}, msg={}", key, e.getMessage());
            return false;
        }
    }

    @Override
    public void releaseExtractLockForTask(Long taskId, String expectedTraceId) {
        try {
            RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
            if (task == null) {
                return;
            }
            if (!Objects.equals(expectedTraceId, task.getBillingTraceId())) {
                log.warn(
                        "提取锁释放跳过，任务周期已变化: taskId={}, expectedTraceId={}, currentTraceId={}",
                        taskId,
                        expectedTraceId,
                        task.getBillingTraceId());
                return;
            }
            batchTaskSlotService.releaseForTask(task);
            String lockToken = resolveExtractLockToken(task.getInputSnapshot());
            if (StrUtil.isBlank(lockToken)) {
                return;
            }
            releaseExtractLockIfMatch(task.getProjectId(), task.getEpisodeId(), lockToken);
        } catch (Exception e) {
            log.warn("释放提取锁异常, taskId={}", taskId, e);
        }
    }

    private void releaseExtractLockIfMatch(Long projectId, Long episodeId, String lockToken) {
        if (Objects.isNull(projectId) || Objects.isNull(episodeId) || StrUtil.isBlank(lockToken)) {
            return;
        }
        casDeleteExtractLockIfMatch(EXTRACT_LOCK_PREFIX + projectId + ":" + episodeId, lockToken);
    }

    private String resolveExtractLockToken(String inputSnapshot) {
        if (StrUtil.isBlank(inputSnapshot) || !inputSnapshot.trim().startsWith("{")) {
            return null;
        }
        try {
            JsonNode root = OBJECT_MAPPER.readTree(inputSnapshot);
            JsonNode tokenNode = root.get("extractLockToken");
            return tokenNode == null || tokenNode.isNull() ? null : StrUtil.trim(tokenNode.asText());
        } catch (Exception e) {
            log.warn("解析提取锁令牌失败: {}", e.getMessage());
            return null;
        }
    }

    @Override
    public void cancelTask(Long taskId, Long userId) {
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (Objects.isNull(task)) {
            log.info("取消失败，任务不存在: taskId={}", taskId);
            throw new ServiceException("任务不可用");
        }
        if (!Objects.equals(userId, task.getUserId())) {
            log.info("取消失败，任务不属于当前用户: taskId={}, userId={}, taskUserId={}", taskId, userId, task.getUserId());
            throw new ServiceException("无权操作");
        }

        String taskType = task.getTaskType();
        boolean cancelSupported = TASK_TYPE_ASSET_EXTRACT.equals(taskType)
                || TASK_TYPE_FORM_GENERATE_BATCH.equals(taskType)
                || TASK_TYPE_FORM_IMAGE_BATCH.equals(taskType)
                || TASK_TYPE_FORM_CARD_IMAGE_BATCH.equals(taskType)
                || TASK_TYPE_FORM_MULTI_VIEW.equals(taskType)
                || TASK_TYPE_STORYBOARD_MULTI_VIEW_IMAGE.equals(taskType)
                || TASK_TYPE_STORYBOARD_MULTI_GRID_IMAGE.equals(taskType)
                || TASK_TYPE_FORM_EDIT_CHAT.equals(taskType)
                || TASK_TYPE_IMAGE_UPSCALE.equals(taskType)
                || TASK_TYPE_STORYBOARD_EDIT_IMAGE.equals(taskType)
                || TASK_TYPE_STORYBOARD_IMAGE_UPSCALE.equals(taskType)
                || TASK_TYPE_STORYBOARD_IMAGE_GENERATE.equals(taskType)
                || TASK_TYPE_STORYBOARD_VIDEO_GENERATE.equals(taskType)
                || TASK_TYPE_STORYBOARD_SCRIPT_BATCH.equals(taskType)
                || TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH.equals(taskType)
                || TASK_TYPE_STORYBOARD_VIDEO_PROMPT_BATCH.equals(taskType)
                || TASK_TYPE_STORYBOARD_AUDIO_GENERATE.equals(taskType)
                || TASK_TYPE_STORYBOARD_LIP_SYNC_GENERATE.equals(taskType);
        if (!cancelSupported) {
            log.info("取消失败，该接口不支持此任务类型: taskId={}, taskType={}", taskId, taskType);
            throw new ServiceException("任务不匹配");
        }

        String currentStatus = task.getStatus();
        boolean activeStatus = TASK_STATUS_QUEUED.equals(currentStatus)
                || TASK_STATUS_PENDING.equals(currentStatus)
                || TASK_STATUS_PROCESSING.equals(currentStatus)
                || TASK_STATUS_FINALIZING.equals(currentStatus)
                || TASK_STATUS_RECOVERING.equals(currentStatus);
        boolean managedBatchTask = batchTaskSlotService.isManagedBatchTask(task);
        boolean chainRootTask = isCombinedChainRoot(task);
        if ((activeStatus && managedBatchTask) || chainRootTask) {
            setCancelFlag(taskId);
        }

        int stoppedChainChildren = cancelActiveOwnedChainChildren(task, userId);

        if (!activeStatus) {
            if (chainRootTask || stoppedChainChildren > 0) {
                return;
            }
            log.info("取消失败，任务状态不可取消: taskId={}, status={}", taskId, currentStatus);
            throw new ServiceException("任务已停止");
        }

        if (managedBatchTask) {
            cancelManagedBatchTask(taskId, userId);
            if (chainRootTask) {
                batchParentSubmissionGuard.execute(taskId, () -> {
                    persistChainCancelled(taskId);
                    return null;
                });
            }
            return;
        }

        if (TASK_STATUS_QUEUED.equals(currentStatus) || TASK_STATUS_PENDING.equals(currentStatus)) {
            boolean cancelled = taskQueueService.tryCancelQueuedOrPending(taskId);
            if (cancelled) {
                try {
                    extractBillingService.refundBilling(taskId, userId, task.getBillingTraceId());
                } catch (Exception refundEx) {
                    log.error("取消退款失败, 需人工介入: taskId={}", taskId, refundEx);
                }
                releasePendingTaskSpecificLock(task, task.getBillingTraceId());
                sseManager.sendCancelled(taskId, "用户取消");
                log.info("排队/待派发任务取消成功: taskId={}, fromStatus={}", taskId, currentStatus);
            } else {
                log.info("QUEUED/PENDING原子取消未命中(可能正在放行/已执行)，写cancel flag兜底: taskId={}", taskId);
                setCancelFlag(taskId);
            }
            return;
        }

        setCancelFlag(taskId);
        log.info("PROCESSING任务已写入cancel flag: taskId={}", taskId);
    }

    private void cancelManagedBatchTask(Long taskId, Long userId) {
        boolean changed = batchParentSubmissionGuard.execute(taskId, () -> {
            RightHandExtractTask current = extractTaskService.selectRightHandExtractTaskById(taskId);
            if (Objects.isNull(current) || !Objects.equals(userId, current.getUserId())) {
                throw new ServiceException("任务不可用");
            }
            if (TASK_STATUS_CANCELLED.equals(current.getStatus())) {
                return false;
            }
            if (!isCancelableActiveStatus(current.getStatus())) {
                throw new ServiceException("任务已停止");
            }
            String expectedTraceId = current.getBillingTraceId();
            if ((TASK_STATUS_PENDING.equals(current.getStatus()) || TASK_STATUS_QUEUED.equals(current.getStatus()))
                    && taskQueueService.tryCancelQueuedOrPending(taskId)) {
                refundCancelledPendingTask(taskId, userId, expectedTraceId);
                RightHandExtractTask cancelled = extractTaskService.selectRightHandExtractTaskById(taskId);
                releasePendingTaskSpecificLock(cancelled, expectedTraceId);
                batchParentResourceCleaner.releaseCancelledResources(cancelled);
                return true;
            }

            current = extractTaskService.selectRightHandExtractTaskById(taskId);
            if (Objects.isNull(current) || !Objects.equals(userId, current.getUserId())) {
                throw new ServiceException("任务不可用");
            }
            if (TASK_STATUS_CANCELLED.equals(current.getStatus())) {
                return false;
            }
            if (!isCancelableActiveStatus(current.getStatus())) {
                throw new ServiceException("任务已停止");
            }
            String statusBeforeCancel = current.getStatus();
            boolean startedVideo = TASK_TYPE_STORYBOARD_VIDEO_GENERATE.equals(current.getTaskType())
                    && isStartedVideoStatus(statusBeforeCancel);
            if (startedVideo) {
                int queuedClosed = mediaGenerationService.cancelQueuedVideoTasksForParent(taskId, userId);
                log.info("分镜视频停止前已关闭未提交子任务，已提交任务继续结算: taskId={}, queuedClosed={}", taskId, queuedClosed);
            }
            expectedTraceId = current.getBillingTraceId();
            boolean updated = extractTaskService.update(Wrappers.<RightHandExtractTask>lambdaUpdate()
                    .eq(RightHandExtractTask::getId, taskId)
                    .eq(RightHandExtractTask::getUserId, userId)
                    .eq(RightHandExtractTask::getBillingTraceId, expectedTraceId)
                    .in(
                            RightHandExtractTask::getStatus,
                            TASK_STATUS_PENDING,
                            TASK_STATUS_QUEUED,
                            TASK_STATUS_PROCESSING,
                            TASK_STATUS_FINALIZING,
                            TASK_STATUS_RECOVERING)
                    .set(RightHandExtractTask::getStatus, TASK_STATUS_CANCELLED)
                    .set(RightHandExtractTask::getErrorMessage, "用户取消")
                    .set(RightHandExtractTask::getErrorDetailJson, TaskErrorSnapshot.fromMessage("用户取消"))
                    .set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate()));
            if (!updated) {
                RightHandExtractTask latest = extractTaskService.selectRightHandExtractTaskById(taskId);
                if (Objects.isNull(latest) || !TASK_STATUS_CANCELLED.equals(latest.getStatus())) {
                    throw new ServiceException("任务已停止");
                }
                return false;
            }
            if (TASK_STATUS_PENDING.equals(statusBeforeCancel) || TASK_STATUS_QUEUED.equals(statusBeforeCancel)) {
                refundCancelledPendingTask(taskId, userId, expectedTraceId);
            } else if (!startedVideo) {
                try {
                    boolean billingClosed =
                            extractBillingService.settleOrRefundAfterExecutionFailure(taskId, userId, expectedTraceId);
                    if (!billingClosed) {
                        log.warn("取消任务计费尚未收敛，保留补偿: taskId={}, taskType={}", taskId, current.getTaskType());
                    }
                } catch (Exception billingEx) {
                    log.error("取消任务计费收口异常: taskId={}, taskType={}", taskId, current.getTaskType(), billingEx);
                }
            } else {
                log.info("分镜视频父任务停止不执行账户动作: taskId={}", taskId);
            }
            RightHandExtractTask cancelled = extractTaskService.selectRightHandExtractTaskById(taskId);
            releasePendingTaskSpecificLock(cancelled, expectedTraceId);
            batchParentResourceCleaner.releaseCancelledResources(cancelled);
            releaseTaskSlots(taskId, expectedTraceId);
            return true;
        });
        RightHandExtractTask cancelledTask = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (Objects.isNull(cancelledTask) || !TASK_STATUS_CANCELLED.equals(cancelledTask.getStatus())) {
            throw new ServiceException("任务已停止");
        }
        if (changed) {
            sseManager.sendCancelled(taskId, "用户取消");
        }
    }

    private boolean isCancelableActiveStatus(String status) {
        return TASK_STATUS_PENDING.equals(status)
                || TASK_STATUS_QUEUED.equals(status)
                || TASK_STATUS_PROCESSING.equals(status)
                || TASK_STATUS_FINALIZING.equals(status)
                || TASK_STATUS_RECOVERING.equals(status);
    }

    private boolean isStartedVideoStatus(String status) {
        return TASK_STATUS_PROCESSING.equals(status)
                || TASK_STATUS_FINALIZING.equals(status)
                || TASK_STATUS_RECOVERING.equals(status);
    }

    private void refundCancelledPendingTask(Long taskId, Long userId, String expectedTraceId) {
        try {
            extractBillingService.refundBilling(taskId, userId, expectedTraceId);
        } catch (Exception refundEx) {
            log.error("取消退款失败, 需人工介入: taskId={}", taskId, refundEx);
        }
    }

    private int cancelActiveOwnedChainChildren(RightHandExtractTask task, Long userId) {
        if (!isCombinedChainRoot(task)) {
            return 0;
        }
        BatchTaskSlotReservation parentReservation = batchTaskSlotService.reservationFromTask(task);
        if (parentReservation == null) {
            return 0;
        }
        return batchParentSubmissionGuard.execute(
                task.getId(), () -> cancelActiveOwnedChainChildrenLocked(task, userId, parentReservation));
    }

    private int cancelActiveOwnedChainChildrenLocked(
            RightHandExtractTask task, Long userId, BatchTaskSlotReservation parentReservation) {
        persistChainCancelled(task.getId());
        Set<Long> candidateIds = new LinkedHashSet<>();
        try {
            if (StrUtil.isNotBlank(task.getResultData())) {
                JsonNode childIds = OBJECT_MAPPER.readTree(task.getResultData()).path("chainChildTaskIds");
                if (childIds.isArray()) {
                    for (JsonNode childIdNode : childIds) {
                        if (childIdNode.canConvertToLong()) {
                            candidateIds.add(childIdNode.asLong());
                        }
                    }
                }
            }
        } catch (Exception ex) {
            log.warn("停止组合链读取结果子任务失败: taskId={}, err={}", task.getId(), ex.getMessage());
        }
        try {
            List<RightHandExtractTask> scopedChildren =
                    extractTaskService.list(Wrappers.<RightHandExtractTask>lambdaQuery()
                            .select(RightHandExtractTask::getId)
                            .eq(RightHandExtractTask::getUserId, userId)
                            .eq(RightHandExtractTask::getProjectId, parentReservation.projectId())
                            .eq(RightHandExtractTask::getEpisodeId, parentReservation.episodeId())
                            .in(
                                    RightHandExtractTask::getTaskType,
                                    TASK_TYPE_STORYBOARD_IMAGE_GENERATE,
                                    TASK_TYPE_STORYBOARD_VIDEO_GENERATE)
                            .in(
                                    RightHandExtractTask::getStatus,
                                    TASK_STATUS_PENDING,
                                    TASK_STATUS_QUEUED,
                                    TASK_STATUS_PROCESSING,
                                    TASK_STATUS_FINALIZING,
                                    TASK_STATUS_RECOVERING)
                            .eq(RightHandExtractTask::getDelFlag, DEL_FLAG_NORMAL));
            for (RightHandExtractTask child : scopedChildren) {
                candidateIds.add(child.getId());
            }
        } catch (Exception ex) {
            log.error("停止组合链扫描同owner子任务失败: taskId={}", task.getId(), ex);
            throw new ServiceException("任务繁忙，请稍后");
        }

        int stopped = 0;
        int failed = 0;
        for (Long childId : candidateIds) {
            try {
                if (Objects.equals(task.getId(), childId)) {
                    continue;
                }
                RightHandExtractTask child = extractTaskService.selectRightHandExtractTaskById(childId);
                BatchTaskSlotReservation childReservation = batchTaskSlotService.reservationFromTask(child);
                if (child == null
                        || childReservation == null
                        || !Objects.equals(userId, child.getUserId())
                        || !Objects.equals(parentReservation.ownerToken(), childReservation.ownerToken())
                        || !Objects.equals(parentReservation.projectId(), childReservation.projectId())
                        || !Objects.equals(parentReservation.episodeId(), childReservation.episodeId())
                        || !Set.copyOf(parentReservation.logicalTypes())
                                .equals(Set.copyOf(childReservation.logicalTypes()))
                        || !isCancelableActiveStatus(child.getStatus())) {
                    continue;
                }
                cancelTask(childId, userId);
                stopped++;
            } catch (Exception childEx) {
                if (isChainChildClosedOrDetached(childId, parentReservation)) {
                    stopped++;
                    log.info(
                            "停止组合链子任务已收口: rootTaskId={}, childTaskId={}, err={}",
                            task.getId(),
                            childId,
                            childEx.getMessage());
                } else {
                    failed++;
                    log.warn(
                            "停止组合链子任务失败: rootTaskId={}, childTaskId={}, err={}",
                            task.getId(),
                            childId,
                            childEx.getMessage());
                }
            }
        }
        if (failed > 0) {
            throw new ServiceException("任务繁忙，请稍后");
        }
        return stopped;
    }

    private boolean isChainChildClosedOrDetached(Long childId, BatchTaskSlotReservation parentReservation) {
        try {
            RightHandExtractTask child = extractTaskService.selectRightHandExtractTaskById(childId);
            if (child == null || !isCancelableActiveStatus(child.getStatus())) {
                return true;
            }
            BatchTaskSlotReservation childReservation = batchTaskSlotService.reservationFromTask(child);
            return childReservation != null
                    && !Objects.equals(parentReservation.ownerToken(), childReservation.ownerToken());
        } catch (Exception recheckEx) {
            log.warn("复核组合链子任务状态失败: childTaskId={}, err={}", childId, recheckEx.getMessage());
            return false;
        }
    }

    private void persistChainCancelled(Long taskId) {
        RightHandExtractTask current = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (current == null) {
            throw new ServiceException("任务不可用");
        }
        try {
            JSONObject result = StrUtil.isBlank(current.getResultData())
                    ? new JSONObject()
                    : JSON.parseObject(current.getResultData());
            if (Boolean.TRUE.equals(result.getBoolean("chainCancelled"))) {
                return;
            }
            result.put("chainCancelled", true);
            boolean updated = extractTaskService.update(Wrappers.<RightHandExtractTask>lambdaUpdate()
                    .eq(RightHandExtractTask::getId, taskId)
                    .eq(RightHandExtractTask::getUserId, current.getUserId())
                    .set(RightHandExtractTask::getResultData, result.toJSONString())
                    .set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate()));
            if (!updated) {
                throw new ServiceException("任务状态异常");
            }
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("持久化组合链停止标记失败: taskId={}", taskId, ex);
            throw new ServiceException("任务状态异常");
        }
    }

    private boolean isCombinedChainRoot(RightHandExtractTask task) {
        if (task == null
                || StrUtil.isBlank(task.getInputSnapshot())
                || batchTaskSlotService.reservationFromTask(task) == null) {
            return false;
        }
        try {
            JsonNode chainNext = OBJECT_MAPPER.readTree(task.getInputSnapshot()).path("chainNext");
            return chainNext.isObject() && chainNext.size() > 0;
        } catch (Exception ex) {
            log.warn("识别组合链根任务失败: taskId={}, err={}", task.getId(), ex.getMessage());
            return false;
        }
    }

    @Override
    public CancelBatchResult cancelBatchTasks(List<Long> taskIds, Long userId) {
        if (CollectionUtil.isEmpty(taskIds)) {
            return CancelBatchResult.builder().cancelCount(0).build();
        }

        List<RightHandExtractTask> tasks = extractTaskService
                .getBaseMapper()
                .selectList(Wrappers.<RightHandExtractTask>lambdaQuery()
                        .in(RightHandExtractTask::getId, taskIds)
                        .eq(RightHandExtractTask::getUserId, userId)
                        .in(
                                RightHandExtractTask::getStatus,
                                TASK_STATUS_PENDING,
                                TASK_STATUS_QUEUED,
                                TASK_STATUS_PROCESSING,
                                TASK_STATUS_FINALIZING,
                                TASK_STATUS_RECOVERING)
                        .select(
                                RightHandExtractTask::getId,
                                RightHandExtractTask::getProjectId,
                                RightHandExtractTask::getEpisodeId,
                                RightHandExtractTask::getTaskType,
                                RightHandExtractTask::getInputSnapshot,
                                RightHandExtractTask::getStatus,
                                RightHandExtractTask::getBillingTraceId));
        Map<Long, RightHandExtractTask> taskMap = new HashMap<>();
        for (RightHandExtractTask t : tasks) {
            taskMap.put(t.getId(), t);
        }

        int cancelCount = 0;

        for (Long taskId : taskIds) {
            try {
                RightHandExtractTask taskRecord = taskMap.get(taskId);
                if (Objects.isNull(taskRecord)) {
                    continue;
                }
                if (batchTaskSlotService.isManagedBatchTask(taskRecord)) {
                    cancelTask(taskId, userId);
                    cancelCount++;
                    continue;
                }
                if (TASK_STATUS_PROCESSING.equals(taskRecord.getStatus())) {
                    setCancelFlag(taskId);
                    cancelCount++;
                    log.info("批量取消已写入PROCESSING任务cancel flag: taskId={}", taskId);
                    continue;
                }
                boolean cancelled = taskQueueService.tryCancelQueuedOrPending(taskId);
                if (cancelled) {
                    cancelCount++;
                    sseManager.sendCancelled(taskId, "用户取消");
                    try {
                        extractBillingService.refundBilling(taskId, userId, taskRecord.getBillingTraceId());
                    } catch (Exception refundEx) {
                        log.error("批量取消退款失败: taskId={}", taskId, refundEx);
                    }
                    releasePendingTaskSpecificLock(taskRecord, taskRecord.getBillingTraceId());
                } else {
                    log.info("批量取消原子取消未命中(可能正在放行/已执行)，写cancel flag兜底: taskId={}", taskId);
                    setCancelFlag(taskId);
                    cancelCount++;
                }
            } catch (Exception e) {
                log.error("批量取消单条任务异常: taskId={}", taskId, e);
            }
        }

        log.info("批量取消完成: userId={}, 请求数={}, 受理停止数={}", userId, taskIds.size(), cancelCount);
        return CancelBatchResult.builder().cancelCount(cancelCount).build();
    }

    @Override
    public boolean isTaskCancelled(Long taskId) {
        return taskCancelFlagManager.isCancelled(taskId);
    }

    @Override
    public void setCancelFlag(Long taskId) {
        RightHandExtractTask task = extractTaskService.getOne(
                Wrappers.<RightHandExtractTask>lambdaQuery()
                        .select(RightHandExtractTask::getId, RightHandExtractTask::getBillingTraceId)
                        .eq(RightHandExtractTask::getId, taskId)
                        .last("LIMIT 1"),
                false);
        if (task != null && StrUtil.isNotBlank(task.getBillingTraceId())) {
            taskCancelFlagManager.setCancelled(taskId, task.getBillingTraceId());
        } else {
            taskCancelFlagManager.setCancelled(taskId);
        }
    }

    @Override
    public void clearCancelFlag(Long taskId, String dispatchToken) {
        taskCancelFlagManager.clearCancelled(taskId, dispatchToken);
    }

    @Override
    public void onQueueTaskTerminated(Long taskId, String dispatchToken) {
        if (Objects.isNull(taskId)) {
            return;
        }
        try {
            RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
            if (Objects.nonNull(task)) {
                releasePendingTaskSpecificLock(task, dispatchToken);
            }
            clearCancelFlag(taskId, dispatchToken);
            log.info("队列层终态业务收尾完成: taskId={}", taskId);
        } catch (Exception e) {
            log.warn("队列层终态业务收尾异常(忽略): taskId={}", taskId, e);
        }
    }

    private static final Map<String, Integer> ZOMBIE_STALE_MINUTES_BY_TYPE = Map.ofEntries(
            Map.entry(TASK_TYPE_ASSET_EXTRACT, 20),
            Map.entry(TASK_TYPE_FORM_GENERATE, 10),
            Map.entry(TASK_TYPE_FORM_GENERATE_BATCH, 30),
            Map.entry(TASK_TYPE_FORM_IMAGE, 15),
            Map.entry(TASK_TYPE_FORM_IMAGE_BATCH, 30),
            Map.entry(TASK_TYPE_FORM_CARD_IMAGE, 15),
            Map.entry(TASK_TYPE_FORM_CARD_IMAGE_BATCH, 30),
            Map.entry(TASK_TYPE_FORM_MULTI_VIEW, 15),
            Map.entry(TASK_TYPE_STORYBOARD_MULTI_VIEW_IMAGE, 15),
            Map.entry(TASK_TYPE_STORYBOARD_MULTI_GRID_IMAGE, 15),
            Map.entry(TASK_TYPE_FORM_EDIT_CHAT, 15),
            Map.entry(TASK_TYPE_IMAGE_UPSCALE, 15),
            Map.entry(TASK_TYPE_STORYBOARD_EDIT_IMAGE, 15),
            Map.entry(TASK_TYPE_STORYBOARD_IMAGE_UPSCALE, 15),
            Map.entry(TASK_TYPE_STORYBOARD_SCRIPT_BATCH, 60),
            Map.entry(TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH, 10),
            Map.entry(TASK_TYPE_STORYBOARD_VIDEO_PROMPT_BATCH, 10));

    @Override
    public int reclaimZombieExtractTasks(int staleMinutes, int batchSize) {
        if (batchSize <= 0) {
            return 0;
        }
        int callerStale = Math.max(staleMinutes, 0);
        long nowMillis = System.currentTimeMillis();

        StringBuilder condition = new StringBuilder("(");
        List<Object> sqlParams = new ArrayList<>();
        boolean first = true;
        for (Map.Entry<String, Integer> entry : ZOMBIE_STALE_MINUTES_BY_TYPE.entrySet()) {
            int effectiveStale = Math.max(callerStale, entry.getValue());
            Date threshold = new Date(nowMillis - effectiveStale * 60_000L);
            if (!first) {
                condition.append(" OR ");
            }
            condition
                    .append("(task_type = {")
                    .append(sqlParams.size())
                    .append("} AND COALESCE(update_time, create_time) < {")
                    .append(sqlParams.size() + 1)
                    .append("})");
            sqlParams.add(entry.getKey());
            sqlParams.add(threshold);
            first = false;
        }
        condition.append(")");

        List<RightHandExtractTask> candidates = extractTaskService.list(Wrappers.<RightHandExtractTask>lambdaQuery()
                .select(RightHandExtractTask::getId)
                .in(
                        RightHandExtractTask::getStatus,
                        TASK_STATUS_PENDING,
                        TASK_STATUS_QUEUED,
                        TASK_STATUS_PROCESSING,
                        TASK_STATUS_FINALIZING,
                        TASK_STATUS_RECOVERING)
                .eq(RightHandExtractTask::getDelFlag, DEL_FLAG_NORMAL)
                .apply(condition.toString(), sqlParams.toArray())
                .last("ORDER BY COALESCE(update_time, create_time) ASC LIMIT " + batchSize));
        if (CollectionUtil.isEmpty(candidates)) {
            return 0;
        }

        int reclaimed = 0;
        Set<String> activeStatuses = Set.of(
                TASK_STATUS_PENDING,
                TASK_STATUS_QUEUED,
                TASK_STATUS_PROCESSING,
                TASK_STATUS_FINALIZING,
                TASK_STATUS_RECOVERING);
        for (RightHandExtractTask candidate : candidates) {
            try {
                Boolean handled = taskQueueService.executeWithTaskDispatchLock(
                        candidate.getId(), () -> recoverInactiveCycle(candidate.getId(), activeStatuses, "僵尸回收"));
                if (Boolean.TRUE.equals(handled)) {
                    reclaimed++;
                }
            } catch (Exception e) {
                log.error("僵尸任务回收异常, taskId={}", candidate.getId(), e);
            }
        }
        return reclaimed;
    }

    private void releasePendingExtractTaskLock(RightHandExtractTask task, String expectedTraceId) {
        try {
            RightHandExtractTask current =
                    task == null ? null : extractTaskService.selectRightHandExtractTaskById(task.getId());
            if (current == null || !Objects.equals(expectedTraceId, current.getBillingTraceId())) {
                log.warn(
                        "PENDING任务锁释放跳过，周期已变化: taskId={}, expectedTraceId={}, currentTraceId={}",
                        task == null ? null : task.getId(),
                        expectedTraceId,
                        current == null ? null : current.getBillingTraceId());
                return;
            }
            task = current;
            String taskType = task.getTaskType();
            if (TASK_TYPE_IMAGE_UPSCALE.equals(taskType)) {
                Long imageId = resolveImageIdFromSnapshot(task.getInputSnapshot());
                if (Objects.nonNull(imageId)) {
                    String lockKey = RpsFormImageBusinessServiceImpl.buildUpscaleLockKey(imageId);
                    redisCache.deleteObject(lockKey);
                    log.info("PENDING高清任务取消后释放upscale锁: taskId={}, imageId={}", task.getId(), imageId);
                }
            } else if (TASK_TYPE_ASSET_EXTRACT.equals(taskType)) {
                releaseExtractLockForTask(task.getId(), expectedTraceId);
                log.info(
                        "PENDING提取任务取消后释放extract锁: taskId={}, projectId={}, episodeId={}",
                        task.getId(),
                        task.getProjectId(),
                        task.getEpisodeId());
            } else if (TASK_TYPE_FORM_GENERATE_BATCH.equals(taskType)
                    || TASK_TYPE_FORM_IMAGE_BATCH.equals(taskType)
                    || TASK_TYPE_FORM_CARD_IMAGE_BATCH.equals(taskType)) {
                releaseBatchFormLocks(task.getId(), taskType, expectedTraceId);
                log.info("PENDING批量父任务取消后释放所有子项锁: taskId={}, taskType={}", task.getId(), taskType);
            } else if (TASK_TYPE_FORM_IMAGE.equals(taskType)) {
                Long formId = resolveFormIdFromSnapshot(task.getInputSnapshot());
                if (Objects.nonNull(formId)) {
                    String lockKey = buildFormImageLockKey(formId);
                    redisCache.deleteObject(lockKey);
                    log.info("PENDING形态图任务取消后释放form_image锁: taskId={}, formId={}", task.getId(), formId);
                }
            } else if (TASK_TYPE_FORM_MULTI_VIEW.equals(taskType)) {
                Long formId = resolveFormIdFromSnapshot(task.getInputSnapshot());
                if (Objects.nonNull(formId)) {
                    String lockKey = FORM_LOCK_PREFIX + TASK_TYPE_FORM_MULTI_VIEW + ":" + formId;
                    redisCache.deleteObject(lockKey);
                    log.info("PENDING多机位任务取消后释放form_multi_view锁: taskId={}, formId={}", task.getId(), formId);
                }
            } else if (TASK_TYPE_STORYBOARD_MULTI_VIEW_IMAGE.equals(taskType)
                    || TASK_TYPE_STORYBOARD_MULTI_GRID_IMAGE.equals(taskType)) {
                Long storyboardId = resolveStoryboardIdFromSnapshot(task.getInputSnapshot());
                if (Objects.nonNull(storyboardId)) {
                    String lockKey = FORM_LOCK_PREFIX + taskType + ":" + storyboardId;
                    redisCache.deleteObject(lockKey);
                    log.info(
                            "PENDING分镜机位生图任务取消后释放{}锁: taskId={}, storyboardId={}",
                            taskType,
                            task.getId(),
                            storyboardId);
                }
            } else if (TASK_TYPE_FORM_EDIT_CHAT.equals(taskType)) {
                Long formId = resolveFormIdFromSnapshot(task.getInputSnapshot());
                if (Objects.nonNull(formId)) {
                    String lockKey = FORM_LOCK_PREFIX + TASK_TYPE_FORM_EDIT_CHAT + ":" + formId;
                    redisCache.deleteObject(lockKey);
                    log.info("PENDING编辑弹窗生图任务取消后释放form_edit_chat锁: taskId={}, formId={}", task.getId(), formId);
                }
            } else if (TASK_TYPE_STORYBOARD_EDIT_IMAGE.equals(taskType)) {
                Long storyboardId = resolveStoryboardIdFromSnapshot(task.getInputSnapshot());
                if (Objects.nonNull(storyboardId)) {
                    String lockKey = FORM_LOCK_PREFIX + TASK_TYPE_STORYBOARD_EDIT_IMAGE + ":" + storyboardId;
                    redisCache.deleteObject(lockKey);
                    log.info(
                            "PENDING分镜编辑图任务取消后释放storyboard_edit_image锁: taskId={}, storyboardId={}",
                            task.getId(),
                            storyboardId);
                }
            } else if (TASK_TYPE_STORYBOARD_IMAGE_UPSCALE.equals(taskType)) {
                Long recordId = resolveGenRecordIdFromSnapshot(task.getInputSnapshot());
                if (Objects.nonNull(recordId)) {
                    String lockKey = FORM_LOCK_PREFIX + TASK_TYPE_STORYBOARD_IMAGE_UPSCALE + ":" + recordId;
                    redisCache.deleteObject(lockKey);
                    log.info(
                            "PENDING分镜图高清任务取消后释放storyboard_image_upscale锁: taskId={}, recordId={}",
                            task.getId(),
                            recordId);
                }
            } else if (TASK_TYPE_STORYBOARD_IMAGE_GENERATE.equals(taskType)) {
                Map<Long, String> shotTokens = resolveShotLockTokensFromSnapshot(task.getInputSnapshot());
                for (Map.Entry<Long, String> en : shotTokens.entrySet()) {
                    String lockKey = FORM_LOCK_PREFIX + TASK_TYPE_STORYBOARD_IMAGE_GENERATE + ":" + en.getKey();
                    casReleaseVideoShotLock(lockKey, en.getValue());
                    log.info(
                            "PENDING分镜图生成任务取消后CAS释放storyboard_image_generate锁: taskId={}, storyboardId={}",
                            task.getId(),
                            en.getKey());
                }
            } else if (TASK_TYPE_STORYBOARD_VIDEO_GENERATE.equals(taskType)) {
                Map<Long, String> shotTokens = resolveShotLockTokensFromSnapshot(task.getInputSnapshot());
                for (Map.Entry<Long, String> en : shotTokens.entrySet()) {
                    String lockKey = FORM_LOCK_PREFIX + TASK_TYPE_STORYBOARD_VIDEO_GENERATE + ":" + en.getKey();
                    casReleaseVideoShotLock(lockKey, en.getValue());
                    log.info(
                            "PENDING分镜图生视频任务取消后CAS释放storyboard_video_generate锁: taskId={}, storyboardId={}",
                            task.getId(),
                            en.getKey());
                }
            } else if (TASK_TYPE_FORM_CARD_IMAGE.equals(taskType)) {
                Long imageId = resolveImageIdFromSnapshot(task.getInputSnapshot());
                if (Objects.nonNull(imageId)) {
                    String lockKey = buildFormCardImageLockKey(imageId);
                    redisCache.deleteObject(lockKey);
                    log.info("PENDING设定卡任务取消后释放form_card_image锁: taskId={}, imageId={}", task.getId(), imageId);
                }
            } else if (TASK_TYPE_FORM_GENERATE.equals(taskType)) {
                Long assetId = resolveAssetIdFromSnapshot(task.getInputSnapshot());
                if (Objects.nonNull(assetId)) {
                    String lockKey = buildFormGenerateLockKey(assetId);
                    releaseTaskOwnedItemLock(task, lockKey);
                    log.info("PENDING形态生成任务取消后CAS释放form_generate锁: taskId={}, assetId={}", task.getId(), assetId);
                }
            } else if (TASK_TYPE_STORYBOARD_SCRIPT_BATCH.equals(taskType)) {
                releaseBatchFormLocks(task.getId(), taskType, expectedTraceId);
                log.info(
                        "PENDING分镜脚本批量任务取消后释放项目级锁: taskId={}, projectId={}, episodeId={}",
                        task.getId(),
                        task.getProjectId(),
                        task.getEpisodeId());
            } else if (TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH.equals(taskType)) {
                releaseBatchFormLocks(task.getId(), taskType, expectedTraceId);
                log.info(
                        "PENDING分镜图脚本批量任务取消后释放项目级锁: taskId={}, projectId={}, episodeId={}",
                        task.getId(),
                        task.getProjectId(),
                        task.getEpisodeId());
            } else if (TASK_TYPE_STORYBOARD_VIDEO_PROMPT_BATCH.equals(taskType)) {
                releaseBatchFormLocks(task.getId(), taskType, expectedTraceId);
                log.info(
                        "PENDING视频提示词批量任务取消后释放项目级锁: taskId={}, projectId={}, episodeId={}",
                        task.getId(),
                        task.getProjectId(),
                        task.getEpisodeId());
            }
            batchTaskSlotService.releaseForTask(task);
        } catch (Exception e) {
            log.warn("释放PENDING任务锁异常: taskId={}", task.getId(), e);
        }
    }

    private void releasePendingTaskSpecificLock(RightHandExtractTask task, String expectedTraceId) {
        Long taskId = task == null ? null : task.getId();
        try {
            RightHandExtractTask current =
                    taskId == null ? null : extractTaskService.selectRightHandExtractTaskById(taskId);
            if (current == null || !Objects.equals(expectedTraceId, current.getBillingTraceId())) {
                log.warn(
                        "任务业务锁释放跳过，周期已变化: taskId={}, expectedTraceId={}, currentTraceId={}",
                        taskId,
                        expectedTraceId,
                        current == null ? null : current.getBillingTraceId());
                return;
            }
            task = current;
            String taskType = task.getTaskType();
            if (TASK_TYPE_IMAGE_UPSCALE.equals(taskType)) {
                Long imageId = resolveImageIdFromSnapshot(task.getInputSnapshot());
                if (Objects.nonNull(imageId)) {
                    String lockKey = RpsFormImageBusinessServiceImpl.buildUpscaleLockKey(imageId);
                    redisCache.deleteObject(lockKey);
                    log.info("PENDING高清任务取消后释放upscale锁: taskId={}, imageId={}", task.getId(), imageId);
                }
            } else if (TASK_TYPE_ASSET_EXTRACT.equals(taskType)) {
                releaseExtractLockForTask(task.getId(), expectedTraceId);
                log.info(
                        "PENDING提取任务批量取消后释放extract锁: taskId={}, projectId={}, episodeId={}",
                        task.getId(),
                        task.getProjectId(),
                        task.getEpisodeId());
            } else if (TASK_TYPE_FORM_IMAGE.equals(taskType)) {
                Long formId = resolveFormIdFromSnapshot(task.getInputSnapshot());
                if (Objects.nonNull(formId)) {
                    String lockKey = buildFormImageLockKey(formId);
                    redisCache.deleteObject(lockKey);
                    log.info("PENDING形态图任务取消后释放form_image锁: taskId={}, formId={}", task.getId(), formId);
                }
            } else if (TASK_TYPE_FORM_MULTI_VIEW.equals(taskType)) {
                Long formId = resolveFormIdFromSnapshot(task.getInputSnapshot());
                if (Objects.nonNull(formId)) {
                    String lockKey = FORM_LOCK_PREFIX + TASK_TYPE_FORM_MULTI_VIEW + ":" + formId;
                    redisCache.deleteObject(lockKey);
                    log.info("PENDING多机位任务取消后释放form_multi_view锁: taskId={}, formId={}", task.getId(), formId);
                }
            } else if (TASK_TYPE_STORYBOARD_MULTI_VIEW_IMAGE.equals(taskType)
                    || TASK_TYPE_STORYBOARD_MULTI_GRID_IMAGE.equals(taskType)) {
                Long storyboardId = resolveStoryboardIdFromSnapshot(task.getInputSnapshot());
                if (Objects.nonNull(storyboardId)) {
                    String lockKey = FORM_LOCK_PREFIX + taskType + ":" + storyboardId;
                    redisCache.deleteObject(lockKey);
                    log.info(
                            "PENDING分镜机位生图任务批量取消后释放{}锁: taskId={}, storyboardId={}",
                            taskType,
                            task.getId(),
                            storyboardId);
                }
            } else if (TASK_TYPE_FORM_EDIT_CHAT.equals(taskType)) {
                Long formId = resolveFormIdFromSnapshot(task.getInputSnapshot());
                if (Objects.nonNull(formId)) {
                    String lockKey = FORM_LOCK_PREFIX + TASK_TYPE_FORM_EDIT_CHAT + ":" + formId;
                    redisCache.deleteObject(lockKey);
                    log.info("PENDING编辑弹窗生图任务取消后释放form_edit_chat锁: taskId={}, formId={}", task.getId(), formId);
                }
            } else if (TASK_TYPE_STORYBOARD_EDIT_IMAGE.equals(taskType)) {
                Long storyboardId = resolveStoryboardIdFromSnapshot(task.getInputSnapshot());
                if (Objects.nonNull(storyboardId)) {
                    String lockKey = FORM_LOCK_PREFIX + TASK_TYPE_STORYBOARD_EDIT_IMAGE + ":" + storyboardId;
                    redisCache.deleteObject(lockKey);
                    log.info(
                            "PENDING分镜编辑图任务批量取消后释放storyboard_edit_image锁: taskId={}, storyboardId={}",
                            task.getId(),
                            storyboardId);
                }
            } else if (TASK_TYPE_STORYBOARD_IMAGE_UPSCALE.equals(taskType)) {
                Long recordId = resolveGenRecordIdFromSnapshot(task.getInputSnapshot());
                if (Objects.nonNull(recordId)) {
                    String lockKey = FORM_LOCK_PREFIX + TASK_TYPE_STORYBOARD_IMAGE_UPSCALE + ":" + recordId;
                    redisCache.deleteObject(lockKey);
                    log.info(
                            "PENDING分镜图高清任务批量取消后释放storyboard_image_upscale锁: taskId={}, recordId={}",
                            task.getId(),
                            recordId);
                }
            } else if (TASK_TYPE_STORYBOARD_IMAGE_GENERATE.equals(taskType)) {
                Map<Long, String> shotTokens = resolveShotLockTokensFromSnapshot(task.getInputSnapshot());
                for (Map.Entry<Long, String> en : shotTokens.entrySet()) {
                    String lockKey = FORM_LOCK_PREFIX + TASK_TYPE_STORYBOARD_IMAGE_GENERATE + ":" + en.getKey();
                    casReleaseVideoShotLock(lockKey, en.getValue());
                    log.info(
                            "PENDING分镜图生成任务批量取消后CAS释放storyboard_image_generate锁: taskId={}, storyboardId={}",
                            task.getId(),
                            en.getKey());
                }
            } else if (TASK_TYPE_STORYBOARD_VIDEO_GENERATE.equals(taskType)) {
                Map<Long, String> shotTokens = resolveShotLockTokensFromSnapshot(task.getInputSnapshot());
                for (Map.Entry<Long, String> en : shotTokens.entrySet()) {
                    String lockKey = FORM_LOCK_PREFIX + TASK_TYPE_STORYBOARD_VIDEO_GENERATE + ":" + en.getKey();
                    casReleaseVideoShotLock(lockKey, en.getValue());
                    log.info(
                            "PENDING分镜图生视频任务批量取消后CAS释放storyboard_video_generate锁: taskId={}, storyboardId={}",
                            task.getId(),
                            en.getKey());
                }
            } else if (TASK_TYPE_FORM_CARD_IMAGE.equals(taskType)) {
                Long imageId = resolveImageIdFromSnapshot(task.getInputSnapshot());
                if (Objects.nonNull(imageId)) {
                    String lockKey = buildFormCardImageLockKey(imageId);
                    redisCache.deleteObject(lockKey);
                    log.info("PENDING设定卡任务取消后释放form_card_image锁: taskId={}, imageId={}", task.getId(), imageId);
                }
            } else if (TASK_TYPE_FORM_GENERATE.equals(taskType)) {
                Long assetId = resolveAssetIdFromSnapshot(task.getInputSnapshot());
                if (Objects.nonNull(assetId)) {
                    String lockKey = buildFormGenerateLockKey(assetId);
                    releaseTaskOwnedItemLock(task, lockKey);
                    log.info("PENDING形态生成任务取消后CAS释放form_generate锁: taskId={}, assetId={}", task.getId(), assetId);
                }
            } else if (TASK_TYPE_FORM_GENERATE_BATCH.equals(taskType)
                    || TASK_TYPE_FORM_IMAGE_BATCH.equals(taskType)
                    || TASK_TYPE_FORM_CARD_IMAGE_BATCH.equals(taskType)) {
                releaseBatchFormLocks(task.getId(), taskType, expectedTraceId);
                log.info("PENDING批量父任务批量取消后释放子项锁: taskId={}, taskType={}", task.getId(), taskType);
            } else if (TASK_TYPE_STORYBOARD_SCRIPT_BATCH.equals(taskType)) {
                releaseBatchFormLocks(task.getId(), taskType, expectedTraceId);
                log.info(
                        "PENDING/PROCESSING分镜脚本批量任务取消/僵尸自愈后释放项目级锁: taskId={}, projectId={}, episodeId={}",
                        task.getId(),
                        task.getProjectId(),
                        task.getEpisodeId());
            } else if (TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH.equals(taskType)) {
                releaseBatchFormLocks(task.getId(), taskType, expectedTraceId);
                log.info(
                        "PENDING/PROCESSING分镜图脚本批量任务取消/僵尸自愈后释放项目级锁: taskId={}, projectId={}, episodeId={}",
                        task.getId(),
                        task.getProjectId(),
                        task.getEpisodeId());
            } else if (TASK_TYPE_STORYBOARD_VIDEO_PROMPT_BATCH.equals(taskType)) {
                releaseBatchFormLocks(task.getId(), taskType, expectedTraceId);
                log.info(
                        "PENDING/PROCESSING视频提示词批量任务取消/僵尸自愈后释放项目级锁: taskId={}, projectId={}, episodeId={}",
                        task.getId(),
                        task.getProjectId(),
                        task.getEpisodeId());
            }
        } catch (Exception e) {
            log.warn("释放PENDING任务锁(按taskType)异常: taskId={}", taskId, e);
        } finally {
            try {
                RightHandExtractTask current =
                        taskId == null ? null : extractTaskService.selectRightHandExtractTaskById(taskId);
                if (current != null && Objects.equals(expectedTraceId, current.getBillingTraceId())) {
                    batchTaskSlotService.releaseForTask(current);
                } else if (taskId != null) {
                    log.warn(
                            "任务逻辑槽释放跳过，周期已变化: taskId={}, expectedTraceId={}, currentTraceId={}",
                            taskId,
                            expectedTraceId,
                            current == null ? null : current.getBillingTraceId());
                }
            } catch (Exception releaseEx) {
                log.warn("任务逻辑槽释放异常: taskId={}", taskId, releaseEx);
            }
        }
    }

    private Long resolveImageIdFromSnapshot(String inputSnapshot) {
        try {
            if (StrUtil.isBlank(inputSnapshot)) {
                return null;
            }
            Map<String, Object> snapshot = OBJECT_MAPPER.readValue(inputSnapshot, Map.class);
            Object idVal = snapshot.get("imageId");
            return idVal != null ? Long.valueOf(String.valueOf(idVal)) : null;
        } catch (Exception e) {
            log.warn("解析inputSnapshot中imageId失败: {}", e.getMessage());
            return null;
        }
    }

    private Long resolveFormIdFromSnapshot(String inputSnapshot) {
        try {
            if (StrUtil.isBlank(inputSnapshot)) {
                return null;
            }
            Map<String, Object> snapshot = OBJECT_MAPPER.readValue(inputSnapshot, Map.class);
            Object idVal = snapshot.get("formId");
            return idVal != null ? Long.valueOf(String.valueOf(idVal)) : null;
        } catch (Exception e) {
            log.warn("解析inputSnapshot中formId失败: {}", e.getMessage());
            return null;
        }
    }

    private Long resolveAssetIdFromSnapshot(String inputSnapshot) {
        try {
            if (StrUtil.isBlank(inputSnapshot)) {
                return null;
            }
            Map<String, Object> snapshot = OBJECT_MAPPER.readValue(inputSnapshot, Map.class);
            Object idVal = snapshot.get("assetId");
            return idVal != null ? Long.valueOf(String.valueOf(idVal)) : null;
        } catch (Exception e) {
            log.warn("解析inputSnapshot中assetId失败: {}", e.getMessage());
            return null;
        }
    }

    private Long resolveStoryboardIdFromSnapshot(String inputSnapshot) {
        try {
            if (StrUtil.isBlank(inputSnapshot)) {
                return null;
            }
            Map<String, Object> snapshot = OBJECT_MAPPER.readValue(inputSnapshot, Map.class);
            Object idVal = snapshot.get("storyboardId");
            return idVal != null ? Long.valueOf(String.valueOf(idVal)) : null;
        } catch (Exception e) {
            log.warn("解析inputSnapshot中storyboardId失败: {}", e.getMessage());
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private Map<Long, String> resolveShotLockTokensFromSnapshot(String inputSnapshot) {
        Map<Long, String> tokens = new LinkedHashMap<>();
        try {
            if (StrUtil.isBlank(inputSnapshot)) {
                return tokens;
            }
            Map<String, Object> snapshot = OBJECT_MAPPER.readValue(inputSnapshot, Map.class);
            Object shots = snapshot.get("shots");
            if (shots instanceof List<?> list) {
                for (Object o : list) {
                    if (o instanceof Map<?, ?> mp) {
                        Object sid = mp.get("storyboardId");
                        Object tk = mp.get("lockToken");
                        if (sid != null && tk != null) {
                            try {
                                tokens.put(Long.valueOf(String.valueOf(sid)), String.valueOf(tk));
                            } catch (NumberFormatException ignore) {
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.warn("解析inputSnapshot中shots锁token失败: {}", e.getMessage());
        }
        return tokens;
    }

    private void casReleaseVideoShotLock(String lockKey, String token) {
        if (StrUtil.isBlank(lockKey) || StrUtil.isBlank(token)) {
            return;
        }
        try {
            redisCache.redisTemplate.execute(
                    EXTRACT_LOCK_RELEASE_SCRIPT, java.util.Collections.singletonList(lockKey), token);
        } catch (Exception e) {
            log.warn("CAS释放视频镜头锁失败(将随TTL过期): lockKey={}, err={}", lockKey, e.getMessage());
        }
    }

    private Long resolveGenRecordIdFromSnapshot(String inputSnapshot) {
        try {
            if (StrUtil.isBlank(inputSnapshot)) {
                return null;
            }
            Map<String, Object> snapshot = OBJECT_MAPPER.readValue(inputSnapshot, Map.class);
            Object idVal = snapshot.get("genRecordId");
            return idVal != null ? Long.valueOf(String.valueOf(idVal)) : null;
        } catch (Exception e) {
            log.warn("解析inputSnapshot中genRecordId失败: {}", e.getMessage());
            return null;
        }
    }

    private String buildFormImageLockKey(Long formId) {
        return FORM_LOCK_PREFIX + "form_image:" + formId;
    }

    private String buildFormCardImageLockKey(Long imageId) {
        return FORM_LOCK_PREFIX + "form_card_image:" + imageId;
    }

    private boolean updateTaskCancelled(Long taskId, String dispatchToken, int completedCount) {
        if (StrUtil.isBlank(dispatchToken)) {
            throw new TextTaskExecutionRejectedException();
        }
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.eq(RightHandExtractTask::getStatus, TASK_STATUS_PROCESSING);
        update.eq(RightHandExtractTask::getBillingTraceId, dispatchToken);
        update.set(RightHandExtractTask::getStatus, TASK_STATUS_CANCELLED);
        update.set(RightHandExtractTask::getErrorMessage, "用户取消")
                .set(RightHandExtractTask::getErrorDetailJson, TaskErrorSnapshot.fromMessage("用户取消"));
        update.set(RightHandExtractTask::getTotalCount, completedCount);
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        return extractTaskService.getBaseMapper().update(null, update) > 0;
    }

    private RightHandExtractTask createTaskRecord(
            Long projectId,
            Long episodeId,
            Long userId,
            List<String> extractTypes,
            Map<String, String> agentCodes,
            Map<String, String> modelCodesByType,
            String primaryModelCode,
            String extractScope,
            BatchTaskSlotReservation slotReservation,
            boolean overwrite) {
        RightHandExtractTask task = new RightHandExtractTask();
        task.setProjectId(projectId);
        task.setEpisodeId(episodeId);
        task.setUserId(userId);
        task.setTaskType(TASK_TYPE_ASSET_EXTRACT);
        task.setInputSnapshot(buildExtractInputSnapshot(
                extractTypes, agentCodes, modelCodesByType, extractScope, slotReservation, overwrite));
        task.setModelCode(primaryModelCode);
        task.setStatus(TASK_STATUS_PENDING);
        task.setTotalCount(0);
        task.setDelFlag(DEL_FLAG_NORMAL);
        java.util.Date now = DateUtils.getNowDate();
        task.setCreateTime(now);
        task.setUpdateTime(now);
        task.setCreateBy(String.valueOf(userId));
        extractTaskService.save(task);
        return task;
    }

    private String buildExtractInputSnapshot(
            List<String> extractTypes,
            Map<String, String> agentCodes,
            Map<String, String> modelCodes,
            String extractScope,
            BatchTaskSlotReservation slotReservation,
            boolean overwrite) {
        if (CollectionUtil.isEmpty(extractTypes)) {
            return null;
        }
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("extractTypes", extractTypes);
        if (StrUtil.isNotBlank(extractScope)) {
            snapshot.put("extractScope", extractScope);
        }
        batchTaskSlotService.attachSnapshotMetadata(snapshot, slotReservation);
        snapshot.put("overwrite", overwrite);
        snapshot.put("overwriteApplied", false);
        if (agentCodes != null && !agentCodes.isEmpty()) {
            snapshot.put("agentCodes", agentCodes);
        }
        if (modelCodes != null && !modelCodes.isEmpty()) {
            snapshot.put("modelCodes", modelCodes);
        }
        try {
            return OBJECT_MAPPER.writeValueAsString(snapshot);
        } catch (Exception e) {
            log.error("inputSnapshot序列化失败: extractTypes={}, error={}", extractTypes, e.getMessage(), e);
            throw new ServiceException("任务创建失败");
        }
    }

    private void sendExtractMqAfterCommit(Long taskId, Long projectId, Long episodeId, Long userId, String modelCode) {
        try {
            sendMqMessage(taskId, projectId, episodeId, userId, modelCode);
        } catch (Exception mqEx) {
            log.error("MQ发送失败(afterCommit), 显式退款 + 标记FAILED, taskId={}", taskId, mqEx);
            RightHandExtractTask current = extractTaskService.selectRightHandExtractTaskById(taskId);
            String expectedTraceId = current == null ? null : current.getBillingTraceId();
            try {
                if (StrUtil.isNotBlank(expectedTraceId)) {
                    updateTaskFailed(taskId, expectedTraceId, "任务提交失败");
                } else {
                    updateTaskFailed(taskId, null, "任务提交失败");
                }
            } catch (Exception updEx) {
                log.error("MQ失败后标记任务FAILED异常, taskId={}", taskId, updEx);
            }
            try {
                extractBillingService.refundBilling(taskId, userId, expectedTraceId);
            } catch (Exception refundEx) {
                log.error("MQ失败后退款也失败, 需人工介入, taskId={}", taskId, refundEx);
            }
            try {
                releaseExtractLockForTask(taskId, expectedTraceId);
            } catch (Exception lockEx) {
                log.warn("MQ失败后释放extract锁异常, taskId={}", taskId, lockEx);
            }
            try {
                sseManager.sendError(taskId, "任务提交失败");
            } catch (Exception sseEx) {
                log.warn("MQ失败后SSE通知异常(不影响业务), taskId={}", taskId, sseEx);
            }
        }
    }

    private void sendMqMessage(Long taskId, Long projectId, Long episodeId, Long userId, String modelCode) {
        ExtractTaskMessage message = ExtractTaskMessage.builder()
                .taskId(taskId)
                .projectId(projectId)
                .episodeId(episodeId)
                .userId(userId)
                .modelCode(modelCode)
                .build();
        try {
            String body = OBJECT_MAPPER.writeValueAsString(message);
            MqResult result = mqTemplateFactory.send(MQ_TOPIC, MQ_TAG, String.valueOf(taskId), body);
            log.info("提取任务MQ消息已发送: taskId={}, projectId={}, msgId={}", taskId, projectId, result.getMessageId());
        } catch (Exception e) {
            log.error("发送提取任务MQ消息失败: taskId={}, error={}", taskId, e.getMessage(), e);
            throw new ServiceException("任务提交失败，请重试");
        }
    }

    private void sendBatchMqMessage(
            Long taskId, Long projectId, Long episodeId, Long userId, String modelCode, String taskType) {
        ExtractTaskMessage message = ExtractTaskMessage.builder()
                .taskId(taskId)
                .projectId(projectId)
                .episodeId(episodeId)
                .userId(userId)
                .modelCode(modelCode)
                .taskType(taskType)
                .build();
        try {
            String body = OBJECT_MAPPER.writeValueAsString(message);
            MqResult result = mqTemplateFactory.send(MQ_TOPIC, MQ_TAG, String.valueOf(taskId), body);
            log.info("批量父任务MQ消息已发送: taskId={}, taskType={}, msgId={}", taskId, taskType, result.getMessageId());
        } catch (Exception e) {
            log.error("发送批量父任务MQ消息失败: taskId={}, taskType={}", taskId, taskType, e);
            throw new ServiceException("任务提交失败，请重试");
        }
    }

    private JsonNode safeGetFuture(
            CompletableFuture<JsonNode> future,
            String label,
            AtomicBoolean balanceInsufficient,
            AtomicReference<TextTaskExecutionRejectedException> executionRejected) {
        try {
            return future.join();
        } catch (Exception e) {
            log.error("{}异常: {}", label, e.getMessage(), e);
            TextTaskExecutionRejectedException rejected = TextTaskExecutionRejectedException.find(e);
            if (rejected != null) {
                executionRejected.compareAndSet(null, rejected);
            }
            if (BillingBalanceErrors.isPreholdNotEnough(e)) {
                balanceInsufficient.set(true);
            }
            return null;
        }
    }

    private String buildScenePropTaskDigest(String scriptContent, ExistingAssetLib lib) {
        return new StringBuilder()
                .append("[input]\n")
                .append(StrUtil.blankToDefault(scriptContent, ""))
                .append("\n[characters_lib_name]\n")
                .append(StrUtil.blankToDefault(lib.getCharacterNamesJoined(), "无"))
                .append("\n[locations_lib_name]\n")
                .append(StrUtil.blankToDefault(lib.getSceneNamesJoined(), "无"))
                .append("\n[props_lib_name]\n")
                .append(StrUtil.blankToDefault(lib.getPropNamesJoined(), "无"))
                .toString();
    }

    private String buildCharacterTaskDigest(String scriptContent, String charactersLibInfo, String charactersLibName) {
        return new StringBuilder()
                .append("[input]\n")
                .append(StrUtil.blankToDefault(scriptContent, ""))
                .append("\n[characters_lib_info]\n")
                .append(StrUtil.blankToDefault(charactersLibInfo, "无"))
                .append("\n[characters_lib_name]\n")
                .append(StrUtil.blankToDefault(charactersLibName, "无"))
                .toString();
    }

    private int calculateProgress(int base, int range, int current, int total) {
        if (total <= 1) {
            return base;
        }
        return base + (range * current / (total - 1));
    }

    private String buildCharacterProfileData(
            JsonNode item,
            String name,
            String aliasesName,
            String introduction,
            String gender,
            String ageRange,
            String roleLevel) {
        try {
            com.fasterxml.jackson.databind.node.ObjectNode profileNode = OBJECT_MAPPER.createObjectNode();
            String[] profileFields = {
                "archetype",
                "personality_tags",
                "era_period",
                "social_class",
                "occupation",
                "costume_tier",
                "suggested_colors",
                "primary_identifier",
                "visual_keywords"
            };
            for (String field : profileFields) {
                JsonNode fieldValue = item.get(field);
                if (Objects.nonNull(fieldValue) && !fieldValue.isNull()) {
                    profileNode.set(field, fieldValue);
                }
            }
            profileNode.put("asset_type", ASSET_TYPE_CHARACTER);
            profileNode.put("name", StrUtil.blankToDefault(name, ""));
            profileNode.put("aliases", StrUtil.blankToDefault(aliasesName, ""));
            profileNode.put("introduction", StrUtil.blankToDefault(introduction, ""));
            profileNode.put("gender", StrUtil.blankToDefault(gender, ""));
            profileNode.put("age_range", StrUtil.blankToDefault(ageRange, ""));
            profileNode.put("role_level", StrUtil.blankToDefault(roleLevel, ""));
            return profileNode.toString();
        } catch (Exception e) {
            log.warn("构建角色profileData失败", e);
            return null;
        }
    }

    private String buildSceneProfileData(
            JsonNode item,
            String name,
            String introduction,
            String summary,
            String availableSlotsJson,
            boolean hasCrowd,
            String crowdDescription) {
        try {
            com.fasterxml.jackson.databind.node.ObjectNode node = OBJECT_MAPPER.createObjectNode();
            node.put("asset_type", ASSET_TYPE_SCENE);
            node.put("name", StrUtil.blankToDefault(name, ""));
            node.put("introduction", StrUtil.blankToDefault(introduction, ""));
            node.put("summary", StrUtil.blankToDefault(summary, ""));
            node.put("available_slots", StrUtil.blankToDefault(availableSlotsJson, ""));
            node.put("has_crowd", hasCrowd ? 1 : 0);
            node.put("crowd_description", StrUtil.blankToDefault(crowdDescription, ""));

            if (Objects.nonNull(item)) {
                copySceneExtField(item, node, "spatialPosition", "spatial_position");
                copySceneExtField(item, node, "spatialZoneDivision", "spatial_zone_division");
                copySceneExtField(item, node, "sceneFeatureDescription", "scene_feature_description");
                copySceneExtField(item, node, "specificLocation", "specific_location");
                copySceneExtField(item, node, "timeOfDay", "time_of_day");
                copySceneExtField(item, node, "eraCoordinate", "era_coordinate");
                copySceneExtField(item, node, "dateCoordinate", "date_coordinate");
                copySceneExtField(item, node, "weather", "weather");
                copySceneExtField(item, node, "regionCoordinate", "region_coordinate");
                copySceneExtField(item, node, "environmentType", "environment_type");
            }

            return node.toString();
        } catch (Exception e) {
            log.warn("构建场景profileData失败", e);
            return null;
        }
    }

    private void copySceneExtField(
            JsonNode item, com.fasterxml.jackson.databind.node.ObjectNode node, String camelKey, String snakeKey) {
        JsonNode v = item.get(camelKey);
        if (Objects.isNull(v) || v.isNull()) {
            v = item.get(snakeKey);
        }
        if (Objects.nonNull(v) && !v.isNull()) {
            String text = v.asText("");
            if (StrUtil.isNotBlank(text)) {
                node.put(snakeKey, text);
            }
        }
    }

    private void copySceneExtArray(
            JsonNode item, com.fasterxml.jackson.databind.node.ObjectNode node, String camelKey, String snakeKey) {
        JsonNode v = item.get(camelKey);
        if (Objects.isNull(v) || !v.isArray() || v.isEmpty()) {
            v = item.get(snakeKey);
        }
        if (Objects.nonNull(v) && v.isArray() && !v.isEmpty()) {
            com.fasterxml.jackson.databind.node.ArrayNode arr = node.putArray(snakeKey);
            for (JsonNode elem : v) {
                String text = elem.asText("").trim();
                if (StrUtil.isNotBlank(text)) {
                    arr.add(text);
                }
            }
            if (arr.isEmpty()) {
                node.remove(snakeKey);
            }
        }
    }

    private String buildPropProfileData(JsonNode item, String name, String summary, String introduction) {
        try {
            com.fasterxml.jackson.databind.node.ObjectNode node = OBJECT_MAPPER.createObjectNode();
            node.put("asset_type", ASSET_TYPE_PROP);
            node.put("name", StrUtil.blankToDefault(name, ""));
            node.put("summary", StrUtil.blankToDefault(summary, ""));
            node.put("introduction", StrUtil.blankToDefault(introduction, ""));

            if (Objects.nonNull(item)) {
                copySceneExtField(item, node, "propType", "prop_type");
                copySceneExtField(item, node, "material", "material");
                copySceneExtField(item, node, "color", "color");
                copySceneExtField(item, node, "dimensions", "dimensions");
                copySceneExtField(item, node, "specialDesign", "special_design");
                copySceneExtField(item, node, "eraCoordinate", "era_coordinate");
                copySceneExtField(item, node, "narrativeFunction", "narrative_function");
                copySceneExtField(item, node, "stateChange", "state_change");
                copySceneExtField(item, node, "stateName", "state_name");
            }

            return node.toString();
        } catch (Exception e) {
            log.warn("构建道具profileData失败", e);
            return null;
        }
    }

    private String buildExpectedAppearances(JsonNode item) {
        JsonNode appearances = item.get("expected_appearances");
        if (Objects.isNull(appearances) || !appearances.isArray() || appearances.isEmpty()) {
            return null;
        }
        com.fasterxml.jackson.databind.node.ArrayNode enriched = OBJECT_MAPPER.createArrayNode();
        for (int i = 0; i < appearances.size(); i++) {
            JsonNode elem = appearances.get(i);
            com.fasterxml.jackson.databind.node.ObjectNode node = OBJECT_MAPPER.createObjectNode();
            node.put("id", elem.has("id") ? elem.get("id").asInt(i) : i);
            String existingName = elem.has("name") ? elem.get("name").asText("") : "";
            String changeReason =
                    elem.has("change_reason") ? elem.get("change_reason").asText("") : "";
            if (StrUtil.isBlank(existingName)) {
                existingName = deriveAppearanceName(changeReason, i);
            }
            node.put("name", sanitizeFormLabel(existingName));
            node.put("change_reason", sanitizeFormLabel(changeReason));
            enriched.add(node);
        }
        return enriched.toString();
    }

    private String deriveAppearanceName(String changeReason, int index) {
        if (StrUtil.isBlank(changeReason)) {
            return "形态" + index;
        }
        int pos = changeReason.indexOf('：');
        if (pos <= 0) {
            pos = changeReason.indexOf(':');
        }
        if (pos > 0) {
            return changeReason.substring(0, pos).trim();
        }
        return changeReason.trim();
    }

    private String sanitizeFormLabel(String raw) {
        if (StrUtil.isBlank(raw)) {
            return raw;
        }
        String s = raw.trim();
        int cut = -1;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '，' || c == ',' || c == '、' || c == '；' || c == ';' || c == '\n' || c == '\r') {
                cut = i;
                break;
            }
        }
        if (cut >= 0) {
            s = s.substring(0, cut).trim();
        }
        return StrUtil.isBlank(s) ? raw.trim() : s;
    }

    private RpsAssetVO buildAssetVO(RightHandRolePropScene mainEntity, List<RightHandRolePropSceneForm> formEntities) {
        String assetType = mainEntity.getAssetType();
        List<RpsFormVO> formVOs = new ArrayList<>();
        for (RightHandRolePropSceneForm f : formEntities) {
            RpsFormVO.RpsFormVOBuilder formBuilder = RpsFormVO.builder()
                    .id(f.getId())
                    .assetType(assetType)
                    .name(f.getName())
                    .changeReason(f.getChangeReason())
                    .createSource(f.getCreateSource())
                    .visualDescStatus(f.getVisualDescStatus());
            enrichFormPromptFieldsFromJson(formBuilder, f.getPromptText(), assetType);
            formVOs.add(formBuilder.build());
        }

        RpsAssetVO.RpsAssetVOBuilder builder = RpsAssetVO.builder()
                .id(mainEntity.getId())
                .assetType(assetType)
                .createSource(mainEntity.getCreateSource())
                .assetName(mainEntity.getName())
                .introduction(mainEntity.getIntroduction())
                .forms(formVOs);

        if (Objects.equals(ASSET_TYPE_CHARACTER, assetType)) {
            builder.aliasesName(mainEntity.getAliasesName())
                    .gender(mainEntity.getGender())
                    .ageRange(mainEntity.getAgeRange())
                    .roleLevel(mainEntity.getRoleLevel());
            enrichCharacterProfileFieldsFromJson(builder, mainEntity.getProfileData());
            builder.expectedAppearances(parseJsonArraySafe(mainEntity.getExpectedAppearances()));
        } else if (Objects.equals(ASSET_TYPE_SCENE, assetType)) {
            builder.summary(mainEntity.getSummary())
                    .hasCrowd(mainEntity.getHasCrowd())
                    .crowdDescription(mainEntity.getCrowdDescription());
            builder.availableSlots(parseStringArraySafe(mainEntity.getAvailableSlots()));
        } else if (Objects.equals(ASSET_TYPE_PROP, assetType)) {
            builder.summary(mainEntity.getSummary());
        }

        return builder.build();
    }

    private void enrichFormPromptFieldsFromJson(
            RpsFormVO.RpsFormVOBuilder builder, String promptText, String assetType) {
        if (StrUtil.isBlank(promptText)) {
            return;
        }
        try {
            JsonNode parsed = OBJECT_MAPPER.readTree(promptText);
            JsonNode root = Objects.nonNull(parsed) && parsed.isArray() && !parsed.isEmpty() ? parsed.get(0) : parsed;
            if (Objects.isNull(root) || !root.isObject()) {
                return;
            }
            if (Objects.equals(ASSET_TYPE_CHARACTER, assetType)) {
                JsonNode desc = root.get("descriptions");
                if (Objects.nonNull(desc) && !desc.isNull()) builder.descriptions(desc.asText());
                JsonNode appId = root.has("appearanceId") ? root.get("appearanceId") : root.get("appearance_id");
                if (Objects.nonNull(appId) && appId.isNumber()) builder.appearanceId(appId.asInt());
            } else if (Objects.equals(ASSET_TYPE_SCENE, assetType)) {
                JsonNode prompt = root.get("prompt");
                if (Objects.nonNull(prompt) && !prompt.isNull()) builder.prompt(prompt.asText());
                JsonNode summary = root.get("summary");
                if (Objects.nonNull(summary) && !summary.isNull()) builder.summary(summary.asText());
                JsonNode intro = root.get("introduction");
                if (Objects.nonNull(intro) && !intro.isNull()) builder.introduction(intro.asText());
                JsonNode hc = root.has("hasCrowd") ? root.get("hasCrowd") : root.get("has_crowd");
                if (Objects.nonNull(hc) && hc.isNumber()) builder.hasCrowd(hc.asInt());
                JsonNode cd =
                        root.has("crowdDescription") ? root.get("crowdDescription") : root.get("crowd_description");
                if (Objects.nonNull(cd) && !cd.isNull()) builder.crowdDescription(cd.asText());
                JsonNode slots = root.has("availableSlots") ? root.get("availableSlots") : root.get("available_slots");
                builder.availableSlots(extractStringArray(slots));
            } else if (Objects.equals(ASSET_TYPE_PROP, assetType)) {
                JsonNode prompt = root.get("prompt");
                if (Objects.nonNull(prompt) && !prompt.isNull()) builder.prompt(prompt.asText());
                JsonNode summary = root.get("summary");
                if (Objects.nonNull(summary) && !summary.isNull()) builder.summary(summary.asText());
                JsonNode intro = root.get("introduction");
                if (Objects.nonNull(intro) && !intro.isNull()) builder.introduction(intro.asText());
            }
        } catch (Exception e) {
            log.warn("promptText 解析失败，降级跳过: assetType={}, err={}", assetType, e.getMessage());
        }
    }

    private void enrichCharacterProfileFieldsFromJson(RpsAssetVO.RpsAssetVOBuilder builder, String profileData) {
        if (StrUtil.isBlank(profileData)) {
            return;
        }
        try {
            JsonNode root = OBJECT_MAPPER.readTree(profileData);
            if (Objects.isNull(root) || !root.isObject()) {
                return;
            }
            if (root.has("archetype") && !root.get("archetype").isNull())
                builder.archetype(root.get("archetype").asText());
            if (root.has("era_period") && !root.get("era_period").isNull())
                builder.eraPeriod(root.get("era_period").asText());
            if (root.has("occupation") && !root.get("occupation").isNull())
                builder.occupation(root.get("occupation").asText());
            if (root.has("social_class") && !root.get("social_class").isNull())
                builder.socialClass(root.get("social_class").asText());
            if (root.has("primary_identifier")
                    && !root.get("primary_identifier").isNull())
                builder.primaryIdentifier(root.get("primary_identifier").asText());
            if (root.has("costume_tier") && root.get("costume_tier").isNumber())
                builder.costumeTier(root.get("costume_tier").asInt());
            builder.visualKeywords(extractStringArray(root.get("visual_keywords")));
            builder.personalityTags(extractStringArray(root.get("personality_tags")));
            builder.suggestedColors(extractStringArray(root.get("suggested_colors")));
        } catch (Exception e) {
            log.warn("profileData 解析失败，降级跳过: err={}", e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    private List<Object> parseJsonArraySafe(String json) {
        if (StrUtil.isBlank(json)) {
            return null;
        }
        try {
            JsonNode arr = OBJECT_MAPPER.readTree(json);
            if (Objects.isNull(arr) || !arr.isArray()) {
                return null;
            }
            return OBJECT_MAPPER.convertValue(arr, List.class);
        } catch (Exception e) {
            log.warn("JSON 数组解析失败: err={}", e.getMessage());
            return null;
        }
    }

    private List<String> parseStringArraySafe(String json) {
        if (StrUtil.isBlank(json)) {
            return null;
        }
        try {
            JsonNode arr = OBJECT_MAPPER.readTree(json);
            return extractStringArray(arr);
        } catch (Exception e) {
            log.warn("字符串数组解析失败: err={}", e.getMessage());
            return null;
        }
    }

    private List<String> extractStringArray(JsonNode arrNode) {
        if (Objects.isNull(arrNode) || !arrNode.isArray()) {
            return null;
        }
        List<String> result = new ArrayList<>();
        for (JsonNode n : arrNode) {
            String s = n.asText("");
            if (StrUtil.isNotBlank(s)) {
                result.add(s);
            }
        }
        return result;
    }

    private static final String FORM_LOCK_PREFIX = "asset:form:lock:";

    @Override
    public AssetExtractTaskVO batchGenerateForm(
            List<Long> assetIds, Long userId, String agentCode, String requestedModelCode) {
        FormGenerateBillingPlan plan = prepareFormGenerateBillingPlan(assetIds, userId, agentCode, requestedModelCode);
        List<Long> uniqueAssetIds = plan.assetIds();
        List<FormGenerateValidated> validatedList = plan.validatedList();
        String modelCode = plan.modelCode();

        FormGenerateValidated first = validatedList.get(0);
        for (FormGenerateValidated validated : validatedList) {
            if (!Objects.equals(first.asset.getProjectId(), validated.asset.getProjectId())
                    || !Objects.equals(first.asset.getEpisodeId(), validated.asset.getEpisodeId())) {
                log.info("批量形态生成禁止跨项目剧集: userId={}, assetIds={}", userId, uniqueAssetIds);
                throw new ServiceException("素材归属不一致");
            }
        }
        BatchTaskSlotReservation slotReservation = batchTaskSlotService.acquireTaskSlots(
                first.asset.getProjectId(),
                first.asset.getEpisodeId(),
                List.of(mapAssetTypeToFormGenerateLogicalType(first.asset.getAssetType())));

        List<String> acquiredLockKeys = new ArrayList<>();
        String itemLockToken = IdUtil.fastSimpleUUID();
        try {
            for (Long assetId : uniqueAssetIds) {
                String formLockKey = buildFormGenerateLockKey(assetId);
                Boolean locked = redisCache
                        .redisTemplate
                        .opsForValue()
                        .setIfAbsent(formLockKey, itemLockToken, 900, TimeUnit.SECONDS);
                if (locked == null || !locked) {
                    log.info("批量形态生成失败，资产已在处理中: assetId={}", assetId);
                    throw new ServiceException("任务处理中");
                }
                acquiredLockKeys.add(formLockKey);
            }
        } catch (RuntimeException e) {
            for (String key : acquiredLockKeys) {
                casDeleteExtractLockIfMatch(key, itemLockToken);
            }
            batchTaskSlotService.release(slotReservation);
            throw e;
        }

        RightHandExtractTask task = null;
        try {
            task = new RightHandExtractTask();
            task.setProjectId(first.asset.getProjectId());
            task.setEpisodeId(first.asset.getEpisodeId());
            task.setUserId(userId);
            task.setTaskType(TASK_TYPE_FORM_GENERATE_BATCH);
            task.setModelCode(modelCode);
            Map<String, Object> inputMap = new LinkedHashMap<>();
            inputMap.put("assetIds", uniqueAssetIds);
            inputMap.put("modelCode", modelCode);
            inputMap.put("itemLockToken", itemLockToken);
            inputMap.put("assetType", first.asset.getAssetType());
            batchTaskSlotService.attachSnapshotMetadata(inputMap, slotReservation);
            if (StrUtil.isNotBlank(agentCode)) {
                inputMap.put("agentCode", agentCode);
            }
            task.setInputSnapshot(OBJECT_MAPPER.writeValueAsString(inputMap));
            task.setStatus(TASK_STATUS_PENDING);
            task.setTotalCount(uniqueAssetIds.size());
            task.setDelFlag(DEL_FLAG_NORMAL);
            task.setCreateTime(DateUtils.getNowDate());
            task.setCreateBy(String.valueOf(userId));
            extractTaskService.save(task);

            BigDecimal totalFrozen = BigDecimal.ZERO;
            List<Map<String, Object>> itemSnapshots = new ArrayList<>();
            for (FormGenerateValidated v : validatedList) {
                BillingCalcResult itemCalc = estimateFormGenerateCost(task.getId(), v.asset, modelCode);
                if (itemCalc != null && itemCalc.getAmount() != null) {
                    totalFrozen = totalFrozen.add(itemCalc.getAmount());
                }
                if (itemCalc != null && itemCalc.getSnapshot() != null) {
                    Map<String, Object> snap = new LinkedHashMap<>();
                    snap.put("assetId", v.assetId);
                    snap.put("snapshot", itemCalc.getSnapshot());
                    itemSnapshots.add(snap);
                }
            }
            String batchSnapshotJson = null;
            if (!itemSnapshots.isEmpty()) {
                Map<String, Object> batchSnap = new LinkedHashMap<>();
                batchSnap.put("batchType", TASK_TYPE_FORM_GENERATE_BATCH);
                batchSnap.put("items", itemSnapshots);
                batchSnapshotJson = JSONUtil.toJsonStr(batchSnap);
            }
            extractBillingService.prepareBilling(task.getId(), userId, totalFrozen, batchSnapshotJson);
            log.info(
                    "批量形态生成预冻结成功: taskId={}, userId={}, assetCount={}, totalFrozen={}",
                    task.getId(),
                    userId,
                    uniqueAssetIds.size(),
                    totalFrozen);

            final Long taskId = task.getId();
            boolean enqueued = dualModeTaskDispatcher.dispatch(
                    taskId,
                    first.asset.getProjectId(),
                    first.asset.getEpisodeId(),
                    userId,
                    modelCode,
                    TASK_TYPE_FORM_GENERATE_BATCH,
                    buildFormBatchLocalJob(
                            taskId,
                            userId,
                            LOCAL_SPEC_FORM_GENERATE,
                            () -> doFormGenerateBatch(
                                    taskId, userId, taskQueueService.currentLocalDispatchToken(taskId))));
            if (!enqueued) {
                log.warn("批量形态生成入队失败(可能已取消): taskId={}", task.getId());
                throw new ServiceException("任务提交失败");
            }

            log.info("批量形态生成父任务创建成功: taskId={}, userId={}, assetIds={}", task.getId(), userId, uniqueAssetIds);
            return AssetExtractTaskVO.builder()
                    .taskId(task.getId())
                    .status(TASK_STATUS_PENDING)
                    .build();
        } catch (Exception e) {
            log.error("批量形态生成父任务创建失败，回滚所有锁: userId={}", userId, e);
            boolean canRelease = Objects.isNull(task)
                    || Objects.isNull(task.getId())
                    || closeFormBatchSubmissionFailure(task, userId, true);
            if (canRelease) {
                for (String key : acquiredLockKeys) {
                    casDeleteExtractLockIfMatch(key, itemLockToken);
                }
            }
            if (Objects.isNull(task) || Objects.isNull(task.getId())) {
                batchTaskSlotService.release(slotReservation);
            }
            throw new ServiceException("提交失败，请重试");
        }
    }

    @Override
    public BillingQuoteVO quoteFormGenerate(FormGenerateRequest request, Long userId) {
        FormGenerateBillingPlan plan = prepareFormGenerateBillingPlan(
                request.getAssetIds(), userId, request.getAgentCode(), request.getModelCode());
        AiModelConfigVo modelConfig = aiModelConfigService.selectByModelCode(plan.modelCode());
        if (modelConfig == null) {
            throw new ServiceException("模型不存在");
        }
        List<BillingQuoteVO> items = new ArrayList<>();
        for (FormGenerateValidated validated : plan.validatedList()) {
            BillingCalcResult result = estimateFormGenerateCost(null, validated.asset, plan.modelCode());
            if (result == null || !result.isMatched()) {
                throw new ServiceException("计费规则缺失");
            }
            items.add(billingQuoteAssembler.single("FORM_GENERATE", modelConfig, result, 1));
        }
        return billingQuoteAssembler.aggregate("FORM_GENERATE", items);
    }

    private FormGenerateBillingPlan prepareFormGenerateBillingPlan(
            List<Long> assetIds, Long userId, String agentCode, String requestedModelCode) {
        if (CollectionUtil.isEmpty(assetIds)) {
            throw new ServiceException("参数错误");
        }
        if (assetIds.size() > 100) {
            throw new ServiceException("批量过多");
        }
        List<Long> uniqueAssetIds = assetIds.stream().distinct().collect(Collectors.toList());
        List<FormGenerateValidated> validatedList = new ArrayList<>();
        for (Long assetId : uniqueAssetIds) {
            validatedList.add(validateSingleFormGenerate(assetId, userId));
        }
        assertAgentForFormBatch(agentCode, validatedList);
        FormGenerateValidated first = validatedList.get(0);
        ProjectGenConfigScene scene = mapAssetTypeToFormScene(first.asset.getAssetType());
        cn.tolim.righthand.application.core.projectgenconfig.service.ResolvedSceneConfig resolved =
                projectGenConfigResolver.resolve(
                        first.asset.getProjectId(), userId, scene, agentCode, requestedModelCode, null, null);
        for (FormGenerateValidated item : validatedList) {
            item.modelCode = resolved.getModelCode();
        }
        return new FormGenerateBillingPlan(
                List.copyOf(uniqueAssetIds), List.copyOf(validatedList), resolved.getModelCode());
    }

    private record FormGenerateBillingPlan(
            List<Long> assetIds, List<FormGenerateValidated> validatedList, String modelCode) {}

    @Override
    @SuppressWarnings("unchecked")
    public String doFormGenerateBatch(Long taskId, Long userId, String dispatchToken) {
        String billingTraceId = requireCurrentBillingTrace(taskId, dispatchToken);
        Map<String, Object> input = parseBatchInput(taskId);
        List<Long> assetIds = parseIdList(input, "assetIds");
        String itemLockToken = resolveItemLockToken(input);
        String modelCode = String.valueOf(input.getOrDefault("modelCode", ""));
        int runTotal = assetIds.size();
        int total = resolveResumeOriginalTotal(input, runTotal);

        List<Map<String, Object>> successItems = parseResumeSeedSuccessItems(input);
        List<Map<String, Object>> failedItems = new ArrayList<>();
        int successCount = successItems.size();
        int currentSuccessCount = 0;
        int failCount = 0;

        for (int i = 0; i < runTotal; i++) {
            Long assetId = assetIds.get(i);
            String lockKey = buildFormGenerateLockKey(assetId);

            if (isTaskCancelled(taskId)) {
                log.info("批量形态生成被取消: taskId={}, done={}/{}", taskId, i, runTotal);
                for (int j = i; j < runTotal; j++) {
                    releaseBatchItemLock(taskId, buildFormGenerateLockKey(assetIds.get(j)), itemLockToken);
                }
                break;
            }

            int progress = 10 + (int) ((i * 80.0) / runTotal);
            sseManager.sendStepProgress(
                    taskId,
                    "form_generate",
                    progress,
                    "asset_" + assetId,
                    "正在生成设定 " + (i + 1) + "/" + runTotal,
                    i + 1,
                    runTotal);

            try {
                RightHandRolePropScene asset = rpsService.getById(assetId);
                if (Objects.isNull(asset)
                        || !Objects.equals(DEL_FLAG_NORMAL, asset.getDelFlag())
                        || !Objects.equals(userId, asset.getUserId())) {
                    throw new ServiceException("资产不存在");
                }
                String assetType = asset.getAssetType();
                List<RightHandRolePropSceneForm> newForms;
                if (Objects.equals(ASSET_TYPE_CHARACTER, assetType)) {
                    newForms = generateCharacterForms(asset, modelCode, userId, taskId, billingTraceId);
                } else if (Objects.equals(ASSET_TYPE_SCENE, assetType)) {
                    newForms = List.of(generateSceneForm(asset, modelCode, userId, taskId, billingTraceId));
                } else if (Objects.equals(ASSET_TYPE_PROP, assetType)) {
                    newForms = List.of(generatePropForm(asset, modelCode, userId, taskId, billingTraceId));
                } else {
                    throw new ServiceException("类型不支持");
                }

                Long firstFormId =
                        CollectionUtil.isNotEmpty(newForms) ? newForms.get(0).getId() : null;
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("assetId", assetId);
                item.put("formId", firstFormId);
                item.put("formCount", newForms.size());
                successItems.add(item);
                successCount++;
                currentSuccessCount++;
                log.info("批量形态生成单项完成: taskId={}, assetId={}, formCount={}", taskId, assetId, newForms.size());
            } catch (TextTaskExecutionRejectedException e) {
                for (int j = i + 1; j < runTotal; j++) {
                    releaseBatchItemLock(taskId, buildFormGenerateLockKey(assetIds.get(j)), itemLockToken);
                }
                throw e;
            } catch (Exception e) {
                log.error("批量形态生成单项失败: taskId={}, assetId={}", taskId, assetId, e);
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("assetId", assetId);
                TaskErrorResult error = ErrorNormalizer.normalize(e);
                item.put("errorCode", error.getErrorCode());
                item.put(
                        "message",
                        Objects.equals(error.getErrorCode(), TaskErrorCode.AI_GENERATION_FAILED.name())
                                ? "形态生成失败"
                                : error.getUserMessage());
                failedItems.add(item);
                failCount++;
                if (BillingBalanceErrors.isPreholdNotEnough(e)) {
                    for (int j = i + 1; j < runTotal; j++) {
                        releaseBatchItemLock(taskId, buildFormGenerateLockKey(assetIds.get(j)), itemLockToken);
                    }
                    break;
                }
            } finally {
                releaseBatchItemLock(taskId, lockKey, itemLockToken);
            }
        }

        try {
            if (currentSuccessCount > 0) {
                boolean billingClosed = settleFormGenerateUsage(taskId, userId, billingTraceId);
                if (billingClosed) {
                    log.info("批量形态生成真实用量结算成功: taskId={}, success={}, fail={}", taskId, successCount, failCount);
                } else {
                    log.warn("批量形态生成用量尚未收敛，保留冻结等待补偿: taskId={}", taskId);
                }
            } else {
                boolean billingClosed =
                        extractBillingService.settleOrRefundAfterExecutionFailure(taskId, userId, billingTraceId);
                if (!billingClosed) {
                    log.warn("批量形态生成全部失败计费尚未收敛，保留冻结等待补偿: taskId={}", taskId);
                }
            }
        } catch (Exception billingEx) {
            log.error("批量形态生成计费结算异常（不影响业务结果）: taskId={}", taskId, billingEx);
        }

        return buildBatchResultJson(total, successCount, failCount, successItems, failedItems);
    }

    @Override
    @SuppressWarnings("unchecked")
    public String doFormImageBatch(Long taskId, Long userId, String dispatchToken) {
        String billingTraceId = requireCurrentBillingTrace(taskId, dispatchToken);
        Map<String, Object> input = parseBatchInput(taskId);
        List<Long> formIds = parseIdList(input, "formIds");
        String itemLockToken = resolveItemLockToken(input);
        String modelCode = String.valueOf(input.getOrDefault("modelCode", ""));
        String agentCode = Objects.toString(input.get("agentCode"), null);
        String resolution = StrUtil.trim(String.valueOf(input.getOrDefault("resolution", "")));
        String aspectRatio = StrUtil.trim(String.valueOf(input.getOrDefault("aspectRatio", "")));
        int runTotal = formIds.size();
        int total = resolveResumeOriginalTotal(input, runTotal);

        List<Map<String, Object>> successItems = parseResumeSeedSuccessItems(input);
        List<Map<String, Object>> failedItems = new ArrayList<>();
        int successCount = successItems.size();
        int failCount = 0;
        Set<Long> failedInitialAssetIds = new HashSet<>();

        for (int i = 0; i < runTotal; i++) {
            Long formId = formIds.get(i);
            String lockKey = buildFormImageLockKey(formId);

            if (isTaskCancelled(taskId)) {
                log.info("批量形态图生成被取消: taskId={}, done={}/{}", taskId, i, runTotal);
                for (int j = i; j < runTotal; j++) {
                    releaseBatchItemLock(taskId, buildFormImageLockKey(formIds.get(j)), itemLockToken);
                }
                break;
            }

            int progress = 10 + (int) ((i * 80.0) / runTotal);
            sseManager.sendStepProgress(
                    taskId,
                    "form_image_gen",
                    progress,
                    "form_" + formId,
                    "正在生成形态图 " + (i + 1) + "/" + runTotal,
                    i + 1,
                    runTotal);

            try {
                Map<String, Object> resultItem = executeSingleFormImageInternal(
                        taskId,
                        formId,
                        agentCode,
                        modelCode,
                        resolution,
                        aspectRatio,
                        userId,
                        failedInitialAssetIds,
                        billingTraceId);

                successItems.add(resultItem);
                successCount++;
                log.info("批量形态图单项完成: taskId={}, formId={}, imageUrl={}", taskId, formId, resultItem.get("imageUrl"));
            } catch (BatchTaskExecutionRejectedException rejected) {
                for (int j = i + 1; j < runTotal; j++) {
                    releaseBatchItemLock(taskId, buildFormImageLockKey(formIds.get(j)), itemLockToken);
                }
                throw rejected;
            } catch (Exception e) {
                log.error("批量形态图单项失败: taskId={}, formId={}", taskId, formId, e);
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("formId", formId);
                TaskErrorResult error = ErrorNormalizer.normalize(e);
                item.put("errorCode", error.getErrorCode());
                item.put("message", TaskErrorPresentation.isGeneric(error) ? "图片生成失败" : error.getUserMessage());
                failedItems.add(item);
                failCount++;
            } finally {
                releaseBatchItemLock(taskId, lockKey, itemLockToken);
            }
        }

        settleFormBatchDispatchCycle(taskId, userId, TASK_TYPE_FORM_IMAGE_BATCH, dispatchToken);
        return buildBatchResultJson(total, successCount, failCount, successItems, failedItems);
    }

    private Map<String, Object> executeSingleFormImageInternal(
            Long parentTaskId,
            Long formId,
            String agentCode,
            String resolvedModelCode,
            String resolvedResolution,
            String resolvedAspectRatio,
            Long userId,
            Set<Long> failedInitialAssetIds,
            String expectedTraceId) {
        RightHandRolePropSceneForm form = rpsFormService.getById(formId);
        if (Objects.isNull(form)
                || !Objects.equals(DEL_FLAG_NORMAL, form.getDelFlag())
                || !Objects.equals(userId, form.getUserId())) {
            throw new ServiceException("形态不存在");
        }
        RightHandRolePropScene asset = rpsService.getById(form.getAssetId());
        if (Objects.isNull(asset)) {
            throw new ServiceException("资产不存在");
        }
        boolean characterInitialForm =
                Objects.equals(ASSET_TYPE_CHARACTER, asset.getAssetType()) && !isCharacterVariantForm(asset, form);
        if (isCharacterVariantForm(asset, form)
                && CollectionUtil.isNotEmpty(failedInitialAssetIds)
                && failedInitialAssetIds.contains(asset.getId())) {
            log.info("变体形态跳过：同批内初始形象生成失败, formId={}, assetId={}", formId, asset.getId());
            throw new ServiceException("初始形象生成失败");
        }
        try {
            return doExecuteSingleFormImage(
                    parentTaskId,
                    formId,
                    form,
                    asset,
                    agentCode,
                    resolvedModelCode,
                    resolvedResolution,
                    resolvedAspectRatio,
                    userId,
                    expectedTraceId);
        } catch (Exception e) {
            if (characterInitialForm && Objects.nonNull(failedInitialAssetIds) && Objects.nonNull(asset.getId())) {
                failedInitialAssetIds.add(asset.getId());
            }
            throw e;
        }
    }

    private Map<String, Object> doExecuteSingleFormImage(
            Long parentTaskId,
            Long formId,
            RightHandRolePropSceneForm form,
            RightHandRolePropScene asset,
            String agentCode,
            String resolvedModelCode,
            String resolvedResolution,
            String resolvedAspectRatio,
            Long userId,
            String expectedTraceId) {
        RightHandComicProject project = projectService.selectRightHandComicProjectById(asset.getProjectId());
        if (Objects.isNull(project)) {
            throw new ServiceException("项目不存在");
        }
        FormImageMediaBillingPlan mediaPlan = buildFormImageMediaBillingPlan(
                parentTaskId,
                form,
                asset,
                project,
                agentCode,
                resolvedModelCode,
                resolvedResolution,
                resolvedAspectRatio,
                userId,
                false);
        MediaImageGenerateRequest imageRequest = mediaPlan.request();
        String finalPrompt = mediaPlan.finalPrompt();
        String inheritedRefImageUrl = mediaPlan.referenceImageUrl();
        String modelCode = resolvedModelCode;

        MediaTaskResponse imageResponse = batchParentSubmissionGuard.executeManagedTask(
                parentTaskId, expectedTraceId, () -> mediaGenerationService.generateImage(imageRequest));
        return batchParentSubmissionGuard.executeManagedBusinessCommit(parentTaskId, expectedTraceId, () -> {
            String imageUrl = resolveImageUrl(imageResponse, modelCode);
            if (StrUtil.isBlank(imageUrl)) {
                throw new ServiceException("图片生成失败");
            }
            List<String> effectiveRefImages = StrUtil.isNotBlank(inheritedRefImageUrl)
                    ? List.of(inheritedRefImageUrl)
                    : java.util.Collections.emptyList();
            Long imageId = persistAutoGeneratedFormImage(
                    form, asset, imageUrl, finalPrompt, effectiveRefImages, parentTaskId, userId);
            Map<String, Object> resultMap = new LinkedHashMap<>();
            resultMap.put("formId", formId);
            resultMap.put("imageId", imageId);
            resultMap.put("imageUrl", toClientMediaUrl(imageUrl));
            return resultMap;
        });
    }

    private FormImageMediaBillingPlan buildFormImageMediaBillingPlan(
            Long bizTaskId,
            RightHandRolePropSceneForm form,
            RightHandRolePropScene asset,
            RightHandComicProject project,
            String agentCode,
            String modelCode,
            String resolution,
            String aspectRatio,
            Long userId,
            boolean allowDeferredReference) {
        String inheritedRefImageUrl;
        boolean estimated = false;
        try {
            inheritedRefImageUrl = resolveInheritedBaseImageUrl(asset, form, userId);
        } catch (ServiceException e) {
            if (!allowDeferredReference || !isCharacterVariantForm(asset, form)) {
                throw e;
            }
            inheritedRefImageUrl = null;
            estimated = true;
        }

        String capabilityCode = resolveFormImageCapability(inheritedRefImageUrl, estimated);
        AiModelConfigVo modelConfig = aiModelConfigService.selectForBusiness(
                modelCode, helper.businessFunctionForAgent(agentCode), capabilityCode);
        ModelCapabilityResolver.ImageSizeSpec sizeSpec =
                ModelCapabilityResolver.resolveImageSpec(modelConfig, resolution, aspectRatio);
        String finalPrompt = buildFormImagePrompt(project, asset, form, agentCode, sizeSpec.aspectRatio());
        if (StrUtil.isBlank(finalPrompt)) {
            throw new ServiceException("模板异常");
        }
        if (StrUtil.isNotBlank(inheritedRefImageUrl)) {
            finalPrompt = finalPrompt + CHARACTER_CONSISTENCY_CONSTRAINT;
        }

        MediaImageGenerateRequest imageRequest = new MediaImageGenerateRequest();
        imageRequest.setModelName(modelConfig.getModelCode());
        imageRequest.setBusinessFuncCode(helper.businessFunctionForAgent(agentCode));
        imageRequest.setCapabilityCode(modelConfig.getCapabilityCode());
        imageRequest.setUserId(userId);
        imageRequest.setPrompt(finalPrompt);
        imageRequest.setTaskPromptDigest(buildFormImagePromptDigest(asset, form));
        if (StrUtil.isNotBlank(inheritedRefImageUrl)) {
            imageRequest.setReferenceImageUrl(inheritedRefImageUrl);
        }
        Map<String, Object> options = new HashMap<>();
        options.put("force_single", true);
        if (StrUtil.isNotBlank(sizeSpec.aspectRatio())) {
            options.put("aspect_ratio", sizeSpec.aspectRatio());
        }
        imageRequest.setSize(sizeSpec.size());
        imageRequest.setOptions(options);
        imageRequest.setExpectedImageCount(1);
        imageRequest.setBizTaskId(bizTaskId);
        imageRequest.setBizTaskType(TASK_TYPE_FORM_IMAGE_BATCH);
        agentDefaultParamsApplier.applyToImage(new AgentModelDefault(modelCode), imageRequest, modelConfig);
        return new FormImageMediaBillingPlan(imageRequest, finalPrompt, inheritedRefImageUrl, estimated);
    }

    private record FormImageMediaBillingPlan(
            MediaImageGenerateRequest request, String finalPrompt, String referenceImageUrl, boolean estimated) {}

    private String resolveFormImageCapability(String referenceImageUrl, boolean deferredReference) {
        return StrUtil.isNotBlank(referenceImageUrl) || deferredReference ? "image_to_image" : "text_to_image";
    }

    private String resolveInheritedBaseImageUrl(
            RightHandRolePropScene asset, RightHandRolePropSceneForm form, Long userId) {
        if (Objects.isNull(asset) || !Objects.equals(ASSET_TYPE_CHARACTER, asset.getAssetType())) {
            return null;
        }
        if (Objects.equals(
                INITIAL_FORM_CHANGE_REASON, sanitizeFormLabel(StrUtil.trimToEmpty(form.getChangeReason())))) {
            return null;
        }

        Map<String, RightHandRolePropSceneForm> formsByReason = loadExistingFormsByChangeReason(asset.getId());
        RightHandRolePropSceneForm initialForm = formsByReason.get(INITIAL_FORM_CHANGE_REASON);
        if (Objects.isNull(initialForm)) {
            log.info(
                    "变体形态生图缺少基准形态: assetId={}, formId={}, changeReason={}",
                    asset.getId(),
                    form.getId(),
                    form.getChangeReason());
            throw new ServiceException("请先生成初始形象");
        }

        String relativeUrl = resolveBaseFormImageRelativeUrl(initialForm.getId(), userId);
        if (StrUtil.isBlank(relativeUrl)) {
            log.info(
                    "变体形态生图缺少基准图: assetId={}, formId={}, initialFormId={}",
                    asset.getId(),
                    form.getId(),
                    initialForm.getId());
            throw new ServiceException("请先生成初始形象");
        }

        return mediaUrlResolver.toFullUrl(relativeUrl);
    }

    private String resolveBaseFormImageRelativeUrl(Long initialFormId, Long userId) {
        LambdaQueryWrapper<RightHandRolePropSceneFormImage> inUseQuery = Wrappers.lambdaQuery();
        inUseQuery
                .select(
                        RightHandRolePropSceneFormImage::getId,
                        RightHandRolePropSceneFormImage::getImageUrl,
                        RightHandRolePropSceneFormImage::getSortOrder)
                .eq(RightHandRolePropSceneFormImage::getFormId, initialFormId)
                .eq(RightHandRolePropSceneFormImage::getUserId, userId)
                .eq(RightHandRolePropSceneFormImage::getIsUse, IS_USE_YES)
                .eq(RightHandRolePropSceneFormImage::getIsSplitSource, IS_SPLIT_SOURCE_NO)
                .eq(RightHandRolePropSceneFormImage::getImageStatus, IMAGE_STATUS_COMPLETED)
                .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL)
                .orderByAsc(RightHandRolePropSceneFormImage::getSortOrder)
                .last("limit 1");
        RightHandRolePropSceneFormImage inUse = rpsFormImageService.getOne(inUseQuery, false);
        if (Objects.nonNull(inUse) && StrUtil.isNotBlank(inUse.getImageUrl())) {
            return inUse.getImageUrl();
        }

        LambdaQueryWrapper<RightHandRolePropSceneFormImage> latestQuery = Wrappers.lambdaQuery();
        latestQuery
                .select(
                        RightHandRolePropSceneFormImage::getId,
                        RightHandRolePropSceneFormImage::getImageUrl,
                        RightHandRolePropSceneFormImage::getCreateTime)
                .eq(RightHandRolePropSceneFormImage::getFormId, initialFormId)
                .eq(RightHandRolePropSceneFormImage::getUserId, userId)
                .eq(RightHandRolePropSceneFormImage::getIsSplitSource, IS_SPLIT_SOURCE_NO)
                .eq(RightHandRolePropSceneFormImage::getImageStatus, IMAGE_STATUS_COMPLETED)
                .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL)
                .orderByDesc(RightHandRolePropSceneFormImage::getCreateTime)
                .last("limit 1");
        RightHandRolePropSceneFormImage latest = rpsFormImageService.getOne(latestQuery, false);
        if (Objects.nonNull(latest) && StrUtil.isNotBlank(latest.getImageUrl())) {
            return latest.getImageUrl();
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseBatchInput(Long taskId) {
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (Objects.isNull(task) || StrUtil.isBlank(task.getInputSnapshot())) {
            throw new ServiceException("任务数据异常");
        }
        try {
            return OBJECT_MAPPER.readValue(task.getInputSnapshot(), Map.class);
        } catch (Exception e) {
            throw new ServiceException("解析失败");
        }
    }

    @SuppressWarnings("unchecked")
    private List<Long> parseIdList(Map<String, Object> input, String key) {
        List<Number> rawIds = (List<Number>) input.get(key);
        if (CollectionUtil.isEmpty(rawIds)) {
            throw new ServiceException("参数错误");
        }
        return rawIds.stream().map(Number::longValue).collect(Collectors.toList());
    }

    private int resolveResumeOriginalTotal(Map<String, Object> input, int currentTotal) {
        Object raw = input.get("resumeOriginalTotalCount");
        if (Objects.isNull(raw)) {
            return currentTotal;
        }
        try {
            int val = Integer.parseInt(String.valueOf(raw));
            return val > 0 ? val : currentTotal;
        } catch (Exception e) {
            return currentTotal;
        }
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> parseResumeSeedSuccessItems(Map<String, Object> input) {
        Object raw = input.get("resumeSeedSuccessItems");
        if (!(raw instanceof List<?> list) || list.isEmpty()) {
            return new ArrayList<>();
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object item : list) {
            if (item instanceof Map<?, ?> map) {
                result.add(new LinkedHashMap<>((Map<String, Object>) map));
            }
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> parseHistorySuccessItems(String resultData) {
        if (StrUtil.isBlank(resultData)) {
            return new ArrayList<>();
        }
        try {
            Map<String, Object> result = OBJECT_MAPPER.readValue(resultData, Map.class);
            Object raw = result.get("successItems");
            if (!(raw instanceof List<?> list) || list.isEmpty()) {
                return new ArrayList<>();
            }
            List<Map<String, Object>> items = new ArrayList<>();
            for (Object item : list) {
                if (item instanceof Map<?, ?> map) {
                    items.add(new LinkedHashMap<>((Map<String, Object>) map));
                }
            }
            return items;
        } catch (Exception e) {
            log.warn("解析批量任务历史成功项失败: {}", e.getMessage());
            return new ArrayList<>();
        }
    }

    private Set<Long> collectSuccessIds(List<Map<String, Object>> successItems, String idKey) {
        Set<Long> ids = new HashSet<>();
        for (Map<String, Object> item : successItems) {
            Object raw = item.get(idKey);
            if (Objects.isNull(raw) && "sourceImageId".equals(idKey)) {
                raw = item.get("imageId");
            }
            if (Objects.isNull(raw) && "imageId".equals(idKey)) {
                raw = item.get("sourceImageId");
            }
            if (Objects.nonNull(raw)) {
                try {
                    ids.add(Long.valueOf(String.valueOf(raw)));
                } catch (NumberFormatException ignore) {
                }
            }
        }
        return ids;
    }

    private List<Map<String, Object>> mergeDurableFormBatchSuccessItems(
            String taskType,
            Long taskId,
            Long userId,
            List<Long> originalIds,
            List<Map<String, Object>> historyItems,
            String itemIdKey) {
        List<Map<String, Object>> merged = new ArrayList<>(historyItems);
        Set<Long> successIds = collectSuccessIds(merged, itemIdKey);
        if (TASK_TYPE_FORM_IMAGE_BATCH.equals(taskType)) {
            appendDurableFormImageSuccessItems(taskId, userId, originalIds, merged, successIds);
        } else if (TASK_TYPE_FORM_CARD_IMAGE_BATCH.equals(taskType)) {
            appendDurableFormCardImageSuccessItems(taskId, userId, originalIds, merged, successIds);
        }
        return merged;
    }

    private void appendDurableFormImageSuccessItems(
            Long taskId, Long userId, List<Long> formIds, List<Map<String, Object>> merged, Set<Long> successIds) {
        if (CollectionUtil.isEmpty(formIds)) {
            return;
        }
        LambdaQueryWrapper<RightHandRolePropSceneFormImage> query = Wrappers.lambdaQuery();
        query.select(
                RightHandRolePropSceneFormImage::getId,
                RightHandRolePropSceneFormImage::getFormId,
                RightHandRolePropSceneFormImage::getImageUrl);
        query.in(RightHandRolePropSceneFormImage::getFormId, formIds);
        query.eq(RightHandRolePropSceneFormImage::getUserId, userId);
        query.eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL);
        query.eq(RightHandRolePropSceneFormImage::getSourceType, "ai_auto");
        query.eq(RightHandRolePropSceneFormImage::getImageStatus, "completed");
        query.eq(RightHandRolePropSceneFormImage::getBatchNo, String.valueOf(taskId));
        query.isNotNull(RightHandRolePropSceneFormImage::getImageUrl);
        query.ne(RightHandRolePropSceneFormImage::getImageUrl, "");
        query.orderByAsc(RightHandRolePropSceneFormImage::getId);
        List<RightHandRolePropSceneFormImage> images = rpsFormImageService.list(query);
        if (CollectionUtil.isEmpty(images)) {
            return;
        }
        Map<Long, RightHandRolePropSceneFormImage> firstImageByFormId = new LinkedHashMap<>();
        for (RightHandRolePropSceneFormImage image : images) {
            if (Objects.nonNull(image.getFormId()) && !successIds.contains(image.getFormId())) {
                firstImageByFormId.putIfAbsent(image.getFormId(), image);
            }
        }
        for (Long formId : formIds) {
            RightHandRolePropSceneFormImage image = firstImageByFormId.get(formId);
            if (Objects.isNull(image) || successIds.contains(formId)) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("formId", formId);
            item.put("imageId", image.getId());
            item.put("imageUrl", toClientMediaUrl(image.getImageUrl()));
            merged.add(item);
            successIds.add(formId);
        }
    }

    private void appendDurableFormCardImageSuccessItems(
            Long taskId,
            Long userId,
            List<Long> sourceImageIds,
            List<Map<String, Object>> merged,
            Set<Long> successIds) {
        if (CollectionUtil.isEmpty(sourceImageIds)) {
            return;
        }
        List<RightHandRolePropSceneFormImage> sourceImages =
                rpsFormImageService.list(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                        .select(
                                RightHandRolePropSceneFormImage::getId,
                                RightHandRolePropSceneFormImage::getFormId,
                                RightHandRolePropSceneFormImage::getImageUrl)
                        .in(RightHandRolePropSceneFormImage::getId, sourceImageIds)
                        .eq(RightHandRolePropSceneFormImage::getUserId, userId)
                        .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL));
        if (CollectionUtil.isEmpty(sourceImages)) {
            return;
        }

        Map<String, Long> sourceIdByUrl = new HashMap<>();
        Map<Long, List<Long>> sourceIdsByFormId = new HashMap<>();
        for (RightHandRolePropSceneFormImage sourceImage : sourceImages) {
            sourceIdsByFormId
                    .computeIfAbsent(sourceImage.getFormId(), k -> new ArrayList<>())
                    .add(sourceImage.getId());
            addSourceImageUrlKeys(sourceIdByUrl, sourceImage.getImageUrl(), sourceImage.getId());
        }

        List<RightHandRolePropSceneFormImage> cardImages =
                rpsFormImageService.list(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                        .select(
                                RightHandRolePropSceneFormImage::getId,
                                RightHandRolePropSceneFormImage::getFormId,
                                RightHandRolePropSceneFormImage::getImageUrl,
                                RightHandRolePropSceneFormImage::getReferenceImages)
                        .eq(RightHandRolePropSceneFormImage::getUserId, userId)
                        .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL)
                        .eq(RightHandRolePropSceneFormImage::getSourceType, "ai_builder")
                        .eq(RightHandRolePropSceneFormImage::getImageStatus, "completed")
                        .eq(RightHandRolePropSceneFormImage::getBatchNo, String.valueOf(taskId))
                        .isNotNull(RightHandRolePropSceneFormImage::getImageUrl)
                        .ne(RightHandRolePropSceneFormImage::getImageUrl, "")
                        .orderByAsc(RightHandRolePropSceneFormImage::getId));
        if (CollectionUtil.isEmpty(cardImages)) {
            return;
        }

        for (RightHandRolePropSceneFormImage cardImage : cardImages) {
            Long sourceImageId = resolveCardSourceImageId(cardImage, sourceIdByUrl, sourceIdsByFormId);
            if (Objects.isNull(sourceImageId) || successIds.contains(sourceImageId)) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("sourceImageId", sourceImageId);
            item.put("imageId", sourceImageId);
            item.put("cardImageId", cardImage.getId());
            item.put("cardImageUrl", toClientMediaUrl(cardImage.getImageUrl()));
            item.put("formId", cardImage.getFormId());
            merged.add(item);
            successIds.add(sourceImageId);
        }
    }

    private void addSourceImageUrlKeys(Map<String, Long> sourceIdByUrl, String imageUrl, Long sourceImageId) {
        if (StrUtil.isBlank(imageUrl) || Objects.isNull(sourceImageId)) {
            return;
        }
        String raw = normalizeMediaUrlKey(imageUrl);
        if (StrUtil.isNotBlank(raw)) {
            sourceIdByUrl.putIfAbsent(raw, sourceImageId);
        }
        String full = normalizeMediaUrlKey(mediaUrlResolver.toFullUrl(imageUrl));
        if (StrUtil.isNotBlank(full)) {
            sourceIdByUrl.putIfAbsent(full, sourceImageId);
        }
    }

    private Long resolveCardSourceImageId(
            RightHandRolePropSceneFormImage cardImage,
            Map<String, Long> sourceIdByUrl,
            Map<Long, List<Long>> sourceIdsByFormId) {
        List<String> referenceImages = parseReferenceImages(cardImage.getReferenceImages());
        for (String url : referenceImages) {
            Long sourceImageId = sourceIdByUrl.get(normalizeMediaUrlKey(url));
            if (Objects.nonNull(sourceImageId)) {
                return sourceImageId;
            }
        }
        List<Long> sameFormSources = sourceIdsByFormId.get(cardImage.getFormId());
        if (CollectionUtil.isNotEmpty(sameFormSources) && sameFormSources.size() == 1) {
            return sameFormSources.get(0);
        }
        return null;
    }

    private List<String> parseReferenceImages(String referenceImagesJson) {
        if (StrUtil.isBlank(referenceImagesJson)) {
            return java.util.Collections.emptyList();
        }
        try {
            JsonNode node = OBJECT_MAPPER.readTree(referenceImagesJson);
            if (!node.isArray()) {
                return java.util.Collections.emptyList();
            }
            List<String> urls = new ArrayList<>();
            for (JsonNode item : node) {
                if (item.isTextual() && StrUtil.isNotBlank(item.asText())) {
                    urls.add(item.asText());
                }
            }
            return urls;
        } catch (Exception e) {
            log.warn("解析设定卡参考图失败: {}", e.getMessage());
            return java.util.Collections.emptyList();
        }
    }

    private String normalizeMediaUrlKey(String url) {
        return StrUtil.isBlank(url) ? "" : url.trim();
    }

    private String toClientMediaUrl(String url) {
        return StrUtil.isBlank(url) ? url : mediaUrlResolver.toFullUrl(url);
    }

    private String buildBatchResultJson(
            int total,
            int successCount,
            int failCount,
            List<Map<String, Object>> successItems,
            List<Map<String, Object>> failedItems) {
        Map<String, Object> resultData = new LinkedHashMap<>();
        resultData.put("totalCount", total);
        resultData.put("successCount", successCount);
        resultData.put("failCount", failCount);
        resultData.put("successItems", successItems);
        resultData.put("failedItems", failedItems);
        try {
            return OBJECT_MAPPER.writeValueAsString(resultData);
        } catch (Exception e) {
            return "{}";
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public void releaseBatchFormLocks(Long taskId, String taskType, String dispatchToken) {
        try {
            if (StrUtil.isBlank(dispatchToken)) {
                log.warn("批量锁释放缺少派发周期令牌，已拒绝: taskId={}, taskType={}", taskId, taskType);
                return;
            }
            RightHandExtractTask task = extractTaskService.getOne(
                    Wrappers.<RightHandExtractTask>lambdaQuery()
                            .select(
                                    RightHandExtractTask::getId, RightHandExtractTask::getProjectId,
                                    RightHandExtractTask::getEpisodeId, RightHandExtractTask::getBillingTraceId,
                                    RightHandExtractTask::getStatus, RightHandExtractTask::getInputSnapshot)
                            .eq(RightHandExtractTask::getId, taskId)
                            .last("LIMIT 1"),
                    false);
            if (task == null) {
                return;
            }
            if (!Objects.equals(dispatchToken, task.getBillingTraceId())) {
                log.info("批量锁释放跳过，任务周期已变化: taskId={}", taskId);
                return;
            }
            Map<String, Object> input = StrUtil.isBlank(task.getInputSnapshot())
                    ? new LinkedHashMap<>()
                    : OBJECT_MAPPER.readValue(task.getInputSnapshot(), Map.class);
            batchTaskSlotService.releaseForTask(task);
            if (TASK_TYPE_FORM_GENERATE.equals(taskType)) {
                Long assetId = input.get("assetId") == null ? null : Long.valueOf(String.valueOf(input.get("assetId")));
                if (assetId != null) {
                    releaseBatchItemLock(taskId, buildFormGenerateLockKey(assetId), resolveItemLockToken(input));
                }
            } else if (TASK_TYPE_FORM_GENERATE_BATCH.equals(taskType)) {
                List<Long> ids = parseIdList(input, "assetIds");
                String itemLockToken = resolveItemLockToken(input);
                for (Long id : ids) {
                    releaseBatchItemLock(taskId, buildFormGenerateLockKey(id), itemLockToken);
                }
                log.info("批量形态生成锁全部释放: taskId={}, count={}", taskId, ids.size());
            } else if (TASK_TYPE_FORM_IMAGE_BATCH.equals(taskType)) {
                List<Long> ids = parseIdList(input, "formIds");
                String itemLockToken = resolveItemLockToken(input);
                for (Long id : ids) {
                    releaseBatchItemLock(taskId, buildFormImageLockKey(id), itemLockToken);
                }
                log.info("批量形态图锁全部释放: taskId={}, count={}", taskId, ids.size());
            } else if (TASK_TYPE_FORM_CARD_IMAGE_BATCH.equals(taskType)) {
                List<Long> ids = parseIdList(input, "imageIds");
                String itemLockToken = resolveItemLockToken(input);
                for (Long id : ids) {
                    releaseBatchItemLock(taskId, buildFormCardImageLockKey(id), itemLockToken);
                }
                log.info("批量设定卡锁全部释放: taskId={}, count={}", taskId, ids.size());
            } else if (TASK_TYPE_STORYBOARD_SCRIPT_BATCH.equals(taskType)) {
                Long projectId =
                        input.get("projectId") != null ? Long.valueOf(String.valueOf(input.get("projectId"))) : null;
                Long episodeId =
                        input.get("episodeId") != null ? Long.valueOf(String.valueOf(input.get("episodeId"))) : null;
                if (projectId != null && episodeId != null) {
                    String lockKey = "storyboard:script:lock:" + projectId + ":" + episodeId;
                    releaseProjectBatchLock(taskId, lockKey, input);
                }
            } else if (TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH.equals(taskType)) {
                Long projectId =
                        input.get("projectId") != null ? Long.valueOf(String.valueOf(input.get("projectId"))) : null;
                Long episodeId =
                        input.get("episodeId") != null ? Long.valueOf(String.valueOf(input.get("episodeId"))) : null;
                if (projectId != null && episodeId != null) {
                    String lockKey = "storyboard:image_prompt:lock:" + projectId + ":" + episodeId;
                    releaseProjectBatchLock(taskId, lockKey, input);
                }
            } else if (TASK_TYPE_STORYBOARD_VIDEO_PROMPT_BATCH.equals(taskType)) {
                Long projectId =
                        input.get("projectId") != null ? Long.valueOf(String.valueOf(input.get("projectId"))) : null;
                Long episodeId =
                        input.get("episodeId") != null ? Long.valueOf(String.valueOf(input.get("episodeId"))) : null;
                if (projectId != null && episodeId != null) {
                    String lockKey = "storyboard:video_prompt:lock:" + projectId + ":" + episodeId;
                    releaseProjectBatchLock(taskId, lockKey, input);
                }
            }
        } catch (Exception e) {
            log.warn("释放批量锁异常: taskId={}, taskType={}", taskId, taskType, e);
        }
    }

    private void releaseProjectBatchLock(Long taskId, String lockKey, Map<String, Object> input) {
        Object tokenValue = input.get("projectLockToken");
        String projectLockToken = tokenValue == null ? null : String.valueOf(tokenValue);
        if (StrUtil.isBlank(projectLockToken)) {
            log.warn("项目锁缺少持锁令牌，跳过释放: taskId={}, lockKey={}", taskId, lockKey);
            return;
        }
        casDeleteExtractLockIfMatch(lockKey, projectLockToken);
        log.info("项目批量锁已按令牌释放: taskId={}, lockKey={}", taskId, lockKey);
    }

    private record FormBatchResumePlan(
            RightHandExtractTask task,
            Map<String, Object> input,
            String idKey,
            String itemIdKey,
            int originalTotalCount,
            List<Map<String, Object>> seedSuccessItems,
            List<Long> remainingIds,
            ExtractBillingEstimate parentBilling,
            List<FormGenerateResumeBillingItem> formGenerateBillingItems) {}

    private record FormGenerateResumeBillingItem(AiModelConfigVo modelConfig, BillingCalcResult result) {}

    @Override
    public BillingQuoteVO quoteResumeFormBatchTask(Long taskId, Long userId) {
        FormBatchResumePlan plan = prepareFormBatchResumePlan(taskId, userId);
        String taskType = plan.task().getTaskType();
        Map<String, Object> input = plan.input();
        String agentCode = Objects.toString(input.get("agentCode"), null);
        String modelCode = StrUtil.blankToDefault(
                Objects.toString(input.get("modelCode"), null), plan.task().getModelCode());
        String resolution = Objects.toString(input.get("resolution"), null);
        String aspectRatio = Objects.toString(input.get("aspectRatio"), null);
        List<BillingQuoteVO> items = new ArrayList<>();
        if (TASK_TYPE_FORM_GENERATE_BATCH.equals(taskType)) {
            for (FormGenerateResumeBillingItem item : plan.formGenerateBillingItems()) {
                items.add(billingQuoteAssembler.single("TASK_RESUME", item.modelConfig(), item.result(), 1));
            }
        } else if (TASK_TYPE_FORM_IMAGE_BATCH.equals(taskType)) {
            FormImageBatchBillingPlan billingPlan = prepareFormImageBatchBillingPlan(
                    plan.remainingIds(), userId, agentCode, modelCode, resolution, aspectRatio);
            Map<Long, FormImageValidated> byId =
                    billingPlan.validatedList().stream().collect(Collectors.toMap(item -> item.formId, item -> item));
            for (Long formId : billingPlan.formIds()) {
                FormImageValidated validated = byId.get(formId);
                boolean deferred = billingPlan.initialAssetIds().contains(validated.asset.getId());
                FormImageMediaBillingPlan mediaPlan = buildFormImageMediaBillingPlan(
                        null,
                        validated.form,
                        validated.asset,
                        validated.project,
                        agentCode,
                        billingPlan.modelCode(),
                        billingPlan.resolution(),
                        billingPlan.aspectRatio(),
                        userId,
                        deferred);
                items.add(
                        mediaPlan.estimated()
                                ? mediaBillingQuoteService.quotePlannedImage("TASK_RESUME", mediaPlan.request(), 1)
                                : mediaBillingQuoteService.quoteImage("TASK_RESUME", mediaPlan.request(), 1));
            }
        } else {
            for (Long imageId : plan.remainingIds()) {
                CardImageValidated validated = validateSingleCardImage(imageId, userId);
                CardImageMediaBillingPlan mediaPlan = buildCardImageMediaBillingPlan(
                        null, validated, agentCode, modelCode, resolution, aspectRatio, userId);
                items.add(mediaBillingQuoteService.quoteImage("TASK_RESUME", mediaPlan.request(), 1));
            }
        }
        return billingQuoteAssembler.aggregate("TASK_RESUME", items);
    }

    private FormBatchResumePlan prepareFormBatchResumePlan(Long taskId, Long userId) {
        if (taskId == null || taskId <= 0) {
            throw new ServiceException("参数错误");
        }
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (task == null || !DEL_FLAG_NORMAL.equals(task.getDelFlag()) || !Objects.equals(userId, task.getUserId())) {
            throw new ServiceException("任务不存在");
        }
        String taskType = task.getTaskType();
        if (!isFormBatchTaskType(taskType)) {
            throw new ServiceException("类型不支持");
        }
        if (!isFormBatchResumeStatus(task.getStatus())) {
            throw new ServiceException("状态不支持");
        }
        Map<String, Object> input = parseBatchInput(taskId);
        String idKey = resolveFormBatchIdKey(taskType);
        String itemIdKey = resolveFormBatchItemIdKey(taskType);
        List<Long> originalIds = parseIdList(input, idKey);
        int originalTotalCount = resolveResumeOriginalTotal(input, originalIds.size());
        List<Map<String, Object>> seedSuccessItems = parseHistorySuccessItems(task.getResultData());
        seedSuccessItems =
                mergeDurableFormBatchSuccessItems(taskType, taskId, userId, originalIds, seedSuccessItems, itemIdKey);
        Set<Long> successIds = collectSuccessIds(seedSuccessItems, itemIdKey);
        List<Long> remainingIds =
                originalIds.stream().filter(id -> !successIds.contains(id)).toList();
        if (remainingIds.isEmpty()) {
            throw new ServiceException("无可续生项");
        }
        List<FormGenerateResumeBillingItem> formGenerateBillingItems = List.of();
        ExtractBillingEstimate parentBilling = new ExtractBillingEstimate(BigDecimal.ZERO, null);
        if (TASK_TYPE_FORM_GENERATE_BATCH.equals(taskType)) {
            FormGenerateResumeBillingPlan billingPlan = prepareFormGenerateResumeBilling(
                    task, userId, remainingIds, extractBillingService.findLatestExtractMediaTaskId(taskId));
            formGenerateBillingItems = billingPlan.items();
            parentBilling = billingPlan.estimate();
        }
        String agentCode = Objects.toString(input.get("agentCode"), null);
        String modelCode = StrUtil.blankToDefault(Objects.toString(input.get("modelCode"), null), task.getModelCode());
        String resolution = Objects.toString(input.get("resolution"), null);
        String aspectRatio = Objects.toString(input.get("aspectRatio"), null);
        if (TASK_TYPE_FORM_IMAGE_BATCH.equals(taskType)) {
            FormImageBatchBillingPlan plan = prepareFormImageBatchBillingPlan(
                    remainingIds, userId, agentCode, modelCode, resolution, aspectRatio);
            Map<Long, FormImageValidated> byId =
                    plan.validatedList().stream().collect(Collectors.toMap(item -> item.formId, item -> item));
            for (Long formId : plan.formIds()) {
                FormImageValidated validated = byId.get(formId);
                buildFormImageMediaBillingPlan(
                        null,
                        validated.form,
                        validated.asset,
                        validated.project,
                        agentCode,
                        plan.modelCode(),
                        plan.resolution(),
                        plan.aspectRatio(),
                        userId,
                        plan.initialAssetIds().contains(validated.asset.getId()));
            }
        } else if (TASK_TYPE_FORM_CARD_IMAGE_BATCH.equals(taskType)) {
            for (Long imageId : remainingIds) {
                CardImageValidated validated = validateSingleCardImage(imageId, userId);
                buildCardImageMediaBillingPlan(null, validated, agentCode, modelCode, resolution, aspectRatio, userId);
            }
        }
        return new FormBatchResumePlan(
                task,
                java.util.Collections.unmodifiableMap(new LinkedHashMap<>(input)),
                idKey,
                itemIdKey,
                originalTotalCount,
                List.copyOf(seedSuccessItems),
                List.copyOf(remainingIds),
                parentBilling,
                List.copyOf(formGenerateBillingItems));
    }

    @Override
    public AssetExtractTaskVO resumeFormBatchTask(Long taskId, Long userId) {
        FormBatchResumePlan preparedResume = prepareFormBatchResumePlan(taskId, userId);
        RightHandExtractTask task = preparedResume.task();
        String taskType = task.getTaskType();
        if (!isFormBatchTaskType(taskType)) {
            throw new ServiceException("类型不支持");
        }
        if (!isFormBatchResumeStatus(task.getStatus())) {
            throw new ServiceException("状态不支持");
        }

        List<String> acquiredLocks = new ArrayList<>();
        String resumeItemLockToken = IdUtil.fastSimpleUUID();
        String originalStatus = task.getStatus();
        try {
            Map<String, Object> input = preparedResume.input();
            String idKey = preparedResume.idKey();
            int resumeOriginalTotalCount = preparedResume.originalTotalCount();
            List<Map<String, Object>> seedSuccessItems = preparedResume.seedSuccessItems();
            List<Long> remainingIds = preparedResume.remainingIds();

            for (Long id : remainingIds) {
                String lockKey = buildFormBatchItemLockKey(taskType, id);
                Boolean locked = redisCache
                        .redisTemplate
                        .opsForValue()
                        .setIfAbsent(
                                lockKey,
                                resumeItemLockToken,
                                resolveFormBatchLockTtlSeconds(taskType),
                                TimeUnit.SECONDS);
                if (locked == null || !locked) {
                    throw new ServiceException("任务处理中");
                }
                acquiredLocks.add(lockKey);
            }

            Map<String, Object> resumeInput = new LinkedHashMap<>(input);
            resumeInput.put(idKey, remainingIds);
            resumeInput.put("resumeOriginalTotalCount", resumeOriginalTotalCount);
            resumeInput.put("resumeSeedSuccessItems", seedSuccessItems);
            resumeInput.put("itemLockToken", resumeItemLockToken);
            String resumeInputJson;
            try {
                resumeInputJson = OBJECT_MAPPER.writeValueAsString(resumeInput);
            } catch (Exception e) {
                throw new ServiceException("提交失败，请重试");
            }

            String dispatchMode = dualModeTaskDispatcher.resolveDispatchMode();
            try {
                taskQueueService.executeWithTaskDispatchLock(taskId, () -> {
                    taskQueueService.clearCancelRequested(taskId, task.getBillingTraceId());
                    clearCancelFlag(taskId, task.getBillingTraceId());

                    ResumeBillingContext billingContext = null;
                    try {
                        ExtractBillingEstimate billingEstimate = preparedResume.parentBilling();
                        billingContext = extractBillingService.rearmBillingForResume(
                                taskId,
                                userId,
                                billingEstimate.amount(),
                                billingEstimate.snapshotJson(),
                                originalStatus,
                                new ResumeTaskMutation(
                                        false, null, true, resumeInputJson, true, resumeOriginalTotalCount),
                                dispatchMode);
                        taskQueueService.assertTaskDispatchLockHeld(taskId);
                        billingContext = extractBillingService.markResumeBillingDispatchIntent(taskId, billingContext);
                        taskQueueService.assertTaskDispatchLockHeld(taskId);
                        boolean enqueued = dualModeTaskDispatcher.dispatchNow(
                                taskId,
                                task.getProjectId(),
                                task.getEpisodeId(),
                                userId,
                                task.getModelCode(),
                                taskType,
                                buildFormBatchLocalJob(
                                        taskId,
                                        userId,
                                        resolveFormBatchLocalSpec(taskType),
                                        buildFormBatchResumeBody(taskId, userId, taskType)),
                                dispatchMode,
                                billingContext.resumeTraceId());
                        if (!enqueued) {
                            throw new ServiceException("任务提交失败");
                        }
                        return Boolean.TRUE;
                    } catch (RuntimeException submitEx) {
                        if (billingContext != null) {
                            rollbackAssetExtractResumeSubmission(taskId, userId, billingContext);
                        }
                        throw submitEx;
                    }
                });
            } catch (RuntimeException submitEx) {
                log.error("素材批量任务续生提交失败: taskId={}, taskType={}", taskId, taskType, submitEx);
                throw submitEx instanceof ServiceException ? submitEx : new ServiceException("提交失败，请重试");
            }

            log.info(
                    "素材批量任务续生提交: taskId={}, taskType={}, remaining={}, seedSuccess={}",
                    taskId,
                    taskType,
                    remainingIds.size(),
                    seedSuccessItems.size());
            return AssetExtractTaskVO.builder()
                    .taskId(taskId)
                    .status(TASK_STATUS_PENDING)
                    .totalCount(resumeOriginalTotalCount)
                    .build();
        } catch (RuntimeException e) {
            releaseLockKeys(acquiredLocks, resumeItemLockToken);
            throw e;
        }
    }

    private boolean isFormBatchTaskType(String taskType) {
        return TASK_TYPE_FORM_GENERATE_BATCH.equals(taskType)
                || TASK_TYPE_FORM_IMAGE_BATCH.equals(taskType)
                || TASK_TYPE_FORM_CARD_IMAGE_BATCH.equals(taskType);
    }

    private boolean isFormBatchResumeStatus(String status) {
        return TASK_STATUS_CANCELLED.equals(status)
                || TASK_STATUS_PARTIAL_FAILED.equals(status)
                || TASK_STATUS_FAILED.equals(status);
    }

    private String resolveFormBatchIdKey(String taskType) {
        if (TASK_TYPE_FORM_GENERATE_BATCH.equals(taskType)) {
            return "assetIds";
        }
        if (TASK_TYPE_FORM_IMAGE_BATCH.equals(taskType)) {
            return "formIds";
        }
        if (TASK_TYPE_FORM_CARD_IMAGE_BATCH.equals(taskType)) {
            return "imageIds";
        }
        throw new ServiceException("类型不支持");
    }

    private String resolveFormBatchItemIdKey(String taskType) {
        if (TASK_TYPE_FORM_GENERATE_BATCH.equals(taskType)) {
            return "assetId";
        }
        if (TASK_TYPE_FORM_IMAGE_BATCH.equals(taskType)) {
            return "formId";
        }
        if (TASK_TYPE_FORM_CARD_IMAGE_BATCH.equals(taskType)) {
            return "sourceImageId";
        }
        throw new ServiceException("类型不支持");
    }

    private String buildFormBatchItemLockKey(String taskType, Long id) {
        if (TASK_TYPE_FORM_GENERATE_BATCH.equals(taskType)) {
            return buildFormGenerateLockKey(id);
        }
        if (TASK_TYPE_FORM_IMAGE_BATCH.equals(taskType)) {
            return buildFormImageLockKey(id);
        }
        if (TASK_TYPE_FORM_CARD_IMAGE_BATCH.equals(taskType)) {
            return buildFormCardImageLockKey(id);
        }
        throw new ServiceException("类型不支持");
    }

    private long resolveFormBatchLockTtlSeconds(String taskType) {
        if (TASK_TYPE_FORM_GENERATE_BATCH.equals(taskType)) {
            return 900L;
        }
        if (TASK_TYPE_FORM_IMAGE_BATCH.equals(taskType)) {
            return 300L;
        }
        if (TASK_TYPE_FORM_CARD_IMAGE_BATCH.equals(taskType)) {
            return 1800L;
        }
        return 300L;
    }

    private cn.tolim.righthand.application.core.rps.queue.BatchTaskLocalOrchestrator.Spec resolveFormBatchLocalSpec(
            String taskType) {
        if (TASK_TYPE_FORM_GENERATE_BATCH.equals(taskType)) {
            return LOCAL_SPEC_FORM_GENERATE;
        }
        if (TASK_TYPE_FORM_IMAGE_BATCH.equals(taskType)) {
            return LOCAL_SPEC_FORM_IMAGE;
        }
        if (TASK_TYPE_FORM_CARD_IMAGE_BATCH.equals(taskType)) {
            return LOCAL_SPEC_FORM_CARD;
        }
        throw new ServiceException("类型不支持");
    }

    private java.util.function.Supplier<String> buildFormBatchResumeBody(Long taskId, Long userId, String taskType) {
        if (TASK_TYPE_FORM_GENERATE_BATCH.equals(taskType)) {
            return () -> doFormGenerateBatch(taskId, userId, taskQueueService.currentLocalDispatchToken(taskId));
        }
        if (TASK_TYPE_FORM_IMAGE_BATCH.equals(taskType)) {
            return () -> doFormImageBatch(taskId, userId, taskQueueService.currentLocalDispatchToken(taskId));
        }
        if (TASK_TYPE_FORM_CARD_IMAGE_BATCH.equals(taskType)) {
            return () -> doFormCardImageBatch(taskId, userId, taskQueueService.currentLocalDispatchToken(taskId));
        }
        throw new ServiceException("类型不支持");
    }

    private String resolveItemLockToken(Map<String, Object> input) {
        Object token = input == null ? null : input.get("itemLockToken");
        return token == null ? null : String.valueOf(token);
    }

    @SuppressWarnings("unchecked")
    private void releaseTaskOwnedItemLock(RightHandExtractTask task, String lockKey) {
        String itemLockToken = null;
        try {
            if (task != null && StrUtil.isNotBlank(task.getInputSnapshot())) {
                Map<String, Object> input = OBJECT_MAPPER.readValue(task.getInputSnapshot(), Map.class);
                itemLockToken = resolveItemLockToken(input);
            }
        } catch (Exception parseEx) {
            log.warn(
                    "解析任务持锁令牌失败，等待TTL自然过期: taskId={}, lockKey={}",
                    task == null ? null : task.getId(),
                    lockKey,
                    parseEx);
            return;
        }
        releaseBatchItemLock(task == null ? null : task.getId(), lockKey, itemLockToken);
    }

    private void releaseBatchItemLock(Long taskId, String lockKey, String itemLockToken) {
        if (StrUtil.isBlank(itemLockToken)) {
            log.warn("批量项锁缺少持锁令牌，等待TTL自然过期: taskId={}, lockKey={}", taskId, lockKey);
            return;
        }
        casDeleteExtractLockIfMatch(lockKey, itemLockToken);
    }

    private void releaseLockKeys(List<String> lockKeys, String itemLockToken) {
        for (String key : lockKeys) {
            try {
                casDeleteExtractLockIfMatch(key, itemLockToken);
            } catch (Exception releaseEx) {
                log.warn("续生回滚项锁释放异常: lockKey={}", key, releaseEx);
            }
        }
    }

    private record FormGenerateResumeBillingPlan(
            ExtractBillingEstimate estimate, List<FormGenerateResumeBillingItem> items) {}

    private FormGenerateResumeBillingPlan prepareFormGenerateResumeBilling(
            RightHandExtractTask task, Long userId, List<Long> remainingAssetIds, long usageStartMediaTaskId) {
        BigDecimal totalFrozen = BigDecimal.ZERO;
        List<Map<String, Object>> itemSnapshots = new ArrayList<>();
        List<FormGenerateResumeBillingItem> items = new ArrayList<>();
        String modelCode = task.getModelCode();
        AiModelConfigVo modelConfig = aiModelConfigService.selectByModelCode(modelCode);
        if (modelConfig == null) {
            throw new ServiceException("模型不存在");
        }
        for (Long assetId : remainingAssetIds) {
            FormGenerateValidated validated = validateSingleFormGenerate(assetId, userId);
            BillingCalcResult itemCalc = estimateFormGenerateCost(task.getId(), validated.asset, modelCode);
            items.add(new FormGenerateResumeBillingItem(modelConfig, itemCalc));
            if (Objects.nonNull(itemCalc) && Objects.nonNull(itemCalc.getAmount())) {
                totalFrozen = totalFrozen.add(itemCalc.getAmount());
            }
            if (Objects.nonNull(itemCalc) && Objects.nonNull(itemCalc.getSnapshot())) {
                Map<String, Object> snap = new LinkedHashMap<>();
                snap.put("assetId", assetId);
                snap.put("snapshot", itemCalc.getSnapshot());
                itemSnapshots.add(snap);
            }
        }
        Map<String, Object> batchSnap = new LinkedHashMap<>();
        batchSnap.put("batchType", TASK_TYPE_FORM_GENERATE_BATCH);
        batchSnap.put("items", itemSnapshots);
        batchSnap.put("usageStartMediaTaskId", Math.max(0L, usageStartMediaTaskId));
        return new FormGenerateResumeBillingPlan(
                new ExtractBillingEstimate(totalFrozen, JSONUtil.toJsonStr(batchSnap)), List.copyOf(items));
    }

    private static class FormGenerateValidated {
        Long assetId;
        RightHandRolePropScene asset;
        String modelCode;
    }

    private RightHandAgent assertAgentForFormBatch(String agentCode, List<FormGenerateValidated> validatedList) {
        String batchType = null;
        for (FormGenerateValidated v : validatedList) {
            String type = v.asset.getAssetType();
            if (StrUtil.isBlank(type)) {
                log.error("批量形态生成失败：资产类型为空, assetId={}", v.assetId);
                throw new ServiceException("资产类型不能为空");
            }
            if (batchType == null) {
                batchType = type;
            } else if (!Objects.equals(batchType, type)) {
                log.error("批量形态生成失败：批内资产类型不一致, expected={}, got={}, assetId={}", batchType, type, v.assetId);
                throw new ServiceException("类型不一致");
            }
        }
        if (StrUtil.isBlank(agentCode)) {
            log.error("form/generate 形态生成参数校验失败：agentCode 为空, assetType={}", batchType);
            throw new ServiceException("智能体编码不能为空");
        }
        String expectedBizCategory;
        if (Objects.equals(ASSET_TYPE_CHARACTER, batchType)) {
            expectedBizCategory = BIZ_CATEGORY_MAIN_CHARACTER_FORM;
        } else if (Objects.equals(ASSET_TYPE_SCENE, batchType)) {
            expectedBizCategory = "main_scene_form";
        } else if (Objects.equals(ASSET_TYPE_PROP, batchType)) {
            expectedBizCategory = "main_prop_form";
        } else {
            log.error("批量形态生成失败：未知资产类型 {}", batchType);
            throw new ServiceException("类型不支持");
        }
        return rightHandAgentService.getByAgentCodeAndAssertBizCategory(agentCode, expectedBizCategory);
    }

    private FormGenerateValidated validateSingleFormGenerate(Long assetId, Long userId) {
        RightHandRolePropScene asset = rpsService.getById(assetId);
        if (Objects.isNull(asset) || !Objects.equals(DEL_FLAG_NORMAL, asset.getDelFlag())) {
            log.info("形态生成失败，资产不存在: assetId={}", assetId);
            throw new ServiceException("资产不存在");
        }
        if (!Objects.equals(userId, asset.getUserId())) {
            log.info("形态生成失败，资产不属于当前用户: assetId={}, userId={}", assetId, userId);
            throw new ServiceException("资产不存在");
        }

        requireProjectStyle(validateProject(asset.getProjectId(), userId));

        FormGenerateValidated v = new FormGenerateValidated();
        v.assetId = assetId;
        v.asset = asset;
        v.modelCode = null;
        return v;
    }

    private String buildFormGenerateLockKey(Long assetId) {
        return FORM_LOCK_PREFIX + TASK_TYPE_FORM_GENERATE + ":" + assetId;
    }

    private AssetExtractTaskVO submitSingleFormGenerateTask(
            FormGenerateValidated v, Long userId, String formLockKey, String itemLockToken) {
        Long assetId = v.assetId;
        RightHandRolePropScene asset = v.asset;
        String modelCode = v.modelCode;

        RightHandExtractTask task = null;
        boolean billingPrepared = false;
        try {
            task = new RightHandExtractTask();
            task.setProjectId(asset.getProjectId());
            task.setEpisodeId(asset.getEpisodeId());
            task.setUserId(userId);
            task.setTaskType(TASK_TYPE_FORM_GENERATE);
            task.setModelCode(modelCode);
            try {
                task.setInputSnapshot(OBJECT_MAPPER.writeValueAsString(
                        Map.of("assetId", assetId, "assetType", asset.getAssetType(), "itemLockToken", itemLockToken)));
            } catch (Exception e) {
                task.setInputSnapshot("{\"assetId\":" + assetId + ",\"itemLockToken\":\"" + itemLockToken + "\"}");
            }
            task.setStatus(TASK_STATUS_PENDING);
            task.setTotalCount(0);
            task.setDelFlag(DEL_FLAG_NORMAL);
            task.setCreateTime(DateUtils.getNowDate());
            task.setCreateBy(String.valueOf(userId));
            extractTaskService.save(task);

            BillingCalcResult calcResult = estimateFormGenerateCost(task.getId(), asset, modelCode);
            String snapshotJson = null;
            if (calcResult.getSnapshot() != null) {
                snapshotJson = JSONUtil.toJsonStr(calcResult.getSnapshot());
            }
            extractBillingService.prepareBilling(task.getId(), userId, calcResult.getAmount(), snapshotJson);
            billingPrepared = true;
            log.info(
                    "形态生成任务预冻结成功: taskId={}, userId={}, assetId={}, amount={}",
                    task.getId(),
                    userId,
                    assetId,
                    calcResult.getAmount());

            Long taskId = task.getId();
            Runnable formGenJob = () -> {
                String dispatchToken = taskQueueService.currentLocalDispatchToken(taskId);
                if (StrUtil.isBlank(dispatchToken)) {
                    log.error("形态生成LOCAL任务缺少派发周期令牌，拒绝执行: taskId={}", taskId);
                    return;
                }
                try {
                    String billingTraceId = requireCurrentBillingTrace(taskId, dispatchToken);
                    if (!Objects.equals(dispatchToken, billingTraceId)
                            || !updateTaskStatus(
                                    taskId, TASK_STATUS_PROCESSING, null, TASK_STATUS_PENDING, dispatchToken)) {
                        log.warn("形态生成任务周期已变化, 跳过: taskId={}", taskId);
                        return;
                    }
                    markTaskProcessing(taskId);
                    sseManager.sendStepProgress(taskId, "form_generate", 10, "form_gen", "正在生成形态描述...", 1, 1);

                    RightHandRolePropScene reloadedAsset = rpsService.getById(assetId);
                    if (Objects.isNull(reloadedAsset) || !Objects.equals(DEL_FLAG_NORMAL, reloadedAsset.getDelFlag())) {
                        log.info("形态生成失败，资产已不存在: assetId={}", assetId);
                        throw new ServiceException("资产不存在");
                    }
                    if (!Objects.equals(userId, reloadedAsset.getUserId())) {
                        log.info(
                                "形态生成失败，资产归属已变更: assetId={}, expectedUser={}, actualUser={}",
                                assetId,
                                userId,
                                reloadedAsset.getUserId());
                        throw new ServiceException("资产不存在");
                    }
                    String assetType = reloadedAsset.getAssetType();
                    String assetName = reloadedAsset.getName();
                    List<RightHandRolePropSceneForm> newForms;
                    if (Objects.equals(ASSET_TYPE_CHARACTER, assetType)) {
                        newForms = generateCharacterForms(reloadedAsset, modelCode, userId, taskId, dispatchToken);
                    } else if (Objects.equals(ASSET_TYPE_SCENE, assetType)) {
                        RightHandRolePropSceneForm form =
                                generateSceneForm(reloadedAsset, modelCode, userId, taskId, dispatchToken);
                        newForms = List.of(form);
                    } else if (Objects.equals(ASSET_TYPE_PROP, assetType)) {
                        RightHandRolePropSceneForm form =
                                generatePropForm(reloadedAsset, modelCode, userId, taskId, dispatchToken);
                        newForms = List.of(form);
                    } else {
                        log.info("形态生成失败，不支持的资产类型: assetType={}", assetType);
                        throw new ServiceException("类型不支持");
                    }

                    RpsAssetVO resultVo = buildAssetVO(reloadedAsset, newForms);
                    String resultJson = OBJECT_MAPPER.writeValueAsString(resultVo);
                    if (!updateTaskSuccess(taskId, dispatchToken, newForms.size(), resultJson)) {
                        log.info("形态生成成功收口跳过，周期已变化: taskId={}", taskId);
                        return;
                    }

                    try {
                        boolean billingClosed = settleFormGenerateUsage(taskId, userId, dispatchToken);
                        if (billingClosed) {
                            log.info("形态生成真实用量结算成功: taskId={}, userId={}, assetId={}", taskId, userId, assetId);
                        } else {
                            log.warn("形态生成用量尚未收敛，保留冻结等待补偿: taskId={}", taskId);
                        }
                    } catch (Exception billingEx) {
                        log.error("形态生成任务结算失败（不影响业务结果）, taskId={}", taskId, billingEx);
                    }

                    String formDesc = newForms.stream()
                            .map(f -> StrUtil.isNotBlank(f.getChangeReason()) ? f.getChangeReason() : "形态")
                            .collect(Collectors.joining("、"));
                    sseManager.sendStepProgress(
                            taskId,
                            "form_generate",
                            95,
                            "form_gen_done",
                            assetName + " 生成" + newForms.size() + "个形态: " + formDesc,
                            1,
                            1);

                    sseManager.sendComplete(taskId, resultVo);

                    log.info("形态生成任务完成: taskId={}, assetId={}, assetType={}", taskId, assetId, assetType);
                } catch (TextTaskExecutionRejectedException e) {
                    throw e;
                } catch (Exception e) {
                    log.error("形态生成任务失败: taskId={}, assetId={}", taskId, assetId, e);
                    cn.tolim.righthand.application.core.common.error.TaskErrorResult formErrorResult =
                            cn.tolim.righthand.application.core.common.error.ErrorNormalizer.normalize(e);
                    if (!updateTaskFailed(taskId, dispatchToken, formErrorResult)) {
                        log.info("形态生成失败收口跳过，周期已变化: taskId={}", taskId);
                        return;
                    }
                    try {
                        boolean billingClosed = extractBillingService.settleOrRefundAfterExecutionFailure(
                                taskId, userId, dispatchToken);
                        if (!billingClosed) {
                            log.warn("形态生成失败计费尚未收敛，保留冻结等待补偿: taskId={}", taskId);
                        }
                    } catch (Exception billingEx) {
                        log.error("形态生成失败计费收口异常，保留冻结等待补偿: taskId={}", taskId, billingEx);
                    }
                    sseManager.sendError(taskId, formErrorResult);
                } finally {
                    casDeleteExtractLockIfMatch(formLockKey, itemLockToken);
                    try {
                        releaseTaskSlots(taskId, dispatchToken);
                    } catch (Exception ignore) {
                    }
                }
            };
            boolean formGenEnqueued = taskQueueService.submitLocalTask(
                    taskId,
                    asset.getProjectId(),
                    asset.getEpisodeId(),
                    userId,
                    modelCode,
                    TASK_TYPE_FORM_GENERATE,
                    formGenJob);
            if (!formGenEnqueued) {
                log.error("形态生成任务入队失败: taskId={}, assetId={}", taskId, assetId);
                RightHandExtractTask current = extractTaskService.selectRightHandExtractTaskById(taskId);
                String expectedTraceId = current == null ? null : current.getBillingTraceId();
                if (StrUtil.isNotBlank(expectedTraceId)) {
                    updateTaskFailed(taskId, expectedTraceId, "提交失败");
                } else {
                    updateTaskFailed(taskId, null, "提交失败");
                }
                try {
                    extractBillingService.refundBilling(taskId, userId, expectedTraceId);
                } catch (Exception refundEx) {
                    log.error("形态生成任务入队失败退款异常，等待补偿收口: taskId={}, traceId={}", taskId, expectedTraceId, refundEx);
                }
                casDeleteExtractLockIfMatch(formLockKey, itemLockToken);
                throw new ServiceException("提交失败，请重试");
            }

            return AssetExtractTaskVO.builder()
                    .taskId(taskId)
                    .status(TASK_STATUS_PENDING)
                    .build();
        } catch (RuntimeException e) {
            log.error("形态生成任务创建阶段异常: assetId={}, userId={}", assetId, userId, e);
            if (task != null && task.getId() != null) {
                RightHandExtractTask current = extractTaskService.selectRightHandExtractTaskById(task.getId());
                String expectedTraceId = current == null ? null : current.getBillingTraceId();
                if (StrUtil.isNotBlank(expectedTraceId)) {
                    updateTaskFailed(task.getId(), expectedTraceId, "提交失败");
                } else {
                    updateTaskFailed(task.getId(), null, "提交失败");
                }
                if (billingPrepared) {
                    try {
                        extractBillingService.refundBilling(task.getId(), userId, expectedTraceId);
                        log.info("形态生成任务异常退款成功: taskId={}, userId={}, assetId={}", task.getId(), userId, assetId);
                    } catch (Exception refundEx) {
                        log.error("形态生成任务异常退款失败, taskId={}", task.getId(), refundEx);
                    }
                }
            }
            throw new ServiceException("提交失败，请重试");
        }
    }

    private List<RightHandRolePropSceneForm> generateCharacterForms(
            RightHandRolePropScene asset, String modelCode, Long userId, Long parentTaskId, String expectedTraceId) {
        String profileData = asset.getProfileData();
        if (StrUtil.isBlank(profileData)) {
            log.info("角色形态生成失败，档案数据为空: assetId={}", asset.getId());
            throw new ServiceException("档案数据为空");
        }

        String visualPromptTemplate = helper.loadPromptByName(PROMPT_NAME_VISUAL_STYLIST);
        Map<String, String> userInputs = buildVisualStylistInputs(asset);
        String characterInput = userInputs.get("character_profiles");
        String visualDescription = batchParentSubmissionGuard.executeManagedTask(
                parentTaskId,
                expectedTraceId,
                () -> helper.callLlmRawWithInputs(
                        visualPromptTemplate,
                        userInputs,
                        modelCode,
                        parentTaskId,
                        userId,
                        characterInput,
                        "extract",
                        "stage=form_character,item=" + asset.getId(),
                        raw -> isValidCharacterFormOutput(raw, asset),
                        expectedTraceId,
                        BIZ_CATEGORY_MAIN_CHARACTER_FORM),
                TextTaskExecutionRejectedException::new);

        String formatError = characterFormOutputError(visualDescription, asset);
        if (Objects.nonNull(formatError)) {
            log.warn("角色形态输出校验失败: assetId={}, reason={}", asset.getId(), formatError);
            throw TaskErrorPresentation.fromCode(TaskErrorCode.RESULT_FORMAT_INVALID, formatError);
        }

        return transactionTemplate.execute(status -> {
            extractBillingService.assertTextTaskBusinessCommit(parentTaskId, userId, expectedTraceId);
            List<RightHandRolePropSceneForm> forms = parseVisualDescriptions(visualDescription, asset, userId);
            if (CollectionUtil.isNotEmpty(forms)) {
                return forms;
            }
            log.warn("角色形态输出未产生有效形态: assetId={}", asset.getId());
            throw TaskErrorPresentation.fromCode(TaskErrorCode.RESULT_FORMAT_INVALID, "形态描述缺失");
        });
    }

    private boolean isValidCharacterFormOutput(String raw, RightHandRolePropScene asset) {
        return Objects.isNull(characterFormOutputError(raw, asset));
    }

    private String characterFormOutputError(String raw, RightHandRolePropScene asset) {
        if (StrUtil.isBlank(raw) || Objects.isNull(asset)) {
            return "角色形态格式错误";
        }
        try {
            JsonNode root = helper.parseAiResponse(raw);
            JsonNode characters = root.get("characters");
            if (Objects.isNull(characters) || !characters.isArray() || characters.isEmpty()) {
                return "角色形态格式错误";
            }
            JsonNode appearances = characters.get(0).get("appearances");
            if (Objects.isNull(appearances) || !appearances.isArray() || appearances.isEmpty()) {
                return "形态描述缺失";
            }

            Set<Integer> expectedIds = new LinkedHashSet<>();
            buildExpectedAppearancesNode(asset)
                    .forEach(node -> expectedIds.add(node.path("id").asInt()));
            Set<Integer> actualIds = new LinkedHashSet<>();
            for (JsonNode appearance : appearances) {
                if (!appearance.isObject()) {
                    return "角色形态格式错误";
                }
                JsonNode idNode = appearance.get("id");
                if (Objects.isNull(idNode)
                        || !idNode.isIntegralNumber()
                        || !idNode.canConvertToInt()
                        || !actualIds.add(idNode.asInt())) {
                    return "形态编号无效或重复";
                }
                JsonNode descriptions = appearance.get("descriptions");
                boolean validDescription = Objects.nonNull(descriptions)
                        && ((descriptions.isTextual() && StrUtil.isNotBlank(descriptions.asText()))
                                || (descriptions.isArray()
                                        && !descriptions.isEmpty()
                                        && descriptions.get(0).isTextual()
                                        && StrUtil.isNotBlank(
                                                descriptions.get(0).asText())));
                if (!validDescription) {
                    return "形态描述缺失";
                }
            }
            return actualIds.equals(expectedIds) ? null : "形态编号不一致";
        } catch (Exception ignored) {
            return "角色形态格式错误";
        }
    }

    private Map<String, String> buildVisualStylistInputs(RightHandRolePropScene asset) {
        RightHandComicProject project = projectService.selectRightHandComicProjectById(asset.getProjectId());
        if (Objects.isNull(project)) {
            log.info("角色形态生成失败，项目不存在: assetId={}, projectId={}", asset.getId(), asset.getProjectId());
            throw new ServiceException("项目不存在");
        }

        Map<String, String> userInputs = new LinkedHashMap<>();
        userInputs.put("character_profiles", buildVisualStylistInputV2(asset));
        userInputs.put("art_style_prompt", projectStyleSnapshotService.resolveCharacterPrompt(project));
        return userInputs;
    }

    private String buildVisualStylistInputV2(RightHandRolePropScene asset) {
        com.fasterxml.jackson.databind.node.ObjectNode root = OBJECT_MAPPER.createObjectNode();
        root.put("name", asset.getName());
        appendTextField(root, "introduction", asset.getIntroduction());
        appendTextField(root, "gender", asset.getGender());
        appendTextField(root, "age_range", formatAgeRangeForStylist(asset.getAgeRange()));
        appendTextField(root, "role_level", asset.getRoleLevel());

        List<String> aliases = parseAliasesName(asset.getAliasesName());
        if (CollectionUtil.isNotEmpty(aliases)) {
            root.set("aliases", OBJECT_MAPPER.valueToTree(aliases));
        }

        mergeProfileData(root, asset);

        root.set("expected_appearances", buildExpectedAppearancesNode(asset));

        return root.toString();
    }

    private void mergeProfileData(com.fasterxml.jackson.databind.node.ObjectNode root, RightHandRolePropScene asset) {
        String profileData = asset.getProfileData();
        if (StrUtil.isBlank(profileData)) {
            return;
        }
        try {
            JsonNode parsed = OBJECT_MAPPER.readTree(profileData);
            if (!(parsed instanceof com.fasterxml.jackson.databind.node.ObjectNode profileObj)) {
                log.warn("profileData 非对象结构，跳过扩展字段合并: assetId={}", asset.getId());
                return;
            }
            java.util.Iterator<java.util.Map.Entry<String, JsonNode>> it = profileObj.fields();
            while (it.hasNext()) {
                java.util.Map.Entry<String, JsonNode> entry = it.next();
                String key = entry.getKey();
                if (root.has(key)) {
                    continue;
                }
                JsonNode value = entry.getValue();
                if (Objects.isNull(value) || value.isNull()) {
                    continue;
                }
                if (value.isTextual() && StrUtil.isBlank(value.asText(""))) {
                    continue;
                }
                root.set(key, value);
            }
        } catch (Exception e) {
            log.warn("profileData 解析失败，仅输出主表字段: assetId={}, err={}", asset.getId(), e.getMessage());
        }
    }

    private com.fasterxml.jackson.databind.node.ArrayNode buildExpectedAppearancesNode(RightHandRolePropScene asset) {
        String expectedAppearances = asset.getExpectedAppearances();
        if (StrUtil.isBlank(expectedAppearances)) {
            com.fasterxml.jackson.databind.node.ArrayNode arr = OBJECT_MAPPER.createArrayNode();
            arr.add(buildAppearanceNode(0, "初始形象", "初始形象"));
            return arr;
        }
        try {
            JsonNode parsed = OBJECT_MAPPER.readTree(expectedAppearances);
            if (!parsed.isArray() || parsed.isEmpty()) {
                com.fasterxml.jackson.databind.node.ArrayNode arr = OBJECT_MAPPER.createArrayNode();
                arr.add(buildAppearanceNode(0, "初始形象", "初始形象"));
                return arr;
            }

            boolean hasZero = false;
            boolean hasOne = false;
            for (JsonNode it : parsed) {
                if (Objects.isNull(it) || !it.isObject()) {
                    continue;
                }
                JsonNode idNode = it.get("id");
                if (Objects.nonNull(idNode) && idNode.canConvertToInt()) {
                    int v = idNode.asInt();
                    if (v == 0) {
                        hasZero = true;
                    }
                    if (v == 1) {
                        hasOne = true;
                    }
                }
            }
            boolean shiftDown = !hasZero && hasOne;

            com.fasterxml.jackson.databind.node.ArrayNode out = OBJECT_MAPPER.createArrayNode();
            for (JsonNode it : parsed) {
                if (Objects.isNull(it) || !it.isObject()) {
                    continue;
                }
                JsonNode idNode = it.get("id");
                if (Objects.isNull(idNode) || !idNode.canConvertToInt()) {
                    continue;
                }
                int rawId = idNode.asInt();
                int normalizedId = shiftDown ? Math.max(rawId - 1, 0) : rawId;
                String name =
                        sanitizeFormLabel(it.hasNonNull("name") ? it.get("name").asText("") : "");
                String changeReason = sanitizeFormLabel(
                        it.hasNonNull("change_reason") ? it.get("change_reason").asText("") : "");
                if (normalizedId == 0) {
                    changeReason = "初始形象";
                } else if (StrUtil.isBlank(changeReason)) {
                    changeReason = "形象变化";
                }
                if (StrUtil.isBlank(name)) {
                    name = changeReason;
                }
                out.add(buildAppearanceNode(normalizedId, name, changeReason));
            }
            if (out.isEmpty()) {
                out.add(buildAppearanceNode(0, "初始形象", "初始形象"));
            }
            return out;
        } catch (Exception e) {
            log.warn("expected_appearances 解析失败，使用兜底主形象: assetId={}, err={}", asset.getId(), e.getMessage());
            com.fasterxml.jackson.databind.node.ArrayNode arr = OBJECT_MAPPER.createArrayNode();
            arr.add(buildAppearanceNode(0, "初始形象", "初始形象"));
            return arr;
        }
    }

    private com.fasterxml.jackson.databind.node.ObjectNode buildAppearanceNode(
            int id, String name, String changeReason) {
        com.fasterxml.jackson.databind.node.ObjectNode node = OBJECT_MAPPER.createObjectNode();
        node.put("id", id);
        node.put("name", StrUtil.blankToDefault(name, ""));
        node.put("change_reason", StrUtil.blankToDefault(changeReason, "初始形象"));
        return node;
    }

    private void appendTextField(com.fasterxml.jackson.databind.node.ObjectNode root, String key, String value) {
        if (StrUtil.isBlank(value)) {
            return;
        }
        root.put(key, value);
    }

    private String formatAgeRangeForStylist(String ageRange) {
        if (StrUtil.isBlank(ageRange)) {
            return null;
        }
        String trimmed = ageRange.trim();
        if (trimmed.matches("\\d+")) {
            int age = Integer.parseInt(trimmed);
            return age > 0 ? age + "岁左右" : null;
        }
        return trimmed;
    }

    private List<String> parseAliasesName(String aliasesName) {
        if (StrUtil.isBlank(aliasesName)) {
            return java.util.Collections.emptyList();
        }
        Set<String> seen = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        List<String> out = new java.util.ArrayList<>();
        for (String token : aliasesName.split("[,，]")) {
            String t = token.trim();
            if (StrUtil.isNotBlank(t) && seen.add(t)) {
                out.add(t);
            }
        }
        return out;
    }

    private List<RightHandRolePropSceneForm> parseVisualDescriptions(
            String rawText, RightHandRolePropScene asset, Long userId) {
        try {
            JsonNode root = helper.parseAiResponse(rawText);
            JsonNode characters = root.get("characters");
            if (Objects.isNull(characters) || !characters.isArray() || characters.isEmpty()) {
                return null;
            }

            JsonNode character = characters.get(0);
            JsonNode appearances = character.get("appearances");
            if (Objects.isNull(appearances) || !appearances.isArray() || appearances.isEmpty()) {
                return null;
            }

            Map<String, RightHandRolePropSceneForm> existingByReason = loadExistingFormsByChangeReason(asset.getId());

            List<RightHandRolePropSceneForm> resultForms = new ArrayList<>();
            int appearanceIdx = 0;
            for (JsonNode appearance : appearances) {
                JsonNode appearanceIdNode = appearance.get("id");
                int appearanceId = (Objects.nonNull(appearanceIdNode) && appearanceIdNode.canConvertToInt())
                        ? appearanceIdNode.asInt()
                        : appearanceIdx;

                String appearanceName = sanitizeFormLabel(helper.getJsonText(appearance, "name"));
                String changeReason = sanitizeFormLabel(helper.getJsonText(appearance, "change_reason"));
                if (appearanceId == 0) {
                    changeReason = INITIAL_FORM_CHANGE_REASON;
                } else if (StrUtil.isBlank(changeReason)) {
                    changeReason = "变体形象";
                }
                if (StrUtil.isBlank(appearanceName)) {
                    appearanceName = changeReason;
                }

                JsonNode descriptionsNode = appearance.get("descriptions");
                String descriptions = "";
                if (Objects.nonNull(descriptionsNode) && descriptionsNode.isTextual()) {
                    descriptions = descriptionsNode.asText("").trim();
                } else if (Objects.nonNull(descriptionsNode)
                        && descriptionsNode.isArray()
                        && !descriptionsNode.isEmpty()) {
                    descriptions = descriptionsNode.get(0).asText("").trim();
                }
                if (StrUtil.isBlank(descriptions)) {
                    descriptions = appearance.toString();
                }
                if (StrUtil.isBlank(descriptions)) {
                    continue;
                }

                String structuredPromptText =
                        buildStructuredCharacterPromptText(asset, changeReason, appearanceId, descriptions);

                RightHandRolePropSceneForm hit = existingByReason.get(changeReason);
                if (Objects.nonNull(hit)) {
                    hit.setPromptText(structuredPromptText);
                    hit.setVisualDescStatus(VISUAL_DESC_STATUS_COMPLETED);
                    hit.setChangeReason(changeReason);
                    if (Objects.equals("auto", hit.getCreateSource())) {
                        String healedName = StrUtil.isNotBlank(appearanceName)
                                ? asset.getName() + "_" + appearanceName
                                : asset.getName();
                        hit.setName(healedName);
                    }
                    hit.setUpdateTime(DateUtils.getNowDate());
                    hit.setUpdateBy(String.valueOf(userId));
                    updateOwnedPromptForm(hit, asset, userId);
                    resultForms.add(hit);
                } else {
                    RightHandRolePropSceneForm fresh =
                            buildFormRecord(asset, appearanceName, changeReason, structuredPromptText, userId);
                    if (!rpsFormService.save(fresh) || Objects.isNull(fresh.getId())) {
                        throw new ServiceException("形态保存失败");
                    }
                    resultForms.add(fresh);
                }
                appearanceIdx++;
            }

            return resultForms.isEmpty() ? null : resultForms;
        } catch (Exception e) {
            if (e instanceof ServiceException serviceException) {
                throw serviceException;
            }
            log.warn("视觉描述JSON解析异常: assetId={}", asset.getId(), e);
            return null;
        }
    }

    private RightHandRolePropSceneForm buildFormRecord(
            RightHandRolePropScene asset, String appearanceName, String changeReason, String promptText, Long userId) {
        RightHandRolePropSceneForm form = new RightHandRolePropSceneForm();
        form.setAssetId(asset.getId());
        form.setProjectId(asset.getProjectId());
        form.setEpisodeId(asset.getEpisodeId());
        form.setUserId(userId);
        String composedName =
                StrUtil.isNotBlank(appearanceName) ? asset.getName() + "_" + appearanceName : asset.getName();
        form.setName(composedName);
        form.setChangeReason(changeReason);
        form.setPromptText(promptText);
        form.setCreateSource("auto");
        form.setVisualDescStatus(VISUAL_DESC_STATUS_COMPLETED);
        form.setDelFlag(DEL_FLAG_NORMAL);
        form.setCreateTime(DateUtils.getNowDate());
        form.setCreateBy(String.valueOf(userId));
        return form;
    }

    private Map<String, RightHandRolePropSceneForm> loadExistingFormsByChangeReason(Long assetId) {
        com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<RightHandRolePropSceneForm> q =
                Wrappers.lambdaQuery();
        q.eq(RightHandRolePropSceneForm::getAssetId, assetId);
        q.eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL);
        q.orderByAsc(RightHandRolePropSceneForm::getCreateTime);
        List<RightHandRolePropSceneForm> existing = rpsFormService.list(q);
        Map<String, RightHandRolePropSceneForm> map = new java.util.HashMap<>();
        if (CollectionUtil.isNotEmpty(existing)) {
            for (RightHandRolePropSceneForm f : existing) {
                String key = sanitizeFormLabel(StrUtil.blankToDefault(f.getChangeReason(), ""));
                if (StrUtil.isNotBlank(key)) {
                    map.putIfAbsent(key, f);
                }
            }
        }
        return map;
    }

    private String buildStructuredCharacterPromptText(
            RightHandRolePropScene asset, String changeReason, int appearanceId, String descriptions) {
        try {
            com.fasterxml.jackson.databind.node.ObjectNode root = OBJECT_MAPPER.createObjectNode();
            root.put("assetType", ASSET_TYPE_CHARACTER);
            root.put("promptVersion", "v2");
            if (Objects.nonNull(asset)) {
                root.put("name", StrUtil.blankToDefault(asset.getName(), ""));
            }
            root.put("appearanceId", appearanceId);
            root.put("changeReason", StrUtil.blankToDefault(changeReason, ""));
            root.put("descriptions", StrUtil.blankToDefault(descriptions, ""));
            return OBJECT_MAPPER.writeValueAsString(root);
        } catch (Exception e) {
            log.warn(
                    "规范化角色 prompt_text 序列化失败，回退为纯文本: assetId={}, err={}",
                    Objects.nonNull(asset) ? asset.getId() : null,
                    e.getMessage());
            return StrUtil.blankToDefault(descriptions, "");
        }
    }

    private com.fasterxml.jackson.databind.node.ArrayNode parseAvailableSlotsToArray(String availableSlotsJson) {
        if (StrUtil.isNotBlank(availableSlotsJson)) {
            try {
                com.fasterxml.jackson.databind.JsonNode parsed = OBJECT_MAPPER.readTree(availableSlotsJson.trim());
                if (parsed.isArray()) {
                    return (com.fasterxml.jackson.databind.node.ArrayNode) parsed;
                }
            } catch (Exception e) {
                log.warn("解析 available_slots 为数组失败，降级为空数组: err={}", e.getMessage());
            }
        }
        return OBJECT_MAPPER.createArrayNode();
    }

    private RightHandRolePropSceneForm generateSceneForm(
            RightHandRolePropScene asset, String modelCode, Long userId, Long parentTaskId, String expectedTraceId) {
        String introduction = asset.getIntroduction();
        if (StrUtil.isBlank(introduction)) {
            log.info("场景 fallback LLM: assetId={}，introduction 为空", asset.getId());
            return generateScenePropForm(asset, modelCode, userId, parentTaskId, expectedTraceId);
        }

        log.info("场景四视图生成: assetId={}, introduction长度={}", asset.getId(), introduction.length());
        String sceneStyleTemplate = helper.loadPromptByName("right_hand_scene_stylist");
        Map<String, String> sceneStyleInputs = collectSceneStylistInputs(asset);
        String digest = buildSceneStylistTaskDigest(asset);
        String llmOutput = batchParentSubmissionGuard.executeManagedTask(
                parentTaskId,
                expectedTraceId,
                () -> helper.callLlmRawWithInputs(
                        sceneStyleTemplate,
                        sceneStyleInputs,
                        modelCode,
                        parentTaskId,
                        userId,
                        digest,
                        "extract",
                        "stage=form_scene,item=" + asset.getId(),
                        this::isValidStylistReplay,
                        expectedTraceId,
                        "main_scene_form"),
                TextTaskExecutionRejectedException::new);

        if (StrUtil.isBlank(llmOutput)) {
            throw new ServiceException("AI生成失败");
        }
        extractPromptFromStylistJson(llmOutput);

        return transactionTemplate.execute(status -> {
            extractBillingService.assertTextTaskBusinessCommit(parentTaskId, userId, expectedTraceId);
            return upsertSinglePromptForm(asset, null, "初始形象", llmOutput, userId);
        });
    }

    private Map<String, String> collectSceneStylistInputs(RightHandRolePropScene asset) {
        String assetName = StrUtil.blankToDefault(asset.getName(), "");
        String summary = StrUtil.blankToDefault(asset.getSummary(), "");
        String introduction = StrUtil.blankToDefault(asset.getIntroduction(), "");
        String availableSlots = StrUtil.blankToDefault(asset.getAvailableSlots(), "[]");

        String sceneContext = buildSceneContextFromProfile(asset);

        RightHandComicProject project = projectService.selectRightHandComicProjectById(asset.getProjectId());
        String artStyle = resolveProjectArtStyleName(project);
        String artStylePrompt = resolveProjectArtStylePrompt(project);
        String aspectRatio = resolveSceneAspectRatio(project);

        Map<String, String> variables = new LinkedHashMap<>();
        variables.put("asset_name", assetName);
        variables.put("form_prompt_simple", summary);
        variables.put("form_prompt_text", introduction);
        variables.put("available_slots", availableSlots);
        variables.put("scene_context", sceneContext);
        variables.put("aspect_ratio", aspectRatio);
        variables.put("art_style", artStyle);
        variables.put("art_style_prompt", artStylePrompt);
        return variables;
    }

    private String buildSceneStylistTaskDigest(RightHandRolePropScene asset) {
        RightHandComicProject project = projectService.selectRightHandComicProjectById(asset.getProjectId());
        return new StringBuilder()
                .append("[asset_name]\n")
                .append(StrUtil.blankToDefault(asset.getName(), ""))
                .append("\n[form_prompt_simple]\n")
                .append(StrUtil.blankToDefault(asset.getSummary(), ""))
                .append("\n[form_prompt_text]\n")
                .append(StrUtil.blankToDefault(asset.getIntroduction(), ""))
                .append("\n[available_slots]\n")
                .append(StrUtil.blankToDefault(asset.getAvailableSlots(), "[]"))
                .append("\n[scene_context]\n")
                .append(StrUtil.blankToDefault(buildSceneContextFromProfile(asset), ""))
                .append("\n[aspect_ratio]\n")
                .append(StrUtil.blankToDefault(resolveSceneAspectRatio(project), ""))
                .append("\n[art_style]\n")
                .append(Objects.nonNull(project) ? StrUtil.blankToDefault(project.getVideoStyleType(), "") : "")
                .append("\n[art_style_prompt]\n")
                .append(Objects.nonNull(project) ? StrUtil.blankToDefault(project.getVideoStyleValue(), "") : "")
                .toString();
    }

    private RightHandRolePropSceneForm generatePropForm(
            RightHandRolePropScene asset, String modelCode, Long userId, Long parentTaskId, String expectedTraceId) {
        String introduction = asset.getIntroduction();
        if (StrUtil.isBlank(introduction)) {
            log.info("道具 fallback LLM: assetId={}，introduction 为空", asset.getId());
            return generateScenePropForm(asset, modelCode, userId, parentTaskId, expectedTraceId);
        }

        log.info("道具视觉增强生成: assetId={}, introduction长度={}", asset.getId(), introduction.length());
        String propStyleTemplate = helper.loadPromptByName("right_hand_prop_stylist");
        Map<String, String> propStyleInputs = collectPropStylistVariables(asset);
        String digest = buildPropStylistTaskDigest(asset);
        String llmOutput = batchParentSubmissionGuard.executeManagedTask(
                parentTaskId,
                expectedTraceId,
                () -> helper.callLlmRawWithInputs(
                        propStyleTemplate,
                        propStyleInputs,
                        modelCode,
                        parentTaskId,
                        userId,
                        digest,
                        "extract",
                        "stage=form_prop,item=" + asset.getId(),
                        this::isValidStylistReplay,
                        expectedTraceId,
                        "main_prop_form"),
                TextTaskExecutionRejectedException::new);

        if (StrUtil.isBlank(llmOutput)) {
            throw new ServiceException("AI生成失败");
        }
        extractPromptFromStylistJson(llmOutput);

        return transactionTemplate.execute(status -> {
            extractBillingService.assertTextTaskBusinessCommit(parentTaskId, userId, expectedTraceId);
            return upsertSinglePromptForm(asset, null, "初始形象", llmOutput, userId);
        });
    }

    private String buildPropStylistTaskDigest(RightHandRolePropScene asset) {
        Map<String, String> vars = collectPropStylistVariables(asset);
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> entry : vars.entrySet()) {
            sb.append('[')
                    .append(entry.getKey())
                    .append("]\n")
                    .append(StrUtil.blankToDefault(entry.getValue(), ""))
                    .append('\n');
        }
        return sb.toString();
    }

    private Map<String, String> collectPropStylistVariables(RightHandRolePropScene asset) {
        String assetName = StrUtil.blankToDefault(asset.getName(), "");
        String propDescription = StrUtil.blankToDefault(asset.getIntroduction(), "");

        String propType = "";
        String propMaterial = "";
        String propDimensions = "";
        String propStateName = "";
        if (StrUtil.isNotBlank(asset.getProfileData())) {
            try {
                com.fasterxml.jackson.databind.JsonNode root = OBJECT_MAPPER.readTree(asset.getProfileData());
                if (Objects.nonNull(root) && root.isObject()) {
                    propType = getProfileField(root, "prop_type");
                    propMaterial = getProfileField(root, "material");
                    propDimensions = getProfileField(root, "dimensions");
                    propStateName = getProfileField(root, "state_name");
                }
            } catch (Exception e) {
                log.warn("解析道具 profile_data 失败，降级为空: assetId={}, err={}", asset.getId(), e.getMessage());
            }
        }
        if (StrUtil.isBlank(propStateName)) {
            propStateName = assetName + "-完好";
        }

        RightHandComicProject project = projectService.selectRightHandComicProjectById(asset.getProjectId());
        String artStyle = resolveProjectArtStyleName(project);
        String artStylePrompt = resolveProjectArtStylePrompt(project);

        Map<String, String> variables = new LinkedHashMap<>();
        variables.put("asset_name", assetName);
        variables.put("prop_description", propDescription);
        variables.put("prop_type", propType);
        variables.put("prop_material", propMaterial);
        variables.put("prop_dimensions", propDimensions);
        variables.put("prop_state_name", propStateName);
        variables.put("art_style", artStyle);
        variables.put("art_style_prompt", artStylePrompt);
        return variables;
    }

    private String getProfileField(com.fasterxml.jackson.databind.JsonNode root, String key) {
        com.fasterxml.jackson.databind.JsonNode node = root.get(key);
        if (Objects.nonNull(node) && node.isTextual()) {
            return StrUtil.blankToDefault(node.asText(""), "");
        }
        return "";
    }

    private String extractPromptFromStylistJson(String json) {
        if (StrUtil.isBlank(json)) {
            throw new ServiceException("请先生成形态描述");
        }
        String cleaned = stripMarkdownJsonFence(json);
        if (StrUtil.isBlank(cleaned)) {
            throw TaskErrorPresentation.fromCode(TaskErrorCode.RESULT_FORMAT_INVALID, "视觉描述格式有误");
        }
        com.fasterxml.jackson.databind.JsonNode root;
        try {
            root = OBJECT_MAPPER.readTree(cleaned);
        } catch (Exception e) {
            log.warn("extractPromptFromStylistJson JSON 解析失败: err={}, contentLen={}", e.getMessage(), cleaned.length());
            throw TaskErrorPresentation.fromCode(TaskErrorCode.RESULT_FORMAT_INVALID, "视觉描述格式有误");
        }
        com.fasterxml.jackson.databind.JsonNode target = null;
        if (Objects.nonNull(root) && root.isObject()) {
            target = root;
        } else if (Objects.nonNull(root) && root.isArray() && !root.isEmpty()) {
            target = root.get(0);
        }
        if (Objects.isNull(target)) {
            log.warn("extractPromptFromStylistJson 顶层结构非对象/非数组: contentLen={}", cleaned.length());
            throw TaskErrorPresentation.fromCode(TaskErrorCode.RESULT_FORMAT_INVALID, "视觉描述格式有误");
        }
        if (!target.has("prompt")) {
            StringBuilder actualFields = new StringBuilder();
            java.util.Iterator<String> it = target.fieldNames();
            while (it.hasNext()) {
                if (actualFields.length() > 0) {
                    actualFields.append(',');
                }
                actualFields.append(it.next());
            }
            log.warn(
                    "extractPromptFromStylistJson 缺少 prompt 字段: 实际字段=[{}], contentLen={}",
                    actualFields,
                    cleaned.length());
            throw TaskErrorPresentation.fromCode(TaskErrorCode.RESULT_FORMAT_INVALID, "视觉描述不能为空");
        }
        com.fasterxml.jackson.databind.JsonNode promptNode = target.get("prompt");
        if (Objects.isNull(promptNode) || !promptNode.isTextual()) {
            throw TaskErrorPresentation.fromCode(TaskErrorCode.RESULT_FORMAT_INVALID, "视觉描述格式有误");
        }
        String prompt = promptNode.asText("");
        if (StrUtil.isBlank(prompt)) {
            throw TaskErrorPresentation.fromCode(TaskErrorCode.RESULT_FORMAT_INVALID, "视觉描述不能为空");
        }
        return prompt;
    }

    private boolean isValidStylistReplay(String raw) {
        try {
            return StrUtil.isNotBlank(extractPromptFromStylistJson(raw));
        } catch (RuntimeException e) {
            return false;
        }
    }

    private String extractPromptFromStylistJsonForDigest(String json) {
        try {
            return extractPromptFromStylistJson(json);
        } catch (Exception e) {
            return "";
        }
    }

    private String stripMarkdownJsonFence(String raw) {
        if (StrUtil.isBlank(raw)) {
            return raw;
        }
        String trimmed = raw.trim();
        int objStart = trimmed.indexOf('{');
        int arrStart = trimmed.indexOf('[');
        int start;
        if (objStart < 0 && arrStart < 0) {
            return trimmed;
        }
        if (objStart < 0) {
            start = arrStart;
        } else if (arrStart < 0) {
            start = objStart;
        } else {
            start = Math.min(objStart, arrStart);
        }
        int objEnd = trimmed.lastIndexOf('}');
        int arrEnd = trimmed.lastIndexOf(']');
        int end = Math.max(objEnd, arrEnd);
        if (end < start) {
            return trimmed;
        }
        return trimmed.substring(start, end + 1);
    }

    private RightHandRolePropSceneForm generateScenePropForm(
            RightHandRolePropScene asset, String modelCode, Long userId, Long parentTaskId, String expectedTraceId) {
        if (StrUtil.isBlank(asset.getSummary()) && StrUtil.isBlank(asset.getIntroduction())) {
            log.info("形态生成失败，描述为空: assetId={}, assetType={}", asset.getId(), asset.getAssetType());
            throw new ServiceException("描述不能为空");
        }

        String systemPrompt = buildScenePropSystemPrompt(asset.getAssetType());
        String userContent = buildScenePropUserContent(asset);
        String visualDescription = batchParentSubmissionGuard.executeManagedTask(
                parentTaskId,
                expectedTraceId,
                () -> helper.callLlmRaw(
                        systemPrompt,
                        userContent,
                        modelCode,
                        parentTaskId,
                        userId,
                        userContent,
                        "extract",
                        "stage=form_" + asset.getAssetType() + ",item=" + asset.getId(),
                        StrUtil::isNotBlank,
                        expectedTraceId,
                        null,
                        formBusinessFunction(asset.getAssetType())),
                TextTaskExecutionRejectedException::new);

        if (StrUtil.isBlank(visualDescription)) {
            throw new ServiceException("AI生成失败");
        }

        return transactionTemplate.execute(status -> {
            extractBillingService.assertTextTaskBusinessCommit(parentTaskId, userId, expectedTraceId);
            return upsertSinglePromptForm(asset, null, "初始形象", visualDescription, userId);
        });
    }

    private RightHandRolePropSceneForm upsertSinglePromptForm(
            RightHandRolePropScene asset, String formName, String changeReason, String promptText, Long userId) {
        Map<String, RightHandRolePropSceneForm> existingByReason = loadExistingFormsByChangeReason(asset.getId());
        RightHandRolePropSceneForm hit = existingByReason.get(changeReason);
        if (Objects.nonNull(hit)) {
            hit.setPromptText(promptText);
            hit.setVisualDescStatus(VISUAL_DESC_STATUS_COMPLETED);
            hit.setUpdateTime(DateUtils.getNowDate());
            hit.setUpdateBy(String.valueOf(userId));
            updateOwnedPromptForm(hit, asset, userId);
            return hit;
        }
        RightHandRolePropSceneForm form = new RightHandRolePropSceneForm();
        form.setAssetId(asset.getId());
        form.setProjectId(asset.getProjectId());
        form.setEpisodeId(asset.getEpisodeId());
        form.setUserId(userId);
        form.setName(StrUtil.isNotBlank(formName) ? formName : asset.getName());
        form.setChangeReason(changeReason);
        form.setPromptText(promptText);
        form.setVisualDescStatus(VISUAL_DESC_STATUS_COMPLETED);
        form.setCreateSource("auto");
        form.setDelFlag(DEL_FLAG_NORMAL);
        form.setCreateTime(DateUtils.getNowDate());
        form.setCreateBy(String.valueOf(userId));
        if (!rpsFormService.save(form) || Objects.isNull(form.getId())) {
            throw new ServiceException("形态保存失败");
        }
        return form;
    }

    private void updateOwnedPromptForm(RightHandRolePropSceneForm form, RightHandRolePropScene asset, Long userId) {
        LambdaUpdateWrapper<RightHandRolePropSceneForm> update = Wrappers.lambdaUpdate();
        update.eq(RightHandRolePropSceneForm::getId, form.getId());
        update.eq(RightHandRolePropSceneForm::getAssetId, asset.getId());
        update.eq(RightHandRolePropSceneForm::getProjectId, asset.getProjectId());
        if (Objects.isNull(asset.getEpisodeId())) {
            update.isNull(RightHandRolePropSceneForm::getEpisodeId);
        } else {
            update.eq(RightHandRolePropSceneForm::getEpisodeId, asset.getEpisodeId());
        }
        update.eq(RightHandRolePropSceneForm::getUserId, userId);
        update.eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL);
        update.set(RightHandRolePropSceneForm::getName, form.getName());
        update.set(RightHandRolePropSceneForm::getChangeReason, form.getChangeReason());
        update.set(RightHandRolePropSceneForm::getPromptText, form.getPromptText());
        update.set(RightHandRolePropSceneForm::getVisualDescStatus, form.getVisualDescStatus());
        update.set(RightHandRolePropSceneForm::getUpdateTime, form.getUpdateTime());
        update.set(RightHandRolePropSceneForm::getUpdateBy, form.getUpdateBy());
        if (!rpsFormService.update(update)) {
            throw new ServiceException("形态保存失败");
        }
    }

    @Override
    public AssetExtractTaskVO batchGenerateFormImage(
            List<Long> formIds,
            Long userId,
            String agentCode,
            String requestedModelCode,
            String requestedResolution,
            String requestedAspectRatio) {
        FormImageBatchBillingPlan plan = prepareFormImageBatchBillingPlan(
                formIds, userId, agentCode, requestedModelCode, requestedResolution, requestedAspectRatio);
        List<Long> uniqueFormIds = plan.formIds();
        List<FormImageValidated> validatedList = plan.validatedList();
        String modelCode = plan.modelCode();
        String resolution = plan.resolution();
        String aspectRatio = plan.aspectRatio();

        FormImageValidated first = validatedList.get(0);
        for (FormImageValidated validated : validatedList) {
            if (!Objects.equals(first.asset.getProjectId(), validated.asset.getProjectId())
                    || !Objects.equals(first.form.getEpisodeId(), validated.form.getEpisodeId())) {
                log.info("批量形态图禁止跨项目剧集: userId={}, formIds={}", userId, uniqueFormIds);
                throw new ServiceException("素材归属不一致");
            }
        }
        BatchTaskSlotReservation slotReservation = batchTaskSlotService.acquireTaskSlots(
                first.asset.getProjectId(),
                first.form.getEpisodeId(),
                List.of(mapAssetTypeToFormImageLogicalType(first.asset.getAssetType())));

        List<String> acquiredLockKeys = new ArrayList<>();
        String itemLockToken = IdUtil.fastSimpleUUID();
        try {
            for (Long formId : uniqueFormIds) {
                String imageLockKey = buildFormImageLockKey(formId);
                Boolean imageLocked = redisCache
                        .redisTemplate
                        .opsForValue()
                        .setIfAbsent(imageLockKey, itemLockToken, 300, TimeUnit.SECONDS);
                if (imageLocked == null || !imageLocked) {
                    log.info("批量形态图生成失败，form已在处理中: formId={}", formId);
                    throw new ServiceException("任务处理中");
                }
                acquiredLockKeys.add(imageLockKey);
            }
        } catch (RuntimeException e) {
            for (String key : acquiredLockKeys) {
                casDeleteExtractLockIfMatch(key, itemLockToken);
            }
            batchTaskSlotService.release(slotReservation);
            throw e;
        }

        RightHandExtractTask task = null;
        try {
            task = new RightHandExtractTask();
            task.setProjectId(first.asset.getProjectId());
            task.setEpisodeId(first.form.getEpisodeId());
            task.setUserId(userId);
            task.setTaskType(TASK_TYPE_FORM_IMAGE_BATCH);
            task.setModelCode(modelCode);
            Map<String, Object> inputMap = new LinkedHashMap<>();
            inputMap.put("formIds", uniqueFormIds);
            inputMap.put("modelCode", modelCode);
            inputMap.put("itemLockToken", itemLockToken);
            inputMap.put("assetType", first.asset.getAssetType());
            batchTaskSlotService.attachSnapshotMetadata(inputMap, slotReservation);
            if (StrUtil.isNotBlank(agentCode)) {
                inputMap.put("agentCode", agentCode);
            }
            if (StrUtil.isNotBlank(resolution)) {
                inputMap.put("resolution", resolution);
            }
            if (StrUtil.isNotBlank(aspectRatio)) {
                inputMap.put("aspectRatio", aspectRatio);
            }
            task.setInputSnapshot(OBJECT_MAPPER.writeValueAsString(inputMap));
            task.setStatus(TASK_STATUS_PENDING);
            task.setTotalCount(uniqueFormIds.size());
            task.setDelFlag(DEL_FLAG_NORMAL);
            task.setCreateTime(DateUtils.getNowDate());
            task.setCreateBy(String.valueOf(userId));
            extractTaskService.save(task);

            final Long taskId = task.getId();
            boolean enqueued = dualModeTaskDispatcher.dispatch(
                    taskId,
                    first.asset.getProjectId(),
                    first.form.getEpisodeId(),
                    userId,
                    modelCode,
                    TASK_TYPE_FORM_IMAGE_BATCH,
                    buildFormBatchLocalJob(
                            taskId,
                            userId,
                            LOCAL_SPEC_FORM_IMAGE,
                            () -> doFormImageBatch(
                                    taskId, userId, taskQueueService.currentLocalDispatchToken(taskId))));
            if (!enqueued) {
                log.warn("批量形态图生成入队失败(可能已取消): taskId={}", task.getId());
                throw new ServiceException("任务提交失败");
            }

            log.info("批量形态图生成父任务创建成功: taskId={}, userId={}, formIds={}", task.getId(), userId, uniqueFormIds);
            return AssetExtractTaskVO.builder()
                    .taskId(task.getId())
                    .status(TASK_STATUS_PENDING)
                    .build();
        } catch (Exception e) {
            log.error("批量形态图生成父任务创建失败，回滚所有锁: userId={}", userId, e);
            boolean canRelease = Objects.isNull(task)
                    || Objects.isNull(task.getId())
                    || closeFormBatchSubmissionFailure(task, userId, false);
            if (canRelease) {
                for (String key : acquiredLockKeys) {
                    casDeleteExtractLockIfMatch(key, itemLockToken);
                }
            }
            if (Objects.isNull(task) || Objects.isNull(task.getId())) {
                batchTaskSlotService.release(slotReservation);
            }
            throw new ServiceException("提交失败，请重试");
        }
    }

    @Override
    public BillingQuoteVO quoteFormImage(FormImageGenerateRequest request, Long userId) {
        FormImageBatchBillingPlan plan = prepareFormImageBatchBillingPlan(
                request.getFormIds(),
                userId,
                request.getAgentCode(),
                request.getModelCode(),
                request.getResolution(),
                request.getAspectRatio());
        Map<Long, FormImageValidated> byId =
                plan.validatedList().stream().collect(Collectors.toMap(item -> item.formId, item -> item));
        List<BillingQuoteVO> items = new ArrayList<>();
        for (Long formId : plan.formIds()) {
            FormImageValidated validated = byId.get(formId);
            boolean deferredReference = plan.initialAssetIds().contains(validated.asset.getId());
            FormImageMediaBillingPlan mediaPlan = buildFormImageMediaBillingPlan(
                    null,
                    validated.form,
                    validated.asset,
                    validated.project,
                    request.getAgentCode(),
                    plan.modelCode(),
                    plan.resolution(),
                    plan.aspectRatio(),
                    userId,
                    deferredReference);
            BillingQuoteVO item = mediaPlan.estimated()
                    ? mediaBillingQuoteService.quotePlannedImage("FORM_IMAGE", mediaPlan.request(), 1)
                    : mediaBillingQuoteService.quoteImage("FORM_IMAGE", mediaPlan.request(), 1);
            items.add(item);
        }
        return billingQuoteAssembler.aggregate("FORM_IMAGE", items);
    }

    private FormImageBatchBillingPlan prepareFormImageBatchBillingPlan(
            List<Long> formIds,
            Long userId,
            String agentCode,
            String requestedModelCode,
            String requestedResolution,
            String requestedAspectRatio) {
        if (CollectionUtil.isEmpty(formIds)) {
            throw new ServiceException("参数错误");
        }
        if (formIds.size() > 100) {
            throw new ServiceException("批量过多");
        }
        List<Long> uniqueFormIds = formIds.stream().distinct().collect(Collectors.toList());
        Map<Long, RightHandRolePropSceneForm> batchFormMap = loadBatchFormsById(uniqueFormIds, userId);
        Set<Long> initialAssetIds = collectInitialFormAssetIds(batchFormMap);
        Map<Long, RightHandRolePropScene> assetCache = new HashMap<>();
        Map<Long, RightHandComicProject> projectCache = new HashMap<>();
        List<FormImageValidated> validatedList = new ArrayList<>();
        for (Long formId : uniqueFormIds) {
            validatedList.add(validateSingleFormImage(
                    formId, batchFormMap.get(formId), userId, initialAssetIds, assetCache, projectCache));
        }
        assertAgentForFormImageBatch(agentCode, validatedList);
        FormImageValidated first = validatedList.get(0);
        ProjectGenConfigScene scene = mapAssetTypeToImageScene(first.asset.getAssetType());
        cn.tolim.righthand.application.core.projectgenconfig.service.ResolvedSceneConfig resolved =
                projectGenConfigResolver.resolve(
                        first.asset.getProjectId(),
                        userId,
                        scene,
                        agentCode,
                        requestedModelCode,
                        requestedResolution,
                        requestedAspectRatio);
        String modelCode = resolved.getModelCode();
        String resolution = resolved.getResolution();
        String aspectRatio = resolved.getAspectRatio();
        AgentModelDefault agentModel = new AgentModelDefault(modelCode);
        for (FormImageValidated item : validatedList) {
            String finalPrompt = buildFormImagePrompt(item.project, item.asset, item.form, agentCode, aspectRatio);
            if (StrUtil.isBlank(finalPrompt)) {
                log.error("形态图生成失败，最终提示词为空: formId={}, agentCode={}", item.formId, agentCode);
                throw new ServiceException("模板异常");
            }
            item.modelCode = modelCode;
            item.agentModel = agentModel;
            item.finalPrompt = finalPrompt;
            item.aspectRatio = aspectRatio;
            item.resolution = resolution;
        }
        List<Long> ordered = orderFormIdsInitialFirst(uniqueFormIds, batchFormMap, assetCache);
        return new FormImageBatchBillingPlan(
                List.copyOf(ordered),
                List.copyOf(validatedList),
                Set.copyOf(initialAssetIds),
                modelCode,
                resolution,
                aspectRatio);
    }

    private record FormImageBatchBillingPlan(
            List<Long> formIds,
            List<FormImageValidated> validatedList,
            Set<Long> initialAssetIds,
            String modelCode,
            String resolution,
            String aspectRatio) {}

    private static class FormImageValidated {
        Long formId;
        RightHandRolePropSceneForm form;
        RightHandRolePropScene asset;
        RightHandComicProject project;
        AgentModelDefault agentModel;
        String modelCode;
        String finalPrompt;
        String aspectRatio;
        String resolution;
    }

    private static ProjectGenConfigScene mapAssetTypeToFormScene(String assetType) {
        if (Objects.equals(ASSET_TYPE_CHARACTER, assetType)) {
            return ProjectGenConfigScene.CHARACTER_FORM;
        }
        if (Objects.equals(ASSET_TYPE_SCENE, assetType)) {
            return ProjectGenConfigScene.SCENE_FORM;
        }
        if (Objects.equals(ASSET_TYPE_PROP, assetType)) {
            return ProjectGenConfigScene.PROP_FORM;
        }
        return null;
    }

    private static ProjectGenConfigScene mapAssetTypeToImageScene(String assetType) {
        if (Objects.equals(ASSET_TYPE_CHARACTER, assetType)) {
            return ProjectGenConfigScene.CHARACTER_IMAGE;
        }
        if (Objects.equals(ASSET_TYPE_SCENE, assetType)) {
            return ProjectGenConfigScene.SCENE_IMAGE;
        }
        if (Objects.equals(ASSET_TYPE_PROP, assetType)) {
            return ProjectGenConfigScene.PROP_IMAGE;
        }
        return null;
    }

    private static String mapAssetTypeToImageBizCategory(String assetType) {
        if (Objects.equals(ASSET_TYPE_CHARACTER, assetType)) {
            return BIZ_CATEGORY_MAIN_CHARACTER_IMAGE;
        }
        if (Objects.equals(ASSET_TYPE_SCENE, assetType)) {
            return BIZ_CATEGORY_MAIN_SCENE_IMAGE;
        }
        if (Objects.equals(ASSET_TYPE_PROP, assetType)) {
            return BIZ_CATEGORY_MAIN_PROP_IMAGE;
        }
        return null;
    }

    private RightHandAgent assertAgentForFormImageBatch(String agentCode, List<FormImageValidated> validatedList) {
        String batchAssetType = null;
        for (FormImageValidated v : validatedList) {
            String type = v.asset.getAssetType();
            if (StrUtil.isBlank(type)) {
                log.error("批量形态图生成失败：资产类型为空, formId={}", v.formId);
                throw new ServiceException("资产类型不能为空");
            }
            if (batchAssetType == null) {
                batchAssetType = type;
            } else if (!Objects.equals(batchAssetType, type)) {
                log.error("批量形态图生成失败：批内资产类型不一致, expected={}, got={}, formId={}", batchAssetType, type, v.formId);
                throw new ServiceException("类型不一致");
            }
        }
        String expectedCategory = mapAssetTypeToImageBizCategory(batchAssetType);
        if (StrUtil.isBlank(expectedCategory)) {
            log.error("批量形态图生成失败：未知资产类型 {}", batchAssetType);
            throw new ServiceException("类型不支持");
        }
        RightHandAgent agent = rightHandAgentService.getByAgentCodeAndAssertBizCategory(agentCode, expectedCategory);
        if (StrUtil.isBlank(agent.getPromptContent())) {
            log.error("批量形态图生成失败：智能体提示词为空, agentCode={}", agentCode);
            throw new ServiceException("模板异常");
        }
        return agent;
    }

    private FormImageValidated validateSingleFormImage(
            Long formId,
            RightHandRolePropSceneForm preloadedForm,
            Long userId,
            Set<Long> deferrableAssetIds,
            Map<Long, RightHandRolePropScene> assetCache,
            Map<Long, RightHandComicProject> projectCache) {
        RightHandRolePropSceneForm form =
                Objects.nonNull(preloadedForm) ? preloadedForm : rpsFormService.getById(formId);
        if (Objects.isNull(form) || !Objects.equals(DEL_FLAG_NORMAL, form.getDelFlag())) {
            log.info("形态图生成失败，形态不存在: formId={}", formId);
            throw new ServiceException("形态不存在");
        }
        if (!Objects.equals(userId, form.getUserId())) {
            log.info("形态图生成失败，形态不属于当前用户: formId={}, userId={}", formId, userId);
            throw new ServiceException("形态不存在");
        }

        RightHandRolePropScene asset = Objects.nonNull(assetCache)
                ? assetCache.computeIfAbsent(form.getAssetId(), rightHand -> rpsService.getById(rightHand))
                : rpsService.getById(form.getAssetId());
        if (Objects.isNull(asset)) {
            log.info("形态图生成失败，主表资产不存在: assetId={}", form.getAssetId());
            throw new ServiceException("资产不存在");
        }

        RightHandComicProject project = Objects.nonNull(projectCache)
                ? projectCache.computeIfAbsent(
                        asset.getProjectId(), pid -> projectService.selectRightHandComicProjectById(pid))
                : projectService.selectRightHandComicProjectById(asset.getProjectId());
        if (Objects.isNull(project)) {
            log.info("形态图生成失败，项目不存在: projectId={}", asset.getProjectId());
            throw new ServiceException("项目不存在");
        }

        requireProjectStyle(project);

        String promptText = form.getPromptText();
        if (StrUtil.isBlank(promptText)) {
            log.info("形态图生成失败，提示词为空: formId={}", formId);
            throw TaskErrorPresentation.fromCode(TaskErrorCode.USER_INPUT_EMPTY, "请填写提示词");
        }

        if (isCharacterVariantForm(asset, form)
                && CollectionUtil.isNotEmpty(deferrableAssetIds)
                && deferrableAssetIds.contains(asset.getId())) {
            log.info("批量形态图变体形态基准图延迟生成（初始形象在同批内）: formId={}, assetId={}", formId, asset.getId());
        } else {
            resolveInheritedBaseImageUrl(asset, form, userId);
        }

        FormImageValidated v = new FormImageValidated();
        v.formId = formId;
        v.form = form;
        v.asset = asset;
        v.project = project;
        v.agentModel = null;
        v.modelCode = null;
        v.finalPrompt = null;
        v.aspectRatio = null;
        v.resolution = null;
        return v;
    }

    private boolean isCharacterVariantForm(RightHandRolePropScene asset, RightHandRolePropSceneForm form) {
        if (Objects.isNull(asset) || !Objects.equals(ASSET_TYPE_CHARACTER, asset.getAssetType())) {
            return false;
        }
        return !Objects.equals(
                INITIAL_FORM_CHANGE_REASON, sanitizeFormLabel(StrUtil.trimToEmpty(form.getChangeReason())));
    }

    private Map<Long, RightHandRolePropSceneForm> loadBatchFormsById(List<Long> formIds, Long userId) {
        Map<Long, RightHandRolePropSceneForm> map = new HashMap<>();
        if (CollectionUtil.isEmpty(formIds)) {
            return map;
        }
        LambdaQueryWrapper<RightHandRolePropSceneForm> q = Wrappers.lambdaQuery();
        q.in(RightHandRolePropSceneForm::getId, formIds)
                .eq(RightHandRolePropSceneForm::getUserId, userId)
                .eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL);
        List<RightHandRolePropSceneForm> forms = rpsFormService.list(q);
        if (CollectionUtil.isNotEmpty(forms)) {
            for (RightHandRolePropSceneForm f : forms) {
                map.put(f.getId(), f);
            }
        }
        return map;
    }

    private Set<Long> collectInitialFormAssetIds(Map<Long, RightHandRolePropSceneForm> formMap) {
        Set<Long> result = new HashSet<>();
        if (Objects.isNull(formMap) || formMap.isEmpty()) {
            return result;
        }
        for (RightHandRolePropSceneForm f : formMap.values()) {
            if (Objects.isNull(f) || Objects.isNull(f.getAssetId())) {
                continue;
            }
            if (Objects.equals(
                    INITIAL_FORM_CHANGE_REASON, sanitizeFormLabel(StrUtil.trimToEmpty(f.getChangeReason())))) {
                result.add(f.getAssetId());
            }
        }
        return result;
    }

    private List<Long> orderFormIdsInitialFirst(
            List<Long> formIds,
            Map<Long, RightHandRolePropSceneForm> formMap,
            Map<Long, RightHandRolePropScene> assetCache) {
        if (CollectionUtil.isEmpty(formIds) || formIds.size() == 1) {
            return formIds;
        }
        List<Long> ordered = new ArrayList<>(formIds);
        ordered.sort(Comparator.comparing((Long id) -> {
                    RightHandRolePropSceneForm f = formMap.get(id);
                    return Objects.nonNull(f) && Objects.nonNull(f.getAssetId()) ? f.getAssetId() : Long.MAX_VALUE;
                })
                .thenComparingInt(id -> isCharacterInitialForm(formMap.get(id), assetCache) ? 0 : 1));
        return ordered;
    }

    private boolean isCharacterInitialForm(
            RightHandRolePropSceneForm form, Map<Long, RightHandRolePropScene> assetCache) {
        if (Objects.isNull(form) || Objects.isNull(form.getAssetId())) {
            return false;
        }
        RightHandRolePropScene asset = Objects.nonNull(assetCache)
                ? assetCache.computeIfAbsent(form.getAssetId(), rightHand -> rpsService.getById(rightHand))
                : rpsService.getById(form.getAssetId());
        if (Objects.isNull(asset) || !Objects.equals(ASSET_TYPE_CHARACTER, asset.getAssetType())) {
            return false;
        }
        return Objects.equals(
                INITIAL_FORM_CHANGE_REASON, sanitizeFormLabel(StrUtil.trimToEmpty(form.getChangeReason())));
    }

    @Override
    public AssetExtractTaskVO batchGenerateCardImage(
            List<Long> imageIds,
            Long userId,
            String agentCode,
            String requestedModelCode,
            String requestedResolution,
            String requestedAspectRatio) {
        CardImageBatchBillingPlan plan = prepareCardImageBatchBillingPlan(
                imageIds, userId, agentCode, requestedModelCode, requestedResolution, requestedAspectRatio);
        List<Long> uniqueImageIds = plan.imageIds();
        List<CardImageValidated> validatedList = plan.validatedList();
        CardImageValidated first = validatedList.get(0);
        String modelCode = plan.modelCode();
        String resolution = plan.resolution();
        String aspectRatio = plan.aspectRatio();

        for (CardImageValidated validated : validatedList) {
            if (!Objects.equals(first.asset.getProjectId(), validated.asset.getProjectId())
                    || !Objects.equals(first.asset.getEpisodeId(), validated.asset.getEpisodeId())) {
                log.info("批量设定卡禁止跨项目剧集: userId={}, imageIds={}", userId, uniqueImageIds);
                throw new ServiceException("素材归属不一致");
            }
        }
        BatchTaskSlotReservation slotReservation = batchTaskSlotService.acquireTaskSlots(
                first.asset.getProjectId(),
                first.asset.getEpisodeId(),
                List.of(BatchTaskLogicalType.FORM_CARD_IMAGE_BATCH));

        List<String> acquiredLockKeys = new ArrayList<>();
        String itemLockToken = IdUtil.fastSimpleUUID();
        try {
            for (Long imageId : uniqueImageIds) {
                String cardLockKey = buildFormCardImageLockKey(imageId);
                Boolean cardLocked = redisCache
                        .redisTemplate
                        .opsForValue()
                        .setIfAbsent(cardLockKey, itemLockToken, 1800, TimeUnit.SECONDS);
                if (cardLocked == null || !cardLocked) {
                    log.info("批量设定卡生成失败，角色源图已在处理中: imageId={}", imageId);
                    throw new ServiceException("任务处理中");
                }
                acquiredLockKeys.add(cardLockKey);
            }
        } catch (RuntimeException e) {
            for (String key : acquiredLockKeys) {
                casDeleteExtractLockIfMatch(key, itemLockToken);
            }
            batchTaskSlotService.release(slotReservation);
            throw e;
        }

        RightHandExtractTask task = null;
        try {
            task = new RightHandExtractTask();
            task.setProjectId(first.asset.getProjectId());
            task.setEpisodeId(first.asset.getEpisodeId());
            task.setUserId(userId);
            task.setTaskType(TASK_TYPE_FORM_CARD_IMAGE_BATCH);
            task.setModelCode(modelCode);
            Map<String, Object> inputMap = new LinkedHashMap<>();
            inputMap.put("imageIds", uniqueImageIds);
            inputMap.put("modelCode", modelCode);
            inputMap.put("agentCode", agentCode);
            inputMap.put("itemLockToken", itemLockToken);
            batchTaskSlotService.attachSnapshotMetadata(inputMap, slotReservation);
            if (StrUtil.isNotBlank(resolution)) {
                inputMap.put("resolution", resolution);
            }
            if (StrUtil.isNotBlank(aspectRatio)) {
                inputMap.put("aspectRatio", aspectRatio);
            }
            task.setInputSnapshot(OBJECT_MAPPER.writeValueAsString(inputMap));
            task.setStatus(TASK_STATUS_PENDING);
            task.setTotalCount(uniqueImageIds.size());
            task.setDelFlag(DEL_FLAG_NORMAL);
            task.setCreateTime(DateUtils.getNowDate());
            task.setCreateBy(String.valueOf(userId));
            extractTaskService.save(task);

            final Long taskId = task.getId();
            boolean enqueued = dualModeTaskDispatcher.dispatch(
                    taskId,
                    first.asset.getProjectId(),
                    first.asset.getEpisodeId(),
                    userId,
                    modelCode,
                    TASK_TYPE_FORM_CARD_IMAGE_BATCH,
                    buildFormBatchLocalJob(
                            taskId,
                            userId,
                            LOCAL_SPEC_FORM_CARD,
                            () -> doFormCardImageBatch(
                                    taskId, userId, taskQueueService.currentLocalDispatchToken(taskId))));
            if (!enqueued) {
                log.warn("批量设定卡生成入队失败(可能已取消): taskId={}", task.getId());
                throw new ServiceException("任务提交失败");
            }

            log.info("批量设定卡生成父任务创建成功: taskId={}, userId={}, imageIds={}", task.getId(), userId, uniqueImageIds);
            return AssetExtractTaskVO.builder()
                    .taskId(task.getId())
                    .status(TASK_STATUS_PENDING)
                    .build();
        } catch (Exception e) {
            log.error("批量设定卡生成父任务创建失败，回滚所有锁: userId={}", userId, e);
            boolean canRelease = Objects.isNull(task)
                    || Objects.isNull(task.getId())
                    || closeFormBatchSubmissionFailure(task, userId, false);
            if (canRelease) {
                for (String key : acquiredLockKeys) {
                    casDeleteExtractLockIfMatch(key, itemLockToken);
                }
            }
            if (Objects.isNull(task) || Objects.isNull(task.getId())) {
                batchTaskSlotService.release(slotReservation);
            }
            throw new ServiceException("提交失败，请重试");
        }
    }

    @Override
    public BillingQuoteVO quoteCardImage(FormCardImageGenerateRequest request, Long userId) {
        CardImageBatchBillingPlan plan = prepareCardImageBatchBillingPlan(
                request.getImageIds(),
                userId,
                request.getAgentCode(),
                request.getModelCode(),
                request.getResolution(),
                request.getAspectRatio());
        List<BillingQuoteVO> items = new ArrayList<>();
        for (CardImageValidated validated : plan.validatedList()) {
            CardImageMediaBillingPlan mediaPlan = buildCardImageMediaBillingPlan(
                    null,
                    validated,
                    request.getAgentCode(),
                    plan.modelCode(),
                    plan.resolution(),
                    plan.aspectRatio(),
                    userId);
            items.add(mediaBillingQuoteService.quoteImage("FORM_CARD_IMAGE", mediaPlan.request(), 1));
        }
        return billingQuoteAssembler.aggregate("FORM_CARD_IMAGE", items);
    }

    private boolean closeFormBatchSubmissionFailure(
            RightHandExtractTask task, Long userId, boolean refundPreparedBilling) {
        RightHandExtractTask current = extractTaskService.selectRightHandExtractTaskById(task.getId());
        if (Objects.isNull(current)) {
            batchTaskSlotService.releaseForTask(task);
            return true;
        }
        if (TASK_STATUS_PENDING.equals(current.getStatus()) || TASK_STATUS_QUEUED.equals(current.getStatus())) {
            LambdaUpdateWrapper<RightHandExtractTask> failed = Wrappers.lambdaUpdate();
            failed.eq(RightHandExtractTask::getId, current.getId());
            failed.in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_QUEUED);
            if (StrUtil.isBlank(current.getBillingTraceId())) {
                failed.isNull(RightHandExtractTask::getBillingTraceId);
            } else {
                failed.eq(RightHandExtractTask::getBillingTraceId, current.getBillingTraceId());
            }
            failed.set(RightHandExtractTask::getStatus, TASK_STATUS_FAILED);
            failed.set(RightHandExtractTask::getErrorMessage, "任务提交失败")
                    .set(RightHandExtractTask::getErrorDetailJson, TaskErrorSnapshot.fromMessage("任务提交失败"));
            failed.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            extractTaskService.getBaseMapper().update(null, failed);
            current = extractTaskService.selectRightHandExtractTaskById(task.getId());
        }
        if (Objects.isNull(current)) {
            batchTaskSlotService.releaseForTask(task);
            return true;
        }
        boolean terminal = TASK_STATUS_SUCCEEDED.equals(current.getStatus())
                || TASK_STATUS_FAILED.equals(current.getStatus())
                || TASK_STATUS_PARTIAL_FAILED.equals(current.getStatus())
                || TASK_STATUS_CANCELLED.equals(current.getStatus());
        if (!terminal) {
            log.warn("批量形态任务提交失败补偿跳过活跃任务: taskId={}, status={}", current.getId(), current.getStatus());
            return false;
        }
        if (refundPreparedBilling && StrUtil.isNotBlank(current.getBillingTraceId())) {
            try {
                extractBillingService.refundBilling(current.getId(), userId, current.getBillingTraceId());
            } catch (Exception refundEx) {
                log.error("批量形态任务提交失败退款异常，等待补偿: taskId={}", current.getId(), refundEx);
            }
        }
        batchTaskSlotService.releaseForTask(current);
        return true;
    }

    private CardImageBatchBillingPlan prepareCardImageBatchBillingPlan(
            List<Long> imageIds,
            Long userId,
            String agentCode,
            String requestedModelCode,
            String requestedResolution,
            String requestedAspectRatio) {
        if (CollectionUtil.isEmpty(imageIds)) {
            throw new ServiceException("参数错误");
        }
        if (imageIds.size() > 100) {
            throw new ServiceException("批量过多");
        }
        RightHandAgent agent = rightHandAgentService.getByAgentCodeAndAssertBizCategory(
                agentCode, BIZ_CATEGORY_MAIN_CHARACTER_CARD_IMAGE);
        if (StrUtil.isBlank(agent.getPromptContent())) {
            log.error("批量设定卡生成失败：智能体提示词为空, agentCode={}", agentCode);
            throw new ServiceException("模板异常");
        }
        List<Long> uniqueImageIds = imageIds.stream().distinct().collect(Collectors.toList());
        List<CardImageValidated> validatedList = new ArrayList<>();
        for (Long imageId : uniqueImageIds) {
            validatedList.add(validateSingleCardImage(imageId, userId));
        }
        CardImageValidated first = validatedList.get(0);
        Long projectId = first.project.getId();
        for (CardImageValidated item : validatedList) {
            if (!Objects.equals(projectId, item.project.getId())) {
                throw new ServiceException("需同一项目");
            }
        }
        cn.tolim.righthand.application.core.projectgenconfig.service.ResolvedSceneConfig resolved =
                projectGenConfigResolver.resolve(
                        projectId,
                        userId,
                        ProjectGenConfigScene.CHARACTER_CARD_IMAGE,
                        agentCode,
                        requestedModelCode,
                        requestedResolution,
                        requestedAspectRatio);
        return new CardImageBatchBillingPlan(
                List.copyOf(uniqueImageIds),
                List.copyOf(validatedList),
                resolved.getModelCode(),
                resolved.getResolution(),
                resolved.getAspectRatio());
    }

    private record CardImageBatchBillingPlan(
            List<Long> imageIds,
            List<CardImageValidated> validatedList,
            String modelCode,
            String resolution,
            String aspectRatio) {}

    private CardImageValidated validateSingleCardImage(Long imageId, Long userId) {
        RightHandRolePropSceneFormImage sourceImage = rpsFormImageService.getById(imageId);
        if (Objects.isNull(sourceImage) || !Objects.equals(DEL_FLAG_NORMAL, sourceImage.getDelFlag())) {
            log.info("设定卡生成失败，图片不存在: imageId={}", imageId);
            throw new ServiceException("图片不存在");
        }
        if (!Objects.equals(userId, sourceImage.getUserId())) {
            log.info("设定卡生成失败，图片不属于当前用户: imageId={}, userId={}", imageId, userId);
            throw new ServiceException("图片不存在");
        }
        if (!supportsCardImageSource(sourceImage.getSourceType())) {
            log.info("设定卡生成失败，输入图片来源不支持: imageId={}, sourceType={}", imageId, sourceImage.getSourceType());
            throw new ServiceException("图片来源不支持");
        }
        if (StrUtil.isBlank(sourceImage.getImageUrl())) {
            log.info("设定卡生成失败，角色源图URL为空: imageId={}", imageId);
            throw new ServiceException("图片不可用");
        }
        RightHandRolePropScene asset = rpsService.getById(sourceImage.getAssetId());
        if (Objects.isNull(asset) || !Objects.equals(DEL_FLAG_NORMAL, asset.getDelFlag())) {
            log.info("设定卡生成失败，主资产不存在: assetId={}", sourceImage.getAssetId());
            throw new ServiceException("资产不存在");
        }
        if (!Objects.equals(userId, asset.getUserId())) {
            log.info("设定卡生成失败，资产不属于当前用户: assetId={}, userId={}", asset.getId(), userId);
            throw new ServiceException("资产不存在");
        }
        if (!Objects.equals(ASSET_TYPE_CHARACTER, asset.getAssetType())) {
            log.info("设定卡生成失败，仅支持角色类型: assetType={}, assetId={}", asset.getAssetType(), asset.getId());
            throw new ServiceException("仅支持角色");
        }
        RightHandRolePropSceneForm form = rpsFormService.getById(sourceImage.getFormId());
        if (Objects.isNull(form) || !Objects.equals(DEL_FLAG_NORMAL, form.getDelFlag())) {
            log.info("设定卡生成失败，形态不存在: formId={}", sourceImage.getFormId());
            throw new ServiceException("形态不存在");
        }
        if (!Objects.equals(sourceImage.getFormId(), form.getId())
                || !Objects.equals(sourceImage.getAssetId(), asset.getId())
                || !Objects.equals(form.getAssetId(), asset.getId())) {
            log.error(
                    "设定卡生成失败，数据关系不一致: imageId={}, image.formId={}, form.id={}, image.assetId={}, form.assetId={}, asset.id={}",
                    imageId,
                    sourceImage.getFormId(),
                    form.getId(),
                    sourceImage.getAssetId(),
                    form.getAssetId(),
                    asset.getId());
            throw new ServiceException("数据异常");
        }
        RightHandComicProject project = projectService.selectRightHandComicProjectById(asset.getProjectId());
        if (Objects.isNull(project) || !Objects.equals(DEL_FLAG_NORMAL, project.getDelFlag())) {
            log.info("设定卡生成失败，项目不存在: projectId={}", asset.getProjectId());
            throw new ServiceException("项目不存在");
        }
        if (!Objects.equals(userId, project.getUserId())) {
            log.info("设定卡生成失败，项目不属于当前用户: projectId={}, userId={}", project.getId(), userId);
            throw new ServiceException("项目不存在");
        }
        requireProjectStyle(project);

        CardImageValidated v = new CardImageValidated();
        v.imageId = imageId;
        v.sourceImage = sourceImage;
        v.form = form;
        v.asset = asset;
        v.project = project;
        return v;
    }

    static boolean supportsCardImageSource(String sourceType) {
        return Objects.nonNull(sourceType) && CARD_IMAGE_SOURCE_TYPES.contains(sourceType);
    }

    @Override
    @SuppressWarnings("unchecked")
    public String doFormCardImageBatch(Long taskId, Long userId, String dispatchToken) {
        String billingTraceId = requireCurrentBillingTrace(taskId, dispatchToken);
        Map<String, Object> input = parseBatchInput(taskId);
        List<Long> imageIds = parseIdList(input, "imageIds");
        String itemLockToken = resolveItemLockToken(input);
        String modelCode = String.valueOf(input.getOrDefault("modelCode", ""));
        String agentCode = Objects.toString(input.get("agentCode"), null);
        String resolution = StrUtil.trim(String.valueOf(input.getOrDefault("resolution", "")));
        String aspectRatio = StrUtil.trim(String.valueOf(input.getOrDefault("aspectRatio", "")));
        int runTotal = imageIds.size();
        int total = resolveResumeOriginalTotal(input, runTotal);

        List<Map<String, Object>> successItems = parseResumeSeedSuccessItems(input);
        List<Map<String, Object>> failedItems = new ArrayList<>();
        int successCount = successItems.size();
        int failCount = 0;

        for (int i = 0; i < runTotal; i++) {
            Long imageId = imageIds.get(i);
            String lockKey = buildFormCardImageLockKey(imageId);

            if (isTaskCancelled(taskId)) {
                log.info("批量设定卡生成被取消: taskId={}, done={}/{}", taskId, i, runTotal);
                for (int j = i; j < runTotal; j++) {
                    releaseBatchItemLock(taskId, buildFormCardImageLockKey(imageIds.get(j)), itemLockToken);
                }
                break;
            }

            int progress = 10 + (int) ((i * 80.0) / runTotal);
            sseManager.sendStepProgress(
                    taskId,
                    "form_card_image_gen",
                    progress,
                    "card_" + imageId,
                    "正在生成角色设定卡 " + (i + 1) + "/" + runTotal,
                    i + 1,
                    runTotal);

            try {
                Map<String, Object> resultItem = executeSingleCardImageInternal(
                        taskId, imageId, agentCode, modelCode, resolution, aspectRatio, userId, billingTraceId);
                successItems.add(resultItem);
                successCount++;
                log.info(
                        "批量设定卡单项完成: taskId={}, imageId={}, cardImageUrl={}",
                        taskId,
                        imageId,
                        resultItem.get("cardImageUrl"));
            } catch (BatchTaskExecutionRejectedException rejected) {
                for (int j = i + 1; j < runTotal; j++) {
                    releaseBatchItemLock(taskId, buildFormCardImageLockKey(imageIds.get(j)), itemLockToken);
                }
                throw rejected;
            } catch (Exception e) {
                log.error("批量设定卡单项失败: taskId={}, imageId={}", taskId, imageId, e);
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("imageId", imageId);
                item.put("message", TaskErrorPresentation.toUserMessage(modelCode, e.getMessage(), "图片生成失败"));
                failedItems.add(item);
                failCount++;
            } finally {
                releaseBatchItemLock(taskId, lockKey, itemLockToken);
            }
        }

        settleFormBatchDispatchCycle(taskId, userId, TASK_TYPE_FORM_CARD_IMAGE_BATCH, dispatchToken);
        return buildBatchResultJson(total, successCount, failCount, successItems, failedItems);
    }

    private Map<String, Object> executeSingleCardImageInternal(
            Long parentTaskId,
            Long imageId,
            String agentCode,
            String resolvedModelCode,
            String resolvedResolution,
            String resolvedAspectRatio,
            Long userId,
            String expectedTraceId) {
        CardImageValidated v = validateSingleCardImage(imageId, userId);
        RightHandRolePropSceneFormImage sourceImage = v.sourceImage;
        RightHandRolePropSceneForm form = v.form;
        RightHandRolePropScene asset = v.asset;
        String modelCode = resolvedModelCode;
        CardImageMediaBillingPlan mediaPlan = buildCardImageMediaBillingPlan(
                parentTaskId, v, agentCode, modelCode, resolvedResolution, resolvedAspectRatio, userId);
        MediaImageGenerateRequest imageRequest = mediaPlan.request();
        String finalPrompt = mediaPlan.finalPrompt();
        List<String> refImageList = mediaPlan.referenceImages();

        MediaTaskResponse imageResponse = batchParentSubmissionGuard.executeManagedTask(
                parentTaskId, expectedTraceId, () -> mediaGenerationService.generateImage(imageRequest));
        return batchParentSubmissionGuard.executeManagedBusinessCommit(parentTaskId, expectedTraceId, () -> {
            String cardImageUrl = resolveImageUrl(imageResponse, modelCode);
            if (StrUtil.isBlank(cardImageUrl)) {
                log.error("设定卡生成失败，图片URL为空: imageId={}", imageId);
                throw new ServiceException("图片生成失败");
            }
            Long cardImageId = persistCardFormImage(
                    form,
                    asset,
                    cardImageUrl,
                    finalPrompt,
                    refImageList,
                    sourceImage.getSourceType(),
                    parentTaskId,
                    userId);
            Map<String, Object> resultMap = new LinkedHashMap<>();
            resultMap.put("sourceImageId", imageId);
            resultMap.put("imageId", imageId);
            resultMap.put("cardImageId", cardImageId);
            resultMap.put("cardImageUrl", toClientMediaUrl(cardImageUrl));
            resultMap.put("formId", form.getId());
            return resultMap;
        });
    }

    private CardImageMediaBillingPlan buildCardImageMediaBillingPlan(
            Long bizTaskId,
            CardImageValidated validated,
            String agentCode,
            String modelCode,
            String resolution,
            String aspectRatio,
            Long userId) {
        AiModelConfigVo modelConfig = aiModelConfigService.selectForBusiness(
                modelCode, helper.businessFunctionForAgent(agentCode), "image_to_image");
        ModelCapabilityResolver.ImageSizeSpec sizeSpec =
                ModelCapabilityResolver.resolveImageSpec(modelConfig, resolution, aspectRatio);
        String finalPrompt = buildCardImagePrompt(validated.project, sizeSpec.aspectRatio(), agentCode);
        if (StrUtil.isBlank(finalPrompt)) {
            throw new ServiceException("模板异常");
        }
        String sourceUrl = mediaUrlResolver.toFullUrl(validated.sourceImage.getImageUrl());
        List<String> referenceImages = sanitizeReferenceImages(List.of(sourceUrl), validated.form.getId());

        MediaImageGenerateRequest request = new MediaImageGenerateRequest();
        request.setModelName(modelConfig.getModelCode());
        request.setBusinessFuncCode(helper.businessFunctionForAgent(agentCode));
        request.setCapabilityCode(modelConfig.getCapabilityCode());
        request.setUserId(userId);
        request.setPrompt(finalPrompt);
        request.setTaskPromptDigest(buildCardImagePromptDigest(validated.project, sizeSpec.aspectRatio()));
        Map<String, Object> options = new HashMap<>();
        if (referenceImages.size() == 1) {
            request.setReferenceImageUrl(referenceImages.get(0));
        } else if (referenceImages.size() > 1) {
            options.put("referenceImages", referenceImages);
        }
        options.put("force_single", true);
        if (StrUtil.isNotBlank(sizeSpec.aspectRatio())) {
            options.put("aspect_ratio", sizeSpec.aspectRatio());
        }
        request.setOptions(options);
        request.setSize(sizeSpec.size());
        request.setExpectedImageCount(1);
        request.setBizTaskId(bizTaskId);
        request.setBizTaskType(TASK_TYPE_FORM_CARD_IMAGE_BATCH);
        agentDefaultParamsApplier.applyToImage(new AgentModelDefault(modelCode), request, modelConfig);
        return new CardImageMediaBillingPlan(request, finalPrompt, List.copyOf(referenceImages));
    }

    private record CardImageMediaBillingPlan(
            MediaImageGenerateRequest request, String finalPrompt, List<String> referenceImages) {}

    private static class CardImageValidated {
        Long imageId;
        RightHandRolePropSceneFormImage sourceImage;
        RightHandRolePropSceneForm form;
        RightHandRolePropScene asset;
        RightHandComicProject project;
    }

    private String buildCardImagePrompt(RightHandComicProject project, String aspectRatio) {
        return buildCardImagePrompt(project, aspectRatio, null);
    }

    private String buildCardImagePrompt(RightHandComicProject project, String aspectRatio, String agentCode) {
        String effectiveAspectRatio = StrUtil.blankToDefault(aspectRatio, "16:9");
        String promptName = StrUtil.blankToDefault(agentCode, PROMPT_NAME_CHARACTER_FORM_IMAGE_BUILDER);
        String template = StrUtil.blankToDefault(helper.loadPromptByNameReadOnly(promptName), "")
                .replace("{aspect_ratio}", effectiveAspectRatio)
                .replace("21:9", effectiveAspectRatio)
                .replace("21：9", effectiveAspectRatio);

        String artStylePrompt = projectStyleSnapshotService.resolveCharacterPrompt(project);

        StringBuilder sb = new StringBuilder(template);
        if (sb.length() > 0 && !sb.toString().endsWith("\n")) {
            sb.append("\n");
        }
        sb.append("画布比例：")
                .append(effectiveAspectRatio)
                .append("（以本次生成配置为唯一标准，模板中的其他比例描述无效）\n")
                .append("[art_style_prompt]\n")
                .append(artStylePrompt);

        return sb.toString();
    }

    private String buildCardImagePromptDigest(RightHandComicProject project, String aspectRatio) {
        String artStylePrompt =
                Objects.nonNull(project) ? StrUtil.blankToDefault(project.getVideoStyleValue(), "") : "";
        return new StringBuilder()
                .append("[aspect_ratio]\n")
                .append(StrUtil.blankToDefault(aspectRatio, "16:9"))
                .append("\n[art_style_prompt]\n")
                .append(artStylePrompt)
                .toString();
    }

    private String buildFormImagePromptDigest(RightHandRolePropScene asset, RightHandRolePropSceneForm form) {
        String assetType = asset == null ? "" : StrUtil.blankToDefault(asset.getAssetType(), "");
        String assetName = asset == null ? "" : StrUtil.blankToDefault(asset.getName(), "");
        String promptText = form == null ? "" : StrUtil.blankToDefault(form.getPromptText(), "");

        StringBuilder sb = new StringBuilder();
        sb.append("[asset_type]\n").append(assetType);
        sb.append("\n[asset_name]\n").append(assetName);
        if (Objects.equals(ASSET_TYPE_CHARACTER, assetType)) {
            String descriptions = resolveCharacterDescriptions(promptText);
            RightHandComicProject project =
                    asset == null ? null : projectService.selectRightHandComicProjectById(asset.getProjectId());
            String artStylePrompt =
                    Objects.nonNull(project) ? StrUtil.blankToDefault(project.getVideoStyleValue(), "") : "";
            sb.append("\n[art_style_prompt]\n").append(artStylePrompt);
            sb.append("\n[form_prompt_text]\n").append(StrUtil.blankToDefault(descriptions, ""));
        } else {
            String stylistPrompt = extractPromptFromStylistJsonForDigest(promptText);
            sb.append("\n[form_prompt_text]\n").append(StrUtil.blankToDefault(stylistPrompt, ""));
        }
        return sb.toString();
    }

    private Long persistCardFormImage(
            RightHandRolePropSceneForm form,
            RightHandRolePropScene asset,
            String cardImageUrl,
            String finalPrompt,
            List<String> effectiveRefImages,
            String sourceImageType,
            Long taskId,
            Long userId) {
        LambdaQueryWrapper<RightHandRolePropSceneFormImage> existsQuery = Wrappers.lambdaQuery();
        existsQuery.eq(RightHandRolePropSceneFormImage::getFormId, form.getId());
        existsQuery.eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL);
        existsQuery.select(RightHandRolePropSceneFormImage::getId);
        long existingCount = rpsFormImageService.count(existsQuery);

        String referenceImagesJson = null;
        if (CollectionUtil.isNotEmpty(effectiveRefImages)) {
            try {
                referenceImagesJson = OBJECT_MAPPER.writeValueAsString(effectiveRefImages);
            } catch (Exception e) {
                log.warn("设定卡参考图序列化失败: formId={}, taskId={}, err={}", form.getId(), taskId, e.getMessage());
            }
        }

        RightHandRolePropSceneFormImage img = new RightHandRolePropSceneFormImage();
        img.setFormId(form.getId());
        img.setAssetId(form.getAssetId());
        img.setProjectId(form.getProjectId());
        img.setEpisodeId(form.getEpisodeId());
        img.setUserId(userId);
        String assetName = Objects.nonNull(asset) && StrUtil.isNotBlank(asset.getName()) ? asset.getName() : "资产";
        img.setName(assetName + CHARACTER_FORM_IMAGE_NAME_SUFFIX);
        img.setImageUrl(cardImageUrl);
        img.setSourceType("ai_builder");
        img.setDescriptionIndex(0);
        img.setPromptSnapshot(finalPrompt);
        img.setReferenceImages(referenceImagesJson);
        img.setBatchNo(Objects.nonNull(taskId) ? String.valueOf(taskId) : null);
        img.setSortOrder((int) existingCount);
        img.setIsUse(resolveCardImageInitialIsUse(sourceImageType));
        img.setImageStatus("completed");
        img.setDelFlag(DEL_FLAG_NORMAL);
        img.setCreateTime(DateUtils.getNowDate());
        img.setCreateBy(String.valueOf(userId));
        formImageSelectionService.saveGeneratedImage(img, userId, true);

        return img.getId();
    }

    static int resolveCardImageInitialIsUse(String sourceImageType) {
        return Objects.equals("upload", sourceImageType) ? 0 : 1;
    }

    private Long persistAutoGeneratedFormImage(
            RightHandRolePropSceneForm form,
            RightHandRolePropScene asset,
            String imageUrl,
            String finalPrompt,
            List<String> effectiveRefImages,
            Long taskId,
            Long userId) {
        com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<
                        cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneFormImage>
                existsQuery = Wrappers.lambdaQuery();
        existsQuery.eq(
                cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneFormImage::getFormId,
                form.getId());
        existsQuery.eq(
                cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneFormImage::getDelFlag,
                DEL_FLAG_NORMAL);
        existsQuery.select(cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneFormImage::getId);
        long existingCount = rpsFormImageService.count(existsQuery);

        String referenceImagesJson = null;
        if (CollectionUtil.isNotEmpty(effectiveRefImages)) {
            try {
                referenceImagesJson = OBJECT_MAPPER.writeValueAsString(effectiveRefImages);
            } catch (Exception e) {
                log.warn("形态图参考图序列化失败: formId={}, taskId={}, err={}", form.getId(), taskId, e.getMessage());
            }
        }

        cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneFormImage img =
                new cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneFormImage();
        img.setFormId(form.getId());
        img.setAssetId(form.getAssetId());
        img.setProjectId(form.getProjectId());
        img.setEpisodeId(form.getEpisodeId());
        img.setUserId(userId);
        String formName = StrUtil.isNotBlank(form.getName()) ? form.getName() : "形态";
        if (Objects.equals(ASSET_TYPE_CHARACTER, asset.getAssetType())
                && !StrUtil.endWith(formName, CHARACTER_FORM_IMAGE_NAME_SUFFIX)) {
            formName += CHARACTER_FORM_IMAGE_NAME_SUFFIX;
        }
        img.setName(formName);
        img.setImageUrl(imageUrl);
        img.setSourceType("ai_auto");
        img.setDescriptionIndex(0);
        img.setPromptSnapshot(finalPrompt);
        img.setReferenceImages(referenceImagesJson);
        img.setBatchNo(Objects.nonNull(taskId) ? String.valueOf(taskId) : null);
        img.setSortOrder((int) existingCount);
        img.setImageStatus("completed");
        img.setDelFlag(DEL_FLAG_NORMAL);
        img.setCreateTime(DateUtils.getNowDate());
        img.setCreateBy(String.valueOf(userId));
        formImageSelectionService.saveGeneratedImage(img, userId, true);

        return img.getId();
    }

    private List<String> sanitizeReferenceImages(List<String> rawImages, Long formId) {
        if (CollectionUtil.isEmpty(rawImages)) {
            return null;
        }
        List<String> result = new ArrayList<>(rawImages.size());
        for (String url : rawImages) {
            if (StrUtil.isBlank(url)) {
                log.warn("剔除空参考图 URL: formId={}", formId);
                continue;
            }
            String trimmed = url.trim();
            String lower = trimmed.toLowerCase();
            if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
                log.warn("剔除非法参考图 URL（非 http/https）: formId={}, url={}", formId, trimmed);
                continue;
            }
            result.add(trimmed);
        }
        return result.isEmpty() ? null : result;
    }

    private static final long IMAGE_POLL_TIMEOUT_SECONDS = 180L;
    private static final long IMAGE_POLL_INTERVAL_SECONDS = 5L;

    private String resolveImageUrl(MediaTaskResponse imageResponse, String modelCode) {
        if (Objects.isNull(imageResponse)) {
            throw new ServiceException("图片生成失败");
        }

        if (Objects.equals(TASK_STATUS_SUCCEEDED, imageResponse.getStatus())) {
            if (StrUtil.isBlank(imageResponse.getOssUrl())) {
                log.error(
                        "图片同步成功但 ossUrl 为空: mediaTaskId={}, originUrl={}",
                        imageResponse.getTaskId(),
                        imageResponse.getOriginUrl());
                throw new ServiceException("保存失败，请重试");
            }
            return imageResponse.getOssUrl();
        }

        if (!IMAGE_IN_PROGRESS_STATUSES.contains(imageResponse.getStatus())) {
            String errorMsg = imageResponse.getErrorMessage();
            log.error(
                    "形态图生成失败: mediaTaskId={}, status={}, error={}",
                    imageResponse.getTaskId(),
                    imageResponse.getStatus(),
                    errorMsg);
            throw formImageMediaFailure(imageResponse);
        }

        Long mediaTaskId = imageResponse.getTaskId();
        if (mediaTaskId == null) {
            log.error("异步图片任务缺少 taskId, 无法轮询");
            throw new ServiceException("图片生成失败");
        }

        log.info("图片异步生成中, 开始轮询远端: mediaTaskId={}", mediaTaskId);
        long deadline = System.currentTimeMillis() + IMAGE_POLL_TIMEOUT_SECONDS * 1000L;

        while (System.currentTimeMillis() < deadline) {
            try {
                Thread.sleep(IMAGE_POLL_INTERVAL_SECONDS * 1000L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new ServiceException("图片生成被中断");
            }

            MediaTaskResponse polled = mediaGenerationService.queryTaskRefresh(mediaTaskId);
            if (Objects.isNull(polled)) {
                log.error("轮询图片任务返回空: mediaTaskId={}", mediaTaskId);
                throw new ServiceException("图片生成失败");
            }

            if (Objects.equals(TASK_STATUS_SUCCEEDED, polled.getStatus())) {
                if (StrUtil.isBlank(polled.getOssUrl())) {
                    log.warn(
                            "异步图片成功但 ossUrl 暂空，等待下一轮持久化: mediaTaskId={}, originUrl={}",
                            mediaTaskId,
                            polled.getOriginUrl());
                    continue;
                }
                log.info("异步图片生成成功: mediaTaskId={}, url={}", mediaTaskId, polled.getOssUrl());
                return polled.getOssUrl();
            }
            if ("FAILED".equals(polled.getStatus())) {
                String errorMsg = polled.getErrorMessage();
                log.error("异步图片生成失败: mediaTaskId={}, error={}", mediaTaskId, errorMsg);
                throw formImageMediaFailure(polled);
            }
        }

        log.error("异步图片生成超时: mediaTaskId={}, timeout={}s", mediaTaskId, IMAGE_POLL_TIMEOUT_SECONDS);
        throw new ServiceException("图片生成超时");
    }

    private ServiceException formImageMediaFailure(MediaTaskResponse response) {
        if (Objects.nonNull(response) && StrUtil.isNotBlank(response.getErrorCode())) {
            try {
                return TaskErrorPresentation.fromCode(
                        TaskErrorCode.valueOf(response.getErrorCode()), response.getUserMessage());
            } catch (IllegalArgumentException ignored) {
                log.warn("形态图媒体任务错误码未识别: errorCode={}", response.getErrorCode());
            }
        }
        return TaskErrorPresentation.toServiceException(
                Objects.isNull(response) ? null : response.getErrorMessage(), "图片生成失败");
    }

    private String buildFormImagePrompt(
            RightHandComicProject project, RightHandRolePropScene asset, RightHandRolePropSceneForm form) {
        return buildFormImagePrompt(project, asset, form, null, null);
    }

    private String buildFormImagePrompt(
            RightHandComicProject project,
            RightHandRolePropScene asset,
            RightHandRolePropSceneForm form,
            String agentCode,
            String aspectRatio) {
        String assetType = asset.getAssetType();
        if (Objects.equals(ASSET_TYPE_CHARACTER, assetType)) {
            return buildCharacterFormImagePrompt(project, asset, form, agentCode, aspectRatio);
        }
        if (Objects.equals(ASSET_TYPE_SCENE, assetType)) {
            return buildSceneFormImagePrompt(project, asset, form);
        }
        if (Objects.equals(ASSET_TYPE_PROP, assetType)) {
            return buildPropFormImagePrompt(project, asset, form);
        }
        log.info("形态图生成失败，资产类型不支持: assetType={}, assetId={}", assetType, asset.getId());
        throw new ServiceException("类型不支持");
    }

    private static String mapAssetTypeToFormGenerateLogicalType(String assetType) {
        if (Objects.equals(ASSET_TYPE_CHARACTER, assetType)) {
            return BatchTaskLogicalType.FORM_GENERATE_CHARACTER_BATCH;
        }
        if (Objects.equals(ASSET_TYPE_SCENE, assetType)) {
            return BatchTaskLogicalType.FORM_GENERATE_SCENE_BATCH;
        }
        if (Objects.equals(ASSET_TYPE_PROP, assetType)) {
            return BatchTaskLogicalType.FORM_GENERATE_PROP_BATCH;
        }
        log.error("形态生成逻辑槽映射失败: assetType={}", assetType);
        throw new ServiceException("类型不支持");
    }

    private static String mapAssetTypeToFormImageLogicalType(String assetType) {
        if (Objects.equals(ASSET_TYPE_CHARACTER, assetType)) {
            return BatchTaskLogicalType.FORM_IMAGE_CHARACTER_BATCH;
        }
        if (Objects.equals(ASSET_TYPE_SCENE, assetType)) {
            return BatchTaskLogicalType.FORM_IMAGE_SCENE_BATCH;
        }
        if (Objects.equals(ASSET_TYPE_PROP, assetType)) {
            return BatchTaskLogicalType.FORM_IMAGE_PROP_BATCH;
        }
        log.error("形态图逻辑槽映射失败: assetType={}", assetType);
        throw new ServiceException("类型不支持");
    }

    private String buildCharacterFormImagePrompt(
            RightHandComicProject project, RightHandRolePropScene asset, RightHandRolePropSceneForm form) {
        return buildCharacterFormImagePrompt(project, asset, form, null, null);
    }

    private String buildCharacterFormImagePrompt(
            RightHandComicProject project,
            RightHandRolePropScene asset,
            RightHandRolePropSceneForm form,
            String agentCode,
            String aspectRatio) {
        String promptName = StrUtil.blankToDefault(agentCode, PROMPT_NAME_CHARACTER_FORM_IMAGE);
        String effectiveAspectRatio = StrUtil.trimToEmpty(aspectRatio);
        String template = StrUtil.blankToDefault(helper.loadPromptByNameReadOnly(promptName), "")
                .replace("{aspect_ratio}", effectiveAspectRatio);
        if (StrUtil.isNotBlank(effectiveAspectRatio)) {
            template = template.replace("21:9", effectiveAspectRatio).replace("21：9", effectiveAspectRatio);
        }

        String artStylePrompt = projectStyleSnapshotService.resolveCharacterPrompt(project);
        String formPromptText = resolveCharacterDescriptions(form.getPromptText());

        StringBuilder sb = new StringBuilder(StrUtil.blankToDefault(template, ""));
        if (sb.length() > 0 && !sb.toString().endsWith("\n")) {
            sb.append("\n");
        }
        sb.append("人物提示词：").append("\n").append(formPromptText).append(CHARACTER_FORM_IMAGE_LAYOUT_CONSTRAINT);
        if (StrUtil.isNotBlank(effectiveAspectRatio)) {
            sb.append("\n画布比例：").append(effectiveAspectRatio).append("（以本次生成配置为准）");
        }
        if (sb.length() > 0 && !sb.toString().endsWith("\n")) {
            sb.append("\n");
        }
        sb.append("[art_style_prompt]\n").append(artStylePrompt);

        return sb.toString();
    }

    private String resolveProjectArtStyleName(RightHandComicProject project) {
        if (Objects.isNull(project)) {
            return "";
        }
        String styleType = project.getVideoStyleType();
        if (StrUtil.isBlank(styleType)) {
            return "";
        }
        String trimmed = styleType.trim();
        if (Objects.equals("official", trimmed)
                || Objects.equals("custom", trimmed)
                || Objects.equals("ai_gen", trimmed)) {
            return "";
        }
        if (trimmed.length() < 2 || trimmed.matches("\\d+")) {
            return "";
        }
        return trimmed;
    }

    private String resolveCharacterDescriptions(String promptText) {
        if (StrUtil.isBlank(promptText)) {
            return "";
        }
        String trimmed = promptText.trim();
        if (!trimmed.startsWith("{")) {
            return promptText;
        }
        try {
            com.fasterxml.jackson.databind.JsonNode root = OBJECT_MAPPER.readTree(trimmed);
            com.fasterxml.jackson.databind.JsonNode descs = root.path("descriptions");
            if (descs.isTextual() && StrUtil.isNotBlank(descs.asText())) {
                return descs.asText();
            }
            if (descs.isArray() && descs.size() > 0) {
                String first = descs.get(0).asText("");
                return StrUtil.isNotBlank(first) ? first : promptText;
            }
        } catch (Exception e) {
            log.warn("解析角色 prompt_text.descriptions 失败，按原文兜底: err={}", e.getMessage());
        }
        return promptText;
    }

    private Map<String, String> parseScenePromptContext(String promptText, RightHandRolePropScene asset) {
        Map<String, String> ctx = new LinkedHashMap<>();
        ctx.put("name", StrUtil.blankToDefault(Objects.nonNull(asset) ? asset.getName() : null, ""));
        ctx.put("summary", StrUtil.blankToDefault(Objects.nonNull(asset) ? asset.getSummary() : null, ""));
        ctx.put("introduction", StrUtil.blankToDefault(Objects.nonNull(asset) ? asset.getIntroduction() : null, ""));
        int fallbackHasCrowd = Objects.nonNull(asset) && Objects.nonNull(asset.getHasCrowd()) ? asset.getHasCrowd() : 0;
        ctx.put("has_crowd", String.valueOf(fallbackHasCrowd));
        ctx.put(
                "crowd_description",
                StrUtil.blankToDefault(Objects.nonNull(asset) ? asset.getCrowdDescription() : null, ""));
        ctx.put(
                "available_slots",
                StrUtil.blankToDefault(Objects.nonNull(asset) ? asset.getAvailableSlots() : null, ""));
        ctx.put("scene_context", "");
        if (StrUtil.isNotBlank(promptText) && promptText.trim().startsWith("{")) {
            try {
                com.fasterxml.jackson.databind.JsonNode root = OBJECT_MAPPER.readTree(promptText.trim());
                overrideIfPresent(ctx, root, "name");
                overrideIfPresent(ctx, root, "summary");
                overrideIfPresent(ctx, root, "introduction");
                overrideIfPresent(ctx, root, "crowd_description");
                overrideIfPresent(ctx, root, "scene_context");
                com.fasterxml.jackson.databind.JsonNode hcNode = root.get("has_crowd");
                if (Objects.nonNull(hcNode) && hcNode.isNumber()) {
                    ctx.put("has_crowd", String.valueOf(hcNode.intValue()));
                }
                com.fasterxml.jackson.databind.JsonNode slotsNode = root.get("available_slots");
                if (Objects.nonNull(slotsNode) && slotsNode.isArray() && !slotsNode.isEmpty()) {
                    ctx.put("available_slots", slotsNode.toString());
                }
            } catch (Exception e) {
                log.warn("解析场景 prompt_text 上下文失败，使用主资产兜底: err={}", e.getMessage());
            }
        } else if (StrUtil.isNotBlank(promptText)) {
            ctx.put("introduction", promptText);
        }
        return ctx;
    }

    private Map<String, String> parsePropPromptContext(String promptText, RightHandRolePropScene asset) {
        Map<String, String> ctx = new LinkedHashMap<>();
        ctx.put("name", StrUtil.blankToDefault(Objects.nonNull(asset) ? asset.getName() : null, ""));
        ctx.put("summary", StrUtil.blankToDefault(Objects.nonNull(asset) ? asset.getSummary() : null, ""));
        ctx.put("introduction", StrUtil.blankToDefault(Objects.nonNull(asset) ? asset.getIntroduction() : null, ""));
        if (StrUtil.isNotBlank(promptText) && promptText.trim().startsWith("{")) {
            try {
                com.fasterxml.jackson.databind.JsonNode root = OBJECT_MAPPER.readTree(promptText.trim());
                overrideIfPresent(ctx, root, "name");
                overrideIfPresent(ctx, root, "summary");
                overrideIfPresent(ctx, root, "introduction");
            } catch (Exception e) {
                log.warn("解析道具 prompt_text 上下文失败，使用主资产兜底: err={}", e.getMessage());
            }
        } else if (StrUtil.isNotBlank(promptText)) {
            ctx.put("introduction", promptText);
        }
        return ctx;
    }

    private void overrideIfPresent(Map<String, String> ctx, com.fasterxml.jackson.databind.JsonNode root, String key) {
        com.fasterxml.jackson.databind.JsonNode node = root.get(key);
        if (Objects.nonNull(node) && node.isTextual() && StrUtil.isNotBlank(node.asText())) {
            ctx.put(key, node.asText());
        }
    }

    private String buildSceneFormImagePrompt(
            RightHandComicProject project, RightHandRolePropScene asset, RightHandRolePropSceneForm form) {
        String template = helper.loadPromptByNameReadOnly(PROMPT_NAME_SCENE_IMAGE);
        String rawPromptText = Objects.nonNull(form) ? form.getPromptText() : null;
        String assetName = Objects.nonNull(asset) ? StrUtil.blankToDefault(asset.getName(), "") : "";

        String stylistPrompt;
        try {
            stylistPrompt = extractPromptFromStylistJson(rawPromptText);
        } catch (Exception e) {
            log.error(
                    "场景出图 stylist prompt 提取失败: formId={}, assetId={}, assetName={}, err={}, promptLen={}",
                    Objects.nonNull(form) ? form.getId() : null,
                    Objects.nonNull(asset) ? asset.getId() : null,
                    assetName,
                    e.getMessage(),
                    StrUtil.length(rawPromptText));
            throw TaskErrorPresentation.toServiceException(e.getMessage(), "场景描述异常");
        }

        Map<String, String> variables = new LinkedHashMap<>();
        variables.put("asset_name", assetName);
        variables.put("form_prompt_text", stylistPrompt);
        return helper.substituteVariables(template, variables);
    }

    private String buildSceneContextFromProfile(RightHandRolePropScene asset) {
        if (Objects.isNull(asset) || StrUtil.isBlank(asset.getProfileData())) {
            return "";
        }
        try {
            com.fasterxml.jackson.databind.JsonNode root = OBJECT_MAPPER.readTree(asset.getProfileData());
            if (Objects.isNull(root) || !root.isObject()) {
                return "";
            }
            String[] keys =
                    new String[] {"era_coordinate", "time_of_day", "date_coordinate", "weather", "environment_type"};
            List<String> parts = new ArrayList<>(keys.length);
            for (String key : keys) {
                com.fasterxml.jackson.databind.JsonNode node = root.get(key);
                if (Objects.nonNull(node) && node.isTextual()) {
                    String val = node.asText("").trim();
                    if (StrUtil.isNotBlank(val)) {
                        parts.add(val);
                    }
                }
            }
            return parts.isEmpty() ? "" : String.join(",", parts);
        } catch (Exception e) {
            log.warn(
                    "拼装 scene_context 失败，降级为空串: assetId={}, err={}",
                    Objects.nonNull(asset) ? asset.getId() : null,
                    e.getMessage());
            return "";
        }
    }

    private String resolveSceneAspectRatio(RightHandComicProject project) {
        final String defaultRatio = "16:9";
        final Set<String> allowed = Set.of("9:16", "3:4", "4:3", "1:1", "16:9", "21:9");
        if (Objects.isNull(project) || StrUtil.isBlank(project.getAspectRatio())) {
            return defaultRatio;
        }
        String val = project.getAspectRatio().trim();
        return allowed.contains(val) ? val : defaultRatio;
    }

    private String buildPropFormImagePrompt(
            RightHandComicProject project, RightHandRolePropScene asset, RightHandRolePropSceneForm form) {
        String template = helper.loadPromptByNameReadOnly(PROMPT_NAME_PROP_IMAGE);
        String rawPromptText = Objects.nonNull(form) ? form.getPromptText() : null;
        String assetName = Objects.nonNull(asset) ? StrUtil.blankToDefault(asset.getName(), "") : "";

        String stylistPrompt;
        try {
            stylistPrompt = extractPromptFromStylistJson(rawPromptText);
        } catch (Exception e) {
            log.error(
                    "道具出图 stylist prompt 提取失败: formId={}, assetId={}, assetName={}, err={}, promptLen={}",
                    Objects.nonNull(form) ? form.getId() : null,
                    Objects.nonNull(asset) ? asset.getId() : null,
                    assetName,
                    e.getMessage(),
                    StrUtil.length(rawPromptText));
            throw TaskErrorPresentation.toServiceException(e.getMessage(), "道具描述异常");
        }

        Map<String, String> variables = new LinkedHashMap<>();
        variables.put("asset_name", assetName);
        variables.put("form_prompt_text", stylistPrompt);
        return helper.substituteVariables(template, variables);
    }

    private String resolvePromptRemarkByAssetType(String assetType) {
        if (Objects.equals(ASSET_TYPE_CHARACTER, assetType)) {
            return PROMPT_NAME_CHARACTER_FORM_IMAGE;
        }
        if (Objects.equals(ASSET_TYPE_SCENE, assetType)) {
            return PROMPT_NAME_SCENE_IMAGE;
        }
        if (Objects.equals(ASSET_TYPE_PROP, assetType)) {
            return PROMPT_NAME_PROP_IMAGE;
        }
        return null;
    }

    private String resolvePromptSuffixByAssetType(String assetType) {
        if (Objects.equals(ASSET_TYPE_CHARACTER, assetType)) {
            return CHARACTER_PROMPT_SUFFIX;
        }
        if (Objects.equals(ASSET_TYPE_SCENE, assetType)) {
            return LOCATION_SPATIAL_SUFFIX;
        }
        if (Objects.equals(ASSET_TYPE_PROP, assetType)) {
            return PROP_PROMPT_SUFFIX;
        }
        return "";
    }

    private String resolveProjectArtStylePrompt(RightHandComicProject project) {
        if (Objects.isNull(project)) {
            return "";
        }
        String styleValue = project.getVideoStyleValue();
        if (StrUtil.isBlank(styleValue)) {
            return "";
        }
        String styleType = project.getVideoStyleType();

        if (Objects.equals("custom", styleType)) {
            String trimmed = styleValue.trim();
            String lower = trimmed.toLowerCase();
            if (lower.startsWith("http://") || lower.startsWith("https://")) {
                return "";
            }
            if (trimmed.length() < 2 || trimmed.matches("\\d+")) {
                log.info(
                        "custom 画风值非有效提示词，按空串处理: projectId={}, styleValueLen={}",
                        project.getId(),
                        StrUtil.length(styleValue));
                return "";
            }
        }
        if (Objects.equals("official", styleType)) {
            LambdaQueryWrapper<RightHandPromptLib> wrapper = Wrappers.lambdaQuery();
            wrapper.select(RightHandPromptLib::getPromptContent);
            wrapper.eq(RightHandPromptLib::getPromptName, styleValue);
            wrapper.eq(RightHandPromptLib::getDelFlag, "0");
            wrapper.eq(RightHandPromptLib::getStatus, "0");
            wrapper.last("LIMIT 1");
            RightHandPromptLib promptLib = promptLibService.getOne(wrapper, false);
            if (Objects.nonNull(promptLib) && StrUtil.isNotBlank(promptLib.getPromptContent())) {
                return promptLib.getPromptContent();
            }
            log.warn("历史项目官方画风提示词未命中 right_hand_prompt_lib: promptNameLen={}", StrUtil.length(styleValue));
            return styleValue;
        }

        return styleValue;
    }

    private String appendArtStyleAndSuffix(String body, String artStyle, String suffix) {
        StringBuilder sb = new StringBuilder(StrUtil.blankToDefault(body, ""));
        if (StrUtil.isNotBlank(artStyle) && !sb.toString().contains(artStyle)) {
            sb.append("，画风：").append(artStyle);
        }
        if (StrUtil.isNotBlank(suffix) && !sb.toString().contains(suffix)) {
            sb.append(suffix);
        }
        return sb.toString();
    }
}
