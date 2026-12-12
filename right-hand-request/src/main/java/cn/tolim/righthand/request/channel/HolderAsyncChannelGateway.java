package cn.tolim.righthand.request.channel;

import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.channel.AsyncChannelGateway;
import cn.tolim.righthand.domain.channel.Channel;
import cn.tolim.righthand.domain.channel.ChannelRequest;
import cn.tolim.righthand.domain.channel.ChannelTaskState;

public final class HolderAsyncChannelGateway implements AsyncChannelGateway {

    private final AsyncChannelGatewayHolder holder;

    public HolderAsyncChannelGateway(AsyncChannelGatewayHolder holder) {
        this.holder = Validate.notNull(holder, "holder");
    }

    @Override
    public String submit(Channel channel, ChannelRequest request) {
        return holder.gateway().submit(channel, request);
    }

    @Override
    public ChannelTaskState poll(Channel channel, String providerTaskId) {
        return holder.gateway().poll(channel, providerTaskId);
    }

    @Override
    public void cancel(Channel channel, String providerTaskId) {
        holder.gateway().cancel(channel, providerTaskId);
    }
}
