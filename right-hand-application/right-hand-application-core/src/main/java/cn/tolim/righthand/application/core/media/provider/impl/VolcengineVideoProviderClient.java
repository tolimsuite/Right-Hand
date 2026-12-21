package cn.tolim.righthand.application.core.media.provider.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.common.error.ErrorNormalizer;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.constants.MediaInternalOptionKeys;
import cn.tolim.righthand.application.core.media.constants.VolcengineConstants;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.ReferenceAudioInput;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.provider.ReferenceAudioLimiter;
import cn.tolim.righthand.application.core.media.provider.ReferenceImageBase64Support;
import cn.tolim.righthand.application.core.media.provider.ReferenceImageLimiter;
import cn.tolim.righthand.application.core.media.provider.ReferencePromptSanitizer;
import cn.tolim.righthand.application.core.media.provider.VideoProviderClient;
import cn.tolim.righthand.application.core.media.util.ModelCapabilityResolver;
import cn.tolim.righthand.application.core.media.util.ModelCapabilityValidator;
import cn.tolim.righthand.communal.constant.HttpConstants;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.volcengine.ark.runtime.model.content.generation.CreateContentGenerationTaskRequest;
import com.volcengine.ark.runtime.model.content.generation.CreateContentGenerationTaskResult;
import com.volcengine.ark.runtime.model.content.generation.GetContentGenerationTaskResponse;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class VolcengineVideoProviderClient implements VideoProviderClient {

    private static final ObjectMapper OBJECT_MAPPER =
            new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private static final int DEFAULT_MAX_REFERENCE_IMAGES = 9;
    private static final int DEFAULT_MAX_REFERENCE_VIDEOS = 10;

    private static final String SCENE_LEGACY = "legacy";
    private static final String SCENE_TEXT = "text";
    private static final String SCENE_FIRST_FRAME = "first_frame";
    private static final String SCENE_FIRST_LAST_FRAME = "first_last_frame";
    private static final String SCENE_REFERENCE = "reference";
    private static final String SCENE_EDIT = "edit";
    private static final String SCENE_EXTEND = "extend";

    private static final String OPTION_SERVICE_TIER = "service_tier";
    private static final String OPTION_EXECUTION_EXPIRES_AFTER = "execution_expires_after";
    private static final String OPTION_PRIORITY = "priority";
    private static final String OPTION_SAFETY_IDENTIFIER = "safety_identifier";
    private static final String OPTION_FRAMES = "frames";
    private static final String OPTION_DRAFT = "draft";
    private static final String OPTION_DRAFT_TASK_ID = "draft_task_id";
    private static final String OPTION_TOOLS = "tools";
    private static final Set<String> STRICT_ARK_OPTION_KEYS = Set.of(
            "lastFrameImageUrl",
            "endImageUrl",
            "end_image_url",
            "referenceImages",
            "images",
            "featureVideoUrl",
            "referenceVideoUrl",
            "baseVideoUrl",
            "inputVideoUrl",
            "videoUrl",
            "video_url",
            "referenceVideos",
            "videos",
            "referenceVideoDurations",
            "videoDurations",
            "inputVideoDurations",
            "inputVideoSeconds",
            "referenceVideoSeconds",
            "videoSeconds",
            "resolution",
            "size",
            "ratio",
            "aspect_ratio",
            "generate_audio",
            "audio",
            "seed",
            "enhance_prompt",
            "omni_reference_task_type",
            "generateMode",
            "start_end",
            "videoScenario",
            "operation");
    private static final Set<String> REQUEST_OPTION_KEYS = Set.of(
            "lastFrameImageUrl",
            "endImageUrl",
            "end_image_url",
            "referenceImages",
            "images",
            "featureVideoUrl",
            "referenceVideoUrl",
            "baseVideoUrl",
            "inputVideoUrl",
            "videoUrl",
            "video_url",
            "referenceVideos",
            "videos",
            "referenceVideoDurations",
            "videoDurations",
            "inputVideoDurations",
            "inputVideoSeconds",
            "referenceVideoSeconds",
            "videoSeconds",
            "resolution",
            "size",
            "ratio",
            "aspect_ratio",
            "generate_audio",
            "audio",
            "watermark",
            "seed",
            "camera_fixed",
            "return_last_frame",
            "callback_url",
            "omni_reference_task_type",
            "output_format",
            "generateMode",
            "start_end",
            "videoScenario",
            "operation",
            OPTION_SERVICE_TIER,
            OPTION_EXECUTION_EXPIRES_AFTER,
            OPTION_PRIORITY,
            OPTION_SAFETY_IDENTIFIER,
            OPTION_FRAMES,
            OPTION_DRAFT,
            OPTION_DRAFT_TASK_ID,
            OPTION_TOOLS);

    @Override
    public String protocol() {
        return VolcengineConstants.PROTOCOL_SEEDANCE_VIDEO;
    }

    @Override
    public Integer fallbackMaxReferenceImages(AiModelConfigVo modelConfig) {
        return DEFAULT_MAX_REFERENCE_IMAGES;
    }

    @Override
    public Integer fallbackMaxReferenceVideos(AiModelConfigVo modelConfig) {
        return DEFAULT_MAX_REFERENCE_VIDEOS;
    }

    @Override
    public boolean supportsProviderCode(String providerCode) {
        return providerCode != null && VolcengineConstants.PROVIDER_CODE.equalsIgnoreCase(providerCode.trim());
    }

    @Override
    public ProviderSubmitResult submit(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        request = withoutRelayStoryboardContext(modelConfig, request);
        boolean strictArk = usesStrictArkContract(modelConfig);
        if (strictArk) {
            MediaVideoGenerateRequest outbound = new MediaVideoGenerateRequest();
            BeanUtil.copyProperties(request, outbound);
            request = outbound;
        }
        String effectiveModel = resolveEffectiveModel(modelConfig, request);
        List<CreateContentGenerationTaskRequest.Content> contents = buildContents(request, modelConfig);
        Object createRequest = strictArk
                ? buildStrictArkRequest(effectiveModel, contents, request, modelConfig, false)
                : buildCreateRequest(effectiveModel, contents, request, modelConfig);

        log.info(Messages.get(
                "log.application_core.media.provider.impl.volcengine_video_provider_client.1",
                effectiveModel,
                StringUtils.length(request.getPrompt())));

        String arkBody = null;
        if (strictArk) {
            try {
                arkBody = strictArkWireBody(OBJECT_MAPPER.writeValueAsString(createRequest), request);
            } catch (Exception ex) {
                return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures
                        .localPreparationFailure(ex);
            }
        }
        CreateContentGenerationTaskResult result;
        try {
            String body = strictArk
                    ? arkBody
                    : cn.tolim.righthand.application.core.model.definition.ModelConfiguredRequestBody.applyJson(
                            modelConfig, OBJECT_MAPPER.writeValueAsString(createRequest), request);
            HttpResult response = doPost(buildSubmitUrl(modelConfig), modelConfig.getApiKey(), body);
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.error(Messages.get(
                        "log.application_core.media.provider.impl.volcengine_video_provider_client.2",
                        effectiveModel,
                        response.statusCode(),
                        StringUtils.length(response.body())));
                if (strictArk) {
                    String id = cn.tolim.righthand.application.core.media.provider.ProviderResponseHelper.readText(
                            cn.tolim.righthand.application.core.media.provider.ProviderResponseHelper.readTree(
                                    response.body()),
                            "id",
                            "details.generation_id",
                            "error.details.generation_id");
                    if (StringUtils.isNotBlank(id)) {
                        ProviderSubmitResult accepted = cn.tolim.righthand.application.core.media.provider
                                .ProviderSubmissionFailures.unknownResponse(Messages.get(
                                "error.application_core.media.provider.impl.volcengine_video_provider_client.4"));
                        accepted.setProviderTaskId(id);
                        return accepted;
                    }
                }
                ProviderSubmitResult rejection =
                        cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.httpResponse(
                                response.statusCode(), response.body(), effectiveModel);
                if (strictArk && rejection.getConfirmedFailureCode() != null) {
                    applyStrictArkError(rejection, modelConfig, response.statusCode(), response.body());
                }
                return rejection;
            }
            com.fasterxml.jackson.databind.JsonNode envelope = OBJECT_MAPPER.readTree(response.body());
            if (envelope != null && envelope.path("error").isObject()) {
                if (StringUtils.isNotBlank(envelope.path("id").asText(null))) {
                    ProviderSubmitResult accepted =
                            cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures
                                    .unknownResponse(Messages.get(
                                    "error.application_core.media.provider.impl.volcengine_video_provider_client.5"));
                    accepted.setProviderTaskId(envelope.path("id").asText());
                    return accepted;
                }
                ProviderSubmitResult rejection =
                        cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.reportedFailure(
                                response.body(), effectiveModel);
                if (strictArk && rejection.getConfirmedFailureCode() != null) {
                    applyStrictArkError(rejection, modelConfig, response.statusCode(), response.body());
                }
                return rejection;
            }
            result = OBJECT_MAPPER.readValue(response.body(), CreateContentGenerationTaskResult.class);
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.media.provider.impl.volcengine_video_provider_client.3",
                            effectiveModel),
                    e);
            return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.unknownResponse(
                    e.getMessage());
        }

        String taskId = result == null ? null : result.getId();
        if (StringUtils.isBlank(taskId))
            return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.unknownResponse(
                    Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.6"));
        log.info(Messages.get("log.application_core.media.provider.impl.volcengine_video_provider_client.4", taskId));

        return ProviderSubmitResult.builder()
                .providerTaskId(taskId)
                .rawResponse(JSONUtil.toJsonStr(result))
                .build();
    }

    @Override
    public ProviderTaskResult query(AiModelConfigVo modelConfig, String providerTaskId) {
        String raw;
        try {
            HttpResult response = doGet(buildQueryUrl(modelConfig, providerTaskId), modelConfig.getApiKey());
            raw = response.body();
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn(Messages.get(
                        "log.application_core.media.provider.impl.volcengine_video_provider_client.5",
                        providerTaskId,
                        response.statusCode(),
                        StringUtils.length(raw)));
                return ProviderTaskResult.builder()
                        .status(VolcengineConstants.TASK_STATUS_PROCESSING)
                        .errorMessage(
                                Messages.get(
                                        "error.application_core.media.provider.impl.configurable_async_image_provider_client.9"))
                        .rawResponse(raw)
                        .querySuccessful(Boolean.FALSE)
                        .terminalConfirmed(Boolean.FALSE)
                        .build();
            }
            return parseQueryResponse(modelConfig, raw, providerTaskId);
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.media.provider.impl.volcengine_video_provider_client.6",
                            providerTaskId),
                    e);
            return ProviderTaskResult.builder()
                    .status(VolcengineConstants.TASK_STATUS_PROCESSING)
                    .errorMessage(Messages.get(
                            "error.application_core.media.provider.impl.configurable_async_image_provider_client.9"))
                    .querySuccessful(Boolean.FALSE)
                    .terminalConfirmed(Boolean.FALSE)
                    .build();
        }
    }

    ProviderTaskResult parseQueryResponse(AiModelConfigVo modelConfig, String raw, String providerTaskId)
            throws Exception {
        GetContentGenerationTaskResponse resp = OBJECT_MAPPER.readValue(raw, GetContentGenerationTaskResponse.class);
        String videoUrl = null;
        if (resp.getContent() != null) {
            videoUrl = resp.getContent().getVideoUrl();
        }

        String errorMessage = null;
        if (resp.getError() != null) {
            errorMessage = resp.getError().getMessage();
        }

        boolean arkEnded = usesStrictArkContract(modelConfig)
                && ("expired".equalsIgnoreCase(resp.getStatus()) || "cancelled".equalsIgnoreCase(resp.getStatus()));
        String normalized = arkEnded ? VolcengineConstants.TASK_STATUS_FAILED : normalizeStatus(resp.getStatus());
        log.info(Messages.get(
                "log.application_core.media.provider.impl.volcengine_video_provider_client.7",
                providerTaskId,
                resp.getStatus(),
                normalized));

        if (!arkEnded && !isKnownStatus(resp.getStatus())) {
            return ProviderTaskResult.builder()
                    .status(VolcengineConstants.TASK_STATUS_PROCESSING)
                    .errorMessage(
                            StringUtils.isBlank(resp.getStatus())
                                    ? Messages.get(
                                            "error.application_core.media.provider.impl.vidu_video_provider_client.14")
                                    : Messages.get(
                                                    "error.application_core.media.provider.impl.agnes_video_provider_client.16")
                                            + resp.getStatus())
                    .rawResponse(raw)
                    .querySuccessful(Boolean.FALSE)
                    .providerStatus(resp.getStatus())
                    .terminalConfirmed(Boolean.FALSE)
                    .build();
        }
        if (VolcengineConstants.TASK_STATUS_SUCCEEDED.equals(normalized) && StringUtils.isBlank(videoUrl)) {
            return ProviderTaskResult.builder()
                    .status(VolcengineConstants.TASK_STATUS_PROCESSING)
                    .errorMessage(
                            Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.13"))
                    .rawResponse(raw)
                    .querySuccessful(Boolean.FALSE)
                    .providerStatus(resp.getStatus())
                    .terminalConfirmed(Boolean.FALSE)
                    .build();
        }
        int completionTokens = resp.getUsage() == null ? 0 : resp.getUsage().getCompletionTokens();
        int totalTokens = resp.getUsage() == null ? 0 : resp.getUsage().getTotalTokens();
        if (VolcengineConstants.TASK_STATUS_SUCCEEDED.equals(normalized)
                && requiresPositiveCompletionTokens(modelConfig)
                && completionTokens <= 0) {
            return ProviderTaskResult.builder()
                    .status(VolcengineConstants.TASK_STATUS_PROCESSING)
                    .errorMessage(Messages.get(
                            "error.application_core.media.provider.impl.volcengine_video_provider_client.7"))
                    .rawResponse(raw)
                    .querySuccessful(Boolean.FALSE)
                    .providerStatus(resp.getStatus())
                    .terminalConfirmed(Boolean.FALSE)
                    .build();
        }
        return ProviderTaskResult.builder()
                .status(normalized)
                .resultUrl(videoUrl)
                .errorMessage(errorMessage)
                .rawResponse(raw)
                .querySuccessful(Boolean.TRUE)
                .providerStatus(resp.getStatus())
                .terminalConfirmed(arkEnded || isTerminalStatus(resp.getStatus()))
                .videoDurationSeconds(
                        resp.getDuration() == null || resp.getDuration() <= 0
                                ? null
                                : Math.toIntExact(Math.min(resp.getDuration(), Integer.MAX_VALUE)))
                .completionTokens(completionTokens <= 0 ? null : completionTokens)
                .totalTokens(totalTokens <= 0 ? null : totalTokens)
                .build();
    }

    private boolean requiresPositiveCompletionTokens(AiModelConfigVo modelConfig) {
        if (modelConfig == null || StringUtils.isBlank(modelConfig.getBillingRuleJson())) {
            return false;
        }
        try {
            JSONObject billingRule = JSONUtil.parseObj(modelConfig.getBillingRuleJson());
            return "TOKEN".equalsIgnoreCase(billingRule.getStr("meterType"))
                    && "VIDEO".equalsIgnoreCase(billingRule.getStr("chargeType"));
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.volcengine_video_provider_client.8",
                    modelConfig.getModelCode(),
                    ex.getMessage()));
            return false;
        }
    }

    List<CreateContentGenerationTaskRequest.Content> buildContents(
            MediaVideoGenerateRequest request, AiModelConfigVo modelConfig) {
        return buildContents(request, modelConfig, true);
    }

    private List<CreateContentGenerationTaskRequest.Content> buildContents(
            MediaVideoGenerateRequest request, AiModelConfigVo modelConfig, boolean convertImagesToBase64) {
        validateSceneMaterials(request, modelConfig);
        validateSupportedRequestOptions(request, modelConfig);
        List<CreateContentGenerationTaskRequest.Content> contents = new ArrayList<>();
        Map<String, Object> options = request.getOptions();
        String scene = resolveScene(modelConfig);
        boolean useBase64 = convertImagesToBase64 && ReferenceImageBase64Support.isBase64Enabled(modelConfig);

        if (StringUtils.isNotBlank(request.getPrompt())) {
            contents.add(CreateContentGenerationTaskRequest.Content.builder()
                    .type(VolcengineConstants.CONTENT_TYPE_TEXT)
                    .text(request.getPrompt())
                    .build());
        }

        String lastFrameUrl = getLastFrameUrl(options);
        if (SCENE_FIRST_LAST_FRAME.equals(scene)) {
            require(
                    !hasRawReferenceVideos(options)
                            && !hasRawReferenceImages(options)
                            && !hasRawReferenceAudios(request),
                    Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.8"),
                    modelConfig);
            require(
                    StringUtils.isNotBlank(request.getImageUrl()) && StringUtils.isNotBlank(lastFrameUrl),
                    Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.9"),
                    modelConfig);
            contents.add(CreateContentGenerationTaskRequest.Content.builder()
                    .type(VolcengineConstants.CONTENT_TYPE_IMAGE_URL)
                    .imageUrl(CreateContentGenerationTaskRequest.ImageUrl.builder()
                            .url(toBase64IfEnabled(request.getImageUrl(), useBase64))
                            .build())
                    .role(VolcengineConstants.ROLE_FIRST_FRAME)
                    .build());
            contents.add(CreateContentGenerationTaskRequest.Content.builder()
                    .type(VolcengineConstants.CONTENT_TYPE_IMAGE_URL)
                    .imageUrl(CreateContentGenerationTaskRequest.ImageUrl.builder()
                            .url(toBase64IfEnabled(lastFrameUrl, useBase64))
                            .build())
                    .role(VolcengineConstants.ROLE_LAST_FRAME)
                    .build());
        } else if (SCENE_FIRST_FRAME.equals(scene)) {
            require(
                    !hasRawReferenceVideos(options)
                            && StringUtils.isBlank(lastFrameUrl)
                            && !hasRawReferenceImages(options)
                            && !hasRawReferenceAudios(request),
                    Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.10"),
                    modelConfig);
            require(
                    StringUtils.isNotBlank(request.getImageUrl()),
                    Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.11"),
                    modelConfig);
            contents.add(imageContent(request.getImageUrl(), VolcengineConstants.ROLE_FIRST_FRAME, useBase64));
        } else if (SCENE_REFERENCE.equals(scene) || SCENE_EDIT.equals(scene) || SCENE_EXTEND.equals(scene)) {
            List<String> referenceImages = collectReferenceImages(request, modelConfig);
            List<String> referenceVideos = collectReferenceVideos(options, modelConfig);
            List<ReferenceAudioInput> referenceAudios =
                    ReferenceAudioLimiter.limit(request.getReferenceAudios(), modelConfig, "Volcengine");
            require(
                    !SCENE_EDIT.equals(scene) && !SCENE_EXTEND.equals(scene) || !referenceVideos.isEmpty(),
                    Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.12"),
                    modelConfig);
            require(
                    !SCENE_REFERENCE.equals(scene)
                            || !referenceImages.isEmpty()
                            || !referenceVideos.isEmpty()
                            || !referenceAudios.isEmpty(),
                    Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.13"),
                    modelConfig);
            for (String refUrl : referenceImages) {
                contents.add(imageContent(refUrl, VolcengineConstants.ROLE_REFERENCE, useBase64));
            }
            for (String refUrl : referenceVideos) {
                contents.add(CreateContentGenerationTaskRequest.Content.builder()
                        .type(VolcengineConstants.CONTENT_TYPE_VIDEO_URL)
                        .videoUrl(CreateContentGenerationTaskRequest.VideoUrl.builder()
                                .url(refUrl)
                                .build())
                        .role(VolcengineConstants.ROLE_REFERENCE_VIDEO)
                        .build());
            }
            addReferenceAudios(contents, referenceAudios);
        } else if (SCENE_TEXT.equals(scene)) {
            require(
                    StringUtils.isBlank(request.getImageUrl())
                            && StringUtils.isBlank(lastFrameUrl)
                            && !hasRawReferenceImages(options)
                            && !hasRawReferenceVideos(options)
                            && !hasRawReferenceAudios(request),
                    Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.14"),
                    modelConfig);
        } else {
            if (StringUtils.isNotBlank(request.getImageUrl()) && StringUtils.isNotBlank(lastFrameUrl)) {
                contents.add(imageContent(request.getImageUrl(), VolcengineConstants.ROLE_FIRST_FRAME, useBase64));
                contents.add(imageContent(lastFrameUrl, VolcengineConstants.ROLE_LAST_FRAME, useBase64));
            } else {
                List<String> referenceImages = collectReferenceImages(request, modelConfig);
                if (!referenceImages.isEmpty()) {
                    for (String refUrl : referenceImages) {
                        contents.add(imageContent(refUrl, VolcengineConstants.ROLE_REFERENCE, useBase64));
                    }
                } else if (StringUtils.isNotBlank(request.getImageUrl())) {
                    contents.add(imageContent(request.getImageUrl(), null, useBase64));
                }
                for (String refUrl : collectReferenceVideos(options, modelConfig)) {
                    contents.add(CreateContentGenerationTaskRequest.Content.builder()
                            .type(VolcengineConstants.CONTENT_TYPE_VIDEO_URL)
                            .videoUrl(CreateContentGenerationTaskRequest.VideoUrl.builder()
                                    .url(refUrl)
                                    .build())
                            .role(VolcengineConstants.ROLE_REFERENCE_VIDEO)
                            .build());
                }
            }
            addReferenceAudios(
                    contents, ReferenceAudioLimiter.limit(request.getReferenceAudios(), modelConfig, "Volcengine"));
        }

        applySeedancePromptContract(request, contents, modelConfig);
        return contents;
    }

    private void applySeedancePromptContract(
            MediaVideoGenerateRequest request,
            List<CreateContentGenerationTaskRequest.Content> contents,
            AiModelConfigVo modelConfig) {
        int imageCount = 0;
        int videoCount = 0;
        int audioCount = 0;
        for (CreateContentGenerationTaskRequest.Content content : contents) {
            if (VolcengineConstants.CONTENT_TYPE_IMAGE_URL.equals(content.getType())) {
                imageCount++;
            } else if (VolcengineConstants.CONTENT_TYPE_VIDEO_URL.equals(content.getType())) {
                videoCount++;
            } else if (VolcengineConstants.CONTENT_TYPE_AUDIO_URL.equals(content.getType())) {
                audioCount++;
            }
        }
        ReferencePromptSanitizer.sanitizeInPlaceForSeedance(request, imageCount, videoCount, audioCount);
        int maxImages = readCapabilityInt(modelConfig, "maxReferenceImages", -1);
        int maxVideos = readCapabilityInt(modelConfig, "maxReferenceVideos", -1);
        int maxAudios = readCapabilityInt(modelConfig, "maxReferenceAudios", -1);
        int maxMaterials = readCapabilityInt(modelConfig, "maxReferenceMaterials", -1);
        require(maxImages < 0 || imageCount <= maxImages, "reference image count exceeded", modelConfig);
        require(maxVideos < 0 || videoCount <= maxVideos, "reference video count exceeded", modelConfig);
        require(maxAudios < 0 || audioCount <= maxAudios, "reference audio count exceeded", modelConfig);
        require(
                maxMaterials < 0 || imageCount + videoCount + audioCount <= maxMaterials,
                "reference material count exceeded",
                modelConfig);
        if (Boolean.TRUE.equals(readCapabilityBoolean(modelConfig, "referenceAudioRequiresVisualInput"))) {
            require(
                    audioCount == 0 || imageCount + videoCount > 0,
                    "reference audio requires image or video",
                    modelConfig);
        }
        if (!contents.isEmpty()
                && VolcengineConstants.CONTENT_TYPE_TEXT.equals(contents.get(0).getType())) {
            contents.set(
                    0,
                    CreateContentGenerationTaskRequest.Content.builder()
                            .type(VolcengineConstants.CONTENT_TYPE_TEXT)
                            .text(request.getPrompt())
                            .build());
        }
    }

    private CreateContentGenerationTaskRequest.Content imageContent(String url, String role, boolean useBase64) {
        return CreateContentGenerationTaskRequest.Content.builder()
                .type(VolcengineConstants.CONTENT_TYPE_IMAGE_URL)
                .imageUrl(CreateContentGenerationTaskRequest.ImageUrl.builder()
                        .url(toBase64IfEnabled(url, useBase64))
                        .build())
                .role(role)
                .build();
    }

    private void addReferenceAudios(
            List<CreateContentGenerationTaskRequest.Content> contents, List<ReferenceAudioInput> referenceAudios) {
        for (ReferenceAudioInput audio : referenceAudios) {
            if (audio == null || StringUtils.isBlank(audio.getSampleUrl())) {
                continue;
            }
            contents.add(CreateContentGenerationTaskRequest.Content.builder()
                    .type(VolcengineConstants.CONTENT_TYPE_AUDIO_URL)
                    .audioUrl(CreateContentGenerationTaskRequest.AudioUrl.builder()
                            .url(audio.getSampleUrl())
                            .build())
                    .role(VolcengineConstants.ROLE_REFERENCE_AUDIO)
                    .build());
        }
    }

    private List<String> collectReferenceImages(MediaVideoGenerateRequest request, AiModelConfigVo modelConfig) {
        Set<String> images = new LinkedHashSet<>();
        if (StringUtils.isNotBlank(request.getImageUrl())) {
            images.add(request.getImageUrl());
        }
        images.addAll(getOptionStringList(request.getOptions(), VolcengineConstants.OPTIONS_REFERENCE_IMAGES));
        images.addAll(getOptionStringList(request.getOptions(), "images"));
        return ReferenceImageLimiter.limit(
                new ArrayList<>(images), modelConfig, DEFAULT_MAX_REFERENCE_IMAGES, "Volcengine");
    }

    private List<String> collectReferenceVideos(Map<String, Object> options, AiModelConfigVo modelConfig) {
        Set<String> videos = new LinkedHashSet<>();
        for (String key : new String[] {
            "featureVideoUrl",
            VolcengineConstants.OPTIONS_REFERENCE_VIDEO_URL,
            "baseVideoUrl",
            "inputVideoUrl",
            "videoUrl",
            "video_url"
        }) {
            String value = getOptionString(options, key);
            if (StringUtils.isNotBlank(value)) {
                videos.add(value);
            }
        }
        videos.addAll(getOptionStringList(options, VolcengineConstants.OPTIONS_REFERENCE_VIDEOS));
        videos.addAll(getOptionStringList(options, "videos"));
        int max = readCapabilityInt(modelConfig, "maxReferenceVideos", DEFAULT_MAX_REFERENCE_VIDEOS);
        List<String> result = new ArrayList<>(videos);
        if (max == 0) {
            if (!result.isEmpty()) {
                log.info(Messages.get(
                        "log.application_core.media.provider.impl.volcengine_video_provider_client.9", result.size()));
                throw new ServiceException(Messages.get(
                        "error.application_core.media.provider.impl.configurable_async_video_provider_client.1"));
            }
            return result;
        }
        if (max > 0 && result.size() > max) {
            log.info(Messages.get(
                    "log.application_core.media.provider.impl.volcengine_video_provider_client.10",
                    max,
                    result.size()));
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.configurable_async_video_provider_client.2"));
        }
        return result;
    }

    private boolean hasRawReferenceVideos(Map<String, Object> options) {
        if (options == null || options.isEmpty()) {
            return false;
        }
        for (String key : new String[] {
            "featureVideoUrl",
            VolcengineConstants.OPTIONS_REFERENCE_VIDEO_URL,
            "baseVideoUrl",
            "inputVideoUrl",
            "videoUrl",
            "video_url"
        }) {
            if (StringUtils.isNotBlank(getOptionString(options, key))) {
                return true;
            }
        }
        return !getOptionStringList(options, VolcengineConstants.OPTIONS_REFERENCE_VIDEOS)
                        .isEmpty()
                || !getOptionStringList(options, "videos").isEmpty();
    }

    private boolean hasRawReferenceImages(Map<String, Object> options) {
        return !getOptionStringList(options, VolcengineConstants.OPTIONS_REFERENCE_IMAGES)
                        .isEmpty()
                || !getOptionStringList(options, "images").isEmpty();
    }

    private boolean hasRawReferenceAudios(MediaVideoGenerateRequest request) {
        if (request == null || request.getReferenceAudios() == null) {
            return false;
        }
        return request.getReferenceAudios().stream()
                .anyMatch(audio -> audio != null && StringUtils.isNotBlank(audio.getSampleUrl()));
    }

    private String toBase64IfEnabled(String imageUrl, boolean useBase64) {
        if (!useBase64 || StringUtils.isBlank(imageUrl)) {
            return imageUrl;
        }
        List<String> converted = ReferenceImageBase64Support.toDataUris(Collections.singletonList(imageUrl));
        return converted.get(0);
    }

    CreateContentGenerationTaskRequest buildCreateRequest(
            String model,
            List<CreateContentGenerationTaskRequest.Content> contents,
            MediaVideoGenerateRequest request,
            AiModelConfigVo modelConfig) {

        validateSceneOptions(request, modelConfig);
        CreateContentGenerationTaskRequest.Builder builder = CreateContentGenerationTaskRequest.builder()
                .model(model)
                .content(contents)
                .watermark(VolcengineConstants.DEFAULT_WATERMARK);

        String ratio = resolveRatio(request, modelConfig);
        if (StringUtils.isNotBlank(ratio)) {
            builder.ratio(ratio);
        }
        String resolution = resolveResolution(request, modelConfig);
        if (StringUtils.isNotBlank(resolution)) {
            builder.resolution(resolution.trim().toLowerCase());
        }

        if (request.getDurationSeconds() != null) {
            builder.duration(request.getDurationSeconds().longValue());
        } else if (modelConfig.getDefaultDurationSeconds() != null) {
            builder.duration(modelConfig.getDefaultDurationSeconds().longValue());
        } else {
            builder.duration(VolcengineConstants.DEFAULT_VIDEO_DURATION_SECONDS);
        }

        applyVideoOptions(builder, request, modelConfig);

        return builder.build();
    }

    public static void validateFullRequest(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        validateFullRequest(modelConfig, request, false);
    }

    public static void validateFullRequest(
            AiModelConfigVo modelConfig, MediaVideoGenerateRequest request, boolean promptPending) {
        request = withoutRelayStoryboardContext(modelConfig, request);
        VolcengineVideoProviderClient validator = new VolcengineVideoProviderClient();
        if (validator.usesStrictArkContract(modelConfig)) {
            MediaVideoGenerateRequest outbound = new MediaVideoGenerateRequest();
            BeanUtil.copyProperties(request, outbound);
            List<CreateContentGenerationTaskRequest.Content> contents =
                    validator.buildContents(outbound, modelConfig, false);
            validator.buildStrictArkRequest(
                    validator.resolveEffectiveModel(modelConfig, outbound),
                    contents,
                    outbound,
                    modelConfig,
                    promptPending);
            return;
        }
        List<CreateContentGenerationTaskRequest.Content> contents =
                validator.buildContents(request, modelConfig, false);
        ModelCapabilityValidator.validatePrompt(modelConfig, request.getPrompt());
        validator.buildCreateRequest(
                validator.resolveEffectiveModel(modelConfig, request), contents, request, modelConfig);
    }

    private void applyStrictArkError(
            ProviderSubmitResult rejection, AiModelConfigVo config, int httpStatus, String body) {
        var error = ErrorNormalizer.classify(config.getProviderCode(), config.getModelCode(), httpStatus, body);
        rejection.setErrorDetailJson(TaskErrorSnapshot.write(error));
        rejection.setSubmissionErrorMessage(error.getUserMessage());
        var envelope = cn.tolim.righthand.application.core.media.provider.ProviderResponseHelper.readTree(body);
        String code = cn.tolim.righthand.application.core.media.provider.ProviderResponseHelper.readText(
                envelope, "error.code", "code");
        if (code != null && code.matches("[A-Za-z][A-Za-z0-9_.-]{0,63}")) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.volcengine_video_provider_client.11",
                    config.getProviderCode(),
                    httpStatus,
                    code));
        }
    }

    private boolean usesStrictArkContract(AiModelConfigVo modelConfig) {
        return Boolean.TRUE.equals(readCapabilityBoolean(modelConfig, "strictArkCompatibility"));
    }

    private String strictArkWireBody(String json, MediaVideoGenerateRequest request) throws Exception {
        Map<String, Object> body = OBJECT_MAPPER.readValue(json, new TypeReference<>() {});
        String protectedJson = OBJECT_MAPPER.writeValueAsString(
                cn.tolim.righthand.application.core.media.security.PromptConfidentialityPolicy.protectMediaBody(
                        body, request));
        if (protectedJson.getBytes(StandardCharsets.UTF_8).length > 64_000_000) {
            throw cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.notSent(
                    Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.15"));
        }
        return protectedJson;
    }

    private Map<String, Object> buildStrictArkRequest(
            String model,
            List<CreateContentGenerationTaskRequest.Content> contents,
            MediaVideoGenerateRequest request,
            AiModelConfigVo config,
            boolean promptPending) {
        Map<String, Object> options = request.getOptions() == null ? Map.of() : request.getOptions();
        String prompt = request.getPrompt();
        require(
                promptPending || !contents.isEmpty(),
                Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.16"),
                config);
        require(
                prompt == null || prompt.codePointCount(0, prompt.length()) <= 15000,
                Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.17"),
                config);
        require(
                contents.size() <= 21,
                Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.18"),
                config);
        List<Map<String, Object>> media = new ArrayList<>(contents.size());
        for (var content : contents) {
            String type = content.getType();
            if (VolcengineConstants.CONTENT_TYPE_TEXT.equals(type)) {
                require(
                        StringUtils.isNotBlank(content.getText()),
                        Messages.get(
                                "error.application_core.platform.service.impl.right_hand_user_comic_asset_service_impl.1"),
                        config);
                media.add(Map.of("type", type, "text", content.getText()));
                continue;
            }
            String url = switch (type) {
                case VolcengineConstants.CONTENT_TYPE_IMAGE_URL ->
                    content.getImageUrl().getUrl();
                case VolcengineConstants.CONTENT_TYPE_VIDEO_URL ->
                    content.getVideoUrl().getUrl();
                case VolcengineConstants.CONTENT_TYPE_AUDIO_URL ->
                    content.getAudioUrl().getUrl();
                default ->
                    throw new ServiceException(Messages.get(
                            "error.application_core.media.provider.impl.volcengine_video_provider_client.1"));
            };
            validateStrictArkMediaUrl(url, type.substring(0, type.length() - "_url".length()), config);
            require(
                    StringUtils.isNotBlank(content.getRole()),
                    Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.19"),
                    config);
            media.add(Map.of("type", type, "role", content.getRole(), type, Map.of("url", url)));
        }
        String resolution = resolveResolution(request, config);
        String ratio = resolveRatio(request, config);
        Integer duration = request.getDurationSeconds() == null
                ? config.getDefaultDurationSeconds()
                : request.getDurationSeconds();
        require(
                "1080p".equalsIgnoreCase(resolution),
                Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.20"),
                config);
        require(
                isSeedance25Ratio(ratio) && !"adaptive".equalsIgnoreCase(ratio),
                Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.21"),
                config);
        require(
                duration != null && duration >= 4 && duration <= 30,
                Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.22"),
                config);
        validateCapabilityOption(config, "sizeOptions", resolution, "resolution unsupported");
        validateCapabilityOption(config, "aspectRatioOptions", ratio, "ratio unsupported");
        validateCapabilityOption(config, "durationOptions", String.valueOf(duration), "duration unsupported");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("content", media);
        body.put("duration", duration);
        body.put("ratio", ratio);
        body.put("resolution", "1080p");
        Boolean audio = resolveGenerateAudio(request);
        if (audio != null) {
            body.put("generate_audio", audio);
        }
        if (options.get("enhance_prompt") != null) {
            body.put("enhance_prompt", requireBooleanOption(options, "enhance_prompt", config));
        }
        if (options.containsKey("seed")) {
            long seed = requireLongOption(options, "seed", config);
            require(
                    seed >= -1 && seed <= 4294967295L,
                    Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.23"),
                    config);
            body.put("seed", seed);
        }
        if (options.containsKey("omni_reference_task_type")) {
            require(
                    "auto".equals(options.get("omni_reference_task_type")),
                    Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.24"),
                    config);
            body.put("omni_reference_task_type", "auto");
        }
        return body;
    }

    private void validateStrictArkMediaUrl(String source, String type, AiModelConfigVo config) {
        require(
                StringUtils.isNotBlank(source),
                Messages.get("error.application_core.media.provider.minimax_h3_video_request_builder.17"),
                config);
        if (source.startsWith("data:") && !"video".equals(type)) {
            require(
                    source.startsWith("data:" + type + "/") && source.indexOf(";base64,") > 0,
                    Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.25"),
                    config);
            return;
        }
        try {
            URI uri = URI.create(source);
            if ("asset".equals(uri.getScheme()) && source.matches("asset://[1-9][0-9]{0,18}")) {
                Long.parseLong(uri.getAuthority());
                return;
            }
            require(
                    source.length() <= 8192
                            && "https".equalsIgnoreCase(uri.getScheme())
                            && uri.getHost() != null
                            && uri.getRawUserInfo() == null
                            && uri.getRawFragment() == null,
                    Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.26"),
                    config);
        } catch (IllegalArgumentException invalidUrl) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.2"));
        }
    }

    private void validateSceneMaterials(MediaVideoGenerateRequest request, AiModelConfigVo modelConfig) {
        require(
                request != null,
                Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.50"),
                modelConfig);
        String scene = resolveScene(modelConfig);
        if (SCENE_LEGACY.equals(scene)) {
            return;
        }
        Map<String, Object> options = request.getOptions();
        String lastFrameUrl = getLastFrameUrl(options);
        List<String> videos = collectReferenceVideos(options, modelConfig);
        List<ReferenceAudioInput> audios =
                ReferenceAudioLimiter.limit(request.getReferenceAudios(), modelConfig, "Volcengine");
        int maxMaterials = readCapabilityInt(modelConfig, "maxReferenceMaterials", -1);
        int dispatchedMaterials = collectReferenceImages(request, modelConfig).size() + videos.size() + audios.size();
        require(
                maxMaterials <= 0 || dispatchedMaterials <= maxMaterials,
                Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.18"),
                modelConfig);
        if (SCENE_TEXT.equals(scene)) {
            require(
                    StringUtils.isBlank(request.getImageUrl())
                            && StringUtils.isBlank(lastFrameUrl)
                            && !hasRawReferenceImages(options)
                            && !hasRawReferenceVideos(options)
                            && !hasRawReferenceAudios(request),
                    Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.14"),
                    modelConfig);
        } else if (SCENE_FIRST_FRAME.equals(scene)) {
            require(
                    StringUtils.isNotBlank(request.getImageUrl()),
                    Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.11"),
                    modelConfig);
            require(
                    StringUtils.isBlank(lastFrameUrl)
                            && !hasRawReferenceImages(options)
                            && !hasRawReferenceVideos(options)
                            && !hasRawReferenceAudios(request),
                    Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.10"),
                    modelConfig);
        } else if (SCENE_FIRST_LAST_FRAME.equals(scene)) {
            require(
                    StringUtils.isNotBlank(request.getImageUrl()) && StringUtils.isNotBlank(lastFrameUrl),
                    Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.9"),
                    modelConfig);
            require(
                    !hasRawReferenceImages(options)
                            && !hasRawReferenceVideos(options)
                            && !hasRawReferenceAudios(request),
                    Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.8"),
                    modelConfig);
        } else {
            List<String> images = collectReferenceImages(request, modelConfig);
            if (SCENE_REFERENCE.equals(scene)) {
                require(
                        !images.isEmpty() || !videos.isEmpty() || !audios.isEmpty(),
                        Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.13"),
                        modelConfig);
            } else {
                require(
                        !videos.isEmpty(),
                        Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.12"),
                        modelConfig);
            }
        }
    }

    private void validateSceneOptions(MediaVideoGenerateRequest request, AiModelConfigVo modelConfig) {
        String scene = resolveScene(modelConfig);
        String ratio = resolveRatio(request, modelConfig);
        Integer duration = request.getDurationSeconds() == null
                ? modelConfig.getDefaultDurationSeconds()
                : request.getDurationSeconds();
        String resolution = resolveResolution(request, modelConfig);
        validateCapabilityOption(modelConfig, "sizeOptions", resolution, "resolution unsupported");
        require(
                isAllowedResolution(modelConfig, resolution),
                Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.2"),
                modelConfig);
        if ((isSeedance25Model(modelConfig)
                        && (SCENE_FIRST_FRAME.equals(scene) || SCENE_FIRST_LAST_FRAME.equals(scene)))
                || SCENE_EDIT.equals(scene)
                || SCENE_EXTEND.equals(scene)) {
            require(
                    "adaptive".equalsIgnoreCase(ratio),
                    Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.27"),
                    modelConfig);
        } else {
            require(
                    isSeedance25Ratio(ratio),
                    Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.21"),
                    modelConfig);
        }
        if (SCENE_EDIT.equals(scene)) {
            require(
                    duration != null && duration == -1,
                    Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.28"),
                    modelConfig);
        } else {
            require(
                    duration != null && (duration == -1 || duration >= 4 && duration <= 30),
                    Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.29"),
                    modelConfig);
        }
        validateCapabilityOption(modelConfig, "aspectRatioOptions", ratio, "ratio unsupported");
        validateCapabilityOption(
                modelConfig,
                "durationOptions",
                duration == null ? null : String.valueOf(duration),
                "duration unsupported");
    }

    private boolean isSeedance25Model(AiModelConfigVo modelConfig) {
        String upstream = StringUtils.defaultIfBlank(modelConfig.getRealModelCode(), modelConfig.getModelCode());
        return upstream != null
                && upstream.toLowerCase(java.util.Locale.ROOT).replace('.', '-').contains("seedance-2-5");
    }

    private boolean isSeedance25Ratio(String ratio) {
        return ratio != null
                && ("adaptive".equalsIgnoreCase(ratio)
                        || "16:9".equals(ratio)
                        || "9:16".equals(ratio)
                        || "4:3".equals(ratio)
                        || "3:4".equals(ratio)
                        || "1:1".equals(ratio)
                        || "21:9".equals(ratio));
    }

    private void applyVideoOptions(
            CreateContentGenerationTaskRequest.Builder builder,
            MediaVideoGenerateRequest request,
            AiModelConfigVo modelConfig) {
        Map<String, Object> options = request == null ? null : request.getOptions();
        Boolean generateAudio = resolveGenerateAudio(request);
        if (generateAudio != null) {
            builder.generateAudio(generateAudio);
        }

        if (options == null || options.isEmpty()) {
            applySeedance25SceneOptions(builder, modelConfig, null);
            return;
        }

        if (options.containsKey(VolcengineConstants.OPTIONS_RESOLUTION)) {
            String resolution = String.valueOf(options.get(VolcengineConstants.OPTIONS_RESOLUTION))
                    .trim();
            if (StringUtils.isNotBlank(resolution)) {
                builder.resolution(resolution.toLowerCase());
            }
        }

        if (options.containsKey(VolcengineConstants.JSON_WATERMARK)) {
            builder.watermark(requireBooleanOption(options, VolcengineConstants.JSON_WATERMARK, modelConfig));
        }

        if (options.containsKey(VolcengineConstants.OPTIONS_RETURN_LAST_FRAME)) {
            requireCapability(modelConfig, "supportsReturnLastFrame", "return_last_frame unsupported");
            builder.returnLastFrame(
                    requireBooleanOption(options, VolcengineConstants.OPTIONS_RETURN_LAST_FRAME, modelConfig));
        }

        if (options.containsKey(VolcengineConstants.JSON_SEED)) {
            requireCapability(modelConfig, "supportsSeed", "seed unsupported");
            builder.seed(requireLongOption(options, VolcengineConstants.JSON_SEED, modelConfig));
        }

        if (options.containsKey(VolcengineConstants.OPTIONS_CAMERA_FIXED)) {
            requireCapability(modelConfig, "supportsCameraFixed", "camera_fixed unsupported");
            builder.cameraFixed(requireBooleanOption(options, VolcengineConstants.OPTIONS_CAMERA_FIXED, modelConfig));
        }

        if (options.containsKey(VolcengineConstants.OPTIONS_CALLBACK_URL)) {
            builder.callbackUrl(requireTextOption(options, VolcengineConstants.OPTIONS_CALLBACK_URL, modelConfig));
        }
        applyExecutionOptions(builder, options, modelConfig);
        applySeedance25SceneOptions(builder, modelConfig, options);
    }

    private void applySeedance25SceneOptions(
            CreateContentGenerationTaskRequest.Builder builder,
            AiModelConfigVo modelConfig,
            Map<String, Object> options) {
        String scene = resolveScene(modelConfig);
        String outputFormat = getOptionString(options, VolcengineConstants.JSON_OUTPUT_FORMAT);
        if (StringUtils.isBlank(outputFormat)) {
            outputFormat = readCapabilityString(modelConfig, "defaultOutputFormat");
        }
        if (StringUtils.isNotBlank(outputFormat)) {
            String normalized = outputFormat.trim().toLowerCase();
            require(
                    "mp4".equals(normalized) || "mov".equals(normalized),
                    Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.30"),
                    modelConfig);
            validateCapabilityOption(modelConfig, "outputFormatOptions", normalized, "output format unsupported");
            if (!Boolean.FALSE.equals(readCapabilityBoolean(modelConfig, "supportsOutputFormatParameter"))) {
                builder.outputFormat(normalized);
            } else if (options != null && options.containsKey(VolcengineConstants.JSON_OUTPUT_FORMAT)) {
                throw new ServiceException("output_format unsupported");
            }
        }
        String requestedTaskType = getOptionString(options, VolcengineConstants.OPTIONS_OMNI_REFERENCE_TASK_TYPE);
        String inferredTaskType = SCENE_REFERENCE.equals(scene)
                ? "auto"
                : SCENE_EDIT.equals(scene) ? "edit" : SCENE_EXTEND.equals(scene) ? "extend" : null;
        String taskType = StringUtils.defaultIfBlank(requestedTaskType, inferredTaskType);
        if (StringUtils.isNotBlank(taskType)) {
            List<String> allowed = seedanceTaskTypeOptions(modelConfig);
            String matched = ModelCapabilityResolver.matchOption(allowed, taskType);
            if (matched == null) {
                require(StringUtils.isBlank(requestedTaskType), "omni_reference_task_type unsupported", modelConfig);
                return;
            }
            if (SCENE_EDIT.equals(scene)) {
                require("edit".equalsIgnoreCase(matched), "task type conflicts with edit scene", modelConfig);
            } else if (SCENE_EXTEND.equals(scene)) {
                require("extend".equalsIgnoreCase(matched), "task type conflicts with extend scene", modelConfig);
            } else if (SCENE_REFERENCE.equals(scene)) {
                require(
                        "auto".equalsIgnoreCase(matched) || "reference".equalsIgnoreCase(matched),
                        "task type conflicts with reference scene",
                        modelConfig);
            } else {
                require(false, "omni_reference_task_type unsupported for scene", modelConfig);
            }
            builder.omniReferenceTaskType(matched);
        }
    }

    private void applyExecutionOptions(
            CreateContentGenerationTaskRequest.Builder builder,
            Map<String, Object> options,
            AiModelConfigVo modelConfig) {
        if (options.containsKey(OPTION_SERVICE_TIER)) {
            String serviceTier =
                    requireTextOption(options, OPTION_SERVICE_TIER, modelConfig).toLowerCase();
            List<String> allowed = ModelCapabilityResolver.readOptions(
                    ModelCapabilityResolver.parseCapability(modelConfig.getCapabilityJson()), "serviceTierOptions");
            String matched = ModelCapabilityResolver.matchOption(allowed, serviceTier);
            require(matched != null, "service_tier unsupported", modelConfig);
            builder.serviceTier(matched);
        }
        if (options.containsKey(OPTION_EXECUTION_EXPIRES_AFTER)) {
            long seconds = requireLongOption(options, OPTION_EXECUTION_EXPIRES_AFTER, modelConfig);
            require(seconds > 0, "execution_expires_after must be positive", modelConfig);
            builder.executionExpiresAfter(seconds);
        }
        if (options.containsKey(OPTION_PRIORITY)) {
            requireCapability(modelConfig, "supportsPriority", "priority unsupported");
            long priority = requireLongOption(options, OPTION_PRIORITY, modelConfig);
            require(priority >= Integer.MIN_VALUE && priority <= Integer.MAX_VALUE, "priority invalid", modelConfig);
            builder.priority((int) priority);
        }
        if (options.containsKey(OPTION_SAFETY_IDENTIFIER)) {
            builder.safetyIdentifier(requireTextOption(options, OPTION_SAFETY_IDENTIFIER, modelConfig));
        }
        if (options.containsKey(OPTION_FRAMES)) {
            requireCapability(modelConfig, "supportsFrames", "frames unsupported", true);
            long frames = requireLongOption(options, OPTION_FRAMES, modelConfig);
            require(frames > 0, "frames must be positive", modelConfig);
            builder.frames(frames);
        }
        if (options.containsKey(OPTION_DRAFT)) {
            requireCapability(modelConfig, "supportsDraft", "draft unsupported", true);
            builder.draft(requireBooleanOption(options, OPTION_DRAFT, modelConfig));
        }
        if (options.containsKey(OPTION_DRAFT_TASK_ID)) {
            requireCapability(modelConfig, "supportsDraftUpgrade", "draft upgrade unsupported", true);
            require(false, "draft upgrade is not available for this Seedance model", modelConfig);
        }
        if (options.containsKey(OPTION_TOOLS)) {
            requireCapability(modelConfig, "supportsWebSearch", "web_search unsupported", true);
            builder.tools(parseTools(options.get(OPTION_TOOLS), modelConfig));
        }
    }

    private List<CreateContentGenerationTaskRequest.ContentGenerationTool> parseTools(
            Object raw, AiModelConfigVo modelConfig) {
        require(raw instanceof List<?>, "tools must be an array", modelConfig);
        List<?> values = (List<?>) raw;
        require(!values.isEmpty(), "tools must not be empty", modelConfig);
        List<CreateContentGenerationTaskRequest.ContentGenerationTool> tools = new ArrayList<>();
        for (Object value : values) {
            require(value instanceof Map<?, ?>, "tool must be an object", modelConfig);
            Map<?, ?> item = (Map<?, ?>) value;
            require(
                    item.size() == 1 && item.get("type") instanceof CharSequence,
                    "tool fields unsupported",
                    modelConfig);
            String type = String.valueOf(item.get("type")).trim().toLowerCase();
            require("web_search".equals(type), "tool type unsupported", modelConfig);
            CreateContentGenerationTaskRequest.ContentGenerationTool tool =
                    new CreateContentGenerationTaskRequest.ContentGenerationTool();
            tool.setType(type);
            tools.add(tool);
        }
        return tools;
    }

    private void validateSupportedRequestOptions(MediaVideoGenerateRequest request, AiModelConfigVo modelConfig) {
        if (request == null || request.getOptions() == null) {
            return;
        }
        Set<String> allowed = usesStrictArkContract(modelConfig) ? STRICT_ARK_OPTION_KEYS : REQUEST_OPTION_KEYS;
        for (String key : request.getOptions().keySet()) {
            if (MediaInternalOptionKeys.isInternal(key)) {
                continue;
            }
            require(allowed.contains(key), "unsupported option: " + key, modelConfig);
        }
    }

    private static MediaVideoGenerateRequest withoutRelayStoryboardContext(
            AiModelConfigVo model, MediaVideoGenerateRequest request) {
        if (model == null
                || model.getOfficialRelayCredentialId() == null
                || request == null
                || request.getOptions() == null
                || !request.getOptions().containsKey(MediaInternalOptionKeys.SBZ_VIDEO_GEN_CTX)) {
            return request;
        }
        var options = new LinkedHashMap<>(request.getOptions());
        options.remove(MediaInternalOptionKeys.SBZ_VIDEO_GEN_CTX);
        var outbound = new MediaVideoGenerateRequest();
        BeanUtil.copyProperties(request, outbound);
        outbound.setOptions(options);
        return outbound;
    }

    private String getLastFrameUrl(Map<String, Object> options) {
        return consistentOptionText(
                options, VolcengineConstants.OPTIONS_LAST_FRAME_IMAGE_URL, "endImageUrl", "end_image_url");
    }

    private String resolveResolution(MediaVideoGenerateRequest request, AiModelConfigVo modelConfig) {
        String requested = consistentOptionText(request.getOptions(), VolcengineConstants.OPTIONS_RESOLUTION, "size");
        return StringUtils.defaultIfBlank(requested, modelConfig.getDefaultSizeCode());
    }

    private String resolveRatio(MediaVideoGenerateRequest request, AiModelConfigVo modelConfig) {
        String optionRatio = consistentOptionText(request.getOptions(), "ratio", "aspect_ratio");
        if (StringUtils.isNotBlank(request.getAspectRatio())
                && StringUtils.isNotBlank(optionRatio)
                && !request.getAspectRatio().trim().equalsIgnoreCase(optionRatio.trim())) {
            require(false, "conflicting ratio options", modelConfig);
        }
        return StringUtils.defaultIfBlank(
                request.getAspectRatio(), StringUtils.defaultIfBlank(optionRatio, modelConfig.getDefaultAspectRatio()));
    }

    private String consistentOptionText(Map<String, Object> options, String... keys) {
        String selected = null;
        for (String key : keys) {
            String candidate = getOptionString(options, key);
            if (StringUtils.isBlank(candidate)) {
                continue;
            }
            if (selected != null && !selected.trim().equalsIgnoreCase(candidate.trim())) {
                throw new ServiceException("conflicting option aliases");
            }
            selected = candidate;
        }
        return selected;
    }

    private boolean isAllowedResolution(AiModelConfigVo modelConfig, String resolution) {
        List<String> allowed = ModelCapabilityResolver.readOptions(
                ModelCapabilityResolver.parseCapability(modelConfig.getCapabilityJson()), "sizeOptions");
        if (!allowed.isEmpty()) {
            return ModelCapabilityResolver.matchOption(allowed, resolution) != null;
        }
        return "480p".equalsIgnoreCase(resolution) || "720p".equalsIgnoreCase(resolution);
    }

    private List<String> seedanceTaskTypeOptions(AiModelConfigVo modelConfig) {
        List<String> configured = ModelCapabilityResolver.readOptions(
                ModelCapabilityResolver.parseCapability(modelConfig.getCapabilityJson()), "seedanceTaskTypeOptions");
        if (!configured.isEmpty()) {
            return configured;
        }
        String upstream = modelConfig == null ? null : modelConfig.getRealModelCode();
        if (StringUtils.isBlank(upstream) && modelConfig != null) {
            upstream = modelConfig.getModelCode();
        }
        return StringUtils.containsIgnoreCase(upstream, "seedance-2-5")
                ? List.of("auto", "edit", "extend")
                : Collections.emptyList();
    }

    private void validateCapabilityOption(AiModelConfigVo modelConfig, String key, String value, String message) {
        if (StringUtils.isBlank(value)) {
            return;
        }
        List<String> allowed = ModelCapabilityResolver.readOptions(
                ModelCapabilityResolver.parseCapability(modelConfig.getCapabilityJson()), key);
        if (!allowed.isEmpty()) {
            require(ModelCapabilityResolver.matchOption(allowed, value) != null, message, modelConfig);
        }
    }

    private Boolean readCapabilityBoolean(AiModelConfigVo modelConfig, String key) {
        if (modelConfig == null) {
            return null;
        }
        com.fasterxml.jackson.databind.JsonNode capability =
                ModelCapabilityResolver.parseCapability(modelConfig.getCapabilityJson());
        com.fasterxml.jackson.databind.JsonNode value = capability == null ? null : capability.get(key);
        return value != null && value.isBoolean() ? value.asBoolean() : null;
    }

    private void requireCapability(AiModelConfigVo modelConfig, String key, String message) {
        requireCapability(modelConfig, key, message, false);
    }

    private void requireCapability(
            AiModelConfigVo modelConfig, String key, String message, boolean requireExplicitSupport) {
        Boolean supported = readCapabilityBoolean(modelConfig, key);
        require(Boolean.TRUE.equals(supported) || supported == null && !requireExplicitSupport, message, modelConfig);
    }

    private Boolean requireBooleanOption(Map<String, Object> options, String key, AiModelConfigVo modelConfig) {
        Object raw = options.get(key);
        if (raw instanceof Boolean value) {
            return value;
        }
        if (raw instanceof CharSequence value) {
            String normalized = value.toString().trim();
            require(
                    "true".equalsIgnoreCase(normalized) || "false".equalsIgnoreCase(normalized),
                    key + " must be boolean",
                    modelConfig);
            return Boolean.valueOf(normalized);
        }
        require(false, key + " must be boolean", modelConfig);
        return null;
    }

    private long requireLongOption(Map<String, Object> options, String key, AiModelConfigVo modelConfig) {
        Object raw = options.get(key);
        if (raw instanceof Byte || raw instanceof Short || raw instanceof Integer || raw instanceof Long) {
            return ((Number) raw).longValue();
        }
        if (raw instanceof CharSequence value) {
            try {
                return Long.parseLong(value.toString().trim());
            } catch (NumberFormatException ignored) {
            }
        }
        require(false, key + " must be an integer", modelConfig);
        return 0L;
    }

    private String requireTextOption(Map<String, Object> options, String key, AiModelConfigVo modelConfig) {
        Object raw = options.get(key);
        require(
                raw instanceof CharSequence && StringUtils.isNotBlank(raw.toString()),
                key + " must be text",
                modelConfig);
        return raw.toString().trim();
    }

    private Boolean resolveGenerateAudio(MediaVideoGenerateRequest request) {
        if (request == null) {
            return null;
        }
        Map<String, Object> options = request.getOptions();
        if (options == null
                || !options.containsKey(VolcengineConstants.OPTIONS_GENERATE_AUDIO) && !options.containsKey("audio")) {
            return request.getAudio();
        }
        Boolean generateAudio = options.containsKey(VolcengineConstants.OPTIONS_GENERATE_AUDIO)
                ? requireBooleanOption(options, VolcengineConstants.OPTIONS_GENERATE_AUDIO, null)
                : null;
        Boolean audio = options.containsKey("audio") ? requireBooleanOption(options, "audio", null) : null;
        if (generateAudio != null && audio != null && !generateAudio.equals(audio)) {
            throw new ServiceException("conflicting audio options");
        }
        Boolean optionValue = generateAudio != null ? generateAudio : audio;
        if (request.getAudio() != null
                && optionValue != null
                && !request.getAudio().equals(optionValue)) {
            throw new ServiceException("conflicting audio options");
        }
        return request.getAudio() != null ? request.getAudio() : optionValue;
    }

    private String normalizeStatus(String status) {
        if (StringUtils.isBlank(status)) {
            return VolcengineConstants.TASK_STATUS_PROCESSING;
        }
        String lower = status.toLowerCase();
        if (VolcengineConstants.VENDOR_STATUS_SUCCEEDED.equals(lower)) {
            return VolcengineConstants.TASK_STATUS_SUCCEEDED;
        }
        if (VolcengineConstants.VENDOR_STATUS_FAILED.equals(lower)) {
            return VolcengineConstants.TASK_STATUS_FAILED;
        }
        return VolcengineConstants.TASK_STATUS_PROCESSING;
    }

    private boolean isKnownStatus(String status) {
        if (StringUtils.isBlank(status)) {
            return false;
        }
        String lower = status.trim().toLowerCase();
        return VolcengineConstants.VENDOR_STATUS_SUCCEEDED.equals(lower)
                || VolcengineConstants.VENDOR_STATUS_FAILED.equals(lower)
                || "queued".equals(lower)
                || "running".equals(lower)
                || "processing".equals(lower);
    }

    private boolean isTerminalStatus(String status) {
        String lower = StringUtils.defaultString(status).trim().toLowerCase();
        return VolcengineConstants.VENDOR_STATUS_SUCCEEDED.equals(lower)
                || VolcengineConstants.VENDOR_STATUS_FAILED.equals(lower);
    }

    private String resolveEffectiveModel(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        String resolved = cn.tolim.righthand.application.core.media.provider.ModelCodeResolver.resolveUpstreamModel(
                modelConfig, request == null ? null : request.getModelName());
        if (StringUtils.isNotBlank(resolved)) {
            return resolved;
        }
        return VolcengineConstants.DEFAULT_VIDEO_MODEL;
    }

    String resolveScene(AiModelConfigVo modelConfig) {
        String configured = readCapabilityString(modelConfig, "videoScenario");
        if (StringUtils.isBlank(configured)) {
            return SCENE_LEGACY;
        }
        String normalized = configured.trim().toLowerCase();
        return switch (normalized) {
            case SCENE_TEXT, SCENE_FIRST_FRAME, SCENE_FIRST_LAST_FRAME, SCENE_REFERENCE, SCENE_EDIT, SCENE_EXTEND ->
                normalized;
            default ->
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.impl.volcengine_video_provider_client.3"));
        };
    }

    private String readCapabilityString(AiModelConfigVo modelConfig, String key) {
        if (modelConfig == null || StringUtils.isBlank(modelConfig.getCapabilityJson())) {
            return null;
        }
        try {
            JSONObject json = JSONUtil.parseObj(modelConfig.getCapabilityJson());
            return json.getStr(key);
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.volcengine_video_provider_client.12",
                    modelConfig.getModelCode(),
                    key,
                    ex.getMessage()));
            return null;
        }
    }

    private int readCapabilityInt(AiModelConfigVo modelConfig, String key, int fallback) {
        if (modelConfig == null || StringUtils.isBlank(modelConfig.getCapabilityJson())) {
            return fallback;
        }
        try {
            Integer value = JSONUtil.parseObj(modelConfig.getCapabilityJson()).getInt(key);
            return value == null ? fallback : value;
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.volcengine_video_provider_client.12",
                    modelConfig.getModelCode(),
                    key,
                    ex.getMessage()));
            return fallback;
        }
    }

    static String buildSubmitUrl(AiModelConfigVo modelConfig) {
        if (modelConfig == null) {
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.heart.heart_gateway_connection_service.1"));
        }
        return ProviderEndpointUtils.buildSubmitUrl(modelConfig.getBaseUrl(), modelConfig.getApiSuffix());
    }

    static String buildQueryUrl(AiModelConfigVo modelConfig, String providerTaskId) {
        if (modelConfig == null) {
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.heart.heart_gateway_connection_service.1"));
        }
        return ProviderEndpointUtils.buildTaskQueryUrl(
                modelConfig.getBaseUrl(), modelConfig.getTaskQuerySuffix(), providerTaskId);
    }

    private HttpResult doPost(String url, String apiKey, String body) {
        requireApiKey(apiKey);
        try (HttpResponse response = HttpRequest.post(url)
                .header(HttpConstants.HEADER_AUTHORIZATION, HttpConstants.AUTH_BEARER_PREFIX + apiKey.trim())
                .header(HttpConstants.HEADER_CONTENT_TYPE, HttpConstants.CONTENT_TYPE_JSON)
                .body(body)
                .timeout(VolcengineConstants.HTTP_TIMEOUT_SECONDS * 1000)
                .execute()) {
            return new HttpResult(response.getStatus(), response.body());
        }
    }

    private HttpResult doGet(String url, String apiKey) {
        requireApiKey(apiKey);
        try (HttpResponse response = HttpRequest.get(url)
                .header(HttpConstants.HEADER_AUTHORIZATION, HttpConstants.AUTH_BEARER_PREFIX + apiKey.trim())
                .header(HttpConstants.HEADER_CONTENT_TYPE, HttpConstants.CONTENT_TYPE_JSON)
                .timeout(VolcengineConstants.HTTP_TIMEOUT_SECONDS * 1000)
                .execute()) {
            return new HttpResult(response.getStatus(), response.body());
        }
    }

    private void requireApiKey(String apiKey) {
        if (StringUtils.isBlank(apiKey)) {
            throw cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.notSent(
                    Messages.get("error.application_core.media.provider.impl.volcengine_image_provider_client.12"));
        }
    }

    private void require(boolean condition, String message, AiModelConfigVo modelConfig) {
        if (condition) {
            return;
        }
        log.error(Messages.get(
                "log.application_core.media.provider.impl.volcengine_video_provider_client.13",
                modelConfig == null ? null : modelConfig.getModelCode(),
                message));
        throw new ServiceException(message);
    }

    private String getOptionString(Map<String, Object> options, String key) {
        if (options == null || !options.containsKey(key)) {
            return null;
        }
        Object value = options.get(key);
        if (value == null) {
            return null;
        }
        if (!(value instanceof CharSequence)) {
            throw new ServiceException(key + " must be text");
        }
        return value.toString();
    }

    private List<String> getOptionStringList(Map<String, Object> options, String key) {
        if (options == null || !options.containsKey(key)) {
            return Collections.emptyList();
        }
        Object value = options.get(key);
        if (value instanceof List<?> list) {
            List<String> result = new ArrayList<>();
            for (Object item : list) {
                if (item != null && !(item instanceof CharSequence)) {
                    throw new ServiceException(key + " entries must be text");
                }
                if (item != null && StringUtils.isNotBlank(item.toString())) {
                    result.add(item.toString().trim());
                }
            }
            return result;
        }
        throw new ServiceException(key + " must be an array");
    }

    private record HttpResult(int statusCode, String body) {}
}
