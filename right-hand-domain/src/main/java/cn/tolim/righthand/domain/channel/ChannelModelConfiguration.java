package cn.tolim.righthand.domain.channel;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.validation.Validate;

public record ChannelModelConfiguration(String modelId, ChannelCapability capability, String baseUrl,
                                        String apiKeyCiphertext) {

    public ChannelModelConfiguration {
        Validate.notBlank(modelId, "modelId");
        Validate.notNull(capability, "capability");
        baseUrl = baseUrl == null ? null : Validate.notBlank(baseUrl, "baseUrl");
        apiKeyCiphertext = apiKeyCiphertext == null ? null : Validate.notBlank(apiKeyCiphertext, "apiKeyCiphertext");
    }
}
