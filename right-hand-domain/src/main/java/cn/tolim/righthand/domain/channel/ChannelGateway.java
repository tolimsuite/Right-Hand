package cn.tolim.righthand.domain.channel;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;

public interface ChannelGateway {

    boolean supports(ChannelCapability capability);

    ChannelResponse invoke(ChannelCapability capability, Channel channel, ChannelRequest request);
}
