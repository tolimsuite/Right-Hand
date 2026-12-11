package cn.tolim.righthand.plugin;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.channel.Channel;
import cn.tolim.righthand.domain.channel.ChannelGateway;
import cn.tolim.righthand.domain.channel.ChannelRequest;
import cn.tolim.righthand.domain.channel.ChannelResponse;

import java.util.List;

public final class ChannelGatewayRouter implements ChannelGateway {

    private final List<ChannelGateway> gateways;

    public ChannelGatewayRouter(List<ChannelGateway> gateways) {
        this.gateways = List.copyOf(Validate.notNull(gateways, "gateways"));
    }

    @Override
    public boolean supports(ChannelCapability capability) {
        return gateways.stream().anyMatch(gateway -> gateway.supports(capability));
    }

    @Override
    public ChannelResponse invoke(ChannelCapability capability, Channel channel, ChannelRequest request) {
        return gateways.stream()
                .filter(gateway -> gateway.supports(capability))
                .findFirst()
                .orElseThrow(() -> new BizException(PluginErrorCode.NO_GATEWAY, capability.code()))
                .invoke(capability, channel, request);
    }
}
