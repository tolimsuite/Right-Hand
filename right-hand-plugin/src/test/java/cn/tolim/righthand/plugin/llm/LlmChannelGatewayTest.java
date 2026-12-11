package cn.tolim.righthand.plugin.llm;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.money.TokenAmount;
import cn.tolim.righthand.domain.channel.Channel;
import cn.tolim.righthand.domain.channel.ChannelModel;
import cn.tolim.righthand.domain.channel.ChannelRequest;
import cn.tolim.righthand.domain.channel.ChannelResponse;
import cn.tolim.righthand.plugin.PluginErrorCode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LlmChannelGatewayTest {

    private static final Channel CHANNEL = new Channel(Id.generate(), "openai", true,
            List.of(new ChannelModel("gpt-chat-1", ChannelCapability.LLM)));

    private static final LlmChatClient CLIENT =
            (modelId, request) -> new LlmChatResult("answer:" + request.prompt(), 12, 7);

    @Test
    void supportsLlmOnly() {
        LlmChannelGateway gateway = new LlmChannelGateway(Map.of("openai", CLIENT));
        assertTrue(gateway.supports(ChannelCapability.LLM));
        assertFalse(gateway.supports(ChannelCapability.IMAGE));
        assertEquals(PluginErrorCode.NO_CAPABLE_MODEL,
                assertThrows(BizException.class,
                        () -> gateway.invoke(ChannelCapability.IMAGE, CHANNEL, ChannelRequest.of("hi"))).errorCode());
    }

    @Test
    void answersThroughTheConfiguredClient() {
        ChannelResponse response = new LlmChannelGateway(Map.of("openai", CLIENT))
                .invoke(ChannelCapability.LLM, CHANNEL, ChannelRequest.of("hi"));
        assertEquals("answer:hi", response.output());
        assertEquals(TokenAmount.of(12), response.usage().inputTokens());
        assertEquals(TokenAmount.of(7), response.usage().outputTokens());
        assertEquals("gpt-chat-1", response.metadata().get("modelId"));
        assertTrue(response.artifacts().isEmpty());
        assertTrue(response.vectors().isEmpty());
    }

    @Test
    void rejectsUnconfiguredChannelsAndUnknownModels() {
        LlmChannelGateway gateway = new LlmChannelGateway(Map.of("other", CLIENT));
        assertEquals(PluginErrorCode.LLM_CLIENT_NOT_CONFIGURED,
                assertThrows(BizException.class,
                        () -> gateway.invoke(ChannelCapability.LLM, CHANNEL, ChannelRequest.of("hi"))).errorCode());
        assertEquals(PluginErrorCode.MODEL_NOT_FOUND,
                assertThrows(BizException.class, () -> gateway.invoke(ChannelCapability.LLM, CHANNEL,
                        ChannelRequest.of("missing", "hi"))).errorCode());
        Channel imageOnly = new Channel(Id.generate(), "openai", true,
                List.of(new ChannelModel("image-1", ChannelCapability.IMAGE)));
        assertThrows(BizException.class,
                () -> gateway.invoke(ChannelCapability.LLM, imageOnly, ChannelRequest.of("hi")));
    }

    @Test
    void translatesUnexpectedClientFailuresAndPassesBizExceptionsThrough() {
        LlmChatClient broken = (modelId, request) -> {
            throw new IllegalStateException("boom");
        };
        BizException translated = assertThrows(BizException.class,
                () -> new LlmChannelGateway(Map.of("openai", broken))
                        .invoke(ChannelCapability.LLM, CHANNEL, ChannelRequest.of("hi")));
        assertEquals(PluginErrorCode.PROVIDER_FAILED, translated.errorCode());
        assertTrue(translated.getCause() instanceof IllegalStateException);

        BizException original = new BizException(PluginErrorCode.MODEL_NOT_FOUND, "x");
        LlmChatClient failing = (modelId, request) -> {
            throw original;
        };
        BizException passedThrough = assertThrows(BizException.class,
                () -> new LlmChannelGateway(Map.of("openai", failing))
                        .invoke(ChannelCapability.LLM, CHANNEL, ChannelRequest.of("hi")));
        assertSame(original, passedThrough);
    }

    @Test
    void validatesChatResults() {
        assertThrows(BizException.class, () -> new LlmChatResult(null, 0, 0));
        assertThrows(BizException.class, () -> new LlmChatResult("x", -1, 0));
        assertThrows(BizException.class, () -> new LlmChatResult("x", 0, -1));
        assertEquals(new LlmChatResult("x", 1, 2), new LlmChatResult("x", 1, 2));
    }
}
