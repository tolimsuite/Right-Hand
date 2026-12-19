package cn.tolim.righthand.application.core.rps.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.agent.AgentDefaultParamsApplier;
import cn.tolim.righthand.application.core.agent.AgentModelDefault;
import cn.tolim.righthand.application.core.agent.IRightHandAgentService;
import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.common.error.ErrorNormalizer;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaTaskResponse;
import cn.tolim.righthand.application.core.media.service.IMediaGenerationService;
import cn.tolim.righthand.application.core.media.service.MediaBillingQuoteService;
import cn.tolim.righthand.application.core.media.util.MediaTaskPayloadSanitizer;
import cn.tolim.righthand.application.core.media.util.ModelCapabilityResolver;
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
import cn.tolim.righthand.application.core.rps.dto.FormMultiViewImageGenerateRequest;
import cn.tolim.righthand.application.core.rps.helper.AssetExtractHelper;
import cn.tolim.righthand.application.core.rps.service.IAssetExtractService;
import cn.tolim.righthand.application.core.rps.service.IFormImageSelectionService;
import cn.tolim.righthand.application.core.rps.service.IFormMultiViewImageService;
import cn.tolim.righthand.application.core.rps.sse.AssetExtractSseManager;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.communal.utils.image.ImageUrlValidator;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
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
public class FormMultiViewImageServiceImpl implements IFormMultiViewImageService {
    private static final String DEL_FLAG_NORMAL = "0";

    private static final String STATUS_NORMAL = "0";

    private static final String TASK_STATUS_PENDING = "PENDING";
    private static final String TASK_STATUS_PROCESSING = "PROCESSING";
    private static final String TASK_STATUS_SUCCEEDED = "SUCCEEDED";
    private static final String TASK_STATUS_FAILED = "FAILED";
    private static final String TASK_STATUS_CANCELLED = "CANCELLED";

    private static final String TASK_TYPE_FORM_MULTI_VIEW = "form_multi_view";

    private static final String FUNC_CODE_IMAGE_MULTI_VIEW = "image_multi_view";

    private static final String AGENT_CODE_MULTI_CAMERA = "right_hand_multi_camera";

    private static final String MODEL_TYPE_IMAGE = "image";

    private static final Set<String> IMAGE_IN_PROGRESS_STATUSES =
            Set.of("INIT", "PENDING", "QUEUED", "PROCESSING", "WAIT_POLL", "WAIT_CALLBACK");

    private static final String FORM_IMAGE_SOURCE_TYPE_MULTI_VIEW = "ai_multi_view";

    private static final String FORM_LOCK_PREFIX = "asset:form:lock:";

    private static final long IMAGE_POLL_TIMEOUT_SECONDS = 180L;
    private static final long IMAGE_POLL_INTERVAL_SECONDS = 5L;

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final ExecutorService multiViewExecutor = Executors.newFixedThreadPool(3, r -> {
        Thread t = new Thread(r, "form-multi-view-worker");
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
    private cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver mediaUrlResolver;

    @Autowired
    private AssetExtractHelper helper;

    @Autowired
    private IRightHandAgentService rightHandAgentService;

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
        log.info("关闭多机位形态生图线程池...");
        multiViewExecutor.shutdown();
        try {
            if (!multiViewExecutor.awaitTermination(30, TimeUnit.SECONDS)) {
                multiViewExecutor.shutdownNow();
                log.warn("多机位线程池强制关闭");
            }
        } catch (InterruptedException e) {
            multiViewExecutor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public AssetExtractTaskVO generateMultiViewImage(FormMultiViewImageGenerateRequest request, Long userId) {
        validateBasicRequest(request, userId, true);

        MultiViewContext ctx = loadAndValidateOwnership(request.getFormId(), userId);

        RightHandAiModel model = validateMultiViewModel(request.getModelCode());
        AiModelConfigVo modelConfig =
                aiModelConfigService.selectForBusiness(model.getModelCode(), FUNC_CODE_IMAGE_MULTI_VIEW, null);
        if (Objects.isNull(modelConfig)) {
            log.error("多机位生图模型配置缺失: modelCode={}", model.getModelCode());
            throw new RuntimeException("模型无效");
        }

        String aspectRatio = ModelCapabilityResolver.resolveAspectRatio(modelConfig, request.getAspectRatio());
        String finalPrompt = buildMultiViewPrompt(request.getAnglePrompt(), aspectRatio);
        if (StrUtil.isBlank(finalPrompt)) {
            log.error("多机位生图模板为空: formId={}, modelCode={}", request.getFormId(), request.getModelCode());
            throw new RuntimeException("模板异常");
        }

        String lockKey = FORM_LOCK_PREFIX + TASK_TYPE_FORM_MULTI_VIEW + ":" + request.getFormId();
        Boolean locked = redisCache.redisTemplate.opsForValue().setIfAbsent(lockKey, "1", 180, TimeUnit.SECONDS);
        if (locked == null || !locked) {
            throw new RuntimeException("任务处理中");
        }

        try {
            return submitTask(request, userId, ctx, model, finalPrompt, aspectRatio, lockKey);
        } catch (RuntimeException e) {
            redisCache.deleteObject(lockKey);
            throw e;
        }
    }

    @Override
    public BillingQuoteVO quoteMultiViewImage(FormMultiViewImageGenerateRequest request, Long userId) {
        validateBasicRequest(request, userId, false);
        MultiViewContext ctx = loadAndValidateOwnership(request.getFormId(), userId);
        RightHandAiModel model = validateMultiViewModel(request.getModelCode());
        AiModelConfigVo modelConfig =
                aiModelConfigService.selectForBusiness(model.getModelCode(), FUNC_CODE_IMAGE_MULTI_VIEW, null);
        if (modelConfig == null) {
            throw new RuntimeException("模型无效");
        }
        String aspectRatio = ModelCapabilityResolver.resolveAspectRatio(modelConfig, request.getAspectRatio());
        String finalPrompt = buildMultiViewPrompt(request.getAnglePrompt(), aspectRatio);
        MediaImageGenerateRequest mediaRequest = buildMediaRequest(
                userId,
                ctx.form,
                model.getModelCode(),
                finalPrompt,
                mediaUrlResolver.toFullUrl(request.getImageUrl()),
                aspectRatio,
                request.getAnglePrompt(),
                null);
        return mediaBillingQuoteService.quoteImage("FORM_MULTI_VIEW_IMAGE", mediaRequest, 1);
    }

    private static class MultiViewContext {
        RightHandRolePropSceneForm form;
        RightHandRolePropScene asset;
        RightHandComicProject project;
    }

    private void validateBasicRequest(
            FormMultiViewImageGenerateRequest request, Long userId, boolean validateRemoteImage) {
        if (Objects.isNull(request)) {
            log.info("多机位生图失败，请求为空");
            throw new RuntimeException("参数异常");
        }
        if (Objects.isNull(request.getFormId())) {
            log.info("多机位生图失败，formId为空");
            throw new RuntimeException("形态不存在");
        }
        if (StrUtil.isBlank(request.getImageUrl())) {
            log.info("多机位生图失败，参考图URL为空: formId={}", request.getFormId());
            throw new RuntimeException("参考图缺失");
        }
        String url = request.getImageUrl().trim();
        if (!mediaUrlResolver.isSiteImageUrl(url)) {
            log.info("多机位生图失败，参考图非本站资源: formId={}, url={}", request.getFormId(), url);
            throw new RuntimeException("图片无效");
        }
        String fullUrl = mediaUrlResolver.toFullUrl(url);
        if (validateRemoteImage && !ImageUrlValidator.isValidRemoteImageUrl(fullUrl)) {
            log.info(
                    "多机位参考图校验失败: scene=form_multi_view, formId={}, userId={}, imageUrl={}",
                    request.getFormId(),
                    userId,
                    fullUrl);
            throw new RuntimeException("图片无效");
        }
        if (StrUtil.isBlank(request.getAnglePrompt())) {
            log.info("多机位生图失败，机位提示词为空: formId={}", request.getFormId());
            throw new RuntimeException("机位缺失");
        }
        if (StrUtil.isBlank(request.getModelCode())) {
            log.info("多机位生图失败，modelCode为空: formId={}", request.getFormId());
            throw new RuntimeException("模型不能空");
        }
    }

    private MultiViewContext loadAndValidateOwnership(Long formId, Long userId) {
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
            log.info("多机位生图失败，形态不存在: formId={}", formId);
            throw new RuntimeException("形态不存在");
        }
        if (!Objects.equals(userId, form.getUserId())) {
            log.info("多机位生图失败，形态不属于当前用户: formId={}, userId={}", formId, userId);
            throw new RuntimeException("形态不存在");
        }

        RightHandRolePropScene asset = rpsService.getById(form.getAssetId());
        if (Objects.isNull(asset)) {
            log.info("多机位生图失败，主资产不存在: assetId={}", form.getAssetId());
            throw new RuntimeException("资产不存在");
        }

        RightHandComicProject project = projectService.selectRightHandComicProjectById(asset.getProjectId());
        if (Objects.isNull(project)) {
            log.info("多机位生图失败，项目不存在: projectId={}", asset.getProjectId());
            throw new RuntimeException("项目不存在");
        }

        MultiViewContext ctx = new MultiViewContext();
        ctx.form = form;
        ctx.asset = asset;
        ctx.project = project;
        return ctx;
    }

    private RightHandAiModel validateMultiViewModel(String modelCode) {
        return businessModelResolver.resolve(FUNC_CODE_IMAGE_MULTI_VIEW, modelCode, "image");
    }

    private String buildMultiViewPrompt(String anglePrompt, String aspectRatio) {
        rightHandAgentService.getByAgentCodeAndAssertBizCategory(AGENT_CODE_MULTI_CAMERA, FUNC_CODE_IMAGE_MULTI_VIEW);
        String template = helper.loadPromptByName(AGENT_CODE_MULTI_CAMERA);
        if (StrUtil.isBlank(template)) {
            log.error("多机位智能体 prompt_content 为空: agentCode={}", AGENT_CODE_MULTI_CAMERA);
            return null;
        }
        Map<String, String> vars = new HashMap<>();
        vars.put("angle_prompt", StrUtil.blankToDefault(anglePrompt, ""));
        vars.put("aspect_ratio", StrUtil.blankToDefault(aspectRatio, ""));
        return helper.substituteVariables(template, vars);
    }

    private String buildMultiViewTaskDigest(String anglePrompt, String aspectRatio) {
        return new StringBuilder()
                .append("[angle_prompt]\n")
                .append(StrUtil.blankToDefault(anglePrompt, ""))
                .append("\n[aspect_ratio]\n")
                .append(StrUtil.blankToDefault(aspectRatio, ""))
                .toString();
    }

    private AssetExtractTaskVO submitTask(
            FormMultiViewImageGenerateRequest request,
            Long userId,
            MultiViewContext ctx,
            RightHandAiModel model,
            String finalPrompt,
            String aspectRatio,
            String lockKey) {
        RightHandRolePropSceneForm form = ctx.form;
        RightHandRolePropScene asset = ctx.asset;
        String modelCode = model.getModelCode();
        String referenceImageUrl =
                mediaUrlResolver.toFullUrl(request.getImageUrl().trim());
        String anglePrompt = request.getAnglePrompt();

        RightHandExtractTask task = new RightHandExtractTask();
        task.setProjectId(form.getProjectId());
        task.setEpisodeId(form.getEpisodeId());
        task.setUserId(userId);
        task.setTaskType(TASK_TYPE_FORM_MULTI_VIEW);
        task.setModelCode(modelCode);
        try {
            Map<String, Object> inputMap = new LinkedHashMap<>();
            inputMap.put("formId", form.getId());
            inputMap.put("assetId", asset.getId());
            inputMap.put("assetType", asset.getAssetType());
            inputMap.put("modelCode", modelCode);
            inputMap.put("imageUrl", referenceImageUrl);
            inputMap.put("anglePrompt", anglePrompt);
            inputMap.put("aspectRatio", aspectRatio);
            inputMap.put("agentCode", AGENT_CODE_MULTI_CAMERA);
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

        Runnable multiViewJob = () -> {
            String dispatchToken = taskQueueService.currentLocalDispatchToken(taskId);
            try {
                if (assetExtractService.isTaskCancelled(taskId)) {
                    log.info("多机位任务启动前检测到取消, 跳过执行: taskId={}, formId={}", taskId, form.getId());
                    if (updateTaskCancelled(taskId)) {
                        sseManager.sendCancelled(taskId, "用户取消");
                    }
                    return;
                }

                if (!updateTaskStatus(taskId, TASK_STATUS_PROCESSING, null, TASK_STATUS_PENDING)) {
                    log.warn("多机位任务已被其他线程处理, 跳过: taskId={}", taskId);
                    return;
                }
                assetExtractService.markTaskProcessing(taskId);

                if (assetExtractService.isTaskCancelled(taskId)) {
                    log.info("多机位任务进入PROCESSING后检测到取消, 跳过生成: taskId={}, formId={}", taskId, form.getId());
                    if (updateTaskCancelled(taskId)) {
                        sseManager.sendCancelled(taskId, "用户取消");
                    }
                    return;
                }

                String imageUrl = callImageGeneration(
                        taskId,
                        userId,
                        form,
                        asset,
                        modelCode,
                        finalPrompt,
                        referenceImageUrl,
                        aspectRatio,
                        request.getAnglePrompt());
                if (StrUtil.isBlank(imageUrl)) {
                    log.error("多机位生图失败，图片URL为空: taskId={}, formId={}", taskId, form.getId());
                    throw new RuntimeException("图片生成失败");
                }

                Long imageId = persistMultiViewFormImage(
                        form, asset, imageUrl, finalPrompt, referenceImageUrl, anglePrompt, taskId, userId);

                Map<String, Object> resultMap = new LinkedHashMap<>();
                resultMap.put("formId", form.getId());
                resultMap.put("imageId", imageId);
                resultMap.put("imageUrl", imageUrl);
                resultMap.put("anglePrompt", anglePrompt);
                resultMap.put("aspectRatio", aspectRatio);
                String resultJson = OBJECT_MAPPER.writeValueAsString(resultMap);

                if (assetExtractService.isTaskCancelled(taskId)) {
                    if (updateTaskCancelledWithResult(taskId, resultJson)) {
                        sseManager.sendCancelled(taskId, "用户取消");
                        log.info(
                                "多机位生成完成但检测到取消(resultData已保留): taskId={}, formId={}, imageId={}, imageUrl={}",
                                taskId,
                                form.getId(),
                                imageId,
                                imageUrl);
                    } else {
                        log.info("多机位任务已取消分支 CAS 未命中, 放弃发送 cancelled: taskId={}, formId={}", taskId, form.getId());
                    }
                    return;
                }

                if (updateTaskSuccess(taskId, 1, resultJson)) {
                    sseManager.sendComplete(taskId, resultMap);
                    log.info(
                            "多机位生图完成: taskId={}, formId={}, imageId={}, imageUrl={}",
                            taskId,
                            form.getId(),
                            imageId,
                            imageUrl);
                } else {
                    log.info("多机位任务成功分支 CAS 未命中, 放弃发送 complete: taskId={}, formId={}", taskId, form.getId());
                }
            } catch (TaskCancelledException e) {
                log.info("多机位任务执行中被取消: taskId={}, formId={}", taskId, form.getId());
                if (updateTaskCancelled(taskId)) {
                    sseManager.sendCancelled(taskId, "用户取消");
                }
            } catch (Exception e) {
                log.error("多机位生图任务失败: taskId={}, formId={}", taskId, form.getId(), e);
                cn.tolim.righthand.application.core.common.error.TaskErrorResult errorResult =
                        cn.tolim.righthand.application.core.common.error.ErrorNormalizer.normalize(e);
                if (updateTaskFailed(taskId, errorResult)) {
                    sseManager.sendError(taskId, errorResult);
                }
            } finally {
                redisCache.deleteObject(lockKey);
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
                TASK_TYPE_FORM_MULTI_VIEW,
                multiViewJob);
        if (!enqueued) {
            log.error("多机位任务入队失败: taskId={}, formId={}", taskId, form.getId());
            updateTaskFailed(taskId, "提交失败");
            redisCache.deleteObject(lockKey);
            throw new RuntimeException("提交失败");
        }

        return AssetExtractTaskVO.builder()
                .taskId(taskId)
                .status(TASK_STATUS_PENDING)
                .build();
    }

    private String callImageGeneration(
            Long taskId,
            Long userId,
            RightHandRolePropSceneForm form,
            RightHandRolePropScene asset,
            String modelCode,
            String finalPrompt,
            String referenceImageUrl,
            String aspectRatio,
            String anglePrompt) {
        MediaImageGenerateRequest imageRequest = buildMediaRequest(
                userId, form, modelCode, finalPrompt, referenceImageUrl, aspectRatio, anglePrompt, taskId);
        MediaTaskResponse imageResponse = mediaGenerationService.generateImage(imageRequest);
        return resolveImageUrl(taskId, imageResponse);
    }

    private MediaImageGenerateRequest buildMediaRequest(
            Long userId,
            RightHandRolePropSceneForm form,
            String modelCode,
            String finalPrompt,
            String referenceImageUrl,
            String aspectRatio,
            String anglePrompt,
            Long bizTaskId) {
        MediaImageGenerateRequest imageRequest = new MediaImageGenerateRequest();
        imageRequest.setModelName(modelCode);
        imageRequest.setBusinessFuncCode(FUNC_CODE_IMAGE_MULTI_VIEW);
        imageRequest.setUserId(userId);
        imageRequest.setPrompt(finalPrompt);
        imageRequest.setTaskPromptDigest(buildMultiViewTaskDigest(anglePrompt, aspectRatio));
        imageRequest.setProjectId(form.getProjectId());
        imageRequest.setEpisodeId(form.getEpisodeId());
        imageRequest.setReferenceImageUrl(referenceImageUrl);

        Map<String, Object> options = new HashMap<>();
        options.put("force_single", true);
        if (StrUtil.isNotBlank(aspectRatio)) {
            options.put("aspect_ratio", aspectRatio);
        }
        imageRequest.setOptions(options);
        imageRequest.setExpectedImageCount(1);
        imageRequest.setBizTaskId(bizTaskId);
        imageRequest.setBizTaskType(TASK_TYPE_FORM_MULTI_VIEW);

        AiModelConfigVo defaultModelConfig =
                aiModelConfigService.selectForBusiness(modelCode, FUNC_CODE_IMAGE_MULTI_VIEW, null);
        if (Objects.isNull(defaultModelConfig)) {
            log.error("多机位生图模型配置缺失: modelCode={}", modelCode);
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

        if (Objects.equals(TASK_STATUS_SUCCEEDED, imageResponse.getStatus())) {
            if (StrUtil.isBlank(imageResponse.getOssUrl())) {
                log.error(
                        "多机位生图同步成功但 ossUrl 为空: mediaTaskId={}, originUrl={}",
                        imageResponse.getTaskId(),
                        imageResponse.getOriginUrl());
                throw new RuntimeException("存储失败");
            }
            return imageResponse.getOssUrl();
        }

        if (!IMAGE_IN_PROGRESS_STATUSES.contains(imageResponse.getStatus())) {
            String errorMsg = imageResponse.getErrorMessage();
            log.error(
                    "多机位生图失败: mediaTaskId={}, status={}, error={}",
                    imageResponse.getTaskId(),
                    imageResponse.getStatus(),
                    errorMsg);
            throw new RuntimeException(StrUtil.isNotBlank(errorMsg) ? errorMsg : "图片生成失败");
        }

        Long mediaTaskId = imageResponse.getTaskId();
        if (Objects.isNull(mediaTaskId)) {
            log.error("多机位异步任务缺少 taskId");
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
                log.info("多机位轮询期间检测到取消, 停止等待: taskId={}, mediaTaskId={}", taskId, mediaTaskId);
                throw new TaskCancelledException();
            }

            MediaTaskResponse polled = mediaGenerationService.queryTaskRefresh(mediaTaskId);
            if (Objects.isNull(polled)) {
                log.error("多机位轮询返回空: mediaTaskId={}", mediaTaskId);
                throw new RuntimeException("图片生成失败");
            }
            if (Objects.equals(TASK_STATUS_SUCCEEDED, polled.getStatus())) {
                if (StrUtil.isBlank(polled.getOssUrl())) {
                    log.warn("多机位成功但 ossUrl 暂空，等待下一轮持久化: mediaTaskId={}", mediaTaskId);
                    continue;
                }
                return polled.getOssUrl();
            }
            if (TASK_STATUS_FAILED.equals(polled.getStatus())) {
                String errorMsg = polled.getErrorMessage();
                log.error("多机位异步生成失败: mediaTaskId={}, error={}", mediaTaskId, errorMsg);
                throw new RuntimeException(StrUtil.isNotBlank(errorMsg) ? errorMsg : "图片生成失败");
            }
        }

        log.error("多机位异步生成超时: mediaTaskId={}, timeout={}s", mediaTaskId, IMAGE_POLL_TIMEOUT_SECONDS);
        throw new RuntimeException("图片生成超时");
    }

    private Long persistMultiViewFormImage(
            RightHandRolePropSceneForm form,
            RightHandRolePropScene asset,
            String imageUrl,
            String finalPrompt,
            String referenceImageUrl,
            String anglePrompt,
            Long taskId,
            Long userId) {
        LambdaQueryWrapper<RightHandRolePropSceneFormImage> existsQuery = Wrappers.lambdaQuery();
        existsQuery.eq(RightHandRolePropSceneFormImage::getFormId, form.getId());
        existsQuery.eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL);
        existsQuery.select(RightHandRolePropSceneFormImage::getId);
        long existingCount = rpsFormImageService.count(existsQuery);

        String referenceImagesJson = null;
        if (StrUtil.isNotBlank(referenceImageUrl)) {
            try {
                referenceImagesJson = OBJECT_MAPPER.writeValueAsString(List.of(referenceImageUrl));
            } catch (Exception e) {
                log.warn("多机位参考图序列化失败: formId={}, taskId={}, err={}", form.getId(), taskId, e.getMessage());
            }
        }

        RightHandRolePropSceneFormImage img = new RightHandRolePropSceneFormImage();
        img.setFormId(form.getId());
        img.setAssetId(form.getAssetId());
        img.setProjectId(form.getProjectId());
        img.setEpisodeId(form.getEpisodeId());
        img.setUserId(userId);
        String formName = StrUtil.isNotBlank(form.getName()) ? form.getName() : "形态";
        img.setName(formName);
        img.setImageUrl(imageUrl);
        img.setSourceType(FORM_IMAGE_SOURCE_TYPE_MULTI_VIEW);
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
            log.warn("多机位任务成功CAS未命中, 终态已被其他分支接管, 不再发送complete事件: taskId={}", taskId);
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
            log.warn("多机位任务失败CAS未命中, 终态已被其他分支接管, 不再发送error事件: taskId={}", taskId);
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
            log.warn("多机位任务取消CAS未命中, 终态已被其他分支接管, 不再发送cancelled事件: taskId={}", taskId);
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
            log.warn("多机位任务取消(保留结果)CAS未命中, 终态已被其他分支接管, 不再发送cancelled事件: taskId={}", taskId);
            return false;
        }
        return true;
    }
}
