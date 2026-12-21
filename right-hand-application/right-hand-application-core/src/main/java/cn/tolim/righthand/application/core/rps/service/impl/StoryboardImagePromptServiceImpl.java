package cn.tolim.righthand.application.core.rps.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.convert.Convert;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.agent.IRightHandAgentService;
import cn.tolim.righthand.application.core.billing.dto.BillingCalcResult;
import cn.tolim.righthand.application.core.billing.dto.BillingInput;
import cn.tolim.righthand.application.core.billing.enums.BillingConstants;
import cn.tolim.righthand.application.core.billing.error.BillingBalanceErrors;
import cn.tolim.righthand.application.core.billing.service.BillingAmountCalculator;
import cn.tolim.righthand.application.core.billing.service.BillingQuoteAssembler;
import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.common.error.TaskErrorPresentation;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.platform.domain.RightHandAgent;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneForm;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneFormImage;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormImageService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormService;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardService;
import cn.tolim.righthand.application.core.rps.dto.AssetExtractTaskVO;
import cn.tolim.righthand.application.core.rps.dto.StoryboardImagePromptBatchRequest;
import cn.tolim.righthand.application.core.rps.dto.StoryboardImageWithPromptRequest;
import cn.tolim.righthand.application.core.rps.helper.AssetExtractHelper;
import cn.tolim.righthand.application.core.rps.helper.ProjectGenerateLockGuard;
import cn.tolim.righthand.application.core.rps.queue.BatchParentSubmissionGuard;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskLogicalType;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskSlotReservation;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskSlotService;
import cn.tolim.righthand.application.core.rps.resolver.ReferenceAssetSanitizer;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardImageReferenceResolver;
import cn.tolim.righthand.application.core.rps.service.IAssetExtractService;
import cn.tolim.righthand.application.core.rps.service.IExtractBillingService;
import cn.tolim.righthand.application.core.rps.service.IExtractBillingService.ResumeBillingContext;
import cn.tolim.righthand.application.core.rps.service.IExtractBillingService.ResumeTaskMutation;
import cn.tolim.righthand.application.core.rps.service.IStoryboardImagePromptService;
import cn.tolim.righthand.application.core.rps.sse.AssetExtractSseManager;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import cn.tolim.righthand.application.core.storyboard.dto.ChainTriggerResult;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardImageGenerateRequest;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardImageGenerationService;
import cn.tolim.righthand.application.core.storyboard.service.impl.StoryboardStepChainService;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.communal.integration.rocketmq.core.MqTemplateFactory;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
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
public class StoryboardImagePromptServiceImpl implements IStoryboardImagePromptService {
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
    private static final Set<String> RECONNECTABLE_STATUS = Set.of(
            TASK_STATUS_PENDING,
            TASK_STATUS_QUEUED,
            TASK_STATUS_PROCESSING,
            TASK_STATUS_SUCCEEDED,
            TASK_STATUS_PARTIAL_FAILED);
    private static final Set<String> ACTIVE_TASK_STATUS = Set.of(
            TASK_STATUS_PENDING,
            TASK_STATUS_QUEUED,
            TASK_STATUS_PROCESSING,
            TASK_STATUS_FINALIZING,
            TASK_STATUS_RECOVERING);

    private static final String BILLING_STATUS_FROZEN = "FROZEN";
    private static final String BILLING_STATUS_SUCCESS = "SUCCESS";
    private static final String BILLING_STATUS_REFUNDED = "FAILED";

    private static final String TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH = "storyboard_image_prompt_batch";

    private static final String DEFAULT_AGENT_CODE = "right_hand_storyboard_script_stylist";

    private static final String AGENT_CODE_GRID_PAINTER = "right_hand_storyboard_grid_painter";

    private static final Integer IS_USE_YES = 1;
    private static final Integer IS_SPLIT_SOURCE_NO = 0;

    private static final String BIZ_CATEGORY_MAIN_STORYBOARD_STYLIST = "main_storyboard_stylist";

    private static final String MODEL_TYPE_TEXT = "text";

    private static final String MQ_TOPIC = "ASSET_EXTRACT_TOPIC";
    private static final String MQ_TAG = "extract";

    private static final String BIZ_TASK_TYPE = "storyboard_image_prompt";

    private static final String ASSET_TYPE_CHARACTER = "character";

    private static final long RESUME_WINDOW_HOURS = 24L;

    private static final int ESTIMATED_OUTPUT_CHARS = 1500;

    private static final int CHAIN_CHILD_BATCH_SIZE = 20;

    private static final String DEFAULT_ASPECT_RATIO = "16:9";

    private static final Pattern REFERENCE_NAME_PATTERN = Pattern.compile("\\[([^\\]]+)\\]");

    private static final Pattern IMAGE_REF_PATTERN = Pattern.compile("@图片(\\d+)\\[([^\\]]+)\\]");

    private static final Pattern REFERENCE_NAME_SPLIT_PATTERN = Pattern.compile("[、，,/／;；]+");

    private static final Set<String> REFERENCE_PLACEHOLDER_TOKENS =
            Set.of("无", "暂无", "无引用", "无引用资产", "空", "none", "null", "n/a", "na", "/", "／", "-", "—");

    private static final int MAX_INVALID_SHOT_HINT = 3;

    private static final List<String> PROMPT_KEYS_FOR_NEWLINE =
            List.of("人物表现", "视觉重点", "构图", "景别", "拍摄角度", "镜头焦距", "色彩倾向", "光线", "曝光虚化", "画面风格");

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Autowired
    private IRightHandStoryboardService storyboardService;

    @Autowired
    private IRightHandComicProjectService projectService;

    @Autowired
    private IRightHandExtractTaskService extractTaskService;

    @Autowired
    private BatchTaskSlotService batchTaskSlotService;

    @Autowired
    private BatchParentSubmissionGuard batchParentSubmissionGuard;

    @Autowired
    private IRightHandRolePropSceneFormService rpsFormService;

    @Autowired
    private IRightHandRolePropSceneFormImageService rpsFormImageService;

    @Autowired
    private IRightHandAgentService rightHandAgentService;

    @Autowired
    private IAiModelConfigService aiModelConfigService;

    @Autowired
    private cn.tolim.righthand.application.core.projectgenconfig.service.IProjectGenConfigResolver
            projectGenConfigResolver;

    @Autowired
    private IExtractBillingService extractBillingService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private BillingAmountCalculator billingAmountCalculator;

    @Autowired
    private BillingQuoteAssembler billingQuoteAssembler;

    @Autowired
    private IStoryboardImageGenerationService storyboardImageGenerationService;

    @Autowired
    private IAssetExtractService assetExtractService;

    @Autowired
    private AssetExtractHelper helper;

    @Autowired
    private ProjectGenerateLockGuard projectLockGuard;

    @Autowired
    private RedisCache redisCache;

    @Autowired
    private MqTemplateFactory mqTemplateFactory;

    @Autowired
    private cn.tolim.righthand.application.core.rps.queue.TaskQueueService taskQueueService;

    @Autowired
    private AssetExtractSseManager sseManager;

    @Autowired
    private cn.tolim.righthand.application.core.rps.queue.DualModeTaskDispatcher dualModeTaskDispatcher;

    @Autowired
    private cn.tolim.righthand.application.core.rps.queue.BatchTaskLocalOrchestrator batchTaskLocalOrchestrator;

    @Autowired
    private StoryboardStepChainService storyboardStepChainService;

    private static final cn.tolim.righthand.application.core.rps.queue.BatchTaskLocalOrchestrator.Spec LOCAL_SPEC =
            new cn.tolim.righthand.application.core.rps.queue.BatchTaskLocalOrchestrator.Spec(
                    "storyboard_image_prompt",
                    "初始化分镜图脚本批量生成...",
                    "剩余镜头已取消",
                    "部分镜头生成失败，可续生",
                    TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH);

    @Override
    public AssetExtractTaskVO batchGenerateImagePrompt(
            Long projectId,
            Long episodeId,
            Long userId,
            List<Long> storyboardIds,
            String agentCode,
            String modelCode,
            Boolean overwrite,
            Map<String, Object> chainNext) {
        ImagePromptBillingPlan plan = prepareImagePromptBillingPlan(
                projectId, episodeId, userId, storyboardIds, agentCode, modelCode, overwrite);
        if (plan.noTargets()) {
            AssetExtractTaskVO reconnect = findReconnectableTask(projectId, episodeId, userId);
            if (reconnect != null) {
                return reconnect;
            }
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.1"));
        }
        agentCode = plan.agentCode();
        String resolvedModelCode = plan.modelCode();
        List<RightHandStoryboard> targetList = plan.targetList();
        boolean overwriteFlag = plan.overwrite();
        List<String> referenceAssetNames = plan.referenceAssetNames();

        long lockTtlSeconds = Math.max(1800L, (long) targetList.size() * 30L);
        String lockKey = buildLockKey(projectId, episodeId);
        ProjectGenerateLockGuard.AcquireResult lockResult = projectLockGuard.tryAcquireWithStaleClean(
                lockKey, lockTtlSeconds, TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH, projectId, episodeId);
        if (!lockResult.isAcquired()) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.1",
                    projectId,
                    episodeId,
                    lockKey));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.14"));
        }
        BatchTaskSlotReservation slotReservation;
        try {
            slotReservation = batchTaskSlotService.acquireTaskSlots(
                    projectId, episodeId, List.of(BatchTaskLogicalType.STORYBOARD_IMAGE_WORKFLOW));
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
            task.setTaskType(TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH);
            task.setStatus(TASK_STATUS_PENDING);
            task.setModelCode(resolvedModelCode);
            task.setTotalCount(targetList.size());

            String aspectRatio = plan.aspectRatio();
            String videoStyleType = plan.videoStyleType();
            String videoStyleValue = plan.videoStyleValue();
            Map<String, Object> inputMap = new LinkedHashMap<>();
            inputMap.put("projectId", projectId);
            inputMap.put("episodeId", episodeId);
            inputMap.put("agentCode", agentCode);
            inputMap.put("modelCode", resolvedModelCode);
            inputMap.put("overwrite", overwriteFlag);
            inputMap.put("projectLockToken", lockResult.getToken());
            inputMap.put(
                    "storyboardIds",
                    targetList.stream().map(RightHandStoryboard::getId).collect(Collectors.toList()));
            inputMap.put("aspectRatio", aspectRatio);
            inputMap.put("videoStyleType", videoStyleType);
            inputMap.put("videoStyleValue", videoStyleValue);
            inputMap.put("referenceAssetNames", referenceAssetNames);
            if (chainNext != null && !chainNext.isEmpty()) {
                inputMap.put("chainNext", chainNext);
            }
            batchTaskSlotService.attachSnapshotMetadata(inputMap, slotReservation);
            try {
                task.setInputSnapshot(OBJECT_MAPPER.writeValueAsString(inputMap));
            } catch (Exception e) {
                log.error(
                        Messages.get(
                                "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.2",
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

            long usageStartMediaTaskId = extractBillingService.findLatestBillingMediaTaskId(task.getId());
            BigDecimal totalFrozen = plan.preHoldAmount();
            List<Map<String, Object>> itemSnapshots =
                    new ArrayList<>(plan.items().size());
            for (ImagePromptBillingItem item : plan.items()) {
                BillingCalcResult calc = item.billingResult();
                Map<String, Object> snap = new LinkedHashMap<>();
                snap.put("storyboardId", item.storyboardId());
                snap.put("inputChars", item.inputChars());
                snap.put("estimatedAmount", calc != null ? calc.getAmount() : null);
                if (calc != null && calc.getSnapshot() != null) {
                    snap.put("snapshot", calc.getSnapshot());
                }
                itemSnapshots.add(snap);
            }
            String billingSnapshotJson = null;
            try {
                Map<String, Object> billingSnap = new LinkedHashMap<>();
                billingSnap.put("batchType", TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH);
                billingSnap.put("usageStartMediaTaskId", usageStartMediaTaskId);
                billingSnap.put("items", itemSnapshots);
                billingSnapshotJson = OBJECT_MAPPER.writeValueAsString(billingSnap);
            } catch (Exception ignore) {
            }
            extractBillingService.prepareBilling(task.getId(), userId, totalFrozen, billingSnapshotJson);
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.3",
                    task.getId(),
                    targetList.size(),
                    totalFrozen));

            sendMqMessage(task.getId(), projectId, episodeId, userId, resolvedModelCode);

            return AssetExtractTaskVO.builder()
                    .taskId(task.getId())
                    .status(TASK_STATUS_PENDING)
                    .totalShots(targetList.size())
                    .build();
        } catch (RuntimeException e) {
            projectLockGuard.releaseIfMatch(lockKey, lockResult.getToken());
            String origMsg = StrUtil.nullToEmpty(e.getMessage());
            if (task != null && task.getId() != null) {
                try {
                    RightHandExtractTask current = extractTaskService.selectRightHandExtractTaskById(task.getId());
                    String expectedTraceId = current == null ? null : current.getBillingTraceId();
                    LambdaUpdateWrapper<RightHandExtractTask> upd = Wrappers.lambdaUpdate();
                    upd.eq(RightHandExtractTask::getId, task.getId());
                    upd.eq(RightHandExtractTask::getUserId, userId);
                    upd.eq(RightHandExtractTask::getStatus, TASK_STATUS_PENDING);
                    if (expectedTraceId == null) {
                        upd.isNull(RightHandExtractTask::getBillingTraceId);
                    } else {
                        upd.eq(RightHandExtractTask::getBillingTraceId, expectedTraceId);
                    }
                    upd.set(RightHandExtractTask::getStatus, TASK_STATUS_FAILED);
                    upd.set(RightHandExtractTask::getErrorMessage, "提交失败: " + StrUtil.sub(origMsg, 0, 80))
                            .set(
                                    RightHandExtractTask::getErrorDetailJson,
                                    TaskErrorSnapshot.fromMessage(Messages.get(
                                            "error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.14",
                                            StrUtil.sub(origMsg, 0, 80))));
                    upd.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
                    extractTaskService.update(upd);
                } catch (Exception cleanupEx) {
                    log.warn(
                            Messages.get(
                                    "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.4",
                                    task.getId()),
                            cleanupEx);
                }
            }
            if (task != null && task.getId() != null) {
                batchTaskSlotService.releaseForTask(task);
            } else {
                batchTaskSlotService.release(slotReservation);
            }
            log.error(
                    Messages.get(
                            "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.5", userId),
                    e);
            if (e instanceof ServiceException) {
                throw e;
            }
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
        }
    }

    @Override
    public BillingQuoteVO quoteImagePrompt(StoryboardImagePromptBatchRequest request, Long userId) {
        ImagePromptBillingPlan plan = prepareImagePromptBillingPlan(
                request.getProjectId(),
                request.getEpisodeId(),
                userId,
                request.getStoryboardIds(),
                request.getAgentCode(),
                request.getModelCode(),
                request.getOverwrite());
        return assembleImagePromptQuote(plan);
    }

    @Override
    public BillingQuoteVO quoteImageWithPrompt(StoryboardImageWithPromptRequest request, Long userId) {
        ImagePromptBillingPlan plan = prepareImagePromptBillingPlan(
                request.getProjectId(),
                request.getEpisodeId(),
                userId,
                request.getStoryboardIds(),
                request.getAgentCode(),
                request.getModelCode(),
                request.getOverwrite());
        BillingQuoteVO promptQuote = assembleImagePromptQuote(plan);

        List<Long> targetIds =
                plan.targetList().stream().map(RightHandStoryboard::getId).toList();
        List<BillingQuoteVO> mediaQuotes = new ArrayList<>();
        for (int start = 0; start < targetIds.size(); start += CHAIN_CHILD_BATCH_SIZE) {
            StoryboardImageGenerateRequest mediaRequest = new StoryboardImageGenerateRequest();
            mediaRequest.setStoryboardIds(new ArrayList<>(
                    targetIds.subList(start, Math.min(start + CHAIN_CHILD_BATCH_SIZE, targetIds.size()))));
            mediaRequest.setAgentCode(request.getGenAgentCode());
            mediaRequest.setModelName(request.getGenModelName());
            mediaRequest.setAspectRatio(request.getGenAspectRatio());
            mediaRequest.setSize(request.getGenSize());
            mediaRequest.setNegativePrompt(request.getGenNegativePrompt());
            mediaQuotes.add(storyboardImageGenerationService.quotePlannedImage(mediaRequest, userId));
        }
        BillingQuoteVO mediaQuote = billingQuoteAssembler.aggregate("STORYBOARD_IMAGE", mediaQuotes);
        return billingQuoteAssembler.aggregate("STORYBOARD_IMAGE_WITH_PROMPT", List.of(promptQuote, mediaQuote));
    }

    private BillingQuoteVO assembleImagePromptQuote(ImagePromptBillingPlan plan) {
        return assembleImagePromptQuote(plan, "STORYBOARD_IMAGE_PROMPT");
    }

    private BillingQuoteVO assembleImagePromptQuote(ImagePromptBillingPlan plan, String quoteType) {
        if (plan.noTargets()) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.1"));
        }
        List<BillingQuoteVO> items = new ArrayList<>(plan.items().size());
        for (ImagePromptBillingItem item : plan.items()) {
            BillingCalcResult result = item.billingResult();
            if (result == null || !result.isMatched()) {
                throw new ServiceException(
                        Messages.get("error.application_core.billing.service.impl.billing_facade_service_impl.4"));
            }
            items.add(billingQuoteAssembler.single(quoteType, plan.modelConfig(), result, 1));
        }
        return billingQuoteAssembler.aggregate(quoteType, items);
    }

    private ImagePromptBillingPlan prepareImagePromptBillingPlan(
            Long projectId,
            Long episodeId,
            Long userId,
            List<Long> storyboardIds,
            String requestedAgentCode,
            String requestedModelCode,
            Boolean overwrite) {
        if (Objects.isNull(projectId) || Objects.isNull(episodeId) || Objects.isNull(userId)) {
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        if (CollectionUtil.isEmpty(storyboardIds)) {
            throw new ServiceException(Messages.get(
                    "error.application_core.rps.assembler.storyboard_video_prompt_continuity_assembler.1"));
        }
        if (storyboardIds.size() > 100) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.16"));
        }
        List<Long> uniqueStoryboardIds =
                storyboardIds.stream().filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (CollectionUtil.isEmpty(uniqueStoryboardIds)) {
            throw new ServiceException(Messages.get(
                    "error.application_core.rps.assembler.storyboard_video_prompt_continuity_assembler.1"));
        }
        boolean overwriteFlag = Boolean.TRUE.equals(overwrite);
        RightHandComicProject project = projectService.selectRightHandComicProjectById(projectId);
        if (Objects.isNull(project)
                || !Objects.equals(userId, project.getUserId())
                || !DEL_FLAG_NORMAL.equals(project.getDelFlag())) {
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.1"));
        }
        cn.tolim.righthand.application.core.projectgenconfig.service.ResolvedSceneConfig resolved =
                projectGenConfigResolver.resolve(
                        projectId,
                        episodeId,
                        userId,
                        cn.tolim.righthand.application.core.projectgenconfig.enums.ProjectGenConfigScene
                                .STORYBOARD_STYLIST,
                        requestedAgentCode,
                        requestedModelCode,
                        null,
                        null);
        String agentCode = resolved.getAgentCode();
        String modelCode = resolved.getModelCode();
        RightHandAgent agent = rightHandAgentService.getByAgentCode(agentCode);
        if (Objects.isNull(agent) || StrUtil.isBlank(agent.getPromptContent())) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.2"));
        }
        AiModelConfigVo modelConfig =
                aiModelConfigService.selectForBusiness(modelCode, helper.businessFunctionForAgent(agentCode), null);
        if (Objects.isNull(modelConfig)) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.model.canvas_model_library_service.2"));
        }

        long visualFormCount = rpsFormService.count(Wrappers.<RightHandRolePropSceneForm>lambdaQuery()
                .eq(RightHandRolePropSceneForm::getProjectId, projectId)
                .eq(RightHandRolePropSceneForm::getUserId, userId)
                .eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL)
                .isNotNull(RightHandRolePropSceneForm::getPromptText)
                .ne(RightHandRolePropSceneForm::getPromptText, ""));
        if (visualFormCount <= 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.3"));
        }
        List<RightHandStoryboard> storyboardList =
                loadTargetStoryboards(projectId, episodeId, userId, uniqueStoryboardIds);
        if (CollectionUtil.isEmpty(storyboardList)) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.4"));
        }
        List<RightHandStoryboard> targetList = overwriteFlag
                ? storyboardList
                : storyboardList.stream()
                        .filter(item -> StrUtil.isBlank(item.getImagePrompt()))
                        .collect(Collectors.toList());
        if (CollectionUtil.isEmpty(targetList)) {
            return new ImagePromptBillingPlan(
                    agentCode,
                    modelCode,
                    modelConfig,
                    List.of(),
                    overwriteFlag,
                    List.of(),
                    "",
                    "",
                    "",
                    List.of(),
                    BigDecimal.ZERO,
                    true);
        }
        List<String> referenceAssetNames = loadReferenceableAssetNames(projectId, userId);
        validateReferencedAssetsExist(targetList, referenceAssetNames);
        String aspectRatio = StrUtil.blankToDefault(project.getAspectRatio(), DEFAULT_ASPECT_RATIO);
        String videoStyleType = StrUtil.nullToEmpty(project.getVideoStyleType());
        String videoStyleValue = StrUtil.nullToEmpty(project.getVideoStyleValue());
        String systemPrompt = helper.loadPromptByNameReadOnly(agentCode);

        BigDecimal preHoldAmount = BigDecimal.ZERO;
        List<ImagePromptBillingItem> items = new ArrayList<>(targetList.size());
        for (RightHandStoryboard storyboard : targetList) {
            int inputChars = estimateInputChars(
                    storyboard,
                    agentCode,
                    aspectRatio,
                    videoStyleType,
                    videoStyleValue,
                    referenceAssetNames,
                    systemPrompt,
                    modelCode);
            Map<String, Object> params = new HashMap<>();
            params.put("inputChars", inputChars);
            params.put("inputTokens", BillingConstants.charsToTokens(inputChars));
            params.put("outputTokens", BillingConstants.charsToTokens(ESTIMATED_OUTPUT_CHARS));
            params.put("estimatedOutputChars", ESTIMATED_OUTPUT_CHARS);
            params.put("totalChars", inputChars + ESTIMATED_OUTPUT_CHARS);
            helper.applyLlmBillingLimits(params, 1);
            BillingCalcResult result =
                    billingAmountCalculator.calculatePreHoldAmount(modelConfig, new BillingInput("TEXT", params));
            if (result != null && result.isMatched() && result.getAmount() != null) {
                preHoldAmount = preHoldAmount.add(result.getAmount());
            }
            items.add(new ImagePromptBillingItem(storyboard.getId(), inputChars, result));
        }
        return new ImagePromptBillingPlan(
                agentCode,
                modelCode,
                modelConfig,
                List.copyOf(targetList),
                overwriteFlag,
                List.copyOf(referenceAssetNames),
                aspectRatio,
                videoStyleType,
                videoStyleValue,
                List.copyOf(items),
                preHoldAmount,
                false);
    }

    private record ImagePromptBillingItem(Long storyboardId, int inputChars, BillingCalcResult billingResult) {}

    private record ImagePromptBillingPlan(
            String agentCode,
            String modelCode,
            AiModelConfigVo modelConfig,
            List<RightHandStoryboard> targetList,
            boolean overwrite,
            List<String> referenceAssetNames,
            String aspectRatio,
            String videoStyleType,
            String videoStyleValue,
            List<ImagePromptBillingItem> items,
            BigDecimal preHoldAmount,
            boolean noTargets) {}

    private record ImagePromptResumePlan(
            RightHandExtractTask task,
            Map<String, Object> input,
            ImagePromptBillingPlan billingPlan,
            String billingSnapshotJson) {}

    @Override
    public BillingQuoteVO quoteResumeImagePrompt(Long taskId, Long userId) {
        ImagePromptResumePlan plan = prepareImagePromptResumePlan(taskId, userId);
        return assembleImagePromptQuote(plan.billingPlan(), "TASK_RESUME");
    }

    @SuppressWarnings("unchecked")
    private ImagePromptResumePlan prepareImagePromptResumePlan(Long taskId, Long userId) {
        RightHandExtractTask task = requireImagePromptResumeTask(taskId, userId);
        Map<String, Object> input;
        try {
            input = OBJECT_MAPPER.readValue(task.getInputSnapshot(), Map.class);
        } catch (Exception e) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.49"));
        }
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
        String agentCode = StrUtil.blankToDefault(
                String.valueOf(input.getOrDefault("agentCode", DEFAULT_AGENT_CODE)), DEFAULT_AGENT_CODE);
        String modelCode = StrUtil.blankToDefault(
                String.valueOf(input.getOrDefault("modelCode", task.getModelCode())), task.getModelCode());
        ImagePromptBillingPlan billingPlan = prepareImagePromptBillingPlan(
                task.getProjectId(), task.getEpisodeId(), userId, originalIds, agentCode, modelCode, Boolean.FALSE);
        if (billingPlan.noTargets()) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.5"));
        }
        long watermark = extractBillingService.findLatestBillingMediaTaskId(taskId);
        List<Map<String, Object>> itemSnapshots =
                new ArrayList<>(billingPlan.items().size());
        for (ImagePromptBillingItem item : billingPlan.items()) {
            Map<String, Object> snapshot = new LinkedHashMap<>();
            snapshot.put("storyboardId", item.storyboardId());
            snapshot.put("inputChars", item.inputChars());
            BillingCalcResult result = item.billingResult();
            snapshot.put("estimatedAmount", result == null ? null : result.getAmount());
            if (result != null && result.getSnapshot() != null) {
                snapshot.put("snapshot", result.getSnapshot());
            }
            itemSnapshots.add(snapshot);
        }
        Map<String, Object> billingSnapshot = new LinkedHashMap<>();
        billingSnapshot.put("batchType", TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH);
        billingSnapshot.put("usageStartMediaTaskId", watermark);
        billingSnapshot.put("items", itemSnapshots);
        try {
            return new ImagePromptResumePlan(
                    task, new LinkedHashMap<>(input), billingPlan, OBJECT_MAPPER.writeValueAsString(billingSnapshot));
        } catch (Exception e) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.6"));
        }
    }

    private RightHandExtractTask requireImagePromptResumeTask(Long taskId, Long userId) {
        if (taskId == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.17"));
        }
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (task == null || !DEL_FLAG_NORMAL.equals(task.getDelFlag()) || !Objects.equals(userId, task.getUserId())) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_task_access.1"));
        }
        if (!TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH.equals(task.getTaskType())) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.18"));
        }
        if (!TASK_STATUS_PARTIAL_FAILED.equals(task.getStatus())
                && !TASK_STATUS_FAILED.equals(task.getStatus())
                && !TASK_STATUS_CANCELLED.equals(task.getStatus())) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.19"));
        }
        boolean refundedTerminal = BILLING_STATUS_REFUNDED.equals(task.getBillingStatus());
        if (!BILLING_STATUS_SUCCESS.equals(task.getBillingStatus()) && !refundedTerminal) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.extract_billing_service_impl.1"));
        }
        if (task.getCreateTime() != null
                && System.currentTimeMillis() - task.getCreateTime().getTime() > RESUME_WINDOW_HOURS * 3600_000L) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.20"));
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
                        .eq(RightHandExtractTask::getTaskType, TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH)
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
                "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.6",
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
    public String doStoryboardImagePromptBatch(Long taskId, Long userId, String dispatchToken) {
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
            log.error(
                    Messages.get(
                            "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.7", taskId),
                    e);
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.49"));
        }

        Long projectId = Convert.toLong(input.get("projectId"));
        Long episodeId = Convert.toLong(input.get("episodeId"));
        String agentCode = StrUtil.blankToDefault(
                String.valueOf(input.getOrDefault("agentCode", DEFAULT_AGENT_CODE)), DEFAULT_AGENT_CODE);
        String modelCode = String.valueOf(input.getOrDefault("modelCode", task.getModelCode()));
        boolean overwriteFlag = Boolean.TRUE.equals(input.get("overwrite"));
        String aspectRatio = StrUtil.blankToDefault(
                String.valueOf(input.getOrDefault("aspectRatio", DEFAULT_ASPECT_RATIO)), DEFAULT_ASPECT_RATIO);
        String videoStyleType = StrUtil.nullToEmpty(String.valueOf(input.getOrDefault("videoStyleType", "")));
        String videoStyleValue = StrUtil.nullToEmpty(String.valueOf(input.getOrDefault("videoStyleValue", "")));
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
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.8", taskId));
            throw new ServiceException(Messages.get(
                    "error.application_core.rps.assembler.storyboard_video_prompt_continuity_assembler.1"));
        }

        String systemPrompt = helper.loadPromptByName(agentCode);

        List<RightHandStoryboard> storyboardList = storyboardService.list(Wrappers.<RightHandStoryboard>lambdaQuery()
                .select(
                        RightHandStoryboard::getId,
                        RightHandStoryboard::getProjectId,
                        RightHandStoryboard::getEpisodeId,
                        RightHandStoryboard::getUserId,
                        RightHandStoryboard::getSortOrder,
                        RightHandStoryboard::getTitle,
                        RightHandStoryboard::getStoryScript,
                        RightHandStoryboard::getScriptParams,
                        RightHandStoryboard::getImagePrompt,
                        RightHandStoryboard::getImagePromptRaw,
                        RightHandStoryboard::getGridType,
                        RightHandStoryboard::getDelFlag)
                .in(RightHandStoryboard::getId, storyboardIds)
                .eq(RightHandStoryboard::getProjectId, projectId)
                .eq(RightHandStoryboard::getEpisodeId, episodeId)
                .eq(RightHandStoryboard::getUserId, userId)
                .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL)
                .orderByAsc(RightHandStoryboard::getSortOrder));
        if (CollectionUtil.isEmpty(storyboardList)) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.4"));
        }

        int total = storyboardList.size();
        int successCount = 0;
        int failCount = 0;
        int skipCount = 0;
        long totalInputChars = 0;
        long totalOutputChars = 0;
        List<Map<String, Object>> successItems = new ArrayList<>();
        List<Map<String, Object>> failedItems = new ArrayList<>();
        String firstFailureMessage = null;

        sseManager.sendStepProgress(
                taskId,
                "loading_storyboards",
                10,
                "load_storyboards",
                Messages.get("error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.15"),
                1,
                1);

        List<String> referenceAssetNames = input.containsKey("referenceAssetNames")
                ? toStringList(input.get("referenceAssetNames"))
                : loadReferenceableAssetNames(projectId, userId);

        for (int i = 0; i < total; i++) {
            if (!isCurrentExecutionCycle(taskId, executionTraceId)) {
                throw new TextTaskExecutionRejectedException();
            }
            if (assetExtractService.isTaskCancelled(taskId)) {
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.9",
                        taskId,
                        i,
                        total));
                break;
            }

            RightHandStoryboard sb = storyboardList.get(i);

            if (!overwriteFlag && StrUtil.isNotBlank(sb.getImagePrompt())) {
                skipCount++;
                Map<String, Object> skip = new LinkedHashMap<>();
                skip.put("storyboardId", sb.getId());
                skip.put("reason", "已有 image_prompt，跳过");
                skip.put("promptLength", StrUtil.length(sb.getImagePrompt()));
                skip.put("imagePrompt", sb.getImagePrompt());
                skip.put("gridType", sb.getGridType());
                successItems.add(skip);
                int progress = 10 + (i + 1) * 88 / total;
                sseManager.sendStepProgress(
                        taskId,
                        "generating",
                        progress,
                        "skip",
                        Messages.get(
                                "error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.16",
                                i + 1),
                        i + 1,
                        total);
                continue;
            }

            try {
                String userContent = AGENT_CODE_GRID_PAINTER.equals(agentCode)
                        ? buildLlmInputGrid(sb, aspectRatio, videoStyleType, videoStyleValue, referenceAssetNames)
                        : buildLlmInput(sb, aspectRatio, videoStyleType, videoStyleValue, referenceAssetNames);
                int inputChars = helper.estimateLlmInputChars(systemPrompt, userContent, modelCode);
                totalInputChars += inputChars;

                String llmRaw = batchParentSubmissionGuard.executeManagedTask(
                        taskId,
                        executionTraceId,
                        () -> helper.callLlmStructured(
                                systemPrompt,
                                userContent,
                                modelCode,
                                taskId,
                                userId,
                                null,
                                BIZ_TASK_TYPE,
                                "stage=image_prompt,item=" + sb.getId(),
                                raw -> StrUtil.isNotBlank(parseLlmOutput(raw)),
                                executionTraceId,
                                null,
                                helper.businessFunctionForAgent(agentCode)),
                        TextTaskExecutionRejectedException::new);
                if (StrUtil.isBlank(llmRaw)) {
                    throw new ServiceException(Messages.get(
                            "error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.7"));
                }
                totalOutputChars += StrUtil.length(llmRaw);

                String prompt = parseLlmOutput(llmRaw);
                if (StrUtil.isBlank(prompt)) {
                    throw new ServiceException(Messages.get(
                            "error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.8"));
                }
                prompt = sanitizeOutputImageReferences(prompt, referenceAssetNames, taskId, sb.getId());
                String gridType = parseGridType(llmRaw);

                if (!isCurrentExecutionCycle(taskId, executionTraceId)) {
                    throw new TextTaskExecutionRejectedException();
                }

                LambdaUpdateWrapper<RightHandStoryboard> upd = Wrappers.lambdaUpdate();
                upd.eq(RightHandStoryboard::getId, sb.getId());
                upd.eq(RightHandStoryboard::getProjectId, projectId);
                upd.eq(RightHandStoryboard::getEpisodeId, episodeId);
                upd.eq(RightHandStoryboard::getUserId, userId);
                upd.eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL);
                upd.set(RightHandStoryboard::getImagePrompt, prompt);
                upd.set(RightHandStoryboard::getImagePromptReferences, null);
                upd.set(RightHandStoryboard::getImagePromptRaw, StrUtil.sub(llmRaw, 0, 65535));
                upd.set(RightHandStoryboard::getGridType, gridType);
                upd.set(RightHandStoryboard::getUpdateTime, DateUtils.getNowDate());
                upd.set(RightHandStoryboard::getUpdateBy, String.valueOf(userId));
                boolean updated = Boolean.TRUE.equals(transactionTemplate.execute(status -> {
                    extractBillingService.assertTextTaskBusinessCommit(taskId, userId, executionTraceId);
                    return storyboardService.update(upd);
                }));
                if (!updated) {
                    log.error(Messages.get(
                            "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.10",
                            taskId,
                            sb.getId(),
                            userId));
                    throw new ServiceException(Messages.get(
                            "error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.9"));
                }

                successCount++;
                Map<String, Object> ok = new LinkedHashMap<>();
                ok.put("storyboardId", sb.getId());
                ok.put("promptLength", StrUtil.length(prompt));
                ok.put("imagePrompt", prompt);
                ok.put("gridType", gridType);
                successItems.add(ok);

                int progress = 10 + (i + 1) * 88 / total;
                sseManager.sendStepProgress(
                        taskId,
                        "generating",
                        progress,
                        "success",
                        Messages.get(
                                "error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.17",
                                i + 1),
                        i + 1,
                        total);
            } catch (TextTaskExecutionRejectedException e) {
                throw e;
            } catch (Exception e) {
                failCount++;
                String errMsg = StrUtil.sub(StrUtil.nullToEmpty(e.getMessage()), 0, 500);
                if (StrUtil.isBlank(firstFailureMessage)) {
                    firstFailureMessage = errMsg;
                }
                log.error(
                        Messages.get(
                                "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.11",
                                taskId,
                                sb.getId(),
                                errMsg),
                        e);
                Map<String, Object> bad = new LinkedHashMap<>();
                bad.put("storyboardId", sb.getId());
                bad.put(
                        "errorMessage",
                        TaskErrorPresentation.toUserMessage(
                                modelCode,
                                errMsg,
                                Messages.get(
                                        "error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.18")));
                failedItems.add(bad);

                int progress = 10 + (i + 1) * 88 / total;
                sseManager.sendStepProgress(
                        taskId,
                        "generating",
                        progress,
                        "failed",
                        Messages.get(
                                "error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.19",
                                i + 1),
                        i + 1,
                        total);
                if (BillingBalanceErrors.isPreholdNotEnough(e)) {
                    break;
                }
            }
        }

        try {
            Map<String, Object> usageData = extractBillingService.aggregateTokenUsage(taskId);
            if (!Objects.equals(Boolean.TRUE, usageData.get("aggregation_complete"))) {
                log.warn(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.12", taskId));
            } else if (hasBillableUsage(usageData)) {
                extractBillingService.settleBilling(taskId, userId, usageData, executionTraceId);
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.13",
                        taskId,
                        successCount,
                        skipCount,
                        failCount,
                        totalInputChars,
                        totalOutputChars));
            } else {
                extractBillingService.refundBilling(taskId, userId, executionTraceId);
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.14", taskId));
            }
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.15", taskId),
                    e);
        }

        try {
            projectLockGuard.releaseIfMatch(buildLockKey(task.getProjectId(), task.getEpisodeId()), projectLockToken);
        } catch (Exception ignore) {
        }

        if (failCount == total && total > 0) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.16",
                    taskId,
                    firstFailureMessage));
            throw TaskErrorPresentation.toServiceException(
                    firstFailureMessage,
                    Messages.get("error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.20"));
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

    @Override
    public AssetExtractTaskVO resumeImagePrompt(Long taskId, Long userId) {
        ImagePromptResumePlan preparedResume = prepareImagePromptResumePlan(taskId, userId);
        RightHandExtractTask task = preparedResume.task();
        if (Objects.isNull(task) || !DEL_FLAG_NORMAL.equals(task.getDelFlag())) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_task_access.1"));
        }
        if (!Objects.equals(userId, task.getUserId())) {
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.17",
                    taskId,
                    task.getUserId(),
                    userId));
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_task_access.1"));
        }
        if (!TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH.equals(task.getTaskType())) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.18"));
        }
        if (!TASK_STATUS_PARTIAL_FAILED.equals(task.getStatus())
                && !TASK_STATUS_FAILED.equals(task.getStatus())
                && !TASK_STATUS_CANCELLED.equals(task.getStatus())) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.19"));
        }
        boolean refundedTerminal = (TASK_STATUS_PARTIAL_FAILED.equals(task.getStatus())
                        || TASK_STATUS_CANCELLED.equals(task.getStatus())
                        || TASK_STATUS_FAILED.equals(task.getStatus()))
                && BILLING_STATUS_REFUNDED.equals(task.getBillingStatus());
        if (!BILLING_STATUS_SUCCESS.equals(task.getBillingStatus()) && !refundedTerminal) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.18",
                    taskId,
                    task.getBillingStatus()));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.extract_billing_service_impl.1"));
        }
        if (Objects.nonNull(task.getCreateTime())) {
            long ageHours = (System.currentTimeMillis() - task.getCreateTime().getTime()) / 3600_000L;
            if (ageHours > RESUME_WINDOW_HOURS) {
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.20"));
            }
        }

        String resumeLockKey = "storyboard:image_prompt:resume:lock:" + taskId;
        String resumeLockToken = IdUtil.fastSimpleUUID();
        Boolean resumeLocked = redisCache
                .redisTemplate
                .opsForValue()
                .setIfAbsent(resumeLockKey, resumeLockToken, 30L * 60L, TimeUnit.SECONDS);
        String originalStatus = task.getStatus();
        if (resumeLocked == null || !resumeLocked) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.8"));
        }

        try {
            String projectLockKey = buildLockKey(task.getProjectId(), task.getEpisodeId());
            ProjectGenerateLockGuard.AcquireResult resumeProjectLockResult = projectLockGuard.tryAcquireWithStaleClean(
                    projectLockKey,
                    30L * 60L,
                    TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH,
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
            String modelCode = StrUtil.blankToDefault(
                    String.valueOf(input.getOrDefault("modelCode", task.getModelCode())), task.getModelCode());
            String resumeAgentCode = StrUtil.blankToDefault(
                    String.valueOf(input.getOrDefault("agentCode", DEFAULT_AGENT_CODE)), DEFAULT_AGENT_CODE);
            String aspectRatio = StrUtil.blankToDefault(
                    String.valueOf(input.getOrDefault("aspectRatio", DEFAULT_ASPECT_RATIO)), DEFAULT_ASPECT_RATIO);
            String videoStyleType = StrUtil.nullToEmpty(String.valueOf(input.getOrDefault("videoStyleType", "")));
            String videoStyleValue = StrUtil.nullToEmpty(String.valueOf(input.getOrDefault("videoStyleValue", "")));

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
            List<RightHandStoryboard> remaining = storyboardService
                    .list(Wrappers.<RightHandStoryboard>lambdaQuery()
                            .select(
                                    RightHandStoryboard::getId, RightHandStoryboard::getScriptParams,
                                    RightHandStoryboard::getTitle, RightHandStoryboard::getSortOrder,
                                    RightHandStoryboard::getImagePrompt, RightHandStoryboard::getDelFlag)
                            .in(RightHandStoryboard::getId, originalIds)
                            .eq(RightHandStoryboard::getProjectId, task.getProjectId())
                            .eq(RightHandStoryboard::getEpisodeId, task.getEpisodeId())
                            .eq(RightHandStoryboard::getUserId, userId)
                            .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL)
                            .orderByAsc(RightHandStoryboard::getSortOrder))
                    .stream()
                    .filter(s -> StrUtil.isBlank(s.getImagePrompt()))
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

            AiModelConfigVo modelConfig = aiModelConfigService.selectForBusiness(
                    modelCode, helper.businessFunctionForAgent(resumeAgentCode), null);
            if (Objects.isNull(modelConfig)) {
                projectLockGuard.releaseIfMatch(projectLockKey, resumeProjectLockResult.getToken());
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.model.canvas_model_library_service.2"));
            }
            long usageStartMediaTaskId = extractBillingService.findLatestBillingMediaTaskId(taskId);
            BigDecimal totalRetryFrozen = BigDecimal.ZERO;
            List<Map<String, Object>> itemSnapshots = new ArrayList<>(remaining.size());
            String systemPrompt = helper.loadPromptByName(resumeAgentCode);
            List<String> referenceAssetNames = loadReferenceableAssetNames(task.getProjectId(), userId);
            try {
                validateReferencedAssetsExist(remaining, referenceAssetNames);
            } catch (ServiceException ve) {
                projectLockGuard.releaseIfMatch(projectLockKey, resumeProjectLockResult.getToken());
                throw ve;
            }
            for (RightHandStoryboard sb : remaining) {
                int inputChars = estimateInputChars(
                        sb,
                        resumeAgentCode,
                        aspectRatio,
                        videoStyleType,
                        videoStyleValue,
                        referenceAssetNames,
                        systemPrompt,
                        modelCode);
                int outputCharsEstimate = ESTIMATED_OUTPUT_CHARS;
                Map<String, Object> params = new HashMap<>();
                params.put("inputChars", inputChars);
                params.put("inputTokens", BillingConstants.charsToTokens(inputChars));
                params.put("outputTokens", BillingConstants.charsToTokens(outputCharsEstimate));
                params.put("estimatedOutputChars", outputCharsEstimate);
                params.put("totalChars", inputChars + outputCharsEstimate);
                helper.applyLlmBillingLimits(params, 1);
                BillingInput billingInput = new BillingInput("TEXT", params);
                BillingCalcResult calc = billingAmountCalculator.calculatePreHoldAmount(modelConfig, billingInput);
                if (calc != null && calc.isMatched() && calc.getAmount() != null) {
                    totalRetryFrozen = totalRetryFrozen.add(calc.getAmount());
                }
                Map<String, Object> snap = new LinkedHashMap<>();
                snap.put("storyboardId", sb.getId());
                snap.put("inputChars", inputChars);
                snap.put("estimatedAmount", calc != null ? calc.getAmount() : null);
                if (calc != null && calc.getSnapshot() != null) {
                    snap.put("snapshot", calc.getSnapshot());
                }
                itemSnapshots.add(snap);
            }
            String billingSnapshotJson = null;
            try {
                Map<String, Object> billingSnap = new LinkedHashMap<>();
                billingSnap.put("batchType", TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH);
                billingSnap.put("usageStartMediaTaskId", usageStartMediaTaskId);
                billingSnap.put("items", itemSnapshots);
                billingSnapshotJson = OBJECT_MAPPER.writeValueAsString(billingSnap);
            } catch (Exception e) {
                log.warn(
                        Messages.get(
                                "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.19",
                                taskId),
                        e);
            }

            input.put(
                    "storyboardIds",
                    remaining.stream().map(RightHandStoryboard::getId).collect(Collectors.toList()));
            input.put("overwrite", Boolean.TRUE);
            input.put("projectLockToken", resumeProjectLockResult.getToken());
            input.put("referenceAssetNames", referenceAssetNames);
            String resumedSnapshotJson;
            try {
                resumedSnapshotJson = OBJECT_MAPPER.writeValueAsString(input);
            } catch (Exception e) {
                projectLockGuard.releaseIfMatch(projectLockKey, resumeProjectLockResult.getToken());
                log.error(
                        Messages.get(
                                "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.20",
                                taskId),
                        e);
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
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
                                new ResumeTaskMutation(true, null, true, resumedSnapshotJson, false, null),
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
                            rollbackImagePromptResumeSubmission(taskId, userId, billingContext);
                        }
                        throw submitEx;
                    }
                });
            } catch (RuntimeException submitEx) {
                projectLockGuard.releaseIfMatch(projectLockKey, resumeProjectLockResult.getToken());
                log.error(
                        Messages.get(
                                "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.21",
                                taskId),
                        submitEx);
                throw (submitEx instanceof ServiceException)
                        ? submitEx
                        : new ServiceException(Messages.get(
                                "error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.11"));
            }

            log.info(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.22",
                    taskId,
                    remaining.size(),
                    totalRetryFrozen));
            return AssetExtractTaskVO.builder()
                    .taskId(taskId)
                    .status(TASK_STATUS_PENDING)
                    .totalShots(remaining.size())
                    .build();
        } catch (RuntimeException e) {
            log.error(
                    Messages.get(
                            "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.23",
                            taskId,
                            userId),
                    e);
            if (e instanceof ServiceException) {
                throw e;
            }
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.11"));
        } finally {
            projectLockGuard.releaseIfMatch(resumeLockKey, resumeLockToken);
        }
    }

    private AssetExtractTaskVO retryChainAfterPromptsReady(RightHandExtractTask task) {
        if (!hasChainNext(task.getInputSnapshot())
                || (hasChainChildTaskId(task.getResultData()) && !isChainFailedResult(task.getResultData()))) {
            return null;
        }
        ChainTriggerResult chain = storyboardStepChainService.onPromptBatchTerminal(
                task.getId(), TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH, TASK_STATUS_SUCCEEDED);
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
                "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.24",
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
                    "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.25", e.getMessage()));
            return false;
        }
    }

    private boolean isChainFailedResult(String resultData) {
        Map<String, Object> result = parseResultMap(resultData);
        Object val = result.get("chainFailed");
        return Boolean.TRUE.equals(val) || "true".equalsIgnoreCase(String.valueOf(val));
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
                    "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.26", e.getMessage()));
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

    private void rollbackImagePromptResumeSubmission(Long taskId, Long userId, ResumeBillingContext billingContext) {
        if (!extractBillingService.requestResumeBillingRollback(taskId, userId, billingContext)) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.27", taskId));
            return;
        }
        taskQueueService.releaseSlots(taskId, billingContext.resumeTraceId());
        try {
            extractBillingService.rollbackResumeBilling(taskId, userId, billingContext);
        } catch (Exception rollbackEx) {
            log.error(
                    Messages.get(
                            "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.28", taskId),
                    rollbackEx);
        }
        taskQueueService.clearCancelRequested(taskId, billingContext.resumeTraceId());
        assetExtractService.clearCancelFlag(taskId, billingContext.resumeTraceId());
    }

    private String buildLockKey(Long projectId, Long episodeId) {
        return "storyboard:image_prompt:lock:" + projectId + ":" + episodeId;
    }

    private List<RightHandStoryboard> loadTargetStoryboards(
            Long projectId, Long episodeId, Long userId, List<Long> uniqueStoryboardIds) {
        if (CollectionUtil.isEmpty(uniqueStoryboardIds)) {
            return new ArrayList<>();
        }
        List<RightHandStoryboard> matched = storyboardService.list(Wrappers.<RightHandStoryboard>lambdaQuery()
                .select(
                        RightHandStoryboard::getId,
                        RightHandStoryboard::getProjectId,
                        RightHandStoryboard::getEpisodeId,
                        RightHandStoryboard::getUserId,
                        RightHandStoryboard::getSortOrder,
                        RightHandStoryboard::getTitle,
                        RightHandStoryboard::getStoryScript,
                        RightHandStoryboard::getScriptParams,
                        RightHandStoryboard::getImagePrompt,
                        RightHandStoryboard::getDelFlag)
                .in(RightHandStoryboard::getId, uniqueStoryboardIds)
                .eq(RightHandStoryboard::getProjectId, projectId)
                .eq(RightHandStoryboard::getEpisodeId, episodeId)
                .eq(RightHandStoryboard::getUserId, userId)
                .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL)
                .orderByAsc(RightHandStoryboard::getSortOrder));
        if (matched.size() != uniqueStoryboardIds.size()) {
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.29",
                    uniqueStoryboardIds.size(),
                    matched.size(),
                    projectId,
                    episodeId,
                    userId));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.12"));
        }
        boolean hasEmptyScript = matched.stream().anyMatch(s -> StrUtil.isBlank(s.getScriptParams()));
        if (hasEmptyScript) {
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.30",
                    projectId,
                    episodeId,
                    userId));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.storyboard_image_prompt_service_impl.13"));
        }
        return matched;
    }

    private int estimateInputChars(
            RightHandStoryboard sb,
            String agentCode,
            String aspectRatio,
            String videoStyleType,
            String videoStyleValue,
            List<String> referenceAssetNames,
            String systemPrompt,
            String modelCode) {
        String input = AGENT_CODE_GRID_PAINTER.equals(agentCode)
                ? buildLlmInputGrid(sb, aspectRatio, videoStyleType, videoStyleValue, referenceAssetNames)
                : buildLlmInput(sb, aspectRatio, videoStyleType, videoStyleValue, referenceAssetNames);
        return helper.estimateLlmInputChars(systemPrompt, input, modelCode);
    }

    private List<String> loadReferenceableAssetNames(Long projectId, Long userId) {
        if (Objects.isNull(projectId) || Objects.isNull(userId)) {
            return new ArrayList<>();
        }
        List<RightHandRolePropSceneFormImage> imgs =
                rpsFormImageService.list(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                        .select(
                                RightHandRolePropSceneFormImage::getName,
                                RightHandRolePropSceneFormImage::getImageUrl,
                                RightHandRolePropSceneFormImage::getSortOrder)
                        .eq(RightHandRolePropSceneFormImage::getProjectId, projectId)
                        .eq(RightHandRolePropSceneFormImage::getUserId, userId)
                        .eq(RightHandRolePropSceneFormImage::getIsUse, IS_USE_YES)
                        .eq(RightHandRolePropSceneFormImage::getIsSplitSource, IS_SPLIT_SOURCE_NO)
                        .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL)
                        .orderByAsc(RightHandRolePropSceneFormImage::getSortOrder));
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

    private void validateReferencedAssetsExist(List<RightHandStoryboard> targetList, List<String> referenceAssetNames) {
        Set<String> whitelist = new HashSet<>();
        if (CollectionUtil.isNotEmpty(referenceAssetNames)) {
            for (String nm : referenceAssetNames) {
                if (StrUtil.isNotBlank(nm)) {
                    whitelist.add(normalizeAssetRefName(nm));
                }
            }
        }

        Set<String> invalidShotLabels = new LinkedHashSet<>();
        for (RightHandStoryboard sb : targetList) {
            Map<String, Object> shot = parseScriptParams(sb.getScriptParams());
            Object refInfo = shot.get("引用信息");
            String refText = (refInfo == null) ? "" : String.valueOf(refInfo);
            if (StrUtil.isBlank(refText)) {
                continue;
            }

            boolean shotInvalid = false;
            Matcher matcher = REFERENCE_NAME_PATTERN.matcher(refText);
            while (matcher.find()) {
                String bracket = StrUtil.trim(matcher.group(1));
                if (StrUtil.isBlank(bracket)) {
                    continue;
                }
                if (isReferencePlaceholder(bracket)) {
                    continue;
                }
                if (hitsReferenceWhitelist(bracket, whitelist)) {
                    continue;
                }
                for (String token : REFERENCE_NAME_SPLIT_PATTERN.split(bracket)) {
                    String name = StrUtil.trim(token);
                    if (StrUtil.isBlank(name) || isReferencePlaceholder(name)) {
                        continue;
                    }
                    if (!hitsReferenceWhitelist(name, whitelist)) {
                        shotInvalid = true;
                        break;
                    }
                }
                if (shotInvalid) {
                    break;
                }
            }
            if (shotInvalid) {
                invalidShotLabels.add(resolveShotLabel(sb, shot));
            }
        }

        if (invalidShotLabels.isEmpty()) {
            return;
        }

        List<String> labelList = new ArrayList<>(invalidShotLabels);
        log.warn(Messages.get(
                "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.31", labelList));
    }

    private void sanitizeReferenceInfoInPlace(Map<String, Object> shot, List<String> referenceAssetNames) {
        if (Objects.isNull(shot)) {
            return;
        }
        Object ref = shot.get("引用信息");
        if (Objects.isNull(ref)) {
            return;
        }
        String refText = String.valueOf(ref);
        if (StrUtil.isBlank(refText)) {
            return;
        }
        ReferenceAssetSanitizer.Result result = ReferenceAssetSanitizer.sanitize(
                refText, augmentReferenceWhitelistForMedia(refText, referenceAssetNames));
        if (!result.hasRemoval()) {
            return;
        }
        log.warn(Messages.get(
                "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.32", result.getRemoved()));
        if (StrUtil.isNotBlank(result.getText())) {
            shot.put("引用信息", result.getText());
        } else {
            shot.remove("引用信息");
        }
    }

    private List<String> augmentReferenceWhitelistForMedia(String refText, List<String> referenceAssetNames) {
        List<String> result = new ArrayList<>();
        if (CollectionUtil.isNotEmpty(referenceAssetNames)) {
            result.addAll(referenceAssetNames);
        }
        appendBracketNamesInSection(refText, result, "视频");
        appendBracketNamesInSection(refText, result, "音频");
        return result;
    }

    private void appendBracketNamesInSection(String text, List<String> target, String sectionName) {
        if (StrUtil.isBlank(text) || target == null || StrUtil.isBlank(sectionName)) {
            return;
        }
        int start = text.indexOf(sectionName + "：");
        int labelLength = 1;
        if (start < 0) {
            start = text.indexOf(sectionName + ":");
        }
        if (start < 0) {
            return;
        }
        int sectionStart = start + sectionName.length() + labelLength;
        int sectionEnd = text.length();
        for (String label : List.of("场景", "角色", "道具", "视频", "音频")) {
            if (Objects.equals(label, sectionName)) {
                continue;
            }
            int fullIdx = text.indexOf(label + "：", sectionStart);
            int halfIdx = text.indexOf(label + ":", sectionStart);
            int idx = fullIdx >= 0 && halfIdx >= 0 ? Math.min(fullIdx, halfIdx) : Math.max(fullIdx, halfIdx);
            if (idx >= 0) {
                sectionEnd = Math.min(sectionEnd, idx);
            }
        }
        String section = text.substring(sectionStart, sectionEnd);
        int pos = 0;
        while (pos < section.length()) {
            int left = section.indexOf('[', pos);
            if (left < 0) {
                break;
            }
            int right = section.indexOf(']', left + 1);
            if (right < 0) {
                break;
            }
            String name = StrUtil.trim(section.substring(left + 1, right));
            if (StrUtil.isNotBlank(name)) {
                target.add(name);
            }
            pos = right + 1;
        }
    }

    private static String normalizeAssetRefName(String s) {
        if (s == null) {
            return "";
        }
        String t = StrUtil.trim(s);
        return t.replace('-', '_').replace('－', '_').replace('‐', '_').replace('–', '_');
    }

    private static boolean hitsReferenceWhitelist(String name, Set<String> whitelist) {
        for (String key : StoryboardImageReferenceResolver.candidateLookupKeys(name)) {
            if (whitelist.contains(key)) {
                return true;
            }
        }
        return false;
    }

    private boolean isReferencePlaceholder(String token) {
        if (StrUtil.isBlank(token)) {
            return true;
        }
        return REFERENCE_PLACEHOLDER_TOKENS.contains(StrUtil.trim(token).toLowerCase());
    }

    private String sanitizeOutputImageReferences(
            String prompt, List<String> referenceAssetNames, Long taskId, Long storyboardId) {
        if (StrUtil.isBlank(prompt)) {
            return prompt;
        }
        Map<String, String> canonicalByKey = new LinkedHashMap<>();
        for (String nm : referenceAssetNames) {
            if (StrUtil.isNotBlank(nm)) {
                canonicalByKey.putIfAbsent(
                        StoryboardImageReferenceResolver.normalizeAssetRefName(nm), StrUtil.trim(nm));
            }
        }
        List<String> rewritten = new ArrayList<>();
        List<String> unwrapped = new ArrayList<>();
        Matcher m = IMAGE_REF_PATTERN.matcher(prompt);
        StringBuffer buf = new StringBuffer();
        while (m.find()) {
            String rawName = StrUtil.trimToEmpty(m.group(2));
            String canonical = null;
            for (String key : StoryboardImageReferenceResolver.candidateLookupKeys(rawName)) {
                canonical = canonicalByKey.get(key);
                if (canonical != null) {
                    break;
                }
            }
            if (canonical == null) {
                unwrapped.add(rawName);
                m.appendReplacement(buf, Matcher.quoteReplacement(rawName));
            } else if (!canonical.equals(rawName)) {
                rewritten.add(rawName + "→" + canonical);
                m.appendReplacement(buf, Matcher.quoteReplacement("@图片" + m.group(1) + "[" + canonical + "]"));
            } else {
                m.appendReplacement(buf, Matcher.quoteReplacement(m.group()));
            }
        }
        m.appendTail(buf);
        if (!rewritten.isEmpty() || !unwrapped.isEmpty()) {
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.33",
                    taskId,
                    storyboardId,
                    rewritten,
                    unwrapped));
        }
        return buf.toString();
    }

    private String resolveShotLabel(RightHandStoryboard sb, Map<String, Object> shot) {
        Object shotNo = shot.get("镜号");
        if (Objects.nonNull(shotNo) && StrUtil.isNotBlank(String.valueOf(shotNo))) {
            return StrUtil.trim(String.valueOf(shotNo));
        }
        if (Objects.nonNull(sb.getSortOrder())) {
            return String.format("%03d", sb.getSortOrder());
        }
        if (StrUtil.isNotBlank(sb.getTitle())) {
            return StrUtil.trim(sb.getTitle());
        }
        return String.valueOf(sb.getId());
    }

    @SuppressWarnings("unchecked")
    private List<String> toStringList(Object raw) {
        List<String> result = new ArrayList<>();
        if (raw instanceof List<?> list) {
            for (Object o : list) {
                if (Objects.isNull(o)) {
                    continue;
                }
                String s = StrUtil.trim(String.valueOf(o));
                if (StrUtil.isNotBlank(s)) {
                    result.add(s);
                }
            }
        }
        return result;
    }

    private String buildLlmInput(
            RightHandStoryboard sb,
            String aspectRatio,
            String videoStyleType,
            String videoStyleValue,
            List<String> referenceAssetNames) {
        StringBuilder out = new StringBuilder(2048);

        out.append("【全局风格】\n");
        if (StrUtil.isNotBlank(videoStyleType) && StrUtil.isNotBlank(videoStyleValue)) {
            out.append(videoStyleType).append(": ").append(videoStyleValue).append('\n');
        } else if (StrUtil.isNotBlank(videoStyleType)) {
            out.append(videoStyleType).append('\n');
        } else if (StrUtil.isNotBlank(videoStyleValue)) {
            out.append(videoStyleValue).append('\n');
        } else {
            out.append("默认动漫风格\n");
        }
        out.append('\n');

        out.append("【画面比例】\n")
                .append(StrUtil.blankToDefault(aspectRatio, DEFAULT_ASPECT_RATIO))
                .append('\n')
                .append('\n');

        out.append("【可引用参考图清单】\n");
        if (CollectionUtil.isNotEmpty(referenceAssetNames)) {
            out.append("（@图片N[名称] 的名称只能从下列精确选取，禁止杜撰、改写、加空格或自行拼接；清单之外的一律不得输出 @图片N 占位）\n");
            for (String nm : referenceAssetNames) {
                out.append("- ").append(nm).append('\n');
            }
        } else {
            out.append("（本剧集暂无可引用参考图，请勿输出任何 @图片N[] 占位，仅用纯文字描述画面）\n");
        }
        out.append('\n');

        out.append("【分镜脚本】\n");
        Map<String, Object> shot = parseScriptParams(sb.getScriptParams());
        sanitizeReferenceInfoInPlace(shot, referenceAssetNames);
        appendIfNotBlank(out, shot, "镜号");
        appendIfNotBlank(out, shot, "场次序号");
        appendIfNotBlank(out, shot, "剧本内容");
        appendIfNotBlank(out, shot, "画面描述");
        appendIfNotBlank(out, shot, "台词");
        appendIfNotBlank(out, shot, "动作状态");
        appendIfNotBlank(out, shot, "叙事功能");
        appendIfNotBlank(out, shot, "时间坐标");
        appendIfNotBlank(out, shot, "年代坐标");
        appendIfNotBlank(out, shot, "日期坐标");
        appendIfNotBlank(out, shot, "气候天象");
        appendIfNotBlank(out, shot, "引用信息");
        appendIfNotBlank(out, shot, "景别");
        appendIfNotBlank(out, shot, "拍摄角度");
        appendIfNotBlank(out, shot, "镜头焦距");
        appendIfNotBlank(out, shot, "镜头运动");
        appendIfNotBlank(out, shot, "构图");
        appendIfNotBlank(out, shot, "画面氛围");
        appendIfNotBlank(out, shot, "色彩倾向");
        appendIfNotBlank(out, shot, "光线");
        appendIfNotBlank(out, shot, "曝光虚化");
        appendIfNotBlank(out, shot, "音效");

        return out.toString();
    }

    private String buildLlmInputGrid(
            RightHandStoryboard sb,
            String aspectRatio,
            String videoStyleType,
            String videoStyleValue,
            List<String> referenceAssetNames) {
        StringBuilder out = new StringBuilder(2048);

        out.append("【全局风格】\n");
        if (StrUtil.isNotBlank(videoStyleType) && StrUtil.isNotBlank(videoStyleValue)) {
            out.append(videoStyleType).append(": ").append(videoStyleValue).append('\n');
        } else if (StrUtil.isNotBlank(videoStyleType)) {
            out.append(videoStyleType).append('\n');
        } else if (StrUtil.isNotBlank(videoStyleValue)) {
            out.append(videoStyleValue).append('\n');
        } else {
            out.append("默认动漫风格\n");
        }
        out.append('\n');

        out.append("【画面比例】\n")
                .append(StrUtil.blankToDefault(aspectRatio, DEFAULT_ASPECT_RATIO))
                .append('\n')
                .append('\n');

        out.append("【可引用参考图清单】\n");
        if (CollectionUtil.isNotEmpty(referenceAssetNames)) {
            out.append("（@图片N[名称] 的名称只能从下列精确选取，禁止杜撰、改写、加空格或自行拼接；清单之外的一律不得输出 @图片N 占位）\n");
            for (String nm : referenceAssetNames) {
                out.append("- ").append(nm).append('\n');
            }
        } else {
            out.append("（本剧集暂无可引用参考图，请勿输出任何 @图片N[] 占位，仅用纯文字描述画面）\n");
        }
        out.append('\n');

        out.append("【分镜脚本（镜头组）】\n");
        Map<String, Object> group = parseScriptParams(sb.getScriptParams());
        sanitizeReferenceInfoInPlace(group, referenceAssetNames);
        appendIfNotBlank(out, group, "镜头组");
        appendIfNotBlank(out, group, "场次序号");
        appendIfNotBlank(out, group, "剧本内容");
        appendIfNotBlank(out, group, "画面说明");
        appendIfNotBlank(out, group, "台词");
        appendIfNotBlank(out, group, "时空环境");
        appendIfNotBlank(out, group, "引用信息");
        appendIfNotBlank(out, group, "镜头模式");
        appendIfNotBlank(out, group, "运镜等级");
        appendIfNotBlank(out, group, "时长估算");
        appendIfNotBlank(out, group, "镜头脚本");

        return out.toString();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseScriptParams(String scriptParams) {
        if (StrUtil.isBlank(scriptParams)) {
            return new LinkedHashMap<>();
        }
        try {
            return OBJECT_MAPPER.readValue(scriptParams, Map.class);
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.34", e.getMessage()));
            return new LinkedHashMap<>();
        }
    }

    private void appendIfNotBlank(StringBuilder out, Map<String, Object> shot, String key) {
        Object v = shot.get(key);
        String s = (v == null) ? "" : String.valueOf(v);
        if (StrUtil.isNotBlank(s)) {
            out.append(key).append('：').append(s).append('\n');
        }
    }

    private String parseLlmOutput(String llmRaw) {
        JsonNode node = parseLlmJsonNode(llmRaw, true);
        JsonNode promptNode = firstTextNode(node, "prompt", "imagePrompt", "image_prompt", "promptText", "prompt_text");
        if (promptNode != null) {
            return beautifyPromptKeyLineBreaks(promptNode.asText(""));
        }
        log.error(Messages.get(
                "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.35",
                StrUtil.length(llmRaw)));
        return "";
    }

    private String parseGridType(String llmRaw) {
        JsonNode node = parseLlmJsonNode(llmRaw, false);
        JsonNode gridNode = firstTextNode(node, "grid_type", "gridType");
        if (gridNode != null) {
            String gridType = StrUtil.trimToNull(gridNode.asText(""));
            return StrUtil.sub(gridType, 0, 20);
        }
        return null;
    }

    private JsonNode parseLlmJsonNode(String llmRaw, boolean logParseError) {
        String text = stripMarkdownFence(StrUtil.trimToEmpty(llmRaw));
        if (StrUtil.isBlank(text)) {
            return null;
        }
        List<String> candidates = new ArrayList<>();
        candidates.add(text);
        String jsonCandidate = extractFirstJsonBlock(text);
        if (StrUtil.isNotBlank(jsonCandidate) && !Objects.equals(jsonCandidate, text)) {
            candidates.add(jsonCandidate);
        }
        Exception lastError = null;
        for (String candidate : candidates) {
            try {
                return OBJECT_MAPPER.readTree(candidate);
            } catch (Exception parseException) {
                lastError = parseException;
            }
        }
        if (logParseError) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.36",
                    StrUtil.sub(text, 0, 200),
                    Objects.nonNull(lastError) ? lastError.getMessage() : null));
        }
        return null;
    }

    private String stripMarkdownFence(String text) {
        String stripped = StrUtil.trimToEmpty(text);
        if (!stripped.startsWith("```")) {
            return stripped;
        }
        int firstNewLine = stripped.indexOf('\n');
        int lastFence = stripped.lastIndexOf("```");
        if (firstNewLine > 0 && lastFence > firstNewLine) {
            return stripped.substring(firstNewLine + 1, lastFence).trim();
        }
        return stripped;
    }

    private String extractFirstJsonBlock(String text) {
        int arrayStart = text.indexOf('[');
        int objectStart = text.indexOf('{');
        int start = minExistingIndex(arrayStart, objectStart);
        if (start < 0) {
            return "";
        }
        char rootOpen = text.charAt(start);
        char rootClose = rootOpen == '[' ? ']' : '}';
        int depth = 0;
        boolean inString = false;
        boolean escaped = false;
        for (int index = start; index < text.length(); index++) {
            char current = text.charAt(index);
            if (inString) {
                if (escaped) {
                    escaped = false;
                } else if (current == '\\') {
                    escaped = true;
                } else if (current == '"') {
                    inString = false;
                }
                continue;
            }
            if (current == '"') {
                inString = true;
            } else if (current == rootOpen) {
                depth++;
            } else if (current == rootClose) {
                depth--;
                if (depth == 0) {
                    return text.substring(start, index + 1).trim();
                }
            }
        }
        return "";
    }

    private int minExistingIndex(int first, int second) {
        if (first < 0) {
            return second;
        }
        if (second < 0) {
            return first;
        }
        return Math.min(first, second);
    }

    private JsonNode firstTextNode(JsonNode root, String... fieldNames) {
        if (Objects.isNull(root)) {
            return null;
        }
        JsonNode item = root;
        if (root.isArray()) {
            if (root.size() == 0) {
                return null;
            }
            item = root.get(0);
        }
        if (!item.isObject()) {
            return null;
        }
        for (String fieldName : fieldNames) {
            JsonNode value = item.path(fieldName);
            if (value.isTextual() && StrUtil.isNotBlank(value.asText())) {
                return value;
            }
        }
        return null;
    }

    private String beautifyPromptKeyLineBreaks(String prompt) {
        if (StrUtil.isBlank(prompt)) {
            return prompt;
        }
        String result = prompt;
        for (String key : PROMPT_KEYS_FOR_NEWLINE) {
            String marker = key + "：";
            int idx = result.indexOf(marker);
            if (idx <= 0) {
                continue;
            }
            if (result.charAt(idx - 1) == '\n') {
                continue;
            }
            result = result.substring(0, idx) + "\n" + result.substring(idx);
        }
        return result;
    }

    private void sendMqMessage(Long taskId, Long projectId, Long episodeId, Long userId, String modelCode) {
        boolean enqueued = dualModeTaskDispatcher.dispatch(
                taskId,
                projectId,
                episodeId,
                userId,
                modelCode,
                TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH,
                () -> batchTaskLocalOrchestrator.run(
                        taskId,
                        userId,
                        LOCAL_SPEC,
                        () -> doStoryboardImagePromptBatch(
                                taskId, userId, taskQueueService.currentLocalDispatchToken(taskId)),
                        () -> assetExtractService.releaseBatchFormLocks(
                                taskId,
                                TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH,
                                taskQueueService.currentLocalDispatchToken(taskId))));
        if (!enqueued) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.37", taskId));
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
                TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH,
                () -> batchTaskLocalOrchestrator.run(
                        taskId,
                        userId,
                        LOCAL_SPEC,
                        () -> doStoryboardImagePromptBatch(
                                taskId, userId, taskQueueService.currentLocalDispatchToken(taskId)),
                        () -> assetExtractService.releaseBatchFormLocks(
                                taskId,
                                TASK_TYPE_STORYBOARD_IMAGE_PROMPT_BATCH,
                                taskQueueService.currentLocalDispatchToken(taskId))),
                dispatchMode,
                dispatchToken);
        if (!enqueued) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.storyboard_image_prompt_service_impl.38", taskId));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
        }
    }
}
