package cn.tolim.righthand.plugin;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.domain.channel.Channel;
import cn.tolim.righthand.domain.channel.ChannelModel;
import cn.tolim.righthand.domain.channel.ChannelRequest;

public final class ChannelModels {

    private ChannelModels() {
    }

    public static String resolveModelId(ChannelCapability capability, Channel channel, ChannelRequest request) {
        if (request.modelId() != null) {
            boolean known = channel.models().stream()
                    .anyMatch(model -> model.modelId().equals(request.modelId())
                            && model.capability() == capability);
            if (!known) {
                throw new BizException(PluginErrorCode.MODEL_NOT_FOUND, request.modelId());
            }
            return request.modelId();
        }
        return channel.models().stream()
                .filter(model -> model.capability() == capability)
                .map(ChannelModel::modelId)
                .findFirst()
                .orElseThrow(() -> new BizException(PluginErrorCode.MODEL_NOT_FOUND, capability.code()));
    }
}
