package cn.tolim.righthand.mgt.web;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.security.AesGcmCipher;
import cn.tolim.righthand.domain.channel.ChannelConfiguration;
import cn.tolim.righthand.domain.channel.ChannelConfigurationRepository;
import cn.tolim.righthand.domain.channel.ChannelModelSettings;
import cn.tolim.righthand.domain.channel.AsyncChannelGateway;
import cn.tolim.righthand.plugin.channel.ChannelAdminService;
import cn.tolim.righthand.request.channel.AsyncChannelGatewayHolder;
import cn.tolim.righthand.request.channel.ChannelGatewayHolder;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;

class ChannelsControllerTest {

    private static final String CHANNELS = "/apis/right-hand.tolim.cn/v1/channels";
    private static final byte[] KEY = "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8);

    private final RecordingChannelSettingsRepository repository = new RecordingChannelSettingsRepository();
    private final ChannelGatewayHolder holder = new ChannelGatewayHolder(repository, ciphertext -> "key",
            Path.of("build", "test-channels"));
    private final AsyncChannelGatewayHolder asyncHolder = new AsyncChannelGatewayHolder(repository,
            ciphertext -> "key", Path.of("build", "test-channels"));
    private final InMemoryChannelConfigurationRepository configurations =
            new InMemoryChannelConfigurationRepository();
    private final AesGcmCipher cipher = new AesGcmCipher(KEY);
    private final ChannelAdminService adminService = new ChannelAdminService(configurations, cipher);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new ChannelsController(holder, asyncHolder, adminService))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    private static ChannelModelSettings settings(String channelName, String modelId,
                                                ChannelCapability capability) {
        return new ChannelModelSettings(Id.generate(), channelName, modelId, capability,
                "http://localhost:1/v1", "cipher-1");
    }

    @Test
    void listReturnsEveryChannelIncludingDisabledOnes() throws Exception {
        ChannelConfiguration enabled = save("openai", true, "gpt-image-1", ChannelCapability.IMAGE);
        ChannelConfiguration disabled = save("retired", false, "old-embed", ChannelCapability.EMBEDDING);

        mockMvc.perform(get(CHANNELS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.channels[0].channelId").value(enabled.channelId().value()))
                .andExpect(jsonPath("$.channels[0].channelName").value("openai"))
                .andExpect(jsonPath("$.channels[0].enabled").value(true))
                .andExpect(jsonPath("$.channels[0].models[0].modelId").value("gpt-image-1"))
                .andExpect(jsonPath("$.channels[0].models[0].capability").value("image"))
                .andExpect(jsonPath("$.channels[1].channelId").value(disabled.channelId().value()))
                .andExpect(jsonPath("$.channels[1].channelName").value("retired"))
                .andExpect(jsonPath("$.channels[1].enabled").value(false))
                .andExpect(jsonPath("$.channels[1].models[0].capability").value("embedding"));
    }

    @Test
    void listReturnsAnEmptySummaryWithoutChannels() throws Exception {
        mockMvc.perform(get(CHANNELS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.channels").isEmpty());
    }

    @Test
    void reloadClearsTheCachedAssemblyAndReadsTheSettingsAgain() throws Exception {
        repository.setSettings(List.of(settings("openai", "image-1", ChannelCapability.IMAGE)));
        holder.router();
        AsyncChannelGateway asyncBefore = asyncHolder.gateway();
        repository.setSettings(List.of(settings("openai", "video-1", ChannelCapability.VIDEO)));

        mockMvc.perform(post(CHANNELS + "/reload"))
                .andExpect(status().isOk());

        Map<String, List<String>> models = new LinkedHashMap<>();
        holder.capabilities().forEach((channel, capabilities) -> models.put(channel,
                capabilities.stream().map(model -> model.modelId()).toList()));
        assertEquals(Map.of("openai", List.of("video-1")), models);
        assertNotSame(asyncBefore, asyncHolder.gateway());
    }

    @Test
    void createStoresTheEncryptedChannelAndReturnsItsDetail() throws Exception {
        mockMvc.perform(post(CHANNELS)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"name":"openai","enabled":true,
                                 "models":[{"modelId":"gpt-image-1","capability":"image",
                                            "baseUrl":"http://localhost:1/v1","apiKey":"sk-secret"}]}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location",
                        org.hamcrest.Matchers.matchesPattern(CHANNELS + "/[0-9a-f-]{36}")))
                .andExpect(jsonPath("$.channelName").value("openai"))
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.models[0].modelId").value("gpt-image-1"))
                .andExpect(jsonPath("$.models[0].capability").value("image"))
                .andExpect(jsonPath("$.models[0].apiKeyConfigured").value(true));

        ChannelConfiguration stored = configurations.list().getFirst();
        String ciphertext = stored.models().getFirst().apiKeyCiphertext();
        assertNotEquals("sk-secret", ciphertext);
        assertEquals("sk-secret", cipher.decrypt(ciphertext));
    }

    @Test
    void createRejectsADuplicateName() throws Exception {
        save("openai", true, "gpt-image-1", ChannelCapability.IMAGE);

        mockMvc.perform(post(CHANNELS)
                        .contentType(APPLICATION_JSON)
                        .content(saveBody("openai", "gpt-image-2")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1009"));
    }

    @Test
    void createRejectsAnUnknownCapability() throws Exception {
        mockMvc.perform(post(CHANNELS)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"name":"openai","models":[{"modelId":"x","capability":"hologram",
                                 "baseUrl":"http://localhost:1/v1","apiKey":"sk"}]}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1002"));

        assertEquals(List.of(), configurations.list());
    }

    @Test
    void createRequiresAnApiKeyForANewModel() throws Exception {
        mockMvc.perform(post(CHANNELS)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"name":"openai","models":[{"modelId":"gpt-image-1","capability":"image",
                                 "baseUrl":"http://localhost:1/v1"}]}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void updateKeepsTheStoredSecretWhenTheKeyIsOmitted() throws Exception {
        ChannelConfiguration created = save("openai", true, "gpt-image-1", ChannelCapability.IMAGE);
        String stored = created.models().getFirst().apiKeyCiphertext();

        mockMvc.perform(put(CHANNELS + "/" + created.channelId().value())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"name":"openai","models":[{"modelId":"gpt-image-1","capability":"image",
                                 "baseUrl":"http://localhost:2/v1"}]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.models[0].baseUrl").value("http://localhost:2/v1"))
                .andExpect(jsonPath("$.models[0].apiKeyConfigured").value(true));

        assertEquals(stored, configurations.find(created.channelId()).orElseThrow()
                .models().getFirst().apiKeyCiphertext());
    }

    @Test
    void enableAndDisableToggleTheChannelAndTheListFollows() throws Exception {
        ChannelConfiguration created = save("openai", true, "gpt-image-1", ChannelCapability.IMAGE);

        mockMvc.perform(post(CHANNELS + "/" + created.channelId().value() + "/disable"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));

        mockMvc.perform(get(CHANNELS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.channels[0].enabled").value(false));

        mockMvc.perform(post(CHANNELS + "/" + created.channelId().value() + "/enable"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true));

        mockMvc.perform(get(CHANNELS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.channels[0].enabled").value(true));
    }

    @Test
    void findReturnsTheDetailAndModelsSubresource() throws Exception {
        ChannelConfiguration created = save("openai", true, "gpt-image-1", ChannelCapability.IMAGE);

        mockMvc.perform(get(CHANNELS + "/" + created.channelId().value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.channelId").value(created.channelId().value()))
                .andExpect(jsonPath("$.channelName").value("openai"));

        mockMvc.perform(get(CHANNELS + "/" + created.channelId().value() + "/models"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.models[0].modelId").value("gpt-image-1"))
                .andExpect(jsonPath("$.models[0].apiKeyConfigured").value(true));
    }

    @Test
    void findRejectsAnUnknownChannel() throws Exception {
        mockMvc.perform(get(CHANNELS + "/" + Id.generate().value()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1008"));
    }

    @Test
    void deleteRemovesTheChannelAndThenReportsItMissing() throws Exception {
        ChannelConfiguration created = save("openai", true, "gpt-image-1", ChannelCapability.IMAGE);

        mockMvc.perform(delete(CHANNELS + "/" + created.channelId().value()))
                .andExpect(status().isNoContent());

        assertTrue(configurations.find(created.channelId()).isEmpty());
        mockMvc.perform(delete(CHANNELS + "/" + created.channelId().value()))
                .andExpect(status().isNotFound());
    }

    @Test
    void mutationsRefreshTheChannelAssembly() throws Exception {
        repository.setSettings(List.of(settings("openai", "image-1", ChannelCapability.IMAGE)));
        holder.router();

        mockMvc.perform(post(CHANNELS)
                        .contentType(APPLICATION_JSON)
                        .content(saveBody("local", "embed-1")))
                .andExpect(status().isCreated());
        repository.setSettings(List.of(settings("local", "embed-1", ChannelCapability.EMBEDDING)));

        assertTrue(holder.capabilities().containsKey("local"), holder.capabilities().toString());
        AsyncChannelGateway asyncBefore = asyncHolder.gateway();

        mockMvc.perform(delete(CHANNELS + "/" + configurations.list().getFirst().channelId().value()))
                .andExpect(status().isNoContent());

        assertNotSame(asyncBefore, asyncHolder.gateway());
    }

    private ChannelConfiguration save(String name, boolean enabled, String modelId,
                                      ChannelCapability capability) {
        return adminService.create(new ChannelAdminService.ChannelDraft(name, enabled,
                List.of(new ChannelAdminService.ModelDraft(modelId, capability, "http://localhost:1/v1",
                        "sk-secret"))));
    }

    private static String saveBody(String name, String modelId) {
        return """
                {"name":"%s","models":[{"modelId":"%s","capability":"image",
                 "baseUrl":"http://localhost:1/v1","apiKey":"sk-secret"}]}
                """.formatted(name, modelId);
    }

    private static final class InMemoryChannelConfigurationRepository implements ChannelConfigurationRepository {

        private final Map<Id, ChannelConfiguration> channels = new LinkedHashMap<>();

        @Override
        public List<ChannelConfiguration> list() {
            return new ArrayList<>(channels.values());
        }

        @Override
        public Optional<ChannelConfiguration> find(Id channelId) {
            return Optional.ofNullable(channels.get(channelId));
        }

        @Override
        public Optional<ChannelConfiguration> findByName(String name) {
            return channels.values().stream().filter(channel -> channel.name().equals(name)).findFirst();
        }

        @Override
        public void save(ChannelConfiguration channel) {
            channels.put(channel.channelId(), channel);
        }

        @Override
        public void delete(Id channelId) {
            channels.remove(channelId);
        }
    }
}
