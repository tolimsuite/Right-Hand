package cn.tolim.righthand.application.core.rps.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.convert.Convert;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.billing.dto.BillingCalcResult;
import cn.tolim.righthand.application.core.billing.dto.BillingInput;
import cn.tolim.righthand.application.core.billing.enums.BillingConstants;
import cn.tolim.righthand.application.core.billing.error.BillingBalanceErrors;
import cn.tolim.righthand.application.core.billing.model.BillingSnapshot;
import cn.tolim.righthand.application.core.billing.service.BillingAmountCalculator;
import cn.tolim.righthand.application.core.billing.service.BillingPriceMultiplierService;
import cn.tolim.righthand.application.core.billing.service.BillingQuoteAssembler;
import cn.tolim.righthand.application.core.billing.service.BillingRecordMetadataService;
import cn.tolim.righthand.application.core.billing.service.IAccountUpdateService;
import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.common.error.TaskErrorPresentation;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.enums.StoryboardShotDensityEnum;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandConfig;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropScene;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneForm;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneFormImage;
import cn.tolim.righthand.application.core.platform.domain.RightHandScenePlot;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboardBatch;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboardShotGroupPlan;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskService;
import cn.tolim.righthand.application.core.platform.service.IRightHandGenRecordService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormImageService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneService;
import cn.tolim.righthand.application.core.platform.service.IRightHandScenePlotService;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardBatchService;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardService;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardShotGroupPlanService;
import cn.tolim.righthand.application.core.rps.dto.AssetExtractTaskVO;
import cn.tolim.righthand.application.core.rps.dto.StoryboardScriptBatchRequest;
import cn.tolim.righthand.application.core.rps.helper.AssetExtractHelper;
import cn.tolim.righthand.application.core.rps.helper.ProjectGenerateLockGuard;
import cn.tolim.righthand.application.core.rps.helper.StoryboardDirectRefundExecutor;
import cn.tolim.righthand.application.core.rps.helper.StoryboardDirectTaskSnapshotValidator;
import cn.tolim.righthand.application.core.rps.helper.StoryboardDirectWritePolicy;
import cn.tolim.righthand.application.core.rps.helper.StoryboardResumeBillingExecutor;
import cn.tolim.righthand.application.core.rps.helper.StoryboardSceneEnvelopeParser;
import cn.tolim.righthand.application.core.rps.helper.StoryboardSceneEnvelopeParser.SceneEnvelope;
import cn.tolim.righthand.application.core.rps.helper.StoryboardScriptBatchPlanner;
import cn.tolim.righthand.application.core.rps.helper.StoryboardScriptBatchPlanner.BatchPlanItem;
import cn.tolim.righthand.application.core.rps.helper.StoryboardScriptCoveragePlanner;
import cn.tolim.righthand.application.core.rps.helper.StoryboardScriptCoveragePlanner.CoverageBatch;
import cn.tolim.righthand.application.core.rps.helper.StoryboardScriptCoveragePlanner.CoveragePlan;
import cn.tolim.righthand.application.core.rps.helper.StoryboardSelectiveTimelinePlanner;
import cn.tolim.righthand.application.core.rps.helper.StoryboardShotGroupPlanParser;
import cn.tolim.righthand.application.core.rps.helper.StoryboardShotGroupSplitPromptBuilder;
import cn.tolim.righthand.application.core.rps.helper.StoryboardTimelineNumbering;
import cn.tolim.righthand.application.core.rps.helper.StoryboardWriterContentParser;
import cn.tolim.righthand.application.core.rps.queue.BatchParentSubmissionGuard;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskLogicalType;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskSlotReservation;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskSlotService;
import cn.tolim.righthand.application.core.rps.queue.TaskQueueService;
import cn.tolim.righthand.application.core.rps.resolver.ReferenceAssetSanitizer;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardRoleAudioReferenceResolver;
import cn.tolim.righthand.application.core.rps.service.IAssetExtractService;
import cn.tolim.righthand.application.core.rps.service.IExtractBillingService;
import cn.tolim.righthand.application.core.rps.service.IExtractBillingService.ResumeBillingContext;
import cn.tolim.righthand.application.core.rps.service.IExtractBillingService.ResumeTaskMutation;
import cn.tolim.righthand.application.core.rps.service.IStoryboardScriptService;
import cn.tolim.righthand.application.core.rps.sse.AssetExtractSseManager;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
public class StoryboardScriptServiceImpl implements IStoryboardScriptService {
    private static final String DEL_FLAG_NORMAL = "0";
    private static final String DEL_FLAG_DELETED = "1";
    private static final String TASK_STATUS_PENDING = "PENDING";
    private static final String TASK_STATUS_PROCESSING = "PROCESSING";
    private static final String TASK_STATUS_FINALIZING = "FINALIZING";
    private static final String TASK_STATUS_FAILED = "FAILED";
    private static final String TASK_TYPE_STORYBOARD_SCRIPT_BATCH = "storyboard_script_batch";
    private static final String PROMPT_NAME_STORYBOARD_SCRIPT = "right_hand_storyboard_script_extractor";

    private static final String AGENT_CODE_STORYBOARD_WRITER = "right_hand_storyboard_writer";

    private static final String ASSET_TYPE_SCENE = "scene";
    private static final String ASSET_TYPE_CHARACTER = "character";
    private static final String ASSET_TYPE_PROP = "prop";
    private static final String MODEL_TYPE_TEXT = "text";
    private static final Integer GEN_STATUS_SUCCESS = 1;
    private static final String GEN_TYPE_I2V = "i2v";
    private static final String GEN_TYPE_MULTI = "multi";
    private static final String GEN_TYPE_EDGE = "edge";
    private static final String GEN_TYPE_COMPOSE = "compose";
    private static final String GEN_TYPE_UPLOAD_VIDEO = "upload_video";
    private static final int MAX_VIDEO_REFERENCE_COUNT = 3;
    private static final String MQ_TOPIC = "ASSET_EXTRACT_TOPIC";
    private static final String MQ_TAG = "extract";

    private static final Set<String> VALID_MODES;
    private static final String DEFAULT_MODE =
            StoryboardShotDensityEnum.defaultMode().getValue();

    static {
        Set<String> v = new HashSet<>();
        for (StoryboardShotDensityEnum e : StoryboardShotDensityEnum.values()) {
            v.add(e.getValue());
        }
        VALID_MODES = Collections.unmodifiableSet(v);
    }

    private static final String BIZ_TASK_TYPE_STORYBOARD_SCRIPT = "storyboard_script";

    private static final String CONFIG_CATEGORY_STORYBOARD = "storyboard";

    private static final String CONFIG_KEY_SHOT_DENSITY_FLOOR = "shot_density_floor";

    private static final int DEFAULT_CHARS_PER_SHOT = 300;
    private static final double DEFAULT_STANDARD_RATIO = 1.5;
    private static final double DEFAULT_DETAILED_RATIO = 2.0;
    private static final int DEFAULT_MAX_FLOOR = 40;

    private static final String AGENT_CODE_STORYBOARD_SIMPLE = "right_hand_storyboard_script_extractor_simple";

    private static final Set<String> SHOT_FLOOR_AGENT_CODES =
            Set.of(PROMPT_NAME_STORYBOARD_SCRIPT, AGENT_CODE_STORYBOARD_SIMPLE);

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final int MAX_BATCH_SHOTS = 5000;
    private static final int SHOT_GROUP_SPLIT_RETRY_COUNT = 1;
    private static final int SHOT_GROUP_SPLIT_RETRY_OUTPUT_LIMIT = 3000;
    private static final String BATCH_STATUS_PENDING = "PENDING";
    private static final String BATCH_STATUS_PROCESSING = "PROCESSING";
    private static final String BATCH_STATUS_SUCCEEDED = "SUCCEEDED";
    private static final String BATCH_STATUS_FAILED = "FAILED";
    private static final String BATCH_STATUS_CANCELLED = "CANCELLED";

    private static final String BILLING_STATUS_FROZEN = "FROZEN";
    private static final String BILLING_STATUS_SETTLED = "SETTLED";
    private static final String BILLING_STATUS_REFUNDED = "REFUNDED";

    private static final String PLAN_STATUS_PENDING = "PENDING";
    private static final String PLAN_STATUS_PROCESSING = "PROCESSING";
    private static final String PLAN_STATUS_SUCCESS = "SUCCESS";
    private static final String PLAN_STATUS_FAILED = "FAILED";
    private static final String PLAN_STATUS_CANCELLED = "CANCELLED";

    private static final String TASK_STATUS_PARTIAL_FAILED = "PARTIAL_FAILED";
    private static final String TASK_STATUS_CANCELLED = "CANCELLED";
    private static final String TASK_STATUS_SUCCEEDED = "SUCCEEDED";

    private static final String BIZ_TYPE_CREATE = "create";

    private static final int STORYBOARD_SCRIPT_CHUNK_SIZE = 3000;
    private static final int STORYBOARD_CONTINUITY_TAIL_SIZE = 600;
    private static final String DIRECT_SCRIPT_SCENE_FLOW = "directScriptSceneFlow";
    private static final String COVERAGE_PLAN_VERSION = "coveragePlanVersion";
    private static final String COVERAGE_PLAN_HASH = "coveragePlanHash";
    private static final String COVERAGE_BATCH_COUNT = "coverageBatchCount";
    private static final String SCENE_PLOT_SOURCE_STORYBOARD = "storyboard";

    private static final long RESUME_WINDOW_HOURS = 24L;
    private static final List<String> KNOWN_DIRECTION_LABELS = List.of("主视", "反打", "左立面", "右立面");

    private static final String CHARACTER_CARD_NAME_SUFFIX = "_角色设定";

    private static final String FORM_IMAGE_SOURCE_TYPE_BUILDER = "ai_builder";

    private static final int IS_SPLIT_FLAG_YES = 1;
    private static final int IS_SPLIT_FLAG_NO = 0;

    private static final int IS_USE_YES = 1;

    private static final String UNSPLIT_SCENE_USAGE_NOTE = "（整图，2×2 四宫格场景图。引用时请在画面描述里显式点明取哪个方位，并按以下规则使用；"
            + "如所选方位的画面与本镜画面描述里的具体陈设冲突，以画面描述为准）\n"
            + "    - 左上「主视」（图像左上 1/4 区域，横向 0%~50% × 纵向 0%~50%）："
            + "站在场景中心朝正前方平视所见——正面墙体、正对中心点的主要家具与陈设、"
            + "正面方向的门窗或纵深通道。取用要求：本镜背景按该 1/4 区域的空间结构、家具位置、墙面材质、光线方向、整体色调还原。\n"
            + "    - 右上「反打」（图像右上 1/4 区域，横向 50%~100% × 纵向 0%~50%）："
            + "站在场景中心转身 180° 朝正后方平视所见——背后的墙体、回头看到的家具与陈设、可能的进入口或出入门。"
            + "取用要求同上。\n"
            + "    - 左下「左立面」（图像左下 1/4 区域，横向 0%~50% × 纵向 50%~100%）："
            + "站在场景中心向左转 90° 平视所见——左侧墙体、靠左侧布置的家具与陈设、左侧的窗 / 柜 / 通道。"
            + "取用要求同上。\n"
            + "    - 右下「右立面」（图像右下 1/4 区域，横向 50%~100% × 纵向 50%~100%）："
            + "站在场景中心向右转 90° 平视所见——右侧墙体、靠右侧布置的家具与陈设、右侧的窗 / 柜 / 通道。"
            + "取用要求同上。";

    private static final int VOCAB_LOG_PREVIEW_LIMIT = 1200;

    @Autowired
    private RedisCache redisCache;

    @Autowired
    private IRightHandExtractTaskService extractTaskService;

    @Autowired
    private BatchTaskSlotService batchTaskSlotService;

    @Autowired
    private BatchParentSubmissionGuard batchParentSubmissionGuard;

    @Autowired
    private IRightHandComicProjectService projectService;

    @Autowired
    private IRightHandRolePropSceneService rpsService;

    @Autowired
    private IRightHandRolePropSceneFormService rpsFormService;

    @Autowired
    private IRightHandRolePropSceneFormImageService rpsFormImageService;

    @Autowired
    private IRightHandStoryboardService storyboardService;

    @Autowired
    private IRightHandScenePlotService scenePlotService;

    @Autowired
    private IRightHandStoryboardBatchService storyboardBatchService;

    @Autowired
    private StoryboardScriptBatchPlanner batchPlanner;

    @Autowired
    private StoryboardScriptCoveragePlanner coveragePlanner;

    @Autowired
    private StoryboardSceneEnvelopeParser sceneEnvelopeParser;

    @Autowired
    private IRightHandStoryboardShotGroupPlanService shotGroupPlanService;

    @Autowired
    private StoryboardRoleAudioReferenceResolver roleAudioReferenceResolver;

    @Autowired
    private IRightHandGenRecordService rightHandGenRecordService;

    @Autowired
    private StoryboardShotGroupSplitPromptBuilder shotGroupSplitPromptBuilder;

    @Autowired
    private StoryboardShotGroupPlanParser shotGroupPlanParser;

    @Autowired
    private cn.tolim.righthand.application.core.projectgenconfig.service.IProjectGenConfigResolver
            projectGenConfigResolver;

    @Autowired
    private AssetExtractHelper helper;

    @Autowired
    private ProjectGenerateLockGuard projectLockGuard;

    @Autowired
    private AssetExtractSseManager sseManager;

    @Autowired
    private IExtractBillingService extractBillingService;

    @Autowired
    private TaskQueueService taskQueueService;

    @Autowired
    private BillingAmountCalculator billingAmountCalculator;

    @Autowired
    private BillingQuoteAssembler billingQuoteAssembler;

    @Autowired
    private BillingPriceMultiplierService billingPriceMultiplierService;

    @Autowired
    private IAiModelConfigService aiModelConfigService;

    @Autowired
    private IAccountUpdateService accountUpdateService;

    @Autowired
    private BillingRecordMetadataService billingRecordMetadataService;

    @Autowired
    private IAssetExtractService assetExtractService;

    @Autowired
    private cn.tolim.righthand.application.core.rps.queue.DualModeTaskDispatcher dualModeTaskDispatcher;

    @Autowired
    private cn.tolim.righthand.application.core.rps.queue.BatchTaskLocalOrchestrator batchTaskLocalOrchestrator;

    private static final cn.tolim.righthand.application.core.rps.queue.BatchTaskLocalOrchestrator.Spec LOCAL_SPEC =
            new cn.tolim.righthand.application.core.rps.queue.BatchTaskLocalOrchestrator.Spec(
                    "storyboard_script",
                    "初始化分镜脚本批量生成...",
                    "剩余剧本片段已取消",
                    "部分剧本片段生成失败，可续生",
                    TASK_TYPE_STORYBOARD_SCRIPT_BATCH);

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private IRightHandConfigService rightHandConfigService;

    private ScriptSubmissionPlan prepareScriptSubmissionPlan(
            Long projectId,
            Long episodeId,
            Long userId,
            List<Long> requestSceneIds,
            String requestedAgentCode,
            String requestedModelCode,
            String requestedMode,
            Boolean overwrite) {
        if (projectId == null || episodeId == null || userId == null) {
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        if (requestSceneIds != null && requestSceneIds.size() > 100) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.16"));
        }
        String mode = StrUtil.isBlank(requestedMode) ? DEFAULT_MODE : requestedMode;
        if (!VALID_MODES.contains(mode)) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.1"));
        }
        boolean overwriteFlag = Boolean.TRUE.equals(overwrite);
        RightHandComicProject project = projectService.selectRightHandComicProjectById(projectId);
        if (project == null || !Objects.equals(userId, project.getUserId())) {
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.1"));
        }
        cn.tolim.righthand.application.core.projectgenconfig.service.ResolvedSceneConfig resolved =
                projectGenConfigResolver.resolve(
                        projectId,
                        episodeId,
                        userId,
                        cn.tolim.righthand.application.core.projectgenconfig.enums.ProjectGenConfigScene
                                .STORYBOARD_SCRIPT,
                        requestedAgentCode,
                        requestedModelCode,
                        null,
                        null);
        String agentCode = resolved.getAgentCode();
        String modelCode = resolved.getModelCode();

        Set<Long> assetIdsWithValidForm = new HashSet<>();
        List<RightHandRolePropSceneForm> validForms =
                rpsFormService.list(Wrappers.<RightHandRolePropSceneForm>lambdaQuery()
                        .select(RightHandRolePropSceneForm::getAssetId)
                        .eq(RightHandRolePropSceneForm::getProjectId, projectId)
                        .eq(RightHandRolePropSceneForm::getUserId, userId)
                        .eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL)
                        .isNotNull(RightHandRolePropSceneForm::getPromptText)
                        .ne(RightHandRolePropSceneForm::getPromptText, ""));
        for (RightHandRolePropSceneForm form : validForms) {
            if (form.getAssetId() != null) {
                assetIdsWithValidForm.add(form.getAssetId());
            }
        }

        List<RightHandRolePropScene> sceneList;
        boolean selective = CollectionUtil.isNotEmpty(requestSceneIds);
        if (!selective) {
            sceneList = rpsService.list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                    .eq(RightHandRolePropScene::getProjectId, projectId)
                    .eq(RightHandRolePropScene::getAssetType, ASSET_TYPE_SCENE)
                    .eq(RightHandRolePropScene::getUserId, userId)
                    .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL)
                    .orderByAsc(RightHandRolePropScene::getFirstSceneCode)
                    .orderByAsc(RightHandRolePropScene::getCreateTime)
                    .orderByAsc(RightHandRolePropScene::getId));
            sceneList = sceneList.stream()
                    .filter(scene -> !"manual".equalsIgnoreCase(scene.getCreateSource())
                            || assetIdsWithValidForm.contains(scene.getId()))
                    .collect(Collectors.toList());
        } else {
            List<Long> uniqueIds =
                    requestSceneIds.stream().filter(Objects::nonNull).distinct().collect(Collectors.toList());
            sceneList = rpsService.list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                    .in(RightHandRolePropScene::getId, uniqueIds)
                    .eq(RightHandRolePropScene::getProjectId, projectId)
                    .eq(RightHandRolePropScene::getAssetType, ASSET_TYPE_SCENE)
                    .eq(RightHandRolePropScene::getUserId, userId)
                    .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL)
                    .orderByAsc(RightHandRolePropScene::getFirstSceneCode)
                    .orderByAsc(RightHandRolePropScene::getCreateTime)
                    .orderByAsc(RightHandRolePropScene::getId));
            if (uniqueIds.isEmpty() || sceneList.size() != uniqueIds.size()) {
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.2"));
            }
            for (RightHandRolePropScene scene : sceneList) {
                if ("manual".equalsIgnoreCase(scene.getCreateSource())
                        && !assetIdsWithValidForm.contains(scene.getId())) {
                    throw new ServiceException(
                            Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.3"));
                }
            }
        }
        if (CollectionUtil.isEmpty(sceneList)) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.4"));
        }
        if (sceneList.size() > 100) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.16"));
        }
        if (validForms.isEmpty()) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.3"));
        }
        String currentScript = helper.loadScriptContent(projectId, episodeId, userId);
        if (StrUtil.isBlank(currentScript)) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.5"));
        }
        CoveragePlan coveragePlan = coveragePlanner.plan(currentScript, STORYBOARD_SCRIPT_CHUNK_SIZE);
        if (CollectionUtil.isEmpty(coveragePlan.batches())) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.6"));
        }
        DirectScriptBillingPlan billingPlan = buildDirectScriptBillingPlan(
                sceneList, coveragePlan, agentCode, modelCode, mode, projectId, episodeId, userId, selective);
        return new ScriptSubmissionPlan(
                agentCode,
                modelCode,
                mode,
                overwriteFlag,
                selective,
                List.copyOf(sceneList),
                currentScript,
                coveragePlan,
                billingPlan);
    }

    private record ScriptSubmissionPlan(
            String agentCode,
            String modelCode,
            String mode,
            boolean overwrite,
            boolean selective,
            List<RightHandRolePropScene> sceneList,
            String currentScript,
            CoveragePlan coveragePlan,
            DirectScriptBillingPlan billingPlan) {}

    @Override
    public BillingQuoteVO quoteStoryboardScript(StoryboardScriptBatchRequest request, Long userId) {
        ScriptSubmissionPlan submission = prepareScriptSubmissionPlan(
                request.getProjectId(),
                request.getEpisodeId(),
                userId,
                request.getSceneIds(),
                request.getAgentCode(),
                request.getModelCode(),
                request.getMode(),
                request.getOverwrite());
        if (!submission.overwrite()) {
            long existingShotCount = storyboardService.count(Wrappers.<RightHandStoryboard>lambdaQuery()
                    .eq(RightHandStoryboard::getProjectId, request.getProjectId())
                    .eq(RightHandStoryboard::getEpisodeId, request.getEpisodeId())
                    .eq(RightHandStoryboard::getUserId, userId)
                    .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL));
            if (existingShotCount > 0) {
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.7"));
            }
        }
        List<BillingQuoteVO> items =
                new ArrayList<>(submission.billingPlan().items().size());
        for (DirectScriptBillingItem item : submission.billingPlan().items()) {
            if (item.billingResult() == null || !item.billingResult().isMatched()) {
                throw new ServiceException(
                        Messages.get("error.application_core.billing.service.impl.billing_facade_service_impl.4"));
            }
            items.add(billingQuoteAssembler.single(
                    "STORYBOARD_SCRIPT", submission.billingPlan().modelConfig(), item.billingResult(), 1));
        }
        return billingQuoteAssembler.aggregate("STORYBOARD_SCRIPT", items);
    }

    @Override
    public AssetExtractTaskVO batchGenerateStoryboardScript(
            Long projectId,
            Long episodeId,
            Long userId,
            List<Long> requestSceneIds,
            String agentCode,
            String modelCode,
            String mode,
            Boolean overwrite) {
        ScriptSubmissionPlan submission = prepareScriptSubmissionPlan(
                projectId, episodeId, userId, requestSceneIds, agentCode, modelCode, mode, overwrite);
        agentCode = submission.agentCode();
        String resolvedModelCode = submission.modelCode();
        mode = submission.mode();
        boolean overwriteFlag = submission.overwrite();
        boolean selective = submission.selective();
        List<RightHandRolePropScene> sceneList = submission.sceneList();
        String currentScript = submission.currentScript();
        CoveragePlan coveragePlan = submission.coveragePlan();
        DirectScriptBillingPlan billingPlan = submission.billingPlan();

        long lockTtlSeconds = Math.max(1800L, (long) coveragePlan.batches().size() * 120L);
        String lockKey = buildLockKey(projectId, episodeId);
        ProjectGenerateLockGuard.AcquireResult lockResult = projectLockGuard.tryAcquireWithStaleClean(
                lockKey, lockTtlSeconds, TASK_TYPE_STORYBOARD_SCRIPT_BATCH, projectId, episodeId);
        if (!lockResult.isAcquired()) {
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.14"));
        }
        BatchTaskSlotReservation slotReservation;
        try {
            slotReservation = batchTaskSlotService.acquireTaskSlots(
                    projectId, episodeId, List.of(BatchTaskLogicalType.STORYBOARD_SCRIPT_WORKFLOW));
        } catch (RuntimeException ex) {
            projectLockGuard.releaseIfMatch(lockKey, lockResult.getToken());
            throw ex;
        }

        long existingShotCount;
        try {
            existingShotCount = storyboardService.count(Wrappers.<RightHandStoryboard>lambdaQuery()
                    .eq(RightHandStoryboard::getProjectId, projectId)
                    .eq(RightHandStoryboard::getEpisodeId, episodeId)
                    .eq(RightHandStoryboard::getUserId, userId)
                    .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL));
        } catch (RuntimeException ex) {
            projectLockGuard.releaseIfMatch(lockKey, lockResult.getToken());
            batchTaskSlotService.release(slotReservation);
            throw ex;
        }
        if (existingShotCount > 0 && !overwriteFlag) {
            projectLockGuard.releaseIfMatch(lockKey, lockResult.getToken());
            batchTaskSlotService.release(slotReservation);
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.7"));
        }

        RightHandExtractTask task = null;
        try {
            task = new RightHandExtractTask();
            task.setProjectId(projectId);
            task.setEpisodeId(episodeId);
            task.setUserId(userId);
            task.setTaskType(TASK_TYPE_STORYBOARD_SCRIPT_BATCH);
            task.setModelCode(resolvedModelCode);

            Map<String, Object> inputMap = new LinkedHashMap<>();
            inputMap.put("projectId", projectId);
            inputMap.put("episodeId", episodeId);
            inputMap.put("agentCode", agentCode);
            inputMap.put("modelCode", resolvedModelCode);
            inputMap.put("mode", mode);
            inputMap.put("overwrite", overwriteFlag);
            inputMap.put("projectLockToken", lockResult.getToken());
            inputMap.put("selective", selective);
            List<Long> sceneIds =
                    sceneList.stream().map(RightHandRolePropScene::getId).collect(Collectors.toList());
            inputMap.put("sceneIds", sceneIds);
            inputMap.put(DIRECT_SCRIPT_SCENE_FLOW, true);
            inputMap.put("scriptHash", sha256Hex(currentScript));
            inputMap.put("scriptChunkSize", STORYBOARD_SCRIPT_CHUNK_SIZE);
            inputMap.put(COVERAGE_PLAN_VERSION, StoryboardScriptCoveragePlanner.PLAN_VERSION);
            inputMap.put(COVERAGE_PLAN_HASH, sha256Hex(coveragePlan.signatureMaterial()));
            inputMap.put(COVERAGE_BATCH_COUNT, coveragePlan.batches().size());
            batchTaskSlotService.attachSnapshotMetadata(inputMap, slotReservation);

            boolean useShotGroupSplit = AGENT_CODE_STORYBOARD_WRITER.equals(agentCode);
            task.setInputSnapshot(OBJECT_MAPPER.writeValueAsString(inputMap));
            task.setStatus(TASK_STATUS_PENDING);
            task.setTotalCount(0);
            task.setDelFlag(DEL_FLAG_NORMAL);
            task.setCreateTime(DateUtils.getNowDate());
            task.setCreateBy(String.valueOf(userId));
            extractTaskService.save(task);

            if (Boolean.TRUE.equals(inputMap.get(DIRECT_SCRIPT_SCENE_FLOW))) {
                return prepareDirectScriptBatches(task, billingPlan, resolvedModelCode, projectId, episodeId, userId);
            }

            if (useShotGroupSplit) {
                sendMqMessage(task.getId(), projectId, episodeId, userId, resolvedModelCode);
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_script_service_impl.1",
                        task.getId(),
                        sceneList.size()));
                return AssetExtractTaskVO.builder()
                        .taskId(task.getId())
                        .status(TASK_STATUS_PENDING)
                        .totalBatches(0)
                        .totalShots(0)
                        .build();
            }

            List<RightHandScenePlot> plots = scenePlotService.list(Wrappers.<RightHandScenePlot>lambdaQuery()
                    .select(
                            RightHandScenePlot::getId,
                            RightHandScenePlot::getSceneId,
                            RightHandScenePlot::getSceneCode,
                            RightHandScenePlot::getPlotContent,
                            RightHandScenePlot::getCharacters,
                            RightHandScenePlot::getCharacterActions,
                            RightHandScenePlot::getCharacterStates,
                            RightHandScenePlot::getKeyDialogues,
                            RightHandScenePlot::getSceneFunction,
                            RightHandScenePlot::getTimeOfDay,
                            RightHandScenePlot::getEraCoordinate,
                            RightHandScenePlot::getDateCoordinate,
                            RightHandScenePlot::getWeather)
                    .eq(RightHandScenePlot::getProjectId, projectId)
                    .eq(RightHandScenePlot::getEpisodeId, episodeId)
                    .eq(RightHandScenePlot::getUserId, userId)
                    .eq(RightHandScenePlot::getDelFlag, DEL_FLAG_NORMAL)
                    .in(RightHandScenePlot::getSceneId, sceneIds));
            if (CollectionUtil.isEmpty(plots)) {
                log.error(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_script_service_impl.2",
                        projectId,
                        episodeId));
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.6"));
            }

            Map<Long, RightHandRolePropScene> sceneIndexById =
                    sceneList.stream().collect(Collectors.toMap(RightHandRolePropScene::getId, s -> s, (a, b) -> a));
            plots.sort((p1, p2) -> {
                String pc1 = StrUtil.blankToDefault(p1.getSceneCode(), "999");
                String pc2 = StrUtil.blankToDefault(p2.getSceneCode(), "999");
                return pc1.compareTo(pc2);
            });

            List<BatchPlanItem> batchPlans = batchPlanner.planBatches(plots, sceneIndexById);
            if (CollectionUtil.isEmpty(batchPlans)) {
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.6"));
            }
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.3",
                    plots.size(),
                    batchPlans.size()));

            task.setTotalCount(batchPlans.size());
            extractTaskService.updateById(task);

            AiModelConfigVo modelConfig = aiModelConfigService.selectForBusiness(
                    resolvedModelCode, helper.businessFunctionForAgent(agentCode), null);
            if (Objects.isNull(modelConfig)) {
                throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.2"));
            }

            BigDecimal totalFrozen = BigDecimal.ZERO;
            List<RightHandStoryboardBatch> batchEntities = new ArrayList<>();
            List<Map<String, Object>> itemSnapshots = new ArrayList<>();
            BillingSnapshot settleSnapshot = null;
            boolean settlePricingCompatible = true;
            int estimatedInputTokens = 0;
            int estimatedOutputTokens = 0;
            StoryboardBillingEstimateContext billingContext = loadStoryboardBillingEstimateContext(
                    projectId, episodeId, userId, agentCode, mode, resolvedModelCode, sceneIds);

            for (int i = 0; i < batchPlans.size(); i++) {
                BatchPlanItem plan = batchPlans.get(i);
                RightHandRolePropScene scene = sceneIndexById.get(plan.getSceneId());
                BillingCalcResult itemCalc = estimateBatchCost(plan, scene, modelConfig, billingContext);
                BigDecimal batchFrozen = (Objects.nonNull(itemCalc) && Objects.nonNull(itemCalc.getAmount()))
                        ? itemCalc.getAmount()
                        : BigDecimal.ZERO;
                totalFrozen = totalFrozen.add(batchFrozen);

                RightHandStoryboardBatch batch = new RightHandStoryboardBatch();
                batch.setParentTaskId(task.getId());
                batch.setSceneId(plan.getSceneId());
                batch.setBatchIndex(plan.getBatchIndex());
                batch.setShotCodes(OBJECT_MAPPER.writeValueAsString(plan.getSceneCodes()));
                batch.setStatus(BATCH_STATUS_PENDING);
                batch.setBillingStatus(BILLING_STATUS_FROZEN);
                batch.setFrozenAmount(batchFrozen);
                batch.setRetryRound(0);
                batch.setShotCount(0);
                batch.setDelFlag(DEL_FLAG_NORMAL);
                batch.setCreateTime(DateUtils.getNowDate());
                batch.setCreateBy(String.valueOf(userId));
                batchEntities.add(batch);

                if (Objects.nonNull(itemCalc) && Objects.nonNull(itemCalc.getSnapshot())) {
                    BillingSnapshot itemSnapshot = itemCalc.getSnapshot();
                    settlePricingCompatible =
                            settlePricingCompatible && isSameSettlePricing(settleSnapshot, itemSnapshot);
                    settleSnapshot = chooseSettleSnapshot(settleSnapshot, itemSnapshot);
                    estimatedInputTokens += safeToken(itemSnapshot.getEstimatedInputTokens());
                    estimatedOutputTokens += safeToken(itemSnapshot.getEstimatedOutputTokens());
                    itemSnapshots.add(buildSlimBatchBillingItem(plan, batchFrozen));
                }
            }
            storyboardBatchService.saveBatch(batchEntities);

            if (!settlePricingCompatible) {
                log.warn(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_script_service_impl.4", task.getId()));
            }
            String batchSnapshotJson = buildSlimBatchBillingSnapshotJson(
                    TASK_TYPE_STORYBOARD_SCRIPT_BATCH,
                    totalFrozen,
                    settlePricingCompatible ? settleSnapshot : null,
                    estimatedInputTokens,
                    estimatedOutputTokens,
                    itemSnapshots,
                    null);
            extractBillingService.prepareBilling(task.getId(), userId, totalFrozen, batchSnapshotJson);
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.5",
                    task.getId(),
                    sceneList.size(),
                    plots.size(),
                    batchEntities.size(),
                    totalFrozen));

            sendMqMessage(task.getId(), projectId, episodeId, userId, resolvedModelCode);

            log.info(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.6",
                    task.getId(),
                    sceneList.size(),
                    plots.size(),
                    batchEntities.size()));
            return AssetExtractTaskVO.builder()
                    .taskId(task.getId())
                    .status(TASK_STATUS_PENDING)
                    .totalBatches(batchEntities.size())
                    .totalShots(0)
                    .warning(buildShotFloorWarning(batchPlans, agentCode, mode))
                    .build();
        } catch (Exception e) {
            log.error(
                    Messages.get("log.application_core.rps.service.impl.storyboard_script_service_impl.7", userId), e);
            projectLockGuard.releaseIfMatch(lockKey, lockResult.getToken());
            String origMsg = StrUtil.nullToEmpty(e.getMessage());
            if (task != null && task.getId() != null) {
                try {
                    RightHandExtractTask current = extractTaskService.selectRightHandExtractTaskById(task.getId());
                    String expectedTraceId = current == null ? null : current.getBillingTraceId();

                    LambdaUpdateWrapper<RightHandStoryboardShotGroupPlan> planClean = Wrappers.lambdaUpdate();
                    planClean.eq(RightHandStoryboardShotGroupPlan::getTaskId, task.getId());
                    planClean.set(RightHandStoryboardShotGroupPlan::getDelFlag, DEL_FLAG_DELETED);
                    planClean.set(RightHandStoryboardShotGroupPlan::getUpdateTime, DateUtils.getNowDate());
                    shotGroupPlanService.update(planClean);

                    LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
                    update.eq(RightHandExtractTask::getId, task.getId());
                    update.eq(RightHandExtractTask::getUserId, userId);
                    update.eq(RightHandExtractTask::getStatus, TASK_STATUS_PENDING);
                    appendExpectedTrace(update, expectedTraceId);
                    update.set(RightHandExtractTask::getStatus, TASK_STATUS_FAILED);
                    update.set(RightHandExtractTask::getErrorMessage, "提交失败: " + StrUtil.sub(origMsg, 0, 80))
                            .set(
                                    RightHandExtractTask::getErrorDetailJson,
                                    TaskErrorSnapshot.fromMessage(Messages.get(
                                            "error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.14",
                                            StrUtil.sub(origMsg, 0, 80))));
                    update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
                    int failedRows = extractTaskService.getBaseMapper().update(null, update);
                    if (failedRows > 0) {
                        extractBillingService.refundBilling(task.getId(), userId, expectedTraceId);
                    }
                } catch (Exception cleanupEx) {
                    log.warn(
                            Messages.get(
                                    "log.application_core.rps.service.impl.storyboard_script_service_impl.8",
                                    task.getId()),
                            cleanupEx);
                }
            }
            if (task != null && task.getId() != null) {
                batchTaskSlotService.releaseForTask(task);
            } else {
                batchTaskSlotService.release(slotReservation);
            }
            if (BillingBalanceErrors.isPreholdNotEnough(e)) {
                throw BillingBalanceErrors.preholdNotEnough();
            }
            if (isUserVisibleSubmitError(origMsg)) {
                throw new ServiceException(origMsg);
            }
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
        }
    }

    private List<BatchPlanItem> splitScenesIntoShotGroups(
            Long taskId,
            List<RightHandScenePlot> plots,
            Map<Long, RightHandRolePropScene> sceneIndex,
            String modelCode,
            Long userId,
            boolean overwrite,
            Long projectId,
            Long episodeId,
            long[] splitChars,
            String executionTraceId) {
        if (overwrite) {
            boolean removed = shotGroupPlanService.remove(Wrappers.<RightHandStoryboardShotGroupPlan>lambdaQuery()
                    .eq(RightHandStoryboardShotGroupPlan::getProjectId, projectId)
                    .eq(RightHandStoryboardShotGroupPlan::getEpisodeId, episodeId)
                    .eq(RightHandStoryboardShotGroupPlan::getUserId, userId)
                    .ne(RightHandStoryboardShotGroupPlan::getTaskId, taskId));
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.9",
                    projectId,
                    episodeId,
                    userId,
                    removed));
        }

        List<BatchPlanItem> result = new ArrayList<>();
        int globalIndex = 0;
        int splitTotal = 0;
        for (RightHandScenePlot plot : plots) {
            if (Objects.nonNull(plot)) {
                splitTotal++;
            }
        }
        splitTotal = Math.max(splitTotal, 1);
        int splitDone = 0;

        for (RightHandScenePlot plot : plots) {
            if (Objects.isNull(plot)) {
                continue;
            }

            List<RightHandStoryboardShotGroupPlan> existingPlans =
                    shotGroupPlanService.list(Wrappers.<RightHandStoryboardShotGroupPlan>lambdaQuery()
                            .eq(RightHandStoryboardShotGroupPlan::getTaskId, taskId)
                            .eq(RightHandStoryboardShotGroupPlan::getScenePlotId, plot.getId())
                            .eq(RightHandStoryboardShotGroupPlan::getDelFlag, DEL_FLAG_NORMAL)
                            .orderByAsc(RightHandStoryboardShotGroupPlan::getGroupIndex));

            List<RightHandStoryboardShotGroupPlan> plans;
            if (CollectionUtil.isNotEmpty(existingPlans)) {
                plans = existingPlans;
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_script_service_impl.10",
                        taskId,
                        plot.getId(),
                        plans.size()));
            } else {
                String splitSystemPrompt = shotGroupSplitPromptBuilder.getSystemPrompt();
                String splitUserContent = shotGroupSplitPromptBuilder.buildUserContent(plot);
                plans = callAndParseShotGroupSplit(
                        taskId,
                        plot,
                        modelCode,
                        userId,
                        splitSystemPrompt,
                        splitUserContent,
                        splitChars,
                        executionTraceId);
                if (CollectionUtil.isEmpty(plans)) {
                    log.error(Messages.get(
                            "log.application_core.rps.service.impl.storyboard_script_service_impl.11",
                            taskId,
                            plot.getId(),
                            plot.getSceneCode()));
                    throw new ServiceException(
                            Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.8"));
                }

                for (RightHandStoryboardShotGroupPlan plan : plans) {
                    plan.setTaskId(taskId);
                    plan.setProjectId(projectId);
                    plan.setEpisodeId(episodeId);
                    plan.setUserId(userId);
                    plan.setCreateTime(DateUtils.getNowDate());
                    plan.setCreateBy(String.valueOf(userId));
                }
                transactionTemplate.executeWithoutResult(status -> {
                    extractBillingService.assertTextTaskBusinessCommit(taskId, userId, executionTraceId);
                    for (RightHandStoryboardShotGroupPlan plan : plans) {
                        boolean saved = shotGroupPlanService.save(plan);
                        if (!saved || Objects.isNull(plan.getId())) {
                            log.error(Messages.get(
                                    "log.application_core.rps.service.impl.storyboard_script_service_impl.12",
                                    taskId,
                                    plot.getId(),
                                    plot.getSceneCode(),
                                    plan.getGroupCode()));
                            throw new ServiceException(Messages.get(
                                    "error.application_core.rps.service.impl.storyboard_script_service_impl.9"));
                        }
                    }
                });
                touchExtractTask(taskId, executionTraceId);
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_script_service_impl.13",
                        taskId,
                        plot.getId(),
                        plot.getSceneCode(),
                        plans.size()));
            }

            for (RightHandStoryboardShotGroupPlan plan : plans) {
                BatchPlanItem item = convertPlanToBatchItem(plan, plot, sceneIndex);
                item.setBatchIndex(globalIndex);
                result.add(item);
                globalIndex++;
            }
            splitDone++;
            int progress = 5 + (int) ((splitDone * 5.0) / splitTotal);
            sseManager.sendStepProgress(
                    taskId,
                    "storyboard_script",
                    progress,
                    "shot_group_split_" + plot.getSceneCode(),
                    Messages.get(
                            "error.application_core.rps.service.impl.storyboard_script_service_impl.34",
                            splitDone,
                            splitTotal),
                    splitDone,
                    splitTotal);
        }

        return result;
    }

    private List<RightHandStoryboardShotGroupPlan> callAndParseShotGroupSplit(
            Long taskId,
            RightHandScenePlot plot,
            String modelCode,
            Long userId,
            String splitSystemPrompt,
            String splitUserContent,
            long[] splitChars,
            String executionTraceId) {
        RuntimeException lastError = null;
        String lastOutput = null;
        String baseDigest = "镜头组拆分|场次:" + plot.getSceneCode() + "|scenePlotId:" + plot.getId();
        for (int attempt = 0; attempt <= SHOT_GROUP_SPLIT_RETRY_COUNT; attempt++) {
            String currentUserContent = attempt == 0
                    ? splitUserContent
                    : buildShotGroupSplitRetryUserContent(splitUserContent, lastError, lastOutput);
            String digest = attempt == 0 ? baseDigest : baseDigest + "|纠偏:" + attempt;
            touchExtractTask(taskId, executionTraceId);
            String splitOutput = batchParentSubmissionGuard.executeManagedTask(
                    taskId,
                    executionTraceId,
                    () -> helper.callLlmStructured(
                            splitSystemPrompt,
                            currentUserContent,
                            modelCode,
                            taskId,
                            userId,
                            digest,
                            BIZ_TASK_TYPE_STORYBOARD_SCRIPT,
                            "stage=shot_group_split,item=" + plot.getId(),
                            raw -> isShotGroupSplitReplayValid(raw, taskId, plot, userId),
                            executionTraceId,
                            null,
                            helper.businessFunctionForAgent(AGENT_CODE_STORYBOARD_WRITER)),
                    TextTaskExecutionRejectedException::new);
            touchExtractTask(taskId, executionTraceId);
            lastOutput = splitOutput;
            addSplitChars(splitChars, splitSystemPrompt, currentUserContent, splitOutput, modelCode);
            try {
                return shotGroupPlanParser.parse(splitOutput, taskId, plot, userId);
            } catch (RuntimeException e) {
                lastError = e;
                if (BillingBalanceErrors.isPreholdNotEnough(e)) {
                    throw BillingBalanceErrors.preholdNotEnough();
                }
                if (attempt >= SHOT_GROUP_SPLIT_RETRY_COUNT) {
                    throw e;
                }
                log.warn(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_script_service_impl.14",
                        taskId,
                        plot.getId(),
                        plot.getSceneCode(),
                        attempt + 1,
                        StrUtil.sub(StrUtil.nullToEmpty(e.getMessage()), 0, 80),
                        StrUtil.sub(StrUtil.nullToEmpty(splitOutput), 0, 300)));
                sseManager.sendStepProgress(
                        taskId,
                        "storyboard_script",
                        8,
                        "shot_group_split_retry_" + plot.getSceneCode(),
                        Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.35"),
                        1,
                        1);
            }
        }
        throw lastError == null
                ? new ServiceException(
                        Messages.get("error.application_core.rps.helper.storyboard_shot_group_plan_parser.2"))
                : lastError;
    }

    private boolean isShotGroupSplitReplayValid(String output, Long taskId, RightHandScenePlot plot, Long userId) {
        try {
            shotGroupPlanParser.parse(output, taskId, plot, userId);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private boolean isDirectScriptReplayValid(
            String output,
            List<RightHandRolePropScene> sceneList,
            boolean writerOutput,
            CoverageBatch coverageBatch,
            boolean selective) {
        try {
            sceneEnvelopeParser.parse(output, sceneList, writerOutput, coverageBatch, selective);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private String buildShotGroupSplitRetryUserContent(
            String originalUserContent, RuntimeException error, String lastOutput) {
        StringBuilder sb = new StringBuilder();
        sb.append(originalUserContent).append('\n');
        sb.append("【上一轮输出格式错误】")
                .append(StrUtil.nullToDefault(error == null ? null : error.getMessage(), "拆分格式异常"))
                .append('\n');
        String divergenceDetail =
                (error instanceof ServiceException serviceError) ? serviceError.getDetailMessage() : null;
        if (StrUtil.isNotBlank(divergenceDetail)) {
            sb.append("【具体差异定位】").append(divergenceDetail).append('\n');
        }
        sb.append("【必须纠正】\n");
        sb.append("1. 重新输出完整 JSON object，根节点只能是 shotGroups。\n");
        sb.append("2. 每个 shotGroups 元素必须包含 groupCode、groupIndex、plotContent、characters、keyDialogues。\n");
        sb.append("3. plotContent 字段名必须严格写作 plotContent，且内容必须来自输入 plotContent 的连续原文。\n");
        sb.append("4. plotContent 必须逐字符复制原文：标点符号也是原文的一部分，必须原样保留输入中的全角/半角写法");
        sb.append("（原文是【】就不得写成[]、原文是「」就不得写成\"\"、原文是……就不得写成...），禁止转换、增删或替换任何标点。\n");
        sb.append("5. 禁止只修补局部，必须重新输出可直接解析的完整 JSON。\n");
        sb.append("【上一轮输出节选】\n")
                .append(StrUtil.sub(StrUtil.nullToEmpty(lastOutput), 0, SHOT_GROUP_SPLIT_RETRY_OUTPUT_LIMIT));
        return sb.toString();
    }

    private void addSplitChars(
            long[] splitChars, String systemPrompt, String userContent, String output, String modelCode) {
        if (Objects.nonNull(splitChars) && splitChars.length >= 2) {
            splitChars[0] += helper.estimateLlmInputChars(systemPrompt, userContent, modelCode);
            splitChars[1] += StrUtil.length(output);
            if (splitChars.length >= 3) {
                splitChars[2]++;
            }
        }
    }

    private BatchPlanItem convertPlanToBatchItem(
            RightHandStoryboardShotGroupPlan plan,
            RightHandScenePlot plot,
            Map<Long, RightHandRolePropScene> sceneIndex) {
        BatchPlanItem item = new BatchPlanItem();
        item.setShotGroupPlanId(plan.getId());
        item.setSceneId(plan.getSceneId());
        RightHandRolePropScene scene = (sceneIndex == null) ? null : sceneIndex.get(plan.getSceneId());
        if (Objects.nonNull(scene)) {
            item.setSceneName(scene.getName());
        }
        item.setSourceSceneCode(plan.getSourceSceneCode());
        item.setGroupCode(plan.getGroupCode());
        item.setGroupIndex(plan.getGroupIndex());
        item.setGroupPreviousSummary(plan.getPreviousSummary());
        item.setGroupNextSummary(plan.getNextSummary());

        item.setMergedPlotContent(plan.getPlotContent());
        item.setMergedCharacters(parseJsonArrayString(plan.getCharactersJson()));
        item.setMergedKeyDialogues(parseJsonArrayString(plan.getKeyDialoguesJson()));
        item.setMergedSceneFunction(plot.getSceneFunction());
        item.setMergedTimeOfDay(plot.getTimeOfDay());
        item.setMergedEraCoordinate(plot.getEraCoordinate());
        item.setMergedDateCoordinate(plot.getDateCoordinate());
        item.setMergedWeather(plot.getWeather());

        item.getSceneCodes().add(plan.getSourceSceneCode());
        item.setShotCodes(new ArrayList<>(item.getSceneCodes()));
        item.getPlotIds().add(plot.getId());
        item.setCharCount(StrUtil.length(plan.getPlotContent()));
        return item;
    }

    private void updatePlanStatus(Long shotGroupPlanId, String status, String errorMsg) {
        if (Objects.isNull(shotGroupPlanId)) {
            return;
        }
        try {
            LambdaUpdateWrapper<RightHandStoryboardShotGroupPlan> upd = Wrappers.lambdaUpdate();
            upd.eq(RightHandStoryboardShotGroupPlan::getId, shotGroupPlanId);
            upd.set(RightHandStoryboardShotGroupPlan::getStatus, status);
            if (StrUtil.isNotBlank(errorMsg)) {
                upd.set(RightHandStoryboardShotGroupPlan::getErrorMsg, errorMsg);
            } else {
                upd.set(RightHandStoryboardShotGroupPlan::getErrorMsg, null);
            }
            upd.set(RightHandStoryboardShotGroupPlan::getUpdateTime, DateUtils.getNowDate());
            shotGroupPlanService.update(upd);
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.15",
                    shotGroupPlanId,
                    status,
                    ex.getMessage()));
        }
    }

    private static List<String> parseJsonArrayString(String json) {
        if (StrUtil.isBlank(json)) {
            return new ArrayList<>();
        }
        try {
            List<String> parsed = OBJECT_MAPPER.readValue(
                    json, OBJECT_MAPPER.getTypeFactory().constructCollectionType(List.class, String.class));
            return CollectionUtil.isNotEmpty(parsed) ? parsed : new ArrayList<>();
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private DirectScriptBillingPlan buildDirectScriptBillingPlan(
            List<RightHandRolePropScene> sceneList,
            CoveragePlan coveragePlan,
            String agentCode,
            String modelCode,
            String mode,
            Long projectId,
            Long episodeId,
            Long userId,
            boolean selective) {
        List<CoverageBatch> coverageBatches = coveragePlan.batches();
        List<String> scriptChunks =
                coverageBatches.stream().map(CoverageBatch::narrativeText).collect(Collectors.toList());
        List<BatchPlanItem> batchPlans = batchPlanner.planCoverageBatches(coverageBatches);
        if (CollectionUtil.isEmpty(batchPlans)) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.6"));
        }
        if (batchPlans.size() > 100) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.16"));
        }
        AiModelConfigVo modelConfig =
                aiModelConfigService.selectForBusiness(modelCode, helper.businessFunctionForAgent(agentCode), null);
        if (Objects.isNull(modelConfig)) {
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.2"));
        }
        String promptTemplate = helper.loadPromptByNameReadOnly(agentCode);
        String assetDictionary = buildDirectAssetDictionary(projectId, episodeId, userId, sceneList);
        ShotDensityFloorConfig floorConfig = loadShotDensityFloorConfig();
        boolean injectFloor = SHOT_FLOOR_AGENT_CODES.contains(agentCode);
        String estimatedPreviousSceneName = sceneList.stream()
                .map(RightHandRolePropScene::getName)
                .filter(StrUtil::isNotBlank)
                .max(Comparator.comparingInt(String::length))
                .orElse(null);

        BigDecimal totalFrozen = BigDecimal.ZERO;
        List<DirectScriptBillingItem> items = new ArrayList<>(batchPlans.size());
        BillingSnapshot settleSnapshot = null;
        boolean settlePricingCompatible = true;
        int estimatedInputTokens = 0;
        int estimatedOutputTokens = 0;
        for (BatchPlanItem batchPlan : batchPlans) {
            Integer minShotFloor = injectFloor ? calcMinShotFloor(batchPlan.getCharCount(), mode, floorConfig) : null;
            String continuityContext =
                    buildContinuityContext(scriptChunks, batchPlan.getBatchIndex(), estimatedPreviousSceneName);
            String userContent =
                    buildDirectLlmInput(batchPlan, assetDictionary, mode, minShotFloor, selective, continuityContext);
            int inputChars = helper.estimateLlmInputChars(promptTemplate, userContent, modelCode);
            int outputChars = (int) Math.min(Math.ceil(inputChars * 0.8D), Integer.MAX_VALUE);
            BillingCalcResult result = estimateTextCostFromChars(inputChars, outputChars, modelConfig);
            BigDecimal itemAmount = result != null && result.getAmount() != null ? result.getAmount() : BigDecimal.ZERO;
            totalFrozen = totalFrozen.add(itemAmount);
            if (result != null && result.getSnapshot() != null) {
                BillingSnapshot itemSnapshot = result.getSnapshot();
                settlePricingCompatible = settlePricingCompatible && isSameSettlePricing(settleSnapshot, itemSnapshot);
                settleSnapshot = chooseSettleSnapshot(settleSnapshot, itemSnapshot);
                estimatedInputTokens += safeToken(itemSnapshot.getEstimatedInputTokens());
                estimatedOutputTokens += safeToken(itemSnapshot.getEstimatedOutputTokens());
            }
            items.add(new DirectScriptBillingItem(batchPlan, inputChars, outputChars, itemAmount, result));
        }
        return new DirectScriptBillingPlan(
                modelConfig,
                List.copyOf(items),
                totalFrozen,
                settlePricingCompatible ? settleSnapshot : null,
                estimatedInputTokens,
                estimatedOutputTokens,
                buildShotFloorWarning(batchPlans, agentCode, mode),
                sceneList.size());
    }

    private AssetExtractTaskVO prepareDirectScriptBatches(
            RightHandExtractTask task,
            DirectScriptBillingPlan plan,
            String modelCode,
            Long projectId,
            Long episodeId,
            Long userId) {
        task.setTotalCount(plan.items().size());
        extractTaskService.updateById(task);
        List<RightHandStoryboardBatch> batches = new ArrayList<>(plan.items().size());
        List<Map<String, Object>> itemSnapshots = new ArrayList<>(plan.items().size());
        for (DirectScriptBillingItem item : plan.items()) {
            RightHandStoryboardBatch batch = new RightHandStoryboardBatch();
            batch.setParentTaskId(task.getId());
            batch.setSceneId(null);
            batch.setBatchIndex(item.batchPlan().getBatchIndex());
            batch.setShotCodes("[]");
            batch.setStatus(BATCH_STATUS_PENDING);
            batch.setBillingStatus(BILLING_STATUS_FROZEN);
            batch.setFrozenAmount(item.preHoldAmount());
            batch.setRetryRound(0);
            batch.setShotCount(0);
            batch.setDelFlag(DEL_FLAG_NORMAL);
            batch.setCreateTime(DateUtils.getNowDate());
            batch.setCreateBy(String.valueOf(userId));
            batches.add(batch);
            itemSnapshots.add(buildSlimBatchBillingItem(item.batchPlan(), item.preHoldAmount()));
        }
        boolean batchesSaved = storyboardBatchService.saveBatch(batches);
        long persistedBatchCount = storyboardBatchService.count(Wrappers.<RightHandStoryboardBatch>lambdaQuery()
                .eq(RightHandStoryboardBatch::getParentTaskId, task.getId())
                .eq(RightHandStoryboardBatch::getDelFlag, DEL_FLAG_NORMAL));
        if (!batchesSaved || persistedBatchCount != batches.size()) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.16",
                    task.getId(),
                    batches.size(),
                    persistedBatchCount,
                    batchesSaved));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.10"));
        }
        String snapshotJson = buildSlimBatchBillingSnapshotJson(
                TASK_TYPE_STORYBOARD_SCRIPT_BATCH,
                plan.preHoldAmount(),
                plan.settleSnapshot(),
                plan.estimatedInputTokens(),
                plan.estimatedOutputTokens(),
                itemSnapshots,
                null);
        extractBillingService.prepareBilling(task.getId(), userId, plan.preHoldAmount(), snapshotJson);
        sendMqMessage(task.getId(), projectId, episodeId, userId, modelCode);
        log.info(Messages.get(
                "log.application_core.rps.service.impl.storyboard_script_service_impl.17",
                task.getId(),
                batches.size(),
                plan.sceneAssetCount()));
        return AssetExtractTaskVO.builder()
                .taskId(task.getId())
                .status(TASK_STATUS_PENDING)
                .totalBatches(batches.size())
                .totalShots(0)
                .warning(plan.warning())
                .build();
    }

    private record DirectScriptBillingItem(
            BatchPlanItem batchPlan,
            int inputChars,
            int outputChars,
            BigDecimal preHoldAmount,
            BillingCalcResult billingResult) {}

    private record DirectScriptBillingPlan(
            AiModelConfigVo modelConfig,
            List<DirectScriptBillingItem> items,
            BigDecimal preHoldAmount,
            BillingSnapshot settleSnapshot,
            int estimatedInputTokens,
            int estimatedOutputTokens,
            String warning,
            int sceneAssetCount) {}

    private List<RightHandStoryboardBatch> prepareShotGroupBatches(
            Long taskId,
            Long projectId,
            Long episodeId,
            Long userId,
            List<Long> sceneIds,
            Map<Long, RightHandRolePropScene> sceneIdx,
            String agentCode,
            String modelCode,
            String mode,
            boolean overwrite,
            long[] splitChars,
            String executionTraceId) {
        List<RightHandScenePlot> plots = scenePlotService.list(Wrappers.<RightHandScenePlot>lambdaQuery()
                .select(
                        RightHandScenePlot::getId,
                        RightHandScenePlot::getSceneId,
                        RightHandScenePlot::getSceneCode,
                        RightHandScenePlot::getPlotContent,
                        RightHandScenePlot::getCharacters,
                        RightHandScenePlot::getCharacterActions,
                        RightHandScenePlot::getCharacterStates,
                        RightHandScenePlot::getKeyDialogues,
                        RightHandScenePlot::getSceneFunction,
                        RightHandScenePlot::getTimeOfDay,
                        RightHandScenePlot::getEraCoordinate,
                        RightHandScenePlot::getDateCoordinate,
                        RightHandScenePlot::getWeather)
                .eq(RightHandScenePlot::getProjectId, projectId)
                .eq(RightHandScenePlot::getEpisodeId, episodeId)
                .eq(RightHandScenePlot::getUserId, userId)
                .eq(RightHandScenePlot::getDelFlag, DEL_FLAG_NORMAL)
                .in(RightHandScenePlot::getSceneId, sceneIds));
        if (CollectionUtil.isEmpty(plots)) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.6"));
        }
        plots.sort((p1, p2) -> {
            String pc1 = StrUtil.blankToDefault(p1.getSceneCode(), "999");
            String pc2 = StrUtil.blankToDefault(p2.getSceneCode(), "999");
            return pc1.compareTo(pc2);
        });

        int splitTotal = Math.max(plots.size(), 1);
        sseManager.sendStepProgress(
                taskId,
                "storyboard_script",
                5,
                "shot_group_split",
                Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.36", splitTotal),
                0,
                splitTotal);

        List<BatchPlanItem> batchPlans = splitScenesIntoShotGroups(
                taskId,
                plots,
                sceneIdx,
                modelCode,
                userId,
                overwrite,
                projectId,
                episodeId,
                splitChars,
                executionTraceId);
        if (CollectionUtil.isEmpty(batchPlans)) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.6"));
        }
        sseManager.sendStepProgress(
                taskId,
                "storyboard_script",
                10,
                "shot_group_split_done",
                Messages.get(
                        "error.application_core.rps.service.impl.storyboard_script_service_impl.37",
                        splitTotal,
                        splitTotal),
                splitTotal,
                splitTotal);

        LambdaUpdateWrapper<RightHandExtractTask> taskUpd = Wrappers.lambdaUpdate();
        taskUpd.eq(RightHandExtractTask::getId, taskId);
        taskUpd.eq(RightHandExtractTask::getUserId, userId);
        taskUpd.eq(RightHandExtractTask::getBillingTraceId, executionTraceId);
        taskUpd.set(RightHandExtractTask::getTotalCount, batchPlans.size());
        taskUpd.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        if (!extractTaskService.update(taskUpd)) {
            throw new TextTaskExecutionRejectedException();
        }

        AiModelConfigVo modelConfig =
                aiModelConfigService.selectForBusiness(modelCode, helper.businessFunctionForAgent(agentCode), null);
        if (Objects.isNull(modelConfig)) {
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.2"));
        }
        BigDecimal totalFrozen = BigDecimal.ZERO;
        List<RightHandStoryboardBatch> batchEntities = new ArrayList<>();
        List<Map<String, Object>> itemSnapshots = new ArrayList<>();
        BillingSnapshot settleSnapshot = null;
        boolean settlePricingCompatible = true;
        int estimatedInputTokens = 0;
        int estimatedOutputTokens = 0;
        Map<String, Object> splitSummary = null;
        StoryboardBillingEstimateContext billingContext = loadStoryboardBillingEstimateContext(
                projectId, episodeId, userId, agentCode, mode, modelCode, sceneIds);

        if (Objects.nonNull(splitChars) && splitChars.length >= 2 && (splitChars[0] > 0 || splitChars[1] > 0)) {
            BillingCalcResult splitCalc = estimateTextCostFromChars(
                    splitChars[0],
                    splitChars[1],
                    modelConfig,
                    splitChars.length >= 3 ? (int) Math.max(1L, splitChars[2]) : 1);
            BigDecimal splitFrozen = (Objects.nonNull(splitCalc) && Objects.nonNull(splitCalc.getAmount()))
                    ? splitCalc.getAmount()
                    : BigDecimal.ZERO;
            totalFrozen = totalFrozen.add(splitFrozen);
            if (Objects.nonNull(splitCalc) && Objects.nonNull(splitCalc.getSnapshot())) {
                BillingSnapshot splitSnapshot = splitCalc.getSnapshot();
                settlePricingCompatible = settlePricingCompatible && isSameSettlePricing(settleSnapshot, splitSnapshot);
                settleSnapshot = chooseSettleSnapshot(settleSnapshot, splitSnapshot);
                estimatedInputTokens += safeToken(splitSnapshot.getEstimatedInputTokens());
                estimatedOutputTokens += safeToken(splitSnapshot.getEstimatedOutputTokens());
                splitSummary = buildSplitBillingSummary(splitChars, splitFrozen);
            }
        }

        for (int i = 0; i < batchPlans.size(); i++) {
            BatchPlanItem plan = batchPlans.get(i);
            RightHandRolePropScene scene = sceneIdx.get(plan.getSceneId());
            BillingCalcResult itemCalc = estimateBatchCost(plan, scene, modelConfig, billingContext);
            BigDecimal batchFrozen = (Objects.nonNull(itemCalc) && Objects.nonNull(itemCalc.getAmount()))
                    ? itemCalc.getAmount()
                    : BigDecimal.ZERO;
            totalFrozen = totalFrozen.add(batchFrozen);

            RightHandStoryboardBatch batch = new RightHandStoryboardBatch();
            batch.setParentTaskId(taskId);
            batch.setSceneId(plan.getSceneId());
            batch.setBatchIndex(plan.getBatchIndex());
            try {
                batch.setShotCodes(OBJECT_MAPPER.writeValueAsString(plan.getSceneCodes()));
            } catch (Exception e) {
                log.error(
                        Messages.get(
                                "log.application_core.rps.service.impl.storyboard_script_service_impl.18",
                                taskId,
                                plan.getBatchIndex()),
                        e);
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.11"));
            }
            batch.setShotGroupPlanId(plan.getShotGroupPlanId());
            batch.setStatus(BATCH_STATUS_PENDING);
            batch.setBillingStatus(BILLING_STATUS_FROZEN);
            batch.setFrozenAmount(batchFrozen);
            batch.setRetryRound(0);
            batch.setShotCount(0);
            batch.setDelFlag(DEL_FLAG_NORMAL);
            batch.setCreateTime(DateUtils.getNowDate());
            batch.setCreateBy(String.valueOf(userId));
            batchEntities.add(batch);

            if (Objects.nonNull(itemCalc) && Objects.nonNull(itemCalc.getSnapshot())) {
                BillingSnapshot itemSnapshot = itemCalc.getSnapshot();
                settlePricingCompatible = settlePricingCompatible && isSameSettlePricing(settleSnapshot, itemSnapshot);
                settleSnapshot = chooseSettleSnapshot(settleSnapshot, itemSnapshot);
                estimatedInputTokens += safeToken(itemSnapshot.getEstimatedInputTokens());
                estimatedOutputTokens += safeToken(itemSnapshot.getEstimatedOutputTokens());
                itemSnapshots.add(buildSlimBatchBillingItem(plan, batchFrozen));
            }
        }
        boolean batchSaved = storyboardBatchService.saveBatch(batchEntities);
        List<RightHandStoryboardBatch> savedBatches =
                storyboardBatchService.list(Wrappers.<RightHandStoryboardBatch>lambdaQuery()
                        .eq(RightHandStoryboardBatch::getParentTaskId, taskId)
                        .eq(RightHandStoryboardBatch::getDelFlag, DEL_FLAG_NORMAL)
                        .orderByAsc(RightHandStoryboardBatch::getBatchIndex));
        if (!batchSaved || savedBatches.size() != batchEntities.size()) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.19",
                    taskId,
                    batchEntities.size(),
                    savedBatches.size(),
                    batchSaved));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.10"));
        }

        String batchSnapshotJson;
        try {
            if (!settlePricingCompatible) {
                log.warn(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_script_service_impl.20", taskId));
            }
            batchSnapshotJson = buildSlimBatchBillingSnapshotJson(
                    TASK_TYPE_STORYBOARD_SCRIPT_BATCH,
                    totalFrozen,
                    settlePricingCompatible ? settleSnapshot : null,
                    estimatedInputTokens,
                    estimatedOutputTokens,
                    itemSnapshots,
                    splitSummary);
        } catch (Exception e) {
            log.error(
                    Messages.get("log.application_core.rps.service.impl.storyboard_script_service_impl.21", taskId), e);
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.12"));
        }
        extractBillingService.prepareBilling(taskId, userId, totalFrozen, batchSnapshotJson);
        log.info(Messages.get(
                "log.application_core.rps.service.impl.storyboard_script_service_impl.22",
                taskId,
                savedBatches.size(),
                totalFrozen));

        return savedBatches;
    }

    @SuppressWarnings("unchecked")
    private String doDirectScriptStoryboardBatch(
            RightHandExtractTask task,
            Map<String, Object> input,
            Long projectId,
            Long episodeId,
            Long userId,
            String executionTraceId) {
        String projectLockToken = str(input, "projectLockToken");
        boolean batchExecutionStarted = false;
        boolean billingHandled = false;
        try {
            String agentCode = String.valueOf(input.getOrDefault("agentCode", PROMPT_NAME_STORYBOARD_SCRIPT));
            String modelCode = String.valueOf(input.getOrDefault("modelCode", ""));
            String mode = String.valueOf(input.getOrDefault("mode", DEFAULT_MODE));
            if (!VALID_MODES.contains(mode)) {
                mode = DEFAULT_MODE;
            }
            boolean overwrite = Boolean.TRUE.equals(input.get("overwrite"));
            boolean selective = Boolean.TRUE.equals(input.get("selective"));

            String currentScript = helper.loadScriptContent(projectId, episodeId, userId);
            String expectedHash = String.valueOf(input.getOrDefault("scriptHash", ""));
            try {
                StoryboardDirectTaskSnapshotValidator.validateScript(
                        currentScript, expectedHash, sha256Hex(currentScript));
            } catch (ServiceException e) {
                log.error(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_script_service_impl.23",
                        task.getId(),
                        projectId,
                        episodeId));
                throw e;
            }
            int chunkSize = Convert.toInt(input.get("scriptChunkSize"), STORYBOARD_SCRIPT_CHUNK_SIZE);
            String snapshotCoverageVersion = Convert.toStr(input.get(COVERAGE_PLAN_VERSION), "");
            boolean semanticCoverage;
            try {
                semanticCoverage = StoryboardDirectTaskSnapshotValidator.usesSemanticCoverage(
                        snapshotCoverageVersion, StoryboardScriptCoveragePlanner.PLAN_VERSION);
            } catch (ServiceException e) {
                log.error(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_script_service_impl.24",
                        task.getId(),
                        snapshotCoverageVersion,
                        StoryboardScriptCoveragePlanner.PLAN_VERSION));
                throw e;
            }
            List<CoverageBatch> coverageBatches;
            List<String> scriptChunks;
            if (semanticCoverage) {
                CoveragePlan currentCoveragePlan = coveragePlanner.plan(currentScript, chunkSize);
                String expectedCoverageHash = Convert.toStr(input.get(COVERAGE_PLAN_HASH), "");
                String actualCoverageHash = sha256Hex(currentCoveragePlan.signatureMaterial());
                int expectedBatchCount = Convert.toInt(input.get(COVERAGE_BATCH_COUNT), -1);
                if (!Objects.equals(expectedCoverageHash, actualCoverageHash)
                        || expectedBatchCount != currentCoveragePlan.batches().size()) {
                    log.error(Messages.get(
                            "log.application_core.rps.service.impl.storyboard_script_service_impl.25",
                            task.getId(),
                            expectedBatchCount,
                            currentCoveragePlan.batches().size()));
                    throw new ServiceException(
                            Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.13"));
                }
                coverageBatches = currentCoveragePlan.batches();
                scriptChunks = coverageBatches.stream()
                        .map(CoverageBatch::narrativeText)
                        .collect(Collectors.toList());
            } else {
                scriptChunks = batchPlanner.canonicalizeScriptChunks(helper.chunkContent(currentScript, chunkSize));
                coverageBatches = new ArrayList<>();
                for (int i = 0; i < scriptChunks.size(); i++) {
                    String chunk = scriptChunks.get(i);
                    coverageBatches.add(new CoverageBatch(i, chunk, "", List.of(), List.of(), chunk.length()));
                }
            }

            List<Number> rawIds = (List<Number>) input.getOrDefault("sceneIds", new ArrayList<>());
            List<Long> sceneIds = rawIds.stream()
                    .filter(Objects::nonNull)
                    .map(Number::longValue)
                    .distinct()
                    .collect(Collectors.toList());
            if (CollectionUtil.isEmpty(sceneIds)) {
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.14"));
            }
            List<RightHandRolePropScene> sceneList = rpsService.list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                    .in(RightHandRolePropScene::getId, sceneIds)
                    .eq(RightHandRolePropScene::getProjectId, projectId)
                    .eq(RightHandRolePropScene::getUserId, userId)
                    .eq(RightHandRolePropScene::getAssetType, ASSET_TYPE_SCENE)
                    .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL));
            try {
                StoryboardDirectTaskSnapshotValidator.validateSceneIds(
                        sceneIds,
                        sceneList.stream().map(RightHandRolePropScene::getId).collect(Collectors.toList()));
            } catch (ServiceException e) {
                log.error(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_script_service_impl.26",
                        task.getId(),
                        sceneIds.size(),
                        sceneList.size()));
                throw e;
            }
            Map<Long, Integer> sceneOrder = new HashMap<>();
            for (int i = 0; i < sceneIds.size(); i++) {
                sceneOrder.put(sceneIds.get(i), i);
            }
            sceneList.sort(Comparator.comparingInt(scene -> sceneOrder.getOrDefault(scene.getId(), Integer.MAX_VALUE)));

            List<RightHandStoryboardBatch> allBatches =
                    storyboardBatchService.list(Wrappers.<RightHandStoryboardBatch>lambdaQuery()
                            .eq(RightHandStoryboardBatch::getParentTaskId, task.getId())
                            .eq(RightHandStoryboardBatch::getDelFlag, DEL_FLAG_NORMAL)
                            .orderByAsc(RightHandStoryboardBatch::getBatchIndex));
            if (CollectionUtil.isEmpty(allBatches) || allBatches.size() != scriptChunks.size()) {
                log.error(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_script_service_impl.27",
                        task.getId(),
                        allBatches.size(),
                        scriptChunks.size()));
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.13"));
            }
            List<RightHandStoryboardBatch> pendingBatches = allBatches.stream()
                    .filter(batch -> BATCH_STATUS_PENDING.equalsIgnoreCase(batch.getStatus()))
                    .collect(Collectors.toList());
            boolean isResumeMode = StoryboardResumeBillingExecutor.isResumeExecution(
                    task.getRemark(),
                    allBatches.stream().anyMatch(batch -> BATCH_STATUS_SUCCEEDED.equalsIgnoreCase(batch.getStatus())));
            boolean hasPersistedTaskShots =
                    hasPersistedShotsForSucceededBatches(allBatches, projectId, episodeId, userId);
            StoryboardDirectWritePolicy.Decision firstWritePolicy =
                    StoryboardDirectWritePolicy.decide(overwrite, hasPersistedTaskShots, selective);

            String promptTemplate = helper.loadPromptByName(agentCode);
            String assetDictionary = buildDirectAssetDictionary(projectId, episodeId, userId, sceneList);
            ShotDensityFloorConfig floorConfig = loadShotDensityFloorConfig();
            boolean injectFloor = SHOT_FLOOR_AGENT_CODES.contains(agentCode);
            boolean writerOutput = AGENT_CODE_STORYBOARD_WRITER.equals(agentCode);
            List<RightHandRolePropScene> characterAssets =
                    rpsService.list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                            .eq(RightHandRolePropScene::getProjectId, projectId)
                            .eq(RightHandRolePropScene::getUserId, userId)
                            .eq(RightHandRolePropScene::getAssetType, ASSET_TYPE_CHARACTER)
                            .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL));
            final List<String> referenceWhitelist = mergeReferenceWhitelists(
                    loadReferenceableAssetNames(projectId, userId),
                    loadVideoReferenceNames(projectId, episodeId, userId),
                    roleAudioReferenceResolver.loadAvailableReferenceNames(
                            characterAssets, projectId, episodeId, userId));

            boolean replaceOnFirstSuccess = firstWritePolicy.replaceStoryboard();
            boolean cleanupDerivedPlotsOnFirstSuccess = firstWritePolicy.cleanupNonManualPlots();
            StoryboardSelectiveTimelinePlanner.Plan selectiveTimelinePlan =
                    selective && overwrite && !hasPersistedTaskShots
                            ? loadSelectiveTimelinePlan(projectId, episodeId, userId, sceneIds)
                            : null;
            if (Objects.nonNull(selectiveTimelinePlan) && selectiveTimelinePlan.hasDisjointSelectedSegments()) {
                log.warn(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_script_service_impl.28",
                        task.getId(),
                        sceneIds));
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.15"));
            }
            long globalSortOrder;
            if (firstWritePolicy.resetSortOrder()) {
                globalSortOrder = 0L;
            } else if (selective && overwrite && hasPersistedTaskShots) {
                globalSortOrder = loadMaxTaskStoryboardSortOrder(allBatches, projectId, episodeId, userId);
            } else if (Objects.nonNull(selectiveTimelinePlan)) {
                globalSortOrder = selectiveTimelinePlan.insertionBase();
            } else {
                globalSortOrder = loadMaxStoryboardSortOrder(projectId, episodeId, userId);
            }
            int sceneSequence =
                    firstWritePolicy.resetSceneSequence() ? 0 : loadMaxDerivedSceneCode(projectId, episodeId, userId);
            StoryboardSceneBoundary sceneBoundary = !hasPersistedTaskShots
                    ? null
                    : loadStoryboardSceneBoundary(allBatches, projectId, episodeId, userId);
            int successCount = 0;
            int failCount = 0;
            int persistedTaskShotCount = countPersistedTaskShots(allBatches, projectId, episodeId, userId);
            int totalShotCount = persistedTaskShotCount;
            int generatedShotCount = 0;
            int processedBatchPos = -1;
            boolean hasFailure = false;
            String firstFailureMessage = null;
            long totalInputChars = 0L;
            long totalOutputChars = 0L;
            List<Map<String, Object>> successItems = new ArrayList<>();
            List<Map<String, Object>> failedItems = new ArrayList<>();

            batchExecutionStarted = true;
            for (int batchPosition = 0; batchPosition < pendingBatches.size(); batchPosition++) {
                RightHandStoryboardBatch batch = pendingBatches.get(batchPosition);
                touchExtractTask(task.getId(), executionTraceId);
                if (assetExtractService.isTaskCancelled(task.getId())) {
                    int cancelledCount = pendingBatches.size() - batchPosition;
                    for (int i = batchPosition; i < pendingBatches.size(); i++) {
                        RightHandStoryboardBatch remaining = pendingBatches.get(i);
                        cancelBatchAndRefund(task.getId(), executionTraceId, remaining, userId, "用户取消");
                        failedItems.add(buildDirectBatchResultItem(remaining, 0, "已取消"));
                    }
                    failCount += cancelledCount;
                    firstFailureMessage = "用户取消";
                    hasFailure = true;
                    break;
                }

                try {
                    Integer batchIndex = batch.getBatchIndex();
                    if (Objects.isNull(batchIndex) || batchIndex < 0 || batchIndex >= scriptChunks.size()) {
                        throw new ServiceException(Messages.get(
                                "error.application_core.rps.service.impl.storyboard_script_service_impl.11"));
                    }
                    LambdaUpdateWrapper<RightHandStoryboardBatch> processing = Wrappers.lambdaUpdate();
                    processing.eq(RightHandStoryboardBatch::getId, batch.getId());
                    processing.eq(RightHandStoryboardBatch::getParentTaskId, task.getId());
                    processing.eq(RightHandStoryboardBatch::getStatus, BATCH_STATUS_PENDING);
                    processing.eq(RightHandStoryboardBatch::getDelFlag, DEL_FLAG_NORMAL);
                    processing.set(RightHandStoryboardBatch::getStatus, BATCH_STATUS_PROCESSING);
                    processing.set(RightHandStoryboardBatch::getUpdateTime, DateUtils.getNowDate());
                    transactionTemplate.executeWithoutResult(status -> {
                        extractBillingService.assertTextTaskBusinessCommit(task.getId(), userId, executionTraceId);
                        if (!storyboardBatchService.update(processing)) {
                            throw new ServiceException(Messages.get(
                                    "error.application_core.rps.service.impl.storyboard_script_service_impl.16"));
                        }
                    });

                    CoverageBatch coverageBatch = coverageBatches.get(batchIndex);
                    BatchPlanItem plan = semanticCoverage
                            ? batchPlanner
                                    .planCoverageBatches(Collections.singletonList(coverageBatch))
                                    .get(0)
                            : batchPlanner
                                    .planScriptChunks(Collections.singletonList(scriptChunks.get(batchIndex)))
                                    .get(0);
                    plan.setBatchIndex(batchIndex);
                    Integer minShotFloor =
                            injectFloor ? calcMinShotFloor(plan.getCharCount(), mode, floorConfig) : null;
                    Long previousSceneAssetId =
                            Objects.nonNull(sceneBoundary) && Objects.equals(sceneBoundary.batchIndex() + 1, batchIndex)
                                    ? sceneBoundary.sceneAssetId()
                                    : null;
                    String previousSceneName = Objects.nonNull(previousSceneAssetId)
                            ? sceneList.stream()
                                    .filter(scene -> Objects.equals(scene.getId(), previousSceneAssetId))
                                    .map(RightHandRolePropScene::getName)
                                    .findFirst()
                                    .orElse(null)
                            : null;
                    String continuityContext = buildContinuityContext(scriptChunks, batchIndex, previousSceneName);
                    String userContent = buildDirectLlmInput(
                            plan, assetDictionary, mode, minShotFloor, selective, continuityContext);
                    String digest = "分镜脚本生成|剧本片段:" + (batchIndex + 1) + "|轮次:" + batch.getRetryRound();
                    int outputTokenCap =
                            helper.resolveStoryboardScriptOutputTokens(coverageBatch.charCount(), writerOutput);
                    String llmOutput = batchParentSubmissionGuard.executeManagedTask(
                            task.getId(),
                            executionTraceId,
                            () -> helper.callLlmStructured(
                                    promptTemplate,
                                    userContent,
                                    modelCode,
                                    task.getId(),
                                    userId,
                                    digest,
                                    BIZ_TASK_TYPE_STORYBOARD_SCRIPT,
                                    "stage=script_direct,item=" + batch.getId(),
                                    raw -> isDirectScriptReplayValid(
                                            raw, sceneList, writerOutput, coverageBatch, selective),
                                    executionTraceId,
                                    outputTokenCap,
                                    helper.businessFunctionForAgent(agentCode)),
                            TextTaskExecutionRejectedException::new);
                    List<SceneEnvelope> envelopes =
                            sceneEnvelopeParser.parse(llmOutput, sceneList, writerOutput, coverageBatch, selective);
                    long currentInputChars = helper.estimateLlmInputChars(promptTemplate, userContent, modelCode);
                    if (envelopes.isEmpty()) {
                        final String emptyResultData = llmOutput;
                        transactionTemplate.executeWithoutResult(status -> {
                            extractBillingService.assertTextTaskBusinessCommit(task.getId(), userId, executionTraceId);
                            LambdaUpdateWrapper<RightHandStoryboardBatch> completed = Wrappers.lambdaUpdate();
                            completed.eq(RightHandStoryboardBatch::getId, batch.getId());
                            completed.eq(RightHandStoryboardBatch::getParentTaskId, task.getId());
                            completed.eq(RightHandStoryboardBatch::getStatus, BATCH_STATUS_PROCESSING);
                            completed.eq(RightHandStoryboardBatch::getDelFlag, DEL_FLAG_NORMAL);
                            completed.set(RightHandStoryboardBatch::getStatus, BATCH_STATUS_SUCCEEDED);
                            completed.set(RightHandStoryboardBatch::getBillingStatus, BILLING_STATUS_SETTLED);
                            completed.set(RightHandStoryboardBatch::getSettledAmount, batch.getFrozenAmount());
                            completed.set(RightHandStoryboardBatch::getResultData, emptyResultData);
                            completed.set(RightHandStoryboardBatch::getShotCount, 0);
                            completed.set(RightHandStoryboardBatch::getUpdateTime, DateUtils.getNowDate());
                            if (!storyboardBatchService.update(completed)) {
                                throw new ServiceException(Messages.get(
                                        "error.application_core.rps.service.impl.storyboard_script_service_impl.10"));
                            }
                        });
                        successCount++;
                        processedBatchPos = batchPosition;
                        totalInputChars += currentInputChars;
                        totalOutputChars += StrUtil.length(llmOutput);
                        successItems.add(buildDirectBatchResultItem(batch, 0, "当前片段无所选场景，已跳过"));
                        continue;
                    }

                    List<RightHandStoryboard> batchShots = new ArrayList<>();
                    List<RightHandScenePlot> derivedPlots = new ArrayList<>();
                    LinkedHashSet<Long> actualSceneIds = new LinkedHashSet<>();
                    LinkedHashSet<String> actualSceneNames = new LinkedHashSet<>();
                    LinkedHashSet<String> actualSceneCodes = new LinkedHashSet<>();
                    RightHandScenePlot boundaryPlotUpdate = null;
                    int nextSceneSequence = sceneSequence;
                    long nextSortOrder = globalSortOrder;
                    for (int envelopeIndex = 0; envelopeIndex < envelopes.size(); envelopeIndex++) {
                        SceneEnvelope envelope = envelopes.get(envelopeIndex);
                        boolean reuseBoundaryScene = envelopeIndex == 0
                                && Objects.nonNull(sceneBoundary)
                                && Objects.equals(sceneBoundary.batchIndex() + 1, batchIndex)
                                && Objects.equals(
                                        sceneBoundary.sceneAssetId(),
                                        envelope.scene().getId());
                        String sceneCode;
                        if (reuseBoundaryScene) {
                            sceneCode = sceneBoundary.sceneCode();
                            boundaryPlotUpdate = loadMergedBoundaryPlot(
                                    projectId, episodeId, userId, sceneCode, envelope.plotContent());
                        } else {
                            nextSceneSequence++;
                            sceneCode = formatSceneCode(nextSceneSequence);
                            derivedPlots.add(buildDerivedScenePlot(envelope, sceneCode, projectId, episodeId, userId));
                        }
                        actualSceneIds.add(envelope.scene().getId());
                        actualSceneNames.add(envelope.sceneName());
                        actualSceneCodes.add(sceneCode);
                        if (writerOutput) {
                            for (JsonNode shotNode : envelope.shots()) {
                                String shotJson = OBJECT_MAPPER.writeValueAsString(shotNode);
                                List<RightHandStoryboard> parsed = parseShotGroupsToEntities(
                                        shotJson,
                                        projectId,
                                        episodeId,
                                        userId,
                                        envelope.scene().getId(),
                                        envelope.sceneName(),
                                        (int) nextSortOrder,
                                        batch.getId(),
                                        sceneCode,
                                        referenceWhitelist,
                                        null,
                                        null,
                                        batchShots.size() + 1);
                                batchShots.addAll(parsed);
                                nextSortOrder += parsed.size();
                            }
                        } else {
                            String shotsJson = OBJECT_MAPPER.writeValueAsString(envelope.shots());
                            List<RightHandStoryboard> parsed = parseShotsToEntities(
                                    shotsJson,
                                    projectId,
                                    episodeId,
                                    userId,
                                    envelope.scene().getId(),
                                    envelope.sceneName(),
                                    (int) nextSortOrder,
                                    batch.getId(),
                                    sceneCode,
                                    referenceWhitelist,
                                    batchShots.size());
                            batchShots.addAll(parsed);
                            nextSortOrder += parsed.size();
                        }
                    }
                    if (CollectionUtil.isEmpty(batchShots)) {
                        throw new ServiceException(Messages.get(
                                "error.application_core.rps.service.impl.storyboard_script_service_impl.17"));
                    }
                    if (StoryboardDirectWritePolicy.exceedsShotLimit(
                            persistedTaskShotCount, generatedShotCount, batchShots.size(), MAX_BATCH_SHOTS)) {
                        throw new ServiceException(Messages.get(
                                "error.application_core.rps.service.impl.storyboard_script_service_impl.18"));
                    }

                    final String resultData = llmOutput;
                    final RightHandScenePlot plotToUpdate = boundaryPlotUpdate;
                    final boolean replaceBeforeSave = replaceOnFirstSuccess;
                    final boolean cleanupPlotsBeforeSave = cleanupDerivedPlotsOnFirstSuccess;
                    final StoryboardSelectiveTimelinePlanner.Plan timelinePlanBeforeSave =
                            replaceBeforeSave ? selectiveTimelinePlan : null;
                    final String actualShotCodesJson = OBJECT_MAPPER.writeValueAsString(actualSceneCodes);
                    transactionTemplate.executeWithoutResult(status -> {
                        extractBillingService.assertTextTaskBusinessCommit(task.getId(), userId, executionTraceId);
                        if (replaceBeforeSave) {
                            deleteShotsForOverwrite(projectId, episodeId, userId, sceneIds, selective);
                            if (Objects.nonNull(timelinePlanBeforeSave)) {
                                reserveSelectiveTimelineTail(projectId, episodeId, userId, timelinePlanBeforeSave);
                            }
                        }
                        if (cleanupPlotsBeforeSave) {
                            deleteDerivedScenePlotsForOverwrite(projectId, episodeId, userId, sceneIds, selective);
                        }
                        if (Objects.nonNull(plotToUpdate)) {
                            if (!scenePlotService.updateById(plotToUpdate)) {
                                throw new ServiceException(Messages.get(
                                        "error.application_core.rps.service.impl.storyboard_script_service_impl.19"));
                            }
                        }
                        if (CollectionUtil.isNotEmpty(derivedPlots) && !scenePlotService.saveBatch(derivedPlots, 100)) {
                            throw new ServiceException(Messages.get(
                                    "error.application_core.rps.service.impl.storyboard_script_service_impl.19"));
                        }
                        if (!storyboardService.saveBatch(batchShots, 200)) {
                            throw new ServiceException(Messages.get(
                                    "error.application_core.rps.service.impl.storyboard_script_service_impl.20"));
                        }
                        LambdaUpdateWrapper<RightHandStoryboardBatch> completed = Wrappers.lambdaUpdate();
                        completed.eq(RightHandStoryboardBatch::getId, batch.getId());
                        completed.eq(RightHandStoryboardBatch::getParentTaskId, task.getId());
                        completed.eq(RightHandStoryboardBatch::getStatus, BATCH_STATUS_PROCESSING);
                        completed.eq(RightHandStoryboardBatch::getDelFlag, DEL_FLAG_NORMAL);
                        completed.set(RightHandStoryboardBatch::getStatus, BATCH_STATUS_SUCCEEDED);
                        completed.set(RightHandStoryboardBatch::getBillingStatus, BILLING_STATUS_SETTLED);
                        completed.set(RightHandStoryboardBatch::getSettledAmount, batch.getFrozenAmount());
                        completed.set(RightHandStoryboardBatch::getResultData, resultData);
                        completed.set(RightHandStoryboardBatch::getShotCodes, actualShotCodesJson);
                        completed.set(RightHandStoryboardBatch::getShotCount, batchShots.size());
                        completed.set(RightHandStoryboardBatch::getUpdateTime, DateUtils.getNowDate());
                        if (!storyboardBatchService.update(completed)) {
                            throw new ServiceException(Messages.get(
                                    "error.application_core.rps.service.impl.storyboard_script_service_impl.10"));
                        }
                    });

                    batch.setShotCodes(actualShotCodesJson);
                    replaceOnFirstSuccess = false;
                    cleanupDerivedPlotsOnFirstSuccess = false;
                    sceneSequence = nextSceneSequence;
                    globalSortOrder = nextSortOrder;
                    SceneEnvelope lastEnvelope = envelopes.get(envelopes.size() - 1);
                    String lastSceneCode = batchShots.get(batchShots.size() - 1).getSourceSceneCode();
                    sceneBoundary =
                            new StoryboardSceneBoundary(lastEnvelope.scene().getId(), lastSceneCode, batchIndex);
                    totalShotCount += batchShots.size();
                    generatedShotCount += batchShots.size();
                    successCount++;
                    processedBatchPos = batchPosition;
                    totalInputChars += currentInputChars;
                    totalOutputChars += StrUtil.length(llmOutput);
                    successItems.add(buildDirectBatchResultItem(
                            batch,
                            batchShots.size(),
                            null,
                            new ArrayList<>(actualSceneIds),
                            new ArrayList<>(actualSceneNames),
                            new ArrayList<>(actualSceneCodes)));
                } catch (TextTaskExecutionRejectedException e) {
                    throw e;
                } catch (Exception e) {
                    if (!isCurrentTextExecutionCycle(task.getId(), userId, executionTraceId)) {
                        throw new TextTaskExecutionRejectedException();
                    }
                    log.error(
                            Messages.get(
                                    "log.application_core.rps.service.impl.storyboard_script_service_impl.29",
                                    task.getId(),
                                    batch.getId(),
                                    batch.getBatchIndex()),
                            e);
                    String errorMessage = StrUtil.sub(
                            StrUtil.blankToDefault(
                                    e.getMessage(),
                                    Messages.get(
                                            "error.application_core.rps.service.impl.storyboard_script_service_impl.38")),
                            0,
                            500);
                    firstFailureMessage = errorMessage;
                    failBatchAndRefund(task.getId(), executionTraceId, batch, userId, errorMessage);
                    failedItems.add(
                            buildDirectBatchResultItem(
                                    batch,
                                    0,
                                    TaskErrorPresentation.toUserMessage(
                                            modelCode,
                                            errorMessage,
                                            Messages.get(
                                                    "error.application_core.rps.service.impl.storyboard_script_service_impl.39"))));
                    failCount++;
                    processedBatchPos = batchPosition;
                    hasFailure = true;
                    for (int i = batchPosition + 1; i < pendingBatches.size(); i++) {
                        RightHandStoryboardBatch remaining = pendingBatches.get(i);
                        cancelBatchAndRefund(task.getId(), executionTraceId, remaining, userId, "前序批次失败导致取消");
                        failedItems.add(buildDirectBatchResultItem(remaining, 0, "已取消（前序批次失败）"));
                        failCount++;
                    }
                    break;
                }
            }

            if (selective && !hasPersistedTaskShots && generatedShotCount == 0 && !hasFailure) {
                log.warn(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_script_service_impl.30",
                        task.getId(),
                        sceneIds));
                refundEmptySelectiveDirectTask(task.getId(), userId, executionTraceId, allBatches);
                billingHandled = true;
                releaseProjectLockQuietly(projectId, episodeId, projectLockToken);
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.21"));
            }

            if (selective && overwrite && !hasFailure && (hasPersistedTaskShots || generatedShotCount > 0)) {
                try {
                    normalizeStoryboardTimeline(projectId, episodeId, userId);
                } catch (RuntimeException normalizeError) {
                    log.error(
                            Messages.get(
                                    "log.application_core.rps.service.impl.storyboard_script_service_impl.31",
                                    task.getId(),
                                    projectId,
                                    episodeId),
                            normalizeError);
                    hasFailure = true;
                    failCount++;
                    firstFailureMessage = "分镜排序失败";
                    Map<String, Object> failedItem = new LinkedHashMap<>();
                    failedItem.put("batchId", null);
                    failedItem.put("sceneId", null);
                    failedItem.put("sceneName", "时间线归一");
                    failedItem.put("message", "分镜排序失败");
                    failedItems.add(failedItem);
                }
            }

            settleDirectScriptBilling(
                    task.getId(),
                    userId,
                    modelCode,
                    executionTraceId,
                    isResumeMode,
                    pendingBatches,
                    processedBatchPos,
                    hasFailure,
                    successCount,
                    totalInputChars,
                    totalOutputChars);
            billingHandled = true;
            releaseProjectLockQuietly(projectId, episodeId, projectLockToken);

            if (hasFailure && successCount > 0) {
                markTaskPartialFailed(
                        task.getId(),
                        executionTraceId,
                        Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.40"));
                return buildBatchResultJson(pendingBatches.size(), successCount, failCount, successItems, failedItems);
            }
            if (successCount == 0 && failCount > 0) {
                String reason = StrUtil.blankToDefault(
                        firstFailureMessage,
                        Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.39"));
                if (isResumeMode) {
                    markTaskPartialFailed(task.getId(), executionTraceId, reason);
                    return buildBatchResultJson(
                            pendingBatches.size(), successCount, failCount, successItems, failedItems);
                }
                throw TaskErrorPresentation.toServiceException(
                        reason,
                        Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.41"));
            }
            return buildBatchResultJson(pendingBatches.size(), successCount, failCount, successItems, failedItems);
        } catch (TextTaskExecutionRejectedException e) {
            releaseProjectLockQuietly(projectId, episodeId, projectLockToken);
            throw e;
        } catch (RuntimeException e) {
            if (!billingHandled) {
                String reason = StrUtil.blankToDefault(
                        e.getMessage(),
                        Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.42"));
                if (batchExecutionStarted) {
                    markDirectInterruptedBatches(task.getId(), userId, executionTraceId, reason);
                } else {
                    failAndRefundDirectPreExecutionBatches(task.getId(), userId, executionTraceId, reason);
                }
            }
            releaseProjectLockQuietly(projectId, episodeId, projectLockToken);
            throw e;
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public String doStoryboardScriptBatch(Long taskId, Long userId, String dispatchToken) {
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (Objects.isNull(task) || StrUtil.isBlank(task.getInputSnapshot())) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_task_access.1"));
        }
        String executionTraceId = task.getBillingTraceId();
        if (StrUtil.isBlank(dispatchToken)
                || StrUtil.isBlank(executionTraceId)
                || !Objects.equals(dispatchToken, executionTraceId)) {
            throw new TextTaskExecutionRejectedException();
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
        String projectLockToken = str(input, "projectLockToken");
        if (projectId == null || episodeId == null) {
            throw new ServiceException(Messages.get("error.application_core.common.error.rule.error_rule_service.1"));
        }

        if (Boolean.TRUE.equals(input.get(DIRECT_SCRIPT_SCENE_FLOW))) {
            return doDirectScriptStoryboardBatch(task, input, projectId, episodeId, userId, executionTraceId);
        }

        try {
            String agentCode = String.valueOf(input.getOrDefault("agentCode", PROMPT_NAME_STORYBOARD_SCRIPT));
            String modelCode = String.valueOf(input.getOrDefault("modelCode", ""));
            String mode = String.valueOf(input.getOrDefault("mode", DEFAULT_MODE));
            if (!VALID_MODES.contains(mode)) {
                mode = DEFAULT_MODE;
            }
            ShotDensityFloorConfig shotFloorConfig = loadShotDensityFloorConfig();
            boolean injectShotFloor = SHOT_FLOOR_AGENT_CODES.contains(agentCode);
            boolean overwriteFlag = Boolean.TRUE.equals(input.get("overwrite"));
            boolean selective = Boolean.TRUE.equals(input.get("selective"));
            RightHandExtractTask currentTask = extractTaskService.selectRightHandExtractTaskById(taskId);
            boolean hasResumeMarker =
                    Objects.nonNull(currentTask) && StrUtil.startWith(currentTask.getRemark(), "RESUME_TRACE:");
            boolean isResumeMode = storyboardBatchService.count(Wrappers.<RightHandStoryboardBatch>lambdaQuery()
                                    .eq(RightHandStoryboardBatch::getParentTaskId, taskId)
                                    .eq(RightHandStoryboardBatch::getStatus, BATCH_STATUS_SUCCEEDED)
                                    .eq(RightHandStoryboardBatch::getDelFlag, DEL_FLAG_NORMAL))
                            > 0
                    || hasResumeMarker;
            boolean effectiveOverwrite = overwriteFlag && !isResumeMode;
            if (isResumeMode) {
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_script_service_impl.32", taskId));
            }
            List<Number> rawIds = (List<Number>) input.getOrDefault("sceneIds", new ArrayList<>());
            List<Long> sceneIds = rawIds.stream().map(Number::longValue).collect(Collectors.toList());
            int total = sceneIds.size();
            if (total == 0) {
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.14"));
            }

            String promptTemplate = helper.loadPromptByName(agentCode);

            List<RightHandRolePropScene> characterList = rpsService.list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                    .eq(RightHandRolePropScene::getProjectId, projectId)
                    .eq(RightHandRolePropScene::getAssetType, ASSET_TYPE_CHARACTER)
                    .eq(RightHandRolePropScene::getUserId, userId)
                    .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL));
            List<RightHandRolePropScene> propList = rpsService.list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                    .eq(RightHandRolePropScene::getProjectId, projectId)
                    .eq(RightHandRolePropScene::getAssetType, ASSET_TYPE_PROP)
                    .eq(RightHandRolePropScene::getUserId, userId)
                    .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL));

            List<Long> characterIds =
                    characterList.stream().map(RightHandRolePropScene::getId).collect(Collectors.toList());
            List<RightHandRolePropSceneForm> characterForms = CollectionUtil.isEmpty(characterIds)
                    ? new ArrayList<>()
                    : rpsFormService.list(Wrappers.<RightHandRolePropSceneForm>lambdaQuery()
                            .in(RightHandRolePropSceneForm::getAssetId, characterIds)
                            .eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL));

            List<Long> propIds =
                    propList.stream().map(RightHandRolePropScene::getId).collect(Collectors.toList());
            List<RightHandRolePropSceneForm> propForms = CollectionUtil.isEmpty(propIds)
                    ? new ArrayList<>()
                    : rpsFormService.list(Wrappers.<RightHandRolePropSceneForm>lambdaQuery()
                            .in(RightHandRolePropSceneForm::getAssetId, propIds)
                            .eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL));

            Map<Long, RightHandRolePropScene> characterIdx = characterList.stream()
                    .collect(Collectors.toMap(RightHandRolePropScene::getId, c -> c, (a, b) -> a));
            Map<Long, RightHandRolePropScene> propIdx =
                    propList.stream().collect(Collectors.toMap(RightHandRolePropScene::getId, p -> p, (a, b) -> a));
            List<String> audioReferenceNames =
                    roleAudioReferenceResolver.loadAvailableReferenceNames(characterList, projectId, episodeId, userId);
            List<String> videoReferenceNames = loadVideoReferenceNames(projectId, episodeId, userId);

            Map<Long, RightHandRolePropScene> sceneIdx = new HashMap<>();
            if (!sceneIds.isEmpty()) {
                List<RightHandRolePropScene> scenes = rpsService.listByIds(sceneIds);
                for (RightHandRolePropScene s : scenes) {
                    if (Objects.equals(DEL_FLAG_NORMAL, s.getDelFlag())) {
                        sceneIdx.put(s.getId(), s);
                    }
                }
            }

            Map<Long, List<RightHandRolePropSceneForm>> sceneFormsByAsset = new HashMap<>();
            if (!sceneIds.isEmpty()) {
                List<RightHandRolePropSceneForm> allSceneForms =
                        rpsFormService.list(Wrappers.<RightHandRolePropSceneForm>lambdaQuery()
                                .in(RightHandRolePropSceneForm::getAssetId, sceneIds)
                                .eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL));
                sceneFormsByAsset =
                        allSceneForms.stream().collect(Collectors.groupingBy(RightHandRolePropSceneForm::getAssetId));
            }

            boolean useShotGroupSplit = AGENT_CODE_STORYBOARD_WRITER.equals(agentCode);
            long totalInputChars = 0L;
            long totalOutputChars = 0L;
            List<RightHandStoryboardBatch> allBatches =
                    storyboardBatchService.list(Wrappers.<RightHandStoryboardBatch>lambdaQuery()
                            .eq(RightHandStoryboardBatch::getParentTaskId, taskId)
                            .eq(RightHandStoryboardBatch::getDelFlag, DEL_FLAG_NORMAL)
                            .orderByAsc(RightHandStoryboardBatch::getBatchIndex));
            if (CollectionUtil.isEmpty(allBatches)) {
                if (useShotGroupSplit) {
                    log.info(Messages.get(
                            "log.application_core.rps.service.impl.storyboard_script_service_impl.33", taskId));
                    long[] splitChars = new long[3];
                    allBatches = prepareShotGroupBatches(
                            taskId,
                            projectId,
                            episodeId,
                            userId,
                            sceneIds,
                            sceneIdx,
                            agentCode,
                            modelCode,
                            mode,
                            overwriteFlag,
                            splitChars,
                            executionTraceId);
                    totalInputChars += splitChars[0];
                    totalOutputChars += splitChars[1];
                } else {
                    log.warn(Messages.get(
                            "log.application_core.rps.service.impl.storyboard_script_service_impl.34", taskId));
                }
            }
            List<RightHandStoryboardBatch> pendingBatches = allBatches.stream()
                    .filter(b -> BATCH_STATUS_PENDING.equalsIgnoreCase(b.getStatus()))
                    .collect(Collectors.toList());

            Set<String> allBatchSceneCodes = new HashSet<>();
            for (RightHandStoryboardBatch b : allBatches) {
                try {
                    List<String> codes = OBJECT_MAPPER.readValue(
                            StrUtil.blankToDefault(b.getShotCodes(), "[]"),
                            OBJECT_MAPPER.getTypeFactory().constructCollectionType(List.class, String.class));
                    if (CollectionUtil.isNotEmpty(codes)) {
                        allBatchSceneCodes.addAll(codes);
                    }
                } catch (Exception ignore) {
                }
            }
            Map<String, RightHandScenePlot> plotByCode = new HashMap<>();
            if (CollectionUtil.isNotEmpty(allBatchSceneCodes)) {
                List<RightHandScenePlot> plotList = scenePlotService.list(Wrappers.<RightHandScenePlot>lambdaQuery()
                        .select(
                                RightHandScenePlot::getId,
                                RightHandScenePlot::getSceneId,
                                RightHandScenePlot::getSceneCode,
                                RightHandScenePlot::getPlotContent,
                                RightHandScenePlot::getCharacters,
                                RightHandScenePlot::getCharacterActions,
                                RightHandScenePlot::getCharacterStates,
                                RightHandScenePlot::getKeyDialogues,
                                RightHandScenePlot::getSceneFunction,
                                RightHandScenePlot::getTimeOfDay,
                                RightHandScenePlot::getEraCoordinate,
                                RightHandScenePlot::getDateCoordinate,
                                RightHandScenePlot::getWeather)
                        .eq(RightHandScenePlot::getProjectId, projectId)
                        .eq(RightHandScenePlot::getEpisodeId, episodeId)
                        .eq(RightHandScenePlot::getUserId, userId)
                        .eq(RightHandScenePlot::getDelFlag, DEL_FLAG_NORMAL)
                        .in(RightHandScenePlot::getSceneCode, allBatchSceneCodes));
                for (RightHandScenePlot p : plotList) {
                    if (StrUtil.isNotBlank(p.getSceneCode())) {
                        plotByCode.put(p.getSceneCode(), p);
                    }
                }
            }

            Map<Long, RightHandStoryboardShotGroupPlan> planById = new HashMap<>();
            if (useShotGroupSplit) {
                List<RightHandStoryboardShotGroupPlan> allPlans =
                        shotGroupPlanService.list(Wrappers.<RightHandStoryboardShotGroupPlan>lambdaQuery()
                                .eq(RightHandStoryboardShotGroupPlan::getTaskId, taskId)
                                .eq(RightHandStoryboardShotGroupPlan::getDelFlag, DEL_FLAG_NORMAL));
                for (RightHandStoryboardShotGroupPlan p : allPlans) {
                    planById.put(p.getId(), p);
                }
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_script_service_impl.35",
                        taskId,
                        allPlans.size(),
                        allBatches.size()));
            }

            List<Map<String, Object>> successItems = new ArrayList<>();
            List<Map<String, Object>> failedItems = new ArrayList<>();
            int totalShotCount = 0;
            int successCount = 0;
            int failCount = 0;
            boolean hasFailureMidway = false;
            String firstFailureMessage = null;
            int processedBatchPos = -1;

            if (effectiveOverwrite) {
                deleteShotsForOverwrite(projectId, episodeId, userId, sceneIds, selective);
            }

            Long maxSort = storyboardService
                    .getBaseMapper()
                    .selectObjs(Wrappers.<RightHandStoryboard>lambdaQuery()
                            .select(RightHandStoryboard::getSortOrder)
                            .eq(RightHandStoryboard::getProjectId, projectId)
                            .eq(RightHandStoryboard::getEpisodeId, episodeId)
                            .eq(RightHandStoryboard::getUserId, userId)
                            .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL)
                            .orderByDesc(RightHandStoryboard::getSortOrder)
                            .last("LIMIT 1"))
                    .stream()
                    .findFirst()
                    .map(o -> ((Number) o).longValue())
                    .orElse(0L);
            int globalSortOrder = maxSort.intValue();
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.36",
                    taskId,
                    globalSortOrder,
                    effectiveOverwrite,
                    selective));

            final List<String> referenceWhitelist = mergeReferenceWhitelists(
                    loadReferenceableAssetNames(projectId, userId), videoReferenceNames, audioReferenceNames);

            final int batchTotal = pendingBatches.size();
            for (int b = 0; b < batchTotal; b++) {
                RightHandStoryboardBatch batch = pendingBatches.get(b);
                touchExtractTask(taskId, executionTraceId);

                if (assetExtractService.isTaskCancelled(taskId)) {
                    log.info(Messages.get(
                            "log.application_core.rps.service.impl.storyboard_script_service_impl.37",
                            taskId,
                            b,
                            batchTotal));
                    for (int j = b; j < batchTotal; j++) {
                        RightHandStoryboardBatch leftover = pendingBatches.get(j);
                        cancelBatchAndRefund(taskId, executionTraceId, leftover, userId, "用户取消");
                        Map<String, Object> skip = new LinkedHashMap<>();
                        skip.put("sceneId", leftover.getSceneId());
                        skip.put("batchIndex", leftover.getBatchIndex());
                        skip.put("message", "已取消");
                        failedItems.add(skip);
                    }
                    hasFailureMidway = true;
                    break;
                }

                int progress = 10 + (int) ((b * 80.0) / Math.max(batchTotal, 1));
                sseManager.sendStepProgress(
                        taskId,
                        "storyboard_script",
                        progress,
                        "batch_" + batch.getId(),
                        Messages.get(
                                "error.application_core.rps.service.impl.storyboard_script_service_impl.43",
                                b + 1,
                                batchTotal),
                        b + 1,
                        batchTotal);

                try {
                    long batchStart = System.currentTimeMillis();
                    RightHandRolePropScene scene = sceneIdx.get(batch.getSceneId());
                    if (Objects.isNull(scene)) {
                        throw new ServiceException(Messages.get(
                                "error.application_core.rps.service.impl.storyboard_script_service_impl.22"));
                    }

                    LambdaUpdateWrapper<RightHandStoryboardBatch> proc = Wrappers.lambdaUpdate();
                    proc.eq(RightHandStoryboardBatch::getId, batch.getId());
                    proc.eq(RightHandStoryboardBatch::getParentTaskId, taskId);
                    proc.eq(RightHandStoryboardBatch::getStatus, BATCH_STATUS_PENDING);
                    proc.eq(RightHandStoryboardBatch::getDelFlag, DEL_FLAG_NORMAL);
                    proc.set(RightHandStoryboardBatch::getStatus, BATCH_STATUS_PROCESSING);
                    proc.set(RightHandStoryboardBatch::getUpdateTime, DateUtils.getNowDate());
                    transactionTemplate.executeWithoutResult(status -> {
                        extractBillingService.assertTextTaskBusinessCommit(taskId, userId, executionTraceId);
                        if (!storyboardBatchService.update(proc)) {
                            throw new ServiceException(Messages.get(
                                    "error.application_core.rps.service.impl.storyboard_script_service_impl.16"));
                        }
                    });

                    RightHandStoryboardShotGroupPlan currentPlan = null;
                    if (useShotGroupSplit) {
                        if (Objects.isNull(batch.getShotGroupPlanId())) {
                            log.error(Messages.get(
                                    "log.application_core.rps.service.impl.storyboard_script_service_impl.38",
                                    taskId,
                                    batch.getId(),
                                    batch.getBatchIndex()));
                            throw new ServiceException(Messages.get(
                                    "error.application_core.rps.service.impl.storyboard_script_service_impl.11"));
                        }
                        currentPlan = planById.get(batch.getShotGroupPlanId());
                        if (Objects.isNull(currentPlan)) {
                            log.error(Messages.get(
                                    "log.application_core.rps.service.impl.storyboard_script_service_impl.39",
                                    taskId,
                                    batch.getId(),
                                    batch.getShotGroupPlanId()));
                            throw new ServiceException(Messages.get(
                                    "error.application_core.rps.service.impl.storyboard_script_service_impl.11"));
                        }
                    }
                    updatePlanStatus(batch.getShotGroupPlanId(), PLAN_STATUS_PROCESSING, null);

                    List<RightHandRolePropSceneForm> sceneForms =
                            sceneFormsByAsset.getOrDefault(batch.getSceneId(), new ArrayList<>());

                    List<String> batchSceneCodes;
                    try {
                        batchSceneCodes = OBJECT_MAPPER.readValue(
                                StrUtil.blankToDefault(batch.getShotCodes(), "[]"),
                                OBJECT_MAPPER.getTypeFactory().constructCollectionType(List.class, String.class));
                    } catch (Exception parseEx) {
                        log.error(
                                Messages.get(
                                        "log.application_core.rps.service.impl.storyboard_script_service_impl.40",
                                        taskId,
                                        batch.getId(),
                                        batch.getShotCodes()),
                                parseEx);
                        throw new ServiceException(Messages.get(
                                "error.application_core.rps.service.impl.storyboard_script_service_impl.11"));
                    }

                    BatchPlanItem batchPlan;
                    if (useShotGroupSplit) {
                        String sceneCode = currentPlan.getSourceSceneCode();
                        RightHandScenePlot plotForContext = plotByCode.get(sceneCode);
                        if (Objects.isNull(plotForContext)) {
                            log.error(Messages.get(
                                    "log.application_core.rps.service.impl.storyboard_script_service_impl.41",
                                    taskId,
                                    batch.getId(),
                                    currentPlan.getId(),
                                    sceneCode));
                            throw new ServiceException(Messages.get(
                                    "error.application_core.rps.service.impl.storyboard_script_service_impl.23"));
                        }
                        batchPlan = convertPlanToBatchItem(currentPlan, plotForContext, sceneIdx);
                        batchPlan.setSceneName(scene.getName());
                        batchPlan.setBatchIndex(batch.getBatchIndex());
                    } else {
                        batchPlan = new BatchPlanItem();
                        batchPlan.setSceneId(batch.getSceneId());
                        batchPlan.setSceneName(scene.getName());
                        batchPlan.setBatchIndex(batch.getBatchIndex());
                        for (String code : batchSceneCodes) {
                            RightHandScenePlot p = plotByCode.get(code);
                            if (Objects.nonNull(p)) {
                                batchPlan.appendPlot(p);
                            } else {
                                log.warn(Messages.get(
                                        "log.application_core.rps.service.impl.storyboard_script_service_impl.42",
                                        taskId,
                                        batch.getId(),
                                        code));
                            }
                        }
                        if (CollectionUtil.isEmpty(batchPlan.getPlotIds())) {
                            throw new ServiceException(Messages.get(
                                    "error.application_core.rps.service.impl.storyboard_script_service_impl.23"));
                        }
                    }

                    Integer minShotFloor =
                            injectShotFloor ? calcMinShotFloor(batchPlan.getCharCount(), mode, shotFloorConfig) : null;

                    String userContent = buildLlmInput(
                            batchPlan,
                            scene,
                            sceneForms,
                            characterIdx,
                            characterForms,
                            propIdx,
                            propForms,
                            mode,
                            episodeId,
                            userId,
                            videoReferenceNames,
                            audioReferenceNames,
                            minShotFloor);

                    String digest = "分镜脚本生成|场景:" + scene.getName() + "|批次:" + batch.getBatchIndex() + "|轮次:"
                            + batch.getRetryRound() + "|sceneId:" + batch.getSceneId();

                    String canonicalSceneCode = (batchSceneCodes.size() == 1) ? batchSceneCodes.get(0) : null;
                    int replaySortOrder = globalSortOrder;
                    long llmStart = System.currentTimeMillis();
                    int outputTokenCap = helper.resolveStoryboardScriptOutputTokens(
                            batchPlan.getCharCount(), AGENT_CODE_STORYBOARD_WRITER.equals(agentCode));

                    String llmOutput = batchParentSubmissionGuard.executeManagedTask(
                            taskId,
                            executionTraceId,
                            () -> helper.callLlmStructured(
                                    promptTemplate,
                                    userContent,
                                    modelCode,
                                    taskId,
                                    userId,
                                    digest,
                                    BIZ_TASK_TYPE_STORYBOARD_SCRIPT,
                                    "stage=script_scene,item=" + batch.getId(),
                                    raw -> isSceneScriptReplayValid(
                                            raw,
                                            AGENT_CODE_STORYBOARD_WRITER.equals(agentCode),
                                            projectId,
                                            episodeId,
                                            userId,
                                            batch.getSceneId(),
                                            scene.getName(),
                                            replaySortOrder,
                                            batch.getId(),
                                            canonicalSceneCode,
                                            referenceWhitelist,
                                            batchPlan.getGroupCode(),
                                            batchPlan.getGroupIndex()),
                                    executionTraceId,
                                    outputTokenCap,
                                    helper.businessFunctionForAgent(agentCode)),
                            TextTaskExecutionRejectedException::new);
                    long llmCostMs = System.currentTimeMillis() - llmStart;

                    if (StrUtil.isBlank(llmOutput)) {
                        throw new ServiceException(Messages.get(
                                "error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.7"));
                    }

                    List<RightHandStoryboard> batchShots = AGENT_CODE_STORYBOARD_WRITER.equals(agentCode)
                            ? parseShotGroupsToEntities(
                                    llmOutput,
                                    projectId,
                                    episodeId,
                                    userId,
                                    batch.getSceneId(),
                                    scene.getName(),
                                    globalSortOrder,
                                    batch.getId(),
                                    canonicalSceneCode,
                                    referenceWhitelist,
                                    batchPlan.getGroupCode(),
                                    batchPlan.getGroupIndex(),
                                    1)
                            : parseShotsToEntities(
                                    llmOutput,
                                    projectId,
                                    episodeId,
                                    userId,
                                    batch.getSceneId(),
                                    scene.getName(),
                                    globalSortOrder,
                                    batch.getId(),
                                    canonicalSceneCode,
                                    referenceWhitelist,
                                    0);

                    if (CollectionUtil.isEmpty(batchShots)) {
                        log.error(Messages.get(
                                "log.application_core.rps.service.impl.storyboard_script_service_impl.43",
                                taskId,
                                batch.getId(),
                                batch.getSceneId(),
                                canonicalSceneCode));
                        throw new ServiceException(Messages.get(
                                "error.application_core.rps.service.impl.storyboard_script_service_impl.17"));
                    }

                    if (Objects.nonNull(minShotFloor) && batchShots.size() < minShotFloor) {
                        log.warn(Messages.get(
                                "log.application_core.rps.service.impl.storyboard_script_service_impl.44",
                                taskId,
                                batch.getId(),
                                mode,
                                batchPlan.getCharCount(),
                                minShotFloor,
                                batchShots.size()));
                    }

                    if (totalShotCount + batchShots.size() > MAX_BATCH_SHOTS) {
                        throw new ServiceException(Messages.get(
                                "error.application_core.rps.service.impl.storyboard_script_service_impl.24"));
                    }

                    final List<RightHandStoryboard> shotsToPersist = batchShots;
                    final String batchResultJson = llmOutput;
                    final RightHandStoryboardBatch currentBatch = batch;
                    final RightHandStoryboardShotGroupPlan planToUpdate = currentPlan;
                    transactionTemplate.executeWithoutResult(status -> {
                        extractBillingService.assertTextTaskBusinessCommit(taskId, userId, executionTraceId);
                        if (!storyboardService.saveBatch(shotsToPersist, 200)) {
                            throw new ServiceException(Messages.get(
                                    "error.application_core.rps.service.impl.storyboard_script_service_impl.20"));
                        }
                        LambdaUpdateWrapper<RightHandStoryboardBatch> doneUpd = Wrappers.lambdaUpdate();
                        doneUpd.eq(RightHandStoryboardBatch::getId, currentBatch.getId());
                        doneUpd.eq(RightHandStoryboardBatch::getParentTaskId, taskId);
                        doneUpd.eq(RightHandStoryboardBatch::getStatus, BATCH_STATUS_PROCESSING);
                        doneUpd.eq(RightHandStoryboardBatch::getDelFlag, DEL_FLAG_NORMAL);
                        doneUpd.set(RightHandStoryboardBatch::getStatus, BATCH_STATUS_SUCCEEDED);
                        doneUpd.set(RightHandStoryboardBatch::getBillingStatus, BILLING_STATUS_SETTLED);
                        doneUpd.set(RightHandStoryboardBatch::getSettledAmount, currentBatch.getFrozenAmount());
                        doneUpd.set(RightHandStoryboardBatch::getResultData, batchResultJson);
                        doneUpd.set(RightHandStoryboardBatch::getShotCount, shotsToPersist.size());
                        doneUpd.set(RightHandStoryboardBatch::getUpdateTime, DateUtils.getNowDate());
                        if (!storyboardBatchService.update(doneUpd)) {
                            throw new ServiceException(Messages.get(
                                    "error.application_core.rps.service.impl.storyboard_script_service_impl.10"));
                        }

                        if (Objects.nonNull(planToUpdate) && CollectionUtil.isNotEmpty(shotsToPersist)) {
                            Long storyboardId = shotsToPersist.get(0).getId();
                            LambdaUpdateWrapper<RightHandStoryboardShotGroupPlan> planDone = Wrappers.lambdaUpdate();
                            planDone.eq(RightHandStoryboardShotGroupPlan::getId, planToUpdate.getId());
                            planDone.eq(RightHandStoryboardShotGroupPlan::getTaskId, taskId);
                            planDone.eq(RightHandStoryboardShotGroupPlan::getProjectId, projectId);
                            planDone.eq(RightHandStoryboardShotGroupPlan::getEpisodeId, episodeId);
                            planDone.eq(RightHandStoryboardShotGroupPlan::getUserId, userId);
                            planDone.eq(RightHandStoryboardShotGroupPlan::getStatus, PLAN_STATUS_PROCESSING);
                            planDone.eq(RightHandStoryboardShotGroupPlan::getDelFlag, DEL_FLAG_NORMAL);
                            planDone.set(RightHandStoryboardShotGroupPlan::getStatus, PLAN_STATUS_SUCCESS);
                            planDone.set(RightHandStoryboardShotGroupPlan::getStoryboardId, storyboardId);
                            planDone.set(RightHandStoryboardShotGroupPlan::getErrorMsg, null);
                            planDone.set(RightHandStoryboardShotGroupPlan::getUpdateTime, DateUtils.getNowDate());
                            if (!shotGroupPlanService.update(planDone)) {
                                throw new ServiceException(Messages.get(
                                        "error.application_core.rps.service.impl.storyboard_script_service_impl.25"));
                            }
                        }
                    });
                    touchExtractTask(taskId, executionTraceId);

                    totalShotCount += batchShots.size();
                    globalSortOrder += batchShots.size();

                    totalInputChars += helper.estimateLlmInputChars(promptTemplate, userContent, modelCode);
                    totalOutputChars += StrUtil.length(llmOutput);

                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("batchId", batch.getId());
                    item.put("sceneId", batch.getSceneId());
                    item.put("sceneName", scene.getName());
                    item.put("batchIndex", batch.getBatchIndex());
                    item.put("shotsCount", batchShots.size());
                    successItems.add(item);
                    successCount++;
                    processedBatchPos = b;

                    long batchCostMs = System.currentTimeMillis() - batchStart;
                    log.info(Messages.get(
                            "log.application_core.rps.service.impl.storyboard_script_service_impl.45",
                            taskId,
                            batch.getId(),
                            batch.getSceneId(),
                            batchShots.size(),
                            llmCostMs,
                            batchCostMs));
                } catch (TextTaskExecutionRejectedException e) {
                    throw e;
                } catch (Exception e) {
                    if (!isCurrentTextExecutionCycle(taskId, userId, executionTraceId)) {
                        throw new TextTaskExecutionRejectedException();
                    }
                    log.error(
                            Messages.get(
                                    "log.application_core.rps.service.impl.storyboard_script_service_impl.46",
                                    taskId,
                                    batch.getId(),
                                    batch.getSceneId()),
                            e);

                    String errMsg = StrUtil.sub(
                            StrUtil.blankToDefault(
                                    e.getMessage(),
                                    Messages.get(
                                            "error.application_core.rps.service.impl.storyboard_script_service_impl.38")),
                            0,
                            500);
                    if (StrUtil.isBlank(firstFailureMessage)) {
                        firstFailureMessage = errMsg;
                    }
                    failBatchAndRefund(taskId, executionTraceId, batch, userId, errMsg);
                    touchExtractTask(taskId, executionTraceId);

                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("batchId", batch.getId());
                    item.put("sceneId", batch.getSceneId());
                    item.put("batchIndex", batch.getBatchIndex());
                    item.put(
                            "message",
                            TaskErrorPresentation.toUserMessage(
                                    modelCode,
                                    errMsg,
                                    Messages.get(
                                            "error.application_core.rps.service.impl.storyboard_script_service_impl.39")));
                    failedItems.add(item);
                    failCount++;
                    processedBatchPos = b;
                    hasFailureMidway = true;

                    for (int j = b + 1; j < batchTotal; j++) {
                        RightHandStoryboardBatch leftover = pendingBatches.get(j);
                        cancelBatchAndRefund(taskId, executionTraceId, leftover, userId, "前序批次失败导致取消");
                        Map<String, Object> skip = new LinkedHashMap<>();
                        skip.put("batchId", leftover.getId());
                        skip.put("sceneId", leftover.getSceneId());
                        skip.put("batchIndex", leftover.getBatchIndex());
                        skip.put("message", "已取消（前序批次失败）");
                        failedItems.add(skip);
                    }
                    break;
                }
            }

            if (totalShotCount == 0) {
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_script_service_impl.47", taskId, failCount));
            }

            releaseProjectLockQuietly(projectId, episodeId, projectLockToken);

            boolean billingHandled = false;
            Exception lastBillingEx = null;
            for (int billingAttempt = 0; billingAttempt < 2 && !billingHandled; billingAttempt++) {
                try {
                    if (isResumeMode) {
                        if (!settleResumeBatches(taskId, userId, executionTraceId)) {
                            throw new ServiceException(Messages.get(
                                    "error.application_core.rps.service.impl.storyboard_script_service_impl.26"));
                        }
                    } else if (successCount > 0) {
                        Map<String, Object> usageData = new HashMap<>();
                        usageData.put("input_chars_estimate", totalInputChars);
                        usageData.put("input_tokens_estimate", BillingConstants.charsToTokens((int)
                                Math.min(totalInputChars, Integer.MAX_VALUE)));
                        usageData.put("output_chars_estimate", totalOutputChars);
                        usageData.put("output_tokens_estimate", BillingConstants.charsToTokens((int)
                                Math.min(totalOutputChars, Integer.MAX_VALUE)));
                        usageData.put("total_chars_estimate", totalInputChars + totalOutputChars);
                        extractBillingService.settleBilling(taskId, userId, usageData, executionTraceId);
                        log.info(Messages.get(
                                "log.application_core.rps.service.impl.storyboard_script_service_impl.48",
                                taskId,
                                billingAttempt + 1,
                                successCount,
                                failCount));
                    } else {
                        extractBillingService.refundBilling(taskId, userId, executionTraceId);
                        log.info(Messages.get(
                                "log.application_core.rps.service.impl.storyboard_script_service_impl.49",
                                taskId,
                                billingAttempt + 1));
                    }
                    billingHandled = true;
                } catch (TextTaskExecutionRejectedException e) {
                    throw e;
                } catch (Exception billingEx) {
                    lastBillingEx = billingEx;
                    log.error(
                            Messages.get(
                                    "log.application_core.rps.service.impl.storyboard_script_service_impl.50",
                                    billingAttempt + 1,
                                    taskId),
                            billingEx);
                    if (billingAttempt == 0) {
                        try {
                            Thread.sleep(500L);
                        } catch (InterruptedException ie) {
                            Thread.currentThread().interrupt();
                            break;
                        }
                    }
                }
            }
            if (!billingHandled) {
                log.error(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_script_service_impl.51",
                        taskId,
                        lastBillingEx == null ? null : lastBillingEx.getMessage()));
                try {
                    LambdaUpdateWrapper<RightHandExtractTask> alertUpd = Wrappers.lambdaUpdate();
                    alertUpd.eq(RightHandExtractTask::getId, taskId);
                    alertUpd.eq(RightHandExtractTask::getBillingTraceId, executionTraceId);
                    alertUpd.set(RightHandExtractTask::getErrorMessage, "退款处理中，请稍后查看余额")
                            .set(
                                    RightHandExtractTask::getErrorDetailJson,
                                    TaskErrorSnapshot.fromMessage(
                                            Messages.get(
                                                    "error.application_core.rps.service.impl.storyboard_script_service_impl.44")));
                    alertUpd.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
                    extractTaskService.update(alertUpd);
                } catch (Exception ignore) {
                }
            }

            log.info(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.52",
                    taskId,
                    successCount,
                    failCount,
                    totalShotCount,
                    hasFailureMidway));

            if (hasFailureMidway && successCount > 0) {
                String reason = "部分批次失败 (" + successCount + " success / " + failCount + " fail)";
                log.warn(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_script_service_impl.53", taskId, reason));
                markTaskPartialFailed(taskId, executionTraceId, reason);
                return buildBatchResultJson(batchTotal, successCount, failCount, successItems, failedItems);
            }
            if (successCount == 0 && failCount > 0) {
                String reason = StrUtil.blankToDefault(
                        firstFailureMessage,
                        Messages.get(
                                "error.application_core.rps.service.impl.storyboard_script_service_impl.45",
                                failCount,
                                batchTotal));
                String userReason = TaskErrorPresentation.toUserMessage(
                        modelCode,
                        reason,
                        Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.39"));
                if (isResumeMode) {
                    log.warn(Messages.get(
                            "log.application_core.rps.service.impl.storyboard_script_service_impl.54", taskId, reason));
                    markTaskPartialFailed(taskId, executionTraceId, userReason);
                    return buildBatchResultJson(batchTotal, successCount, failCount, successItems, failedItems);
                }
                log.warn(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_script_service_impl.55", taskId, reason));
                throw TaskErrorPresentation.toServiceException(
                        reason,
                        Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.41"));
            }

            return buildBatchResultJson(batchTotal, successCount, failCount, successItems, failedItems);
        } catch (RuntimeException e) {
            releaseProjectLockQuietly(projectId, episodeId, projectLockToken);
            throw e;
        }
    }

    private record ScriptResumePlan(
            RightHandExtractTask task,
            List<RightHandStoryboardBatch> retryBatches,
            BigDecimal preHoldAmount,
            AiModelConfigVo modelConfig,
            BillingSnapshot pricingSnapshot,
            boolean splitStageOnly) {}

    @Override
    public BillingQuoteVO quoteResumeStoryboardScript(Long taskId, Long userId) {
        RightHandExtractTask task = requireStoryboardScriptResumeTask(taskId, userId);
        ScriptResumePlan plan = prepareStoryboardScriptResumePlan(task, userId);
        if (plan.splitStageOnly()) {
            return billingQuoteAssembler.zero("TASK_RESUME", "本轮拆分阶段无模型费用");
        }
        List<BillingQuoteVO> items = new ArrayList<>(plan.retryBatches().size());
        for (RightHandStoryboardBatch batch : plan.retryBatches()) {
            BillingSnapshot snapshot = plan.pricingSnapshot() == null
                    ? null
                    : OBJECT_MAPPER.convertValue(plan.pricingSnapshot(), BillingSnapshot.class);
            BigDecimal amount = batch.getFrozenAmount() == null ? BigDecimal.ZERO : batch.getFrozenAmount();
            AiModelConfigVo quoteModel = OBJECT_MAPPER.convertValue(plan.modelConfig(), AiModelConfigVo.class);
            if (amount.signum() > 0) {
                quoteModel.setIsFree(Boolean.FALSE);
            }
            if (snapshot != null) {
                snapshot.setPreHoldAmount(amount);
            }
            BillingCalcResult result = snapshot != null && StrUtil.isNotBlank(snapshot.getSkuCode())
                    ? BillingCalcResult.sku(snapshot.getSkuCode(), snapshot.getSkuName(), amount, snapshot)
                    : BillingCalcResult.fixed(amount, snapshot);
            items.add(billingQuoteAssembler.asEstimated(
                    billingQuoteAssembler.single("TASK_RESUME", quoteModel, result, 1)));
        }
        return billingQuoteAssembler.aggregate("TASK_RESUME", items);
    }

    private RightHandExtractTask requireStoryboardScriptResumeTask(Long taskId, Long userId) {
        if (taskId == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.17"));
        }
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (task == null || !DEL_FLAG_NORMAL.equals(task.getDelFlag()) || !Objects.equals(userId, task.getUserId())) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_task_access.1"));
        }
        if (!TASK_TYPE_STORYBOARD_SCRIPT_BATCH.equals(task.getTaskType())) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.18"));
        }
        if (!TASK_STATUS_PARTIAL_FAILED.equals(task.getStatus())
                && !TASK_STATUS_FAILED.equals(task.getStatus())
                && !TASK_STATUS_CANCELLED.equals(task.getStatus())) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.19"));
        }
        if (task.getCreateTime() != null
                && System.currentTimeMillis() - task.getCreateTime().getTime() > RESUME_WINDOW_HOURS * 3600_000L) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.20"));
        }
        if (StoryboardResumeBillingExecutor.isPrimaryBillingPending(task.getBillingStatus())) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.26"));
        }
        return task;
    }

    private ScriptResumePlan prepareStoryboardScriptResumePlan(RightHandExtractTask task, Long userId) {
        if (!Objects.equals(userId, task.getUserId())) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_task_access.1"));
        }
        List<RightHandStoryboardBatch> retryBatches =
                storyboardBatchService.list(Wrappers.<RightHandStoryboardBatch>lambdaQuery()
                        .eq(RightHandStoryboardBatch::getParentTaskId, task.getId())
                        .in(
                                RightHandStoryboardBatch::getStatus,
                                BATCH_STATUS_PENDING,
                                BATCH_STATUS_FAILED,
                                BATCH_STATUS_CANCELLED)
                        .eq(RightHandStoryboardBatch::getDelFlag, DEL_FLAG_NORMAL));
        long batchCount = storyboardBatchService.count(Wrappers.<RightHandStoryboardBatch>lambdaQuery()
                .eq(RightHandStoryboardBatch::getParentTaskId, task.getId())
                .eq(RightHandStoryboardBatch::getDelFlag, DEL_FLAG_NORMAL));
        boolean splitStageOnly = retryBatches.isEmpty() && batchCount == 0 && isShotGroupSplitTask(task);
        if (retryBatches.isEmpty() && !splitStageOnly) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.27"));
        }
        AiModelConfigVo modelConfig =
                splitStageOnly ? null : aiModelConfigService.selectByModelCode(task.getModelCode());
        if (!splitStageOnly && modelConfig == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.model.canvas_model_library_service.2"));
        }
        BigDecimal total = retryBatches.stream()
                .map(RightHandStoryboardBatch::getFrozenAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BillingSnapshot pricingSnapshot = null;
        try {
            String snapshotJson =
                    extractBillingService.resolveBillingSnapshotJson(task.getId(), task.getBillingSnapshotJson());
            if (StrUtil.isNotBlank(snapshotJson)) {
                JsonNode root = OBJECT_MAPPER.readTree(snapshotJson);
                JsonNode settle = root.get("settleSnapshot");
                if (settle != null && settle.isObject()) {
                    pricingSnapshot = OBJECT_MAPPER.treeToValue(settle, BillingSnapshot.class);
                }
            }
        } catch (Exception e) {
            log.warn(
                    Messages.get(
                            "log.application_core.rps.service.impl.storyboard_script_service_impl.56", task.getId()),
                    e);
        }
        return new ScriptResumePlan(
                task, List.copyOf(retryBatches), total, modelConfig, pricingSnapshot, splitStageOnly);
    }

    @Override
    public AssetExtractTaskVO resumeStoryboardScript(Long taskId, Long userId) {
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
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.57",
                    taskId,
                    task.getUserId(),
                    userId));
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_task_access.1"));
        }
        if (!TASK_TYPE_STORYBOARD_SCRIPT_BATCH.equals(task.getTaskType())) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.18"));
        }
        if (!TASK_STATUS_PARTIAL_FAILED.equals(task.getStatus())
                && !TASK_STATUS_FAILED.equals(task.getStatus())
                && !TASK_STATUS_CANCELLED.equals(task.getStatus())) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.19"));
        }

        if (Objects.nonNull(task.getCreateTime())) {
            long ageMs = System.currentTimeMillis() - task.getCreateTime().getTime();
            long ageHours = ageMs / 3600_000L;
            if (ageHours > RESUME_WINDOW_HOURS) {
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.20"));
            }
        }

        String resumeLockKey = "storyboard:script:resume:lock:" + taskId;
        String resumeLockToken = IdUtil.fastSimpleUUID();
        Boolean resumeLocked = redisCache
                .redisTemplate
                .opsForValue()
                .setIfAbsent(resumeLockKey, resumeLockToken, 30L * 60L, TimeUnit.SECONDS);
        String originalStatus = task.getStatus();
        String originalRemark = task.getRemark();
        if (resumeLocked == null || !resumeLocked) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.28"));
        }

        try {
            task = finalizePreviousResumeRoundBeforeRetry(task, userId);
            originalStatus = task.getStatus();
            originalRemark = task.getRemark();
            boolean mediaTaskBilling =
                    extractBillingService.resolveTextCallBillingContext(taskId).mediaTaskBilling();
            if (StoryboardResumeBillingExecutor.isPrimaryBillingPending(task.getBillingStatus())) {
                log.warn(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_script_service_impl.58",
                        taskId,
                        task.getBillingStatus()));
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.26"));
            }
            ScriptResumePlan preparedResume = prepareStoryboardScriptResumePlan(task, userId);
            String projectLockKey = buildLockKey(task.getProjectId(), task.getEpisodeId());
            ProjectGenerateLockGuard.AcquireResult resumeLockResult = projectLockGuard.tryAcquireWithStaleClean(
                    projectLockKey,
                    30L * 60L,
                    TASK_TYPE_STORYBOARD_SCRIPT_BATCH,
                    task.getProjectId(),
                    task.getEpisodeId());
            if (!resumeLockResult.isAcquired()) {
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.29"));
            }
            try {
                persistProjectLockToken(taskId, resumeLockResult.getToken());
            } catch (RuntimeException e) {
                projectLockGuard.releaseIfMatch(projectLockKey, resumeLockResult.getToken());
                throw e;
            }

            List<RightHandStoryboardBatch> retryBatches = preparedResume.retryBatches();
            if (CollectionUtil.isEmpty(retryBatches)) {
                if (preparedResume.splitStageOnly()) {
                    if (mediaTaskBilling) {
                        String dispatchMode = dualModeTaskDispatcher.resolveDispatchMode();
                        String expectedStatus = task.getStatus();
                        Long projectId = task.getProjectId();
                        Long episodeId = task.getEpisodeId();
                        String modelCode = task.getModelCode();
                        try {
                            taskQueueService.executeWithTaskDispatchLock(taskId, () -> {
                                ResumeBillingContext billingContext = null;
                                try {
                                    billingContext = extractBillingService.rearmBillingForResume(
                                            taskId,
                                            userId,
                                            BigDecimal.ZERO,
                                            null,
                                            expectedStatus,
                                            new ResumeTaskMutation(true, null, false, null, false, null),
                                            dispatchMode);
                                    taskQueueService.assertTaskDispatchLockHeld(taskId);
                                    billingContext = extractBillingService.markResumeBillingDispatchIntent(
                                            taskId, billingContext);
                                    taskQueueService.assertTaskDispatchLockHeld(taskId);
                                    sendMqMessageNow(
                                            taskId,
                                            projectId,
                                            episodeId,
                                            userId,
                                            modelCode,
                                            dispatchMode,
                                            billingContext.resumeTraceId());
                                    return Boolean.TRUE;
                                } catch (RuntimeException submitEx) {
                                    if (billingContext != null) {
                                        rollbackStoryboardScriptRollingResume(taskId, userId, billingContext, null);
                                    }
                                    throw submitEx;
                                }
                            });
                        } catch (RuntimeException submitEx) {
                            projectLockGuard.releaseIfMatch(projectLockKey, resumeLockResult.getToken());
                            log.error(
                                    Messages.get(
                                            "log.application_core.rps.service.impl.storyboard_script_service_impl.59",
                                            taskId),
                                    submitEx);
                            throw submitEx instanceof ServiceException
                                    ? submitEx
                                    : new ServiceException(
                                            Messages.get(
                                                    "error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.11"));
                        }
                        log.info(Messages.get(
                                "log.application_core.rps.service.impl.storyboard_script_service_impl.60", taskId));
                        return AssetExtractTaskVO.builder()
                                .taskId(taskId)
                                .status(TASK_STATUS_PENDING)
                                .totalBatches(0)
                                .build();
                    }
                    LambdaUpdateWrapper<RightHandExtractTask> taskUpd = Wrappers.lambdaUpdate();
                    taskUpd.eq(RightHandExtractTask::getId, taskId);
                    taskUpd.eq(RightHandExtractTask::getUserId, userId);
                    appendExpectedTrace(taskUpd, task.getBillingTraceId());
                    taskUpd.in(
                            RightHandExtractTask::getStatus,
                            TASK_STATUS_PARTIAL_FAILED,
                            TASK_STATUS_FAILED,
                            TASK_STATUS_CANCELLED);
                    taskUpd.set(RightHandExtractTask::getStatus, TASK_STATUS_PENDING);
                    taskUpd.set(RightHandExtractTask::getErrorMessage, null)
                            .set(RightHandExtractTask::getErrorDetailJson, null);
                    taskUpd.set(RightHandExtractTask::getRemark, null);
                    taskUpd.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
                    taskUpd.set(RightHandExtractTask::getUpdateBy, String.valueOf(userId));
                    boolean parentUpdated = extractTaskService.update(taskUpd);
                    if (!parentUpdated) {
                        projectLockGuard.releaseIfMatch(projectLockKey, resumeLockResult.getToken());
                        throw new ServiceException(
                                Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.50"));
                    }
                    try {
                        sendMqMessage(taskId, task.getProjectId(), task.getEpisodeId(), userId, task.getModelCode());
                    } catch (RuntimeException submitEx) {
                        rollbackStoryboardScriptResumeTask(
                                taskId, originalStatus, originalRemark, "提交失败", userId, task.getBillingTraceId());
                        projectLockGuard.releaseIfMatch(projectLockKey, resumeLockResult.getToken());
                        log.error(
                                Messages.get(
                                        "log.application_core.rps.service.impl.storyboard_script_service_impl.61",
                                        taskId),
                                submitEx);
                        throw (submitEx instanceof ServiceException)
                                ? submitEx
                                : new ServiceException(
                                        Messages.get(
                                                "error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.11"));
                    }
                    log.info(Messages.get(
                            "log.application_core.rps.service.impl.storyboard_script_service_impl.62", taskId));
                    return AssetExtractTaskVO.builder()
                            .taskId(taskId)
                            .status(TASK_STATUS_PENDING)
                            .totalBatches(0)
                            .build();
                }
                projectLockGuard.releaseIfMatch(projectLockKey, resumeLockResult.getToken());
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.27"));
            }

            List<StoryboardBatchResumeSnapshot> batchSnapshots = snapshotStoryboardBatches(retryBatches);
            BigDecimal totalRetryFrozen = preparedResume.preHoldAmount();

            int nextRound = retryBatches.stream()
                            .map(RightHandStoryboardBatch::getRetryRound)
                            .filter(Objects::nonNull)
                            .max(Integer::compareTo)
                            .orElse(0)
                    + 1;
            if (mediaTaskBilling) {
                String dispatchMode = dualModeTaskDispatcher.resolveDispatchMode();
                String expectedStatus = task.getStatus();
                Long projectId = task.getProjectId();
                Long episodeId = task.getEpisodeId();
                String modelCode = task.getModelCode();
                try {
                    taskQueueService.executeWithTaskDispatchLock(taskId, () -> {
                        ResumeBillingContext billingContext = null;
                        try {
                            billingContext = extractBillingService.rearmBillingForResume(
                                    taskId,
                                    userId,
                                    totalRetryFrozen,
                                    null,
                                    expectedStatus,
                                    new ResumeTaskMutation(true, null, false, null, false, null),
                                    dispatchMode);
                            resetStoryboardResumeBatches(retryBatches, nextRound);
                            taskQueueService.assertTaskDispatchLockHeld(taskId);
                            billingContext =
                                    extractBillingService.markResumeBillingDispatchIntent(taskId, billingContext);
                            taskQueueService.assertTaskDispatchLockHeld(taskId);
                            sendMqMessageNow(
                                    taskId,
                                    projectId,
                                    episodeId,
                                    userId,
                                    modelCode,
                                    dispatchMode,
                                    billingContext.resumeTraceId());
                            return Boolean.TRUE;
                        } catch (RuntimeException submitEx) {
                            if (billingContext != null) {
                                rollbackStoryboardScriptRollingResume(taskId, userId, billingContext, batchSnapshots);
                            }
                            throw submitEx;
                        }
                    });
                } catch (RuntimeException submitEx) {
                    projectLockGuard.releaseIfMatch(projectLockKey, resumeLockResult.getToken());
                    log.error(
                            Messages.get(
                                    "log.application_core.rps.service.impl.storyboard_script_service_impl.63", taskId),
                            submitEx);
                    throw submitEx instanceof ServiceException
                            ? submitEx
                            : new ServiceException(Messages.get(
                                    "error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.11"));
                }
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_script_service_impl.64",
                        taskId,
                        retryBatches.size(),
                        nextRound));
                return AssetExtractTaskVO.builder()
                        .taskId(taskId)
                        .status(TASK_STATUS_PENDING)
                        .totalBatches(retryBatches.size())
                        .build();
            }
            String resumeTraceId = "sb_resume_" + taskId + "_r" + nextRound;
            try {
                accountUpdateService.freeze(
                        userId,
                        totalRetryFrozen,
                        resumeTraceId,
                        BIZ_TYPE_CREATE,
                        billingRecordMetadataService.buildExtractBizName(task, true),
                        billingRecordMetadataService.resolveExtractModelCodes(task));
            } catch (Exception e) {
                log.error(
                        Messages.get(
                                "log.application_core.rps.service.impl.storyboard_script_service_impl.65",
                                taskId,
                                retryBatches.size(),
                                totalRetryFrozen,
                                resumeTraceId),
                        e);
                projectLockGuard.releaseIfMatch(projectLockKey, resumeLockResult.getToken());
                throw TaskErrorPresentation.fromThrowable(e, "预冻结失败");
            }

            String resumeMarkerForCompensation =
                    "RESUME_TRACE:" + resumeTraceId + "|FROZEN:" + totalRetryFrozen.toPlainString();
            try {
                for (RightHandStoryboardBatch batch : retryBatches) {
                    LambdaUpdateWrapper<RightHandStoryboardBatch> upd = Wrappers.lambdaUpdate();
                    upd.eq(RightHandStoryboardBatch::getId, batch.getId());
                    upd.set(RightHandStoryboardBatch::getStatus, BATCH_STATUS_PENDING);
                    upd.set(RightHandStoryboardBatch::getBillingStatus, BILLING_STATUS_FROZEN);
                    upd.set(RightHandStoryboardBatch::getRetryRound, nextRound);
                    upd.set(RightHandStoryboardBatch::getErrorMessage, null);
                    upd.set(RightHandStoryboardBatch::getUpdateTime, DateUtils.getNowDate());
                    storyboardBatchService.update(upd);
                    updatePlanStatus(batch.getShotGroupPlanId(), PLAN_STATUS_PENDING, null);
                }

                String resumeMarker = "RESUME_TRACE:" + resumeTraceId + "|FROZEN:" + totalRetryFrozen.toPlainString();
                LambdaUpdateWrapper<RightHandExtractTask> taskUpd = Wrappers.lambdaUpdate();
                taskUpd.eq(RightHandExtractTask::getId, taskId);
                taskUpd.eq(RightHandExtractTask::getUserId, userId);
                appendExpectedTrace(taskUpd, task.getBillingTraceId());
                taskUpd.in(
                        RightHandExtractTask::getStatus,
                        TASK_STATUS_PARTIAL_FAILED,
                        TASK_STATUS_FAILED,
                        TASK_STATUS_CANCELLED);
                taskUpd.set(RightHandExtractTask::getStatus, TASK_STATUS_PENDING);
                taskUpd.set(RightHandExtractTask::getErrorMessage, null)
                        .set(RightHandExtractTask::getErrorDetailJson, null);
                taskUpd.set(RightHandExtractTask::getRemark, resumeMarker);
                taskUpd.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
                boolean parentUpdated = extractTaskService.update(taskUpd);
                if (!parentUpdated) {
                    throw new ServiceException(
                            Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.50"));
                }

                sendMqMessage(taskId, task.getProjectId(), task.getEpisodeId(), userId, task.getModelCode());
            } catch (RuntimeException submitEx) {
                boolean refunded = refundStoryboardScriptResumeFreeze(userId, totalRetryFrozen, resumeTraceId, taskId);
                if (refunded) {
                    restoreStoryboardScriptResumeBatches(batchSnapshots);
                    rollbackStoryboardScriptResumeTask(
                            taskId, originalStatus, originalRemark, "提交失败", userId, task.getBillingTraceId());
                } else {
                    rollbackStoryboardScriptResumeTask(
                            taskId,
                            TASK_STATUS_FAILED,
                            resumeMarkerForCompensation,
                            "提交失败",
                            userId,
                            task.getBillingTraceId());
                }
                projectLockGuard.releaseIfMatch(projectLockKey, resumeLockResult.getToken());
                log.error(
                        Messages.get(
                                "log.application_core.rps.service.impl.storyboard_script_service_impl.66",
                                taskId,
                                resumeTraceId),
                        submitEx);
                throw (submitEx instanceof ServiceException)
                        ? submitEx
                        : new ServiceException(Messages.get(
                                "error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.11"));
            }

            log.info(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.67",
                    taskId,
                    retryBatches.size(),
                    totalRetryFrozen,
                    nextRound,
                    resumeTraceId));
            return AssetExtractTaskVO.builder()
                    .taskId(taskId)
                    .status(TASK_STATUS_PENDING)
                    .totalBatches(retryBatches.size())
                    .build();
        } finally {
            projectLockGuard.releaseIfMatch(resumeLockKey, resumeLockToken);
        }
    }

    @SuppressWarnings("unchecked")
    private void persistProjectLockToken(Long taskId, String projectLockToken) {
        RightHandExtractTask current = extractTaskService
                .list(Wrappers.<RightHandExtractTask>lambdaQuery()
                        .select(
                                RightHandExtractTask::getId,
                                RightHandExtractTask::getBillingTraceId,
                                RightHandExtractTask::getInputSnapshot)
                        .eq(RightHandExtractTask::getId, taskId)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (current == null || StrUtil.isBlank(current.getInputSnapshot())) {
            log.error(Messages.get("log.application_core.rps.service.impl.storyboard_script_service_impl.68", taskId));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.21"));
        }
        try {
            Map<String, Object> input = OBJECT_MAPPER.readValue(current.getInputSnapshot(), Map.class);
            input.put("projectLockToken", projectLockToken);
            LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
            update.eq(RightHandExtractTask::getId, taskId);
            appendExpectedTrace(update, current.getBillingTraceId());
            update.set(RightHandExtractTask::getInputSnapshot, OBJECT_MAPPER.writeValueAsString(input));
            update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            if (!extractTaskService.update(update)) {
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.21"));
            }
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error(
                    Messages.get("log.application_core.rps.service.impl.storyboard_script_service_impl.69", taskId), e);
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.21"));
        }
    }

    private boolean isShotGroupSplitTask(RightHandExtractTask task) {
        if (Objects.isNull(task) || StrUtil.isBlank(task.getInputSnapshot())) {
            return false;
        }
        try {
            JsonNode root = OBJECT_MAPPER.readTree(task.getInputSnapshot());
            JsonNode agentNode = root.get("agentCode");
            String agentCode = Objects.nonNull(agentNode) && !agentNode.isNull()
                    ? agentNode.asText()
                    : PROMPT_NAME_STORYBOARD_SCRIPT;
            return AGENT_CODE_STORYBOARD_WRITER.equals(agentCode);
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.70",
                    task.getId(),
                    e.getMessage()));
            return false;
        }
    }

    private static class StoryboardBatchResumeSnapshot {
        Long id;
        Long shotGroupPlanId;
        String status;
        String billingStatus;
        Integer retryRound;
        String errorMessage;
    }

    private List<StoryboardBatchResumeSnapshot> snapshotStoryboardBatches(List<RightHandStoryboardBatch> batches) {
        List<StoryboardBatchResumeSnapshot> snapshots = new ArrayList<>();
        if (CollectionUtil.isEmpty(batches)) {
            return snapshots;
        }
        for (RightHandStoryboardBatch batch : batches) {
            StoryboardBatchResumeSnapshot snapshot = new StoryboardBatchResumeSnapshot();
            snapshot.id = batch.getId();
            snapshot.shotGroupPlanId = batch.getShotGroupPlanId();
            snapshot.status = batch.getStatus();
            snapshot.billingStatus = batch.getBillingStatus();
            snapshot.retryRound = batch.getRetryRound();
            snapshot.errorMessage = batch.getErrorMessage();
            snapshots.add(snapshot);
        }
        return snapshots;
    }

    private void resetStoryboardResumeBatches(List<RightHandStoryboardBatch> retryBatches, int nextRound) {
        for (RightHandStoryboardBatch batch : retryBatches) {
            LambdaUpdateWrapper<RightHandStoryboardBatch> update = Wrappers.lambdaUpdate();
            update.eq(RightHandStoryboardBatch::getId, batch.getId());
            update.set(RightHandStoryboardBatch::getStatus, BATCH_STATUS_PENDING);
            update.set(RightHandStoryboardBatch::getBillingStatus, BILLING_STATUS_FROZEN);
            update.set(RightHandStoryboardBatch::getRetryRound, nextRound);
            update.set(RightHandStoryboardBatch::getErrorMessage, null);
            update.set(RightHandStoryboardBatch::getUpdateTime, DateUtils.getNowDate());
            storyboardBatchService.update(update);
            updatePlanStatus(batch.getShotGroupPlanId(), PLAN_STATUS_PENDING, null);
        }
    }

    private void rollbackStoryboardScriptRollingResume(
            Long taskId,
            Long userId,
            ResumeBillingContext billingContext,
            List<StoryboardBatchResumeSnapshot> snapshots) {
        if (!extractBillingService.requestResumeBillingRollback(taskId, userId, billingContext)) {
            log.error(Messages.get("log.application_core.rps.service.impl.storyboard_script_service_impl.71", taskId));
            return;
        }
        taskQueueService.releaseSlots(taskId, billingContext.resumeTraceId());
        try {
            if (extractBillingService.rollbackResumeBilling(taskId, userId, billingContext)) {
                restoreStoryboardScriptResumeBatches(snapshots);
            }
        } catch (Exception rollbackEx) {
            log.error(
                    Messages.get("log.application_core.rps.service.impl.storyboard_script_service_impl.72", taskId),
                    rollbackEx);
        }
        taskQueueService.clearCancelRequested(taskId, billingContext.resumeTraceId());
        assetExtractService.clearCancelFlag(taskId, billingContext.resumeTraceId());
    }

    private boolean refundStoryboardScriptResumeFreeze(
            Long userId, BigDecimal frozenAmount, String resumeTraceId, Long taskId) {
        if (Objects.isNull(frozenAmount) || frozenAmount.compareTo(BigDecimal.ZERO) <= 0) {
            return true;
        }
        try {
            accountUpdateService.refund(userId, frozenAmount, resumeTraceId, BIZ_TYPE_CREATE, "分镜脚本续生退款");
            return true;
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.rps.service.impl.storyboard_script_service_impl.73",
                            taskId,
                            resumeTraceId,
                            frozenAmount),
                    e);
            return false;
        }
    }

    private void restoreStoryboardScriptResumeBatches(List<StoryboardBatchResumeSnapshot> snapshots) {
        if (CollectionUtil.isEmpty(snapshots)) {
            return;
        }
        for (StoryboardBatchResumeSnapshot snapshot : snapshots) {
            LambdaUpdateWrapper<RightHandStoryboardBatch> restore = Wrappers.lambdaUpdate();
            restore.eq(RightHandStoryboardBatch::getId, snapshot.id);
            restore.set(RightHandStoryboardBatch::getStatus, snapshot.status);
            restore.set(RightHandStoryboardBatch::getBillingStatus, snapshot.billingStatus);
            restore.set(RightHandStoryboardBatch::getRetryRound, snapshot.retryRound);
            restore.set(RightHandStoryboardBatch::getErrorMessage, snapshot.errorMessage);
            restore.set(RightHandStoryboardBatch::getUpdateTime, DateUtils.getNowDate());
            storyboardBatchService.update(restore);
            updatePlanStatus(
                    snapshot.shotGroupPlanId, mapBatchStatusToPlanStatus(snapshot.status), snapshot.errorMessage);
        }
    }

    private String mapBatchStatusToPlanStatus(String batchStatus) {
        if (BATCH_STATUS_FAILED.equalsIgnoreCase(batchStatus)) {
            return PLAN_STATUS_FAILED;
        }
        if (BATCH_STATUS_CANCELLED.equalsIgnoreCase(batchStatus)) {
            return PLAN_STATUS_CANCELLED;
        }
        if (BATCH_STATUS_SUCCEEDED.equalsIgnoreCase(batchStatus)) {
            return PLAN_STATUS_SUCCESS;
        }
        return PLAN_STATUS_PENDING;
    }

    private void rollbackStoryboardScriptResumeTask(
            Long taskId, String status, String remark, String errorMessage, Long userId, String expectedTraceId) {
        LambdaUpdateWrapper<RightHandExtractTask> rollback = Wrappers.lambdaUpdate();
        rollback.eq(RightHandExtractTask::getId, taskId);
        rollback.eq(RightHandExtractTask::getUserId, userId);
        appendExpectedTrace(rollback, expectedTraceId);
        rollback.set(RightHandExtractTask::getStatus, status);
        rollback.set(RightHandExtractTask::getRemark, remark);
        rollback.set(RightHandExtractTask::getErrorMessage, errorMessage)
                .set(RightHandExtractTask::getErrorDetailJson, TaskErrorSnapshot.fromMessage(errorMessage));
        rollback.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        rollback.set(RightHandExtractTask::getUpdateBy, String.valueOf(userId));
        extractTaskService.update(rollback);
    }

    private void appendExpectedTrace(LambdaUpdateWrapper<RightHandExtractTask> update, String expectedTraceId) {
        if (expectedTraceId == null) {
            update.isNull(RightHandExtractTask::getBillingTraceId);
        } else {
            update.eq(RightHandExtractTask::getBillingTraceId, expectedTraceId);
        }
    }

    private StoryboardBillingEstimateContext loadStoryboardBillingEstimateContext(
            Long projectId,
            Long episodeId,
            Long userId,
            String agentCode,
            String mode,
            String modelCode,
            List<Long> sceneIds) {
        String promptTemplate = helper.loadPromptByName(agentCode);
        List<RightHandRolePropScene> characterList = rpsService.list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                .eq(RightHandRolePropScene::getProjectId, projectId)
                .eq(RightHandRolePropScene::getAssetType, ASSET_TYPE_CHARACTER)
                .eq(RightHandRolePropScene::getUserId, userId)
                .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL));
        List<RightHandRolePropScene> propList = rpsService.list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                .eq(RightHandRolePropScene::getProjectId, projectId)
                .eq(RightHandRolePropScene::getAssetType, ASSET_TYPE_PROP)
                .eq(RightHandRolePropScene::getUserId, userId)
                .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL));

        List<Long> characterIds =
                characterList.stream().map(RightHandRolePropScene::getId).collect(Collectors.toList());
        List<Long> propIds =
                propList.stream().map(RightHandRolePropScene::getId).collect(Collectors.toList());
        List<RightHandRolePropSceneForm> characterForms = CollectionUtil.isEmpty(characterIds)
                ? new ArrayList<>()
                : rpsFormService.list(Wrappers.<RightHandRolePropSceneForm>lambdaQuery()
                        .in(RightHandRolePropSceneForm::getAssetId, characterIds)
                        .eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL));
        List<RightHandRolePropSceneForm> propForms = CollectionUtil.isEmpty(propIds)
                ? new ArrayList<>()
                : rpsFormService.list(Wrappers.<RightHandRolePropSceneForm>lambdaQuery()
                        .in(RightHandRolePropSceneForm::getAssetId, propIds)
                        .eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL));
        Map<Long, RightHandRolePropScene> characterIdx = characterList.stream()
                .collect(Collectors.toMap(RightHandRolePropScene::getId, value -> value, (a, b) -> a));
        Map<Long, RightHandRolePropScene> propIdx =
                propList.stream().collect(Collectors.toMap(RightHandRolePropScene::getId, value -> value, (a, b) -> a));
        List<String> audioReferenceNames =
                roleAudioReferenceResolver.loadAvailableReferenceNames(characterList, projectId, episodeId, userId);
        List<String> videoReferenceNames = loadVideoReferenceNames(projectId, episodeId, userId);
        Map<Long, List<RightHandRolePropSceneFormImage>> characterImagesByAsset =
                loadInUseFormImagesByAssets(new LinkedHashSet<>(characterIds), userId);
        Map<Long, List<RightHandRolePropSceneFormImage>> propImagesByAsset =
                loadInUseFormImagesByAssets(new LinkedHashSet<>(propIds), userId);

        Map<Long, List<RightHandRolePropSceneForm>> sceneFormsByAsset = new HashMap<>();
        if (CollectionUtil.isNotEmpty(sceneIds)) {
            List<RightHandRolePropSceneForm> sceneForms =
                    rpsFormService.list(Wrappers.<RightHandRolePropSceneForm>lambdaQuery()
                            .in(RightHandRolePropSceneForm::getAssetId, sceneIds)
                            .eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL));
            sceneFormsByAsset =
                    sceneForms.stream().collect(Collectors.groupingBy(RightHandRolePropSceneForm::getAssetId));
        }
        return new StoryboardBillingEstimateContext(
                promptTemplate,
                modelCode,
                mode,
                episodeId,
                userId,
                characterIdx,
                characterForms,
                propIdx,
                propForms,
                sceneFormsByAsset,
                characterImagesByAsset,
                propImagesByAsset,
                videoReferenceNames,
                audioReferenceNames,
                AGENT_CODE_STORYBOARD_WRITER.equals(agentCode),
                SHOT_FLOOR_AGENT_CODES.contains(agentCode),
                loadShotDensityFloorConfig());
    }

    private BillingCalcResult estimateBatchCost(
            BatchPlanItem batch,
            RightHandRolePropScene scene,
            AiModelConfigVo modelConfig,
            StoryboardBillingEstimateContext context) {
        List<RightHandRolePropSceneForm> sceneForms =
                context.sceneFormsByAsset().getOrDefault(scene.getId(), new ArrayList<>());
        Integer minShotFloor = context.injectShotFloor()
                ? calcMinShotFloor(batch.getCharCount(), context.mode(), context.shotFloorConfig())
                : null;
        String userContent = buildLlmInput(
                batch,
                scene,
                sceneForms,
                context.characterIdx(),
                context.characterForms(),
                context.propIdx(),
                context.propForms(),
                context.mode(),
                context.episodeId(),
                context.userId(),
                context.videoReferenceNames(),
                context.audioReferenceNames(),
                minShotFloor,
                context.characterImagesByAsset(),
                context.propImagesByAsset());
        int inputCharsEstimate =
                helper.estimateLlmInputChars(context.promptTemplate(), userContent, context.modelCode());
        int outputCharsEstimate = (int) Math.min(Math.ceil(inputCharsEstimate * 0.8D), Integer.MAX_VALUE);
        Map<String, Object> params = new HashMap<>();
        params.put("inputChars", inputCharsEstimate);
        params.put("inputTokens", BillingConstants.charsToTokens(inputCharsEstimate));
        params.put("outputTokens", BillingConstants.charsToTokens(outputCharsEstimate));
        params.put("estimatedOutputChars", outputCharsEstimate);
        params.put("totalChars", inputCharsEstimate + outputCharsEstimate);
        helper.applyLlmBillingLimits(params, 1);
        BillingInput billingInput = new BillingInput("TEXT", params);

        BillingCalcResult result = billingAmountCalculator.calculatePreHoldAmount(modelConfig, billingInput);
        if (Objects.nonNull(result) && result.isMatched()) {
            return result;
        }
        BigDecimal rawUnitPrice =
                Objects.nonNull(modelConfig.getCostCredits()) ? modelConfig.getCostCredits() : BigDecimal.ZERO;
        BigDecimal displayUnitPrice =
                billingPriceMultiplierService.apply(rawUnitPrice, modelConfig.getBillingMultiplier());
        BigDecimal unitPrice = Boolean.TRUE.equals(modelConfig.getIsFree()) ? BigDecimal.ZERO : displayUnitPrice;
        BillingSnapshot fallbackSnap = new BillingSnapshot();
        fallbackSnap.setModelId(modelConfig.getId());
        fallbackSnap.setModelName(modelConfig.getModelCode());
        fallbackSnap.setModelType(MODEL_TYPE_TEXT.toUpperCase());
        fallbackSnap.setBillingMode("FIXED");
        fallbackSnap.setUnitPrice(displayUnitPrice);
        fallbackSnap.setBaseAmount(rawUnitPrice);
        fallbackSnap.setIsFree(Boolean.TRUE.equals(modelConfig.getIsFree()));
        fallbackSnap.setModelBillingMultiplier(
                billingPriceMultiplierService.resolveModelMultiplier(modelConfig.getBillingMultiplier()));
        fallbackSnap.setGlobalBillingMultiplier(billingPriceMultiplierService.getGlobalMultiplier());
        fallbackSnap.setFinalBillingMultiplier(
                fallbackSnap.getModelBillingMultiplier().multiply(fallbackSnap.getGlobalBillingMultiplier()));
        fallbackSnap.setPreHoldAmount(unitPrice);
        fallbackSnap.setEstimatedInputTokens(BillingConstants.charsToTokens(inputCharsEstimate));
        fallbackSnap.setEstimatedOutputTokens(BillingConstants.charsToTokens(outputCharsEstimate));
        return BillingCalcResult.fixed(unitPrice, fallbackSnap);
    }

    private record StoryboardBillingEstimateContext(
            String promptTemplate,
            String modelCode,
            String mode,
            Long episodeId,
            Long userId,
            Map<Long, RightHandRolePropScene> characterIdx,
            List<RightHandRolePropSceneForm> characterForms,
            Map<Long, RightHandRolePropScene> propIdx,
            List<RightHandRolePropSceneForm> propForms,
            Map<Long, List<RightHandRolePropSceneForm>> sceneFormsByAsset,
            Map<Long, List<RightHandRolePropSceneFormImage>> characterImagesByAsset,
            Map<Long, List<RightHandRolePropSceneFormImage>> propImagesByAsset,
            List<String> videoReferenceNames,
            List<String> audioReferenceNames,
            boolean useShotGroupSplit,
            boolean injectShotFloor,
            ShotDensityFloorConfig shotFloorConfig) {}

    private BillingCalcResult estimateTextCostFromChars(
            long inputChars, long outputChars, AiModelConfigVo modelConfig) {
        return estimateTextCostFromChars(inputChars, outputChars, modelConfig, 1);
    }

    private BillingCalcResult estimateTextCostFromChars(
            long inputChars, long outputChars, AiModelConfigVo modelConfig, int expectedCallCount) {
        int safeInputChars = (int) Math.min(Math.max(inputChars, 0L), Integer.MAX_VALUE);
        int safeOutputChars = (int) Math.min(Math.max(outputChars, 0L), Integer.MAX_VALUE);
        Map<String, Object> params = new HashMap<>();
        params.put("inputChars", safeInputChars);
        params.put("inputTokens", BillingConstants.charsToTokens(safeInputChars));
        params.put("outputTokens", BillingConstants.charsToTokens(safeOutputChars));
        params.put("estimatedOutputChars", safeOutputChars);
        params.put("totalChars", (long) safeInputChars + safeOutputChars);
        helper.applyLlmBillingLimits(params, expectedCallCount);
        BillingInput billingInput = new BillingInput("TEXT", params);

        BillingCalcResult result = billingAmountCalculator.calculatePreHoldAmount(modelConfig, billingInput);
        if (Objects.nonNull(result) && result.isMatched()) {
            return result;
        }
        BigDecimal rawUnitPrice =
                Objects.nonNull(modelConfig.getCostCredits()) ? modelConfig.getCostCredits() : BigDecimal.ZERO;
        BigDecimal displayUnitPrice =
                billingPriceMultiplierService.apply(rawUnitPrice, modelConfig.getBillingMultiplier());
        BigDecimal unitPrice = Boolean.TRUE.equals(modelConfig.getIsFree()) ? BigDecimal.ZERO : displayUnitPrice;
        BillingSnapshot fallbackSnap = new BillingSnapshot();
        fallbackSnap.setModelId(modelConfig.getId());
        fallbackSnap.setModelName(modelConfig.getModelCode());
        fallbackSnap.setModelType(MODEL_TYPE_TEXT.toUpperCase());
        fallbackSnap.setBillingMode("FIXED");
        fallbackSnap.setUnitPrice(displayUnitPrice);
        fallbackSnap.setBaseAmount(rawUnitPrice);
        fallbackSnap.setIsFree(Boolean.TRUE.equals(modelConfig.getIsFree()));
        fallbackSnap.setModelBillingMultiplier(
                billingPriceMultiplierService.resolveModelMultiplier(modelConfig.getBillingMultiplier()));
        fallbackSnap.setGlobalBillingMultiplier(billingPriceMultiplierService.getGlobalMultiplier());
        fallbackSnap.setFinalBillingMultiplier(
                fallbackSnap.getModelBillingMultiplier().multiply(fallbackSnap.getGlobalBillingMultiplier()));
        fallbackSnap.setPreHoldAmount(unitPrice);
        fallbackSnap.setEstimatedInputTokens(BillingConstants.charsToTokens(safeInputChars));
        fallbackSnap.setEstimatedOutputTokens(BillingConstants.charsToTokens(safeOutputChars));
        return BillingCalcResult.fixed(unitPrice, fallbackSnap);
    }

    private String buildSlimBatchBillingSnapshotJson(
            String batchType,
            BigDecimal totalFrozen,
            BillingSnapshot settleSnapshot,
            int estimatedInputTokens,
            int estimatedOutputTokens,
            List<Map<String, Object>> items,
            Map<String, Object> splitSummary) {
        if (Objects.isNull(settleSnapshot) && CollectionUtil.isEmpty(items) && Objects.isNull(splitSummary)) {
            return null;
        }

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("batchType", batchType);
        root.put("itemCount", CollectionUtil.isEmpty(items) ? 0 : items.size());
        root.put("preHoldAmount", totalFrozen);
        if (Objects.nonNull(settleSnapshot)) {
            BillingSnapshot snapshot = OBJECT_MAPPER.convertValue(settleSnapshot, BillingSnapshot.class);
            snapshot.setRequestParams(null);
            snapshot.setMatchedRuleConditions(null);
            snapshot.setPreHoldAmount(totalFrozen);
            snapshot.setEstimatedInputTokens(estimatedInputTokens);
            snapshot.setEstimatedOutputTokens(estimatedOutputTokens);
            snapshot.setActualInputTokens(null);
            snapshot.setActualOutputTokens(null);
            snapshot.setActualAmount(null);
            snapshot.setRefundAmount(null);
            snapshot.setSettleTime(null);
            snapshot.setTextSettleDone(false);
            snapshot.setExtraChargeRequired(null);
            snapshot.setExtraChargeActual(null);
            snapshot.setPartialExtraCharge(null);
            root.put("settleSnapshot", snapshot);
        }
        if (Objects.nonNull(splitSummary)) {
            root.put("split", splitSummary);
        }
        root.put("items", CollectionUtil.isEmpty(items) ? Collections.emptyList() : items);
        try {
            return OBJECT_MAPPER.writeValueAsString(root);
        } catch (Exception e) {
            log.error(
                    Messages.get("log.application_core.rps.service.impl.storyboard_script_service_impl.74", batchType),
                    e);
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.12"));
        }
    }

    private BillingSnapshot chooseSettleSnapshot(BillingSnapshot current, BillingSnapshot candidate) {
        if (Objects.nonNull(current)) {
            return current;
        }
        if (Objects.isNull(candidate)) {
            return null;
        }
        BillingSnapshot snapshot = OBJECT_MAPPER.convertValue(candidate, BillingSnapshot.class);
        snapshot.setRequestParams(null);
        snapshot.setMatchedRuleConditions(null);
        return snapshot;
    }

    private boolean isSameSettlePricing(BillingSnapshot current, BillingSnapshot candidate) {
        if (Objects.isNull(current) || Objects.isNull(candidate)) {
            return true;
        }
        return Objects.equals(current.getMeterType(), candidate.getMeterType())
                && Objects.equals(current.getBillingMode(), candidate.getBillingMode())
                && Objects.equals(current.getBillingRuleJson(), candidate.getBillingRuleJson())
                && Objects.equals(current.getInputPricePerMillion(), candidate.getInputPricePerMillion())
                && Objects.equals(current.getOutputPricePerMillion(), candidate.getOutputPricePerMillion())
                && Objects.equals(current.getPricePerSecond(), candidate.getPricePerSecond())
                && Objects.equals(current.getSkuPackagePrice(), candidate.getSkuPackagePrice())
                && Objects.equals(current.getFinalBillingMultiplier(), candidate.getFinalBillingMultiplier());
    }

    private Map<String, Object> buildSlimBatchBillingItem(BatchPlanItem plan, BigDecimal amount) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("b", Objects.isNull(plan) ? null : plan.getBatchIndex());
        item.put("s", Objects.isNull(plan) ? null : plan.getSceneId());
        if (Objects.nonNull(plan) && Objects.nonNull(plan.getShotGroupPlanId())) {
            item.put("p", plan.getShotGroupPlanId());
        }
        item.put("c", Objects.isNull(plan) ? 0 : plan.getCharCount());
        item.put("a", amount);
        return item;
    }

    private Map<String, Object> buildSplitBillingSummary(long[] splitChars, BigDecimal amount) {
        Map<String, Object> split = new LinkedHashMap<>();
        split.put("ic", splitChars[0]);
        split.put("oc", splitChars[1]);
        split.put("a", amount);
        return split;
    }

    private int safeToken(Integer value) {
        return Objects.isNull(value) ? 0 : value;
    }

    private String buildLockKey(Long projectId, Long episodeId) {
        return "storyboard:script:lock:" + projectId + ":" + episodeId;
    }

    private void releaseProjectLockQuietly(Long projectId, Long episodeId, String lockToken) {
        if (Objects.isNull(projectId) || Objects.isNull(episodeId) || StrUtil.isBlank(lockToken)) {
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.75", projectId, episodeId));
            return;
        }
        try {
            projectLockGuard.releaseIfMatch(buildLockKey(projectId, episodeId), lockToken);
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.76",
                    projectId,
                    episodeId,
                    e.getMessage()));
        }
    }

    private void touchExtractTask(Long taskId, String expectedTraceId) {
        if (Objects.isNull(taskId)) {
            return;
        }
        try {
            LambdaUpdateWrapper<RightHandExtractTask> upd = Wrappers.lambdaUpdate();
            upd.eq(RightHandExtractTask::getId, taskId);
            upd.eq(RightHandExtractTask::getBillingTraceId, expectedTraceId);
            upd.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            extractTaskService.update(upd);
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.77", taskId, e.getMessage()));
        }
    }

    private boolean isUserVisibleSubmitError(String msg) {
        if (StrUtil.isBlank(msg)) {
            return false;
        }
        if (msg.contains("余额不足")
                || msg.contains("账户异常")
                || msg.contains("账户冻结")
                || msg.contains("额度不足")
                || msg.contains("系统繁忙")) {
            return true;
        }
        if (msg.contains("视觉资产库为空")
                || msg.contains("暂无剧情可拆")
                || msg.contains("任务处理中")
                || msg.contains("场景缺少")
                || msg.contains("场景ID列表存在不可用项")) {
            return true;
        }
        if (msg.contains("模型未配置")
                || msg.contains("模型不存在")
                || msg.contains("模型不可用")
                || msg.contains("智能体配置异常")
                || msg.contains("智能体不存在")
                || msg.contains("智能体停用")) {
            return true;
        }
        if (msg.contains("项目不存在")
                || msg.contains("请先选择风格")
                || msg.contains("画面比例")
                || msg.contains("剧本类型")
                || msg.contains("视频风格")) {
            return true;
        }
        if (msg.contains("已存在分镜脚本")) {
            return true;
        }
        return false;
    }

    private void failBatchAndRefund(
            Long taskId, String expectedTraceId, RightHandStoryboardBatch batch, Long userId, String errMsg) {
        if (Objects.isNull(batch)) {
            return;
        }
        try {
            transactionTemplate.executeWithoutResult(status -> {
                extractBillingService.assertTextTaskBusinessCommit(taskId, userId, expectedTraceId);
                LambdaUpdateWrapper<RightHandStoryboardBatch> upd = Wrappers.lambdaUpdate();
                upd.eq(RightHandStoryboardBatch::getId, batch.getId());
                upd.eq(RightHandStoryboardBatch::getParentTaskId, taskId);
                upd.eq(RightHandStoryboardBatch::getStatus, BATCH_STATUS_PROCESSING);
                upd.eq(RightHandStoryboardBatch::getDelFlag, DEL_FLAG_NORMAL);
                upd.set(RightHandStoryboardBatch::getStatus, BATCH_STATUS_FAILED);
                upd.set(RightHandStoryboardBatch::getBillingStatus, BILLING_STATUS_REFUNDED);
                upd.set(RightHandStoryboardBatch::getErrorMessage, StrUtil.sub(errMsg, 0, 500));
                upd.set(RightHandStoryboardBatch::getUpdateTime, DateUtils.getNowDate());
                if (!storyboardBatchService.update(upd)) {
                    throw new ServiceException(
                            Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.30"));
                }
                updatePlanStatus(batch.getShotGroupPlanId(), PLAN_STATUS_FAILED, StrUtil.sub(errMsg, 0, 500));
            });
        } catch (TextTaskExecutionRejectedException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.78",
                    batch.getId(),
                    ex.getMessage()));
        }
    }

    private void cancelBatchAndRefund(
            Long taskId, String expectedTraceId, RightHandStoryboardBatch batch, Long userId, String reason) {
        if (Objects.isNull(batch)) {
            return;
        }
        try {
            transactionTemplate.executeWithoutResult(status -> {
                extractBillingService.assertTextTaskBusinessCommit(taskId, userId, expectedTraceId);
                LambdaUpdateWrapper<RightHandStoryboardBatch> upd = Wrappers.lambdaUpdate();
                upd.eq(RightHandStoryboardBatch::getId, batch.getId());
                upd.eq(RightHandStoryboardBatch::getParentTaskId, taskId);
                upd.eq(RightHandStoryboardBatch::getStatus, BATCH_STATUS_PENDING);
                upd.eq(RightHandStoryboardBatch::getDelFlag, DEL_FLAG_NORMAL);
                upd.set(RightHandStoryboardBatch::getStatus, BATCH_STATUS_CANCELLED);
                upd.set(RightHandStoryboardBatch::getBillingStatus, BILLING_STATUS_REFUNDED);
                upd.set(RightHandStoryboardBatch::getErrorMessage, StrUtil.sub(reason, 0, 500));
                upd.set(RightHandStoryboardBatch::getUpdateTime, DateUtils.getNowDate());
                if (!storyboardBatchService.update(upd)) {
                    throw new ServiceException(
                            Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.30"));
                }
                updatePlanStatus(batch.getShotGroupPlanId(), PLAN_STATUS_CANCELLED, StrUtil.sub(reason, 0, 500));
            });
        } catch (TextTaskExecutionRejectedException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.79",
                    batch.getId(),
                    ex.getMessage()));
        }
    }

    private void markTaskPartialFailed(Long taskId, String expectedTraceId, String reason) {
        try {
            LambdaUpdateWrapper<RightHandExtractTask> upd = Wrappers.lambdaUpdate();
            upd.eq(RightHandExtractTask::getId, taskId);
            upd.eq(RightHandExtractTask::getBillingTraceId, expectedTraceId);
            upd.set(RightHandExtractTask::getStatus, TASK_STATUS_PARTIAL_FAILED);
            upd.set(RightHandExtractTask::getErrorMessage, StrUtil.sub(reason, 0, 500))
                    .set(
                            RightHandExtractTask::getErrorDetailJson,
                            TaskErrorSnapshot.fromMessage(StrUtil.sub(reason, 0, 500)));
            upd.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            extractTaskService.update(upd);
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.80",
                    taskId,
                    ex.getMessage()));
        }
    }

    private boolean settleResumeBatches(Long taskId, Long userId, String expectedTraceId) {
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (Objects.isNull(task) || !Objects.equals(expectedTraceId, task.getBillingTraceId())) {
            log.info(Messages.get("log.application_core.rps.service.impl.storyboard_script_service_impl.81", taskId));
            throw new TextTaskExecutionRejectedException();
        }
        if (Objects.nonNull(task)
                && extractBillingService.resolveTextCallBillingContext(taskId).mediaTaskBilling()) {
            Map<String, Object> usageData = extractBillingService.aggregateTokenUsage(taskId);
            if (!Boolean.TRUE.equals(usageData.get("aggregation_complete"))) {
                log.warn(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_script_service_impl.82", taskId));
                return false;
            }
            return extractBillingService.settleBilling(taskId, userId, usageData, expectedTraceId);
        }
        if (Objects.isNull(task) || !hasResumeMarker(task.getRemark())) {
            log.warn(Messages.get("log.application_core.rps.service.impl.storyboard_script_service_impl.83", taskId));
            return false;
        }
        boolean finalized = finalizeMarkedResumeRound(task, userId);
        if (!finalized) {
            markResumeBillingPending(taskId, expectedTraceId);
        }
        return finalized;
    }

    private RightHandExtractTask finalizePreviousResumeRoundBeforeRetry(RightHandExtractTask task, Long userId) {
        if (!hasResumeMarker(task.getRemark())) {
            return task;
        }
        if (!finalizeMarkedResumeRound(task, userId)) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.26"));
        }
        RightHandExtractTask refreshed = extractTaskService.selectRightHandExtractTaskById(task.getId());
        if (Objects.isNull(refreshed) || hasResumeMarker(refreshed.getRemark())) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.26"));
        }
        return refreshed;
    }

    private boolean finalizeMarkedResumeRound(RightHandExtractTask task, Long userId) {
        StoryboardResumeBillingExecutor.ResumeMarker marker;
        try {
            marker = StoryboardResumeBillingExecutor.parseMarker(task.getRemark());
        } catch (RuntimeException e) {
            log.error(
                    Messages.get(
                            "log.application_core.rps.service.impl.storyboard_script_service_impl.84",
                            task.getId(),
                            task.getRemark()),
                    e);
            return false;
        }
        List<RightHandStoryboardBatch> roundBatches =
                storyboardBatchService.list(Wrappers.<RightHandStoryboardBatch>lambdaQuery()
                        .eq(RightHandStoryboardBatch::getParentTaskId, task.getId())
                        .eq(RightHandStoryboardBatch::getRetryRound, marker.retryRound())
                        .eq(RightHandStoryboardBatch::getDelFlag, DEL_FLAG_NORMAL));
        BigDecimal succeededAmount = roundBatches.stream()
                .filter(batch -> BATCH_STATUS_SUCCEEDED.equalsIgnoreCase(batch.getStatus()))
                .map(RightHandStoryboardBatch::getFrozenAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal refundAmount =
                marker.frozenAmount().subtract(succeededAmount).max(BigDecimal.ZERO);
        StoryboardResumeBillingExecutor.BillingResult result = StoryboardResumeBillingExecutor.execute(
                () -> {
                    if (succeededAmount.compareTo(BigDecimal.ZERO) > 0) {
                        accountUpdateService.settle(
                                userId, succeededAmount, marker.traceId(), BIZ_TYPE_CREATE, "分镜脚本续生结算");
                    }
                },
                () -> {
                    if (refundAmount.compareTo(BigDecimal.ZERO) > 0) {
                        accountUpdateService.refund(
                                userId, refundAmount, marker.traceId(), BIZ_TYPE_CREATE, "分镜脚本续生退款");
                    }
                });
        if (!result.succeeded()) {
            log.error(
                    Messages.get(
                            "log.application_core.rps.service.impl.storyboard_script_service_impl.85",
                            task.getId(),
                            marker.traceId()),
                    result.error());
            return false;
        }
        for (RightHandStoryboardBatch batch : roundBatches) {
            LambdaUpdateWrapper<RightHandStoryboardBatch> billing = Wrappers.lambdaUpdate();
            billing.eq(RightHandStoryboardBatch::getId, batch.getId());
            billing.set(
                    RightHandStoryboardBatch::getBillingStatus,
                    StoryboardResumeBillingExecutor.terminalBatchBillingStatus(
                            false, BATCH_STATUS_SUCCEEDED.equalsIgnoreCase(batch.getStatus())));
            billing.set(RightHandStoryboardBatch::getUpdateTime, DateUtils.getNowDate());
            storyboardBatchService.update(billing);
        }
        log.info(Messages.get(
                "log.application_core.rps.service.impl.storyboard_script_service_impl.86",
                task.getId(),
                marker.traceId(),
                marker.retryRound(),
                succeededAmount,
                refundAmount));
        return clearResumeMarker(task.getId(), task.getBillingTraceId(), task.getRemark());
    }

    private boolean hasResumeMarker(String remark) {
        return StrUtil.startWith(remark, "RESUME_TRACE:");
    }

    private void markResumeBillingPending(Long taskId, String expectedTraceId) {
        LambdaUpdateWrapper<RightHandExtractTask> pending = Wrappers.lambdaUpdate();
        pending.eq(RightHandExtractTask::getId, taskId);
        pending.eq(RightHandExtractTask::getBillingTraceId, expectedTraceId);
        pending.set(RightHandExtractTask::getErrorMessage, "续生计费处理中")
                .set(
                        RightHandExtractTask::getErrorDetailJson,
                        TaskErrorSnapshot.fromMessage(Messages.get(
                                "error.application_core.rps.service.impl.storyboard_script_service_impl.46")));
        pending.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        extractTaskService.update(pending);
    }

    private boolean clearResumeMarker(Long taskId, String expectedTraceId, String expectedMarker) {
        if (StrUtil.isBlank(expectedMarker)) {
            return false;
        }
        try {
            LambdaUpdateWrapper<RightHandExtractTask> clearUpd = Wrappers.lambdaUpdate();
            clearUpd.eq(RightHandExtractTask::getId, taskId);
            clearUpd.eq(RightHandExtractTask::getBillingTraceId, expectedTraceId);
            clearUpd.eq(RightHandExtractTask::getRemark, expectedMarker);
            clearUpd.set(RightHandExtractTask::getRemark, null);
            return extractTaskService.update(clearUpd);
        } catch (Exception e) {
            log.error(
                    Messages.get("log.application_core.rps.service.impl.storyboard_script_service_impl.87", taskId), e);
            return false;
        }
    }

    private void sendMqMessage(Long taskId, Long projectId, Long episodeId, Long userId, String modelCode) {
        boolean enqueued = dualModeTaskDispatcher.dispatch(
                taskId,
                projectId,
                episodeId,
                userId,
                modelCode,
                TASK_TYPE_STORYBOARD_SCRIPT_BATCH,
                () -> batchTaskLocalOrchestrator.run(
                        taskId,
                        userId,
                        LOCAL_SPEC,
                        () -> doStoryboardScriptBatch(
                                taskId, userId, taskQueueService.currentLocalDispatchToken(taskId)),
                        () -> assetExtractService.releaseBatchFormLocks(
                                taskId,
                                TASK_TYPE_STORYBOARD_SCRIPT_BATCH,
                                taskQueueService.currentLocalDispatchToken(taskId))));
        if (!enqueued) {
            log.error(Messages.get("log.application_core.rps.service.impl.storyboard_script_service_impl.88", taskId));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
        }
    }

    private boolean isCurrentTextExecutionCycle(Long taskId, Long userId, String expectedTraceId) {
        if (Objects.isNull(taskId) || Objects.isNull(userId) || StrUtil.isBlank(expectedTraceId)) {
            return false;
        }
        return extractTaskService.count(Wrappers.<RightHandExtractTask>lambdaQuery()
                        .eq(RightHandExtractTask::getId, taskId)
                        .eq(RightHandExtractTask::getUserId, userId)
                        .eq(RightHandExtractTask::getBillingTraceId, expectedTraceId)
                        .eq(RightHandExtractTask::getBillingStatus, BILLING_STATUS_FROZEN)
                        .in(RightHandExtractTask::getStatus, TASK_STATUS_PROCESSING, TASK_STATUS_FINALIZING))
                == 1L;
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
                TASK_TYPE_STORYBOARD_SCRIPT_BATCH,
                () -> batchTaskLocalOrchestrator.run(
                        taskId,
                        userId,
                        LOCAL_SPEC,
                        () -> doStoryboardScriptBatch(
                                taskId, userId, taskQueueService.currentLocalDispatchToken(taskId)),
                        () -> assetExtractService.releaseBatchFormLocks(
                                taskId,
                                TASK_TYPE_STORYBOARD_SCRIPT_BATCH,
                                taskQueueService.currentLocalDispatchToken(taskId))),
                dispatchMode,
                dispatchToken);
        if (!enqueued) {
            log.error(Messages.get("log.application_core.rps.service.impl.storyboard_script_service_impl.89", taskId));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
        }
    }

    private static class ShotDensityFloorConfig {
        private final int charsPerShot;
        private final double standardRatio;
        private final double detailedRatio;
        private final int maxFloor;

        private ShotDensityFloorConfig(int charsPerShot, double standardRatio, double detailedRatio, int maxFloor) {
            this.charsPerShot = charsPerShot;
            this.standardRatio = standardRatio;
            this.detailedRatio = detailedRatio;
            this.maxFloor = maxFloor;
        }
    }

    private ShotDensityFloorConfig loadShotDensityFloorConfig() {
        int charsPerShot = DEFAULT_CHARS_PER_SHOT;
        double standardRatio = DEFAULT_STANDARD_RATIO;
        double detailedRatio = DEFAULT_DETAILED_RATIO;
        int maxFloor = DEFAULT_MAX_FLOOR;
        try {
            LambdaQueryWrapper<RightHandConfig> wrapper = Wrappers.lambdaQuery();
            wrapper.eq(RightHandConfig::getCategory, CONFIG_CATEGORY_STORYBOARD);
            wrapper.eq(RightHandConfig::getConfigName, CONFIG_KEY_SHOT_DENSITY_FLOOR);
            wrapper.eq(RightHandConfig::getDelFlag, DEL_FLAG_NORMAL);
            wrapper.select(RightHandConfig::getConfigValue);
            wrapper.last("LIMIT 1");
            RightHandConfig cfg =
                    rightHandConfigService.list(wrapper).stream().findFirst().orElse(null);
            if (Objects.nonNull(cfg) && StrUtil.isNotBlank(cfg.getConfigValue())) {
                JsonNode node = OBJECT_MAPPER.readTree(cfg.getConfigValue());
                int cps = node.path("charsPerShot").asInt(0);
                double sr = node.path("standardRatio").asDouble(0);
                double dr = node.path("detailedRatio").asDouble(0);
                int mf = node.path("maxFloor").asInt(0);
                if (cps > 0) {
                    charsPerShot = cps;
                }
                if (sr > 1) {
                    standardRatio = sr;
                }
                if (dr > 1) {
                    detailedRatio = dr;
                }
                if (mf > 0) {
                    maxFloor = mf;
                }
            }
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.90", e.getMessage()));
        }
        if (detailedRatio <= standardRatio) {
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.91",
                    standardRatio,
                    detailedRatio));
            standardRatio = DEFAULT_STANDARD_RATIO;
            detailedRatio = DEFAULT_DETAILED_RATIO;
        }
        return new ShotDensityFloorConfig(charsPerShot, standardRatio, detailedRatio, maxFloor);
    }

    private int calcUncappedShotFloor(int charCount, String mode, ShotDensityFloorConfig cfg) {
        int base = Math.max(1, (int) Math.ceil((double) charCount / cfg.charsPerShot));
        double ratio = 1.0;
        if (Objects.equals(StoryboardShotDensityEnum.STANDARD.getValue(), mode)) {
            ratio = cfg.standardRatio;
        } else if (Objects.equals(StoryboardShotDensityEnum.DETAILED.getValue(), mode)) {
            ratio = cfg.detailedRatio;
        }
        return Math.max(1, (int) Math.ceil(base * ratio));
    }

    private int calcMinShotFloor(int charCount, String mode, ShotDensityFloorConfig cfg) {
        int floor = calcUncappedShotFloor(charCount, mode, cfg);
        if (floor > cfg.maxFloor) {
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.92",
                    charCount,
                    mode,
                    floor,
                    cfg.maxFloor));
            floor = cfg.maxFloor;
        }
        return floor;
    }

    private String buildShotFloorWarning(List<BatchPlanItem> batchPlans, String agentCode, String mode) {
        if (!SHOT_FLOOR_AGENT_CODES.contains(agentCode) || CollectionUtil.isEmpty(batchPlans)) {
            return null;
        }
        ShotDensityFloorConfig cfg = loadShotDensityFloorConfig();
        List<String> overlongItems = new ArrayList<>();
        for (BatchPlanItem plan : batchPlans) {
            if (Objects.isNull(plan)) {
                continue;
            }
            if (calcUncappedShotFloor(plan.getCharCount(), mode, cfg) > cfg.maxFloor) {
                String label = CollectionUtil.isEmpty(plan.getSceneCodes())
                        ? "剧本片段" + (Convert.toInt(plan.getBatchIndex(), 0) + 1)
                        : "场次" + plan.getSceneCodes().get(0);
                overlongItems.add(label);
            }
        }
        if (overlongItems.isEmpty()) {
            return null;
        }
        String sample = overlongItems.stream().limit(3).collect(Collectors.joining("、"));
        String head = overlongItems.size() > 3 ? sample + " 等 " + overlongItems.size() + " 个片段" : sample;
        log.info(Messages.get(
                "log.application_core.rps.service.impl.storyboard_script_service_impl.93",
                mode,
                cfg.maxFloor,
                overlongItems));
        return head + "内容较长，AI 单次强制的最低镜头数已按 " + cfg.maxFloor + " 镜封顶（AI 仍会按内容自行多拆，不受此限制）；如需更高拆分密度，建议缩短单集剧本或改用专业版";
    }

    private String buildDirectAssetDictionary(
            Long projectId, Long episodeId, Long userId, List<RightHandRolePropScene> sceneList) {
        StringBuilder dictionary = new StringBuilder();
        dictionary.append("【可用场景资产】\n");
        for (RightHandRolePropScene scene : sceneList) {
            dictionary.append("- sceneName：").append(scene.getName()).append("\n");
            appendKv(dictionary, "  场景说明", scene.getIntroduction());
            appendKv(dictionary, "  场景空间数据", scene.getProfileData());
        }

        List<RightHandRolePropScene> otherAssets = rpsService.list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                .select(
                        RightHandRolePropScene::getId,
                        RightHandRolePropScene::getName,
                        RightHandRolePropScene::getAliasesName,
                        RightHandRolePropScene::getIntroduction,
                        RightHandRolePropScene::getAssetType)
                .eq(RightHandRolePropScene::getProjectId, projectId)
                .eq(RightHandRolePropScene::getUserId, userId)
                .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL)
                .in(RightHandRolePropScene::getAssetType, List.of(ASSET_TYPE_CHARACTER, ASSET_TYPE_PROP))
                .orderByAsc(RightHandRolePropScene::getAssetType)
                .orderByAsc(RightHandRolePropScene::getName)
                .orderByAsc(RightHandRolePropScene::getId));
        dictionary.append("\n【角色与道具资产】\n");
        for (RightHandRolePropScene asset : otherAssets) {
            dictionary.append("- ").append(asset.getAssetType()).append("：").append(asset.getName());
            if (StrUtil.isNotBlank(asset.getAliasesName())) {
                dictionary.append("；别名：").append(asset.getAliasesName());
            }
            if (StrUtil.isNotBlank(asset.getIntroduction())) {
                dictionary.append("；说明：").append(asset.getIntroduction());
            }
            dictionary.append("\n");
        }

        Set<Long> allAssetIds = new LinkedHashSet<>();
        sceneList.stream()
                .map(RightHandRolePropScene::getId)
                .filter(Objects::nonNull)
                .forEach(allAssetIds::add);
        otherAssets.stream()
                .map(RightHandRolePropScene::getId)
                .filter(Objects::nonNull)
                .forEach(allAssetIds::add);
        if (CollectionUtil.isNotEmpty(allAssetIds)) {
            List<RightHandRolePropSceneForm> forms =
                    rpsFormService.list(Wrappers.<RightHandRolePropSceneForm>lambdaQuery()
                            .select(
                                    RightHandRolePropSceneForm::getAssetId,
                                    RightHandRolePropSceneForm::getName,
                                    RightHandRolePropSceneForm::getChangeReason,
                                    RightHandRolePropSceneForm::getPromptText)
                            .in(RightHandRolePropSceneForm::getAssetId, allAssetIds)
                            .eq(RightHandRolePropSceneForm::getUserId, userId)
                            .eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL)
                            .orderByAsc(RightHandRolePropSceneForm::getAssetId)
                            .orderByAsc(RightHandRolePropSceneForm::getId));
            Map<Long, String> assetNames = new HashMap<>();
            sceneList.forEach(scene -> assetNames.put(scene.getId(), scene.getName()));
            otherAssets.forEach(asset -> assetNames.put(asset.getId(), asset.getName()));
            dictionary.append("\n【资产形态视觉约束】\n");
            for (RightHandRolePropSceneForm form : forms) {
                String assetName = assetNames.getOrDefault(form.getAssetId(), "未命名资产");
                String formName = StrUtil.blankToDefault(
                        form.getName(),
                        Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.47"));
                dictionary.append("- ").append(buildAssetReferenceName(assetName, formName));
                if (StrUtil.isNotBlank(form.getChangeReason())) {
                    dictionary.append("；变化原因：").append(form.getChangeReason());
                }
                if (StrUtil.isNotBlank(form.getPromptText())) {
                    dictionary.append("；视觉描述：").append(form.getPromptText());
                }
                dictionary.append("\n");
            }
        }
        appendDirectVisualReferenceDictionary(dictionary, sceneList, otherAssets, userId);
        dictionary.append("\n【可引用视频名称】\n");
        appendReferenceNameLine(dictionary, loadVideoReferenceNames(projectId, episodeId, userId));
        List<RightHandRolePropScene> characters = otherAssets.stream()
                .filter(asset -> Objects.equals(ASSET_TYPE_CHARACTER, asset.getAssetType()))
                .collect(Collectors.toList());
        dictionary.append("\n【可引用音频名称】\n");
        appendReferenceNameLine(
                dictionary,
                roleAudioReferenceResolver.loadAvailableReferenceNames(characters, projectId, episodeId, userId));
        dictionary.append("\n");
        return dictionary.toString();
    }

    private void appendDirectVisualReferenceDictionary(
            StringBuilder dictionary,
            List<RightHandRolePropScene> sceneList,
            List<RightHandRolePropScene> otherAssets,
            Long userId) {
        List<RightHandRolePropScene> characters = otherAssets.stream()
                .filter(asset -> Objects.equals(ASSET_TYPE_CHARACTER, asset.getAssetType()))
                .collect(Collectors.toList());
        List<RightHandRolePropScene> props = otherAssets.stream()
                .filter(asset -> Objects.equals(ASSET_TYPE_PROP, asset.getAssetType()))
                .collect(Collectors.toList());
        appendDirectAssetImageCategory(dictionary, "可引用角色图", characters, userId);
        appendDirectAssetImageCategory(dictionary, "可引用道具图", props, userId);

        dictionary.append("\n【可引用场景图】\n");
        for (RightHandRolePropScene scene : sceneList) {
            Set<String> labels = loadAvailableSceneDirectionLabels(scene.getId(), userId);
            if (CollectionUtil.isNotEmpty(labels)) {
                dictionary.append("- ").append(scene.getName()).append("：");
                List<String> entries = new ArrayList<>();
                for (String label : KNOWN_DIRECTION_LABELS) {
                    if (labels.contains(label)) {
                        entries.add("[" + scene.getName() + "_" + label + "]");
                    }
                }
                dictionary.append(String.join("、", entries)).append("\n");
                continue;
            }
            List<RightHandRolePropSceneFormImage> unsplit = loadInUseUnsplitSceneImages(scene.getId(), userId);
            if (CollectionUtil.isNotEmpty(unsplit)) {
                String entryName = pickRepresentativeUnsplitName(scene.getName(), unsplit);
                dictionary
                        .append("- ")
                        .append(scene.getName())
                        .append("：[")
                        .append(entryName)
                        .append("]")
                        .append(buildUnsplitSceneEntry(entryName))
                        .append("\n");
            } else {
                dictionary.append("- ").append(scene.getName()).append("：无可引用场景图，仅使用文字空间描述\n");
            }
        }
    }

    private void appendDirectAssetImageCategory(
            StringBuilder dictionary, String title, List<RightHandRolePropScene> assets, Long userId) {
        dictionary.append("\n【").append(title).append("】\n");
        Set<Long> assetIds = assets.stream()
                .map(RightHandRolePropScene::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Long, List<RightHandRolePropSceneFormImage>> imagesByAsset = loadInUseFormImagesByAssets(assetIds, userId);
        LinkedHashSet<String> names = new LinkedHashSet<>();
        for (RightHandRolePropScene asset : assets) {
            for (RightHandRolePropSceneFormImage image :
                    imagesByAsset.getOrDefault(asset.getId(), Collections.emptyList())) {
                String referenceName = buildAssetReferenceName(asset.getName(), image.getName());
                if (StrUtil.isNotBlank(referenceName)) {
                    names.add("[" + referenceName + "]");
                }
            }
        }
        dictionary.append(names.isEmpty() ? "无" : String.join("、", names)).append("\n");
    }

    private String buildDirectLlmInput(
            BatchPlanItem batch,
            String assetDictionary,
            String mode,
            Integer minShotFloor,
            boolean selective,
            String continuityContext) {
        StringBuilder content = new StringBuilder();
        content.append("【拆分镜头数量指导模式】：").append(mode).append("\n");
        content.append("【批次位置】：第 ")
                .append(batch.getBatchIndex() + 1)
                .append(" 个剧本片段。")
                .append("场次编号与全局镜号均由后端统一分配，模型不得输出数据库ID。\n");
        if (Objects.nonNull(minShotFloor)) {
            content.append("【本片段最低镜头数】：不得少于 ").append(minShotFloor).append(" 个，可按剧情节拍增加。\n");
        }
        if (StrUtil.isNotBlank(continuityContext)) {
            content.append("\n【上一剧本片段承接上下文（只读）】\n")
                    .append(continuityContext)
                    .append("\n")
                    .append("该上下文只用于判断当前片段是否承接同一场次及延续空间/角色状态；")
                    .append("严禁把其中任何文字重复输出到当前片段的 scriptContent/剧本内容。\n");
        }
        if (StrUtil.isNotBlank(batch.getReferenceContext())) {
            content.append("\n【剧本文档参考资料（只读，不进入剧本内容）】\n")
                    .append(batch.getReferenceContext())
                    .append("\n")
                    .append("仅用于理解角色、场景、道具和世界观；禁止复制到 scriptContent/剧本内容。\n");
        }
        if (CollectionUtil.isNotEmpty(batch.getStructureCues())) {
            content.append("\n【当前批次结构提示（只读，不进入剧本内容）】\n");
            batch.getStructureCues()
                    .forEach(cue -> content.append(cue.promptLine()).append("\n"));
            content.append("结构提示按锚点绑定正文，用于判断幕、场次、时空和节奏；禁止复制到 scriptContent/剧本内容。\n");
        }
        content.append("\n【当前有效剧情正文（唯一逐字覆盖源）】\n")
                .append(batch.getMergedPlotContent())
                .append("\n");
        if (CollectionUtil.isNotEmpty(batch.getVisualDirectives())) {
            content.append("\n【显式画面指令（按锚点落实到目标镜头字段）】\n");
            batch.getVisualDirectives()
                    .forEach(directive -> content.append(directive.promptLine()).append("\n"));
            content.append("SHOT_SIZE/CAMERA_ANGLE/CAMERA_MOVEMENT 的值已规范成系统枚举，必须逐字落入对应字段；")
                    .append("FREEZE_FRAME/TRANSITION 必须写入目标镜头动作或视觉字段；")
                    .append("SCREEN_TEXT 必须把具体文字写入目标镜头画面字段。")
                    .append("这些要求不得让模型在有效剧情正文之外扩写 scriptContent/剧本内容。\n");
        }
        content.append("\n")
                .append(assetDictionary)
                .append("\n【场次匹配硬约束】\n")
                .append("1. 你必须先按剧情连续性判断场次，再为每个场次生成一个或多个镜头。\n")
                .append("2. 每个 sceneName 必须逐字选用【可用场景资产】中的名称，不得创造、缩写或近似匹配。\n")
                .append("3. 一个场次的全部镜头必须放在同一个 shots 数组中，场次与镜头不是一一对应。\n")
                .append("4. scenes 与 shots 的数组顺序就是剧情顺序，不得按场景名称重新排序。\n");
        if (selective) {
            content.append("5. 本次是选择性生成：只为【可用场景资产】中列出的场景生成镜头；")
                    .append("剧本中属于其他场景的内容直接跳过，严禁近似绑定到已选场景。")
                    .append("若当前片段完全没有所选场景，必须精确输出 {\"scenes\":[]}。\n");
        }
        return content.toString();
    }

    private String buildContinuityContext(List<String> scriptChunks, int batchIndex, String previousSceneName) {
        if (CollectionUtil.isEmpty(scriptChunks) || batchIndex <= 0 || batchIndex >= scriptChunks.size()) {
            return null;
        }
        String previousChunk = StrUtil.blankToDefault(scriptChunks.get(batchIndex - 1), "");
        String tail =
                StrUtil.subSuf(previousChunk, Math.max(0, previousChunk.length() - STORYBOARD_CONTINUITY_TAIL_SIZE));
        StringBuilder context = new StringBuilder();
        if (StrUtil.isNotBlank(previousSceneName)) {
            context.append("上一成功输出末场景名：").append(previousSceneName).append("\n");
        }
        context.append("上一剧本片段末尾：").append(tail);
        return context.toString();
    }

    private String buildLlmInput(
            BatchPlanItem batch,
            RightHandRolePropScene scene,
            List<RightHandRolePropSceneForm> sceneForms,
            Map<Long, RightHandRolePropScene> characterIdx,
            List<RightHandRolePropSceneForm> characterForms,
            Map<Long, RightHandRolePropScene> propIdx,
            List<RightHandRolePropSceneForm> propForms,
            String mode,
            Long episodeId,
            Long userId,
            List<String> videoReferenceNames,
            List<String> audioReferenceNames,
            Integer minShotFloor) {
        return buildLlmInput(
                batch,
                scene,
                sceneForms,
                characterIdx,
                characterForms,
                propIdx,
                propForms,
                mode,
                episodeId,
                userId,
                videoReferenceNames,
                audioReferenceNames,
                minShotFloor,
                null,
                null);
    }

    private String buildLlmInput(
            BatchPlanItem batch,
            RightHandRolePropScene scene,
            List<RightHandRolePropSceneForm> sceneForms,
            Map<Long, RightHandRolePropScene> characterIdx,
            List<RightHandRolePropSceneForm> characterForms,
            Map<Long, RightHandRolePropScene> propIdx,
            List<RightHandRolePropSceneForm> propForms,
            String mode,
            Long episodeId,
            Long userId,
            List<String> videoReferenceNames,
            List<String> audioReferenceNames,
            Integer minShotFloor,
            Map<Long, List<RightHandRolePropSceneFormImage>> preloadedCharacterImages,
            Map<Long, List<RightHandRolePropSceneFormImage>> preloadedPropImages) {
        if (Objects.isNull(batch)) {
            log.error(Messages.get("log.application_core.rps.service.impl.storyboard_script_service_impl.94"));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.11"));
        }

        StringBuilder sb = new StringBuilder();

        sb.append("【拆分镜头数量指导模式】：").append(mode).append("\n");
        sb.append("【镜号编号口径】：本次只处理当前场次/镜头组，shotNumber 从 001 开始按本次输出顺序递增；" + "不要尝试跨场次连续编号。项目全局镜号由后端按全局 sortOrder 生成。\n");

        if (Objects.nonNull(minShotFloor)) {
            sb.append("【本片段最低镜头数】：本剧本片段约 ")
                    .append(batch.getCharCount())
                    .append(" 字，按当前模式拆分产出的镜头数不得少于 ")
                    .append(minShotFloor)
                    .append(" 个；可以多于此数，不得少于；台词拆分等内容规则要求更多镜头时，以内容规则为准。\n");
        }

        List<String> codes = batch.getSceneCodes();
        if (CollectionUtil.isNotEmpty(codes)) {
            String first = codes.get(0);
            String last = codes.get(codes.size() - 1);
            String range = Objects.equals(first, last) ? first : (first + "-" + last);
            sb.append("【场次序号范围】：")
                    .append(range)
                    .append("（共 ")
                    .append(codes.size())
                    .append(" 个场次节拍）\n");
        }
        sb.append("\n");

        if (Objects.nonNull(batch.getShotGroupPlanId())) {
            if (StrUtil.isNotBlank(batch.getGroupCode())) {
                sb.append("【镜头组编号】：").append(batch.getGroupCode()).append("\n");
            }
            if (Objects.nonNull(batch.getGroupIndex())) {
                sb.append("【镜头组序号】：").append(batch.getGroupIndex()).append("\n");
            }
            appendKv(sb, "上一组承接摘要", batch.getGroupPreviousSummary());
            appendKv(sb, "下一组承接摘要", batch.getGroupNextSummary());
            sb.append("\n【生成约束】\n");
            sb.append("本次只生成当前镜头组。\n");
            sb.append("禁止输出多个 content。\n");
            sb.append("禁止输出数组根节点。\n");
            if (StrUtil.isNotBlank(batch.getGroupCode())) {
                sb.append("镜头组编号使用").append(batch.getGroupCode()).append("。\n");
            }
            sb.append("剧本内容只允许使用当前镜头组剧情。\n\n");
        }

        sb.append("【剧本片段】\n");
        appendKv(sb, "剧情内容", batch.getMergedPlotContent());
        appendKv(sb, "出场人物", joinNames(batch.getMergedCharacters()));
        appendKv(sb, "人物动作事件", batch.getMergedCharacterActions());
        appendKv(sb, "角色状态", batch.getMergedCharacterStates());
        appendKv(sb, "关键台词", joinNames(batch.getMergedKeyDialogues()));
        appendKv(sb, "场次功能", batch.getMergedSceneFunction());
        appendKv(sb, "时间坐标", batch.getMergedTimeOfDay());
        appendKv(sb, "年代坐标", batch.getMergedEraCoordinate());
        appendKv(sb, "日期坐标", batch.getMergedDateCoordinate());
        appendKv(sb, "气候天象", batch.getMergedWeather());

        JsonNode profileNode = null;
        String profileData = Objects.nonNull(scene) ? scene.getProfileData() : null;
        if (StrUtil.isNotBlank(profileData)) {
            try {
                profileNode = OBJECT_MAPPER.readTree(profileData);
                appendField(sb, profileNode, "spatial_position", "空间位置");
                appendField(sb, profileNode, "region_coordinate", "地域坐标");
                appendField(sb, profileNode, "environment_type", "环境类型");
                appendField(sb, profileNode, "spatial_zone_division", "空间区域划分");
                appendField(sb, profileNode, "scene_feature_description", "场景特征描述");
            } catch (Exception e) {
                log.warn(
                        Messages.get(
                                "log.application_core.rps.service.impl.storyboard_script_service_impl.95",
                                Objects.isNull(scene) ? null : scene.getId()),
                        e);
            }
        }
        if (StrUtil.isBlank(batch.getMergedPlotContent()) && Objects.nonNull(scene)) {
            appendKv(sb, "剧情内容兜底", scene.getIntroduction());
        }

        sb.append("\n【视觉资产库】\n");

        Set<String> sceneCharacterNames = new HashSet<>();
        if (CollectionUtil.isNotEmpty(batch.getMergedCharacters())) {
            for (String n : batch.getMergedCharacters()) {
                if (StrUtil.isNotBlank(n)) {
                    sceneCharacterNames.add(n.trim());
                }
            }
        } else {
            sceneCharacterNames = extractSceneCharacterNames(profileNode);
        }

        sb.append("道具图：");
        if (CollectionUtil.isNotEmpty(propForms)) {
            List<String> names = new ArrayList<>();
            Set<Long> propAssetIds = propForms.stream()
                    .map(RightHandRolePropSceneForm::getAssetId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());
            Map<Long, List<RightHandRolePropSceneFormImage>> propImagesByAsset = Objects.nonNull(preloadedPropImages)
                    ? preloadedPropImages
                    : loadInUseFormImagesByAssets(propAssetIds, userId);
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.96",
                    episodeId,
                    userId,
                    propForms.size(),
                    propAssetIds,
                    propImagesByAsset.entrySet().stream()
                            .collect(Collectors.toMap(
                                    Map.Entry::getKey, e -> e.getValue().size()))));
            for (Long assetId : propAssetIds) {
                RightHandRolePropScene parent = propIdx.get(assetId);
                if (Objects.isNull(parent)) {
                    continue;
                }
                List<RightHandRolePropSceneFormImage> imgs =
                        propImagesByAsset.getOrDefault(assetId, Collections.emptyList());
                if (CollectionUtil.isEmpty(imgs)) {
                    continue;
                }
                for (RightHandRolePropSceneFormImage img : imgs) {
                    String refName = buildAssetReferenceName(parent.getName(), img.getName());
                    if (StrUtil.isNotBlank(refName)) {
                        names.add("[" + refName + "]");
                    }
                }
            }
            sb.append(names.isEmpty() ? "无" : String.join("、", names));
        } else {
            sb.append("无");
        }
        sb.append("\n");

        sb.append("角色图：");
        if (CollectionUtil.isNotEmpty(characterForms)) {
            List<String> names = new ArrayList<>();
            Set<Long> charAssetIds = characterForms.stream()
                    .map(RightHandRolePropSceneForm::getAssetId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());
            Map<Long, List<RightHandRolePropSceneFormImage>> charImagesByAsset =
                    Objects.nonNull(preloadedCharacterImages)
                            ? preloadedCharacterImages
                            : loadInUseFormImagesByAssets(charAssetIds, userId);
            Map<Long, String> charAssetIdToName = charAssetIds.stream()
                    .collect(Collectors.toMap(
                            id -> id,
                            id -> Objects.nonNull(characterIdx.get(id))
                                    ? StrUtil.nullToEmpty(characterIdx.get(id).getName())
                                    : ""));
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.97",
                    episodeId,
                    userId,
                    sceneCharacterNames,
                    characterForms.size(),
                    charAssetIdToName,
                    charImagesByAsset.entrySet().stream()
                            .collect(Collectors.toMap(
                                    Map.Entry::getKey, e -> e.getValue().size()))));
            List<String> matchedNames = new ArrayList<>();
            for (Long assetId : charAssetIds) {
                RightHandRolePropScene parent = characterIdx.get(assetId);
                if (Objects.isNull(parent)) {
                    continue;
                }
                if (!sceneCharacterNames.isEmpty()
                        && !looselyMatchCharacterName(parent.getName(), sceneCharacterNames)) {
                    log.info(Messages.get(
                            "log.application_core.rps.service.impl.storyboard_script_service_impl.98",
                            assetId,
                            parent.getName(),
                            sceneCharacterNames));
                    continue;
                }
                List<RightHandRolePropSceneFormImage> assetImgs = charImagesByAsset.get(assetId);
                int beforeSize = matchedNames.size();
                appendCharacterDictEntries(parent, assetImgs, matchedNames);
                if (matchedNames.size() == beforeSize) {
                    log.warn(Messages.get(
                            "log.application_core.rps.service.impl.storyboard_script_service_impl.99",
                            assetId,
                            parent.getName(),
                            CollectionUtil.isEmpty(assetImgs) ? 0 : assetImgs.size()));
                }
            }
            if (matchedNames.isEmpty() && !sceneCharacterNames.isEmpty() && !charAssetIds.isEmpty()) {
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_script_service_impl.100",
                        sceneCharacterNames));
                for (Long assetId : charAssetIds) {
                    RightHandRolePropScene parent = characterIdx.get(assetId);
                    if (Objects.isNull(parent)) {
                        continue;
                    }
                    appendCharacterDictEntries(parent, charImagesByAsset.get(assetId), matchedNames);
                }
            }
            names.addAll(matchedNames);
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.101",
                    episodeId,
                    userId,
                    names.size(),
                    names));
            sb.append(names.isEmpty() ? "无" : String.join("、", names));
        } else {
            sb.append("无");
        }
        sb.append("\n");

        sb.append("场景图：\n");
        Long sceneAssetId = Objects.nonNull(scene) ? scene.getId() : null;
        Set<String> availableLabels = loadAvailableSceneDirectionLabels(sceneAssetId, userId);
        if (Objects.nonNull(scene) && CollectionUtil.isNotEmpty(availableLabels)) {
            for (String label : KNOWN_DIRECTION_LABELS) {
                if (!availableLabels.contains(label)) {
                    continue;
                }
                String imgName = scene.getName() + "_" + label;
                sb.append("  • [").append(imgName).append("]\n");
            }
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.102",
                    sceneAssetId,
                    scene.getName(),
                    availableLabels));
        } else {
            List<RightHandRolePropSceneFormImage> unsplitImgs = loadInUseUnsplitSceneImages(sceneAssetId, userId);
            if (Objects.nonNull(scene) && CollectionUtil.isNotEmpty(unsplitImgs)) {
                String entryName = pickRepresentativeUnsplitName(scene.getName(), unsplitImgs);
                sb.append("  • [")
                        .append(entryName)
                        .append("]")
                        .append(buildUnsplitSceneEntry(entryName))
                        .append("\n");
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_script_service_impl.103",
                        sceneAssetId,
                        scene.getName(),
                        entryName,
                        unsplitImgs.size(),
                        unsplitImgs.stream()
                                .map(RightHandRolePropSceneFormImage::getId)
                                .collect(Collectors.toList())));
            } else {
                sb.append("  无可引用方位图，背景仅可用纯文字描述\n");
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_script_service_impl.104",
                        sceneAssetId,
                        Objects.isNull(scene) ? null : scene.getName(),
                        Objects.nonNull(scene)));
            }
        }

        sb.append("视频引用：");
        appendReferenceNameLine(sb, limitReferenceNames(videoReferenceNames, MAX_VIDEO_REFERENCE_COUNT));
        sb.append("\n");

        List<String> speakerAudioReferences = roleAudioReferenceResolver.resolveSpeakerReferenceNames(
                joinNames(batch.getMergedKeyDialogues()), audioReferenceNames);
        List<String> effectiveAudioReferences = CollectionUtil.isNotEmpty(speakerAudioReferences)
                ? speakerAudioReferences
                : filterAudioReferencesForCharacters(audioReferenceNames, sceneCharacterNames);
        sb.append("音频引用：");
        appendReferenceNameLine(sb, effectiveAudioReferences);
        sb.append("\n");

        String vocabPreview = StrUtil.sub(sb.toString(), 0, VOCAB_LOG_PREVIEW_LIMIT);
        log.info(Messages.get(
                "log.application_core.rps.service.impl.storyboard_script_service_impl.105",
                episodeId,
                userId,
                sceneAssetId,
                sceneCharacterNames,
                sb.length(),
                vocabPreview));

        return sb.toString();
    }

    private void appendKv(StringBuilder sb, String label, String value) {
        if (StrUtil.isBlank(value)) {
            return;
        }
        sb.append(label).append("：").append(value).append("\n");
    }

    private String joinNames(List<String> names) {
        if (CollectionUtil.isEmpty(names)) {
            return "";
        }
        List<String> filtered = new ArrayList<>();
        for (String n : names) {
            if (StrUtil.isNotBlank(n)) {
                filtered.add(n.trim());
            }
        }
        return String.join("、", filtered);
    }

    private void appendReferenceNameLine(StringBuilder sb, List<String> names) {
        if (CollectionUtil.isEmpty(names)) {
            sb.append("无");
            return;
        }
        List<String> refs = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (String name : names) {
            String trimmed = StrUtil.trim(name);
            if (StrUtil.isNotBlank(trimmed) && seen.add(trimmed)) {
                refs.add("[" + trimmed + "]");
            }
        }
        sb.append(refs.isEmpty() ? "无" : String.join("、", refs));
    }

    private List<String> filterAudioReferencesForCharacters(
            List<String> audioReferenceNames, Set<String> sceneCharacterNames) {
        if (CollectionUtil.isEmpty(audioReferenceNames) || CollectionUtil.isEmpty(sceneCharacterNames)) {
            return audioReferenceNames;
        }
        List<String> result = new ArrayList<>();
        for (String audioName : audioReferenceNames) {
            String roleName = StrUtil.removePrefix(StrUtil.nullToEmpty(audioName), "音频-");
            if (looselyMatchCharacterName(roleName, sceneCharacterNames)) {
                result.add(audioName);
            }
        }
        return result;
    }

    private List<String> limitReferenceNames(List<String> names, int maxCount) {
        if (CollectionUtil.isEmpty(names) || maxCount <= 0) {
            return new ArrayList<>();
        }
        List<String> result = new ArrayList<>(Math.min(names.size(), maxCount));
        Set<String> seen = new LinkedHashSet<>();
        for (String name : names) {
            String trimmed = StrUtil.trim(name);
            if (StrUtil.isNotBlank(trimmed) && seen.add(trimmed)) {
                result.add(trimmed);
                if (result.size() >= maxCount) {
                    break;
                }
            }
        }
        return result;
    }

    private String buildAssetReferenceName(String mainName, String subName) {
        if (StrUtil.isBlank(mainName)) {
            return StrUtil.nullToEmpty(subName).trim();
        }
        if (StrUtil.isBlank(subName)) {
            return mainName.trim();
        }
        String main = mainName.trim();
        String sub = subName.trim();
        if (Objects.equals(main, sub)) {
            return main;
        }
        if (sub.startsWith(main)) {
            return sub;
        }
        return main + "_" + sub;
    }

    private List<String> loadReferenceableAssetNames(Long projectId, Long userId) {
        if (Objects.isNull(projectId) || Objects.isNull(userId)) {
            return new ArrayList<>();
        }
        List<RightHandRolePropSceneFormImage> imgs =
                rpsFormImageService.list(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                        .select(RightHandRolePropSceneFormImage::getName, RightHandRolePropSceneFormImage::getImageUrl)
                        .eq(RightHandRolePropSceneFormImage::getProjectId, projectId)
                        .eq(RightHandRolePropSceneFormImage::getUserId, userId)
                        .eq(RightHandRolePropSceneFormImage::getIsUse, IS_USE_YES)
                        .eq(RightHandRolePropSceneFormImage::getIsSplitSource, IS_SPLIT_FLAG_NO)
                        .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL));
        List<String> names = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (RightHandRolePropSceneFormImage img : imgs) {
            String nm = StrUtil.trim(img.getName());
            if (StrUtil.isNotBlank(nm) && StrUtil.isNotBlank(img.getImageUrl()) && seen.add(nm)) {
                names.add(nm);
            }
        }
        return names;
    }

    private List<String> loadVideoReferenceNames(Long projectId, Long episodeId, Long userId) {
        if (Objects.isNull(projectId) || Objects.isNull(episodeId) || Objects.isNull(userId)) {
            return new ArrayList<>();
        }
        List<RightHandGenRecord> records = rightHandGenRecordService.list(Wrappers.<RightHandGenRecord>lambdaQuery()
                .select(
                        RightHandGenRecord::getId,
                        RightHandGenRecord::getStoryboardId,
                        RightHandGenRecord::getGenType,
                        RightHandGenRecord::getFileUrl,
                        RightHandGenRecord::getCreateTime)
                .eq(RightHandGenRecord::getProjectId, projectId)
                .eq(RightHandGenRecord::getEpisodeId, episodeId)
                .eq(RightHandGenRecord::getUserId, userId)
                .eq(RightHandGenRecord::getStatus, GEN_STATUS_SUCCESS)
                .eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL)
                .in(
                        RightHandGenRecord::getGenType,
                        List.of(GEN_TYPE_I2V, GEN_TYPE_MULTI, GEN_TYPE_EDGE, GEN_TYPE_COMPOSE, GEN_TYPE_UPLOAD_VIDEO))
                .isNotNull(RightHandGenRecord::getFileUrl)
                .ne(RightHandGenRecord::getFileUrl, "")
                .orderByDesc(RightHandGenRecord::getCreateTime)
                .last("LIMIT 30"));
        if (CollectionUtil.isEmpty(records)) {
            return new ArrayList<>();
        }
        List<String> result = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (RightHandGenRecord record : records) {
            String name = buildVideoReferenceName(record);
            if (StrUtil.isNotBlank(name) && seen.add(name)) {
                result.add(name);
            }
        }
        return result;
    }

    private String buildVideoReferenceName(RightHandGenRecord record) {
        if (Objects.isNull(record) || Objects.isNull(record.getId())) {
            return "";
        }
        String type = StrUtil.blankToDefault(record.getGenType(), "video");
        if (Objects.nonNull(record.getStoryboardId())) {
            return "视频-分镜" + record.getStoryboardId() + "-" + type;
        }
        return "视频-素材" + record.getId() + "-" + type;
    }

    @SafeVarargs
    private final List<String> mergeReferenceWhitelists(List<String>... parts) {
        List<String> result = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        if (parts == null) {
            return result;
        }
        for (List<String> part : parts) {
            if (CollectionUtil.isEmpty(part)) {
                continue;
            }
            for (String name : part) {
                String trimmed = StrUtil.trim(name);
                if (StrUtil.isNotBlank(trimmed) && seen.add(trimmed)) {
                    result.add(trimmed);
                }
            }
        }
        return result;
    }

    private Map<Long, List<RightHandRolePropSceneFormImage>> loadInUseFormImagesByAssets(
            Set<Long> assetIds, Long userId) {
        if (CollectionUtil.isEmpty(assetIds) || Objects.isNull(userId)) {
            return Collections.emptyMap();
        }
        List<RightHandRolePropSceneFormImage> imgs =
                rpsFormImageService.list(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                        .select(
                                RightHandRolePropSceneFormImage::getId,
                                RightHandRolePropSceneFormImage::getAssetId,
                                RightHandRolePropSceneFormImage::getFormId,
                                RightHandRolePropSceneFormImage::getName,
                                RightHandRolePropSceneFormImage::getSourceType,
                                RightHandRolePropSceneFormImage::getSortOrder)
                        .in(RightHandRolePropSceneFormImage::getAssetId, assetIds)
                        .eq(RightHandRolePropSceneFormImage::getUserId, userId)
                        .eq(RightHandRolePropSceneFormImage::getIsUse, IS_USE_YES)
                        .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL)
                        .orderByAsc(RightHandRolePropSceneFormImage::getSortOrder)
                        .orderByAsc(RightHandRolePropSceneFormImage::getId));
        if (CollectionUtil.isEmpty(imgs)) {
            return Collections.emptyMap();
        }
        return imgs.stream().collect(Collectors.groupingBy(RightHandRolePropSceneFormImage::getAssetId));
    }

    private Set<String> loadAvailableSceneDirectionLabels(Long sceneAssetId, Long userId) {
        if (Objects.isNull(sceneAssetId) || Objects.isNull(userId)) {
            return Collections.emptySet();
        }
        List<RightHandRolePropSceneFormImage> imgs =
                rpsFormImageService.list(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                        .select(RightHandRolePropSceneFormImage::getName)
                        .eq(RightHandRolePropSceneFormImage::getAssetId, sceneAssetId)
                        .eq(RightHandRolePropSceneFormImage::getUserId, userId)
                        .eq(RightHandRolePropSceneFormImage::getIsUse, IS_USE_YES)
                        .eq(RightHandRolePropSceneFormImage::getIsSplitChild, IS_SPLIT_FLAG_YES)
                        .eq(RightHandRolePropSceneFormImage::getIsSplitSource, IS_SPLIT_FLAG_NO)
                        .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL));
        if (CollectionUtil.isEmpty(imgs)) {
            return Collections.emptySet();
        }
        Set<String> labels = new LinkedHashSet<>();
        for (RightHandRolePropSceneFormImage img : imgs) {
            String label = extractDirectionLabel(img.getName());
            if (StrUtil.isNotBlank(label)) {
                labels.add(label);
            }
        }
        return labels;
    }

    private List<RightHandRolePropSceneFormImage> loadInUseUnsplitSceneImages(Long sceneAssetId, Long userId) {
        if (Objects.isNull(sceneAssetId) || Objects.isNull(userId)) {
            return Collections.emptyList();
        }
        List<RightHandRolePropSceneFormImage> imgs =
                rpsFormImageService.list(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                        .select(
                                RightHandRolePropSceneFormImage::getId,
                                RightHandRolePropSceneFormImage::getName,
                                RightHandRolePropSceneFormImage::getSortOrder)
                        .eq(RightHandRolePropSceneFormImage::getAssetId, sceneAssetId)
                        .eq(RightHandRolePropSceneFormImage::getUserId, userId)
                        .eq(RightHandRolePropSceneFormImage::getIsUse, IS_USE_YES)
                        .eq(RightHandRolePropSceneFormImage::getIsSplitChild, IS_SPLIT_FLAG_NO)
                        .eq(RightHandRolePropSceneFormImage::getIsSplitSource, IS_SPLIT_FLAG_NO)
                        .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL)
                        .orderByAsc(RightHandRolePropSceneFormImage::getSortOrder)
                        .orderByAsc(RightHandRolePropSceneFormImage::getId));
        return CollectionUtil.isEmpty(imgs) ? Collections.emptyList() : imgs;
    }

    private String pickRepresentativeUnsplitName(String sceneName, List<RightHandRolePropSceneFormImage> imgs) {
        String fallback = StrUtil.nullToEmpty(sceneName).trim();
        if (CollectionUtil.isEmpty(imgs)) {
            return fallback;
        }
        for (RightHandRolePropSceneFormImage img : imgs) {
            String n = StrUtil.nullToEmpty(img.getName()).trim();
            if (StrUtil.isNotBlank(n) && Objects.equals(n, fallback)) {
                return n;
            }
        }
        for (RightHandRolePropSceneFormImage img : imgs) {
            String n = StrUtil.nullToEmpty(img.getName()).trim();
            if (StrUtil.isNotBlank(n)) {
                return n;
            }
        }
        return fallback;
    }

    private String buildUnsplitSceneEntry(String entryName) {
        return UNSPLIT_SCENE_USAGE_NOTE;
    }

    private String extractDirectionLabel(String name) {
        if (StrUtil.isBlank(name)) {
            return "";
        }
        for (String label : KNOWN_DIRECTION_LABELS) {
            if (StrUtil.endWith(name, "_" + label)) {
                return label;
            }
        }
        return "";
    }

    private boolean isSceneScriptReplayValid(
            String output,
            boolean shotGroup,
            Long projectId,
            Long episodeId,
            Long userId,
            Long sceneId,
            String sceneName,
            int sortOrder,
            Long batchId,
            String canonicalSceneCode,
            List<String> referenceWhitelist,
            String groupCode,
            Integer groupIndex) {
        try {
            List<RightHandStoryboard> parsed = shotGroup
                    ? parseShotGroupsToEntities(
                            output,
                            projectId,
                            episodeId,
                            userId,
                            sceneId,
                            sceneName,
                            sortOrder,
                            batchId,
                            canonicalSceneCode,
                            referenceWhitelist,
                            groupCode,
                            groupIndex,
                            1)
                    : parseShotsToEntities(
                            output,
                            projectId,
                            episodeId,
                            userId,
                            sceneId,
                            sceneName,
                            sortOrder,
                            batchId,
                            canonicalSceneCode,
                            referenceWhitelist,
                            0);
            return CollectionUtil.isNotEmpty(parsed);
        } catch (RuntimeException e) {
            return false;
        }
    }

    private String extractJsonArray(String llmOutput) {
        String src = stripJsonCodeFence(llmOutput);
        int start = src.indexOf('[');
        if (start < 0) {
            return src;
        }
        int depth = 0;
        boolean inStr = false;
        boolean escape = false;
        for (int i = start; i < src.length(); i++) {
            char c = src.charAt(i);
            if (escape) {
                escape = false;
                continue;
            }
            if (inStr) {
                if (c == '\\') {
                    escape = true;
                } else if (c == '"') {
                    inStr = false;
                }
                continue;
            }
            if (c == '"') {
                inStr = true;
            } else if (c == '[') {
                depth++;
            } else if (c == ']') {
                depth--;
                if (depth == 0) {
                    return src.substring(start, i + 1);
                }
            }
        }
        return src;
    }

    private String stripJsonCodeFence(String llmOutput) {
        String src = llmOutput == null ? "" : llmOutput.trim();
        if (src.startsWith("```")) {
            int firstNewline = src.indexOf('\n');
            if (firstNewline > 0) {
                src = src.substring(firstNewline + 1);
            }
            if (src.endsWith("```")) {
                src = src.substring(0, src.length() - 3).trim();
            }
        }
        return src;
    }

    private String extractJsonObject(String llmOutput) {
        if (StrUtil.isBlank(llmOutput)) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.helper.storyboard_scene_envelope_parser.2"));
        }
        String trimmed = llmOutput.trim();
        if (trimmed.startsWith("```") || trimmed.startsWith("[")) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.106", trimmed.length()));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.helper.storyboard_scene_envelope_parser.2"));
        }
        if (trimmed.charAt(0) != '{' || trimmed.charAt(trimmed.length() - 1) != '}') {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.107",
                    StrUtil.sub(trimmed, 0, 30),
                    StrUtil.sub(trimmed, -30, trimmed.length())));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.helper.storyboard_scene_envelope_parser.2"));
        }
        return normalizeKnownWriterJsonTail(trimmed);
    }

    private String normalizeKnownWriterJsonTail(String json) {
        int rootEnd = previousNonWhitespaceIndex(json, json.length() - 1);
        int arrayEnd = previousNonWhitespaceIndex(json, rootEnd - 1);
        int extraObjectEnd = previousNonWhitespaceIndex(json, arrayEnd - 1);
        int stringEnd = previousNonWhitespaceIndex(json, extraObjectEnd - 1);
        if (rootEnd < 0 || arrayEnd < 0 || extraObjectEnd < 0 || stringEnd < 0) {
            return json;
        }
        if (json.charAt(rootEnd) != '}'
                || json.charAt(arrayEnd) != ']'
                || json.charAt(extraObjectEnd) != '}'
                || json.charAt(stringEnd) != '"') {
            return json;
        }
        String candidate = json.substring(0, extraObjectEnd) + json.substring(extraObjectEnd + 1);
        try {
            OBJECT_MAPPER.readTree(candidate);
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.108",
                    StrUtil.sub(json, Math.max(0, json.length() - 60), json.length())));
            return candidate;
        } catch (Exception e) {
            return json;
        }
    }

    private int previousNonWhitespaceIndex(String text, int start) {
        for (int i = start; i >= 0; i--) {
            if (!Character.isWhitespace(text.charAt(i))) {
                return i;
            }
        }
        return -1;
    }

    private void appendField(StringBuilder sb, JsonNode node, String fieldName, String label) {
        JsonNode fieldNode = node.get(fieldName);
        if (fieldNode == null || fieldNode.isNull()) {
            return;
        }
        String value;
        if (fieldNode.isArray()) {
            List<String> items = new ArrayList<>();
            fieldNode.forEach(n -> {
                if (n != null && !n.isNull()) {
                    items.add(n.isTextual() ? n.asText() : n.toString());
                }
            });
            value = String.join("、", items);
        } else if (fieldNode.isTextual()) {
            value = fieldNode.asText();
        } else {
            value = fieldNode.toString();
        }
        if (StrUtil.isNotBlank(value)) {
            sb.append(label).append("：").append(value).append("\n");
        }
    }

    private Set<String> extractSceneCharacterNames(JsonNode profileNode) {
        if (profileNode == null) {
            return Collections.emptySet();
        }
        Set<String> result = new HashSet<>();
        collectCharacterNames(profileNode.get("characters"), result);
        return result;
    }

    private void collectCharacterNames(JsonNode chars, Set<String> result) {
        if (chars == null || chars.isNull()) {
            return;
        }
        if (chars.isArray()) {
            chars.forEach(n -> {
                if (n != null && !n.isNull()) {
                    String name = n.isTextual() ? n.asText() : n.toString();
                    if (StrUtil.isNotBlank(name)) {
                        result.add(name.trim());
                    }
                }
            });
        } else if (chars.isTextual()) {
            String text = chars.asText();
            for (String s : text.split("[,，、]")) {
                String t = s.trim();
                if (!t.isEmpty()) {
                    result.add(t);
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private List<RightHandStoryboard> parseShotsToEntities(
            String llmOutput,
            Long projectId,
            Long episodeId,
            Long userId,
            Long sourceSceneId,
            String sourceSceneName,
            int startSortOrder,
            Long batchId,
            String canonicalSceneCode,
            List<String> referenceWhitelist,
            int startInnerPosition) {
        String jsonStr = extractJsonArray(llmOutput);

        List<Map<String, Object>> shots;
        try {
            shots = OBJECT_MAPPER.readValue(
                    jsonStr, OBJECT_MAPPER.getTypeFactory().constructCollectionType(List.class, Map.class));
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.rps.service.impl.storyboard_script_service_impl.109",
                            jsonStr.length()),
                    e);
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.8"));
        }

        if (CollectionUtil.isEmpty(shots)) {
            return new ArrayList<>();
        }

        shots = mergeShotsBySameScriptContent(shots);

        List<RightHandStoryboard> result = new ArrayList<>(shots.size());
        int sortOrder = startSortOrder;
        int innerPos = startInnerPosition;
        for (Map<String, Object> shot : shots) {
            sortOrder++;
            innerPos++;
            RightHandStoryboard sb = new RightHandStoryboard();
            sb.setProjectId(projectId);
            sb.setEpisodeId(episodeId);
            sb.setUserId(userId);
            sb.setSourceSceneId(sourceSceneId);
            sb.setSortOrder((long) sortOrder);

            sb.setBatchId(batchId);
            String llmSceneCode = str(shot, "sceneCode");
            String effectiveSceneCode = StrUtil.isNotBlank(canonicalSceneCode) ? canonicalSceneCode : llmSceneCode;
            if (StrUtil.isNotBlank(canonicalSceneCode)
                    && StrUtil.isNotBlank(llmSceneCode)
                    && !Objects.equals(canonicalSceneCode, llmSceneCode)) {
                log.warn(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_script_service_impl.110",
                        batchId,
                        canonicalSceneCode,
                        llmSceneCode));
            }
            if (StrUtil.isNotBlank(effectiveSceneCode)) {
                sb.setSourceSceneCode(effectiveSceneCode);
            }

            sb.setTitle(String.format("分镜脚本%03d", sortOrder));
            String dialogueText = str(shot, "dialogue");
            sb.setDialogueText(StrUtil.isNotBlank(dialogueText) ? dialogueText : null);

            Map<String, Object> extra = new LinkedHashMap<>();
            extra.put("镜号", formatGlobalShotNumber(sortOrder));
            putNonBlankStr(extra, "场景名称", sourceSceneName);
            if (StrUtil.isNotBlank(effectiveSceneCode)) {
                extra.put("场次序号", effectiveSceneCode);
            }
            extra.put("批内位置", innerPos);
            putNonBlankWithKey(extra, "剧本内容", shot, "scriptContent");
            putNonBlankWithKey(extra, "画面描述", shot, "visualDescription");
            putNonBlankWithKey(extra, "台词", shot, "dialogue");
            putNonBlankWithKey(extra, "动作状态", shot, "actionState");
            putNonBlankWithKey(extra, "叙事功能", shot, "narrativeFunction");
            putNonBlankWithKey(extra, "时间坐标", shot, "timeOfDay");
            putNonBlankWithKey(extra, "年代坐标", shot, "eraCoordinate");
            putNonBlankWithKey(extra, "日期坐标", shot, "dateCoordinate");
            putNonBlankWithKey(extra, "气候天象", shot, "weather");
            Object refRaw = shot.get("referenceAssets");
            String refStr = Objects.isNull(refRaw) ? null : String.valueOf(refRaw);
            String sanitizedReferenceInfo = refStr;
            if (StrUtil.isNotBlank(refStr)) {
                ReferenceAssetSanitizer.Result refResult = ReferenceAssetSanitizer.sanitize(refStr, referenceWhitelist);
                if (refResult.hasRemoval()) {
                    log.warn(Messages.get(
                            "log.application_core.rps.service.impl.storyboard_script_service_impl.111",
                            batchId,
                            sortOrder,
                            refResult.getRemoved()));
                }
                sanitizedReferenceInfo = refResult.getText();
            }
            sanitizedReferenceInfo = roleAudioReferenceResolver.ensureReferenceInfo(
                    sanitizedReferenceInfo, dialogueText, referenceWhitelist);
            if (StrUtil.isNotBlank(sanitizedReferenceInfo)) {
                extra.put("引用信息", sanitizedReferenceInfo);
            }
            putNonBlankWithKey(extra, "景别", shot, "shotSize");
            putNonBlankWithKey(extra, "拍摄角度", shot, "cameraAngle");
            putNonBlankWithKey(extra, "镜头焦距", shot, "focalLength");
            putNonBlankWithKey(extra, "镜头运动", shot, "cameraMovement");
            putNonBlankWithKey(extra, "构图", shot, "composition");
            putNonBlankWithKey(extra, "画面氛围", shot, "atmosphere");
            putNonBlankWithKey(extra, "色彩倾向", shot, "colorTone");
            putNonBlankWithKey(extra, "光线", shot, "lighting");
            putNonBlankWithKey(extra, "曝光虚化", shot, "exposureBlur");
            putNonBlankWithKey(extra, "音效", shot, "soundEffect");
            try {
                sb.setScriptParams(OBJECT_MAPPER.writeValueAsString(extra));
            } catch (Exception ignore) {
                sb.setScriptParams("{}");
            }

            sb.setStoryScript(renderShotAsReadableText(extra));

            sb.setDelFlag(DEL_FLAG_NORMAL);
            sb.setCreateTime(DateUtils.getNowDate());
            sb.setUpdateTime(DateUtils.getNowDate());
            sb.setCreateBy(String.valueOf(userId));
            sb.setRemark(null);
            result.add(sb);
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private List<RightHandStoryboard> parseShotGroupsToEntities(
            String llmOutput,
            Long projectId,
            Long episodeId,
            Long userId,
            Long sourceSceneId,
            String sourceSceneName,
            int startSortOrder,
            Long batchId,
            String canonicalSceneCode,
            List<String> referenceWhitelist,
            String groupCode,
            Integer groupIndex,
            int innerPosition) {
        String jsonStr = extractJsonObject(llmOutput);

        Map<String, Object> group;
        try {
            group = OBJECT_MAPPER.readValue(
                    jsonStr, OBJECT_MAPPER.getTypeFactory().constructMapType(Map.class, String.class, Object.class));
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.rps.service.impl.storyboard_script_service_impl.112",
                            jsonStr.length()),
                    e);
            throw new ServiceException(
                    Messages.get("error.application_core.rps.helper.storyboard_scene_envelope_parser.2"));
        }
        if (CollectionUtil.isEmpty(group)) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.113", jsonStr.length()));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.helper.storyboard_scene_envelope_parser.2"));
        }
        if (group.size() != 1 || !group.containsKey("content")) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.114",
                    batchId,
                    group.size(),
                    group.keySet()));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.helper.storyboard_scene_envelope_parser.2"));
        }

        List<RightHandStoryboard> result = new ArrayList<>(1);
        int sortOrder = startSortOrder;
        int innerPos = innerPosition;
        Object contentObj = group.get("content");
        JsonNode contentNode = OBJECT_MAPPER.valueToTree(contentObj);
        Map<String, String> fields = StoryboardWriterContentParser.parse(contentNode);
        if (fields.size() != StoryboardWriterContentParser.requiredFields().size()) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.115",
                    batchId,
                    jsonStr.length()));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.helper.storyboard_scene_envelope_parser.2"));
        }
        for (String required : StoryboardWriterContentParser.requiredFields()) {
            if (StrUtil.isBlank(fields.get(required))) {
                log.error(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_script_service_impl.116",
                        batchId,
                        required,
                        fields.get(Messages.get(
                                "error.application_core.rps.service.impl.storyboard_script_service_impl.49")),
                        contentNode.size()));
                throw new ServiceException(
                        Messages.get("error.application_core.rps.helper.storyboard_scene_envelope_parser.2"));
            }
        }

        sortOrder++;
        RightHandStoryboard sb = new RightHandStoryboard();
        sb.setProjectId(projectId);
        sb.setEpisodeId(episodeId);
        sb.setUserId(userId);
        sb.setSourceSceneId(sourceSceneId);
        sb.setSortOrder((long) sortOrder);
        sb.setBatchId(batchId);
        if (StrUtil.isNotBlank(canonicalSceneCode)) {
            sb.setSourceSceneCode(canonicalSceneCode);
        }
        sb.setTitle(String.format("分镜脚本%03d", sortOrder));
        String dialogueText = fields.get("台词");
        sb.setDialogueText(StrUtil.isNotBlank(dialogueText) ? dialogueText : null);

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("镜号", formatGlobalShotNumber(sortOrder));
        putNonBlankStr(extra, "场景名称", sourceSceneName);
        putNonBlankStr(extra, "镜头组", fields.get("镜头组"));
        if (StrUtil.isNotBlank(canonicalSceneCode)) {
            extra.put("场次序号", canonicalSceneCode);
        }
        extra.put("批内位置", innerPos);
        if (StrUtil.isNotBlank(groupCode)) {
            putNonBlankStr(extra, "镜头组编号", groupCode);
        }
        if (Objects.nonNull(groupIndex)) {
            extra.put("镜头组序号", groupIndex);
        }
        putNonBlankStr(extra, "剧本内容", fields.get("剧本内容"));
        putNonBlankStr(extra, "画面说明", fields.get("画面说明"));
        putNonBlankStr(extra, "台词", fields.get("台词"));
        putNonBlankStr(extra, "时空环境", fields.get("时空环境"));
        String refGroup = fields.get("引用信息");
        String sanitizedReferenceInfo = refGroup;
        if (StrUtil.isNotBlank(refGroup)) {
            ReferenceAssetSanitizer.Result refResult = ReferenceAssetSanitizer.sanitize(refGroup, referenceWhitelist);
            if (refResult.hasRemoval()) {
                log.warn(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_script_service_impl.117",
                        batchId,
                        refResult.getRemoved()));
            }
            sanitizedReferenceInfo = refResult.getText();
        }
        sanitizedReferenceInfo = roleAudioReferenceResolver.ensureReferenceInfo(
                sanitizedReferenceInfo, dialogueText, referenceWhitelist);
        putNonBlankStr(extra, "引用信息", sanitizedReferenceInfo);
        putNonBlankStr(extra, "镜头模式", fields.get("镜头模式"));
        putNonBlankStr(extra, "运镜等级", fields.get("运镜等级"));
        putNonBlankStr(extra, "时长估算", fields.get("时长估算"));
        putNonBlankStr(extra, "镜头脚本", fields.get("镜头脚本"));
        try {
            sb.setScriptParams(OBJECT_MAPPER.writeValueAsString(extra));
        } catch (Exception ignore) {
            sb.setScriptParams("{}");
        }

        sb.setStoryScript(renderShotAsReadableText(extra));

        sb.setDelFlag(DEL_FLAG_NORMAL);
        sb.setCreateTime(DateUtils.getNowDate());
        sb.setUpdateTime(DateUtils.getNowDate());
        sb.setCreateBy(String.valueOf(userId));
        sb.setRemark(null);
        result.add(sb);
        return result;
    }

    private void putNonBlankStr(Map<String, Object> target, String key, String value) {
        if (StrUtil.isNotBlank(value)) {
            target.put(key, value);
        }
    }

    public void persistAllShots(
            Long projectId,
            Long episodeId,
            Long userId,
            List<Long> sceneIds,
            List<RightHandStoryboard> shots,
            boolean overwrite,
            boolean selective) {
        if (CollectionUtil.isNotEmpty(shots)) {
            long minSort = shots.stream()
                    .map(RightHandStoryboard::getSortOrder)
                    .filter(Objects::nonNull)
                    .min(Long::compareTo)
                    .orElse(1L);
            long startSort = Math.max(0L, minSort - 1L);

            shots.sort((a, b) -> {
                Long sa = a.getSortOrder() == null ? 0L : a.getSortOrder();
                Long sb = b.getSortOrder() == null ? 0L : b.getSortOrder();
                return sa.compareTo(sb);
            });

            long seq = startSort;
            for (RightHandStoryboard sb : shots) {
                seq++;
                synchronizeGeneratedStoryboardNumber(sb, seq);
            }
        }

        transactionTemplate.executeWithoutResult(status -> {
            if (overwrite) {
                deleteShotsForOverwrite(projectId, episodeId, userId, sceneIds, selective);
            }
            storyboardService.saveBatch(shots, 200);
        });
        log.info(Messages.get(
                "log.application_core.rps.service.impl.storyboard_script_service_impl.118",
                projectId,
                episodeId,
                shots.size(),
                overwrite,
                selective));
    }

    private void synchronizeGeneratedStoryboardNumber(RightHandStoryboard storyboard, long sortOrder) {
        StoryboardTimelineNumbering.synchronize(storyboard, sortOrder);
    }

    private String formatGlobalShotNumber(long sortOrder) {
        return String.format("%03d", sortOrder);
    }

    private void deleteShotsForOverwrite(
            Long projectId, Long episodeId, Long userId, List<Long> sceneIds, boolean selective) {
        LambdaQueryWrapper<RightHandStoryboard> deleteWrapper = Wrappers.lambdaQuery();
        deleteWrapper.eq(RightHandStoryboard::getProjectId, projectId);
        deleteWrapper.eq(RightHandStoryboard::getEpisodeId, episodeId);
        deleteWrapper.eq(RightHandStoryboard::getUserId, userId);
        if (selective && CollectionUtil.isNotEmpty(sceneIds)) {
            deleteWrapper.in(RightHandStoryboard::getSourceSceneId, sceneIds);
        }
        boolean removed = storyboardService.remove(deleteWrapper);
        log.info(Messages.get(
                "log.application_core.rps.service.impl.storyboard_script_service_impl.119",
                projectId,
                episodeId,
                selective,
                removed));
    }

    private void deleteDerivedScenePlotsForOverwrite(
            Long projectId, Long episodeId, Long userId, List<Long> sceneIds, boolean selective) {
        LambdaUpdateWrapper<RightHandScenePlot> wrapper = Wrappers.lambdaUpdate();
        wrapper.eq(RightHandScenePlot::getProjectId, projectId)
                .eq(RightHandScenePlot::getEpisodeId, episodeId)
                .eq(RightHandScenePlot::getUserId, userId)
                .eq(RightHandScenePlot::getDelFlag, DEL_FLAG_NORMAL)
                .and(source -> source.isNull(RightHandScenePlot::getCreateSource)
                        .or()
                        .ne(RightHandScenePlot::getCreateSource, "manual"))
                .set(RightHandScenePlot::getDelFlag, "2")
                .set(RightHandScenePlot::getUpdateTime, DateUtils.getNowDate())
                .set(RightHandScenePlot::getUpdateBy, String.valueOf(userId));
        if (selective && CollectionUtil.isNotEmpty(sceneIds)) {
            wrapper.in(RightHandScenePlot::getSceneId, sceneIds);
        }
        scenePlotService.update(wrapper);
    }

    private RightHandScenePlot buildDerivedScenePlot(
            SceneEnvelope envelope, String sceneCode, Long projectId, Long episodeId, Long userId) {
        RightHandScenePlot plot = new RightHandScenePlot();
        plot.setSceneId(envelope.scene().getId());
        plot.setProjectId(projectId);
        plot.setEpisodeId(episodeId);
        plot.setUserId(userId);
        plot.setSceneCode(sceneCode);
        plot.setPlotContent(envelope.plotContent());
        plot.setPlotSummary(StrUtil.sub(envelope.plotContent(), 0, 100));
        plot.setCharacters("[]");
        plot.setKeyDialogues("[]");

        JsonNode profile = readJsonQuietly(envelope.scene().getProfileData());
        plot.setTimeOfDay(firstJsonText(profile, "time_of_day", "timeOfDay"));
        plot.setEraCoordinate(firstJsonText(profile, "era_coordinate", "eraCoordinate"));
        plot.setDateCoordinate(firstJsonText(profile, "date_coordinate", "dateCoordinate"));
        plot.setWeather(firstJsonText(profile, "weather"));
        plot.setCreateSource(SCENE_PLOT_SOURCE_STORYBOARD);
        plot.setDelFlag(DEL_FLAG_NORMAL);
        plot.setCreateTime(DateUtils.getNowDate());
        plot.setCreateBy(String.valueOf(userId));
        plot.setUpdateTime(DateUtils.getNowDate());
        plot.setUpdateBy(String.valueOf(userId));
        return plot;
    }

    private JsonNode readJsonQuietly(String json) {
        if (StrUtil.isBlank(json)) {
            return null;
        }
        try {
            return OBJECT_MAPPER.readTree(json);
        } catch (Exception e) {
            return null;
        }
    }

    private String firstJsonText(JsonNode node, String... fields) {
        if (Objects.isNull(node) || fields == null) {
            return null;
        }
        for (String field : fields) {
            String value = StrUtil.trim(node.path(field).asText(""));
            if (StrUtil.isNotBlank(value)) {
                return value;
            }
        }
        return null;
    }

    private StoryboardSelectiveTimelinePlanner.Plan loadSelectiveTimelinePlan(
            Long projectId, Long episodeId, Long userId, List<Long> sceneIds) {
        List<RightHandStoryboard> timeline = storyboardService.list(Wrappers.<RightHandStoryboard>lambdaQuery()
                .select(RightHandStoryboard::getSourceSceneId, RightHandStoryboard::getSortOrder)
                .eq(RightHandStoryboard::getProjectId, projectId)
                .eq(RightHandStoryboard::getEpisodeId, episodeId)
                .eq(RightHandStoryboard::getUserId, userId)
                .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL)
                .orderByAsc(RightHandStoryboard::getSortOrder)
                .orderByAsc(RightHandStoryboard::getId));
        List<StoryboardSelectiveTimelinePlanner.ShotPosition> positions = timeline.stream()
                .map(shot -> new StoryboardSelectiveTimelinePlanner.ShotPosition(
                        shot.getSourceSceneId(), Convert.toLong(shot.getSortOrder(), 0L)))
                .collect(Collectors.toList());
        return StoryboardSelectiveTimelinePlanner.plan(positions, new LinkedHashSet<>(sceneIds));
    }

    private void reserveSelectiveTimelineTail(
            Long projectId, Long episodeId, Long userId, StoryboardSelectiveTimelinePlanner.Plan plan) {
        LambdaUpdateWrapper<RightHandStoryboard> reserve = Wrappers.lambdaUpdate();
        reserve.eq(RightHandStoryboard::getProjectId, projectId)
                .eq(RightHandStoryboard::getEpisodeId, episodeId)
                .eq(RightHandStoryboard::getUserId, userId)
                .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL)
                .gt(RightHandStoryboard::getSortOrder, plan.insertionBase())
                .setSql("sort_order = sort_order + " + plan.tailReserve())
                .set(RightHandStoryboard::getUpdateTime, DateUtils.getNowDate())
                .set(RightHandStoryboard::getUpdateBy, String.valueOf(userId));
        storyboardService.update(reserve);
    }

    private long loadMaxTaskStoryboardSortOrder(
            List<RightHandStoryboardBatch> batches, Long projectId, Long episodeId, Long userId) {
        List<Long> batchIds = batches.stream()
                .map(RightHandStoryboardBatch::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        if (CollectionUtil.isEmpty(batchIds)) {
            return loadMaxStoryboardSortOrder(projectId, episodeId, userId);
        }
        return storyboardService
                .getBaseMapper()
                .selectObjs(Wrappers.<RightHandStoryboard>lambdaQuery()
                        .select(RightHandStoryboard::getSortOrder)
                        .eq(RightHandStoryboard::getProjectId, projectId)
                        .eq(RightHandStoryboard::getEpisodeId, episodeId)
                        .eq(RightHandStoryboard::getUserId, userId)
                        .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL)
                        .in(RightHandStoryboard::getBatchId, batchIds)
                        .orderByDesc(RightHandStoryboard::getSortOrder)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .map(value -> ((Number) value).longValue())
                .orElse(0L);
    }

    private int countPersistedTaskShots(
            List<RightHandStoryboardBatch> batches, Long projectId, Long episodeId, Long userId) {
        List<Long> batchIds = batches.stream()
                .map(RightHandStoryboardBatch::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        if (CollectionUtil.isEmpty(batchIds)) {
            return 0;
        }
        long count = storyboardService.count(Wrappers.<RightHandStoryboard>lambdaQuery()
                .eq(RightHandStoryboard::getProjectId, projectId)
                .eq(RightHandStoryboard::getEpisodeId, episodeId)
                .eq(RightHandStoryboard::getUserId, userId)
                .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL)
                .in(RightHandStoryboard::getBatchId, batchIds));
        if (count > MAX_BATCH_SHOTS) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.18"));
        }
        return Math.toIntExact(count);
    }

    private void normalizeStoryboardTimeline(Long projectId, Long episodeId, Long userId) {
        List<RightHandStoryboard> timeline = storyboardService.list(Wrappers.<RightHandStoryboard>lambdaQuery()
                .select(
                        RightHandStoryboard::getId, RightHandStoryboard::getTitle,
                        RightHandStoryboard::getSortOrder, RightHandStoryboard::getScriptParams)
                .eq(RightHandStoryboard::getProjectId, projectId)
                .eq(RightHandStoryboard::getEpisodeId, episodeId)
                .eq(RightHandStoryboard::getUserId, userId)
                .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL)
                .orderByAsc(RightHandStoryboard::getSortOrder)
                .orderByAsc(RightHandStoryboard::getId));
        transactionTemplate.executeWithoutResult(status -> {
            long nextSortOrder = 1L;
            List<RightHandStoryboard> updates = new ArrayList<>();
            for (RightHandStoryboard storyboard : timeline) {
                Long oldSortOrder = storyboard.getSortOrder();
                String oldTitle = storyboard.getTitle();
                String oldScriptParams = storyboard.getScriptParams();
                synchronizeGeneratedStoryboardNumber(storyboard, nextSortOrder);
                if (!Objects.equals(oldSortOrder, storyboard.getSortOrder())
                        || !Objects.equals(oldTitle, storyboard.getTitle())
                        || !Objects.equals(oldScriptParams, storyboard.getScriptParams())) {
                    RightHandStoryboard update = new RightHandStoryboard();
                    update.setId(storyboard.getId());
                    update.setSortOrder(storyboard.getSortOrder());
                    update.setTitle(storyboard.getTitle());
                    update.setScriptParams(storyboard.getScriptParams());
                    update.setUpdateTime(DateUtils.getNowDate());
                    update.setUpdateBy(String.valueOf(userId));
                    updates.add(update);
                }
                nextSortOrder++;
            }
            if (CollectionUtil.isNotEmpty(updates) && !storyboardService.updateBatchById(updates, 200)) {
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.31"));
            }
        });
    }

    private long loadMaxStoryboardSortOrder(Long projectId, Long episodeId, Long userId) {
        return storyboardService
                .getBaseMapper()
                .selectObjs(Wrappers.<RightHandStoryboard>lambdaQuery()
                        .select(RightHandStoryboard::getSortOrder)
                        .eq(RightHandStoryboard::getProjectId, projectId)
                        .eq(RightHandStoryboard::getEpisodeId, episodeId)
                        .eq(RightHandStoryboard::getUserId, userId)
                        .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL)
                        .orderByDesc(RightHandStoryboard::getSortOrder)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .map(value -> ((Number) value).longValue())
                .orElse(0L);
    }

    private int loadMaxDerivedSceneCode(Long projectId, Long episodeId, Long userId) {
        List<RightHandScenePlot> plots = scenePlotService.list(Wrappers.<RightHandScenePlot>lambdaQuery()
                .select(RightHandScenePlot::getSceneCode)
                .eq(RightHandScenePlot::getProjectId, projectId)
                .eq(RightHandScenePlot::getEpisodeId, episodeId)
                .eq(RightHandScenePlot::getUserId, userId)
                .eq(RightHandScenePlot::getCreateSource, SCENE_PLOT_SOURCE_STORYBOARD)
                .eq(RightHandScenePlot::getDelFlag, DEL_FLAG_NORMAL));
        int maximum = 0;
        for (RightHandScenePlot plot : plots) {
            maximum = Math.max(maximum, Convert.toInt(plot.getSceneCode(), 0));
        }
        return maximum;
    }

    private StoryboardSceneBoundary loadStoryboardSceneBoundary(
            List<RightHandStoryboardBatch> batches, Long projectId, Long episodeId, Long userId) {
        RightHandStoryboardBatch lastSucceeded = batches.stream()
                .filter(batch -> BATCH_STATUS_SUCCEEDED.equalsIgnoreCase(batch.getStatus()))
                .max((first, second) -> Integer.compare(
                        Convert.toInt(first.getBatchIndex(), -1), Convert.toInt(second.getBatchIndex(), -1)))
                .orElse(null);
        if (Objects.isNull(lastSucceeded)) {
            return null;
        }
        RightHandStoryboard lastStoryboard = storyboardService
                .list(Wrappers.<RightHandStoryboard>lambdaQuery()
                        .select(RightHandStoryboard::getSourceSceneId, RightHandStoryboard::getSourceSceneCode)
                        .eq(RightHandStoryboard::getProjectId, projectId)
                        .eq(RightHandStoryboard::getEpisodeId, episodeId)
                        .eq(RightHandStoryboard::getUserId, userId)
                        .eq(RightHandStoryboard::getBatchId, lastSucceeded.getId())
                        .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL)
                        .orderByDesc(RightHandStoryboard::getSortOrder)
                        .orderByDesc(RightHandStoryboard::getId)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(lastStoryboard)
                || Objects.isNull(lastStoryboard.getSourceSceneId())
                || StrUtil.isBlank(lastStoryboard.getSourceSceneCode())) {
            return null;
        }
        return new StoryboardSceneBoundary(
                lastStoryboard.getSourceSceneId(), lastStoryboard.getSourceSceneCode(), lastSucceeded.getBatchIndex());
    }

    private boolean hasPersistedShotsForSucceededBatches(
            List<RightHandStoryboardBatch> batches, Long projectId, Long episodeId, Long userId) {
        List<Long> succeededBatchIds = batches.stream()
                .filter(batch -> BATCH_STATUS_SUCCEEDED.equalsIgnoreCase(batch.getStatus()))
                .map(RightHandStoryboardBatch::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        if (CollectionUtil.isEmpty(succeededBatchIds)) {
            return false;
        }
        return storyboardService.count(Wrappers.<RightHandStoryboard>lambdaQuery()
                        .in(RightHandStoryboard::getBatchId, succeededBatchIds)
                        .eq(RightHandStoryboard::getProjectId, projectId)
                        .eq(RightHandStoryboard::getEpisodeId, episodeId)
                        .eq(RightHandStoryboard::getUserId, userId)
                        .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL))
                > 0;
    }

    private void refundEmptySelectiveDirectTask(
            Long taskId, Long userId, String expectedTraceId, List<RightHandStoryboardBatch> batches) {
        List<Long> batchIds = batches.stream()
                .map(RightHandStoryboardBatch::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        transactionTemplate.executeWithoutResult(status -> {
            extractBillingService.assertTextTaskBusinessCommit(taskId, userId, expectedTraceId);
            RightHandExtractTask latestTask = extractTaskService.selectRightHandExtractTaskById(taskId);
            DirectRefundAttempt attempt = executeDirectFrozenRefund(taskId, userId, latestTask, expectedTraceId);
            String errorMessage = attempt.succeeded() ? "新剧本无所选场景" : "新剧本无所选场景；退款待处理";
            if (CollectionUtil.isNotEmpty(batchIds)) {
                LambdaUpdateWrapper<RightHandStoryboardBatch> refunded = Wrappers.lambdaUpdate();
                refunded.in(RightHandStoryboardBatch::getId, batchIds);
                refunded.eq(RightHandStoryboardBatch::getParentTaskId, taskId);
                refunded.eq(RightHandStoryboardBatch::getDelFlag, DEL_FLAG_NORMAL);
                refunded.set(RightHandStoryboardBatch::getStatus, BATCH_STATUS_FAILED);
                refunded.set(RightHandStoryboardBatch::getErrorMessage, errorMessage);
                refunded.set(
                        RightHandStoryboardBatch::getBillingStatus,
                        attempt.succeeded() ? BILLING_STATUS_REFUNDED : BILLING_STATUS_FROZEN);
                if (attempt.succeeded()) {
                    refunded.set(RightHandStoryboardBatch::getSettledAmount, BigDecimal.ZERO);
                }
                refunded.set(RightHandStoryboardBatch::getUpdateTime, DateUtils.getNowDate());
                storyboardBatchService.update(refunded);
            }
            finishDirectRefundAttempt(taskId, attempt, expectedTraceId);
        });
    }

    private void failAndRefundDirectPreExecutionBatches(
            Long taskId, Long userId, String expectedTraceId, String reason) {
        try {
            List<RightHandStoryboardBatch> allBatches =
                    storyboardBatchService.list(Wrappers.<RightHandStoryboardBatch>lambdaQuery()
                            .eq(RightHandStoryboardBatch::getParentTaskId, taskId)
                            .eq(RightHandStoryboardBatch::getDelFlag, DEL_FLAG_NORMAL));
            List<RightHandStoryboardBatch> refundable = allBatches.stream()
                    .filter(batch -> StoryboardDirectWritePolicy.isRefundableBeforeExecution(
                            batch.getStatus(), batch.getBillingStatus()))
                    .collect(Collectors.toList());
            if (CollectionUtil.isEmpty(refundable)) {
                return;
            }
            List<Long> refundableIds = refundable.stream()
                    .map(RightHandStoryboardBatch::getId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toList());
            boolean hasSettledBatch = allBatches.stream()
                    .anyMatch(batch -> BATCH_STATUS_SUCCEEDED.equalsIgnoreCase(batch.getStatus())
                            || BILLING_STATUS_SETTLED.equalsIgnoreCase(batch.getBillingStatus()));
            transactionTemplate.executeWithoutResult(status -> {
                extractBillingService.assertTextTaskBusinessCommit(taskId, userId, expectedTraceId);
                RightHandExtractTask latestTask = extractTaskService.selectRightHandExtractTaskById(taskId);
                if (latestTask == null || !Objects.equals(expectedTraceId, latestTask.getBillingTraceId())) {
                    throw new TextTaskExecutionRejectedException();
                }
                boolean resumeBilling = StrUtil.startWith(latestTask.getRemark(), "RESUME_TRACE:");
                DirectRefundAttempt attempt;
                if (hasSettledBatch && !resumeBilling) {
                    log.warn(Messages.get(
                            "log.application_core.rps.service.impl.storyboard_script_service_impl.120",
                            taskId,
                            refundable.size()));
                    attempt = new DirectRefundAttempt(false, false, null);
                } else {
                    attempt = executeDirectFrozenRefund(taskId, userId, latestTask, expectedTraceId);
                }
                String batchError =
                        attempt.succeeded() ? StrUtil.sub(reason, 0, 500) : StrUtil.sub(reason + "；退款待处理", 0, 500);
                LambdaUpdateWrapper<RightHandStoryboardBatch> failed = Wrappers.lambdaUpdate();
                failed.in(RightHandStoryboardBatch::getId, refundableIds);
                failed.eq(RightHandStoryboardBatch::getParentTaskId, taskId);
                failed.eq(RightHandStoryboardBatch::getDelFlag, DEL_FLAG_NORMAL);
                failed.in(
                        RightHandStoryboardBatch::getStatus,
                        List.of(BATCH_STATUS_PENDING, BATCH_STATUS_PROCESSING, BATCH_STATUS_FAILED));
                failed.eq(RightHandStoryboardBatch::getBillingStatus, BILLING_STATUS_FROZEN);
                failed.set(RightHandStoryboardBatch::getStatus, BATCH_STATUS_FAILED);
                failed.set(
                        RightHandStoryboardBatch::getBillingStatus,
                        attempt.succeeded() ? BILLING_STATUS_REFUNDED : BILLING_STATUS_FROZEN);
                if (attempt.succeeded()) {
                    failed.set(RightHandStoryboardBatch::getSettledAmount, BigDecimal.ZERO);
                }
                failed.set(RightHandStoryboardBatch::getErrorMessage, batchError);
                failed.set(RightHandStoryboardBatch::getUpdateTime, DateUtils.getNowDate());
                storyboardBatchService.update(failed);
                finishDirectRefundAttempt(taskId, attempt, expectedTraceId);
            });
        } catch (TextTaskExecutionRejectedException rejected) {
            throw rejected;
        } catch (Exception refundError) {
            log.error(
                    Messages.get("log.application_core.rps.service.impl.storyboard_script_service_impl.121", taskId),
                    refundError);
        }
    }

    private void markDirectInterruptedBatches(Long taskId, Long userId, String expectedTraceId, String reason) {
        String errorMessage = StrUtil.sub(reason + "；退款待处理", 0, 500);
        try {
            transactionTemplate.executeWithoutResult(status -> {
                extractBillingService.assertTextTaskBusinessCommit(taskId, userId, expectedTraceId);
                LambdaUpdateWrapper<RightHandStoryboardBatch> interrupted = Wrappers.lambdaUpdate();
                interrupted.eq(RightHandStoryboardBatch::getParentTaskId, taskId);
                interrupted.eq(RightHandStoryboardBatch::getDelFlag, DEL_FLAG_NORMAL);
                interrupted.in(
                        RightHandStoryboardBatch::getStatus, List.of(BATCH_STATUS_PENDING, BATCH_STATUS_PROCESSING));
                interrupted.eq(RightHandStoryboardBatch::getBillingStatus, BILLING_STATUS_FROZEN);
                interrupted.set(RightHandStoryboardBatch::getStatus, BATCH_STATUS_FAILED);
                interrupted.set(RightHandStoryboardBatch::getErrorMessage, errorMessage);
                interrupted.set(RightHandStoryboardBatch::getUpdateTime, DateUtils.getNowDate());
                storyboardBatchService.update(interrupted);

                LambdaUpdateWrapper<RightHandExtractTask> pendingRefund = Wrappers.lambdaUpdate();
                pendingRefund.eq(RightHandExtractTask::getId, taskId);
                pendingRefund.eq(RightHandExtractTask::getBillingTraceId, expectedTraceId);
                pendingRefund
                        .set(RightHandExtractTask::getErrorMessage, "退款处理中，请稍后查看余额")
                        .set(
                                RightHandExtractTask::getErrorDetailJson,
                                TaskErrorSnapshot.fromMessage(Messages.get(
                                        "error.application_core.rps.service.impl.storyboard_script_service_impl.44")));
                pendingRefund.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
                extractTaskService.update(pendingRefund);
            });
        } catch (TextTaskExecutionRejectedException rejected) {
            throw rejected;
        } catch (RuntimeException compensationError) {
            log.error(
                    Messages.get("log.application_core.rps.service.impl.storyboard_script_service_impl.122", taskId),
                    compensationError);
        }
    }

    private DirectRefundAttempt executeDirectFrozenRefund(
            Long taskId, Long userId, RightHandExtractTask task, String expectedTraceId) {
        if (Objects.isNull(task)
                || StrUtil.isBlank(expectedTraceId)
                || !Objects.equals(expectedTraceId, task.getBillingTraceId())) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.123",
                    taskId,
                    expectedTraceId));
            throw new TextTaskExecutionRejectedException();
        }
        String marker = Objects.nonNull(task) ? task.getRemark() : null;
        if (StrUtil.startWith(marker, "RESUME_TRACE:")) {
            StoryboardResumeBillingExecutor.ResumeMarker resumeMarker;
            try {
                resumeMarker = StoryboardResumeBillingExecutor.parseMarker(marker);
            } catch (RuntimeException e) {
                log.error(
                        Messages.get(
                                "log.application_core.rps.service.impl.storyboard_script_service_impl.124",
                                taskId,
                                marker),
                        e);
                return new DirectRefundAttempt(false, true, marker);
            }
            StoryboardDirectRefundExecutor.RefundResult result = StoryboardDirectRefundExecutor.execute(() -> {
                if (resumeMarker.frozenAmount().compareTo(BigDecimal.ZERO) > 0) {
                    accountUpdateService.refund(
                            userId, resumeMarker.frozenAmount(), resumeMarker.traceId(), BIZ_TYPE_CREATE, "分镜脚本续生退款");
                }
                return true;
            });
            logDirectRefundFailure(taskId, result);
            return new DirectRefundAttempt(result.succeeded(), true, marker);
        }

        StoryboardDirectRefundExecutor.RefundResult result = StoryboardDirectRefundExecutor.execute(
                () -> extractBillingService.refundBilling(taskId, userId, expectedTraceId));
        logDirectRefundFailure(taskId, result);
        return new DirectRefundAttempt(result.succeeded(), false, null);
    }

    private void finishDirectRefundAttempt(Long taskId, DirectRefundAttempt attempt, String expectedTraceId) {
        if (attempt.succeeded()) {
            if (attempt.resumeBilling()) {
                if (!clearResumeMarker(taskId, expectedTraceId, attempt.resumeMarker())) {
                    markResumeBillingPending(taskId, expectedTraceId);
                }
            }
            return;
        }
        LambdaUpdateWrapper<RightHandExtractTask> pendingRefund = Wrappers.lambdaUpdate();
        pendingRefund.eq(RightHandExtractTask::getId, taskId);
        pendingRefund.eq(RightHandExtractTask::getBillingTraceId, expectedTraceId);
        pendingRefund
                .set(RightHandExtractTask::getErrorMessage, "退款处理中，请稍后查看余额")
                .set(
                        RightHandExtractTask::getErrorDetailJson,
                        TaskErrorSnapshot.fromMessage(Messages.get(
                                "error.application_core.rps.service.impl.storyboard_script_service_impl.44")));
        pendingRefund.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        extractTaskService.update(pendingRefund);
    }

    private void logDirectRefundFailure(Long taskId, StoryboardDirectRefundExecutor.RefundResult result) {
        if (result.succeeded()) {
            return;
        }
        if (Objects.nonNull(result.error())) {
            log.error(
                    Messages.get("log.application_core.rps.service.impl.storyboard_script_service_impl.125", taskId),
                    result.error());
        } else {
            log.warn(Messages.get("log.application_core.rps.service.impl.storyboard_script_service_impl.126", taskId));
        }
    }

    private record DirectRefundAttempt(boolean succeeded, boolean resumeBilling, String resumeMarker) {}

    private RightHandScenePlot loadMergedBoundaryPlot(
            Long projectId, Long episodeId, Long userId, String sceneCode, String additionalContent) {
        RightHandScenePlot plot = scenePlotService
                .list(Wrappers.<RightHandScenePlot>lambdaQuery()
                        .eq(RightHandScenePlot::getProjectId, projectId)
                        .eq(RightHandScenePlot::getEpisodeId, episodeId)
                        .eq(RightHandScenePlot::getUserId, userId)
                        .eq(RightHandScenePlot::getSceneCode, sceneCode)
                        .eq(RightHandScenePlot::getCreateSource, SCENE_PLOT_SOURCE_STORYBOARD)
                        .eq(RightHandScenePlot::getDelFlag, DEL_FLAG_NORMAL)
                        .orderByDesc(RightHandScenePlot::getId)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(plot)) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.127",
                    projectId,
                    episodeId,
                    sceneCode));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.32"));
        }
        String mergedContent = StrUtil.isBlank(plot.getPlotContent())
                ? additionalContent
                : plot.getPlotContent() + "\n" + additionalContent;
        plot.setPlotContent(mergedContent);
        plot.setPlotSummary(StrUtil.sub(mergedContent, 0, 100));
        plot.setUpdateTime(DateUtils.getNowDate());
        plot.setUpdateBy(String.valueOf(userId));
        return plot;
    }

    private String formatSceneCode(int sequence) {
        return String.format("%03d", sequence);
    }

    private record StoryboardSceneBoundary(Long sceneAssetId, String sceneCode, Integer batchIndex) {}

    private Map<String, Object> buildDirectBatchResultItem(
            RightHandStoryboardBatch batch, int shotsCount, String message) {
        return buildDirectBatchResultItem(
                batch, shotsCount, message, Collections.emptyList(), Collections.emptyList(), Collections.emptyList());
    }

    private Map<String, Object> buildDirectBatchResultItem(
            RightHandStoryboardBatch batch,
            int shotsCount,
            String message,
            List<Long> sceneIds,
            List<String> sceneNames,
            List<String> shotCodes) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("batchId", batch.getId());
        item.put("sceneId", sceneIds.size() == 1 ? sceneIds.get(0) : null);
        String fallbackSceneName = "剧本片段" + (Convert.toInt(batch.getBatchIndex(), 0) + 1);
        item.put("sceneName", sceneNames.isEmpty() ? fallbackSceneName : String.join("、", sceneNames));
        item.put("batchIndex", batch.getBatchIndex());
        item.put("shotCodes", shotCodes);
        item.put("sceneIds", sceneIds);
        item.put("sceneNames", sceneNames);
        item.put("shotsCount", shotsCount);
        if (StrUtil.isNotBlank(message)) {
            item.put("message", message);
        }
        return item;
    }

    private void settleDirectScriptBilling(
            Long taskId,
            Long userId,
            String modelCode,
            String executionTraceId,
            boolean resumeMode,
            List<RightHandStoryboardBatch> pendingBatches,
            int processedBatchPos,
            boolean hasFailure,
            int successCount,
            long inputChars,
            long outputChars) {
        boolean billingSucceeded = false;
        try {
            if (!isCurrentTextExecutionCycle(taskId, userId, executionTraceId)) {
                throw new TextTaskExecutionRejectedException();
            }
            if (resumeMode) {
                billingSucceeded = settleResumeBatches(taskId, userId, executionTraceId);
            } else if (successCount > 0) {
                Map<String, Object> usage = new HashMap<>();
                usage.put("input_chars_estimate", inputChars);
                usage.put("input_tokens_estimate", BillingConstants.charsToTokens((int)
                        Math.min(inputChars, Integer.MAX_VALUE)));
                usage.put("output_chars_estimate", outputChars);
                usage.put("output_tokens_estimate", BillingConstants.charsToTokens((int)
                        Math.min(outputChars, Integer.MAX_VALUE)));
                usage.put("total_chars_estimate", inputChars + outputChars);
                billingSucceeded = extractBillingService.settleBilling(taskId, userId, usage, executionTraceId);
            } else {
                billingSucceeded = extractBillingService.refundBilling(taskId, userId, executionTraceId);
            }
        } catch (TextTaskExecutionRejectedException e) {
            throw e;
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.rps.service.impl.storyboard_script_service_impl.128",
                            taskId,
                            modelCode),
                    e);
        }
        if (!billingSucceeded) {
            markDirectBillingPending(taskId, executionTraceId);
        }
    }

    private void markDirectBillingPending(Long taskId, String expectedTraceId) {
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId)
                .eq(RightHandExtractTask::getBillingTraceId, expectedTraceId)
                .set(RightHandExtractTask::getErrorMessage, "计费处理中，请稍后查看余额")
                .set(
                        RightHandExtractTask::getErrorDetailJson,
                        TaskErrorSnapshot.fromMessage(Messages.get(
                                "error.application_core.rps.service.impl.storyboard_script_service_impl.48")))
                .set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        extractTaskService.update(update);
    }

    private String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of()
                    .formatHex(digest.digest(StrUtil.blankToDefault(value, "").getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.rps.service.impl.storyboard_script_service_impl.129"), e);
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_script_service_impl.33"));
        }
    }

    private String str(Map<String, Object> map, String key) {
        Object val = map.get(key);
        return val == null ? "" : String.valueOf(val);
    }

    private void appendCharacterDictEntries(
            RightHandRolePropScene parent, List<RightHandRolePropSceneFormImage> imgs, List<String> names) {
        if (Objects.isNull(parent) || CollectionUtil.isEmpty(imgs)) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.130",
                    Objects.isNull(parent) ? null : parent.getId(),
                    Objects.isNull(parent) ? null : parent.getName(),
                    CollectionUtil.isEmpty(imgs)));
            return;
        }
        for (RightHandRolePropSceneFormImage img : imgs) {
            String refName = buildAssetReferenceName(parent.getName(), img.getName());
            if (StrUtil.isBlank(refName)) {
                log.warn(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_script_service_impl.131",
                        parent.getId(),
                        parent.getName(),
                        img.getId(),
                        img.getName()));
                continue;
            }
            String entry = "[" + refName + "]";
            if (StrUtil.endWith(img.getName(), CHARACTER_CARD_NAME_SUFFIX)
                    || FORM_IMAGE_SOURCE_TYPE_BUILDER.equalsIgnoreCase(img.getSourceType())) {
                entry += "（多方位设定卡，可作为角色多角度参考图）";
            }
            names.add(entry);
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.132",
                    parent.getId(),
                    parent.getName(),
                    img.getId(),
                    img.getName(),
                    img.getSourceType(),
                    entry));
        }
    }

    private boolean looselyMatchCharacterName(String assetName, Set<String> sceneCharacterNames) {
        if (StrUtil.isBlank(assetName) || CollectionUtil.isEmpty(sceneCharacterNames)) {
            return false;
        }
        String an = assetName.trim();
        if (StrUtil.isBlank(an)) {
            return false;
        }
        for (String scn : sceneCharacterNames) {
            if (StrUtil.isBlank(scn)) {
                continue;
            }
            String s = scn.trim();
            if (s.isEmpty()) {
                continue;
            }
            if (Objects.equals(an, s)) {
                return true;
            }
            if (s.contains(an) || an.contains(s)) {
                return true;
            }
        }
        return false;
    }

    private void putNonBlankWithKey(
            Map<String, Object> target, String targetKey, Map<String, Object> source, String sourceKey) {
        Object val = source.get(sourceKey);
        if (val != null && StrUtil.isNotBlank(String.valueOf(val))) {
            target.put(targetKey, String.valueOf(val));
        }
    }

    private List<Map<String, Object>> mergeShotsBySameScriptContent(List<Map<String, Object>> shots) {
        if (CollectionUtil.isEmpty(shots) || shots.size() < 2) {
            return shots;
        }
        List<Map<String, Object>> merged = new ArrayList<>(shots.size());
        Map<String, Object> previous = null;
        String prevScript = null;
        int mergedCount = 0;
        for (Map<String, Object> shot : shots) {
            String currentScript = StrUtil.trimToEmpty(str(shot, "scriptContent"));
            if (Objects.nonNull(previous)
                    && StrUtil.isNotBlank(currentScript)
                    && StrUtil.isNotBlank(prevScript)
                    && Objects.equals(currentScript, prevScript)) {
                String currentDialogue = StrUtil.trimToEmpty(str(shot, "dialogue"));
                String prevDialogue = StrUtil.trimToEmpty(str(previous, "dialogue"));
                if (StrUtil.isNotBlank(currentDialogue)) {
                    String combined =
                            StrUtil.isBlank(prevDialogue) ? currentDialogue : prevDialogue + "\n" + currentDialogue;
                    previous.put("dialogue", combined);
                }
                mergedCount++;
                continue;
            }
            merged.add(shot);
            previous = shot;
            prevScript = currentScript;
        }
        if (mergedCount > 0) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_script_service_impl.133",
                    mergedCount,
                    shots.size(),
                    merged.size()));
        }
        return merged;
    }

    private String renderShotAsReadableText(Map<String, Object> shot) {
        if (shot == null || shot.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Object> entry : shot.entrySet()) {
            String key = entry.getKey();
            if ("镜号".equals(key) || "场次序号".equals(key)) {
                continue;
            }
            if ("批内位置".equals(key)) {
                continue;
            }
            Object val = entry.getValue();
            String strVal = (val == null) ? "" : String.valueOf(val);
            if (StrUtil.isBlank(strVal)) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(key).append("：").append(strVal);
        }
        return sb.toString();
    }

    private String buildBatchResultJson(
            int total,
            int successCount,
            int failCount,
            List<Map<String, Object>> successItems,
            List<Map<String, Object>> failedItems) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalCount", total);
        result.put("successCount", successCount);
        result.put("failCount", failCount);
        result.put("successItems", successItems);
        result.put("failedItems", failedItems);
        try {
            return OBJECT_MAPPER.writeValueAsString(result);
        } catch (Exception e) {
            return "{}";
        }
    }
}
