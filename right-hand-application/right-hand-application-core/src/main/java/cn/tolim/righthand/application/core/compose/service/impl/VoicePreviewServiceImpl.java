package cn.tolim.righthand.application.core.compose.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.common.error.TaskErrorResult;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.compose.dto.VoicePreviewRequest;
import cn.tolim.righthand.application.core.compose.dto.VoicePreviewResult;
import cn.tolim.righthand.application.core.compose.service.VoicePreviewService;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.heart.HeartOrchestrationService;
import cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.provider.AudioProviderClient;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.util.MediaTaskPayloadSanitizer;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.domain.model.ModelInvocationModes;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import cn.tolim.righthand.application.core.voice.service.VoicePreviewLimitService;
import cn.tolim.righthand.application.core.voice.util.VoiceEmotionCapability;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class VoicePreviewServiceImpl implements VoicePreviewService {

    private static final int MAX_POLL_TIMES = 15;

    private static final long POLL_INTERVAL_MS = 1000L;

    private static final String PREVIEW_RATE_KEY_PREFIX = "voice:preview:rate:";

    /** Ephemeral, negative ids only namespace Heart idempotency keys; previews never create RightHand media rows. */
    private static final AtomicLong PREVIEW_TASK_IDS = new AtomicLong(-1);

    private static final long PREVIEW_RATE_WINDOW_SECONDS = 60L;

    private static final int PREVIEW_RATE_MAX_PER_WINDOW = 10;

    private final IAiModelConfigService aiModelConfigService;

    private final VoicePreviewLimitService voicePreviewLimitService;

    private final List<AudioProviderClient> audioProviderClients;

    private final HeartOrchestrationService heartOrchestrationService;

    private final RedisCache redisCache;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.model.definition.ModelInvocationResolver invocationResolver;

    @Override
    public VoicePreviewResult preview(VoicePreviewRequest request) {
        if (Objects.isNull(request) || StrUtil.isBlank(request.getText())) {
            log.info(Messages.get("log.application_core.compose.service.impl.voice_preview_service_impl.1"));
            throw new RuntimeException(
                    Messages.get("error.application_core.compose.service.impl.core_compose_service_impl.2"));
        }
        assertPreviewRateAllowed();
        String text = request.getText().trim();
        int maxTextLength = voicePreviewLimitService.getLimit().estimatedMaxChars();
        if (text.length() > maxTextLength) {
            log.info(Messages.get(
                    "log.application_core.compose.service.impl.voice_preview_service_impl.2",
                    text.length(),
                    maxTextLength));
            throw new RuntimeException(
                    Messages.get("error.application_core.compose.service.impl.voice_preview_service_impl.1"));
        }
        AiModelConfigVo modelConfig = resolveModel(request.getVoiceModelId());
        boolean heartManaged = ModelInvocationModes.isHeart(modelConfig.getInvocationMode());
        AudioProviderClient client = heartManaged ? null : resolveAudioClient(modelConfig);

        MediaAudioGenerateRequest req = new MediaAudioGenerateRequest();
        req.setModelName(modelConfig.getModelCode());
        req.setCapabilityCode(modelConfig.getCapabilityCode());
        req.setTtsText(text);
        req.setVoiceCode(request.getTimbreCode());
        applyEmotion(req, request, modelConfig);
        req.setPreviewMode(true);

        invocationResolver.normalize(modelConfig, req);

        ProviderSubmitResult submitResult = heartManaged
                ? heartOrchestrationService.submit(heartPreviewTask(req, modelConfig, text), modelConfig)
                : client.submit(modelConfig, req);
        if (Objects.isNull(submitResult)) {
            log.error(Messages.get(
                    "log.application_core.compose.service.impl.voice_preview_service_impl.3",
                    modelConfig.getModelCode()));
            throw new RuntimeException(
                    Messages.get("error.application_core.compose.service.impl.voice_preview_service_impl.2"));
        }
        if (StrUtil.isNotBlank(submitResult.getAudioBase64())) {
            return base64Result(submitResult.getAudioBase64(), submitResult.getAudioDurationMs());
        }
        if (StrUtil.isNotBlank(submitResult.getDirectUrl())) {
            return urlResult(submitResult.getDirectUrl());
        }
        if (StrUtil.isNotBlank(submitResult.getOssUrl())) {
            return urlResult(submitResult.getOssUrl());
        }
        String providerTaskId = submitResult.getProviderTaskId();
        if (StrUtil.isBlank(providerTaskId)) {
            TaskErrorResult providerError = TaskErrorSnapshot.read(submitResult.getErrorDetailJson());
            if (providerError != null) {
                log.warn(Messages.get(
                        "log.application_core.compose.service.impl.voice_preview_service_impl.4",
                        modelConfig.getModelCode(),
                        providerError.getErrorCode()));
                if (TaskErrorCode.UPSTREAM_SERVICE_NOT_OPEN.name().equals(providerError.getErrorCode())) {
                    throw new RuntimeException(
                            Messages.get("error.application_core.compose.service.impl.voice_preview_service_impl.3"));
                }
                throw new RuntimeException(StrUtil.blankToDefault(
                        providerError.getUserMessage(),
                        Messages.get("error.application_core.compose.service.impl.voice_preview_service_impl.9")));
            }
            log.error(Messages.get(
                    "log.application_core.compose.service.impl.voice_preview_service_impl.5",
                    modelConfig.getModelCode()));
            throw new RuntimeException(
                    Messages.get("error.application_core.compose.service.impl.voice_preview_service_impl.4"));
        }
        if (client == null) {
            // HEART executes synchronously. A successful response without any playable URL cannot be polled as a legacy
            // task.
            throw new RuntimeException(
                    Messages.get("error.application_core.compose.service.impl.voice_preview_service_impl.5"));
        }
        return pollResult(client, modelConfig, providerTaskId);
    }

    private RightHandMediaTask heartPreviewTask(
            MediaAudioGenerateRequest req, AiModelConfigVo modelConfig, String text) {
        RightHandMediaTask task = new RightHandMediaTask();
        task.setId(PREVIEW_TASK_IDS.getAndDecrement());
        task.setUserId(SecurityUtils.getUserId());
        task.setMediaType("AUDIO");
        task.setModelName(modelConfig.getModelCode());
        task.setPrompt(text);
        task.setRequestJson(MediaTaskPayloadSanitizer.serializeRequest(req));
        return task;
    }

    private void applyEmotion(MediaAudioGenerateRequest req, VoicePreviewRequest request, AiModelConfigVo modelConfig) {
        String emotion = StrUtil.trimToEmpty(request.getEmotion());
        if (StrUtil.isBlank(emotion)) {
            return;
        }
        List<String> supportedEmotions = VoiceEmotionCapability.parseModelEmotions(modelConfig.getCapabilityJson());
        if (CollectionUtil.isNotEmpty(supportedEmotions) && !supportedEmotions.contains(emotion)) {
            log.info(Messages.get(
                    "log.application_core.compose.service.impl.voice_preview_service_impl.6",
                    modelConfig.getModelCode(),
                    emotion,
                    supportedEmotions));
            throw new RuntimeException(
                    Messages.get("error.application_core.compose.service.impl.voice_preview_service_impl.5"));
        }
        req.setEmotion(emotion);
        req.setEmotionScale(request.getEmotionScale());
    }

    private void assertPreviewRateAllowed() {
        Long count = null;
        Long userId = null;
        try {
            userId = SecurityUtils.getUserId();
            String key = PREVIEW_RATE_KEY_PREFIX + userId;
            count = redisCache.redisTemplate.opsForValue().increment(key);
            if (Objects.nonNull(count) && count == 1L) {
                redisCache.expire(key, PREVIEW_RATE_WINDOW_SECONDS, TimeUnit.SECONDS);
            }
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.compose.service.impl.voice_preview_service_impl.7", e.getMessage()));
            return;
        }
        if (Objects.nonNull(count) && count > PREVIEW_RATE_MAX_PER_WINDOW) {
            log.info(Messages.get(
                    "log.application_core.compose.service.impl.voice_preview_service_impl.8",
                    userId,
                    count,
                    PREVIEW_RATE_MAX_PER_WINDOW));
            throw new RuntimeException(
                    Messages.get("error.application_core.compose.service.impl.voice_preview_service_impl.6"));
        }
    }

    private VoicePreviewResult pollResult(
            AudioProviderClient client, AiModelConfigVo modelConfig, String providerTaskId) {
        for (int i = 0; i < MAX_POLL_TIMES; i++) {
            try {
                Thread.sleep(POLL_INTERVAL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.error(Messages.get(
                        "log.application_core.compose.service.impl.voice_preview_service_impl.9", providerTaskId));
                throw new RuntimeException(
                        Messages.get("error.application_core.compose.service.impl.voice_preview_service_impl.2"));
            }
            ProviderTaskResult result = client.query(modelConfig, providerTaskId);
            if (Objects.isNull(result)) {
                continue;
            }
            if (MediaTaskStatus.SUCCEEDED.name().equals(result.getStatus())
                    && StrUtil.isNotBlank(result.getResultUrl())) {
                return urlResult(result.getResultUrl());
            }
            if (MediaTaskStatus.FAILED.name().equals(result.getStatus())) {
                log.info(Messages.get(
                        "log.application_core.compose.service.impl.voice_preview_service_impl.10",
                        providerTaskId,
                        result.getErrorMessage()));
                throw new RuntimeException(
                        Messages.get("error.application_core.compose.service.impl.voice_preview_service_impl.2"));
            }
        }
        log.info(Messages.get(
                "log.application_core.compose.service.impl.voice_preview_service_impl.11", providerTaskId));
        throw new RuntimeException(
                Messages.get("error.application_core.compose.service.impl.voice_preview_service_impl.7"));
    }

    private VoicePreviewResult urlResult(String url) {
        VoicePreviewResult result = new VoicePreviewResult();
        result.setAudioUrl(url);
        return result;
    }

    private VoicePreviewResult base64Result(String audioBase64, Long durationMs) {
        VoicePreviewResult result = new VoicePreviewResult();
        result.setAudioBase64(audioBase64);
        if (Objects.nonNull(durationMs) && durationMs > 0) {
            result.setDurationMs(durationMs.intValue());
        }
        return result;
    }

    private AiModelConfigVo resolveModel(Long voiceModelId) {
        if (Objects.isNull(voiceModelId)) {
            log.info(Messages.get("log.application_core.compose.service.impl.voice_preview_service_impl.12"));
            throw new RuntimeException(
                    Messages.get("error.application_core.compose.service.impl.core_compose_service_impl.2"));
        }
        // The second argument is a capability code, not a media type. Passing "audio" makes
        // ModelInvocationResolver reject every real TTS capability; let the model's default capability be resolved.
        AiModelConfigVo modelConfig = aiModelConfigService.selectByModelId(voiceModelId);
        if (Objects.isNull(modelConfig) || StrUtil.isBlank(modelConfig.getModelCode())) {
            log.error(Messages.get(
                    "log.application_core.compose.service.impl.voice_preview_service_impl.13", voiceModelId));
            throw new RuntimeException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.22"));
        }
        return modelConfig;
    }

    private AudioProviderClient resolveAudioClient(AiModelConfigVo modelConfig) {
        if (modelConfig.getCapabilityCode() != null) {
            var candidates = audioProviderClients.stream()
                    .filter(client -> client.supportsProtocol(modelConfig.getProtocol()))
                    .toList();
            if (candidates.size() != 1)
                throw new cn.tolim.righthand.support.exception.ServiceException(
                        Messages.get("error.application_core.compose.service.impl.voice_preview_service_impl.8"));
            return candidates.get(0);
        }
        String providerCode = modelConfig.getProviderCode();
        if (StrUtil.isNotBlank(providerCode)) {
            List<AudioProviderClient> byCode = audioProviderClients.stream()
                    .filter(it -> it.supportsProviderCode(providerCode))
                    .toList();
            if (byCode.size() == 1) {
                return byCode.get(0);
            }
            if (byCode.size() > 1) {
                List<AudioProviderClient> byProtocol = byCode.stream()
                        .filter(it -> it.supportsProtocol(modelConfig.getProtocol()))
                        .toList();
                if (byProtocol.size() == 1) return byProtocol.get(0);
                throw new cn.tolim.righthand.support.exception.ServiceException(
                        Messages.get("error.application_core.compose.service.impl.voice_preview_service_impl.8"));
            }
        }
        List<AudioProviderClient> byModel = audioProviderClients.stream()
                .filter(it -> it.supportsModel(modelConfig.getModelCode()))
                .toList();
        if (byModel.size() == 1) {
            return byModel.get(0);
        }
        log.error(Messages.get(
                "log.application_core.compose.service.impl.voice_preview_service_impl.14",
                providerCode,
                modelConfig.getModelCode()));
        throw new RuntimeException(
                Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.22"));
    }
}
