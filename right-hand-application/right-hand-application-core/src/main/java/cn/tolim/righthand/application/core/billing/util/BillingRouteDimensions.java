package cn.tolim.righthand.application.core.billing.util;

import cn.tolim.righthand.application.core.billing.dto.BillingInput;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public final class BillingRouteDimensions {
    private BillingRouteDimensions() {}

    public static void apply(AiModelConfigVo model, BillingInput input) {
        Map<String, Object> params =
                input.getParams() == null ? new LinkedHashMap<>() : new LinkedHashMap<>(input.getParams());
        String type = input.getMediaType() == null ? "" : input.getMediaType().toUpperCase(Locale.ROOT);
        String operation = switch (type) {
            case "TEXT" -> "TEXT_GENERATE";
            case "IMAGE" -> "IMAGE_GENERATE";
            case "VIDEO" -> "VIDEO_GENERATE";
            case "AUDIO" -> "SYNTHESIZE";
            default -> "UNKNOWN";
        };
        if ("AUDIO".equals(type) && "tokendance".equalsIgnoreCase(model.getProviderCode())) {
            if ("tokendance:openai:chat-completions".equals(model.getProtocol())) {
                if ("mimo-v2.5-tts-voiceclone".equals(model.getRealModelCode())) operation = "REFERENCE_CLONE";
                else if ("mimo-v2.5-tts-voicedesign".equals(model.getRealModelCode())) operation = "DESIGN";
            }
        }
        params.put("protocol", model.getProtocol());
        if (model.getCapabilityCode() != null) params.put("capabilityCode", model.getCapabilityCode());
        params.put("operation", operation);
        params.put("scene", params.getOrDefault("generateMode", operation));
        input.setParams(params);
    }
}
