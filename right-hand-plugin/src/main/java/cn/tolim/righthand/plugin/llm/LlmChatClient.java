package cn.tolim.righthand.plugin.llm;

import cn.tolim.righthand.domain.channel.ChannelRequest;

public interface LlmChatClient {

    LlmChatResult chat(String modelId, ChannelRequest request);
}
