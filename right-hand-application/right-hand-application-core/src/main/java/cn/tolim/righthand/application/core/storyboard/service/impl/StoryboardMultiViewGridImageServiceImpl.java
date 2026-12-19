package cn.tolim.righthand.application.core.storyboard.service.impl;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.agent.AgentDefaultParamsApplier;
import cn.tolim.righthand.application.core.agent.AgentModelDefault;
import cn.tolim.righthand.application.core.agent.IRightHandAgentService;
import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaTaskResponse;
import cn.tolim.righthand.application.core.media.service.IMediaGenerationService;
import cn.tolim.righthand.application.core.media.service.MediaBillingQuoteService;
import cn.tolim.righthand.application.core.media.util.ModelCapabilityResolver;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelFuncConfigService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskService;
import cn.tolim.righthand.application.core.platform.service.IRightHandGenRecordService;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardService;
import cn.tolim.righthand.application.core.rps.helper.AssetExtractHelper;
import cn.tolim.righthand.application.core.rps.service.IAssetExtractService;
import cn.tolim.righthand.application.core.rps.sse.AssetExtractSseManager;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardMultiViewGridImageGenerateRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardMultiViewGridImageGenerateVO;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardMultiViewGridImageService;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.communal.utils.image.ImageUrlValidator;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class StoryboardMultiViewGridImageServiceImpl implements IStoryboardMultiViewGridImageService {
    private static final String DEL_FLAG_NORMAL = "0";
    private static final String STATUS_NORMAL = "0";
    private static final String MODEL_TYPE_IMAGE = "image";

    private static final String TASK_STATUS_PENDING = "PENDING";
    private static final String TASK_STATUS_PROCESSING = "PROCESSING";
    private static final String TASK_STATUS_SUCCEEDED = "SUCCEEDED";
    private static final String TASK_STATUS_FAILED = "FAILED";
    private static final String TASK_STATUS_CANCELLED = "CANCELLED";

    public static final String TASK_TYPE_STORYBOARD_MULTI_VIEW_IMAGE = "storyboard_multi_view_image";
    public static final String TASK_TYPE_STORYBOARD_MULTI_GRID_IMAGE = "storyboard_multi_grid_image";

    private static final String FUNC_CODE_IMAGE_MULTI_VIEW = "image_multi_view";
    private static final String FUNC_CODE_IMAGE_MULTI_GRID = "image_multi_grid";

    private static final String AGENT_CODE_MULTI_CAMERA = "right_hand_multi_camera";
    private static final String AGENT_CODE_MULTI_CAMERA_GRID = "right_hand_multi_camera_grid";

    private static final String GEN_TYPE_IMAGE = "image";
    private static final String GEN_TYPE_GRID = "grid";

    private static final Set<String> IMAGE_IN_PROGRESS_STATUSES =
            Set.of("INIT", "PENDING", "QUEUED", "PROCESSING", "WAIT_POLL", "WAIT_CALLBACK");

    private static final String FORM_LOCK_PREFIX = "asset:form:lock:";
    private static final long FORM_LOCK_TTL_SECONDS = 10L * 60L;

    private static final long IMAGE_POLL_TIMEOUT_SECONDS = 240L;
    private static final long IMAGE_POLL_INTERVAL_SECONDS = 5L;

    private static final String FALLBACK_GRID_TEMPLATE = "你是专业的九宫格多机位图像生成助手。\n\n你的任务是：基于参考图像和九组机位指令，"
            + "在一张图里输出 3×3 九宫格布局，每一格都是同一主体的不同机位画面（与参考图保持主体外观、"
            + "场景环境、美术风格、色彩氛围一致）。\n\n【整体要求】\n1. 输出 1 张图，3 行 × 3 列共 9 格，"
            + "从左到右、从上到下编号 1~9；2. 主体一致性：每格主体的形态、颜色、材质、服装/配饰必须与参考图严格一致；"
            + "3. 场景与风格一致：背景、光线、色调、画风必须与参考图保持一致；只改机位和镜头距离；"
            + "4. 子格分隔：相邻子格细黑线分隔；整张图比例为 {aspect_ratio}。\n\n【九组机位指令】\n{angles_block}\n";

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Autowired
    private RedisCache redisCache;

    @Autowired
    private IRightHandExtractTaskService extractTaskService;

    @Autowired
    private IRightHandStoryboardService rightHandStoryboardService;

    @Autowired
    private IRightHandGenRecordService rightHandGenRecordService;

    @Autowired
    private IRightHandAiModelService rightHandAiModelService;

    @Autowired
    private IRightHandAiModelFuncConfigService rightHandAiModelFuncConfigService;

    @Autowired
    private IAiModelConfigService aiModelConfigService;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.model.definition.BusinessModelResolver businessModelResolver;

    @Autowired
    private IMediaGenerationService mediaGenerationService;

    @Autowired
    private MediaBillingQuoteService mediaBillingQuoteService;

    @Autowired
    private MediaUrlResolver mediaUrlResolver;

    @Autowired
    private IRightHandAgentService rightHandAgentService;

    @Autowired
    private AssetExtractHelper helper;

    @Autowired
    private AgentDefaultParamsApplier agentDefaultParamsApplier;

    @Autowired
    private IAssetExtractService assetExtractService;

    @Autowired
    private cn.tolim.righthand.application.core.rps.queue.TaskQueueService taskQueueService;

    @Autowired
    private AssetExtractSseManager sseManager;

    @Override
    public StoryboardMultiViewGridImageGenerateVO generateMultiViewGridImage(
            StoryboardMultiViewGridImageGenerateRequest request, Long userId) {
        validateUserId(userId);
        validateBasicRequest(request, userId, true);

        int angleCount = request.getAngles().size();
        boolean isGrid = angleCount == 9;
        String taskType = isGrid ? TASK_TYPE_STORYBOARD_MULTI_GRID_IMAGE : TASK_TYPE_STORYBOARD_MULTI_VIEW_IMAGE;
        String funcCode = isGrid ? FUNC_CODE_IMAGE_MULTI_GRID : FUNC_CODE_IMAGE_MULTI_VIEW;
        String agentCode = isGrid ? AGENT_CODE_MULTI_CAMERA_GRID : AGENT_CODE_MULTI_CAMERA;

        RightHandStoryboard storyboard = loadAndCheckStoryboard(request.getStoryboardId(), userId);

        RightHandAiModel model = validateModelInPool(request.getModelCode(), funcCode);
        AiModelConfigVo modelConfig = aiModelConfigService.selectForBusiness(model.getModelCode(), funcCode, null);
        if (Objects.isNull(modelConfig)) {
            log.error("分镜机位生图模型配置缺失: modelCode={}", model.getModelCode());
            throw new RuntimeException("模型无效");
        }

        String aspectRatio = ModelCapabilityResolver.resolveAspectRatio(modelConfig, request.getAspectRatio());
        String anglesBlock = isGrid ? buildAnglesBlock(request.getAngles()) : null;
        String anglePrompt =
                isGrid ? null : StrUtil.trimToEmpty(request.getAngles().get(0));
        String finalPrompt = isGrid
                ? buildGridPrompt(anglesBlock, aspectRatio, agentCode, funcCode)
                : buildSinglePrompt(anglePrompt, aspectRatio, agentCode, funcCode);
        if (StrUtil.isBlank(finalPrompt)) {
            log.error(
                    "分镜机位生图模板为空: storyboardId={}, angleCount={}, modelCode={}",
                    storyboard.getId(),
                    angleCount,
                    request.getModelCode());
            throw new RuntimeException("模板异常");
        }

        String lockKey = FORM_LOCK_PREFIX + taskType + ":" + storyboard.getId();
        String lockToken = IdUtil.fastSimpleUUID();
        Boolean locked = redisCache
                .redisTemplate
                .opsForValue()
                .setIfAbsent(lockKey, lockToken, FORM_LOCK_TTL_SECONDS, TimeUnit.SECONDS);
        if (locked == null || !locked) {
            log.info("分镜机位生图并发拦截: storyboardId={}, lockKey={}", storyboard.getId(), lockKey);
            throw new RuntimeException("任务处理中");
        }

        try {
            return submitTask(
                    request,
                    userId,
                    storyboard,
                    model,
                    finalPrompt,
                    aspectRatio,
                    anglesBlock,
                    anglePrompt,
                    taskType,
                    agentCode,
                    isGrid,
                    lockKey,
                    lockToken);
        } catch (RuntimeException e) {
            releaseLockSafely(lockKey, lockToken);
            throw e;
        }
    }

    @Override
    public BillingQuoteVO quoteMultiViewGridImage(StoryboardMultiViewGridImageGenerateRequest request, Long userId) {
        validateUserId(userId);
        validateBasicRequest(request, userId, false);
        boolean grid = request.getAngles().size() == 9;
        String funcCode = grid ? FUNC_CODE_IMAGE_MULTI_GRID : FUNC_CODE_IMAGE_MULTI_VIEW;
        String agentCode = grid ? AGENT_CODE_MULTI_CAMERA_GRID : AGENT_CODE_MULTI_CAMERA;
        String taskType = grid ? TASK_TYPE_STORYBOARD_MULTI_GRID_IMAGE : TASK_TYPE_STORYBOARD_MULTI_VIEW_IMAGE;
        String quoteType = grid ? "STORYBOARD_MULTI_GRID_IMAGE" : "STORYBOARD_MULTI_VIEW_IMAGE";
        RightHandStoryboard storyboard = loadAndCheckStoryboard(request.getStoryboardId(), userId);
        RightHandAiModel model = validateModelInPool(request.getModelCode(), funcCode);
        AiModelConfigVo modelConfig = aiModelConfigService.selectForBusiness(model.getModelCode(), funcCode, null);
        if (modelConfig == null) {
            throw new RuntimeException("模型无效");
        }
        String aspectRatio = ModelCapabilityResolver.resolveAspectRatio(modelConfig, request.getAspectRatio());
        String anglesBlock = grid ? buildAnglesBlock(request.getAngles()) : null;
        String anglePrompt =
                grid ? null : StrUtil.trimToEmpty(request.getAngles().get(0));
        String finalPrompt = grid
                ? buildGridPrompt(anglesBlock, aspectRatio, agentCode, funcCode)
                : buildSinglePrompt(anglePrompt, aspectRatio, agentCode, funcCode);
        MediaImageGenerateRequest mediaRequest = buildMediaRequest(
                userId,
                storyboard,
                model.getModelCode(),
                finalPrompt,
                mediaUrlResolver.toFullUrl(request.getImageUrl()),
                aspectRatio,
                anglesBlock,
                anglePrompt,
                grid,
                null,
                taskType);
        return mediaBillingQuoteService.quoteImage(quoteType, mediaRequest, 1);
    }

    private void releaseLockSafely(String key, String token) {
        try {
            String script =
                    "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end";
            redisCache.redisTemplate.execute(
                    new DefaultRedisScript<>(script, Long.class), java.util.Collections.singletonList(key), token);
        } catch (Exception e) {
            log.warn("分镜机位生图锁释放失败: key={}, msg={}", key, e.getMessage());
        }
    }

    private void validateUserId(Long userId) {
        if (Objects.isNull(userId) || userId <= 0) {
            log.error("分镜机位生图登录态缺失: userId={}", userId);
            throw new RuntimeException("未登录");
        }
    }

    private void validateBasicRequest(
            StoryboardMultiViewGridImageGenerateRequest request, Long userId, boolean validateRemoteImage) {
        if (Objects.isNull(request)) {
            log.info("分镜机位生图入参为空: userId={}", userId);
            throw new RuntimeException("参数异常");
        }
        if (Objects.isNull(request.getStoryboardId())) {
            log.info("分镜机位生图storyboardId为空: userId={}", userId);
            throw new RuntimeException("分镜不存在");
        }
        if (StrUtil.isBlank(request.getImageUrl())) {
            log.info("分镜机位生图参考图为空: storyboardId={}", request.getStoryboardId());
            throw new RuntimeException("参考图缺失");
        }
        String url = request.getImageUrl().trim();
        if (!mediaUrlResolver.isSiteImageUrl(url)) {
            log.info("分镜机位生图参考图非本站资源: storyboardId={}, userId={}, url={}", request.getStoryboardId(), userId, url);
            throw new RuntimeException("图片无效");
        }
        String fullUrl = mediaUrlResolver.toFullUrl(url);
        if (validateRemoteImage && !ImageUrlValidator.isValidRemoteImageUrl(fullUrl)) {
            log.info("分镜机位生图参考图非法: storyboardId={}, userId={}, url={}", request.getStoryboardId(), userId, fullUrl);
            throw new RuntimeException("图片无效");
        }
        if (StrUtil.isBlank(request.getModelCode())) {
            log.info("分镜机位生图modelCode为空: storyboardId={}", request.getStoryboardId());
            throw new RuntimeException("模型不能空");
        }
        List<String> angles = request.getAngles();
        int angleCount = (angles == null) ? 0 : angles.size();
        if (angleCount != 1 && angleCount != 9) {
            log.info("分镜机位生图机位数不合法: storyboardId={}, count={}", request.getStoryboardId(), angleCount);
            throw new RuntimeException("机位必须1或9个");
        }
        for (int i = 0; i < angleCount; i++) {
            if (StrUtil.isBlank(angles.get(i))) {
                log.info("分镜机位生图第{}个机位为空: storyboardId={}", i + 1, request.getStoryboardId());
                throw new RuntimeException("机位不能空");
            }
        }
    }

    private RightHandStoryboard loadAndCheckStoryboard(Long storyboardId, Long userId) {
        RightHandStoryboard storyboard = rightHandStoryboardService.getOne(
                Wrappers.<RightHandStoryboard>lambdaQuery()
                        .select(
                                RightHandStoryboard::getId,
                                RightHandStoryboard::getProjectId,
                                RightHandStoryboard::getEpisodeId,
                                RightHandStoryboard::getUserId,
                                RightHandStoryboard::getDelFlag)
                        .eq(RightHandStoryboard::getId, storyboardId)
                        .last("limit 1"),
                false);
        if (Objects.isNull(storyboard) || !DEL_FLAG_NORMAL.equals(storyboard.getDelFlag())) {
            log.info("分镜机位生图分镜不存在: storyboardId={}", storyboardId);
            throw new RuntimeException("分镜不存在");
        }
        if (!Objects.equals(userId, storyboard.getUserId())) {
            log.info(
                    "分镜机位生图归属校验失败: storyboardId={}, owner={}, request={}",
                    storyboardId,
                    storyboard.getUserId(),
                    userId);
            throw new RuntimeException("无权访问");
        }
        return storyboard;
    }

    private RightHandAiModel validateModelInPool(String modelCode, String funcCode) {
        return businessModelResolver.resolve(funcCode, modelCode, "image");
    }

    private String buildSinglePrompt(String anglePrompt, String aspectRatio, String agentCode, String funcCode) {
        rightHandAgentService.getByAgentCodeAndAssertBizCategory(agentCode, funcCode);
        String template = helper.loadPromptByName(agentCode);
        if (StrUtil.isBlank(template)) {
            log.error("分镜单机位智能体 prompt_content 为空: agentCode={}", agentCode);
            return null;
        }
        Map<String, String> vars = new HashMap<>();
        vars.put("angle_prompt", StrUtil.blankToDefault(anglePrompt, ""));
        vars.put("aspect_ratio", StrUtil.blankToDefault(aspectRatio, ""));
        return helper.substituteVariables(template, vars);
    }

    private String buildGridPrompt(String anglesBlock, String aspectRatio, String agentCode, String funcCode) {
        String template = null;
        try {
            rightHandAgentService.getByAgentCodeAndAssertBizCategory(agentCode, funcCode);
            template = helper.loadPromptByName(agentCode);
        } catch (Exception e) {
            log.warn("分镜九宫格智能体加载失败, 使用内置兜底模板: agentCode={}, err={}", agentCode, e.getMessage());
        }
        if (StrUtil.isBlank(template)) {
            log.warn("分镜九宫格智能体 prompt_content 为空, 使用内置兜底模板: agentCode={}", agentCode);
            template = FALLBACK_GRID_TEMPLATE;
        }
        Map<String, String> vars = new HashMap<>();
        vars.put("angles_block", StrUtil.trimToEmpty(anglesBlock));
        vars.put("aspect_ratio", StrUtil.blankToDefault(aspectRatio, ""));
        return helper.substituteVariables(template, vars);
    }

    private String buildAnglesBlock(List<String> angles) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 9; i++) {
            if (i > 0) {
                sb.append("\n");
            }
            sb.append("格").append(i + 1).append(": ").append(StrUtil.trimToEmpty(angles.get(i)));
        }
        return sb.toString();
    }

    private String buildTaskDigest(String anglePrompt, String anglesBlock, String aspectRatio, boolean isGrid) {
        StringBuilder sb = new StringBuilder();
        if (isGrid) {
            sb.append("[angles_block]\n").append(StrUtil.trimToEmpty(anglesBlock));
        } else {
            sb.append("[angle_prompt]\n").append(StrUtil.blankToDefault(anglePrompt, ""));
        }
        sb.append("\n[aspect_ratio]\n").append(StrUtil.blankToDefault(aspectRatio, ""));
        return sb.toString();
    }

    private StoryboardMultiViewGridImageGenerateVO submitTask(
            StoryboardMultiViewGridImageGenerateRequest request,
            Long userId,
            RightHandStoryboard storyboard,
            RightHandAiModel model,
            String finalPrompt,
            String aspectRatio,
            String anglesBlock,
            String anglePrompt,
            String taskType,
            String agentCode,
            boolean isGrid,
            String lockKey,
            String lockToken) {
        String modelCode = model.getModelCode();
        Long modelId = model.getId();
        String referenceImageUrl =
                mediaUrlResolver.toFullUrl(request.getImageUrl().trim());
        List<String> angles = new ArrayList<>(request.getAngles());

        RightHandExtractTask task = new RightHandExtractTask();
        task.setProjectId(storyboard.getProjectId());
        task.setEpisodeId(storyboard.getEpisodeId());
        task.setUserId(userId);
        task.setTaskType(taskType);
        task.setModelCode(modelCode);
        try {
            Map<String, Object> inputMap = new LinkedHashMap<>();
            inputMap.put("storyboardId", storyboard.getId());
            inputMap.put("modelCode", modelCode);
            inputMap.put("imageUrl", referenceImageUrl);
            inputMap.put("angles", angles);
            inputMap.put("aspectRatio", aspectRatio);
            inputMap.put("agentCode", agentCode);
            inputMap.put("genType", isGrid ? GEN_TYPE_GRID : GEN_TYPE_IMAGE);
            inputMap.put("finalPromptSummary", StrUtil.sub(finalPrompt, 0, 200));
            inputMap.put("finalPromptLen", finalPrompt.length());
            task.setInputSnapshot(OBJECT_MAPPER.writeValueAsString(inputMap));
        } catch (Exception e) {
            task.setInputSnapshot("{\"storyboardId\":" + storyboard.getId() + "}");
        }
        task.setStatus(TASK_STATUS_PENDING);
        task.setTotalCount(0);
        task.setDelFlag(DEL_FLAG_NORMAL);
        task.setCreateTime(DateUtils.getNowDate());
        task.setCreateBy(String.valueOf(userId));
        extractTaskService.save(task);
        Long taskId = task.getId();

        String genParamsJson;
        try {
            Map<String, Object> genParamsMap = new LinkedHashMap<>();
            genParamsMap.put("storyboardId", storyboard.getId());
            genParamsMap.put("modelCode", modelCode);
            genParamsMap.put("aspectRatio", aspectRatio);
            genParamsMap.put("angles", angles);
            genParamsMap.put("agentCode", agentCode);
            genParamsMap.put("genType", isGrid ? GEN_TYPE_GRID : GEN_TYPE_IMAGE);
            genParamsMap.put("imageUrl", referenceImageUrl);
            genParamsJson = OBJECT_MAPPER.writeValueAsString(genParamsMap);
        } catch (Exception e) {
            log.warn("分镜机位生图 genParams 序列化失败, 降级最小快照: storyboardId={}", storyboard.getId(), e);
            genParamsJson = "{\"storyboardId\":" + storyboard.getId() + "}";
        }
        final String genParamsJsonFinal = genParamsJson;

        boolean enqueued = taskQueueService.submitLocalTask(
                taskId,
                storyboard.getProjectId(),
                storyboard.getEpisodeId(),
                userId,
                modelCode,
                taskType,
                () -> runAsync(
                        taskId,
                        userId,
                        storyboard,
                        modelCode,
                        modelId,
                        finalPrompt,
                        referenceImageUrl,
                        aspectRatio,
                        anglesBlock,
                        anglePrompt,
                        taskType,
                        isGrid,
                        genParamsJsonFinal,
                        lockKey,
                        lockToken));
        if (!enqueued) {
            log.error("分镜机位生图入队失败: taskId={}, storyboardId={}, taskType={}", taskId, storyboard.getId(), taskType);
            updateTaskFailed(taskId, "提交失败");
            releaseLockSafely(lockKey, lockToken);
            throw new RuntimeException("提交失败");
        }

        return StoryboardMultiViewGridImageGenerateVO.builder()
                .taskId(taskId)
                .status(TASK_STATUS_PENDING)
                .build();
    }

    private void runAsync(
            Long taskId,
            Long userId,
            RightHandStoryboard storyboard,
            String modelCode,
            Long modelId,
            String finalPrompt,
            String referenceImageUrl,
            String aspectRatio,
            String anglesBlock,
            String anglePrompt,
            String taskType,
            boolean isGrid,
            String genParamsJson,
            String lockKey,
            String lockToken) {
        String dispatchToken = taskQueueService.currentLocalDispatchToken(taskId);
        try {
            if (assetExtractService.isTaskCancelled(taskId)) {
                log.info(
                        "分镜机位生图启动前检测到取消: taskId={}, storyboardId={}, taskType={}",
                        taskId,
                        storyboard.getId(),
                        taskType);
                if (updateTaskCancelled(taskId)) {
                    sseManager.sendCancelled(taskId, "用户取消");
                }
                return;
            }
            if (!updateTaskStatus(taskId, TASK_STATUS_PROCESSING, null, TASK_STATUS_PENDING)) {
                log.warn("分镜机位生图任务已被其他线程处理: taskId={}", taskId);
                return;
            }
            assetExtractService.markTaskProcessing(taskId);
            if (assetExtractService.isTaskCancelled(taskId)) {
                log.info("分镜机位生图进入PROCESSING后检测到取消: taskId={}, storyboardId={}", taskId, storyboard.getId());
                if (updateTaskCancelled(taskId)) {
                    sseManager.sendCancelled(taskId, "用户取消");
                }
                return;
            }

            String imageUrl = callImageGeneration(
                    taskId,
                    userId,
                    storyboard,
                    modelCode,
                    finalPrompt,
                    referenceImageUrl,
                    aspectRatio,
                    anglesBlock,
                    anglePrompt,
                    isGrid,
                    taskType);
            if (StrUtil.isBlank(imageUrl)) {
                log.error("分镜机位生图URL为空: taskId={}, storyboardId={}", taskId, storyboard.getId());
                throw new RuntimeException("图片生成失败");
            }

            String genType = isGrid ? GEN_TYPE_GRID : GEN_TYPE_IMAGE;
            Long recordId =
                    persistGenRecord(storyboard, userId, modelId, finalPrompt, imageUrl, genType, genParamsJson);

            Map<String, Object> resultMap = new LinkedHashMap<>();
            resultMap.put("storyboardId", storyboard.getId());
            resultMap.put("recordId", recordId);
            resultMap.put("imageUrl", imageUrl);
            resultMap.put("genType", genType);
            resultMap.put("anglesCount", isGrid ? 9 : 1);
            resultMap.put("aspectRatio", aspectRatio);
            String resultJson = OBJECT_MAPPER.writeValueAsString(resultMap);

            if (assetExtractService.isTaskCancelled(taskId)) {
                if (updateTaskCancelledWithResult(taskId, resultJson)) {
                    sseManager.sendCancelled(taskId, "用户取消");
                    log.info(
                            "分镜机位生图完成但检测到取消(resultData已保留): taskId={}, storyboardId={}, recordId={}",
                            taskId,
                            storyboard.getId(),
                            recordId);
                }
                return;
            }

            if (updateTaskSuccess(taskId, 1, resultJson)) {
                sseManager.sendComplete(taskId, resultMap);
                log.info(
                        "分镜机位生图完成: taskId={}, storyboardId={}, recordId={}, taskType={}",
                        taskId,
                        storyboard.getId(),
                        recordId,
                        taskType);
            }
        } catch (TaskCancelledException e) {
            log.info("分镜机位生图任务执行中被取消: taskId={}, storyboardId={}", taskId, storyboard.getId());
            if (updateTaskCancelled(taskId)) {
                sseManager.sendCancelled(taskId, "用户取消");
            }
        } catch (Exception e) {
            log.error("分镜机位生图任务失败: taskId={}, storyboardId={}, taskType={}", taskId, storyboard.getId(), taskType, e);
            cn.tolim.righthand.application.core.common.error.TaskErrorResult errorResult =
                    cn.tolim.righthand.application.core.common.error.ErrorNormalizer.normalize(e);
            if (updateTaskFailed(taskId, errorResult)) {
                sseManager.sendError(taskId, errorResult);
            }
        } finally {
            releaseLockSafely(lockKey, lockToken);
            try {
                assetExtractService.clearCancelFlag(taskId, dispatchToken);
            } catch (Exception ignore) {
            }
            try {
                assetExtractService.releaseTaskSlots(taskId, dispatchToken);
            } catch (Exception ignore) {
            }
        }
    }

    private String callImageGeneration(
            Long taskId,
            Long userId,
            RightHandStoryboard storyboard,
            String modelCode,
            String finalPrompt,
            String referenceImageUrl,
            String aspectRatio,
            String anglesBlock,
            String anglePrompt,
            boolean isGrid,
            String taskType) {
        MediaImageGenerateRequest imageRequest = buildMediaRequest(
                userId,
                storyboard,
                modelCode,
                finalPrompt,
                referenceImageUrl,
                aspectRatio,
                anglesBlock,
                anglePrompt,
                isGrid,
                taskId,
                taskType);
        MediaTaskResponse imageResponse = mediaGenerationService.generateImage(imageRequest);
        return resolveImageUrl(taskId, imageResponse);
    }

    private MediaImageGenerateRequest buildMediaRequest(
            Long userId,
            RightHandStoryboard storyboard,
            String modelCode,
            String finalPrompt,
            String referenceImageUrl,
            String aspectRatio,
            String anglesBlock,
            String anglePrompt,
            boolean isGrid,
            Long bizTaskId,
            String bizTaskType) {
        MediaImageGenerateRequest imageRequest = new MediaImageGenerateRequest();
        imageRequest.setModelName(modelCode);
        imageRequest.setBusinessFuncCode(isGrid ? FUNC_CODE_IMAGE_MULTI_GRID : FUNC_CODE_IMAGE_MULTI_VIEW);
        imageRequest.setUserId(userId);
        imageRequest.setPrompt(finalPrompt);
        imageRequest.setTaskPromptDigest(buildTaskDigest(anglePrompt, anglesBlock, aspectRatio, isGrid));
        imageRequest.setProjectId(storyboard.getProjectId());
        imageRequest.setEpisodeId(storyboard.getEpisodeId());
        imageRequest.setReferenceImageUrl(referenceImageUrl);

        Map<String, Object> options = new HashMap<>();
        options.put("force_single", true);
        if (StrUtil.isNotBlank(aspectRatio)) {
            options.put("aspect_ratio", aspectRatio);
        }
        imageRequest.setOptions(options);
        imageRequest.setExpectedImageCount(1);
        imageRequest.setBizTaskId(bizTaskId);
        imageRequest.setBizTaskType(bizTaskType);

        AiModelConfigVo defaultModelConfig = aiModelConfigService.selectForBusiness(
                modelCode, isGrid ? FUNC_CODE_IMAGE_MULTI_GRID : FUNC_CODE_IMAGE_MULTI_VIEW, null);
        if (Objects.isNull(defaultModelConfig)) {
            log.error("分镜机位生图模型配置缺失: modelCode={}", modelCode);
            throw new RuntimeException("模型无效");
        }
        ModelCapabilityResolver.ImageSizeSpec sizeSpec =
                ModelCapabilityResolver.resolveImageSpec(defaultModelConfig, null, aspectRatio);
        imageRequest.setSize(sizeSpec.size());
        AgentModelDefault agentModel = new AgentModelDefault(modelCode);
        agentDefaultParamsApplier.applyToImage(agentModel, imageRequest, defaultModelConfig);

        return imageRequest;
    }

    private static final class TaskCancelledException extends RuntimeException {
        TaskCancelledException() {
            super("用户取消");
        }
    }

    private String resolveImageUrl(Long taskId, MediaTaskResponse imageResponse) {
        if (Objects.isNull(imageResponse)) {
            throw new RuntimeException("图片生成失败");
        }
        if (TASK_STATUS_SUCCEEDED.equals(imageResponse.getStatus())) {
            if (StrUtil.isBlank(imageResponse.getOssUrl())) {
                log.error("分镜机位生图同步成功但 ossUrl 为空: mediaTaskId={}", imageResponse.getTaskId());
                throw new RuntimeException("存储失败");
            }
            return imageResponse.getOssUrl();
        }
        if (!IMAGE_IN_PROGRESS_STATUSES.contains(imageResponse.getStatus())) {
            String errorMsg = imageResponse.getErrorMessage();
            log.error(
                    "分镜机位生图失败: mediaTaskId={}, status={}, error={}",
                    imageResponse.getTaskId(),
                    imageResponse.getStatus(),
                    errorMsg);
            throw new RuntimeException(StrUtil.isNotBlank(errorMsg) ? errorMsg : "图片生成失败");
        }

        Long mediaTaskId = imageResponse.getTaskId();
        if (Objects.isNull(mediaTaskId)) {
            log.error("分镜机位生图异步任务缺少 taskId");
            throw new RuntimeException("图片生成失败");
        }

        long deadline = System.currentTimeMillis() + IMAGE_POLL_TIMEOUT_SECONDS * 1000L;
        while (System.currentTimeMillis() < deadline) {
            try {
                Thread.sleep(IMAGE_POLL_INTERVAL_SECONDS * 1000L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("图片生成被中断");
            }
            if (assetExtractService.isTaskCancelled(taskId)) {
                log.info("分镜机位生图轮询期间检测到取消, 停止等待: taskId={}, mediaTaskId={}", taskId, mediaTaskId);
                throw new TaskCancelledException();
            }
            MediaTaskResponse polled = mediaGenerationService.queryTaskRefresh(mediaTaskId);
            if (Objects.isNull(polled)) {
                log.error("分镜机位生图轮询返回空: mediaTaskId={}", mediaTaskId);
                throw new RuntimeException("图片生成失败");
            }
            if (TASK_STATUS_SUCCEEDED.equals(polled.getStatus())) {
                if (StrUtil.isBlank(polled.getOssUrl())) {
                    log.warn("分镜机位生图成功但 ossUrl 暂空: mediaTaskId={}", mediaTaskId);
                    continue;
                }
                return polled.getOssUrl();
            }
            if (TASK_STATUS_FAILED.equals(polled.getStatus())) {
                String errorMsg = polled.getErrorMessage();
                log.error("分镜机位生图异步失败: mediaTaskId={}, error={}", mediaTaskId, errorMsg);
                throw new RuntimeException(StrUtil.isNotBlank(errorMsg) ? errorMsg : "图片生成失败");
            }
        }
        log.error("分镜机位生图异步超时: mediaTaskId={}, timeout={}s", mediaTaskId, IMAGE_POLL_TIMEOUT_SECONDS);
        throw new RuntimeException("图片生成超时");
    }

    private Long persistGenRecord(
            RightHandStoryboard storyboard,
            Long userId,
            Long modelId,
            String finalPrompt,
            String imageUrl,
            String genType,
            String genParamsJson) {
        RightHandGenRecord record = new RightHandGenRecord();
        record.setUserId(userId);
        record.setProjectId(storyboard.getProjectId());
        record.setEpisodeId(storyboard.getEpisodeId());
        record.setStoryboardId(storyboard.getId());
        record.setGenType(genType);
        record.setModelId(modelId);
        record.setPromptText(finalPrompt);
        record.setFileUrl(imageUrl);
        record.setGenParams(genParamsJson);
        record.setStatus(1);
        record.setIsSelected(0);
        record.setDelFlag(DEL_FLAG_NORMAL);
        record.setCreateTime(DateUtils.getNowDate());
        record.setCreateBy(String.valueOf(userId));
        rightHandGenRecordService.save(record);
        return record.getId();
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
        if (StrUtil.isNotBlank(resultJson)) {
            update.set(RightHandExtractTask::getResultData, resultJson);
        }
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        int rows = extractTaskService.getBaseMapper().update(null, update);
        if (rows == 0) {
            log.warn("分镜机位生图成功CAS未命中: taskId={}", taskId);
            return false;
        }
        return true;
    }

    private boolean updateTaskFailed(Long taskId, String errorMessage) {
        String safeMsg = StrUtil.isNotBlank(errorMessage) ? errorMessage : "生成失败";
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_PROCESSING);
        update.set(RightHandExtractTask::getStatus, TASK_STATUS_FAILED);
        update.set(RightHandExtractTask::getErrorMessage, StrUtil.sub(safeMsg, 0, 255))
                .set(
                        RightHandExtractTask::getErrorDetailJson,
                        TaskErrorSnapshot.fromMessage(StrUtil.sub(safeMsg, 0, 255)));
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        int rows = extractTaskService.getBaseMapper().update(null, update);
        if (rows == 0) {
            log.warn("分镜机位生图失败CAS未命中: taskId={}", taskId);
            return false;
        }
        return true;
    }

    private boolean updateTaskFailed(
            Long taskId, cn.tolim.righthand.application.core.common.error.TaskErrorResult errorResult) {
        String dbMessage =
                errorResult.getRawMessage() != null ? errorResult.getRawMessage() : errorResult.getUserMessage();
        return updateTaskFailed(taskId, dbMessage);
    }

    private boolean updateTaskCancelled(Long taskId) {
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_PROCESSING);
        update.set(RightHandExtractTask::getStatus, TASK_STATUS_CANCELLED);
        update.set(RightHandExtractTask::getErrorMessage, "用户取消")
                .set(RightHandExtractTask::getErrorDetailJson, TaskErrorSnapshot.fromMessage("用户取消"));
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        int rows = extractTaskService.getBaseMapper().update(null, update);
        if (rows == 0) {
            log.warn("分镜机位生图取消CAS未命中: taskId={}", taskId);
            return false;
        }
        return true;
    }

    private boolean updateTaskCancelledWithResult(Long taskId, String resultJson) {
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_PROCESSING);
        update.set(RightHandExtractTask::getStatus, TASK_STATUS_CANCELLED);
        update.set(RightHandExtractTask::getErrorMessage, "用户取消")
                .set(RightHandExtractTask::getErrorDetailJson, TaskErrorSnapshot.fromMessage("用户取消"));
        if (StrUtil.isNotBlank(resultJson)) {
            update.set(RightHandExtractTask::getResultData, resultJson);
        }
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        int rows = extractTaskService.getBaseMapper().update(null, update);
        if (rows == 0) {
            log.warn("分镜机位生图取消(保留结果)CAS未命中: taskId={}", taskId);
            return false;
        }
        return true;
    }
}
