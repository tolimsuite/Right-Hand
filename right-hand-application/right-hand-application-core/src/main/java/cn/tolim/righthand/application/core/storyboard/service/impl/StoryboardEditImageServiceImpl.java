package cn.tolim.righthand.application.core.storyboard.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.agent.AgentDefaultParamsApplier;
import cn.tolim.righthand.application.core.agent.AgentModelDefault;
import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.common.error.ErrorNormalizer;
import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.common.error.TaskErrorPresentation;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaTaskResponse;
import cn.tolim.righthand.application.core.media.service.IMediaGenerationService;
import cn.tolim.righthand.application.core.media.service.MediaBillingQuoteService;
import cn.tolim.righthand.application.core.media.util.MediaTaskPayloadSanitizer;
import cn.tolim.righthand.application.core.media.util.ModelCapabilityResolver;
import cn.tolim.righthand.application.core.model.vo.CapabilityVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelFuncConfigService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskService;
import cn.tolim.righthand.application.core.platform.service.IRightHandGenRecordService;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardService;
import cn.tolim.righthand.application.core.rps.service.IAssetExtractService;
import cn.tolim.righthand.application.core.rps.sse.AssetExtractSseManager;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardEditImageGenerateRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardEditImageGenerateVO;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardEditImageService;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.communal.utils.image.ImageUrlValidator;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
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
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class StoryboardEditImageServiceImpl implements IStoryboardEditImageService {
    private static final String DEL_FLAG_NORMAL = "0";
    private static final String STATUS_NORMAL = "0";
    private static final String MODEL_TYPE_IMAGE = "image";

    private static final String TASK_STATUS_PENDING = "PENDING";
    private static final String TASK_STATUS_PROCESSING = "PROCESSING";
    private static final String TASK_STATUS_SUCCEEDED = "SUCCEEDED";
    private static final String TASK_STATUS_FAILED = "FAILED";
    private static final String TASK_STATUS_CANCELLED = "CANCELLED";

    private static final String TASK_TYPE_STORYBOARD_EDIT_IMAGE = "storyboard_edit_image";

    private static final String FUNC_CODE_IMAGE_EDIT = "image_edit";

    private static final String GEN_TYPE_IMAGE = "image";

    private static final int IMAGE_COUNT_MIN = 1;
    private static final int IMAGE_COUNT_MAX = 4;

    private static final Set<String> IMAGE_IN_PROGRESS_STATUSES =
            Set.of("INIT", "PENDING", "QUEUED", "PROCESSING", "WAIT_POLL", "WAIT_CALLBACK");

    private static final String FORM_LOCK_PREFIX = "asset:form:lock:";

    private static final long FORM_LOCK_TTL_SECONDS = 30L * 60L;

    private static final long FORM_LOCK_STALE_GRACE_MS = 60L * 1000L;

    private static final org.springframework.data.redis.core.script.DefaultRedisScript<Long> RELEASE_LOCK_SCRIPT =
            new org.springframework.data.redis.core.script.DefaultRedisScript<>(
                    "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
                    Long.class);

    private static final long IMAGE_POLL_TIMEOUT_SECONDS = 180L;
    private static final long IMAGE_POLL_INTERVAL_SECONDS = 5L;

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper()
            .configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    @Autowired
    private RedisCache redisCache;

    @Autowired
    private IRightHandExtractTaskService extractTaskService;

    @Autowired
    private IRightHandStoryboardService rightHandStoryboardService;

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
    private IRightHandGenRecordService rightHandGenRecordService;

    @Autowired
    private AgentDefaultParamsApplier agentDefaultParamsApplier;

    @Autowired
    private IAssetExtractService assetExtractService;

    @Autowired
    private cn.tolim.righthand.application.core.rps.queue.TaskQueueService taskQueueService;

    @Autowired
    private AssetExtractSseManager sseManager;

    @Override
    public StoryboardEditImageGenerateVO generateEditImage(StoryboardEditImageGenerateRequest request, Long userId) {
        validateUserId(userId);
        validateBasicRequest(request, userId, true);

        RightHandStoryboard storyboard = loadAndCheckStoryboard(request.getStoryboardId(), userId);

        RightHandAiModel model = validateModelInPool(request.getModelCode());
        AiModelConfigVo modelConfig =
                aiModelConfigService.selectForBusiness(model.getModelCode(), FUNC_CODE_IMAGE_EDIT, null);
        if (Objects.isNull(modelConfig)) {
            log.error("分镜编辑图模型配置缺失: modelCode={}", model.getModelCode());
            throw new RuntimeException("模型无效");
        }
        validateModelCapability(modelConfig, request, userId);

        String finalPrompt = buildFinalPrompt(
                request.getPrompt(),
                request.getAspectRatio(),
                mediaUrlResolver.toFullUrls(request.referenceImagesAsList()));

        String lockKey = FORM_LOCK_PREFIX + TASK_TYPE_STORYBOARD_EDIT_IMAGE + ":" + request.getStoryboardId();
        String lockToken = buildLockToken();
        boolean lockHeldByMe = tryAcquireLock(lockKey, lockToken);
        if (!lockHeldByMe) {
            if (hasActiveTaskInDb(request.getStoryboardId())) {
                log.info("分镜编辑图并发拦截: storyboardId={}, lockKey={}", request.getStoryboardId(), lockKey);
                throw new RuntimeException("任务处理中");
            }
            Object existing = redisCache.getCacheObject(lockKey);
            if (Objects.isNull(existing)) {
                lockHeldByMe = tryAcquireLock(lockKey, lockToken);
                if (!lockHeldByMe) {
                    log.info("[StoryboardEditImage] 锁过期后重抢被同瞬抢占: lockKey={}", lockKey);
                    throw new RuntimeException("任务处理中");
                }
            } else {
                String existingToken = String.valueOf(existing);
                if (!isLockStaleByAge(existingToken)) {
                    log.info(
                            "分镜编辑图抢锁失败但锁年龄未过宽限期, 视为真并发: storyboardId={}, lockKey={}",
                            request.getStoryboardId(),
                            lockKey);
                    throw new RuntimeException("任务处理中");
                }
                log.warn(
                        "[StoryboardEditImage] 检测到 Redis 锁泄漏（年龄超限且 DB 无活跃任务），CAS 清理: lockKey={}, storyboardId={}",
                        lockKey,
                        request.getStoryboardId());
                if (!casDeleteIfMatch(lockKey, existingToken)) {
                    log.info("[StoryboardEditImage] 僵尸锁 CAS 清理失败（锁已变化）, 视为真并发: lockKey={}", lockKey);
                    throw new RuntimeException("任务处理中");
                }
                lockHeldByMe = tryAcquireLock(lockKey, lockToken);
                if (!lockHeldByMe) {
                    log.info("[StoryboardEditImage] 僵尸锁清理后再次被抢占: lockKey={}", lockKey);
                    throw new RuntimeException("任务处理中");
                }
            }
        }

        if (hasActiveTaskInDb(request.getStoryboardId())) {
            safeReleaseLock(lockKey, lockToken);
            log.info("分镜编辑图抢锁后 DB 复核命中活跃任务, 拒绝并发: storyboardId={}", request.getStoryboardId());
            throw new RuntimeException("任务处理中");
        }

        try {
            return submitTask(request, userId, storyboard, model, finalPrompt, lockKey, lockToken);
        } catch (RuntimeException e) {
            safeReleaseLock(lockKey, lockToken);
            throw e;
        }
    }

    @Override
    public BillingQuoteVO quoteEditImage(StoryboardEditImageGenerateRequest request, Long userId) {
        validateUserId(userId);
        validateBasicRequest(request, userId, false);
        RightHandStoryboard storyboard = loadAndCheckStoryboard(request.getStoryboardId(), userId);
        RightHandAiModel model = validateModelInPool(request.getModelCode());
        AiModelConfigVo modelConfig =
                aiModelConfigService.selectForBusiness(model.getModelCode(), FUNC_CODE_IMAGE_EDIT, null);
        if (modelConfig == null) {
            throw new RuntimeException("模型无效");
        }
        validateModelCapability(modelConfig, request, userId);
        List<String> references = mediaUrlResolver.toFullUrls(request.referenceImagesAsList());
        String finalPrompt = buildFinalPrompt(request.getPrompt(), request.getAspectRatio(), references);
        MediaImageGenerateRequest mediaRequest = buildMediaRequest(
                userId,
                storyboard,
                model.getModelCode(),
                finalPrompt,
                references,
                request.getAspectRatio(),
                request.getSize(),
                null);
        return mediaBillingQuoteService.quoteImage("STORYBOARD_EDIT_IMAGE", mediaRequest, request.getImageCount());
    }

    private String buildLockToken() {
        return java.util.UUID.randomUUID().toString() + "|" + System.currentTimeMillis();
    }

    private boolean isLockStaleByAge(String tokenWithTs) {
        if (StrUtil.isBlank(tokenWithTs)) {
            return true;
        }
        int sep = tokenWithTs.lastIndexOf('|');
        if (sep < 0 || sep >= tokenWithTs.length() - 1) {
            return true;
        }
        try {
            long acquiredAt = Long.parseLong(tokenWithTs.substring(sep + 1));
            return System.currentTimeMillis() - acquiredAt > FORM_LOCK_STALE_GRACE_MS;
        } catch (NumberFormatException ignored) {
            return true;
        }
    }

    @SuppressWarnings("unchecked")
    private boolean tryAcquireLock(String key, String token) {
        Boolean ok =
                redisCache.redisTemplate.opsForValue().setIfAbsent(key, token, FORM_LOCK_TTL_SECONDS, TimeUnit.SECONDS);
        return Boolean.TRUE.equals(ok);
    }

    @SuppressWarnings("unchecked")
    private void safeReleaseLock(String key, String token) {
        try {
            redisCache.redisTemplate.execute(RELEASE_LOCK_SCRIPT, java.util.Collections.singletonList(key), token);
        } catch (Exception e) {
            log.warn("分镜编辑图锁释放失败: key={}, msg={}", key, e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    private boolean casDeleteIfMatch(String key, String existingToken) {
        if (StrUtil.isBlank(existingToken)) {
            return false;
        }
        try {
            Object ret = redisCache.redisTemplate.execute(
                    RELEASE_LOCK_SCRIPT, java.util.Collections.singletonList(key), existingToken);
            return Objects.nonNull(ret) && ((Number) ret).longValue() > 0L;
        } catch (Exception e) {
            log.warn("分镜编辑图僵尸锁 CAS 清理失败: key={}, msg={}", key, e.getMessage());
            return false;
        }
    }

    private boolean hasActiveTaskInDb(Long storyboardId) {
        if (Objects.isNull(storyboardId)) {
            return false;
        }
        String boundaryComma = "\"storyboardId\":" + storyboardId + ",";
        String boundaryEnd = "\"storyboardId\":" + storyboardId + "}";
        LambdaQueryWrapper<RightHandExtractTask> w = Wrappers.lambdaQuery();
        w.eq(RightHandExtractTask::getTaskType, TASK_TYPE_STORYBOARD_EDIT_IMAGE)
                .in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_PROCESSING)
                .eq(RightHandExtractTask::getDelFlag, DEL_FLAG_NORMAL)
                .and(q -> q.like(RightHandExtractTask::getInputSnapshot, boundaryComma)
                        .or()
                        .like(RightHandExtractTask::getInputSnapshot, boundaryEnd));
        Long cnt = extractTaskService.getBaseMapper().selectCount(w);
        return Objects.nonNull(cnt) && cnt > 0;
    }

    private void validateUserId(Long userId) {
        if (Objects.isNull(userId) || userId <= 0) {
            log.error("分镜编辑图登录态缺失: userId={}", userId);
            throw new RuntimeException("未登录");
        }
    }

    private void validateBasicRequest(
            StoryboardEditImageGenerateRequest request, Long userId, boolean validateRemoteImage) {
        if (Objects.isNull(request)) {
            log.info("分镜编辑图入参为空: userId={}", userId);
            throw new RuntimeException("参数异常");
        }
        if (Objects.isNull(request.getStoryboardId())) {
            log.info("分镜编辑图storyboardId为空: userId={}", userId);
            throw new RuntimeException("分镜不存在");
        }
        List<String> refs = request.referenceImagesAsList();
        if (CollectionUtil.isEmpty(refs) || refs.size() != 1) {
            log.info(
                    "分镜编辑图参考图数量不合法: storyboardId={}, count={}",
                    request.getStoryboardId(),
                    refs == null ? 0 : refs.size());
            throw new RuntimeException("参考图缺失");
        }
        String url = refs.get(0).trim();
        if (StrUtil.isBlank(url) || !mediaUrlResolver.isSiteImageUrl(url)) {
            log.info("分镜编辑图参考图非本站资源: storyboardId={}, url={}", request.getStoryboardId(), url);
            throw new RuntimeException("图片无效");
        }
        String fullUrl = mediaUrlResolver.toFullUrl(url);
        if (validateRemoteImage && !ImageUrlValidator.isValidRemoteImageUrl(fullUrl)) {
            log.info("分镜编辑图参考图校验失败: storyboardId={}, url={}", request.getStoryboardId(), fullUrl);
            throw new RuntimeException("图片无效");
        }
        if (StrUtil.isBlank(request.getPrompt())) {
            log.info("分镜编辑图prompt为空: storyboardId={}", request.getStoryboardId());
            throw new RuntimeException("提示词为空");
        }
        if (StrUtil.isBlank(request.getModelCode())) {
            log.info("分镜编辑图modelCode为空: storyboardId={}", request.getStoryboardId());
            throw new RuntimeException("模型不能空");
        }
        if (StrUtil.isBlank(request.getAspectRatio())) {
            log.info("分镜编辑图aspectRatio为空: storyboardId={}", request.getStoryboardId());
            throw new RuntimeException("比例不能空");
        }
        if (StrUtil.isBlank(request.getSize())) {
            log.info("分镜编辑图size为空: storyboardId={}", request.getStoryboardId());
            throw new RuntimeException("清晰度为空");
        }
        if (Objects.isNull(request.getImageCount())
                || request.getImageCount() < IMAGE_COUNT_MIN
                || request.getImageCount() > IMAGE_COUNT_MAX) {
            log.info(
                    "分镜编辑图imageCount不合法: storyboardId={}, imageCount={}",
                    request.getStoryboardId(),
                    request.getImageCount());
            throw new RuntimeException("张数不合法");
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
            log.info("分镜编辑图分镜不存在: storyboardId={}", storyboardId);
            throw new RuntimeException("分镜不存在");
        }
        if (!Objects.equals(userId, storyboard.getUserId())) {
            log.info(
                    "分镜编辑图归属校验失败: storyboardId={}, owner={}, request={}", storyboardId, storyboard.getUserId(), userId);
            throw new RuntimeException("无权访问");
        }
        return storyboard;
    }

    private RightHandAiModel validateModelInPool(String modelCode) {
        return businessModelResolver.resolve(FUNC_CODE_IMAGE_EDIT, modelCode, "image");
    }

    private void validateModelCapability(
            AiModelConfigVo modelConfig, StoryboardEditImageGenerateRequest request, Long userId) {
        String modelCode = modelConfig.getModelCode();
        Long storyboardId = request.getStoryboardId();

        CapabilityVO capability =
                parseCapabilityJsonStrict(modelConfig.getCapabilityJson(), modelCode, storyboardId, userId);

        ModelCapabilityResolver.validateImageOutputSelection(modelConfig, request.getSize(), request.getAspectRatio());

        Integer maxOutput = modelConfig.getMaxOutputCount();
        if (Objects.isNull(maxOutput) || maxOutput <= 0) {
            log.info("分镜编辑图模型输出上限未配置: storyboardId={}, modelCode={}", storyboardId, modelCode);
            throw new RuntimeException("张数不合法");
        }
        if (request.getImageCount() > maxOutput) {
            log.info(
                    "分镜编辑图张数超出模型上限: storyboardId={}, modelCode={}, count={}, max={}",
                    storyboardId,
                    modelCode,
                    request.getImageCount(),
                    maxOutput);
            throw new RuntimeException("张数不合法");
        }

        Boolean supportsImage = modelConfig.getSupportsImageInput();
        if (!Boolean.TRUE.equals(supportsImage)) {
            log.info("分镜编辑图模型不支持图片输入: storyboardId={}, modelCode={}", storyboardId, modelCode);
            throw new RuntimeException("模型不符");
        }
    }

    private CapabilityVO parseCapabilityJsonStrict(String json, String modelCode, Long storyboardId, Long userId) {
        if (StrUtil.isBlank(json)) {
            log.info(
                    "分镜编辑图capabilityJson为空: storyboardId={}, userId={}, modelCode={}", storyboardId, userId, modelCode);
            throw new RuntimeException("模型不符");
        }
        try {
            CapabilityVO capability = OBJECT_MAPPER.readValue(json, CapabilityVO.class);
            if (Objects.isNull(capability)) {
                log.info(
                        "分镜编辑图capabilityJson解析为空: storyboardId={}, userId={}, modelCode={}",
                        storyboardId,
                        userId,
                        modelCode);
                throw new RuntimeException("模型不符");
            }
            return capability;
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            log.info(
                    "分镜编辑图capabilityJson解析失败: storyboardId={}, userId={}, modelCode={}, err={}",
                    storyboardId,
                    userId,
                    modelCode,
                    e.getMessage());
            throw new RuntimeException("模型不符");
        }
    }

    private String buildFinalPrompt(String rawPrompt, String aspectRatio, List<String> referenceImages) {
        StringBuilder sb = new StringBuilder();
        sb.append(StrUtil.trimToEmpty(rawPrompt));
        if (StrUtil.isNotBlank(aspectRatio)) {
            if (sb.length() > 0 && !sb.toString().endsWith("\n")) {
                sb.append("\n");
            }
            sb.append("图片比例：").append(aspectRatio.trim());
        }
        if (CollectionUtil.isNotEmpty(referenceImages)) {
            if (sb.length() > 0 && !sb.toString().endsWith("\n")) {
                sb.append("\n");
            }
            sb.append("参考图数量：").append(referenceImages.size()).append("\n");
            sb.append("参考图URL：").append("\n");
            int idx = 1;
            for (String url : referenceImages) {
                if (StrUtil.isBlank(url)) {
                    continue;
                }
                sb.append("[").append(idx).append("] ").append(url.trim()).append("\n");
                idx++;
            }
        }
        return sb.toString();
    }

    private StoryboardEditImageGenerateVO submitTask(
            StoryboardEditImageGenerateRequest request,
            Long userId,
            RightHandStoryboard storyboard,
            RightHandAiModel model,
            String finalPrompt,
            String lockKey,
            String lockToken) {
        String modelCode = model.getModelCode();
        String aspectRatio = request.getAspectRatio().trim();
        String size = request.getSize().trim();
        int imageCount = request.getImageCount();
        List<String> referenceImages = new ArrayList<>();
        for (String url : request.referenceImagesAsList()) {
            if (StrUtil.isNotBlank(url)) {
                referenceImages.add(mediaUrlResolver.toFullUrl(url.trim()));
            }
        }

        RightHandExtractTask task = new RightHandExtractTask();
        task.setProjectId(storyboard.getProjectId());
        task.setEpisodeId(storyboard.getEpisodeId());
        task.setUserId(userId);
        task.setTaskType(TASK_TYPE_STORYBOARD_EDIT_IMAGE);
        task.setModelCode(modelCode);
        try {
            Map<String, Object> inputMap = new LinkedHashMap<>();
            inputMap.put("storyboardId", storyboard.getId());
            inputMap.put("modelCode", modelCode);
            inputMap.put("aspectRatio", aspectRatio);
            inputMap.put("size", size);
            inputMap.put("imageCount", imageCount);
            inputMap.put("referenceImages", referenceImages);
            inputMap.put("rawPrompt", request.getPrompt());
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
            genParamsMap.put("size", size);
            genParamsMap.put("imageCount", imageCount);
            genParamsMap.put("referenceImages", referenceImages);
            genParamsMap.put("rawPrompt", request.getPrompt());
            genParamsJson = OBJECT_MAPPER.writeValueAsString(genParamsMap);
        } catch (Exception e) {
            log.warn("分镜编辑图 genParams 序列化失败, 降级最小快照: storyboardId={}", storyboard.getId(), e);
            genParamsJson = "{\"storyboardId\":" + storyboard.getId() + "}";
        }
        final String genParamsJsonFinal = genParamsJson;

        Long modelId = model.getId();
        boolean enqueued = taskQueueService.submitLocalTask(
                taskId,
                storyboard.getProjectId(),
                storyboard.getEpisodeId(),
                userId,
                modelCode,
                TASK_TYPE_STORYBOARD_EDIT_IMAGE,
                () -> runAsync(
                        taskId,
                        userId,
                        storyboard,
                        modelCode,
                        modelId,
                        finalPrompt,
                        referenceImages,
                        aspectRatio,
                        size,
                        imageCount,
                        request.getPrompt(),
                        lockKey,
                        lockToken,
                        genParamsJsonFinal));
        if (!enqueued) {
            log.error("分镜编辑图入队失败: taskId={}, storyboardId={}", taskId, storyboard.getId());
            updateTaskFailed(taskId, "提交失败");
            safeReleaseLock(lockKey, lockToken);
            throw new RuntimeException("提交失败");
        }

        return StoryboardEditImageGenerateVO.builder()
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
            List<String> referenceImages,
            String aspectRatio,
            String size,
            int imageCount,
            String rawPrompt,
            String lockKey,
            String lockToken,
            String genParamsJson) {
        String dispatchToken = taskQueueService.currentLocalDispatchToken(taskId);
        try {
            if (assetExtractService.isTaskCancelled(taskId)) {
                log.info("分镜编辑图启动前检测到取消, 跳过执行: taskId={}, storyboardId={}", taskId, storyboard.getId());
                if (updateTaskCancelled(taskId)) {
                    sseManager.sendCancelled(taskId, "用户取消");
                }
                return;
            }
            if (!updateTaskStatus(taskId, TASK_STATUS_PROCESSING, null, TASK_STATUS_PENDING)) {
                log.warn("分镜编辑图任务已被其他线程处理, 跳过: taskId={}", taskId);
                return;
            }
            assetExtractService.markTaskProcessing(taskId);
            if (assetExtractService.isTaskCancelled(taskId)) {
                log.info("分镜编辑图进入PROCESSING后检测到取消: taskId={}, storyboardId={}", taskId, storyboard.getId());
                if (updateTaskCancelled(taskId)) {
                    sseManager.sendCancelled(taskId, "用户取消");
                }
                return;
            }

            List<Long> recordIds = new ArrayList<>();
            List<Map<String, Object>> items = new ArrayList<>();
            List<Map<String, Object>> failedItems = new ArrayList<>();
            Throwable firstFailure = null;

            for (int i = 0; i < imageCount; i++) {
                if (assetExtractService.isTaskCancelled(taskId)) {
                    log.info(
                            "分镜编辑图批次中途检测到取消: taskId={}, storyboardId={}, done={}/{}",
                            taskId,
                            storyboard.getId(),
                            i,
                            imageCount);
                    break;
                }
                try {
                    String imageUrl = generateSingleImage(
                            taskId,
                            userId,
                            storyboard,
                            modelCode,
                            finalPrompt,
                            referenceImages,
                            aspectRatio,
                            size,
                            i + 1);
                    if (StrUtil.isBlank(imageUrl)) {
                        log.error("分镜编辑图单张为空: taskId={}, storyboardId={}, index={}", taskId, storyboard.getId(), i);
                        throw new RuntimeException("图片生成失败");
                    }
                    Long recordId = persistGenRecord(
                            storyboard, userId, modelId, rawPrompt, finalPrompt, imageUrl, genParamsJson);
                    recordIds.add(recordId);
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("recordId", recordId);
                    item.put("imageUrl", imageUrl);
                    items.add(item);
                    pushStepProgress(taskId, storyboard.getId(), imageCount, i + 1, items, failedItems);
                } catch (TaskCancelledException cancel) {
                    throw cancel;
                } catch (Exception perItemEx) {
                    log.error(
                            "分镜编辑图单张失败: taskId={}, storyboardId={}, index={}, err={}",
                            taskId,
                            storyboard.getId(),
                            i,
                            perItemEx.getMessage(),
                            perItemEx);
                    Map<String, Object> failItem = new LinkedHashMap<>();
                    failItem.put("index", i + 1);
                    failItem.put(
                            "message", TaskErrorPresentation.toUserMessage(modelCode, perItemEx.getMessage(), "生成失败"));
                    failedItems.add(failItem);
                    if (firstFailure == null) {
                        firstFailure = perItemEx;
                    }
                    pushStepProgress(taskId, storyboard.getId(), imageCount, i + 1, items, failedItems);
                }
            }

            if (CollectionUtil.isEmpty(recordIds)) {
                if (!assetExtractService.isTaskCancelled(taskId)) {
                    log.error(
                            "分镜编辑图无任何结果: taskId={}, storyboardId={}, failedItems={}",
                            taskId,
                            storyboard.getId(),
                            failedItems);
                    String userFacing = pickFirstUserFacingMessage(failedItems, "生成失败");
                    throw new BatchAllFailedException(userFacing, firstFailure);
                }
            }

            Map<String, Object> resultMap = new LinkedHashMap<>();
            resultMap.put("storyboardId", storyboard.getId());
            resultMap.put("imageCount", recordIds.size());
            resultMap.put("recordIds", recordIds);
            resultMap.put("items", items);
            resultMap.put("aspectRatio", aspectRatio);
            resultMap.put("size", size);
            if (CollectionUtil.isNotEmpty(failedItems)) {
                resultMap.put("failCount", failedItems.size());
                resultMap.put("failedItems", failedItems);
            }
            String resultJson = OBJECT_MAPPER.writeValueAsString(resultMap);

            if (assetExtractService.isTaskCancelled(taskId)) {
                if (updateTaskCancelledWithResult(taskId, resultJson)) {
                    sseManager.sendCancelled(taskId, "用户取消");
                    log.info(
                            "分镜编辑图完成但检测到取消(resultData已保留): taskId={}, storyboardId={}, recordIds={}",
                            taskId,
                            storyboard.getId(),
                            recordIds);
                }
                return;
            }

            if (updateTaskSuccess(taskId, recordIds.size(), resultJson)) {
                sseManager.sendComplete(taskId, resultMap);
                log.info("分镜编辑图完成: taskId={}, storyboardId={}, recordIds={}", taskId, storyboard.getId(), recordIds);
            }
        } catch (TaskCancelledException e) {
            log.info("分镜编辑图任务执行中被取消: taskId={}, storyboardId={}", taskId, storyboard.getId());
            if (updateTaskCancelled(taskId)) {
                sseManager.sendCancelled(taskId, "用户取消");
            }
        } catch (Exception e) {
            log.error("分镜编辑图任务失败: taskId={}, storyboardId={}", taskId, storyboard.getId(), e);
            cn.tolim.righthand.application.core.common.error.TaskErrorResult errorResult =
                    cn.tolim.righthand.application.core.common.error.ErrorNormalizer.normalize(e);
            if (updateTaskFailed(taskId, errorResult)) {
                sseManager.sendError(taskId, errorResult);
            }
        } finally {
            safeReleaseLock(lockKey, lockToken);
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

    private String generateSingleImage(
            Long taskId,
            Long userId,
            RightHandStoryboard storyboard,
            String modelCode,
            String finalPrompt,
            List<String> referenceImages,
            String aspectRatio,
            String size,
            int indexFrom1) {
        MediaImageGenerateRequest imageRequest = buildMediaRequest(
                userId,
                storyboard,
                modelCode,
                finalPrompt,
                referenceImages,
                aspectRatio,
                size,
                taskId * 100L + indexFrom1);
        MediaTaskResponse imageResponse = mediaGenerationService.generateImage(imageRequest);
        return resolveSingleImageUrl(taskId, imageResponse);
    }

    private MediaImageGenerateRequest buildMediaRequest(
            Long userId,
            RightHandStoryboard storyboard,
            String modelCode,
            String finalPrompt,
            List<String> referenceImages,
            String aspectRatio,
            String size,
            Long bizTaskId) {
        MediaImageGenerateRequest imageRequest = new MediaImageGenerateRequest();
        imageRequest.setModelName(modelCode);
        imageRequest.setBusinessFuncCode(FUNC_CODE_IMAGE_EDIT);
        imageRequest.setUserId(userId);
        imageRequest.setPrompt(finalPrompt);
        imageRequest.setProjectId(storyboard.getProjectId());
        imageRequest.setEpisodeId(storyboard.getEpisodeId());

        Map<String, Object> options = new HashMap<>();
        if (CollectionUtil.isNotEmpty(referenceImages)) {
            imageRequest.setReferenceImageUrl(referenceImages.get(0));
        }
        options.put("aspect_ratio", aspectRatio);
        options.put("force_single", true);
        imageRequest.setOptions(options);
        imageRequest.setSize(size);
        imageRequest.setExpectedImageCount(1);
        imageRequest.setBizTaskId(bizTaskId);
        imageRequest.setBizTaskType(TASK_TYPE_STORYBOARD_EDIT_IMAGE);

        AiModelConfigVo defaultModelConfig =
                aiModelConfigService.selectForBusiness(modelCode, FUNC_CODE_IMAGE_EDIT, null);
        if (Objects.isNull(defaultModelConfig)) {
            log.error("分镜编辑图模型配置缺失: modelCode={}", modelCode);
            throw new RuntimeException("模型无效");
        }
        AgentModelDefault agentModel = new AgentModelDefault(modelCode);
        agentDefaultParamsApplier.applyToImage(agentModel, imageRequest, defaultModelConfig);

        return imageRequest;
    }

    private static final class TaskCancelledException extends RuntimeException {
        TaskCancelledException() {
            super("用户取消");
        }
    }

    private static final class BatchAllFailedException extends RuntimeException {
        BatchAllFailedException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    private String resolveSingleImageUrl(Long taskId, MediaTaskResponse imageResponse) {
        if (Objects.isNull(imageResponse)) {
            throw new RuntimeException("图片生成失败");
        }
        if (Objects.equals(TASK_STATUS_SUCCEEDED, imageResponse.getStatus())) {
            if (StrUtil.isBlank(imageResponse.getOssUrl())) {
                log.error("分镜编辑图同步成功但 ossUrl 为空: mediaTaskId={}", imageResponse.getTaskId());
                throw new RuntimeException("存储失败");
            }
            return imageResponse.getOssUrl();
        }
        if (!IMAGE_IN_PROGRESS_STATUSES.contains(imageResponse.getStatus())) {
            String errorMsg = imageResponse.getErrorMessage();
            log.error(
                    "分镜编辑图失败: mediaTaskId={}, status={}, error={}",
                    imageResponse.getTaskId(),
                    imageResponse.getStatus(),
                    errorMsg);
            throw mediaTaskFailure(imageResponse, "图片生成失败");
        }

        Long mediaTaskId = imageResponse.getTaskId();
        if (Objects.isNull(mediaTaskId)) {
            log.error("分镜编辑图异步任务缺少 taskId");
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
                log.info("分镜编辑图轮询期间检测到取消, 停止等待: taskId={}, mediaTaskId={}", taskId, mediaTaskId);
                throw new TaskCancelledException();
            }
            MediaTaskResponse polled = mediaGenerationService.queryTaskRefresh(mediaTaskId);
            if (Objects.isNull(polled)) {
                log.error("分镜编辑图轮询返回空: mediaTaskId={}", mediaTaskId);
                throw new RuntimeException("图片生成失败");
            }
            if (Objects.equals(TASK_STATUS_SUCCEEDED, polled.getStatus())) {
                if (StrUtil.isBlank(polled.getOssUrl())) {
                    log.warn("分镜编辑图成功但 ossUrl 暂空，等待下一轮持久化: mediaTaskId={}", mediaTaskId);
                    continue;
                }
                return polled.getOssUrl();
            }
            if (TASK_STATUS_FAILED.equals(polled.getStatus())) {
                String errorMsg = polled.getErrorMessage();
                log.error("分镜编辑图异步失败: mediaTaskId={}, error={}", mediaTaskId, errorMsg);
                throw mediaTaskFailure(polled, "图片生成失败");
            }
        }
        log.error("分镜编辑图异步超时: mediaTaskId={}, timeout={}s", mediaTaskId, IMAGE_POLL_TIMEOUT_SECONDS);
        throw new RuntimeException("图片生成超时");
    }

    private RuntimeException mediaTaskFailure(MediaTaskResponse response, String fallback) {
        String errorCode = response == null ? null : response.getErrorCode();
        if (StrUtil.isNotBlank(errorCode)) {
            try {
                String userMessage = StrUtil.blankToDefault(response.getUserMessage(), fallback);
                return TaskErrorPresentation.fromCode(TaskErrorCode.valueOf(errorCode), userMessage);
            } catch (IllegalArgumentException ignored) {
                log.warn("分镜编辑图收到未识别的媒体任务错误码: errorCode={}", errorCode);
            }
        }
        String errorMessage = response == null ? null : response.getErrorMessage();
        return TaskErrorPresentation.toServiceException(errorMessage, fallback);
    }

    private Long persistGenRecord(
            RightHandStoryboard storyboard,
            Long userId,
            Long modelId,
            String rawPrompt,
            String finalPrompt,
            String imageUrl,
            String genParamsJson) {
        RightHandGenRecord record = new RightHandGenRecord();
        record.setUserId(userId);
        record.setProjectId(storyboard.getProjectId());
        record.setEpisodeId(storyboard.getEpisodeId());
        record.setStoryboardId(storyboard.getId());
        record.setGenType(GEN_TYPE_IMAGE);
        record.setModelId(modelId);
        record.setPromptText(finalPrompt);
        record.setUserInputText(rawPrompt);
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

    private void pushStepProgress(
            Long taskId,
            Long storyboardId,
            int totalCount,
            int processedCount,
            List<Map<String, Object>> items,
            List<Map<String, Object>> failedItems) {
        if (Objects.isNull(taskId) || totalCount <= 0) {
            return;
        }
        int progress = (int) Math.floor(processedCount * 100.0 / totalCount);
        if (progress < 0) {
            progress = 0;
        }
        if (progress > 99) {
            progress = 99;
        }
        String progressText = processedCount + "/" + totalCount;
        String stepId = "edit_image_" + processedCount + "_of_" + totalCount;
        String stepTitle = "已处理 " + progressText;

        int successCount = CollectionUtil.isEmpty(items) ? 0 : items.size();
        int failCount = CollectionUtil.isEmpty(failedItems) ? 0 : failedItems.size();

        Map<String, Object> extras = new LinkedHashMap<>();
        extras.put("taskType", TASK_TYPE_STORYBOARD_EDIT_IMAGE);
        extras.put("status", TASK_STATUS_PROCESSING);
        extras.put("storyboardId", storyboardId);
        extras.put("processedCount", processedCount);
        extras.put("successCount", successCount);
        extras.put("totalCount", totalCount);
        extras.put("progressText", progressText);
        extras.put("currentCount", processedCount);
        if (CollectionUtil.isNotEmpty(items)) {
            extras.put("items", items);
        }
        extras.put("failCount", failCount);
        if (failCount > 0) {
            extras.put("failedItems", failedItems);
        }

        try {
            sseManager.sendStepProgressWithData(
                    taskId, "edit_image_gen", progress, stepId, stepTitle, processedCount, totalCount, extras);
        } catch (Exception e) {
            log.warn(
                    "分镜编辑图progress推送异常: taskId={}, storyboardId={}, {}/{}",
                    taskId,
                    storyboardId,
                    processedCount,
                    totalCount);
        }
    }

    @SuppressWarnings("unchecked")
    private String pickFirstUserFacingMessage(List<Map<String, Object>> failedItems, String fallback) {
        String safe = StrUtil.isNotBlank(fallback) ? fallback : "生成失败";
        if (CollectionUtil.isEmpty(failedItems)) {
            return safe;
        }
        Object msg = failedItems.get(0).get("message");
        if (!(msg instanceof String s) || StrUtil.isBlank(s)) {
            return safe;
        }
        String[] knownShort = new String[] {
            "图片生成失败", "图片生成超时", "图片生成被中断", "模型无效", "模型不符", "比例不符", "清晰度不符", "张数不合法", "参考图缺失", "图片无效", "存储失败", "功能未开放",
            "任务处理中", "生成失败"
        };
        for (String keyword : knownShort) {
            if (s.contains(keyword)) {
                return keyword;
            }
        }
        return TaskErrorPresentation.toUserMessage(s, safe);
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
            log.warn("分镜编辑图成功CAS未命中, 终态已被其他分支接管: taskId={}", taskId);
            return false;
        }
        return true;
    }

    private boolean updateTaskFailed(Long taskId, String errorMessage) {
        return updateTaskFailed(taskId, ErrorNormalizer.normalizeByMessage(errorMessage));
    }

    private boolean updateTaskFailed(
            Long taskId, cn.tolim.righthand.application.core.common.error.TaskErrorResult errorResult) {
        String safeMsg = StrUtil.blankToDefault(errorResult.getRawMessage(), errorResult.getUserMessage());
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_PROCESSING);
        update.set(RightHandExtractTask::getStatus, TASK_STATUS_FAILED);
        update.set(
                        RightHandExtractTask::getErrorMessage,
                        StrUtil.sub(MediaTaskPayloadSanitizer.sanitizeForStorage(safeMsg), 0, 255))
                .set(RightHandExtractTask::getErrorDetailJson, TaskErrorSnapshot.write(errorResult));
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        int rows = extractTaskService.getBaseMapper().update(null, update);
        if (rows == 0) {
            log.warn("分镜编辑图失败CAS未命中, 终态已被其他分支接管: taskId={}", taskId);
            return false;
        }
        return true;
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
            log.warn("分镜编辑图取消CAS未命中, 终态已被其他分支接管: taskId={}", taskId);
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
            log.warn("分镜编辑图取消(保留结果)CAS未命中, 终态已被其他分支接管: taskId={}", taskId);
            return false;
        }
        return true;
    }
}
