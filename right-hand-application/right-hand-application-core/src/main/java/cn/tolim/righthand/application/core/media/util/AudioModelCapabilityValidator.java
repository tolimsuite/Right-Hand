package cn.tolim.righthand.application.core.media.util;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest;
import cn.tolim.righthand.application.core.media.service.MediaPreparationErrorCode;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class AudioModelCapabilityValidator {
    private AudioModelCapabilityValidator() {}

    public static boolean requiresVoice(AiModelConfigVo config) {
        JsonNode capability = capability(config);
        JsonNode required = capability == null ? null : capability.get("ttsVoiceRequired");
        return required == null || !required.isBoolean() || required.booleanValue();
    }

    public static void validate(AiModelConfigVo config, MediaAudioGenerateRequest request) {
        if (config == null || request == null) return;
        JsonNode capability = capability(config);
        if (capability == null) return;

        if (capability.path("ttsTextRequired").asBoolean(false) && StrUtil.isBlank(request.getTtsText())) {
            reject(
                    config,
                    Messages.get("error.application_core.media.util.audio_model_capability_validator.1"),
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.60"));
        }
        if (capability.path("ttsVoiceRequired").asBoolean(false) && StrUtil.isBlank(request.getVoiceCode())) {
            reject(
                    config,
                    Messages.get("error.application_core.media.util.audio_model_capability_validator.2"),
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.3"));
        }

        String format = StrUtil.trimToNull(request.getAudioFormat());
        if (format == null) {
            format = text(capability, "defaultAudioFormat");
            if (format != null) request.setAudioFormat(format.toLowerCase(Locale.ROOT));
        }
        if (format != null && !allowedText(capability.path("audioFormatOptions"), format)) {
            reject(
                    config,
                    Messages.get("error.application_core.media.util.audio_model_capability_validator.3"),
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.3"));
        }

        Integer sampleRate = request.getSampleRate();
        if (sampleRate == null && capability.path("defaultAudioSampleRate").isIntegralNumber()) {
            sampleRate = capability.path("defaultAudioSampleRate").intValue();
            request.setSampleRate(sampleRate);
        }
        if (sampleRate != null && !allowedInteger(capability.path("audioSampleRateOptions"), sampleRate)) {
            reject(
                    config,
                    Messages.get("error.application_core.media.util.audio_model_capability_validator.4"),
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.6"));
        }

        range(
                request.getSpeechRate(),
                capability,
                "speechRateMin",
                "speechRateMax",
                Messages.get("error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.15"));
        range(
                request.getLoudnessRate(),
                capability,
                "loudnessRateMin",
                "loudnessRateMax",
                Messages.get("error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.16"));
        range(
                request.getPitch(),
                capability,
                "pitchMin",
                "pitchMax",
                Messages.get("error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.17"));
        if (Boolean.TRUE.equals(request.getEnableTimestamp())
                && capability.has("supportsTimestamp")
                && !capability.path("supportsTimestamp").asBoolean()) {
            reject(
                    config,
                    Messages.get("error.application_core.media.util.audio_model_capability_validator.5"),
                    Messages.get("error.application_core.media.util.audio_model_capability_validator.6"));
        }
        if (StrUtil.isNotBlank(request.getEmotion())
                && !allowedText(capability.path("emotionOptions"), request.getEmotion())) {
            reject(
                    config,
                    Messages.get("error.application_core.media.util.audio_model_capability_validator.7"),
                    Messages.get("error.application_core.media.util.audio_model_capability_validator.8"));
        }
        if (request.getEmotionScale() != null
                && capability.has("supportsEmotionScale")
                && !capability.path("supportsEmotionScale").asBoolean()) {
            reject(
                    config,
                    Messages.get("error.application_core.media.util.audio_model_capability_validator.9"),
                    Messages.get("error.application_core.media.util.audio_model_capability_validator.10"));
        }
        if (capability.path("voiceSampleRequired").asBoolean(false)) {
            Object sample =
                    request.getOptions() == null ? null : request.getOptions().get("referenceSampleUrl");
            if (!(sample instanceof String value) || StrUtil.isBlank(value)) {
                reject(
                        config,
                        Messages.get("error.application_core.media.util.audio_model_capability_validator.11"),
                        Messages.get("error.application_core.media.util.audio_model_capability_validator.12"));
            }
        }
    }

    private static JsonNode capability(AiModelConfigVo config) {
        return config == null ? null : ModelCapabilityResolver.parseCapability(config.getCapabilityJson());
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value != null && value.isTextual() && !value.textValue().isBlank()
                ? value.textValue().trim()
                : null;
    }

    private static boolean allowedText(JsonNode options, String actual) {
        if (options == null || !options.isArray() || options.isEmpty()) return true;
        Set<String> allowed = new HashSet<>();
        options.forEach(value -> {
            if (value.isTextual()) allowed.add(value.textValue().trim().toLowerCase(Locale.ROOT));
        });
        return allowed.contains(actual.trim().toLowerCase(Locale.ROOT));
    }

    private static boolean allowedInteger(JsonNode options, int actual) {
        if (options == null || !options.isArray() || options.isEmpty()) return true;
        for (JsonNode value : options) {
            if (value.isIntegralNumber() && value.intValue() == actual) return true;
        }
        return false;
    }

    private static void range(Integer actual, JsonNode capability, String minField, String maxField, String message) {
        if (actual == null) return;
        JsonNode minimum = capability.get(minField);
        JsonNode maximum = capability.get(maxField);
        if (minimum != null && minimum.isNumber() && actual < minimum.intValue()
                || maximum != null && maximum.isNumber() && actual > maximum.intValue()) {
            log.info(Messages.get(
                    "log.application_core.media.util.audio_model_capability_validator.1",
                    minField,
                    maxField,
                    actual,
                    minimum,
                    maximum));
            throw MediaPreparationErrorCode.MODEL_PARAMETERS_INVALID.reject(message);
        }
    }

    private static void reject(AiModelConfigVo config, String reason, String message) {
        log.info(Messages.get(
                "log.application_core.media.util.audio_model_capability_validator.2",
                config == null ? null : config.getModelCode(),
                reason));
        throw MediaPreparationErrorCode.MODEL_PARAMETERS_INVALID.reject(message);
    }
}
