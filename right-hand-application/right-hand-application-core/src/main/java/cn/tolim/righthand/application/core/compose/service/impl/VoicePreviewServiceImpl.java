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
import cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.provider.AudioProviderClient;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import cn.tolim.righthand.application.core.voice.service.VoicePreviewLimitService;
import cn.tolim.righthand.application.core.voice.util.VoiceEmotionCapability;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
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

    private static final long PREVIEW_RATE_WINDOW_SECONDS = 60L;

    private static final int PREVIEW_RATE_MAX_PER_WINDOW = 10;

    private final IAiModelConfigService aiModelConfigService;

    private final VoicePreviewLimitService voicePreviewLimitService;

    private final List<AudioProviderClient> audioProviderClients;

    private final RedisCache redisCache;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.model.definition.ModelInvocationResolver invocationResolver;

    @Override
    public VoicePreviewResult preview(VoicePreviewRequest request) {
        if (Objects.isNull(request) || StrUtil.isBlank(request.getText())) {
            log.info("试听入参为空");
            throw new RuntimeException("参数有误");
        }
        assertPreviewRateAllowed();
        String text = request.getText().trim();
        int maxTextLength = voicePreviewLimitService.getLimit().estimatedMaxChars();
        if (text.length() > maxTextLength) {
            log.info("试听文本超长, textLen={}, max={}", text.length(), maxTextLength);
            throw new RuntimeException("字数超限");
        }
        AiModelConfigVo modelConfig = resolveModel(request.getVoiceModelId());
        AudioProviderClient client = resolveAudioClient(modelConfig);

        MediaAudioGenerateRequest req = new MediaAudioGenerateRequest();
        req.setModelName(modelConfig.getModelCode());
        req.setCapabilityCode(modelConfig.getCapabilityCode());
        req.setTtsText(text);
        req.setVoiceCode(request.getTimbreCode());
        applyEmotion(req, request, modelConfig);
        req.setPreviewMode(true);

        invocationResolver.normalize(modelConfig, req);

        ProviderSubmitResult submitResult = client.submit(modelConfig, req);
        if (Objects.isNull(submitResult)) {
            log.error("试听提交失败, 无响应, modelCode={}", modelConfig.getModelCode());
            throw new RuntimeException("试听失败");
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
                log.warn(
                        "试听上游拒绝, modelCode={}, errorCode={}", modelConfig.getModelCode(), providerError.getErrorCode());
                if (TaskErrorCode.UPSTREAM_SERVICE_NOT_OPEN.name().equals(providerError.getErrorCode())) {
                    throw new RuntimeException("音色服务未开通或未授权，请联系管理员");
                }
                throw new RuntimeException(StrUtil.blankToDefault(providerError.getUserMessage(), "试听失败，请稍后重试"));
            }
            log.error("试听提交缺少音频结果和 providerTaskId, modelCode={}", modelConfig.getModelCode());
            throw new RuntimeException("试听返回结果不完整，请稍后重试");
        }
        return pollResult(client, modelConfig, providerTaskId);
    }

    private void applyEmotion(MediaAudioGenerateRequest req, VoicePreviewRequest request, AiModelConfigVo modelConfig) {
        String emotion = StrUtil.trimToEmpty(request.getEmotion());
        if (StrUtil.isBlank(emotion)) {
            return;
        }
        List<String> supportedEmotions = VoiceEmotionCapability.parseModelEmotions(modelConfig.getCapabilityJson());
        if (CollectionUtil.isNotEmpty(supportedEmotions) && !supportedEmotions.contains(emotion)) {
            log.info(
                    "试听情感不在模型白名单, modelCode={}, emotion={}, supported={}",
                    modelConfig.getModelCode(),
                    emotion,
                    supportedEmotions);
            throw new RuntimeException("情感不支持");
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
            log.warn("试听频控判定异常，放行本次请求, msg={}", e.getMessage());
            return;
        }
        if (Objects.nonNull(count) && count > PREVIEW_RATE_MAX_PER_WINDOW) {
            log.info("试听频控拦截, userId={}, count={}, max={}", userId, count, PREVIEW_RATE_MAX_PER_WINDOW);
            throw new RuntimeException("试听过于频繁");
        }
    }

    private VoicePreviewResult pollResult(
            AudioProviderClient client, AiModelConfigVo modelConfig, String providerTaskId) {
        for (int i = 0; i < MAX_POLL_TIMES; i++) {
            try {
                Thread.sleep(POLL_INTERVAL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.error("试听轮询被中断, providerTaskId={}", providerTaskId);
                throw new RuntimeException("试听失败");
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
                log.info("试听上游失败, providerTaskId={}, err={}", providerTaskId, result.getErrorMessage());
                throw new RuntimeException("试听失败");
            }
        }
        log.info("试听轮询超时, providerTaskId={}", providerTaskId);
        throw new RuntimeException("试听超时");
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
            log.info("试听模型ID为空");
            throw new RuntimeException("参数有误");
        }
        AiModelConfigVo modelConfig = aiModelConfigService.selectByModelId(voiceModelId, "audio");
        if (Objects.isNull(modelConfig) || StrUtil.isBlank(modelConfig.getModelCode())) {
            log.error("试听模型不存在, voiceModelId={}", voiceModelId);
            throw new RuntimeException("模型异常");
        }
        return modelConfig;
    }

    private AudioProviderClient resolveAudioClient(AiModelConfigVo modelConfig) {
        if (modelConfig.getCapabilityCode() != null) {
            var candidates = audioProviderClients.stream()
                    .filter(client -> client.supportsProtocol(modelConfig.getProtocol()))
                    .toList();
            if (candidates.size() != 1) throw new cn.tolim.righthand.support.exception.ServiceException("音频协议不可用");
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
                throw new cn.tolim.righthand.support.exception.ServiceException("音频协议不可用");
            }
        }
        List<AudioProviderClient> byModel = audioProviderClients.stream()
                .filter(it -> it.supportsModel(modelConfig.getModelCode()))
                .toList();
        if (byModel.size() == 1) {
            return byModel.get(0);
        }
        log.error("试听未命中唯一音频 provider, providerCode={}, modelCode={}", providerCode, modelConfig.getModelCode());
        throw new RuntimeException("模型异常");
    }
}
