package cn.tolim.righthand.application.core.rps.service.impl;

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
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropScene;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneForm;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneFormImage;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelFuncConfigService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormImageService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneService;
import cn.tolim.righthand.application.core.rps.dto.AssetExtractTaskVO;
import cn.tolim.righthand.application.core.rps.dto.FormEditChatImageGenerateRequest;
import cn.tolim.righthand.application.core.rps.service.IAssetExtractService;
import cn.tolim.righthand.application.core.rps.service.IFormEditChatImageService;
import cn.tolim.righthand.application.core.rps.service.IFormImageSelectionService;
import cn.tolim.righthand.application.core.rps.sse.AssetExtractSseManager;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.communal.utils.image.ImageUrlValidator;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class FormEditChatImageServiceImpl implements IFormEditChatImageService {
    private static final String DEL_FLAG_NORMAL = "0";
    private static final String STATUS_NORMAL = "0";

    private static final String TASK_STATUS_PENDING = "PENDING";
    private static final String TASK_STATUS_PROCESSING = "PROCESSING";
    private static final String TASK_STATUS_SUCCEEDED = "SUCCEEDED";
    private static final String TASK_STATUS_FAILED = "FAILED";
    private static final String TASK_STATUS_CANCELLED = "CANCELLED";

    private static final String TASK_TYPE_FORM_EDIT_CHAT = "form_edit_chat";

    private static final String GEN_MODE_EDIT = "edit";
    private static final String GEN_MODE_CHAT = "chat";

    private static final String FUNC_CODE_IMAGE_EDIT = "image_edit";

    private static final String MODEL_TYPE_IMAGE = "image";

    private static final String FORM_IMAGE_SOURCE_TYPE_EDIT_CHAT = "ai_edit_chat";

    private static final Set<String> IMAGE_IN_PROGRESS_STATUSES =
            Set.of("INIT", "PENDING", "QUEUED", "PROCESSING", "WAIT_POLL", "WAIT_CALLBACK");

    private static final String FORM_LOCK_PREFIX = "asset:form:lock:";

    private static final long FORM_LOCK_TTL_SECONDS = 30L * 60L;

    private static final long FORM_LOCK_STALE_GRACE_MS = 60L * 1000L;

    private static final org.springframework.data.redis.core.script.DefaultRedisScript<Long> RELEASE_LOCK_SCRIPT =
            new org.springframework.data.redis.core.script.DefaultRedisScript<>(
                    "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
                    Long.class);

    private static final int IMAGE_COUNT_MIN = 1;
    private static final int IMAGE_COUNT_MAX = 4;

    private static final long IMAGE_POLL_TIMEOUT_SECONDS = 180L;
    private static final long IMAGE_POLL_INTERVAL_SECONDS = 5L;

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper()
            .configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private final ExecutorService editChatExecutor = Executors.newFixedThreadPool(3, r -> {
        Thread t = new Thread(r, "form-edit-chat-worker");
        t.setDaemon(true);
        return t;
    });

    @Autowired
    private RedisCache redisCache;

    @Autowired
    private IRightHandExtractTaskService extractTaskService;

    @Autowired
    private IRightHandComicProjectService projectService;

    @Autowired
    private IRightHandRolePropSceneService rpsService;

    @Autowired
    private IRightHandRolePropSceneFormService rpsFormService;

    @Autowired
    private IRightHandRolePropSceneFormImageService rpsFormImageService;

    @Autowired
    private IFormImageSelectionService formImageSelectionService;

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
    private AgentDefaultParamsApplier agentDefaultParamsApplier;

    @Autowired
    private IAssetExtractService assetExtractService;

    @Autowired
    private cn.tolim.righthand.application.core.rps.queue.TaskQueueService taskQueueService;

    @Autowired
    private AssetExtractSseManager sseManager;

    @PreDestroy
    public void shutdown() {
        log.info("关闭编辑弹窗生图线程池...");
        editChatExecutor.shutdown();
        try {
            if (!editChatExecutor.awaitTermination(30, TimeUnit.SECONDS)) {
                editChatExecutor.shutdownNow();
                log.warn("编辑弹窗生图线程池强制关闭");
            }
        } catch (InterruptedException e) {
            editChatExecutor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public AssetExtractTaskVO generateEditChatImage(FormEditChatImageGenerateRequest request, Long userId) {
        validateBasicRequest(request, userId, true);

        EditChatContext ctx = loadAndValidateOwnership(request.getFormId(), userId);

        RightHandAiModel model = validateEditChatModel(request.getModelCode());
        AiModelConfigVo modelConfig = aiModelConfigService.selectForBusiness(
                model.getModelCode(), FUNC_CODE_IMAGE_EDIT, resolveImageCapability(request.referenceImagesAsList()));
        if (Objects.isNull(modelConfig)) {
            log.error("编辑弹窗生图模型配置缺失: modelCode={}", model.getModelCode());
            throw new RuntimeException("模型无效");
        }
        validateModelCapability(modelConfig, request, userId);

        String finalPrompt = buildFinalPrompt(
                request.getPrompt(),
                request.getAspectRatio(),
                mediaUrlResolver.toFullUrls(request.referenceImagesAsList()));

        String lockKey = FORM_LOCK_PREFIX + TASK_TYPE_FORM_EDIT_CHAT + ":" + request.getFormId();
        String lockToken = buildLockToken();
        boolean lockHeldByMe = tryAcquireLock(lockKey, lockToken);

        if (!lockHeldByMe) {
            if (hasActiveEditChatTaskInDb(request.getFormId())) {
                log.info("编辑弹窗生图并发拦截: formId={}, lockKey={}", request.getFormId(), lockKey);
                throw new RuntimeException("任务处理中");
            }
            Object existing = redisCache.getCacheObject(lockKey);
            if (Objects.isNull(existing)) {
                lockHeldByMe = tryAcquireLock(lockKey, lockToken);
                if (!lockHeldByMe) {
                    log.info("[FormEditChat] 锁过期后重抢被同瞬抢占: lockKey={}", lockKey);
                    throw new RuntimeException("任务处理中");
                }
            } else {
                String existingToken = String.valueOf(existing);
                if (!isLockStaleByAge(existingToken)) {
                    log.info("编辑弹窗生图抢锁失败但锁年龄未过宽限期, 视为真并发: formId={}, lockKey={}", request.getFormId(), lockKey);
                    throw new RuntimeException("任务处理中");
                }
                log.warn(
                        "[FormEditChat] 检测到 Redis 锁泄漏（年龄超限且 DB 无活跃任务），CAS 清理: lockKey={}, formId={}",
                        lockKey,
                        request.getFormId());
                if (!casDeleteIfMatch(lockKey, existingToken)) {
                    log.info("[FormEditChat] 僵尸锁 CAS 清理失败（锁已变化）, 视为真并发: lockKey={}", lockKey);
                    throw new RuntimeException("任务处理中");
                }
                lockHeldByMe = tryAcquireLock(lockKey, lockToken);
                if (!lockHeldByMe) {
                    log.info("[FormEditChat] 僵尸锁清理后再次被抢占: lockKey={}", lockKey);
                    throw new RuntimeException("任务处理中");
                }
            }
        }

        if (hasActiveEditChatTaskInDb(request.getFormId())) {
            safeReleaseLock(lockKey, lockToken);
            log.info("编辑弹窗生图抢锁后 DB 复核命中活跃任务, 拒绝并发: formId={}", request.getFormId());
            throw new RuntimeException("任务处理中");
        }

        try {
            return submitTask(request, userId, ctx, model, finalPrompt, lockKey, lockToken);
        } catch (RuntimeException e) {
            safeReleaseLock(lockKey, lockToken);
            throw e;
        }
    }

    @Override
    public BillingQuoteVO quoteEditChatImage(FormEditChatImageGenerateRequest request, Long userId) {
        validateBasicRequest(request, userId, false);
        EditChatContext ctx = loadAndValidateOwnership(request.getFormId(), userId);
        RightHandAiModel model = validateEditChatModel(request.getModelCode());
        AiModelConfigVo modelConfig = aiModelConfigService.selectForBusiness(
                model.getModelCode(), FUNC_CODE_IMAGE_EDIT, resolveImageCapability(request.referenceImagesAsList()));
        if (modelConfig == null) {
            throw new RuntimeException("模型无效");
        }
        validateModelCapability(modelConfig, request, userId);
        List<String> references = mediaUrlResolver.toFullUrls(request.referenceImagesAsList());
        String finalPrompt = buildFinalPrompt(request.getPrompt(), request.getAspectRatio(), references);
        MediaImageGenerateRequest mediaRequest = buildMediaRequest(
                userId,
                ctx.form,
                model.getModelCode(),
                finalPrompt,
                references,
                request.getAspectRatio(),
                request.getSize(),
                null);
        return mediaBillingQuoteService.quoteImage("FORM_EDIT_CHAT_IMAGE", mediaRequest, request.getImageCount());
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
            log.warn("编辑弹窗生图锁释放失败: key={}, msg={}", key, e.getMessage());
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
            log.warn("编辑弹窗生图僵尸锁 CAS 清理失败: key={}, msg={}", key, e.getMessage());
            return false;
        }
    }

    private boolean hasActiveEditChatTaskInDb(Long formId) {
        if (Objects.isNull(formId)) {
            return false;
        }
        String boundaryComma = "\"formId\":" + formId + ",";
        String boundaryEnd = "\"formId\":" + formId + "}";
        LambdaQueryWrapper<RightHandExtractTask> w = Wrappers.lambdaQuery();
        w.eq(RightHandExtractTask::getTaskType, TASK_TYPE_FORM_EDIT_CHAT)
                .in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_PROCESSING)
                .eq(RightHandExtractTask::getDelFlag, DEL_FLAG_NORMAL)
                .and(q -> q.like(RightHandExtractTask::getInputSnapshot, boundaryComma)
                        .or()
                        .like(RightHandExtractTask::getInputSnapshot, boundaryEnd));
        Long cnt = extractTaskService.getBaseMapper().selectCount(w);
        return Objects.nonNull(cnt) && cnt > 0;
    }

    private static class EditChatContext {
        RightHandRolePropSceneForm form;
        RightHandRolePropScene asset;
        RightHandComicProject project;
    }

    private static class FormImageSortBaseline {
        int baseCount;
        int maxEditSeq;
    }

    private FormImageSortBaseline resolveFormImageBaseline(Long formId) {
        LambdaQueryWrapper<RightHandRolePropSceneFormImage> existsQuery = Wrappers.lambdaQuery();
        existsQuery.eq(RightHandRolePropSceneFormImage::getFormId, formId);
        existsQuery.eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL);
        existsQuery.select(RightHandRolePropSceneFormImage::getId);
        List<RightHandRolePropSceneFormImage> existing = rpsFormImageService.list(existsQuery);
        FormImageSortBaseline baseline = new FormImageSortBaseline();
        baseline.baseCount = CollectionUtil.isNotEmpty(existing) ? existing.size() : 0;
        baseline.maxEditSeq = 0;

        LambdaQueryWrapper<RightHandRolePropSceneFormImage> allQuery = Wrappers.lambdaQuery();
        allQuery.eq(RightHandRolePropSceneFormImage::getFormId, formId);
        allQuery.select(RightHandRolePropSceneFormImage::getName);
        List<RightHandRolePropSceneFormImage> allRows = rpsFormImageService.list(allQuery);
        if (CollectionUtil.isNotEmpty(allRows)) {
            java.util.regex.Pattern editSuffix = java.util.regex.Pattern.compile("_编辑_(\\d+)$");
            for (RightHandRolePropSceneFormImage row : allRows) {
                String n = row.getName();
                if (StrUtil.isBlank(n)) {
                    continue;
                }
                java.util.regex.Matcher m = editSuffix.matcher(n);
                if (m.find()) {
                    try {
                        int seq = Integer.parseInt(m.group(1));
                        if (seq > baseline.maxEditSeq) {
                            baseline.maxEditSeq = seq;
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
        return baseline;
    }

    private static final class BatchAllFailedException extends RuntimeException {
        BatchAllFailedException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    @SuppressWarnings("unchecked")
    private String pickFirstFailMessage(List<Map<String, Object>> failedItems, String fallback) {
        if (CollectionUtil.isEmpty(failedItems)) {
            return fallback;
        }
        Object msg = failedItems.get(0).get("message");
        if (msg instanceof String s && StrUtil.isNotBlank(s)) {
            return s;
        }
        return fallback;
    }

    private void pushEditChatStepProgress(
            Long taskId,
            Long formId,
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
        String stepId = "edit_chat_" + processedCount + "_of_" + totalCount;
        String stepTitle = "已处理 " + progressText;

        int successCount = CollectionUtil.isEmpty(items) ? 0 : items.size();
        int failCount = CollectionUtil.isEmpty(failedItems) ? 0 : failedItems.size();

        Map<String, Object> extras = new LinkedHashMap<>();
        extras.put("taskType", TASK_TYPE_FORM_EDIT_CHAT);
        extras.put("status", TASK_STATUS_PROCESSING);
        extras.put("formId", formId);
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
                    taskId, "edit_chat_gen", progress, stepId, stepTitle, processedCount, totalCount, extras);
        } catch (Exception e) {
            log.warn("编辑弹窗生图progress推送异常: taskId={}, formId={}, {}/{}", taskId, formId, processedCount, totalCount);
        }
    }

    private String pickFirstUserFacingMessage(List<Map<String, Object>> failedItems, String fallback) {
        String raw = pickFirstFailMessage(failedItems, null);
        return sanitizeUserFacingError(raw, fallback);
    }

    private String sanitizeUserFacingError(String raw, String fallback) {
        String safe = StrUtil.isNotBlank(fallback) ? fallback : "生成失败";
        if (StrUtil.isBlank(raw)) {
            return safe;
        }
        String[] knownShort = new String[] {
            "图片生成失败", "图片生成超时", "图片生成被中断", "模型无效", "模型不符", "比例不符", "清晰度不符", "张数不合法", "参考图超限", "参考图缺失", "图片无效", "存储失败",
            "功能未开放", "任务处理中", "模板异常", "生成失败"
        };
        for (String keyword : knownShort) {
            if (raw.contains(keyword)) {
                return keyword;
            }
        }
        return TaskErrorPresentation.toUserMessage(raw, safe);
    }

    private void validateBasicRequest(
            FormEditChatImageGenerateRequest request, Long userId, boolean validateRemoteImage) {
        if (Objects.isNull(request)) {
            log.info("编辑弹窗生图失败，请求为空");
            throw new RuntimeException("参数异常");
        }
        if (Objects.isNull(request.getFormId())) {
            log.info("编辑弹窗生图失败，formId为空: userId={}", userId);
            throw new RuntimeException("形态不存在");
        }
        String genMode = normalizeGenMode(request.getGenMode());
        List<String> referenceImages = request.referenceImagesAsList();
        if (GEN_MODE_EDIT.equals(genMode) && CollectionUtil.isEmpty(referenceImages)) {
            log.info("编辑图片失败，编辑模式必须有参考图: formId={}, userId={}", request.getFormId(), userId);
            throw new RuntimeException("参考图不能空");
        }
        for (String url : referenceImages) {
            if (StrUtil.isBlank(url)) {
                log.info("形态图片创作失败，参考图URL为空: formId={}, userId={}", request.getFormId(), userId);
                throw new RuntimeException("图片无效");
            }
            String trimmed = url.trim();
            if (!mediaUrlResolver.isSiteImageUrl(trimmed)) {
                log.info(
                        "形态图片创作参考图非本站资源: scene=form_edit_chat, genMode={}, formId={}, userId={}, imageUrl={}",
                        genMode,
                        request.getFormId(),
                        userId,
                        trimmed);
                throw new RuntimeException("图片无效");
            }
            if (validateRemoteImage && !ImageUrlValidator.isValidRemoteImageUrl(mediaUrlResolver.toFullUrl(trimmed))) {
                log.info(
                        "形态图片创作参考图校验失败: scene=form_edit_chat, genMode={}, formId={}, userId={}, imageUrl={}",
                        genMode,
                        request.getFormId(),
                        userId,
                        trimmed);
                throw new RuntimeException("图片无效");
            }
        }

        if (StrUtil.isBlank(request.getPrompt())) {
            log.info("编辑弹窗生图失败，prompt为空: formId={}, userId={}", request.getFormId(), userId);
            throw new RuntimeException("提示词为空");
        }
        if (StrUtil.isBlank(request.getModelCode())) {
            log.info("编辑弹窗生图失败，modelCode为空: formId={}, userId={}", request.getFormId(), userId);
            throw new RuntimeException("模型不能空");
        }
        if (StrUtil.isBlank(request.getAspectRatio())) {
            log.info("编辑弹窗生图失败，aspectRatio为空: formId={}, userId={}", request.getFormId(), userId);
            throw new RuntimeException("比例不能空");
        }
        if (StrUtil.isBlank(request.getSize())) {
            log.info("编辑弹窗生图失败，size为空: formId={}, userId={}", request.getFormId(), userId);
            throw new RuntimeException("清晰度为空");
        }
        if (Objects.isNull(request.getImageCount())
                || request.getImageCount() < IMAGE_COUNT_MIN
                || request.getImageCount() > IMAGE_COUNT_MAX) {
            log.info(
                    "编辑弹窗生图失败，imageCount不合法: formId={}, userId={}, imageCount={}",
                    request.getFormId(),
                    userId,
                    request.getImageCount());
            throw new RuntimeException("张数不合法");
        }
    }

    private String normalizeGenMode(String rawGenMode) {
        String mode = StrUtil.trimToEmpty(rawGenMode).toLowerCase();
        if (GEN_MODE_EDIT.equals(mode) || GEN_MODE_CHAT.equals(mode)) {
            return mode;
        }
        log.info("形态图片创作失败，模式不合法: genMode={}", rawGenMode);
        throw new RuntimeException("模式不合法");
    }

    private EditChatContext loadAndValidateOwnership(Long formId, Long userId) {
        LambdaQueryWrapper<RightHandRolePropSceneForm> formQuery = Wrappers.lambdaQuery();
        formQuery.select(
                RightHandRolePropSceneForm::getId,
                RightHandRolePropSceneForm::getAssetId,
                RightHandRolePropSceneForm::getProjectId,
                RightHandRolePropSceneForm::getEpisodeId,
                RightHandRolePropSceneForm::getUserId,
                RightHandRolePropSceneForm::getName,
                RightHandRolePropSceneForm::getPromptText,
                RightHandRolePropSceneForm::getDelFlag);
        formQuery.eq(RightHandRolePropSceneForm::getId, formId);
        RightHandRolePropSceneForm form = rpsFormService.getOne(formQuery, false);
        if (Objects.isNull(form) || !Objects.equals(DEL_FLAG_NORMAL, form.getDelFlag())) {
            log.info("编辑弹窗生图失败，形态不存在: formId={}", formId);
            throw new RuntimeException("形态不存在");
        }
        if (!Objects.equals(userId, form.getUserId())) {
            log.info("编辑弹窗生图失败，形态不属于当前用户: formId={}, userId={}", formId, userId);
            throw new RuntimeException("形态不存在");
        }
        RightHandRolePropScene asset = rpsService.getById(form.getAssetId());
        if (Objects.isNull(asset)) {
            log.info("编辑弹窗生图失败，主资产不存在: assetId={}", form.getAssetId());
            throw new RuntimeException("资产不存在");
        }
        RightHandComicProject project = projectService.selectRightHandComicProjectById(asset.getProjectId());
        if (Objects.isNull(project)) {
            log.info("编辑弹窗生图失败，项目不存在: projectId={}", asset.getProjectId());
            throw new RuntimeException("项目不存在");
        }
        EditChatContext ctx = new EditChatContext();
        ctx.form = form;
        ctx.asset = asset;
        ctx.project = project;
        return ctx;
    }

    private RightHandAiModel validateEditChatModel(String modelCode) {
        return businessModelResolver.resolve(FUNC_CODE_IMAGE_EDIT, modelCode, "image");
    }

    private void validateModelCapability(
            AiModelConfigVo modelConfig, FormEditChatImageGenerateRequest request, Long userId) {
        String modelCode = modelConfig.getModelCode();
        Long formId = request.getFormId();

        CapabilityVO capability = parseCapabilityJsonStrict(modelConfig.getCapabilityJson(), modelCode, formId, userId);

        ModelCapabilityResolver.validateImageOutputSelection(modelConfig, request.getSize(), request.getAspectRatio());

        Integer maxOutput = modelConfig.getMaxOutputCount();
        if (Objects.isNull(maxOutput) || maxOutput <= 0) {
            log.info("编辑弹窗生图模型输出上限未配置: formId={}, userId={}, modelCode={}", formId, userId, modelCode);
            throw new RuntimeException("张数不合法");
        }
        int requestedCount = request.getImageCount();
        if (requestedCount < IMAGE_COUNT_MIN || requestedCount > IMAGE_COUNT_MAX) {
            log.info(
                    "编辑弹窗生图张数越界: formId={}, userId={}, modelCode={}, imageCount={}",
                    formId,
                    userId,
                    modelCode,
                    requestedCount);
            throw new RuntimeException("张数不合法");
        }
        if (requestedCount > maxOutput) {
            log.info(
                    "编辑弹窗生图张数超出模型上限: formId={}, userId={}, modelCode={}, imageCount={}, maxOutput={}",
                    formId,
                    userId,
                    modelCode,
                    requestedCount,
                    maxOutput);
            throw new RuntimeException("张数不合法");
        }

        int refCount = CollectionUtil.isEmpty(request.referenceImagesAsList())
                ? 0
                : request.referenceImagesAsList().size();
        Boolean supportsText = modelConfig.getSupportsTextInput();
        Boolean supportsImage = modelConfig.getSupportsImageInput();
        if (refCount == 0) {
            if (!Boolean.TRUE.equals(supportsText)) {
                log.info(
                        "编辑弹窗生图文生图输入能力缺失: scene=form_edit_chat, formId={}, userId={}, modelCode={}, referenceImageCount=0, supportsTextInput={}",
                        formId,
                        userId,
                        modelCode,
                        supportsText);
                throw new RuntimeException("模型不符");
            }
        } else {
            if (!Boolean.TRUE.equals(supportsImage)) {
                log.info(
                        "形态图片创作图片输入能力缺失: scene=form_edit_chat, formId={}, userId={}, modelCode={}, referenceImageCount={}, supportsImageInput={}",
                        formId,
                        userId,
                        modelCode,
                        refCount,
                        supportsImage);
                throw new RuntimeException("模型不符");
            }
        }
    }

    private CapabilityVO parseCapabilityJsonStrict(String json, String modelCode, Long formId, Long userId) {
        if (StrUtil.isBlank(json)) {
            log.info(
                    "编辑弹窗生图capabilityJson为空, 无法确认模型能力: scene=form_edit_chat, formId={}, userId={}, modelCode={}",
                    formId,
                    userId,
                    modelCode);
            throw new RuntimeException("模型不符");
        }
        try {
            CapabilityVO capability = OBJECT_MAPPER.readValue(json, CapabilityVO.class);
            if (Objects.isNull(capability)) {
                log.info(
                        "编辑弹窗生图capabilityJson解析为空: scene=form_edit_chat, formId={}, userId={}, modelCode={}",
                        formId,
                        userId,
                        modelCode);
                throw new RuntimeException("模型不符");
            }
            return capability;
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            log.info(
                    "编辑弹窗生图capabilityJson解析失败: scene=form_edit_chat, formId={}, userId={}, modelCode={}, err={}",
                    formId,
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

    private AssetExtractTaskVO submitTask(
            FormEditChatImageGenerateRequest request,
            Long userId,
            EditChatContext ctx,
            RightHandAiModel model,
            String finalPrompt,
            String lockKey,
            String lockToken) {
        RightHandRolePropSceneForm form = ctx.form;
        RightHandRolePropScene asset = ctx.asset;
        String modelCode = model.getModelCode();
        String aspectRatio = request.getAspectRatio().trim();
        String size = request.getSize().trim();
        int imageCount = request.getImageCount();
        List<String> referenceImages = new ArrayList<>();
        if (CollectionUtil.isNotEmpty(request.referenceImagesAsList())) {
            for (String url : request.referenceImagesAsList()) {
                if (StrUtil.isNotBlank(url)) {
                    referenceImages.add(mediaUrlResolver.toRelativePath(url.trim()));
                }
            }
        }

        RightHandExtractTask task = new RightHandExtractTask();
        task.setProjectId(form.getProjectId());
        task.setEpisodeId(form.getEpisodeId());
        task.setUserId(userId);
        task.setTaskType(TASK_TYPE_FORM_EDIT_CHAT);
        task.setModelCode(modelCode);
        try {
            Map<String, Object> inputMap = new LinkedHashMap<>();
            inputMap.put("formId", form.getId());
            inputMap.put("assetId", asset.getId());
            inputMap.put("assetType", asset.getAssetType());
            inputMap.put("genMode", normalizeGenMode(request.getGenMode()));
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
            task.setInputSnapshot("{\"formId\":" + form.getId() + "}");
        }
        task.setStatus(TASK_STATUS_PENDING);
        task.setTotalCount(0);
        task.setDelFlag(DEL_FLAG_NORMAL);
        task.setCreateTime(DateUtils.getNowDate());
        task.setCreateBy(String.valueOf(userId));
        extractTaskService.save(task);
        Long taskId = task.getId();

        Runnable editChatJob = () -> {
            String dispatchToken = taskQueueService.currentLocalDispatchToken(taskId);
            try {
                if (assetExtractService.isTaskCancelled(taskId)) {
                    log.info("编辑弹窗生图启动前检测到取消, 跳过执行: taskId={}, formId={}", taskId, form.getId());
                    if (updateTaskCancelled(taskId)) {
                        sseManager.sendCancelled(taskId, "用户取消");
                    }
                    return;
                }
                if (!updateTaskStatus(taskId, TASK_STATUS_PROCESSING, null, TASK_STATUS_PENDING)) {
                    log.warn("编辑弹窗生图任务已被其他线程处理, 跳过: taskId={}", taskId);
                    return;
                }
                assetExtractService.markTaskProcessing(taskId);
                if (assetExtractService.isTaskCancelled(taskId)) {
                    log.info("编辑弹窗生图进入PROCESSING后检测到取消, 跳过生成: taskId={}, formId={}", taskId, form.getId());
                    if (updateTaskCancelled(taskId)) {
                        sseManager.sendCancelled(taskId, "用户取消");
                    }
                    return;
                }

                List<Long> imageIds = new ArrayList<>();
                List<Map<String, Object>> items = new ArrayList<>();
                List<Map<String, Object>> failedItems = new ArrayList<>();
                Throwable firstFailure = null;
                FormImageSortBaseline baseline = resolveFormImageBaseline(form.getId());
                for (int i = 0; i < imageCount; i++) {
                    if (assetExtractService.isTaskCancelled(taskId)) {
                        log.info(
                                "编辑弹窗生图批次中途检测到取消: taskId={}, formId={}, done={}/{}",
                                taskId,
                                form.getId(),
                                i,
                                imageCount);
                        break;
                    }
                    try {
                        String imageUrl = generateSingleImage(
                                taskId,
                                userId,
                                form,
                                modelCode,
                                finalPrompt,
                                referenceImages,
                                aspectRatio,
                                size,
                                i + 1,
                                imageCount);
                        if (StrUtil.isBlank(imageUrl)) {
                            log.error("编辑弹窗生图单张为空: taskId={}, formId={}, index={}", taskId, form.getId(), i);
                            throw new RuntimeException("图片生成失败");
                        }
                        Long imageId = persistEditChatFormImage(
                                form, asset, imageUrl, finalPrompt, referenceImages, taskId, userId, baseline, i);
                        imageIds.add(imageId);
                        Map<String, Object> item = new LinkedHashMap<>();
                        item.put("imageId", imageId);
                        item.put("imageUrl", imageUrl);
                        items.add(item);
                        pushEditChatStepProgress(taskId, form.getId(), imageCount, i + 1, items, failedItems);
                    } catch (TaskCancelledException cancel) {
                        throw cancel;
                    } catch (Exception perItemEx) {
                        log.error(
                                "编辑弹窗生图单张失败: taskId={}, formId={}, index={}, err={}",
                                taskId,
                                form.getId(),
                                i,
                                perItemEx.getMessage(),
                                perItemEx);
                        Map<String, Object> failItem = new LinkedHashMap<>();
                        failItem.put("index", i + 1);
                        failItem.put(
                                "message",
                                TaskErrorPresentation.toUserMessage(modelCode, perItemEx.getMessage(), "生成失败"));
                        failedItems.add(failItem);
                        if (firstFailure == null) {
                            firstFailure = perItemEx;
                        }
                        pushEditChatStepProgress(taskId, form.getId(), imageCount, i + 1, items, failedItems);
                    }
                }

                if (CollectionUtil.isEmpty(imageIds)) {
                    if (!assetExtractService.isTaskCancelled(taskId)) {
                        log.error(
                                "编辑弹窗生图无任何结果: taskId={}, formId={}, failedItems={}", taskId, form.getId(), failedItems);
                        String userFacing = pickFirstUserFacingMessage(failedItems, "生成失败");
                        throw new BatchAllFailedException(userFacing, firstFailure);
                    }
                }

                Map<String, Object> resultMap = new LinkedHashMap<>();
                resultMap.put("formId", form.getId());
                resultMap.put("imageCount", imageIds.size());
                resultMap.put("imageIds", imageIds);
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
                                "编辑弹窗生图完成但检测到取消(resultData已保留): taskId={}, formId={}, imageIds={}",
                                taskId,
                                form.getId(),
                                imageIds);
                    } else {
                        log.info("编辑弹窗生图取消分支 CAS 未命中, 放弃发送 cancelled: taskId={}, formId={}", taskId, form.getId());
                    }
                    return;
                }

                if (updateTaskSuccess(taskId, imageIds.size(), resultJson)) {
                    sseManager.sendComplete(taskId, resultMap);
                    log.info("编辑弹窗生图完成: taskId={}, formId={}, imageIds={}", taskId, form.getId(), imageIds);
                } else {
                    log.info("编辑弹窗生图成功分支 CAS 未命中, 放弃发送 complete: taskId={}, formId={}", taskId, form.getId());
                }
            } catch (TaskCancelledException e) {
                log.info("编辑弹窗生图任务执行中被取消: taskId={}, formId={}", taskId, form.getId());
                if (updateTaskCancelled(taskId)) {
                    sseManager.sendCancelled(taskId, "用户取消");
                }
            } catch (Exception e) {
                log.error("编辑弹窗生图任务失败: taskId={}, formId={}", taskId, form.getId(), e);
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
        };
        boolean enqueued = taskQueueService.submitLocalTask(
                taskId,
                form.getProjectId(),
                form.getEpisodeId(),
                userId,
                modelCode,
                TASK_TYPE_FORM_EDIT_CHAT,
                editChatJob);
        if (!enqueued) {
            log.error("编辑弹窗生图入队失败: taskId={}, formId={}", taskId, form.getId());
            updateTaskFailed(taskId, "提交失败");
            safeReleaseLock(lockKey, lockToken);
            throw new RuntimeException("提交失败");
        }

        return AssetExtractTaskVO.builder()
                .taskId(taskId)
                .status(TASK_STATUS_PENDING)
                .build();
    }

    private String generateSingleImage(
            Long taskId,
            Long userId,
            RightHandRolePropSceneForm form,
            String modelCode,
            String finalPrompt,
            List<String> referenceImages,
            String aspectRatio,
            String size,
            int indexFrom1,
            int totalCount) {
        MediaImageGenerateRequest imageRequest = buildMediaRequest(
                userId, form, modelCode, finalPrompt, referenceImages, aspectRatio, size, taskId * 100L + indexFrom1);
        MediaTaskResponse imageResponse = mediaGenerationService.generateImage(imageRequest);
        return resolveSingleImageUrl(taskId, imageResponse);
    }

    private MediaImageGenerateRequest buildMediaRequest(
            Long userId,
            RightHandRolePropSceneForm form,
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
        imageRequest.setProjectId(form.getProjectId());
        imageRequest.setEpisodeId(form.getEpisodeId());

        AiModelConfigVo defaultModelConfig = aiModelConfigService.selectForBusiness(
                modelCode, FUNC_CODE_IMAGE_EDIT, resolveImageCapability(referenceImages));
        if (Objects.isNull(defaultModelConfig)) {
            log.error("编辑弹窗生图模型配置缺失: modelCode={}", modelCode);
            throw new RuntimeException("模型无效");
        }
        ModelCapabilityResolver.ImageSizeSpec sizeSpec =
                ModelCapabilityResolver.resolveImageSpec(defaultModelConfig, size, aspectRatio);

        Map<String, Object> options = new HashMap<>();
        if (CollectionUtil.isNotEmpty(referenceImages)) {
            List<String> fullRefs = mediaUrlResolver.toFullUrls(referenceImages);
            imageRequest.setReferenceImageUrl(fullRefs.get(0));
            options.put("referenceImages", new ArrayList<>(fullRefs));
        }
        if (StrUtil.isNotBlank(sizeSpec.aspectRatio())) {
            options.put("aspect_ratio", sizeSpec.aspectRatio());
        }
        options.put("force_single", true);
        imageRequest.setOptions(options);

        imageRequest.setSize(sizeSpec.size());
        imageRequest.setExpectedImageCount(1);
        imageRequest.setBizTaskId(bizTaskId);
        imageRequest.setBizTaskType(TASK_TYPE_FORM_EDIT_CHAT);

        imageRequest.setCapabilityCode(defaultModelConfig.getCapabilityCode());
        AgentModelDefault agentModel = new AgentModelDefault(modelCode);
        agentDefaultParamsApplier.applyToImage(agentModel, imageRequest, defaultModelConfig);

        return imageRequest;
    }

    private String resolveImageCapability(List<String> referenceImages) {
        return CollectionUtil.isEmpty(referenceImages) ? "text_to_image" : "image_to_image";
    }

    private static final class TaskCancelledException extends RuntimeException {
        TaskCancelledException() {
            super("用户取消");
        }
    }

    private String resolveSingleImageUrl(Long taskId, MediaTaskResponse imageResponse) {
        if (Objects.isNull(imageResponse)) {
            throw new RuntimeException("图片生成失败");
        }

        if (Objects.equals(TASK_STATUS_SUCCEEDED, imageResponse.getStatus())) {
            if (StrUtil.isBlank(imageResponse.getOssUrl())) {
                log.error("编辑弹窗生图同步成功但 ossUrl 为空: mediaTaskId={}", imageResponse.getTaskId());
                throw new RuntimeException("存储失败");
            }
            return imageResponse.getOssUrl();
        }
        if (!IMAGE_IN_PROGRESS_STATUSES.contains(imageResponse.getStatus())) {
            String errorMsg = imageResponse.getErrorMessage();
            log.error(
                    "编辑弹窗生图失败: mediaTaskId={}, status={}, error={}",
                    imageResponse.getTaskId(),
                    imageResponse.getStatus(),
                    errorMsg);
            throw mediaTaskFailure(imageResponse, "图片生成失败");
        }

        Long mediaTaskId = imageResponse.getTaskId();
        if (Objects.isNull(mediaTaskId)) {
            log.error("编辑弹窗生图异步任务缺少 taskId");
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
                log.info("编辑弹窗生图轮询期间检测到取消, 停止等待: taskId={}, mediaTaskId={}", taskId, mediaTaskId);
                throw new TaskCancelledException();
            }

            MediaTaskResponse polled = mediaGenerationService.queryTaskRefresh(mediaTaskId);
            if (Objects.isNull(polled)) {
                log.error("编辑弹窗生图轮询返回空: mediaTaskId={}", mediaTaskId);
                throw new RuntimeException("图片生成失败");
            }
            if (Objects.equals(TASK_STATUS_SUCCEEDED, polled.getStatus())) {
                if (StrUtil.isBlank(polled.getOssUrl())) {
                    log.warn("编辑弹窗生图成功但 ossUrl 暂空，等待下一轮持久化: mediaTaskId={}", mediaTaskId);
                    continue;
                }
                return polled.getOssUrl();
            }
            if (TASK_STATUS_FAILED.equals(polled.getStatus())) {
                String errorMsg = polled.getErrorMessage();
                log.error("编辑弹窗生图异步失败: mediaTaskId={}, error={}", mediaTaskId, errorMsg);
                throw mediaTaskFailure(polled, "图片生成失败");
            }
        }
        log.error("编辑弹窗生图异步超时: mediaTaskId={}, timeout={}s", mediaTaskId, IMAGE_POLL_TIMEOUT_SECONDS);
        throw new RuntimeException("图片生成超时");
    }

    private RuntimeException mediaTaskFailure(MediaTaskResponse response, String fallback) {
        String errorCode = response == null ? null : response.getErrorCode();
        if (StrUtil.isNotBlank(errorCode)) {
            try {
                return TaskErrorPresentation.fromCode(
                        TaskErrorCode.valueOf(errorCode), StrUtil.blankToDefault(response.getUserMessage(), fallback));
            } catch (IllegalArgumentException ignored) {
                log.warn("编辑弹窗生图收到未识别的媒体任务错误码: errorCode={}", errorCode);
            }
        }
        String errorMessage = response == null ? null : response.getErrorMessage();
        return TaskErrorPresentation.toServiceException(errorMessage, fallback);
    }

    private Long persistEditChatFormImage(
            RightHandRolePropSceneForm form,
            RightHandRolePropScene asset,
            String imageUrl,
            String finalPrompt,
            List<String> referenceImages,
            Long taskId,
            Long userId,
            FormImageSortBaseline baseline,
            int index) {
        int baseCount = Objects.nonNull(baseline) ? baseline.baseCount : 0;
        String referenceImagesJson = null;
        if (CollectionUtil.isNotEmpty(referenceImages)) {
            try {
                referenceImagesJson = OBJECT_MAPPER.writeValueAsString(referenceImages);
            } catch (Exception e) {
                log.warn("编辑弹窗生图参考图序列化失败: formId={}, taskId={}, err={}", form.getId(), taskId, e.getMessage());
            }
        }

        RightHandRolePropSceneFormImage img = new RightHandRolePropSceneFormImage();
        img.setFormId(form.getId());
        img.setAssetId(form.getAssetId());
        img.setProjectId(form.getProjectId());
        img.setEpisodeId(form.getEpisodeId());
        img.setUserId(userId);
        String baseName = StrUtil.isNotBlank(form.getName()) ? form.getName() : "形态";
        int editSeq = (Objects.nonNull(baseline) ? baseline.maxEditSeq : 0) + 1 + index;
        img.setName(baseName + "_编辑_" + editSeq);
        img.setImageUrl(imageUrl);
        img.setSourceType(FORM_IMAGE_SOURCE_TYPE_EDIT_CHAT);
        img.setDescriptionIndex(0);
        img.setPromptSnapshot(finalPrompt);
        img.setReferenceImages(referenceImagesJson);
        img.setBatchNo(Objects.nonNull(taskId) ? String.valueOf(taskId) : null);
        img.setSortOrder(baseCount + index);
        img.setImageStatus("completed");
        img.setDelFlag(DEL_FLAG_NORMAL);
        img.setCreateTime(DateUtils.getNowDate());
        img.setCreateBy(String.valueOf(userId));
        formImageSelectionService.saveGeneratedImage(img, userId, false);
        return img.getId();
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
            log.warn("编辑弹窗生图成功CAS未命中, 终态已被其他分支接管, 不再发送complete: taskId={}", taskId);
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
            log.warn("编辑弹窗生图失败CAS未命中, 终态已被其他分支接管, 不再发送error: taskId={}", taskId);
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
            log.warn("编辑弹窗生图取消CAS未命中, 终态已被其他分支接管, 不再发送cancelled: taskId={}", taskId);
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
            log.warn("编辑弹窗生图取消(保留结果)CAS未命中, 终态已被其他分支接管, 不再发送cancelled: taskId={}", taskId);
            return false;
        }
        return true;
    }
}
