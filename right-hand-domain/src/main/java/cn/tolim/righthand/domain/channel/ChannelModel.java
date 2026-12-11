package cn.tolim.righthand.domain.channel;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.validation.Validate;

public record ChannelModel(String modelId, ChannelCapability capability) {

    public ChannelModel {
        Validate.notBlank(modelId, "modelId");
        Validate.notNull(capability, "capability");
    }
}
