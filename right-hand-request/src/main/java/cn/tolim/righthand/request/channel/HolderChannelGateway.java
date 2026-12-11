package cn.tolim.righthand.request.channel;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.channel.Channel;
import cn.tolim.righthand.domain.channel.ChannelGateway;
import cn.tolim.righthand.domain.channel.ChannelRequest;
import cn.tolim.righthand.domain.channel.ChannelResponse;

public final class HolderChannelGateway implements ChannelGateway {

    private final ChannelGatewayHolder holder;

    public HolderChannelGateway(ChannelGatewayHolder holder) {
        this.holder = Validate.notNull(holder, "holder");
    }

    @Override
    public boolean supports(ChannelCapability capability) {
        return holder.router().supports(capability);
    }

    @Override
    public ChannelResponse invoke(ChannelCapability capability, Channel channel, ChannelRequest request) {
        return holder.router().invoke(capability, channel, request);
    }
}
