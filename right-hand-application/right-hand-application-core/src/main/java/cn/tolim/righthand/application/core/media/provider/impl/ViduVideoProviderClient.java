package cn.tolim.righthand.application.core.media.provider.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.billing.util.ResolutionUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.constants.ViduConstants;
import cn.tolim.righthand.application.core.media.constants.VolcengineConstants;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.ProviderResponseHelper;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.provider.ReferenceImageLimiter;
import cn.tolim.righthand.application.core.media.provider.ReferencePromptSanitizer;
import cn.tolim.righthand.application.core.media.provider.VideoProviderClient;
import cn.tolim.righthand.application.core.media.provider.ViduCallbackSupport;
import cn.tolim.righthand.application.core.media.provider.ViduResultUrlResolver;
import cn.tolim.righthand.application.core.media.provider.ViduStatusMapper;
import cn.tolim.righthand.communal.constant.HttpConstants;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class ViduVideoProviderClient implements VideoProviderClient {

    private static final String DIALOGUE_CAPTION_GUARD =
            "字幕约束：禁止把台词、说话人姓名或人物对白渲染成字幕、标题或说话人标签；" + "台词只生成声音与口型，仅保留镜头描述中明确要求的屏幕或道具文字。";

    @Override
    public String protocol() {
        return ViduConstants.PROTOCOL_VIDEO;
    }

    @Override
    public boolean supportsProviderCode(String providerCode) {
        return providerCode != null && ViduConstants.PROVIDER_CODE.equalsIgnoreCase(providerCode.trim());
    }

    @Override
    public ProviderSubmitResult submit(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        cn.tolim.righthand.application.core.media.provider.VideoProviderConfigurationValidator.validate(modelConfig);
        ViduScenario scenario = resolveScenario(modelConfig, request);
        String upstream = cn.tolim.righthand.application.core.media.provider.ModelCodeResolver.resolveUpstreamModel(
                modelConfig, request.getModelName());
        int dispatchedAudios = "viduq4-preview".equals(upstream)
                        && scenario == ViduScenario.REFERENCE_TO_VIDEO
                        && request.getReferenceAudios() != null
                ? request.getReferenceAudios().size()
                : 0;
        int dispatchedImages = ReferenceImageLimiter.resolveMax(modelConfig, 0);
        if (hasOptionKey(request, ViduConstants.OPTIONS_SUBJECTS)) {
            ReferencePromptSanitizer.sanitizeInPlacePreservingSubjectRefs(request, dispatchedImages, dispatchedAudios);
        } else {
            ReferencePromptSanitizer.sanitizeInPlace(request, dispatchedImages, dispatchedAudios);
        }
        applyDialogueCaptionGuard(request);
        String submitUrl = buildApiUrl(modelConfig.getBaseUrl(), modelConfig.getApiSuffix());
        Map<String, Object> body = buildSubmitBody(request, modelConfig, scenario);
        String bodyJson = JSONUtil.toJsonStr(
                cn.tolim.righthand.application.core.model.definition.ModelConfiguredRequestBody.apply(
                        modelConfig, body, request));
        HttpResponseSnapshot response = doPost(submitUrl, modelConfig.getApiKey(), bodyJson);
        if (response.statusCode() >= 300 && response.statusCode() <= 599) {
            return cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.httpResponse(
                    response.statusCode(), response.body(), modelConfig.getModelCode());
        }
        String raw = response.body();
        JsonNode root = ProviderResponseHelper.readTree(raw);
        String taskId = ProviderResponseHelper.readText(
                root,
                ViduConstants.JSON_TASK_ID,
                ViduConstants.JSON_PATH_DATA_TASK_ID,
                ViduConstants.JSON_PATH_DATA_ID,
                ViduConstants.JSON_ID,
                ViduConstants.JSON_PATH_OUTPUT_TASK_ID);
        String directUrl = ViduResultUrlResolver.resolve(root);
        return ProviderSubmitResult.builder()
                .providerTaskId(taskId)
                .directUrl(directUrl)
                .rawResponse(raw)
                .build();
    }

    private void applyDialogueCaptionGuard(MediaVideoGenerateRequest request) {
        if (!Boolean.TRUE.equals(request.getAudio())
                || StrUtil.isBlank(request.getPrompt())
                || request.getPrompt().contains(DIALOGUE_CAPTION_GUARD)) {
            return;
        }
        request.setPrompt(request.getPrompt().stripTrailing() + "\n\n" + DIALOGUE_CAPTION_GUARD);
    }

    @Override
    public ProviderTaskResult query(AiModelConfigVo modelConfig, String providerTaskId) {
        String queryUrl = buildTaskUrl(modelConfig.getBaseUrl(), modelConfig.getTaskQuerySuffix(), providerTaskId);
        HttpResponseSnapshot response = doGet(queryUrl, modelConfig.getApiKey());
        String raw = response.body();
        if (response.statusCode() == 429 || response.statusCode() >= 500) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.vidu_video_provider_client.1",
                    providerTaskId,
                    response.statusCode()));
            return queryAnomaly(
                    raw,
                    Messages.get(
                            "error.application_core.media.provider.impl.configurable_async_image_provider_client.9"),
                    null);
        }
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.vidu_video_provider_client.2",
                    providerTaskId,
                    response.statusCode(),
                    StrUtil.length(raw)));
            return queryAnomaly(
                    raw,
                    Messages.get(
                            "error.application_core.media.provider.impl.vidu_video_provider_client.13",
                            response.statusCode()),
                    null);
        }
        if (!JSONUtil.isTypeJSON(raw)) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.vidu_video_provider_client.3",
                    providerTaskId,
                    StrUtil.length(raw)));
            return queryAnomaly(
                    raw,
                    Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.12"),
                    null);
        }
        JsonNode root = ProviderResponseHelper.readTree(raw);
        String status = ProviderResponseHelper.readText(
                root,
                ViduConstants.JSON_STATUS,
                ViduConstants.JSON_STATE,
                ViduConstants.JSON_TASK_STATUS,
                ViduConstants.JSON_PATH_DATA_STATUS,
                ViduConstants.JSON_PATH_DATA_STATE,
                ViduConstants.JSON_PATH_DATA_TASK_STATUS,
                ViduConstants.JSON_PATH_OUTPUT_TASK_STATUS);
        if (StrUtil.isBlank(status)) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.vidu_video_provider_client.4",
                    providerTaskId,
                    StrUtil.length(raw)));
            return queryAnomaly(
                    raw,
                    Messages.get("error.application_core.media.provider.impl.vidu_video_provider_client.14"),
                    null);
        }
        String normalized = ViduStatusMapper.normalizeStatus(status);
        if (!ViduStatusMapper.isKnownState(status)) {
            log.error(Messages.get(
                    "log.application_core.media.provider.impl.vidu_video_provider_client.5", providerTaskId, status));
            return queryAnomaly(
                    raw,
                    Messages.get("error.application_core.media.provider.impl.vidu_video_provider_client.15", status),
                    status);
        }
        String url = ViduResultUrlResolver.resolve(root);
        String errCode = ProviderResponseHelper.readText(
                root, ViduConstants.JSON_ERR_CODE, ViduConstants.JSON_PATH_DATA_ERR_CODE);
        String readyStatus = ViduResultUrlResolver.resolveReadyStatus(normalized, url);
        boolean resultReady = !ViduConstants.TASK_STATUS_SUCCEEDED.equals(normalized) || StrUtil.isNotBlank(url);
        if (!Objects.equals(normalized, readyStatus)) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.vidu_video_provider_client.6", providerTaskId));
        }
        normalized = readyStatus;
        String error = ProviderResponseHelper.readText(
                root,
                ViduConstants.JSON_PATH_ERROR_MESSAGE,
                ViduConstants.JSON_PATH_ERROR_MSG,
                ViduConstants.JSON_ERROR,
                ViduConstants.JSON_MESSAGE,
                ViduConstants.JSON_PATH_DATA_ERROR,
                ViduConstants.JSON_PATH_DATA_MESSAGE);
        if (StrUtil.isNotBlank(errCode)) {
            error = StrUtil.isBlank(error) ? errCode : (errCode + ":" + error);
        }
        return ProviderTaskResult.builder()
                .status(normalized)
                .resultUrl(url)
                .errorMessage(error)
                .rawResponse(raw)
                .querySuccessful(resultReady)
                .providerStatus(status)
                .terminalConfirmed(ViduStatusMapper.isTerminalState(status)
                        && !ViduConstants.TASK_STATUS_PROCESSING.equals(readyStatus))
                .build();
    }

    private ProviderTaskResult queryAnomaly(String raw, String message, String providerStatus) {
        return ProviderTaskResult.builder()
                .status(ViduConstants.TASK_STATUS_PROCESSING)
                .errorMessage(message)
                .rawResponse(raw)
                .querySuccessful(Boolean.FALSE)
                .providerStatus(providerStatus)
                .terminalConfirmed(Boolean.FALSE)
                .build();
    }

    private ViduScenario resolveScenario(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        if (modelConfig != null && StrUtil.isNotBlank(modelConfig.getCapabilityJson())) {
            JsonNode capability = ProviderResponseHelper.readTree(modelConfig.getCapabilityJson());
            if (capability != null && capability.path("lipSync").asBoolean(false)) {
                return ViduScenario.LIP_SYNC;
            }
        }
        String mode = modelConfig == null ? null : modelConfig.getGenerateMode();
        String normalized =
                StrUtil.blankToDefault(mode, "").trim().toLowerCase().replace('-', '_');
        ViduScenario configured = switch (normalized) {
            case "text_to_video" -> ViduScenario.TEXT_TO_VIDEO;
            case "image_to_video" -> ViduScenario.IMAGE_TO_VIDEO;
            case "start_end_to_video" -> ViduScenario.START_END_TO_VIDEO;
            case "reference_to_video" -> ViduScenario.REFERENCE_TO_VIDEO;
            case "multi_frame" -> ViduScenario.MULTI_FRAME;
            default -> null;
        };
        return configured == null ? resolveScenarioFromRequest(request) : configured;
    }

    private ViduScenario resolveScenarioFromRequest(MediaVideoGenerateRequest request) {
        String explicit = readScenarioFromOptions(request);
        if (StrUtil.isNotBlank(explicit)) {
            return ViduScenario.fromValue(explicit);
        }
        if (hasOptionKey(request, ViduConstants.OPTIONS_IMAGE_SETTINGS)
                || hasOptionKey(request, ViduConstants.OPTIONS_START_IMAGE)) {
            return ViduScenario.MULTI_FRAME;
        }
        if (hasOptionKey(request, ViduConstants.OPTIONS_START_END)
                || hasOptionKey(request, ViduConstants.OPTIONS_START_END_MODE)
                || hasOptionKey(request, ViduConstants.OPTIONS_END_IMAGE_URL_CAMEL)
                || hasOptionKey(request, ViduConstants.OPTIONS_END_IMAGE_URL_SNAKE)) {
            return ViduScenario.START_END_TO_VIDEO;
        }
        if (hasOptionKey(request, ViduConstants.OPTIONS_SUBJECTS)
                || hasOptionKey(request, ViduConstants.OPTIONS_VIDEOS)) {
            return ViduScenario.REFERENCE_TO_VIDEO;
        }
        if (StrUtil.isNotBlank(request.getImageUrl())) {
            return ViduScenario.IMAGE_TO_VIDEO;
        }
        return ViduScenario.TEXT_TO_VIDEO;
    }

    String resolveScenarioName(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        return resolveScenario(modelConfig, request).name();
    }

    static String buildApiUrl(String baseUrl, String apiSuffix) {
        return ProviderEndpointUtils.buildSubmitUrl(baseUrl, apiSuffix);
    }

    private Map<String, Object> buildSubmitBody(
            MediaVideoGenerateRequest request, AiModelConfigVo modelConfig, ViduScenario scenario) {
        if (scenario == ViduScenario.LIP_SYNC) {
            return buildLipSyncBody(request, modelConfig);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        String modelName = cn.tolim.righthand.application.core.media.provider.ModelCodeResolver.resolveUpstreamModel(
                modelConfig, request.getModelName());
        if (StrUtil.isNotBlank(modelName)) {
            body.put(ViduConstants.JSON_MODEL, modelName);
        }
        if (StrUtil.isNotBlank(request.getPrompt())) {
            body.put(ViduConstants.JSON_PROMPT, request.getPrompt());
        }
        if (request.getDurationSeconds() != null) {
            body.put(ViduConstants.JSON_DURATION, request.getDurationSeconds());
        }
        if (StrUtil.isNotBlank(request.getAspectRatio())) {
            body.put(ViduConstants.JSON_ASPECT_RATIO, request.getAspectRatio());
        }
        String resolution = readOptionAsString(request, ViduConstants.OPTIONS_RESOLUTION);
        if (StrUtil.isNotBlank(resolution)) {
            String tier = ResolutionUtil.parseTier(resolution);
            body.put(ViduConstants.JSON_RESOLUTION, StrUtil.isNotBlank(tier) ? tier : resolution.trim());
        }
        if (scenario == ViduScenario.MULTI_FRAME
                && (Boolean.TRUE.equals(request.getAudio())
                        || Boolean.TRUE.equals(request.getBgm())
                        || StrUtil.isNotBlank(request.getVoiceId())
                        || StrUtil.isNotBlank(request.getAudioType()))) {
            log.info(Messages.get("log.application_core.media.provider.impl.vidu_video_provider_client.7"));
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.vidu_video_provider_client.1"));
        }
        applyAudioFields(body, request, modelConfig);
        applyCallbackUrl(body, modelConfig);
        mergeTopLevelOptions(body, request);
        applyScenarioSpecificFields(body, request, scenario);
        if ("viduq4-preview".equals(modelName)) {
            applyQ4Inputs(body, request, scenario);
        }
        if (scenario == ViduScenario.MULTI_FRAME) {
            validateMultiFrameBody(body);
        }
        applyBase64ImagesIfEnabled(body, modelConfig);
        pruneUnsupportedFields(body, scenario);
        return body;
    }

    private void applyQ4Inputs(Map<String, Object> body, MediaVideoGenerateRequest request, ViduScenario scenario) {
        boolean reference = scenario == ViduScenario.REFERENCE_TO_VIDEO;
        if (!reference && scenario != ViduScenario.IMAGE_TO_VIDEO) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.vidu_video_provider_client.2"));
        }
        Object images = body.get(ViduConstants.JSON_IMAGES);
        if (!(images instanceof List<?> list) || list.isEmpty() || list.size() > (reference ? 15 : 1)) {
            throw new ServiceException(
                    reference
                            ? Messages.get("error.application_core.media.provider.impl.vidu_video_provider_client.16")
                            : Messages.get("error.application_core.media.provider.impl.vidu_video_provider_client.17"));
        }
        if (reference && StrUtil.isBlank(request.getPrompt())) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.vidu_video_provider_client.3"));
        }
        if (request.getReferenceAudios() != null
                && !request.getReferenceAudios().isEmpty()) {
            if (!reference || request.getReferenceAudios().size() > 3) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.impl.vidu_video_provider_client.4"));
            }
            List<String> sounds = new ArrayList<>();
            for (var audio : request.getReferenceAudios()) {
                if (audio == null || StrUtil.isBlank(audio.getSampleUrl())) {
                    throw new ServiceException(
                            Messages.get("error.application_core.media.provider.impl.minimax_music_provider_client.8"));
                }
                sounds.add(audio.getSampleUrl());
            }
            body.put("sounds", sounds);
        }
    }

    static void validateMultiFrameBody(Map<String, Object> body) {
        Object startImage = body.get(ViduConstants.JSON_START_IMAGE);
        if (startImage == null || StrUtil.isBlank(String.valueOf(startImage))) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.vidu_video_provider_client.5"));
        }
        Object rawSettings = body.get(ViduConstants.JSON_IMAGE_SETTINGS);
        if (!(rawSettings instanceof List<?> settings) || settings.size() < 2) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.vidu_video_provider_client.6"));
        }
        if (settings.size() > 9) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.vidu_video_provider_client.7"));
        }
        for (Object raw : settings) {
            if (!(raw instanceof Map<?, ?> item)
                    || item.get(ViduConstants.JSON_KEY_IMAGE) == null
                    || StrUtil.isBlank(String.valueOf(item.get(ViduConstants.JSON_KEY_IMAGE)))) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.impl.vidu_video_provider_client.8"));
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void applyBase64ImagesIfEnabled(Map<String, Object> body, AiModelConfigVo modelConfig) {
        if (!cn.tolim.righthand.application.core.media.provider.ReferenceImageBase64Support.isBase64Enabled(
                modelConfig)) {
            return;
        }
        Object images = body.get(ViduConstants.JSON_IMAGES);
        if (images instanceof List<?> list && !list.isEmpty()) {
            List<String> urls = new ArrayList<>();
            for (Object item : list) {
                if (!(item instanceof String value) || value.isBlank())
                    throw cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.notSent(
                            Messages.get("error.application_core.media.provider.impl.jimeng_video_provider_client.6"));
                urls.add(value);
            }
            body.put(
                    ViduConstants.JSON_IMAGES,
                    cn.tolim.righthand.application.core.media.provider.ReferenceImageBase64Support.toDataUris(urls));
            log.info(
                    Messages.get("log.application_core.media.provider.impl.vidu_video_provider_client.8", urls.size()));
        }
        Object startImage = body.get(ViduConstants.JSON_START_IMAGE);
        if (startImage instanceof String s && StrUtil.isNotBlank(s)) {
            List<String> converted =
                    cn.tolim.righthand.application.core.media.provider.ReferenceImageBase64Support.toDataUris(
                            Collections.singletonList(s));
            if (!converted.isEmpty()) {
                body.put(ViduConstants.JSON_START_IMAGE, converted.get(0));
            }
        }
        Object settings = body.get(ViduConstants.JSON_IMAGE_SETTINGS);
        if (settings instanceof List<?> settingList) {
            for (Object settingItem : settingList) {
                if (settingItem instanceof Map<?, ?> settingMapRaw) {
                    Map<String, Object> settingMap = (Map<String, Object>) settingMapRaw;
                    Object keyImage = settingMap.get(ViduConstants.JSON_KEY_IMAGE);
                    if (keyImage instanceof String k && StrUtil.isNotBlank(k)) {
                        List<String> converted =
                                cn.tolim.righthand.application.core.media.provider.ReferenceImageBase64Support
                                        .toDataUris(Collections.singletonList(k));
                        if (!converted.isEmpty()) {
                            settingMap.put(ViduConstants.JSON_KEY_IMAGE, converted.get(0));
                        }
                    }
                }
            }
        }
    }

    private void pruneUnsupportedFields(Map<String, Object> body, ViduScenario scenario) {
        if (scenario == ViduScenario.IMAGE_TO_VIDEO || scenario == ViduScenario.START_END_TO_VIDEO) {
            body.remove(ViduConstants.JSON_ASPECT_RATIO);
        }
        if (scenario == ViduScenario.MULTI_FRAME) {
            body.remove(ViduConstants.JSON_PROMPT);
            body.remove(ViduConstants.JSON_DURATION);
            body.remove(ViduConstants.JSON_ASPECT_RATIO);
            body.remove(ViduConstants.JSON_AUDIO);
            body.remove(ViduConstants.JSON_AUDIO_TYPE);
            body.remove(ViduConstants.JSON_VOICE_ID);
            body.remove(ViduConstants.JSON_BGM);
        }
    }

    private void applyAudioFields(
            Map<String, Object> body, MediaVideoGenerateRequest request, AiModelConfigVo modelConfig) {
        JSONObject capability = parseCapability(modelConfig);
        boolean supportsAudio = getBool(capability, "supportsAudio");
        boolean supportsBgm = getBool(capability, "supportsBgm");
        boolean supportsVoiceId = getBool(capability, "supportsVoiceId");
        if (Boolean.TRUE.equals(request.getAudio()) && !supportsAudio) {
            log.info(Messages.get(
                    "log.application_core.media.provider.impl.vidu_video_provider_client.9",
                    modelConfig.getModelCode()));
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.vidu_video_provider_client.9"));
        }
        boolean audioOn = false;
        if (supportsAudio && request.getAudio() != null) {
            body.put(ViduConstants.JSON_AUDIO, request.getAudio());
            audioOn = Boolean.TRUE.equals(request.getAudio());
        }
        if (StrUtil.isNotBlank(request.getVoiceId())) {
            if (!audioOn || !supportsVoiceId) {
                log.info(Messages.get(
                        "log.application_core.media.provider.impl.vidu_video_provider_client.10",
                        modelConfig.getModelCode(),
                        audioOn));
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.impl.vidu_video_provider_client.10"));
            }
            body.put(ViduConstants.JSON_VOICE_ID, request.getVoiceId());
        }
        if (StrUtil.isNotBlank(request.getAudioType())) {
            if (!audioOn || !isAudioTypeValid(request.getAudioType(), capability)) {
                log.info(Messages.get(
                        "log.application_core.media.provider.impl.vidu_video_provider_client.11",
                        modelConfig.getModelCode(),
                        request.getAudioType(),
                        audioOn));
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.impl.vidu_video_provider_client.11"));
            }
            body.put(ViduConstants.JSON_AUDIO_TYPE, request.getAudioType());
        }
        if (Boolean.TRUE.equals(request.getBgm()) && (!audioOn || !supportsBgm)) {
            log.info(Messages.get(
                    "log.application_core.media.provider.impl.vidu_video_provider_client.12",
                    modelConfig.getModelCode(),
                    audioOn));
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.vidu_video_provider_client.12"));
        }
        if (supportsBgm && request.getBgm() != null) {
            body.put(ViduConstants.JSON_BGM, request.getBgm());
        }
    }

    private Map<String, Object> buildLipSyncBody(MediaVideoGenerateRequest request, AiModelConfigVo modelConfig) {
        Map<String, Object> body = new LinkedHashMap<>();
        String videoUrl = readOptionAsString(request, ViduConstants.OPTIONS_VIDEO_URL);
        if (StrUtil.isBlank(videoUrl)) {
            videoUrl = request.getImageUrl();
        }
        if (StrUtil.isNotBlank(videoUrl)) {
            body.put(ViduConstants.JSON_VIDEO_URL, videoUrl);
        }
        String audioUrl = readOptionAsString(request, ViduConstants.OPTIONS_AUDIO_URL);
        boolean audioDriven = StrUtil.isNotBlank(audioUrl);
        if (audioDriven) {
            body.put(ViduConstants.JSON_AUDIO_URL, audioUrl);
        } else {
            if (StrUtil.isNotBlank(request.getPrompt())) {
                body.put(ViduConstants.JSON_TEXT, request.getPrompt());
            }
            String voiceId = StrUtil.isNotBlank(request.getVoiceId())
                    ? request.getVoiceId()
                    : readOptionAsString(request, ViduConstants.OPTIONS_VOICE_ID);
            if (StrUtil.isNotBlank(voiceId)) {
                body.put(ViduConstants.JSON_VOICE_ID, voiceId);
            }
            Object speed = readOption(request, ViduConstants.OPTIONS_SPEED);
            if (speed != null) {
                body.put(ViduConstants.JSON_SPEED, speed);
            }
            Object volume = readOption(request, ViduConstants.OPTIONS_VOLUME);
            if (volume != null) {
                body.put(ViduConstants.JSON_VOLUME, volume);
            }
        }
        String refPhotoUrl = readOptionAsString(request, ViduConstants.OPTIONS_REF_PHOTO_URL);
        if (StrUtil.isNotBlank(refPhotoUrl)) {
            body.put(ViduConstants.JSON_REF_PHOTO_URL, refPhotoUrl);
        }
        applyCallbackUrl(body, modelConfig);
        return body;
    }

    private void applyCallbackUrl(Map<String, Object> body, AiModelConfigVo modelConfig) {
        String callbackUrl = ViduCallbackSupport.resolveCallbackUrlForSubmission(modelConfig);
        if (StrUtil.isNotBlank(callbackUrl)) {
            body.put(ViduConstants.JSON_CALLBACK_URL, callbackUrl);
        }
    }

    private JSONObject parseCapability(AiModelConfigVo modelConfig) {
        if (modelConfig == null || StrUtil.isBlank(modelConfig.getCapabilityJson())) {
            return null;
        }
        try {
            return JSONUtil.parseObj(modelConfig.getCapabilityJson());
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.vidu_video_provider_client.13", e.getMessage()));
            return null;
        }
    }

    private boolean getBool(JSONObject capability, String key) {
        if (capability == null) {
            return false;
        }
        return capability.getBool(key, false);
    }

    private boolean isAudioTypeValid(String audioType, JSONObject capability) {
        if (capability != null && capability.containsKey("audioTypes")) {
            try {
                List<Object> types = capability.getJSONArray("audioTypes");
                if (types != null && !types.isEmpty()) {
                    for (Object t : types) {
                        if (t != null && audioType.equals(String.valueOf(t))) {
                            return true;
                        }
                    }
                    return false;
                }
            } catch (Exception ignored) {
            }
        }
        return ViduConstants.AUDIO_TYPE_ENUMS.contains(audioType);
    }

    private void applyScenarioSpecificFields(
            Map<String, Object> body, MediaVideoGenerateRequest request, ViduScenario scenario) {
        switch (scenario) {
            case TEXT_TO_VIDEO -> {}
            case IMAGE_TO_VIDEO -> {
                ensureImagesForImageToVideo(body, request);
            }
            case REFERENCE_TO_VIDEO -> {
                ensureImagesForReferenceToVideo(body, request);
            }
            case START_END_TO_VIDEO -> {
                ensureImagesForStartEnd(body, request);
            }
            case MULTI_FRAME -> {
                ensureMultiFrameFields(body, request);
            }
            default -> {}
        }
    }

    private void ensureImagesForImageToVideo(Map<String, Object> body, MediaVideoGenerateRequest request) {
        if (body.containsKey(ViduConstants.JSON_IMAGES)) {
            return;
        }
        if (StrUtil.isNotBlank(request.getImageUrl())) {
            body.put(ViduConstants.JSON_IMAGES, Collections.singletonList(request.getImageUrl()));
            return;
        }
        List<String> referenceImages = readReferenceImages(request);
        if (!referenceImages.isEmpty()) {
            body.put(ViduConstants.JSON_IMAGES, referenceImages);
        }
    }

    private void ensureImagesForReferenceToVideo(Map<String, Object> body, MediaVideoGenerateRequest request) {
        if (body.containsKey(ViduConstants.JSON_SUBJECTS)
                || body.containsKey(ViduConstants.JSON_IMAGES)
                || body.containsKey(ViduConstants.JSON_VIDEOS)) {
            return;
        }
        if (StrUtil.isNotBlank(request.getImageUrl())) {
            body.put(ViduConstants.JSON_IMAGES, Collections.singletonList(request.getImageUrl()));
            return;
        }
        List<String> referenceImages = readReferenceImages(request);
        if (!referenceImages.isEmpty()) {
            body.put(ViduConstants.JSON_IMAGES, referenceImages);
        }
    }

    private List<String> readReferenceImages(MediaVideoGenerateRequest request) {
        List<String> result = new ArrayList<>();
        Object raw = readOption(request, VolcengineConstants.OPTIONS_REFERENCE_IMAGES);
        if (raw instanceof List<?> list) {
            for (Object item : list) {
                if (item != null && StrUtil.isNotBlank(String.valueOf(item))) {
                    result.add(String.valueOf(item));
                }
            }
        }
        return result;
    }

    private void ensureImagesForStartEnd(Map<String, Object> body, MediaVideoGenerateRequest request) {
        if (body.get(ViduConstants.JSON_IMAGES) instanceof List<?> list && !list.isEmpty()) {
            return;
        }
        String endImageUrl = readOptionAsString(
                request,
                VolcengineConstants.OPTIONS_LAST_FRAME_IMAGE_URL,
                ViduConstants.OPTIONS_END_IMAGE_URL_CAMEL,
                ViduConstants.OPTIONS_END_IMAGE_URL_SNAKE);
        List<String> images = new ArrayList<>();
        if (StrUtil.isNotBlank(request.getImageUrl())) {
            images.add(request.getImageUrl());
        }
        if (StrUtil.isNotBlank(endImageUrl)) {
            images.add(endImageUrl);
        }
        if (!images.isEmpty()) {
            body.put(ViduConstants.JSON_IMAGES, images);
        }
    }

    private void ensureMultiFrameFields(Map<String, Object> body, MediaVideoGenerateRequest request) {
        if (!body.containsKey(ViduConstants.JSON_START_IMAGE) && StrUtil.isNotBlank(request.getImageUrl())) {
            body.put(ViduConstants.JSON_START_IMAGE, request.getImageUrl());
        }
        if (body.containsKey(ViduConstants.JSON_IMAGE_SETTINGS)) {
            return;
        }
        Object keyImagesRaw =
                readOption(request, ViduConstants.OPTIONS_KEY_IMAGES_ALT, ViduConstants.OPTIONS_KEY_IMAGES_CAMEL);
        List<?> keyImages;
        if (keyImagesRaw instanceof List<?> explicitKeyImages && !explicitKeyImages.isEmpty()) {
            keyImages = explicitKeyImages;
        } else {
            keyImages = readReferenceImages(request);
        }
        if (keyImages.isEmpty()) {
            return;
        }
        List<Map<String, Object>> imageSettings = new ArrayList<>();
        for (Object obj : keyImages) {
            if (!(obj instanceof String keyImageUrl) || StrUtil.isBlank(keyImageUrl)) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put(ViduConstants.JSON_KEY_IMAGE, keyImageUrl);
            if (StrUtil.isNotBlank(request.getPrompt())) {
                item.put(ViduConstants.JSON_PROMPT, request.getPrompt());
            }
            if (request.getDurationSeconds() != null) {
                item.put(ViduConstants.JSON_DURATION, request.getDurationSeconds());
            }
            imageSettings.add(item);
        }
        if (!imageSettings.isEmpty()) {
            body.put(ViduConstants.JSON_IMAGE_SETTINGS, imageSettings);
        }
    }

    private void mergeTopLevelOptions(Map<String, Object> body, MediaVideoGenerateRequest request) {
        Map<String, Object> options = request.getOptions();
        if (options == null || options.isEmpty()) {
            return;
        }
        for (Map.Entry<String, Object> entry : options.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            if (isControlKey(key)) {
                continue;
            }
            if (!ViduConstants.UPSTREAM_FIELD_WHITELIST.contains(key)) {
                log.debug(Messages.get("log.application_core.media.provider.impl.vidu_video_provider_client.14", key));
                continue;
            }
            body.put(key, value);
        }
    }

    private boolean isControlKey(String key) {
        return ViduConstants.OPTIONS_VIDU_SCENARIO.equals(key)
                || ViduConstants.OPTIONS_VIDU_ENDPOINT.equals(key)
                || ViduConstants.OPTIONS_SCENARIO.equals(key)
                || ViduConstants.OPTIONS_START_END.equals(key)
                || ViduConstants.OPTIONS_START_END_MODE.equals(key)
                || ViduConstants.OPTIONS_END_IMAGE_URL_CAMEL.equals(key)
                || ViduConstants.OPTIONS_END_IMAGE_URL_SNAKE.equals(key)
                || ViduConstants.JSON_AUDIO.equals(key)
                || ViduConstants.JSON_BGM.equals(key)
                || ViduConstants.JSON_AUDIO_TYPE.equals(key)
                || ViduConstants.JSON_VOICE_ID.equals(key)
                || ViduConstants.JSON_CALLBACK_URL.equals(key);
    }

    private String readScenarioFromOptions(MediaVideoGenerateRequest request) {
        Map<String, Object> options = request.getOptions();
        if (options == null || options.isEmpty()) {
            return null;
        }
        Object raw = options.get(ViduConstants.OPTIONS_VIDU_SCENARIO);
        if (raw == null) {
            raw = options.get(ViduConstants.OPTIONS_VIDU_ENDPOINT);
        }
        if (raw == null) {
            raw = options.get(ViduConstants.OPTIONS_SCENARIO);
        }
        return raw == null ? null : String.valueOf(raw);
    }

    private boolean hasOptionKey(MediaVideoGenerateRequest request, String key) {
        Map<String, Object> options = request.getOptions();
        if (options == null || options.isEmpty()) {
            return false;
        }
        return options.containsKey(key) && options.get(key) != null;
    }

    private Object readOption(MediaVideoGenerateRequest request, String... keys) {
        Map<String, Object> options = request.getOptions();
        if (options == null || options.isEmpty() || keys == null) {
            return null;
        }
        for (String key : keys) {
            if (options.containsKey(key) && options.get(key) != null) {
                return options.get(key);
            }
        }
        return null;
    }

    private String readOptionAsString(MediaVideoGenerateRequest request, String... keys) {
        Object value = readOption(request, keys);
        return value == null ? null : String.valueOf(value);
    }

    static String buildTaskUrl(String baseUrl, String taskQuerySuffix, String providerTaskId) {
        return ProviderEndpointUtils.buildTaskQueryUrl(baseUrl, taskQuerySuffix, providerTaskId);
    }

    private HttpResponseSnapshot doPost(String url, String apiKey, String json) {
        try (HttpResponse response = HttpRequest.post(url)
                .header(HttpConstants.HEADER_AUTHORIZATION, ViduConstants.AUTH_TOKEN_PREFIX + apiKey)
                .header(HttpConstants.HEADER_CONTENT_TYPE, HttpConstants.CONTENT_TYPE_JSON)
                .body(json)
                .timeout(ViduConstants.HTTP_TIMEOUT_MS)
                .execute()) {
            return new HttpResponseSnapshot(response.getStatus(), response.body());
        }
    }

    private HttpResponseSnapshot doGet(String url, String apiKey) {
        try (HttpResponse response = HttpRequest.get(url)
                .header(HttpConstants.HEADER_AUTHORIZATION, ViduConstants.AUTH_TOKEN_PREFIX + apiKey)
                .header(HttpConstants.HEADER_CONTENT_TYPE, HttpConstants.CONTENT_TYPE_JSON)
                .timeout(ViduConstants.HTTP_TIMEOUT_MS)
                .execute()) {
            return new HttpResponseSnapshot(response.getStatus(), response.body());
        }
    }

    private record HttpResponseSnapshot(int statusCode, String body) {}

    private enum ViduScenario {
        TEXT_TO_VIDEO,
        IMAGE_TO_VIDEO,
        REFERENCE_TO_VIDEO,
        START_END_TO_VIDEO,
        MULTI_FRAME,
        LIP_SYNC;

        private static ViduScenario fromValue(String raw) {
            String normalized = StringUtils.defaultString(raw).trim().toLowerCase();
            normalized = normalized.replace('-', '_').replace('/', '_');
            return switch (normalized) {
                case "text2video", "text_to_video", "text" -> TEXT_TO_VIDEO;
                case "img2video", "image2video", "image_to_video", "image", "i2v" -> IMAGE_TO_VIDEO;
                case "reference2video", "reference_to_video", "reference", "subject" -> REFERENCE_TO_VIDEO;
                case "start_end2video", "start_end_to_video", "start_end", "kf2v", "startend" -> START_END_TO_VIDEO;
                case "multiframe", "multi_frame", "multi" -> MULTI_FRAME;
                case "lip_sync", "lipsync", "lip" -> LIP_SYNC;
                default -> TEXT_TO_VIDEO;
            };
        }
    }
}
