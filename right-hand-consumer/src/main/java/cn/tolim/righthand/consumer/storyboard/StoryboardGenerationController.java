package cn.tolim.righthand.consumer.storyboard;

import cn.tolim.righthand.application.core.common.vo.BatchOperationResultVO;
import cn.tolim.righthand.application.core.notify.service.IWechatNotifyService;
import cn.tolim.righthand.application.core.rps.dto.AssetExtractTaskVO;
import cn.tolim.righthand.application.core.rps.dto.StoryboardImagePromptBatchRequest;
import cn.tolim.righthand.application.core.rps.dto.StoryboardImageReferenceResolveRequest;
import cn.tolim.righthand.application.core.rps.dto.StoryboardImageWithPromptRequest;
import cn.tolim.righthand.application.core.rps.dto.StoryboardScriptBatchRequest;
import cn.tolim.righthand.application.core.rps.dto.StoryboardVideoWithPromptRequest;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardImageReferenceResolver;
import cn.tolim.righthand.application.core.rps.service.IStoryboardImagePromptService;
import cn.tolim.righthand.application.core.rps.service.IStoryboardScriptService;
import cn.tolim.righthand.application.core.storyboard.dto.AudioTaskQueryRequest;
import cn.tolim.righthand.application.core.storyboard.dto.GenerateAudioRequest;
import cn.tolim.righthand.application.core.storyboard.dto.GenerateMediaRequest;
import cn.tolim.righthand.application.core.storyboard.dto.LipSyncRequest;
import cn.tolim.righthand.application.core.storyboard.dto.SetFinalImageRequest;
import cn.tolim.righthand.application.core.storyboard.dto.SetFinalSelectionRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardAudioBatchRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardEditImageGenerateRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardEditImageGenerateVO;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardImageGenerateRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardImageGenerateVO;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardImageUpscaleRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardLipSyncBatchRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardMultiViewGridImageGenerateRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardMultiViewGridImageGenerateVO;
import cn.tolim.righthand.application.core.storyboard.dto.UploadStoryboardImageRequest;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardAudioBatchService;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardEditImageService;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardImageGenerationService;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardImageUpscaleService;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardLipSyncService;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardMultiViewGridImageService;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardWorkbenchService;
import cn.tolim.righthand.application.core.storyboard.vo.AudioTaskVO;
import cn.tolim.righthand.application.core.storyboard.vo.GenRecordVO;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping("/api/user/storyboard")
public class StoryboardGenerationController extends BaseController {

    private static final int MAX_FINAL_BATCH = 50;

    @Resource
    private IStoryboardWorkbenchService storyboardWorkbenchService;

    @Resource
    private IStoryboardAudioBatchService storyboardAudioBatchService;

    @Resource
    private IStoryboardLipSyncService storyboardLipSyncService;

    @Resource
    private IStoryboardScriptService storyboardScriptService;

    @Resource
    private IStoryboardImagePromptService storyboardImagePromptService;

    @Resource
    private IStoryboardImageGenerationService storyboardImageGenerationService;

    @Resource
    private IStoryboardEditImageService storyboardEditImageService;

    @Resource
    private IStoryboardImageUpscaleService storyboardImageUpscaleService;

    @Resource
    private IStoryboardMultiViewGridImageService storyboardMultiViewGridImageService;

    @Resource
    private cn.tolim.righthand.application.core.storyboard.service.IStoryboardVideoGenerationService
            storyboardVideoGenerationService;

    @Resource
    private StoryboardImageReferenceResolver storyboardImageReferenceResolver;

    @Resource
    private IWechatNotifyService wechatNotifyService;

    @PostMapping("/generate/media")
    public AjaxResult generateMedia(@Valid @RequestBody GenerateMediaRequest request) {
        Long userId = SecurityUtils.getUserId();
        GenRecordVO vo = storyboardWorkbenchService.generateMedia(request, userId);
        return success(vo);
    }

    @PostMapping("/generate/audio")
    public AjaxResult generateAudio(@Valid @RequestBody GenerateAudioRequest request) {
        Long userId = SecurityUtils.getUserId();
        AudioTaskVO vo = storyboardWorkbenchService.generateAudio(request, userId);
        return success(vo);
    }

    @GetMapping("/audio/{taskId}")
    public AjaxResult getAudioTask(@PathVariable("taskId") Long taskId) {
        Long userId = SecurityUtils.getUserId();
        AudioTaskVO vo = storyboardWorkbenchService.queryAudioTask(taskId, userId);
        return success(vo);
    }

    @PostMapping("/audio/detail")
    public AjaxResult getAudioTaskDetail(@Valid @RequestBody AudioTaskQueryRequest request) {
        Long userId = SecurityUtils.getUserId();
        AudioTaskVO vo = storyboardWorkbenchService.queryAudioTask(request.getTaskId(), userId);
        return success(vo);
    }

    @PostMapping("/generate/audio/batch")
    public AjaxResult batchGenerateAudio(@Valid @RequestBody StoryboardAudioBatchRequest request) {
        Long userId = SecurityUtils.getUserId();
        AssetExtractTaskVO vo = storyboardAudioBatchService.batchGenerateAudio(request, userId);
        wechatNotifyService.notifyTaskStarted(vo.getTaskId());
        return success(vo);
    }

    @PostMapping("/setFinal")
    public AjaxResult setFinalSelection(@Valid @RequestBody SetFinalSelectionRequest request) {
        Long userId = SecurityUtils.getUserId();
        storyboardWorkbenchService.setFinalSelection(request, userId);
        return success("确认成功");
    }

    @PostMapping("/setFinalImage")
    public AjaxResult setFinalImage(@RequestBody(required = false) SetFinalImageRequest request) {
        AjaxResult invalid = preCheckBatch(request, true);
        if (Objects.nonNull(invalid)) {
            return invalid;
        }
        Long userId = SecurityUtils.getUserId();
        List<SetFinalImageRequest.Item> effective = request.effectiveItems();
        int dropped = request.rawItemCount() - effective.size();
        BatchOperationResultVO result = storyboardWorkbenchService.setFinalImageBatch(
                request.getProjectId(), request.getEpisodeId(), effective, userId);
        appendDroppedFailures(result, dropped);
        return success(result);
    }

    @PostMapping("/unSetFinalImage")
    public AjaxResult unsetFinalImage(@RequestBody(required = false) SetFinalImageRequest request) {
        AjaxResult invalid = preCheckBatch(request, false);
        if (Objects.nonNull(invalid)) {
            return invalid;
        }
        Long userId = SecurityUtils.getUserId();
        List<SetFinalImageRequest.Item> effective = request.effectiveItems();
        int dropped = request.rawItemCount() - effective.size();
        BatchOperationResultVO result = storyboardWorkbenchService.unsetFinalImageBatch(
                request.getProjectId(), request.getEpisodeId(), effective, userId);
        appendDroppedFailures(result, dropped);
        return success(result);
    }

    @PostMapping("/setFinalVideo")
    public AjaxResult setFinalVideo(@RequestBody(required = false) SetFinalImageRequest request) {
        AjaxResult invalid = preCheckBatch(request, true);
        if (Objects.nonNull(invalid)) {
            return invalid;
        }
        Long userId = SecurityUtils.getUserId();
        List<SetFinalImageRequest.Item> effective = request.effectiveItems();
        int dropped = request.rawItemCount() - effective.size();
        BatchOperationResultVO result = storyboardWorkbenchService.setFinalVideoBatch(
                request.getProjectId(), request.getEpisodeId(), effective, userId);
        appendDroppedFailures(result, dropped);
        return success(result);
    }

    @PostMapping("/unSetFinalVideo")
    public AjaxResult unsetFinalVideo(@RequestBody(required = false) SetFinalImageRequest request) {
        AjaxResult invalid = preCheckBatch(request, false);
        if (Objects.nonNull(invalid)) {
            return invalid;
        }
        Long userId = SecurityUtils.getUserId();
        List<SetFinalImageRequest.Item> effective = request.effectiveItems();
        int dropped = request.rawItemCount() - effective.size();
        BatchOperationResultVO result = storyboardWorkbenchService.unsetFinalVideoBatch(
                request.getProjectId(), request.getEpisodeId(), effective, userId);
        appendDroppedFailures(result, dropped);
        return success(result);
    }

    private AjaxResult preCheckBatch(SetFinalImageRequest request, boolean checkDuplicate) {
        if (Objects.isNull(request) || request.effectiveItems().isEmpty()) {
            return error("参数缺失");
        }
        if (Objects.isNull(request.getProjectId()) || Objects.isNull(request.getEpisodeId())) {
            return error("参数缺失");
        }
        if (request.rawItemCount() > MAX_FINAL_BATCH) {
            return error("批量过多");
        }
        if (checkDuplicate) {
            Set<Long> seen = new HashSet<>();
            for (SetFinalImageRequest.Item it : request.effectiveItems()) {
                if (!seen.add(it.getStoryboardId())) {
                    return error("重复条目");
                }
            }
        }
        return null;
    }

    private void appendDroppedFailures(BatchOperationResultVO result, int dropped) {
        for (int i = 0; i < dropped; i++) {
            result.addFailure(null, "参数缺失");
        }
        result.summarize();
    }

    @PostMapping("/lipSync")
    public AjaxResult lipSync(@Valid @RequestBody LipSyncRequest request) {
        Long userId = SecurityUtils.getUserId();
        AssetExtractTaskVO vo = storyboardLipSyncService.lipSync(request, userId);
        wechatNotifyService.notifyTaskStarted(vo.getTaskId());
        return success(vo);
    }

    @PostMapping("/lipSync/batch")
    public AjaxResult batchLipSync(@Valid @RequestBody StoryboardLipSyncBatchRequest request) {
        Long userId = SecurityUtils.getUserId();
        AssetExtractTaskVO vo = storyboardLipSyncService.batchLipSync(request, userId);
        wechatNotifyService.notifyTaskStarted(vo.getTaskId());
        return success(vo);
    }

    @PostMapping("/generate/script")
    public AjaxResult batchGenerateScript(@Valid @RequestBody StoryboardScriptBatchRequest request) {
        Long userId = SecurityUtils.getUserId();
        AssetExtractTaskVO vo = storyboardScriptService.batchGenerateStoryboardScript(
                request.getProjectId(),
                request.getEpisodeId(),
                userId,
                request.getSceneIds(),
                request.getAgentCode(),
                request.getModelCode(),
                request.getMode(),
                request.getOverwrite());
        wechatNotifyService.notifyTaskStarted(vo.getTaskId());
        return success(vo);
    }

    @PostMapping("/generate/image-prompt")
    public AjaxResult batchGenerateImagePrompt(@Valid @RequestBody StoryboardImagePromptBatchRequest request) {
        Long userId = SecurityUtils.getUserId();
        AssetExtractTaskVO vo = storyboardImagePromptService.batchGenerateImagePrompt(
                request.getProjectId(),
                request.getEpisodeId(),
                userId,
                request.getStoryboardIds(),
                request.getAgentCode(),
                request.getModelCode(),
                request.getOverwrite(),
                null);
        wechatNotifyService.notifyTaskStarted(vo.getTaskId());
        return success(vo);
    }

    @PostMapping("/generate/image-with-prompt")
    public AjaxResult batchGenerateImageWithPrompt(@Valid @RequestBody StoryboardImageWithPromptRequest request) {
        Long userId = SecurityUtils.getUserId();
        java.util.Map<String, Object> chainNext = new java.util.LinkedHashMap<>();
        chainNext.put("type", "image");
        chainNext.put("agentCode", request.getGenAgentCode());
        chainNext.put("modelName", request.getGenModelName());
        chainNext.put("aspectRatio", request.getGenAspectRatio());
        chainNext.put("size", request.getGenSize());
        chainNext.put("negativePrompt", request.getGenNegativePrompt());
        AssetExtractTaskVO vo = storyboardImagePromptService.batchGenerateImagePrompt(
                request.getProjectId(),
                request.getEpisodeId(),
                userId,
                request.getStoryboardIds(),
                request.getAgentCode(),
                request.getModelCode(),
                request.getOverwrite(),
                chainNext);
        wechatNotifyService.notifyTaskStarted(vo.getTaskId());
        return success(vo);
    }

    @Resource
    private cn.tolim.righthand.application.core.rps.service.IStoryboardVideoPromptService storyboardVideoPromptService;

    @PostMapping("/generate/video-prompt")
    public AjaxResult batchGenerateVideoPrompt(
            @Valid @RequestBody cn.tolim.righthand.application.core.rps.dto.StoryboardVideoPromptBatchRequest request) {
        Long userId = SecurityUtils.getUserId();
        AssetExtractTaskVO vo = storyboardVideoPromptService.batchGenerateVideoPrompt(
                request.getProjectId(),
                request.getEpisodeId(),
                userId,
                request.getStoryboardIds(),
                request.getAgentCode(),
                request.getModelCode(),
                request.getOverwrite(),
                request.getContinuityMode(),
                request.getPreviousStoryboardId(),
                null);
        wechatNotifyService.notifyTaskStarted(vo.getTaskId());
        return success(vo);
    }

    @PostMapping("/generate/video-with-prompt")
    public AjaxResult batchGenerateVideoWithPrompt(@Valid @RequestBody StoryboardVideoWithPromptRequest request) {
        Long userId = SecurityUtils.getUserId();
        AssetExtractTaskVO vo = storyboardVideoPromptService.batchGenerateVideoWithPromptAuto(request, userId);
        wechatNotifyService.notifyTaskStarted(vo.getTaskId());
        return success(vo);
    }

    @PostMapping("/generate/video-prompt-image")
    public AjaxResult batchGenerateVideoPromptImage(
            @Valid @RequestBody
                    cn.tolim.righthand.application.core.rps.dto.StoryboardVideoPromptImageBatchRequest request) {
        Long userId = SecurityUtils.getUserId();
        AssetExtractTaskVO vo = storyboardVideoPromptService.batchGenerateVideoPromptImage(
                request.getProjectId(),
                request.getEpisodeId(),
                userId,
                request.getStoryboardIds(),
                request.getAgentCode(),
                request.getModelCode(),
                request.getOverwrite(),
                request.getContinuityMode(),
                request.getPreviousStoryboardId());
        wechatNotifyService.notifyTaskStarted(vo.getTaskId());
        return success(vo);
    }

    @PostMapping("/generate/video-prompt-grid")
    public AjaxResult batchGenerateVideoPromptGrid(
            @Valid @RequestBody
                    cn.tolim.righthand.application.core.rps.dto.StoryboardVideoPromptImageBatchRequest request) {
        Long userId = SecurityUtils.getUserId();
        AssetExtractTaskVO vo = storyboardVideoPromptService.batchGenerateVideoPromptGrid(
                request.getProjectId(),
                request.getEpisodeId(),
                userId,
                request.getStoryboardIds(),
                request.getAgentCode(),
                request.getModelCode(),
                request.getOverwrite(),
                request.getContinuityMode(),
                request.getPreviousStoryboardId());
        wechatNotifyService.notifyTaskStarted(vo.getTaskId());
        return success(vo);
    }

    @PostMapping("/save/video-prompt")
    public AjaxResult saveManualVideoPrompt(
            @Valid @RequestBody
                    cn.tolim.righthand.application.core.rps.dto.StoryboardVideoPromptManualRequest request) {
        Long userId = SecurityUtils.getUserId();
        storyboardVideoPromptService.saveManualVideoPrompt(request.getStoryboardId(), request.getVideoPrompt(), userId);
        return success("保存成功");
    }

    @PostMapping("/image-prompt/resolve")
    public AjaxResult resolveImagePromptReferences(@Valid @RequestBody StoryboardImageReferenceResolveRequest request) {
        Long userId = SecurityUtils.getUserId();
        StoryboardImageReferenceResolver.MediaResolveResult vo = storyboardImageReferenceResolver.resolveMedia(
                request.getImagePrompt(),
                request.getProjectId(),
                request.getEpisodeId(),
                userId,
                request.getReferenceAudioRecordIds(),
                request.getReferenceAudioIds());
        return success(vo);
    }

    @PostMapping("/generate/image")
    public AjaxResult generateStoryboardImage(@Valid @RequestBody StoryboardImageGenerateRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            StoryboardImageGenerateVO vo = storyboardImageGenerationService.generateImage(request, userId);
            wechatNotifyService.notifyTaskStarted(vo.getTaskId());
            return AjaxResult.success("提交成功", vo);
        } catch (RuntimeException e) {
            logger.error(e.getMessage());
            return error(e.getMessage());
        }
    }

    @PostMapping("/generate/edit-image")
    public AjaxResult generateStoryboardEditImage(@Valid @RequestBody StoryboardEditImageGenerateRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            StoryboardEditImageGenerateVO vo = storyboardEditImageService.generateEditImage(request, userId);
            return success(vo);
        } catch (RuntimeException e) {
            logger.error(e.getMessage());
            return error(e.getMessage());
        }
    }

    @PostMapping("/generate/upscale")
    public AjaxResult upscaleStoryboardImage(@Valid @RequestBody StoryboardImageUpscaleRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            cn.tolim.righthand.application.core.rps.dto.AssetExtractTaskVO vo =
                    storyboardImageUpscaleService.upscaleStoryboardImage(request, userId);
            return success(vo);
        } catch (RuntimeException e) {
            logger.error(e.getMessage());
            return error(e.getMessage());
        }
    }

    @PostMapping("/generate/multi-view-grid-image")
    public AjaxResult generateStoryboardMultiViewGridImage(
            @Valid @RequestBody StoryboardMultiViewGridImageGenerateRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            StoryboardMultiViewGridImageGenerateVO vo =
                    storyboardMultiViewGridImageService.generateMultiViewGridImage(request, userId);
            wechatNotifyService.notifyTaskStarted(vo.getTaskId());
            return success(vo);
        } catch (RuntimeException e) {
            logger.error(e.getMessage());
            return error(e.getMessage());
        }
    }

    @PostMapping("/upload")
    public AjaxResult uploadStoryboardImage(@Valid @RequestBody UploadStoryboardImageRequest request) {
        Long userId = SecurityUtils.getUserId();
        GenRecordVO vo = storyboardWorkbenchService.uploadStoryboardImage(request, userId);
        return success(vo);
    }

    @PostMapping("/generate/video")
    public AjaxResult generateStoryboardVideo(
            @Valid @RequestBody
                    cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoGenerateRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoGenerateVO vo =
                    storyboardVideoGenerationService.generateVideo(request, userId);
            wechatNotifyService.notifyTaskStarted(vo.getTaskId());
            return success(vo);
        } catch (RuntimeException e) {
            logger.error(e.getMessage());
            return error(e.getMessage());
        }
    }

    @PostMapping("/generate/video/image")
    public AjaxResult generateStoryboardVideoFromImage(
            @Valid @RequestBody
                    cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoFromImageGenerateRequest
                            request) {
        Long userId = SecurityUtils.getUserId();
        try {
            cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoGenerateVO vo =
                    storyboardVideoGenerationService.generateVideoFromImage(request, userId);
            wechatNotifyService.notifyTaskStarted(vo.getTaskId());
            return success(vo);
        } catch (RuntimeException e) {
            logger.error(e.getMessage());
            return error(e.getMessage());
        }
    }

    @PostMapping("/generate/video/grid")
    public AjaxResult generateStoryboardVideoFromGrid(
            @Valid @RequestBody
                    cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoGridGenerateRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoGenerateVO vo =
                    storyboardVideoGenerationService.generateVideoFromGrid(request, userId);
            wechatNotifyService.notifyTaskStarted(vo.getTaskId());
            return success(vo);
        } catch (RuntimeException e) {
            logger.error(e.getMessage());
            return error(e.getMessage());
        }
    }

    @PostMapping("/generate/video/edge")
    public AjaxResult generateStoryboardVideoFromEdge(
            @Valid @RequestBody
                    cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoEdgeGenerateRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoGenerateVO vo =
                    storyboardVideoGenerationService.generateVideoFromEdge(request, userId);
            wechatNotifyService.notifyTaskStarted(vo.getTaskId());
            return success(vo);
        } catch (RuntimeException e) {
            logger.error(e.getMessage());
            return error(e.getMessage());
        }
    }
}
