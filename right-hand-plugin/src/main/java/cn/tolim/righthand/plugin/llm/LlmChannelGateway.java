package cn.tolim.righthand.plugin.llm;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.money.TokenAmount;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.channel.Channel;
import cn.tolim.righthand.domain.channel.ChannelGateway;
import cn.tolim.righthand.domain.channel.ChannelRequest;
import cn.tolim.righthand.domain.channel.ChannelResponse;
import cn.tolim.righthand.domain.channel.ChannelUsage;
import cn.tolim.righthand.plugin.ChannelModels;
import cn.tolim.righthand.plugin.PluginErrorCode;

import java.util.List;
import java.util.Map;

public final class LlmChannelGateway implements ChannelGateway {

    private final Map<String, LlmChatClient> clients;

    public LlmChannelGateway(Map<String, LlmChatClient> clients) {
        this.clients = Map.copyOf(Validate.notNull(clients, "clients"));
    }

    @Override
    public boolean supports(ChannelCapability capability) {
        return capability == ChannelCapability.LLM;
    }

    @Override
    public ChannelResponse invoke(ChannelCapability capability, Channel channel, ChannelRequest request) {
        if (!supports(capability)) {
            throw new BizException(PluginErrorCode.NO_CAPABLE_MODEL, capability.code());
        }
        String modelId = ChannelModels.resolveModelId(capability, channel, request);
        LlmChatClient client = clients.get(channel.name());
        if (client == null) {
            throw new BizException(PluginErrorCode.LLM_CLIENT_NOT_CONFIGURED, channel.name());
        }
        LlmChatResult result;
        try {
            result = client.chat(modelId, request);
        } catch (BizException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            throw new BizException(PluginErrorCode.PROVIDER_FAILED, exception);
        }
        ChannelUsage usage = new ChannelUsage(
                TokenAmount.of(result.inputTokens()), TokenAmount.of(result.outputTokens()));
        return new ChannelResponse(result.text(), List.of(), List.of(), null, usage,
                Map.of("modelId", modelId));
    }
}
