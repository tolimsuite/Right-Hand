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
import cn.tolim.righthand.support.i18n.Messages;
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
        log.info(Messages.get("log.application_core.rps.service.impl.form_edit_chat_image_service_impl.1"));
        editChatExecutor.shutdown();
        try {
            if (!editChatExecutor.awaitTermination(30, TimeUnit.SECONDS)) {
                editChatExecutor.shutdownNow();
                log.warn(Messages.get("log.application_core.rps.service.impl.form_edit_chat_image_service_impl.2"));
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
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.3", model.getModelCode()));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.1"));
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
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.4",
                        request.getFormId(),
                        lockKey));
                throw new RuntimeException(
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.8"));
            }
            Object existing = redisCache.getCacheObject(lockKey);
            if (Objects.isNull(existing)) {
                lockHeldByMe = tryAcquireLock(lockKey, lockToken);
                if (!lockHeldByMe) {
                    log.info(Messages.get(
                            "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.5", lockKey));
                    throw new RuntimeException(
                            Messages.get("error.application_core.media.service.impl.media_generation_service_impl.8"));
                }
            } else {
                String existingToken = String.valueOf(existing);
                if (!isLockStaleByAge(existingToken)) {
                    log.info(Messages.get(
                            "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.6",
                            request.getFormId(),
                            lockKey));
                    throw new RuntimeException(
                            Messages.get("error.application_core.media.service.impl.media_generation_service_impl.8"));
                }
                log.warn(Messages.get(
                        "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.7",
                        lockKey,
                        request.getFormId()));
                if (!casDeleteIfMatch(lockKey, existingToken)) {
                    log.info(Messages.get(
                            "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.8", lockKey));
                    throw new RuntimeException(
                            Messages.get("error.application_core.media.service.impl.media_generation_service_impl.8"));
                }
                lockHeldByMe = tryAcquireLock(lockKey, lockToken);
                if (!lockHeldByMe) {
                    log.info(Messages.get(
                            "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.9", lockKey));
                    throw new RuntimeException(
                            Messages.get("error.application_core.media.service.impl.media_generation_service_impl.8"));
                }
            }
        }

        if (hasActiveEditChatTaskInDb(request.getFormId())) {
            safeReleaseLock(lockKey, lockToken);
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.10", request.getFormId()));
            throw new RuntimeException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.8"));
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
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.1"));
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
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.11", key, e.getMessage()));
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
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.12", key, e.getMessage()));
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
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.13",
                    taskId,
                    formId,
                    processedCount,
                    totalCount));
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
            log.info(Messages.get("log.application_core.rps.service.impl.form_edit_chat_image_service_impl.14"));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.2"));
        }
        if (Objects.isNull(request.getFormId())) {
            log.info(
                    Messages.get("log.application_core.rps.service.impl.form_edit_chat_image_service_impl.15", userId));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.44"));
        }
        String genMode = normalizeGenMode(request.getGenMode());
        List<String> referenceImages = request.referenceImagesAsList();
        if (GEN_MODE_EDIT.equals(genMode) && CollectionUtil.isEmpty(referenceImages)) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.16",
                    request.getFormId(),
                    userId));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.3"));
        }
        for (String url : referenceImages) {
            if (StrUtil.isBlank(url)) {
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.17",
                        request.getFormId(),
                        userId));
                throw new RuntimeException(
                        Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.4"));
            }
            String trimmed = url.trim();
            if (!mediaUrlResolver.isSiteImageUrl(trimmed)) {
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.18",
                        genMode,
                        request.getFormId(),
                        userId,
                        trimmed));
                throw new RuntimeException(
                        Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.4"));
            }
            if (validateRemoteImage && !ImageUrlValidator.isValidRemoteImageUrl(mediaUrlResolver.toFullUrl(trimmed))) {
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.19",
                        genMode,
                        request.getFormId(),
                        userId,
                        trimmed));
                throw new RuntimeException(
                        Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.4"));
            }
        }

        if (StrUtil.isBlank(request.getPrompt())) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.20",
                    request.getFormId(),
                    userId));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.5"));
        }
        if (StrUtil.isBlank(request.getModelCode())) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.21",
                    request.getFormId(),
                    userId));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.6"));
        }
        if (StrUtil.isBlank(request.getAspectRatio())) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.22",
                    request.getFormId(),
                    userId));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.7"));
        }
        if (StrUtil.isBlank(request.getSize())) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.23",
                    request.getFormId(),
                    userId));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.8"));
        }
        if (Objects.isNull(request.getImageCount())
                || request.getImageCount() < IMAGE_COUNT_MIN
                || request.getImageCount() > IMAGE_COUNT_MAX) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.24",
                    request.getFormId(),
                    userId,
                    request.getImageCount()));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.9"));
        }
    }

    private String normalizeGenMode(String rawGenMode) {
        String mode = StrUtil.trimToEmpty(rawGenMode).toLowerCase();
        if (GEN_MODE_EDIT.equals(mode) || GEN_MODE_CHAT.equals(mode)) {
            return mode;
        }
        log.info(
                Messages.get("log.application_core.rps.service.impl.form_edit_chat_image_service_impl.25", rawGenMode));
        throw new RuntimeException(
                Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.10"));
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
            log.info(
                    Messages.get("log.application_core.rps.service.impl.form_edit_chat_image_service_impl.26", formId));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.44"));
        }
        if (!Objects.equals(userId, form.getUserId())) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.27", formId, userId));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.44"));
        }
        RightHandRolePropScene asset = rpsService.getById(form.getAssetId());
        if (Objects.isNull(asset)) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.28", form.getAssetId()));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.42"));
        }
        RightHandComicProject project = projectService.selectRightHandComicProjectById(asset.getProjectId());
        if (Objects.isNull(project)) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.29",
                    asset.getProjectId()));
            throw new RuntimeException(Messages.get("error.application_core.agent.agent_model_resolver.1"));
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
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.30",
                    formId,
                    userId,
                    modelCode));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.9"));
        }
        int requestedCount = request.getImageCount();
        if (requestedCount < IMAGE_COUNT_MIN || requestedCount > IMAGE_COUNT_MAX) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.31",
                    formId,
                    userId,
                    modelCode,
                    requestedCount));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.9"));
        }
        if (requestedCount > maxOutput) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.32",
                    formId,
                    userId,
                    modelCode,
                    requestedCount,
                    maxOutput));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.9"));
        }

        int refCount = CollectionUtil.isEmpty(request.referenceImagesAsList())
                ? 0
                : request.referenceImagesAsList().size();
        Boolean supportsText = modelConfig.getSupportsTextInput();
        Boolean supportsImage = modelConfig.getSupportsImageInput();
        if (refCount == 0) {
            if (!Boolean.TRUE.equals(supportsText)) {
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.33",
                        formId,
                        userId,
                        modelCode,
                        supportsText));
                throw new RuntimeException(
                        Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.11"));
            }
        } else {
            if (!Boolean.TRUE.equals(supportsImage)) {
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.34",
                        formId,
                        userId,
                        modelCode,
                        refCount,
                        supportsImage));
                throw new RuntimeException(
                        Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.11"));
            }
        }
    }

    private CapabilityVO parseCapabilityJsonStrict(String json, String modelCode, Long formId, Long userId) {
        if (StrUtil.isBlank(json)) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.35",
                    formId,
                    userId,
                    modelCode));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.11"));
        }
        try {
            CapabilityVO capability = OBJECT_MAPPER.readValue(json, CapabilityVO.class);
            if (Objects.isNull(capability)) {
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.36",
                        formId,
                        userId,
                        modelCode));
                throw new RuntimeException(
                        Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.11"));
            }
            return capability;
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.37",
                    formId,
                    userId,
                    modelCode,
                    e.getMessage()));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.11"));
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
                    log.info(Messages.get(
                            "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.38",
                            taskId,
                            form.getId()));
                    if (updateTaskCancelled(taskId)) {
                        sseManager.sendCancelled(
                                taskId,
                                Messages.get(
                                        "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
                    }
                    return;
                }
                if (!updateTaskStatus(taskId, TASK_STATUS_PROCESSING, null, TASK_STATUS_PENDING)) {
                    log.warn(Messages.get(
                            "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.39", taskId));
                    return;
                }
                assetExtractService.markTaskProcessing(taskId);
                if (assetExtractService.isTaskCancelled(taskId)) {
                    log.info(Messages.get(
                            "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.40",
                            taskId,
                            form.getId()));
                    if (updateTaskCancelled(taskId)) {
                        sseManager.sendCancelled(
                                taskId,
                                Messages.get(
                                        "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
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
                        log.info(Messages.get(
                                "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.41",
                                taskId,
                                form.getId(),
                                i,
                                imageCount));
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
                            log.error(Messages.get(
                                    "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.42",
                                    taskId,
                                    form.getId(),
                                    i));
                            throw new RuntimeException(Messages.get(
                                    "error.application_core.rps.service.impl.asset_extract_service_impl.46"));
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
                                Messages.get(
                                        "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.43",
                                        taskId,
                                        form.getId(),
                                        i,
                                        perItemEx.getMessage()),
                                perItemEx);
                        Map<String, Object> failItem = new LinkedHashMap<>();
                        failItem.put("index", i + 1);
                        failItem.put(
                                "message",
                                TaskErrorPresentation.toUserMessage(
                                        modelCode,
                                        perItemEx.getMessage(),
                                        Messages.get(
                                                "error.application_core.rps.service.impl.rps_form_image_business_service_impl.3")));
                        failedItems.add(failItem);
                        if (firstFailure == null) {
                            firstFailure = perItemEx;
                        }
                        pushEditChatStepProgress(taskId, form.getId(), imageCount, i + 1, items, failedItems);
                    }
                }

                if (CollectionUtil.isEmpty(imageIds)) {
                    if (!assetExtractService.isTaskCancelled(taskId)) {
                        log.error(Messages.get(
                                "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.44",
                                taskId,
                                form.getId(),
                                failedItems));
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
                        sseManager.sendCancelled(
                                taskId,
                                Messages.get(
                                        "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
                        log.info(Messages.get(
                                "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.45",
                                taskId,
                                form.getId(),
                                imageIds));
                    } else {
                        log.info(Messages.get(
                                "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.46",
                                taskId,
                                form.getId()));
                    }
                    return;
                }

                if (updateTaskSuccess(taskId, imageIds.size(), resultJson)) {
                    sseManager.sendComplete(taskId, resultMap);
                    log.info(Messages.get(
                            "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.47",
                            taskId,
                            form.getId(),
                            imageIds));
                } else {
                    log.info(Messages.get(
                            "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.48",
                            taskId,
                            form.getId()));
                }
            } catch (TaskCancelledException e) {
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.49",
                        taskId,
                        form.getId()));
                if (updateTaskCancelled(taskId)) {
                    sseManager.sendCancelled(
                            taskId,
                            Messages.get(
                                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
                }
            } catch (Exception e) {
                log.error(
                        Messages.get(
                                "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.50",
                                taskId,
                                form.getId()),
                        e);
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
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.51",
                    taskId,
                    form.getId()));
            updateTaskFailed(
                    taskId,
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.12"));
            safeReleaseLock(lockKey, lockToken);
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.12"));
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
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.3", modelCode));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.1"));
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
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.46"));
        }

        if (Objects.equals(TASK_STATUS_SUCCEEDED, imageResponse.getStatus())) {
            if (StrUtil.isBlank(imageResponse.getOssUrl())) {
                log.error(Messages.get(
                        "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.52",
                        imageResponse.getTaskId()));
                throw new RuntimeException(
                        Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.13"));
            }
            return imageResponse.getOssUrl();
        }
        if (!IMAGE_IN_PROGRESS_STATUSES.contains(imageResponse.getStatus())) {
            String errorMsg = imageResponse.getErrorMessage();
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.53",
                    imageResponse.getTaskId(),
                    imageResponse.getStatus(),
                    errorMsg));
            throw mediaTaskFailure(
                    imageResponse,
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.46"));
        }

        Long mediaTaskId = imageResponse.getTaskId();
        if (Objects.isNull(mediaTaskId)) {
            log.error(Messages.get("log.application_core.rps.service.impl.form_edit_chat_image_service_impl.54"));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.46"));
        }

        long deadline = System.currentTimeMillis() + IMAGE_POLL_TIMEOUT_SECONDS * 1000L;
        while (System.currentTimeMillis() < deadline) {
            try {
                Thread.sleep(IMAGE_POLL_INTERVAL_SECONDS * 1000L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException(
                        Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.64"));
            }

            if (assetExtractService.isTaskCancelled(taskId)) {
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.55",
                        taskId,
                        mediaTaskId));
                throw new TaskCancelledException();
            }

            MediaTaskResponse polled = mediaGenerationService.queryTaskRefresh(mediaTaskId);
            if (Objects.isNull(polled)) {
                log.error(Messages.get(
                        "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.56", mediaTaskId));
                throw new RuntimeException(
                        Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.46"));
            }
            if (Objects.equals(TASK_STATUS_SUCCEEDED, polled.getStatus())) {
                if (StrUtil.isBlank(polled.getOssUrl())) {
                    log.warn(Messages.get(
                            "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.57", mediaTaskId));
                    continue;
                }
                return polled.getOssUrl();
            }
            if (TASK_STATUS_FAILED.equals(polled.getStatus())) {
                String errorMsg = polled.getErrorMessage();
                log.error(Messages.get(
                        "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.58",
                        mediaTaskId,
                        errorMsg));
                throw mediaTaskFailure(
                        polled, Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.46"));
            }
        }
        log.error(Messages.get(
                "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.59",
                mediaTaskId,
                IMAGE_POLL_TIMEOUT_SECONDS));
        throw new RuntimeException(
                Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.65"));
    }

    private RuntimeException mediaTaskFailure(MediaTaskResponse response, String fallback) {
        String errorCode = response == null ? null : response.getErrorCode();
        if (StrUtil.isNotBlank(errorCode)) {
            try {
                return TaskErrorPresentation.fromCode(
                        TaskErrorCode.valueOf(errorCode), StrUtil.blankToDefault(response.getUserMessage(), fallback));
            } catch (IllegalArgumentException ignored) {
                log.warn(Messages.get(
                        "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.60", errorCode));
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
                log.warn(Messages.get(
                        "log.application_core.rps.service.impl.form_edit_chat_image_service_impl.61",
                        form.getId(),
                        taskId,
                        e.getMessage()));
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
            log.warn(
                    Messages.get("log.application_core.rps.service.impl.form_edit_chat_image_service_impl.62", taskId));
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
            log.warn(
                    Messages.get("log.application_core.rps.service.impl.form_edit_chat_image_service_impl.63", taskId));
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
                .set(
                        RightHandExtractTask::getErrorDetailJson,
                        TaskErrorSnapshot.fromMessage(
                                Messages.get(
                                        "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6")));
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        int rows = extractTaskService.getBaseMapper().update(null, update);
        if (rows == 0) {
            log.warn(
                    Messages.get("log.application_core.rps.service.impl.form_edit_chat_image_service_impl.64", taskId));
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
            log.warn(
                    Messages.get("log.application_core.rps.service.impl.form_edit_chat_image_service_impl.65", taskId));
            return false;
        }
        return true;
    }
}
