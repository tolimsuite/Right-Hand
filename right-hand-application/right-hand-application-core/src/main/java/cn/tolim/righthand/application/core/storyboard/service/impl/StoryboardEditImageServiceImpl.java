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
import cn.tolim.righthand.support.i18n.Messages;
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
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.1",
                    model.getModelCode()));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.1"));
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
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.2",
                        request.getStoryboardId(),
                        lockKey));
                throw new RuntimeException(
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.8"));
            }
            Object existing = redisCache.getCacheObject(lockKey);
            if (Objects.isNull(existing)) {
                lockHeldByMe = tryAcquireLock(lockKey, lockToken);
                if (!lockHeldByMe) {
                    log.info(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.3",
                            lockKey));
                    throw new RuntimeException(
                            Messages.get("error.application_core.media.service.impl.media_generation_service_impl.8"));
                }
            } else {
                String existingToken = String.valueOf(existing);
                if (!isLockStaleByAge(existingToken)) {
                    log.info(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.4",
                            request.getStoryboardId(),
                            lockKey));
                    throw new RuntimeException(
                            Messages.get("error.application_core.media.service.impl.media_generation_service_impl.8"));
                }
                log.warn(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.5",
                        lockKey,
                        request.getStoryboardId()));
                if (!casDeleteIfMatch(lockKey, existingToken)) {
                    log.info(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.6",
                            lockKey));
                    throw new RuntimeException(
                            Messages.get("error.application_core.media.service.impl.media_generation_service_impl.8"));
                }
                lockHeldByMe = tryAcquireLock(lockKey, lockToken);
                if (!lockHeldByMe) {
                    log.info(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.7",
                            lockKey));
                    throw new RuntimeException(
                            Messages.get("error.application_core.media.service.impl.media_generation_service_impl.8"));
                }
            }
        }

        if (hasActiveTaskInDb(request.getStoryboardId())) {
            safeReleaseLock(lockKey, lockToken);
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.8",
                    request.getStoryboardId()));
            throw new RuntimeException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.8"));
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
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.1"));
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
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.9",
                    key,
                    e.getMessage()));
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
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.10",
                    key,
                    e.getMessage()));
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
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.11", userId));
            throw new RuntimeException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.1"));
        }
    }

    private void validateBasicRequest(
            StoryboardEditImageGenerateRequest request, Long userId, boolean validateRemoteImage) {
        if (Objects.isNull(request)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.12", userId));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.2"));
        }
        if (Objects.isNull(request.getStoryboardId())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.13", userId));
            throw new RuntimeException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.5"));
        }
        List<String> refs = request.referenceImagesAsList();
        if (CollectionUtil.isEmpty(refs) || refs.size() != 1) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.14",
                    request.getStoryboardId(),
                    refs == null ? 0 : refs.size()));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_multi_view_image_service_impl.1"));
        }
        String url = refs.get(0).trim();
        if (StrUtil.isBlank(url) || !mediaUrlResolver.isSiteImageUrl(url)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.15",
                    request.getStoryboardId(),
                    url));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.4"));
        }
        String fullUrl = mediaUrlResolver.toFullUrl(url);
        if (validateRemoteImage && !ImageUrlValidator.isValidRemoteImageUrl(fullUrl)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.16",
                    request.getStoryboardId(),
                    fullUrl));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.4"));
        }
        if (StrUtil.isBlank(request.getPrompt())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.17",
                    request.getStoryboardId()));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.5"));
        }
        if (StrUtil.isBlank(request.getModelCode())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.18",
                    request.getStoryboardId()));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.6"));
        }
        if (StrUtil.isBlank(request.getAspectRatio())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.19",
                    request.getStoryboardId()));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.7"));
        }
        if (StrUtil.isBlank(request.getSize())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.20",
                    request.getStoryboardId()));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.8"));
        }
        if (Objects.isNull(request.getImageCount())
                || request.getImageCount() < IMAGE_COUNT_MIN
                || request.getImageCount() > IMAGE_COUNT_MAX) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.21",
                    request.getStoryboardId(),
                    request.getImageCount()));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.9"));
        }
    }

    private RightHandStoryboard loadAndCheckStoryboard(Long storyboardId, Long userId) {
        RightHandStoryboard storyboard = rightHandStoryboardService
                .list(Wrappers.<RightHandStoryboard>lambdaQuery()
                        .select(
                                RightHandStoryboard::getId,
                                RightHandStoryboard::getProjectId,
                                RightHandStoryboard::getEpisodeId,
                                RightHandStoryboard::getUserId,
                                RightHandStoryboard::getDelFlag)
                        .eq(RightHandStoryboard::getId, storyboardId)
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(storyboard) || !DEL_FLAG_NORMAL.equals(storyboard.getDelFlag())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.22",
                    storyboardId));
            throw new RuntimeException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.5"));
        }
        if (!Objects.equals(userId, storyboard.getUserId())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.23",
                    storyboardId,
                    storyboard.getUserId(),
                    userId));
            throw new RuntimeException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.3"));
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
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.24",
                    storyboardId,
                    modelCode));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.9"));
        }
        if (request.getImageCount() > maxOutput) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.25",
                    storyboardId,
                    modelCode,
                    request.getImageCount(),
                    maxOutput));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.9"));
        }

        Boolean supportsImage = modelConfig.getSupportsImageInput();
        if (!Boolean.TRUE.equals(supportsImage)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.26",
                    storyboardId,
                    modelCode));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.11"));
        }
    }

    private CapabilityVO parseCapabilityJsonStrict(String json, String modelCode, Long storyboardId, Long userId) {
        if (StrUtil.isBlank(json)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.27",
                    storyboardId,
                    userId,
                    modelCode));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.11"));
        }
        try {
            CapabilityVO capability = OBJECT_MAPPER.readValue(json, CapabilityVO.class);
            if (Objects.isNull(capability)) {
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.28",
                        storyboardId,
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
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.29",
                    storyboardId,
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
            log.warn(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.30",
                            storyboard.getId()),
                    e);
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
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.31",
                    taskId,
                    storyboard.getId()));
            updateTaskFailed(
                    taskId,
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.12"));
            safeReleaseLock(lockKey, lockToken);
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.12"));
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
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.32",
                        taskId,
                        storyboard.getId()));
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
                        "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.33", taskId));
                return;
            }
            assetExtractService.markTaskProcessing(taskId);
            if (assetExtractService.isTaskCancelled(taskId)) {
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.34",
                        taskId,
                        storyboard.getId()));
                if (updateTaskCancelled(taskId)) {
                    sseManager.sendCancelled(
                            taskId,
                            Messages.get(
                                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
                }
                return;
            }

            List<Long> recordIds = new ArrayList<>();
            List<Map<String, Object>> items = new ArrayList<>();
            List<Map<String, Object>> failedItems = new ArrayList<>();
            Throwable firstFailure = null;

            for (int i = 0; i < imageCount; i++) {
                if (assetExtractService.isTaskCancelled(taskId)) {
                    log.info(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.35",
                            taskId,
                            storyboard.getId(),
                            i,
                            imageCount));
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
                        log.error(Messages.get(
                                "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.36",
                                taskId,
                                storyboard.getId(),
                                i));
                        throw new RuntimeException(
                                Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.46"));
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
                            Messages.get(
                                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.37",
                                    taskId,
                                    storyboard.getId(),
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
                    pushStepProgress(taskId, storyboard.getId(), imageCount, i + 1, items, failedItems);
                }
            }

            if (CollectionUtil.isEmpty(recordIds)) {
                if (!assetExtractService.isTaskCancelled(taskId)) {
                    log.error(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.38",
                            taskId,
                            storyboard.getId(),
                            failedItems));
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
                    sseManager.sendCancelled(
                            taskId,
                            Messages.get(
                                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
                    log.info(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.39",
                            taskId,
                            storyboard.getId(),
                            recordIds));
                }
                return;
            }

            if (updateTaskSuccess(taskId, recordIds.size(), resultJson)) {
                sseManager.sendComplete(taskId, resultMap);
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.40",
                        taskId,
                        storyboard.getId(),
                        recordIds));
            }
        } catch (TaskCancelledException e) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.41",
                    taskId,
                    storyboard.getId()));
            if (updateTaskCancelled(taskId)) {
                sseManager.sendCancelled(
                        taskId,
                        Messages.get(
                                "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
            }
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.42",
                            taskId,
                            storyboard.getId()),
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
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.1", modelCode));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.1"));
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
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.46"));
        }
        if (Objects.equals(TASK_STATUS_SUCCEEDED, imageResponse.getStatus())) {
            if (StrUtil.isBlank(imageResponse.getOssUrl())) {
                log.error(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.43",
                        imageResponse.getTaskId()));
                throw new RuntimeException(
                        Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.13"));
            }
            return imageResponse.getOssUrl();
        }
        if (!IMAGE_IN_PROGRESS_STATUSES.contains(imageResponse.getStatus())) {
            String errorMsg = imageResponse.getErrorMessage();
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.44",
                    imageResponse.getTaskId(),
                    imageResponse.getStatus(),
                    errorMsg));
            throw mediaTaskFailure(
                    imageResponse,
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.46"));
        }

        Long mediaTaskId = imageResponse.getTaskId();
        if (Objects.isNull(mediaTaskId)) {
            log.error(
                    Messages.get("log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.45"));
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
                        "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.46",
                        taskId,
                        mediaTaskId));
                throw new TaskCancelledException();
            }
            MediaTaskResponse polled = mediaGenerationService.queryTaskRefresh(mediaTaskId);
            if (Objects.isNull(polled)) {
                log.error(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.47",
                        mediaTaskId));
                throw new RuntimeException(
                        Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.46"));
            }
            if (Objects.equals(TASK_STATUS_SUCCEEDED, polled.getStatus())) {
                if (StrUtil.isBlank(polled.getOssUrl())) {
                    log.warn(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.48",
                            mediaTaskId));
                    continue;
                }
                return polled.getOssUrl();
            }
            if (TASK_STATUS_FAILED.equals(polled.getStatus())) {
                String errorMsg = polled.getErrorMessage();
                log.error(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.49",
                        mediaTaskId,
                        errorMsg));
                throw mediaTaskFailure(
                        polled, Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.46"));
            }
        }
        log.error(Messages.get(
                "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.50",
                mediaTaskId,
                IMAGE_POLL_TIMEOUT_SECONDS));
        throw new RuntimeException(
                Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.65"));
    }

    private RuntimeException mediaTaskFailure(MediaTaskResponse response, String fallback) {
        String errorCode = response == null ? null : response.getErrorCode();
        if (StrUtil.isNotBlank(errorCode)) {
            try {
                String userMessage = StrUtil.blankToDefault(response.getUserMessage(), fallback);
                return TaskErrorPresentation.fromCode(TaskErrorCode.valueOf(errorCode), userMessage);
            } catch (IllegalArgumentException ignored) {
                log.warn(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.51",
                        errorCode));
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
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.52",
                    taskId,
                    storyboardId,
                    processedCount,
                    totalCount));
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
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.53", taskId));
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
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.54", taskId));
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
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.55", taskId));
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
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.56", taskId));
            return false;
        }
        return true;
    }
}
