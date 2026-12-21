package cn.tolim.righthand.application.core.service.impl;

import cn.tolim.righthand.application.core.agent.AgentDefaultParamsApplier;
import cn.tolim.righthand.application.core.agent.AgentModelDefault;
import cn.tolim.righthand.application.core.agent.AgentModelResolver;
import cn.tolim.righthand.application.core.agent.AgentScene;
import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.common.error.TaskErrorPresentation;
import cn.tolim.righthand.application.core.domain.dto.GenerationParams;
import cn.tolim.righthand.application.core.domain.dto.ImageGenReqDTO;
import cn.tolim.righthand.application.core.domain.dto.MediaGenRespDTO;
import cn.tolim.righthand.application.core.domain.dto.TextGenReqDTO;
import cn.tolim.righthand.application.core.domain.dto.VideoGenReqDTO;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaTaskResponse;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.StructuredOutputSupport;
import cn.tolim.righthand.application.core.media.service.IMediaGenerationService;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicAsset;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandPromptLib;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicAssetService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandGenRecordService;
import cn.tolim.righthand.application.core.platform.service.IRightHandPromptLibService;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardService;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import cn.tolim.righthand.application.core.service.IMediaGenerationBizService;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.communal.utils.StringUtils;
import cn.tolim.righthand.core.service.ISysUserService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@RequiredArgsConstructor
@Service
public class MediaGenerationBizServiceImpl implements IMediaGenerationBizService {

    private final IRightHandStoryboardService rightHandStoryboardService;
    private final IRightHandGenRecordService rightHandGenRecordService;
    private final IRightHandComicAssetService rightHandComicAssetService;
    private final IRightHandPromptLibService rightHandPromptLibService;
    private final IRightHandComicProjectService rightHandComicProjectService;
    private final ISysUserService sysUserService;
    private final IMediaGenerationService mediaGenerationService;
    private final AgentModelResolver agentModelResolver;
    private final AgentDefaultParamsApplier agentDefaultParamsApplier;
    private final IAiModelConfigService aiModelConfigService;

    private static final String GEN_MODE_ECONOMY = "economy";
    private static final String GEN_MODE_PERFORMANCE = "performance";

    @Override
    public MediaGenRespDTO generateText(TextGenReqDTO dto) {
        validateTextReq(dto);
        RightHandStoryboard storyboard = validateAndGetStoryboard(dto.getStoryboardId(), dto.getUserId());

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("prompt", dto.getPrompt());
        payload.put("messages", dto.getMessages());
        payload.put("modelName", dto.getModelName());
        payload.put("storyboardId", storyboard.getId());
        payload.put("userId", dto.getUserId());
        String payloadJson = JSON.toJSONString(payload);

        RightHandGenRecord record = new RightHandGenRecord();
        record.setUserId(dto.getUserId());
        record.setProjectId(storyboard.getProjectId());
        record.setEpisodeId(storyboard.getEpisodeId());
        record.setStoryboardId(dto.getStoryboardId());
        record.setGenType("text");
        record.setUserInputText(dto.getPrompt());
        record.setGenParams(payloadJson);
        record.setRemark(payloadJson);
        record.setStatus(0);
        record.setCreateTime(DateUtils.getNowDate());
        record.setDelFlag("0");
        rightHandGenRecordService.insertRightHandGenRecord(record);

        log.info(Messages.get(
                "log.application_core.service.impl.media_generation_biz_service_impl.1",
                record.getId(),
                dto.getStoryboardId(),
                dto.getUserId()));

        MediaTextGenerateRequest textRequest = new MediaTextGenerateRequest();
        textRequest.setStream(Boolean.FALSE);
        textRequest.setReasoningEnabled(Boolean.FALSE);
        textRequest.setIncludeReasoning(Boolean.FALSE);
        textRequest.setModelName(dto.getModelName());
        textRequest.setPrompt(dto.getPrompt());
        textRequest.setMessages(dto.getMessages());
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("localRecordId", record.getId());
        options.put("payloadSnapshot", payloadJson);
        options.put(StructuredOutputSupport.ENABLED_KEY, Boolean.FALSE);
        textRequest.setOptions(options);

        MediaTaskResponse taskResponse;
        try {
            taskResponse = mediaGenerationService.generateText(textRequest);
        } catch (Exception ex) {
            log.error(
                    Messages.get(
                            "log.application_core.service.impl.media_generation_biz_service_impl.2", record.getId()),
                    ex);
            record.setStatus(2);
            record.setUpdateTime(DateUtils.getNowDate());
            rightHandGenRecordService.updateById(record);
            throw ex;
        }

        log.info(Messages.get(
                "log.application_core.service.impl.media_generation_biz_service_impl.3",
                record.getId(),
                taskResponse.getTaskId(),
                taskResponse.getStatus()));

        if (taskResponse.getTaskId() != null) {
            record.setTaskId(taskResponse.getTaskId().toString());
        }
        if ("FAILED".equals(taskResponse.getStatus())) {
            record.setStatus(2);
        }
        record.setUpdateTime(DateUtils.getNowDate());
        rightHandGenRecordService.updateById(record);

        return MediaGenRespDTO.builder()
                .recordId(record.getId())
                .taskId(
                        taskResponse.getTaskId() != null
                                ? taskResponse.getTaskId().toString()
                                : null)
                .status(taskResponse.getStatus())
                .build();
    }

    @Override
    public MediaGenRespDTO generateImage(ImageGenReqDTO dto) {
        validateImageReq(dto);
        RightHandStoryboard storyboard = validateAndGetStoryboard(dto.getStoryboardId(), dto.getUserId());

        RightHandComicProject project = rightHandComicProjectService.getById(storyboard.getProjectId());
        if (project == null) {
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.1"));
        }

        boolean isEconomyMode = GEN_MODE_ECONOMY.equals(project.getDefaultGenMode());
        validateGenParams(dto.getGenParams(), isEconomyMode, true);

        if (dto.getGenParams() == null || StringUtils.isEmpty(dto.getGenParams().getImagePrompt())) {
            throw new ServiceException(
                    Messages.get("error.application_core.service.impl.media_generation_biz_service_impl.1"));
        }

        String finalPrompt = buildImageFinalPrompt(dto.getGenParams());

        List<String> referenceImages = fetchAllAssetUrlsFromGenParams(dto.getGenParams());

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("prompt", finalPrompt);
        payload.put("referenceImages", referenceImages);
        if (dto.getGenParams() != null) {
            payload.put("shotSize", dto.getGenParams().getShotSize());
            payload.put("cameraAngle", dto.getGenParams().getCameraAngle());
            payload.put("colorTone", dto.getGenParams().getColorTone());
            payload.put("focalLength", dto.getGenParams().getFocalLength());
            payload.put("lighting", dto.getGenParams().getLighting());
            payload.put("exposureBlur", dto.getGenParams().getExposureBlur());
            payload.put("sceneIds", dto.getGenParams().getSceneIds());
            payload.put("characterIds", dto.getGenParams().getCharacterIds());
            payload.put("propIds", dto.getGenParams().getPropIds());
            payload.put("poseIds", dto.getGenParams().getPoseIds());
            payload.put("expressionIds", dto.getGenParams().getExpressionIds());
            payload.put("effectIds", dto.getGenParams().getEffectIds());
            payload.put("sketchIds", dto.getGenParams().getSketchIds());
        }
        payload.put("storyboardId", storyboard.getId());
        payload.put("userId", dto.getUserId());
        String payloadJson = JSON.toJSONString(payload);

        RightHandGenRecord record = new RightHandGenRecord();
        record.setUserId(dto.getUserId());
        record.setProjectId(storyboard.getProjectId());
        record.setEpisodeId(storyboard.getEpisodeId());
        record.setStoryboardId(dto.getStoryboardId());
        record.setGenType("image");
        record.setUserInputText(dto.getGenParams() != null ? dto.getGenParams().getImagePrompt() : null);
        record.setGenParams(JSON.toJSONString(dto.getGenParams()));
        record.setRemark(payloadJson);
        record.setStatus(0);
        record.setCreateTime(DateUtils.getNowDate());
        record.setDelFlag("0");
        rightHandGenRecordService.insertRightHandGenRecord(record);

        log.info(Messages.get(
                "log.application_core.service.impl.media_generation_biz_service_impl.4",
                record.getId(),
                dto.getStoryboardId(),
                dto.getUserId()));

        MediaImageGenerateRequest imageRequest = new MediaImageGenerateRequest();
        imageRequest.setPrompt(finalPrompt);
        if (!referenceImages.isEmpty()) {
            imageRequest.setReferenceImageUrl(referenceImages.get(0));
        }
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("referenceImages", referenceImages);
        options.put("localRecordId", record.getId());
        options.put("payloadSnapshot", payloadJson);
        imageRequest.setOptions(options);

        MediaTaskResponse taskResponse;
        try {
            taskResponse = mediaGenerationService.generateImage(imageRequest);
        } catch (Exception ex) {
            log.error(
                    Messages.get(
                            "log.application_core.service.impl.media_generation_biz_service_impl.5", record.getId()),
                    ex);
            record.setStatus(2);
            record.setUpdateTime(DateUtils.getNowDate());
            rightHandGenRecordService.updateById(record);
            throw ex;
        }

        log.info(Messages.get(
                "log.application_core.service.impl.media_generation_biz_service_impl.6",
                record.getId(),
                taskResponse.getTaskId(),
                taskResponse.getStatus()));

        if (taskResponse.getTaskId() != null) {
            record.setTaskId(taskResponse.getTaskId().toString());
        }
        if ("FAILED".equals(taskResponse.getStatus())) {
            record.setStatus(2);
        }
        record.setUpdateTime(DateUtils.getNowDate());
        rightHandGenRecordService.updateById(record);

        return MediaGenRespDTO.builder()
                .recordId(record.getId())
                .taskId(
                        taskResponse.getTaskId() != null
                                ? taskResponse.getTaskId().toString()
                                : null)
                .status(taskResponse.getStatus())
                .build();
    }

    @Override
    public MediaGenRespDTO generateVideo(VideoGenReqDTO dto) {
        validateVideoReq(dto);
        RightHandStoryboard storyboard = validateAndGetStoryboard(dto.getStoryboardId(), dto.getUserId());

        RightHandComicProject project = rightHandComicProjectService.getById(storyboard.getProjectId());
        if (project == null) {
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.1"));
        }

        boolean isEconomyMode = GEN_MODE_ECONOMY.equals(project.getDefaultGenMode());
        validateGenParams(dto.getGenParams(), isEconomyMode, false);

        RightHandGenRecord baseImageRecord =
                rightHandGenRecordService.selectRightHandGenRecordById(dto.getBaseImageRecordId());
        if (baseImageRecord == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.service.impl.media_generation_biz_service_impl.2"));
        }
        if (StringUtils.isEmpty(baseImageRecord.getFileUrl())) {
            throw new ServiceException(
                    Messages.get("error.application_core.service.impl.media_generation_biz_service_impl.3"));
        }
        String baseImageUrl = baseImageRecord.getFileUrl();

        if (dto.getGenParams() == null || StringUtils.isEmpty(dto.getGenParams().getVideoPrompt())) {
            throw new ServiceException(
                    Messages.get("error.application_core.service.impl.media_generation_biz_service_impl.4"));
        }

        String finalPrompt = buildVideoFinalPrompt(dto.getGenParams());

        List<String> referenceImages = fetchAllAssetUrlsFromGenParams(dto.getGenParams());

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("prompt", finalPrompt);
        payload.put("baseImageUrl", baseImageUrl);
        payload.put("referenceImages", referenceImages);
        if (dto.getGenParams() != null) {
            payload.put("cameraMovement", dto.getGenParams().getCameraMovement());
            payload.put("shootingTechnique", dto.getGenParams().getShootingTechnique());
            payload.put("sceneIds", dto.getGenParams().getSceneIds());
            payload.put("characterIds", dto.getGenParams().getCharacterIds());
            payload.put("propIds", dto.getGenParams().getPropIds());
            payload.put("poseIds", dto.getGenParams().getPoseIds());
            payload.put("expressionIds", dto.getGenParams().getExpressionIds());
            payload.put("effectIds", dto.getGenParams().getEffectIds());
            payload.put("sketchIds", dto.getGenParams().getSketchIds());
        }
        payload.put("storyboardId", storyboard.getId());
        payload.put("userId", dto.getUserId());
        payload.put("baseImageRecordId", dto.getBaseImageRecordId());
        String payloadJson = JSON.toJSONString(payload);

        RightHandGenRecord record = new RightHandGenRecord();
        record.setUserId(dto.getUserId());
        record.setProjectId(storyboard.getProjectId());
        record.setEpisodeId(storyboard.getEpisodeId());
        record.setStoryboardId(dto.getStoryboardId());
        record.setGenType("i2v");
        record.setBaseImageId(dto.getBaseImageRecordId());
        record.setUserInputText(dto.getGenParams() != null ? dto.getGenParams().getVideoPrompt() : null);
        record.setGenParams(JSON.toJSONString(dto.getGenParams()));
        record.setRemark(payloadJson);
        record.setStatus(0);
        record.setCreateTime(DateUtils.getNowDate());
        record.setDelFlag("0");
        rightHandGenRecordService.insertRightHandGenRecord(record);

        log.info(Messages.get(
                "log.application_core.service.impl.media_generation_biz_service_impl.7",
                record.getId(),
                dto.getStoryboardId(),
                dto.getBaseImageRecordId(),
                dto.getUserId()));

        MediaVideoGenerateRequest videoRequest = new MediaVideoGenerateRequest();
        videoRequest.setPrompt(finalPrompt);
        videoRequest.setImageUrl(baseImageUrl);
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("referenceImages", referenceImages);
        options.put("localRecordId", record.getId());
        options.put("payloadSnapshot", payloadJson);
        videoRequest.setOptions(options);

        AgentModelDefault videoAgentModel =
                agentModelResolver.resolveDefault(storyboard.getProjectId(), AgentScene.STORYBOARD_VIDEO);
        if (StringUtils.isEmpty(videoRequest.getModelName())) {
            videoRequest.setModelName(videoAgentModel.getModelCode());
        }
        AiModelConfigVo videoModelConfig = aiModelConfigService.selectByModelCode(videoAgentModel.getModelCode());
        agentDefaultParamsApplier.applyToVideo(videoAgentModel, videoRequest, videoModelConfig);

        MediaTaskResponse taskResponse;
        try {
            taskResponse = mediaGenerationService.generateVideo(videoRequest);
        } catch (Exception ex) {
            log.error(
                    Messages.get(
                            "log.application_core.service.impl.media_generation_biz_service_impl.8", record.getId()),
                    ex);
            record.setStatus(2);
            record.setUpdateTime(DateUtils.getNowDate());
            rightHandGenRecordService.updateById(record);
            throw ex;
        }

        log.info(Messages.get(
                "log.application_core.service.impl.media_generation_biz_service_impl.9",
                record.getId(),
                taskResponse.getTaskId(),
                taskResponse.getStatus()));

        if (taskResponse.getTaskId() != null) {
            record.setTaskId(taskResponse.getTaskId().toString());
        }
        if ("FAILED".equals(taskResponse.getStatus())) {
            record.setStatus(2);
        }
        record.setUpdateTime(DateUtils.getNowDate());
        rightHandGenRecordService.updateById(record);

        return MediaGenRespDTO.builder()
                .recordId(record.getId())
                .taskId(
                        taskResponse.getTaskId() != null
                                ? taskResponse.getTaskId().toString()
                                : null)
                .status(taskResponse.getStatus())
                .build();
    }

    private String buildImageFinalPrompt(GenerationParams genParams) {
        if (genParams == null) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        parts.add(genParams.getImagePrompt());
        appendPromptContent(parts, genParams.getShotSize());
        appendPromptContent(parts, genParams.getCameraAngle());
        appendPromptContent(parts, genParams.getColorTone());
        appendPromptContent(parts, genParams.getFocalLength());
        appendPromptContent(parts, genParams.getLighting());
        appendPromptContent(parts, genParams.getExposureBlur());
        String finalPrompt = parts.stream().filter(StringUtils::isNotEmpty).collect(Collectors.joining(", "));
        return finalPrompt;
    }

    private String buildVideoFinalPrompt(GenerationParams genParams) {
        if (genParams == null) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        parts.add(genParams.getVideoPrompt());
        appendPromptContent(parts, genParams.getCameraMovement());
        appendPromptContent(parts, genParams.getShootingTechnique());
        String finalPrompt = parts.stream().filter(StringUtils::isNotEmpty).collect(Collectors.joining(", "));
        return finalPrompt;
    }

    private void appendPromptContent(List<String> parts, String promptName) {
        if (StringUtils.isEmpty(promptName)) {
            return;
        }
        LambdaQueryWrapper<RightHandPromptLib> wrapper = Wrappers.<RightHandPromptLib>lambdaQuery()
                .eq(RightHandPromptLib::getPromptName, promptName)
                .eq(RightHandPromptLib::getDelFlag, "0")
                .eq(RightHandPromptLib::getStatus, "0")
                .last("LIMIT 1");
        RightHandPromptLib promptLib =
                rightHandPromptLibService.list(wrapper).stream().findFirst().orElse(null);
        if (promptLib != null && StringUtils.isNotEmpty(promptLib.getPromptContent())) {
            parts.add(promptLib.getPromptContent());
        }
    }

    private List<String> fetchAllAssetUrlsFromGenParams(GenerationParams genParams) {
        if (genParams == null) {
            return Collections.emptyList();
        }
        Set<Long> allAssetIds = new LinkedHashSet<>();
        parseAndCollectIds(allAssetIds, genParams.getCharacterIds());
        parseAndCollectIds(allAssetIds, genParams.getPropIds());
        parseAndCollectIds(allAssetIds, genParams.getSceneIds());
        parseAndCollectIds(allAssetIds, genParams.getPoseIds());
        parseAndCollectIds(allAssetIds, genParams.getExpressionIds());
        parseAndCollectIds(allAssetIds, genParams.getEffectIds());
        parseAndCollectIds(allAssetIds, genParams.getSketchIds());
        if (allAssetIds.isEmpty()) {
            return Collections.emptyList();
        }
        LambdaQueryWrapper<RightHandComicAsset> wrapper = Wrappers.<RightHandComicAsset>lambdaQuery()
                .in(RightHandComicAsset::getId, allAssetIds)
                .eq(RightHandComicAsset::getDelFlag, "0");
        return rightHandComicAssetService.list(wrapper).stream()
                .map(RightHandComicAsset::getImageUrl)
                .filter(StringUtils::isNotEmpty)
                .collect(Collectors.toList());
    }

    private void parseAndCollectIds(Set<Long> target, String idsStr) {
        if (StringUtils.isEmpty(idsStr)) {
            return;
        }
        for (String idStr : idsStr.split(",")) {
            String trimmed = idStr.trim();
            if (StringUtils.isNotEmpty(trimmed)) {
                try {
                    target.add(Long.parseLong(trimmed));
                } catch (NumberFormatException e) {
                    log.warn(Messages.get(
                            "log.application_core.service.impl.media_generation_biz_service_impl.10", trimmed));
                }
            }
        }
    }

    private void validateImageReq(ImageGenReqDTO dto) {
        if (dto == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.service.impl.media_generation_biz_service_impl.5"));
        }
        if (dto.getStoryboardId() == null) {
            throw new ServiceException(Messages.get(
                    "error.application_core.rps.assembler.storyboard_video_prompt_continuity_assembler.1"));
        }
        if (dto.getUserId() == null) {
            throw new ServiceException(Messages.get(
                    "error.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.9"));
        }
        validateUserExists(dto.getUserId());
    }

    private void validateVideoReq(VideoGenReqDTO dto) {
        if (dto == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.service.impl.media_generation_biz_service_impl.5"));
        }
        if (dto.getStoryboardId() == null) {
            throw new ServiceException(Messages.get(
                    "error.application_core.rps.assembler.storyboard_video_prompt_continuity_assembler.1"));
        }
        if (dto.getUserId() == null) {
            throw new ServiceException(Messages.get(
                    "error.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.9"));
        }
        if (dto.getBaseImageRecordId() == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.service.impl.media_generation_biz_service_impl.6"));
        }
        validateUserExists(dto.getUserId());
    }

    private void validateTextReq(TextGenReqDTO dto) {
        if (dto == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.service.impl.media_generation_biz_service_impl.5"));
        }
        if (dto.getStoryboardId() == null) {
            throw new ServiceException(Messages.get(
                    "error.application_core.rps.assembler.storyboard_video_prompt_continuity_assembler.1"));
        }
        if (dto.getUserId() == null) {
            throw new ServiceException(Messages.get(
                    "error.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.9"));
        }
        if (StringUtils.isEmpty(dto.getPrompt())
                && (dto.getMessages() == null
                        || dto.getMessages().stream().allMatch(m -> StringUtils.isEmpty(m.getContent())))) {
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_EMPTY,
                    Messages.get("error.application_core.asset.service.impl.user_comic_asset_service_impl.7"));
        }
        validateUserExists(dto.getUserId());
    }

    private void validateGenParams(GenerationParams genParams, boolean isEconomyMode, boolean isImageGen) {
        if (genParams == null) {
            return;
        }

        if (isEconomyMode) {
            log.info(Messages.get("log.application_core.service.impl.media_generation_biz_service_impl.11"));
            return;
        }

        log.info(Messages.get("log.application_core.service.impl.media_generation_biz_service_impl.12"));

        if (isImageGen && StringUtils.isEmpty(genParams.getImagePrompt())) {
            throw new ServiceException(
                    Messages.get("error.application_core.service.impl.media_generation_biz_service_impl.7"));
        }
        if (!isImageGen && StringUtils.isEmpty(genParams.getVideoPrompt())) {
            throw new ServiceException(
                    Messages.get("error.application_core.service.impl.media_generation_biz_service_impl.8"));
        }

        validateAssetIdsExist(genParams);

        validatePromptParamsExist(genParams);
    }

    private void validateAssetIdsExist(GenerationParams genParams) {
        Set<Long> allAssetIds = new LinkedHashSet<>();
        parseAndCollectIds(allAssetIds, genParams.getSceneIds());
        parseAndCollectIds(allAssetIds, genParams.getCharacterIds());
        parseAndCollectIds(allAssetIds, genParams.getPropIds());
        parseAndCollectIds(allAssetIds, genParams.getPoseIds());
        parseAndCollectIds(allAssetIds, genParams.getExpressionIds());
        parseAndCollectIds(allAssetIds, genParams.getEffectIds());
        parseAndCollectIds(allAssetIds, genParams.getSketchIds());

        if (allAssetIds.isEmpty()) {
            return;
        }

        LambdaQueryWrapper<RightHandComicAsset> wrapper = Wrappers.<RightHandComicAsset>lambdaQuery()
                .in(RightHandComicAsset::getId, allAssetIds)
                .eq(RightHandComicAsset::getDelFlag, "0");
        List<RightHandComicAsset> existAssets = rightHandComicAssetService.list(wrapper);
        Set<Long> existIds =
                existAssets.stream().map(RightHandComicAsset::getId).collect(Collectors.toSet());

        Set<Long> missingIds = new LinkedHashSet<>(allAssetIds);
        missingIds.removeAll(existIds);
        if (!missingIds.isEmpty()) {
            throw new ServiceException(
                    Messages.get("error.application_core.service.impl.media_generation_biz_service_impl.9"));
        }
    }

    private void validatePromptParamsExist(GenerationParams genParams) {
        Map<String, String> fieldNameMap = new LinkedHashMap<>();
        if (StringUtils.isNotEmpty(genParams.getShotSize())) {
            fieldNameMap.put(genParams.getShotSize(), "景别");
        }
        if (StringUtils.isNotEmpty(genParams.getCameraAngle())) {
            fieldNameMap.put(genParams.getCameraAngle(), "拍摄角度");
        }
        if (StringUtils.isNotEmpty(genParams.getFocalLength())) {
            fieldNameMap.put(genParams.getFocalLength(), "焦距");
        }
        if (StringUtils.isNotEmpty(genParams.getColorTone())) {
            fieldNameMap.put(genParams.getColorTone(), "色彩色调");
        }
        if (StringUtils.isNotEmpty(genParams.getLighting())) {
            fieldNameMap.put(genParams.getLighting(), "光线");
        }
        if (StringUtils.isNotEmpty(genParams.getExposureBlur())) {
            fieldNameMap.put(genParams.getExposureBlur(), "曝光虚化");
        }
        if (StringUtils.isNotEmpty(genParams.getCameraMovement())) {
            fieldNameMap.put(genParams.getCameraMovement(), "运镜");
        }
        if (StringUtils.isNotEmpty(genParams.getShootingTechnique())) {
            fieldNameMap.put(genParams.getShootingTechnique(), "拍摄技法");
        }

        if (fieldNameMap.isEmpty()) {
            return;
        }

        Set<String> promptNames = fieldNameMap.keySet();
        LambdaQueryWrapper<RightHandPromptLib> wrapper = Wrappers.<RightHandPromptLib>lambdaQuery()
                .in(RightHandPromptLib::getPromptName, promptNames)
                .eq(RightHandPromptLib::getDelFlag, "0")
                .eq(RightHandPromptLib::getStatus, "0");
        List<RightHandPromptLib> existPrompts = rightHandPromptLibService.list(wrapper);
        Set<String> existNames =
                existPrompts.stream().map(RightHandPromptLib::getPromptName).collect(Collectors.toSet());

        List<String> invalidItems = new ArrayList<>();
        for (Map.Entry<String, String> entry : fieldNameMap.entrySet()) {
            if (!existNames.contains(entry.getKey())) {
                invalidItems.add(entry.getValue() + "「" + entry.getKey() + "」");
            }
        }
        if (!invalidItems.isEmpty()) {
            throw new ServiceException(
                    Messages.get("error.application_core.service.impl.media_generation_biz_service_impl.10"));
        }
    }

    private void validateUserExists(Long userId) {
        if (sysUserService.selectUserById(userId) == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.service.impl.gen_result_callback_service_impl.7"));
        }
    }

    private RightHandStoryboard validateAndGetStoryboard(Long storyboardId, Long userId) {
        RightHandStoryboard storyboard = rightHandStoryboardService.selectRightHandStoryboardById(storyboardId);
        if (storyboard == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.service.impl.media_generation_biz_service_impl.11"));
        }
        if (!"0".equals(storyboard.getDelFlag())) {
            throw new ServiceException(
                    Messages.get("error.application_core.service.impl.media_generation_biz_service_impl.12"));
        }
        if (!userId.equals(storyboard.getUserId())) {
            throw new ServiceException(
                    Messages.get("error.application_core.service.impl.media_generation_biz_service_impl.13"));
        }
        return storyboard;
    }
}
