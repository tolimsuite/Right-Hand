package cn.tolim.righthand.plugin.spi;

import cn.tolim.righthand.domain.channel.ChannelGateway;

public interface ChannelGatewayProvider {

    ChannelGateway gateway();
}
