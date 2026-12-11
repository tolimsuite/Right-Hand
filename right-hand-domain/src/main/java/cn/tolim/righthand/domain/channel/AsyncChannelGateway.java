package cn.tolim.righthand.domain.channel;

public interface AsyncChannelGateway {

    String submit(Channel channel, ChannelRequest request);

    ChannelTaskState poll(Channel channel, String providerTaskId);

    void cancel(Channel channel, String providerTaskId);
}
