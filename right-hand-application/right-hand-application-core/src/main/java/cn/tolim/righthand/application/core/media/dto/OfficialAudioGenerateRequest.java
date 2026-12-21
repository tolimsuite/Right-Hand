package cn.tolim.righthand.application.core.media.dto;

import cn.tolim.righthand.support.i18n.Messages;
import java.util.Map;
import lombok.Data;

@Data
public class OfficialAudioGenerateRequest {
    private static final com.fasterxml.jackson.databind.ObjectMapper CANONICAL =
            new com.fasterxml.jackson.databind.ObjectMapper()
                    .enable(com.fasterxml.jackson.databind.SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);
    private String modelCode;
    private String capabilityCode;
    private Map<String, Object> parameters;
    private String requestKey;

    public void requireSubmissionKey() {
        if (requestKey == null || !requestKey.matches("[A-Za-z0-9._:-]{1,128}"))
            throw cn.tolim.righthand.application.core.media.service.MediaPreparationErrorCode.MODEL_PARAMETERS_INVALID
                    .reject(Messages.get("error.application_core.media.dto.official_audio_generate_request.3"));
    }

    public MediaAudioGenerateRequest toInternal(Long userId) {
        if (userId == null
                || modelCode == null
                || modelCode.isBlank()
                || capabilityCode == null
                || capabilityCode.isBlank())
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.application_core.media.dto.official_audio_generate_request.1"));
        MediaAudioGenerateRequest request = new MediaAudioGenerateRequest();
        request.setModelName(modelCode);
        request.setCapabilityCode(capabilityCode);
        request.setOptions(
                parameters == null ? new java.util.LinkedHashMap<>() : new java.util.LinkedHashMap<>(parameters));
        request.setUserId(userId);
        request.setBizTaskType("official_audio");
        if (requestKey != null) {
            requireSubmissionKey();
            request.setOfficialIdempotencyKey(
                    cn.hutool.crypto.SecureUtil.sha256("official-audio:" + userId + ":" + requestKey));
        }
        try {
            request.setOfficialInputDigest(cn.hutool.crypto.SecureUtil.sha256(CANONICAL.writeValueAsString(
                    Map.of("model", modelCode, "capability", capabilityCode, "parameters", request.getOptions()))));
        } catch (com.fasterxml.jackson.core.JsonProcessingException invalid) {
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.application_core.media.dto.official_audio_generate_request.2"));
        }
        return request;
    }
}
