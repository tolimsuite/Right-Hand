package cn.tolim.righthand.domain.channel;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record ChannelRequest(String modelId, String prompt, Map<String, Object> options) {

    public ChannelRequest {
        Validate.isTrue(modelId == null || !modelId.isBlank(), CommunalErrorCode.INVALID_ARGUMENT, "modelId");
        Validate.notBlank(prompt, "prompt");
        options = options == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(options));
    }

    public static ChannelRequest of(String prompt) {
        return new ChannelRequest(null, prompt, Map.of());
    }

    public static ChannelRequest of(String modelId, String prompt) {
        return new ChannelRequest(modelId, prompt, Map.of());
    }
}
