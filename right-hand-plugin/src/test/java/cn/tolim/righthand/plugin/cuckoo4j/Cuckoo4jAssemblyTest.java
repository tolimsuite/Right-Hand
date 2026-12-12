package cn.tolim.righthand.plugin.cuckoo4j;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.channel.Channel;
import cn.tolim.righthand.domain.channel.ChannelModel;
import cn.tolim.righthand.domain.channel.ChannelRequest;
import cn.tolim.righthand.plugin.ChannelGatewayRouter;
import cn.tolim.righthand.plugin.PluginErrorCode;
import cn.tolim.righthand.plugin.llm.LlmChatClient;
import cn.tolim.righthand.plugin.llm.LlmChatResult;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Cuckoo4jAssemblyTest {

    private static final Path WORK_DIRECTORY = Path.of("build", "test-channels");
    private static final String BASE_URL = "http://localhost:1/v1";

    private static MediaModelConfig media(String channelName, String modelId, ChannelCapability capability) {
        return new MediaModelConfig(channelName, modelId, capability, BASE_URL, "key", null, Map.of());
    }

    private static MediaModelConfig media(String channelName, String modelId, String baseUrl, String apiKey) {
        return new MediaModelConfig(channelName, modelId, ChannelCapability.IMAGE, baseUrl, apiKey, null, Map.of());
    }

    @Test
    void assemblesImageVideoAndEmbeddingCapabilities() {
        ChannelGatewayRouter router = Cuckoo4jAssembly.assemble(List.of(
                        media("openai", "image-1", ChannelCapability.IMAGE),
                        media("openai", "video-1", ChannelCapability.VIDEO),
                        media("openai", "embed-1", ChannelCapability.EMBEDDING)),
                Map.of(), WORK_DIRECTORY);

        assertTrue(router.supports(ChannelCapability.IMAGE));
        assertTrue(router.supports(ChannelCapability.VIDEO));
        assertTrue(router.supports(ChannelCapability.EMBEDDING));
        assertFalse(router.supports(ChannelCapability.LLM));
    }

    @Test
    void assemblesTheAudioSpeechCapability() {
        ChannelGatewayRouter router = Cuckoo4jAssembly.assemble(List.of(
                        media("openai", "tts-1", ChannelCapability.AUDIO)),
                Map.of(), WORK_DIRECTORY);

        assertTrue(router.supports(ChannelCapability.AUDIO));
        assertFalse(router.supports(ChannelCapability.LLM));
    }

    @Test
    void assemblesChannelsWithPaidPriceProfiles() {
        ChannelGatewayRouter router = Cuckoo4jAssembly.assemble(List.of(new MediaModelConfig("billing",
                        "image-1", ChannelCapability.IMAGE, BASE_URL, "key", "USD",
                        Map.of("image", new BigDecimal("0.04")))),
                Map.of(), WORK_DIRECTORY);

        assertTrue(router.supports(ChannelCapability.IMAGE));
        assertEquals(PluginErrorCode.INVALID_OPTION, assertThrows(BizException.class,
                () -> Cuckoo4jAssembly.assemble(List.of(new MediaModelConfig("billing", "image-1",
                                ChannelCapability.IMAGE, BASE_URL, "key", "USD",
                                Map.of("unknown-unit", BigDecimal.ONE))),
                        Map.of(), WORK_DIRECTORY)).errorCode());
        assertEquals(PluginErrorCode.INVALID_OPTION, assertThrows(BizException.class,
                () -> Cuckoo4jAssembly.assemble(List.of(new MediaModelConfig("billing", "image-1",
                                ChannelCapability.IMAGE, BASE_URL, "key", "USD",
                                Map.of("image", new BigDecimal("-1")))),
                        Map.of(), WORK_DIRECTORY)).errorCode());
    }

    @Test
    void rejectsAChannelWithInconsistentBaseUrls() {
        BizException exception = assertThrows(BizException.class, () -> Cuckoo4jAssembly.assemble(List.of(
                media("openai", "image-1", BASE_URL, "key"),
                media("openai", "image-2", "http://localhost:2/v1", "key")), Map.of(), WORK_DIRECTORY));

        assertEquals(PluginErrorCode.INVALID_OPTION, exception.errorCode());
        assertEquals(List.of("openai"), exception.arguments());
    }

    @Test
    void rejectsAChannelWithoutBaseUrlOrCredential() {
        assertEquals(PluginErrorCode.INVALID_OPTION, assertThrows(BizException.class,
                () -> Cuckoo4jAssembly.assemble(List.of(media("openai", "image-1", null, "key")),
                        Map.of(), WORK_DIRECTORY)).errorCode());
        assertEquals(PluginErrorCode.INVALID_OPTION, assertThrows(BizException.class,
                () -> Cuckoo4jAssembly.assemble(List.of(media("openai", "image-1", BASE_URL, null)),
                        Map.of(), WORK_DIRECTORY)).errorCode());
        assertEquals(PluginErrorCode.INVALID_OPTION, assertThrows(BizException.class,
                () -> Cuckoo4jAssembly.assemble(List.of(media("openai", "image-1", BASE_URL, " ")),
                        Map.of(), WORK_DIRECTORY)).errorCode());
    }

    @Test
    void mergesLlmClientsIntoTheRouter() {
        ChannelGatewayRouter router = Cuckoo4jAssembly.assemble(List.of(media("openai", "image-1",
                        ChannelCapability.IMAGE)), Map.of("llm", new EchoClient()), WORK_DIRECTORY);
        Channel channel = new Channel(Id.generate(), "llm", true,
                List.of(new ChannelModel("chat-1", ChannelCapability.LLM)));

        assertTrue(router.supports(ChannelCapability.LLM));
        assertTrue(router.supports(ChannelCapability.IMAGE));
        assertEquals("echo:hi", router.invoke(ChannelCapability.LLM, channel, ChannelRequest.of("hi")).output());
    }

    @Test
    void returnsARouterWithoutGatewaysWhenNothingIsConfigured() {
        ChannelGatewayRouter router = Cuckoo4jAssembly.assemble(List.of(), Map.of(), WORK_DIRECTORY);

        assertFalse(router.supports(ChannelCapability.IMAGE));
        assertFalse(router.supports(ChannelCapability.LLM));
        assertEquals(PluginErrorCode.NO_GATEWAY, assertThrows(BizException.class,
                () -> router.invoke(ChannelCapability.IMAGE,
                        new Channel(Id.generate(), "openai", true,
                                List.of(new ChannelModel("image-1", ChannelCapability.IMAGE))),
                        ChannelRequest.of("draw"))).errorCode());
    }

    @Test
    void requiresEveryAssemblyInput() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> Cuckoo4jAssembly.assemble(null, Map.of(), WORK_DIRECTORY)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> Cuckoo4jAssembly.assemble(List.of(), null, WORK_DIRECTORY)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> Cuckoo4jAssembly.assemble(List.of(), Map.of(), null)).errorCode());
    }

    private static final class EchoClient implements LlmChatClient {

        @Override
        public LlmChatResult chat(String modelId, ChannelRequest request) {
            return new LlmChatResult("echo:" + request.prompt(), 1, 1);
        }
    }
}
