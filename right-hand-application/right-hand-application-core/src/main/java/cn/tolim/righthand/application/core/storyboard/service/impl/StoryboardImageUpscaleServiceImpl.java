package cn.tolim.righthand.application.core.storyboard.service.impl;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.agent.AgentDefaultParamsApplier;
import cn.tolim.righthand.application.core.agent.AgentModelDefault;
import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.common.error.TaskErrorPresentation;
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
import cn.tolim.righthand.application.core.rps.dto.AssetExtractTaskVO;
import cn.tolim.righthand.application.core.rps.service.IAssetExtractService;
import cn.tolim.righthand.application.core.rps.sse.AssetExtractSseManager;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardImageUpscaleRequest;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardImageUpscaleService;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.HashMap;
import java.util.LinkedHashMap;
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
public class StoryboardImageUpscaleServiceImpl implements IStoryboardImageUpscaleService {
    private static final String DEL_FLAG_NORMAL = "0";
    private static final String STATUS_NORMAL = "0";
    private static final String MODEL_TYPE_IMAGE = "image";

    private static final String TASK_STATUS_PENDING = "PENDING";
    private static final String TASK_STATUS_PROCESSING = "PROCESSING";
    private static final String TASK_STATUS_SUCCEEDED = "SUCCEEDED";
    private static final String TASK_STATUS_FAILED = "FAILED";
    private static final String TASK_STATUS_CANCELLED = "CANCELLED";

    private static final String TASK_TYPE_STORYBOARD_IMAGE_UPSCALE = "storyboard_image_upscale";

    private static final String FUNC_CODE_IMAGE_UPSCALE = "image_upscale";

    private static final String GEN_TYPE_IMAGE = "image";
    private static final String GEN_TYPE_GRID = "grid";

    private static final String UPSCALE_FALLBACK_PROMPT = "高清增强，保持原图内容不变";

    private static final Set<String> IMAGE_IN_PROGRESS_STATUSES =
            Set.of("INIT", "PENDING", "QUEUED", "PROCESSING", "WAIT_POLL", "WAIT_CALLBACK");

    private static final String FORM_LOCK_PREFIX = "asset:form:lock:";
    private static final long FORM_LOCK_TTL_SECONDS = 10L * 60L;

    private static final long IMAGE_POLL_TIMEOUT_SECONDS = 180L;
    private static final long IMAGE_POLL_INTERVAL_SECONDS = 5L;

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Autowired
    private RedisCache redisCache;

    @Autowired
    private IRightHandExtractTaskService extractTaskService;

    @Autowired
    private IRightHandGenRecordService rightHandGenRecordService;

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
    private AgentDefaultParamsApplier agentDefaultParamsApplier;

    @Autowired
    private IAssetExtractService assetExtractService;

    @Autowired
    private cn.tolim.righthand.application.core.rps.queue.TaskQueueService taskQueueService;

    @Autowired
    private AssetExtractSseManager sseManager;

    @Autowired
    private cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver mediaUrlResolver;

    @Override
    public AssetExtractTaskVO upscaleStoryboardImage(StoryboardImageUpscaleRequest request, Long userId) {
        if (Objects.isNull(userId) || userId <= 0) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.1", userId));
            throw new RuntimeException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_edit_image_service_impl.1"));
        }
        if (Objects.isNull(request) || Objects.isNull(request.getGenRecordId())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.2"));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.2"));
        }
        if (StrUtil.isBlank(request.getModelCode())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.3",
                    request.getGenRecordId()));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.6"));
        }

        RightHandGenRecord record = loadAndCheckRecord(request.getGenRecordId(), userId);

        RightHandStoryboard storyboard = loadAndCheckStoryboard(record.getStoryboardId(), userId);

        RightHandAiModel model = validateModelInPool(request.getModelCode());

        AiModelConfigVo modelConfig =
                aiModelConfigService.selectForBusiness(model.getModelCode(), FUNC_CODE_IMAGE_UPSCALE, null);
        String resolvedResolution = ModelCapabilityResolver.resolveSize(modelConfig, request.getResolution());

        String lockKey = FORM_LOCK_PREFIX + TASK_TYPE_STORYBOARD_IMAGE_UPSCALE + ":" + record.getId();
        String lockToken = IdUtil.fastSimpleUUID();
        Boolean locked = redisCache
                .redisTemplate
                .opsForValue()
                .setIfAbsent(lockKey, lockToken, FORM_LOCK_TTL_SECONDS, TimeUnit.SECONDS);
        if (locked == null || !locked) {
            throw new RuntimeException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.8"));
        }

        Long taskId = null;
        try {
            taskId = createExtractTask(record, storyboard, userId, model.getModelCode(), resolvedResolution);

            String referenceUrl = mediaUrlResolver.toFullUrl(record.getFileUrl());
            String resolution = resolvedResolution;
            String modelCode = model.getModelCode();
            Long modelId = model.getId();
            Long finalTaskId = taskId;
            boolean enqueued = taskQueueService.submitLocalTask(
                    finalTaskId,
                    storyboard.getProjectId(),
                    storyboard.getEpisodeId(),
                    userId,
                    modelCode,
                    TASK_TYPE_STORYBOARD_IMAGE_UPSCALE,
                    () -> runAsync(
                            finalTaskId,
                            userId,
                            storyboard,
                            record,
                            modelCode,
                            modelId,
                            referenceUrl,
                            resolution,
                            lockKey,
                            lockToken));
            if (!enqueued) {
                log.error(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.4",
                        finalTaskId));
                updateTaskFailed(
                        finalTaskId,
                        Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.12"));
                releaseLockSafely(lockKey, lockToken);
                throw new RuntimeException(
                        Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.12"));
            }

            return AssetExtractTaskVO.builder()
                    .taskId(taskId)
                    .status(TASK_STATUS_PENDING)
                    .build();
        } catch (RuntimeException e) {
            releaseLockSafely(lockKey, lockToken);
            throw e;
        }
    }

    @Override
    public BillingQuoteVO quoteUpscaleImage(StoryboardImageUpscaleRequest request, Long userId) {
        if (userId == null || userId <= 0 || request == null || request.getGenRecordId() == null) {
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.2"));
        }
        if (StrUtil.isBlank(request.getModelCode())) {
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.6"));
        }
        RightHandGenRecord record = loadAndCheckRecord(request.getGenRecordId(), userId);
        RightHandStoryboard storyboard = loadAndCheckStoryboard(record.getStoryboardId(), userId);
        RightHandAiModel model = validateModelInPool(request.getModelCode());
        AiModelConfigVo modelConfig =
                aiModelConfigService.selectForBusiness(model.getModelCode(), FUNC_CODE_IMAGE_UPSCALE, null);
        String resolution = ModelCapabilityResolver.resolveSize(modelConfig, request.getResolution());
        MediaImageGenerateRequest mediaRequest = buildUpscaleMediaRequest(
                userId,
                storyboard,
                model.getModelCode(),
                mediaUrlResolver.toFullUrl(record.getFileUrl()),
                resolution,
                null);
        return mediaBillingQuoteService.quoteImage("STORYBOARD_IMAGE_UPSCALE", mediaRequest, 1);
    }

    private void releaseLockSafely(String key, String token) {
        try {
            String script =
                    "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end";
            redisCache.redisTemplate.execute(
                    new DefaultRedisScript<>(script, Long.class), java.util.Collections.singletonList(key), token);
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.5",
                    key,
                    e.getMessage()));
        }
    }

    private RightHandGenRecord loadAndCheckRecord(Long recordId, Long userId) {
        LambdaQueryWrapper<RightHandGenRecord> q = Wrappers.lambdaQuery();
        q.select(
                RightHandGenRecord::getId,
                RightHandGenRecord::getUserId,
                RightHandGenRecord::getStoryboardId,
                RightHandGenRecord::getGenType,
                RightHandGenRecord::getFileUrl,
                RightHandGenRecord::getStatus,
                RightHandGenRecord::getDelFlag);
        q.eq(RightHandGenRecord::getId, recordId);
        q.eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL);
        q.last("limit 1");
        RightHandGenRecord record =
                rightHandGenRecordService.list(q).stream().findFirst().orElse(null);
        if (Objects.isNull(record)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.6", recordId));
            throw new RuntimeException(Messages.get(
                    "error.application_core.compose.service.impl.episode_final_video_download_service_impl.3"));
        }
        if (!Objects.equals(userId, record.getUserId())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.7",
                    recordId,
                    record.getUserId(),
                    userId));
            throw new RuntimeException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.3"));
        }
        if (!GEN_TYPE_IMAGE.equals(record.getGenType()) && !GEN_TYPE_GRID.equals(record.getGenType())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.8",
                    recordId,
                    record.getGenType()));
            throw new RuntimeException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.1"));
        }
        if (StrUtil.isBlank(record.getFileUrl())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.9", recordId));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.2"));
        }
        if (!Objects.equals(1, record.getStatus())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.10",
                    recordId,
                    record.getStatus()));
            throw new RuntimeException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.2"));
        }
        return record;
    }

    private RightHandStoryboard loadAndCheckStoryboard(Long storyboardId, Long userId) {
        if (Objects.isNull(storyboardId)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.11", userId));
            throw new RuntimeException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.5"));
        }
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
                    "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.12",
                    storyboardId));
            throw new RuntimeException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.5"));
        }
        if (!Objects.equals(userId, storyboard.getUserId())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.13",
                    storyboardId,
                    storyboard.getUserId(),
                    userId));
            throw new RuntimeException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.3"));
        }
        return storyboard;
    }

    private RightHandAiModel validateModelInPool(String modelCode) {
        return businessModelResolver.resolve(FUNC_CODE_IMAGE_UPSCALE, modelCode, "image");
    }

    private Long createExtractTask(
            RightHandGenRecord record,
            RightHandStoryboard storyboard,
            Long userId,
            String modelCode,
            String resolution) {
        RightHandExtractTask task = new RightHandExtractTask();
        task.setProjectId(storyboard.getProjectId());
        task.setEpisodeId(storyboard.getEpisodeId());
        task.setUserId(userId);
        task.setTaskType(TASK_TYPE_STORYBOARD_IMAGE_UPSCALE);
        task.setModelCode(modelCode);
        try {
            Map<String, Object> inputMap = new LinkedHashMap<>();
            inputMap.put("genRecordId", record.getId());
            inputMap.put("storyboardId", storyboard.getId());
            inputMap.put("modelCode", modelCode);
            inputMap.put("resolution", resolution);
            inputMap.put("referenceUrl", record.getFileUrl());
            task.setInputSnapshot(OBJECT_MAPPER.writeValueAsString(inputMap));
        } catch (Exception e) {
            task.setInputSnapshot("{\"genRecordId\":" + record.getId() + "}");
        }
        task.setStatus(TASK_STATUS_PENDING);
        task.setTotalCount(0);
        task.setDelFlag(DEL_FLAG_NORMAL);
        task.setCreateTime(DateUtils.getNowDate());
        task.setCreateBy(String.valueOf(userId));
        extractTaskService.save(task);
        return task.getId();
    }

    private void runAsync(
            Long taskId,
            Long userId,
            RightHandStoryboard storyboard,
            RightHandGenRecord sourceRecord,
            String modelCode,
            Long modelId,
            String referenceUrl,
            String resolution,
            String lockKey,
            String lockToken) {
        String dispatchToken = taskQueueService.currentLocalDispatchToken(taskId);
        try {
            if (assetExtractService.isTaskCancelled(taskId)) {
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.14",
                        taskId,
                        sourceRecord.getId()));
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
                        "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.15",
                        taskId));
                return;
            }
            assetExtractService.markTaskProcessing(taskId);
            if (assetExtractService.isTaskCancelled(taskId)) {
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.16",
                        taskId,
                        sourceRecord.getId()));
                if (updateTaskCancelled(taskId)) {
                    sseManager.sendCancelled(
                            taskId,
                            Messages.get(
                                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
                }
                return;
            }

            String newImageUrl = generateUpscaledImage(taskId, userId, storyboard, modelCode, referenceUrl, resolution);
            if (StrUtil.isBlank(newImageUrl)) {
                log.error(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.17",
                        taskId,
                        sourceRecord.getId()));
                throw new RuntimeException(
                        Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.3"));
            }

            Long newRecordId =
                    persistUpscaledRecord(storyboard, sourceRecord, userId, modelId, newImageUrl, resolution);

            Map<String, Object> resultMap = new LinkedHashMap<>();
            resultMap.put("storyboardId", storyboard.getId());
            resultMap.put("sourceRecordId", sourceRecord.getId());
            resultMap.put("recordId", newRecordId);
            resultMap.put("imageUrl", newImageUrl);
            resultMap.put("modelCode", modelCode);
            resultMap.put("resolution", resolution);
            String resultJson = OBJECT_MAPPER.writeValueAsString(resultMap);

            if (assetExtractService.isTaskCancelled(taskId)) {
                if (updateTaskCancelledWithResult(taskId, resultJson)) {
                    sseManager.sendCancelled(
                            taskId,
                            Messages.get(
                                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
                    log.info(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.18",
                            taskId,
                            newRecordId));
                }
                return;
            }

            if (updateTaskSuccess(taskId, 1, resultJson)) {
                sseManager.sendComplete(taskId, resultMap);
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.19",
                        taskId,
                        sourceRecord.getId(),
                        newRecordId,
                        newImageUrl));
            }
        } catch (TaskCancelledException e) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.20",
                    taskId,
                    sourceRecord.getId()));
            if (updateTaskCancelled(taskId)) {
                sseManager.sendCancelled(
                        taskId,
                        Messages.get(
                                "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
            }
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.21",
                            taskId,
                            sourceRecord.getId()),
                    e);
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

    private String generateUpscaledImage(
            Long taskId,
            Long userId,
            RightHandStoryboard storyboard,
            String modelCode,
            String referenceUrl,
            String resolution) {
        MediaImageGenerateRequest imageRequest =
                buildUpscaleMediaRequest(userId, storyboard, modelCode, referenceUrl, resolution, taskId);
        MediaTaskResponse imageResponse = mediaGenerationService.generateImage(imageRequest);
        return resolveSingleImageUrl(taskId, imageResponse);
    }

    private MediaImageGenerateRequest buildUpscaleMediaRequest(
            Long userId,
            RightHandStoryboard storyboard,
            String modelCode,
            String referenceUrl,
            String resolution,
            Long bizTaskId) {
        MediaImageGenerateRequest imageRequest = new MediaImageGenerateRequest();
        imageRequest.setModelName(modelCode);
        imageRequest.setBusinessFuncCode(FUNC_CODE_IMAGE_UPSCALE);
        imageRequest.setUserId(userId);
        imageRequest.setProjectId(storyboard.getProjectId());
        imageRequest.setEpisodeId(storyboard.getEpisodeId());
        imageRequest.setReferenceImageUrl(referenceUrl);
        imageRequest.setExpectedImageCount(1);

        Map<String, Object> options = new HashMap<>();
        if (StrUtil.isNotBlank(resolution)) {
            options.put("resolution", resolution);
        }
        options.put("force_single", true);
        imageRequest.setOptions(options);

        imageRequest.setBizTaskId(bizTaskId);
        imageRequest.setBizTaskType(TASK_TYPE_STORYBOARD_IMAGE_UPSCALE);

        AiModelConfigVo defaultModelConfig =
                aiModelConfigService.selectForBusiness(modelCode, FUNC_CODE_IMAGE_UPSCALE, null);
        if (Objects.isNull(defaultModelConfig)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.22",
                    modelCode));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.1"));
        }
        if (!Boolean.FALSE.equals(defaultModelConfig.getSupportsTextInput())) {
            imageRequest.setPrompt(UPSCALE_FALLBACK_PROMPT);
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

    private String resolveSingleImageUrl(Long taskId, MediaTaskResponse imageResponse) {
        if (Objects.isNull(imageResponse)) {
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.46"));
        }
        if (Objects.equals(TASK_STATUS_SUCCEEDED, imageResponse.getStatus())) {
            if (StrUtil.isBlank(imageResponse.getOssUrl())) {
                log.error(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.23",
                        imageResponse.getTaskId()));
                throw new RuntimeException(
                        Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.13"));
            }
            return imageResponse.getOssUrl();
        }
        if (!IMAGE_IN_PROGRESS_STATUSES.contains(imageResponse.getStatus())) {
            String errorMsg = imageResponse.getErrorMessage();
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.24",
                    imageResponse.getTaskId(),
                    imageResponse.getStatus(),
                    errorMsg));
            throw mediaTaskFailure(
                    imageResponse,
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.46"));
        }

        Long mediaTaskId = imageResponse.getTaskId();
        if (Objects.isNull(mediaTaskId)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.25"));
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
                        "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.26",
                        taskId,
                        mediaTaskId));
                throw new TaskCancelledException();
            }
            MediaTaskResponse polled = mediaGenerationService.queryTaskRefresh(mediaTaskId);
            if (Objects.isNull(polled)) {
                log.error(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.27",
                        mediaTaskId));
                throw new RuntimeException(
                        Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.46"));
            }
            if (Objects.equals(TASK_STATUS_SUCCEEDED, polled.getStatus())) {
                if (StrUtil.isBlank(polled.getOssUrl())) {
                    log.warn(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.28",
                            mediaTaskId));
                    continue;
                }
                return polled.getOssUrl();
            }
            if (TASK_STATUS_FAILED.equals(polled.getStatus())) {
                String errorMsg = polled.getErrorMessage();
                log.error(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.29",
                        mediaTaskId,
                        errorMsg));
                throw mediaTaskFailure(
                        polled, Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.46"));
            }
        }
        log.error(Messages.get(
                "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.30",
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
                        "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.31",
                        errorCode));
            }
        }
        String errorMessage = response == null ? null : response.getErrorMessage();
        return TaskErrorPresentation.toServiceException(errorMessage, fallback);
    }

    private Long persistUpscaledRecord(
            RightHandStoryboard storyboard,
            RightHandGenRecord source,
            Long userId,
            Long modelId,
            String newImageUrl,
            String resolution) {
        RightHandGenRecord record = new RightHandGenRecord();
        record.setUserId(userId);
        record.setProjectId(storyboard.getProjectId());
        record.setEpisodeId(storyboard.getEpisodeId());
        record.setStoryboardId(storyboard.getId());
        record.setGenType(GEN_TYPE_IMAGE);
        record.setModelId(modelId);
        record.setPromptText(
                StrUtil.isNotBlank(resolution)
                        ? UPSCALE_FALLBACK_PROMPT + "（清晰度：" + resolution + "）"
                        : UPSCALE_FALLBACK_PROMPT);
        record.setUserInputText("分镜图高清-基于记录" + source.getId());
        record.setBaseImageId(source.getId());
        record.setFileUrl(newImageUrl);
        String genParamsJson;
        try {
            Map<String, Object> genParamsMap = new LinkedHashMap<>();
            genParamsMap.put("storyboardId", storyboard.getId());
            genParamsMap.put("sourceRecordId", source.getId());
            genParamsMap.put("modelId", modelId);
            genParamsMap.put("resolution", resolution);
            genParamsMap.put("scene", "storyboard_image_upscale");
            genParamsJson = OBJECT_MAPPER.writeValueAsString(genParamsMap);
        } catch (Exception e) {
            log.warn(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.32",
                            storyboard.getId()),
                    e);
            genParamsJson = "{\"storyboardId\":" + storyboard.getId() + ",\"sourceRecordId\":" + source.getId() + "}";
        }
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
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.33", taskId));
            return false;
        }
        return true;
    }

    private boolean updateTaskFailed(Long taskId, String errorMessage) {
        return updateTaskFailed(
                taskId,
                cn.tolim.righthand.application.core.common.error.ErrorNormalizer.normalizeByMessage(errorMessage));
    }

    private boolean updateTaskFailed(
            Long taskId, cn.tolim.righthand.application.core.common.error.TaskErrorResult errorResult) {
        String safeMsg = StrUtil.blankToDefault(errorResult.getRawMessage(), errorResult.getUserMessage());
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_PROCESSING);
        update.set(RightHandExtractTask::getStatus, TASK_STATUS_FAILED);
        update.set(RightHandExtractTask::getErrorMessage, StrUtil.sub(safeMsg, 0, 255))
                .set(RightHandExtractTask::getErrorDetailJson, TaskErrorSnapshot.write(errorResult));
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        int rows = extractTaskService.getBaseMapper().update(null, update);
        if (rows == 0) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.34", taskId));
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
                    "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.35", taskId));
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
                    "log.application_core.storyboard.service.impl.storyboard_image_upscale_service_impl.36", taskId));
            return false;
        }
        return true;
    }
}
