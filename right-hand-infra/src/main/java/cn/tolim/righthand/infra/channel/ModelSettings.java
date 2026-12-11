package cn.tolim.righthand.infra.channel;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

public record ModelSettings(Id channelId, String channelName, String modelId, ChannelCapability capability,
                            String baseUrl, String apiKeyCiphertext) {

    public ModelSettings {
        Validate.notNull(channelId, "channelId");
        Validate.notBlank(channelName, "channelName");
        Validate.notBlank(modelId, "modelId");
        Validate.notNull(capability, "capability");
    }
}
