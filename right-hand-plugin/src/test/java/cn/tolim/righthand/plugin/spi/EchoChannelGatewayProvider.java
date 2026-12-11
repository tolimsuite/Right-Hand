package cn.tolim.righthand.plugin.spi;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.domain.channel.Channel;
import cn.tolim.righthand.domain.channel.ChannelGateway;
import cn.tolim.righthand.domain.channel.ChannelRequest;
import cn.tolim.righthand.domain.channel.ChannelResponse;

public class EchoChannelGatewayProvider implements ChannelGatewayProvider {

    @Override
    public ChannelGateway gateway() {
        return new ChannelGateway() {
            @Override
            public boolean supports(ChannelCapability capability) {
                return true;
            }

            @Override
            public ChannelResponse invoke(ChannelCapability capability, Channel channel, ChannelRequest request) {
                return ChannelResponse.ofText("echo:" + request.prompt());
            }
        };
    }
}
