package cn.tolim.righthand.domain.channel;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

public record ChannelModelSettings(Id channelId, String channelName, String modelId,
                                   ChannelCapability capability, String baseUrl, String apiKeyCiphertext) {

    public ChannelModelSettings {
        Validate.notNull(channelId, "channelId");
        Validate.notBlank(channelName, "channelName");
        Validate.notBlank(modelId, "modelId");
        Validate.notNull(capability, "capability");
    }
}
