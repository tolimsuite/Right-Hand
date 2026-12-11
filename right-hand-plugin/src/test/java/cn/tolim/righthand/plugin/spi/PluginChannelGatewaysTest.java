package cn.tolim.righthand.plugin.spi;

import cn.tolim.cuckoo4j.contract.capability.AspectRatio;
import cn.tolim.cuckoo4j.contract.capability.CostProfile;
import cn.tolim.cuckoo4j.contract.capability.ImageCapability;
import cn.tolim.cuckoo4j.contract.capability.ModelCapabilities;
import cn.tolim.cuckoo4j.contract.capability.Resolution;
import cn.tolim.cuckoo4j.contract.provider.MediaProvider;
import cn.tolim.cuckoo4j.core.Cuckoo4j;
import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.channel.Channel;
import cn.tolim.righthand.domain.channel.ChannelModel;
import cn.tolim.righthand.domain.channel.ChannelRequest;
import cn.tolim.righthand.plugin.ChannelGatewayRouter;
import cn.tolim.righthand.plugin.llm.LlmChatClient;
import cn.tolim.righthand.plugin.llm.LlmChatResult;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PluginChannelGatewaysTest {

    @Test
    void loadsGatewaysThroughTheJavaSpi() {
        ChannelGatewayRouter router = PluginChannelGateways.load();
        assertTrue(router.supports(ChannelCapability.LLM));
        Channel channel = new Channel(Id.generate(), "echo", true,
                List.of(new ChannelModel("echo-1", ChannelCapability.LLM)));
        assertEquals("echo:hi",
                router.invoke(ChannelCapability.LLM, channel, ChannelRequest.of("hi")).output());
    }

    @Test
    void combinesBuiltInCuckoo4jGatewaysWithSpiProviders() {
        ChannelGatewayRouter router = PluginChannelGateways.load(cuckoo());
        assertTrue(router.supports(ChannelCapability.IMAGE));
        assertTrue(router.supports(ChannelCapability.VIDEO));
        assertTrue(router.supports(ChannelCapability.EMBEDDING));
        assertTrue(router.supports(ChannelCapability.LLM));
    }

    @Test
    void prefersConfiguredLlmClientsOverSpiProvidersForLlm() {
        Map<String, LlmChatClient> clients = Map.of("demo",
                (modelId, request) -> new LlmChatResult("llm:" + request.prompt(), 1, 1));
        ChannelGatewayRouter router = PluginChannelGateways.load(cuckoo(), clients);
        Channel channel = new Channel(Id.generate(), "demo", true,
                List.of(new ChannelModel("chat-1", ChannelCapability.LLM)));
        assertEquals("llm:hi",
                router.invoke(ChannelCapability.LLM, channel, ChannelRequest.of("hi")).output());
    }

    private static Cuckoo4j cuckoo() {
        ModelCapabilities imageModel = ModelCapabilities.image("image-only", "image-1",
                ImageCapability.standard(Set.of(AspectRatio.SQUARE), Resolution.HD_720, 1, 0,
                        Set.of(ImageCapability.Feature.TEXT_TO_IMAGE)),
                CostProfile.free("USD"));
        MediaProvider provider = new MediaProvider() {
            @Override
            public String providerId() {
                return "image-only";
            }

            @Override
            public String displayName() {
                return "Image Only";
            }

            @Override
            public List<ModelCapabilities> capabilities() {
                return List.of(imageModel);
            }
        };
        return Cuckoo4j.builder().provider(provider).build();
    }
}
