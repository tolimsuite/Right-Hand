package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.channel.ChannelModelSettings;
import cn.tolim.righthand.request.channel.ChannelGatewayHolder;
import cn.tolim.righthand.request.channel.RecordingChannelSettingsRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ChannelsControllerTest {

    private final RecordingChannelSettingsRepository repository = new RecordingChannelSettingsRepository();
    private final ChannelGatewayHolder holder = new ChannelGatewayHolder(repository, ciphertext -> "key",
            Path.of("build", "test-channels"));
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new ChannelsController(holder))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    private static ChannelModelSettings settings(String channelName, String modelId,
                                                ChannelCapability capability) {
        return new ChannelModelSettings(Id.generate(), channelName, modelId, capability,
                "http://localhost:1/v1", "cipher-1");
    }

    @Test
    void listReturnsTheCapabilitySummaryGroupedByChannel() throws Exception {
        repository.setSettings(List.of(
                settings("openai", "chat-1", ChannelCapability.LLM),
                settings("openai", "image-1", ChannelCapability.IMAGE),
                settings("local", "embed-1", ChannelCapability.EMBEDDING)));

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/channels"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.channels[0].channelName").value("openai"))
                .andExpect(jsonPath("$.channels[0].models[0].modelId").value("chat-1"))
                .andExpect(jsonPath("$.channels[0].models[0].capability").value("llm"))
                .andExpect(jsonPath("$.channels[0].models[1].modelId").value("image-1"))
                .andExpect(jsonPath("$.channels[0].models[1].capability").value("image"))
                .andExpect(jsonPath("$.channels[1].channelName").value("local"))
                .andExpect(jsonPath("$.channels[1].models[0].capability").value("embedding"));
    }

    @Test
    void listReturnsAnEmptySummaryWithoutChannels() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/channels"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.channels").isEmpty());
    }

    @Test
    void reloadClearsTheCachedAssemblyAndReturnsTheCurrentSummary() throws Exception {
        repository.setSettings(List.of(settings("openai", "image-1", ChannelCapability.IMAGE)));
        assertEquals(0, repository.reads());

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/channels/reload"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.channels[0].channelName").value("openai"));

        assertEquals(1, repository.reads());
    }

    @Test
    void reloadReflectsSettingsChangedAfterAssembly() throws Exception {
        repository.setSettings(List.of(settings("openai", "image-1", ChannelCapability.IMAGE)));
        holder.router();
        repository.setSettings(List.of(settings("openai", "video-1", ChannelCapability.VIDEO)));

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/channels/reload"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.channels[0].models[0].modelId").value("video-1"))
                .andExpect(jsonPath("$.channels[0].models[0].capability").value("video"));
    }
}
