package cn.tolim.righthand.plugin.channel;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.security.AesGcmCipher;
import cn.tolim.righthand.domain.channel.ChannelConfiguration;
import cn.tolim.righthand.domain.channel.ChannelConfigurationRepository;
import cn.tolim.righthand.domain.channel.ChannelModelConfiguration;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChannelAdminServiceTest {

    private static final byte[] KEY = "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8);

    private final AesGcmCipher cipher = new AesGcmCipher(KEY);
    private final InMemoryChannelConfigurationRepository repository = new InMemoryChannelConfigurationRepository();
    private final ChannelAdminService service = new ChannelAdminService(repository, cipher);

    @Test
    void encryptsTheApiKeyAndReturnsTheConfiguration() {
        ChannelConfiguration created = service.create(draft("openai", true, model("gpt-image-1",
                ChannelCapability.IMAGE, "sk-secret")));

        assertEquals("openai", created.name());
        assertTrue(created.enabled());
        ChannelModelConfiguration model = created.models().getFirst();
        assertEquals("http://localhost:1/v1", model.baseUrl());
        assertNotEquals("sk-secret", model.apiKeyCiphertext());
        assertEquals("sk-secret", cipher.decrypt(model.apiKeyCiphertext()));
        assertEquals(Optional.of(created), repository.find(created.channelId()));
    }

    @Test
    void rejectsADuplicateChannelName() {
        service.create(draft("openai", true, model("gpt-image-1", ChannelCapability.IMAGE, "sk-1")));

        BizException conflict = assertThrows(BizException.class,
                () -> service.create(draft("openai", true, model("gpt-image-2", ChannelCapability.IMAGE, "sk-2"))));

        assertEquals(CommunalErrorCode.CONFLICT, conflict.errorCode());
    }

    @Test
    void requiresAnApiKeyForEachNewModel() {
        BizException missing = assertThrows(BizException.class,
                () -> service.create(draft("openai", true, model("gpt-image-1", ChannelCapability.IMAGE, " "))));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, missing.errorCode());
        assertEquals(List.of("apiKey:gpt-image-1"), missing.arguments());
    }

    @Test
    void refusesToStoreSecretsWithoutAConfiguredCipher() {
        ChannelAdminService unconfigured = new ChannelAdminService(repository, null);

        BizException unavailable = assertThrows(BizException.class,
                () -> unconfigured.create(draft("openai", true, model("gpt-image-1", ChannelCapability.IMAGE,
                        "sk-secret"))));

        assertEquals(CommunalErrorCode.SERVICE_UNAVAILABLE, unavailable.errorCode());
        assertEquals(List.of(), repository.list());
    }

    @Test
    void updateKeepsTheStoredKeyWhenTheApiKeyIsOmitted() {
        ChannelConfiguration created = service.create(draft("openai", true,
                model("gpt-image-1", ChannelCapability.IMAGE, "sk-secret")));
        String storedCiphertext = created.models().getFirst().apiKeyCiphertext();

        ChannelConfiguration updated = service.update(created.channelId(), new ChannelAdminService.ChannelDraft(
                "openai", true, List.of(new ChannelAdminService.ModelDraft("gpt-image-1", ChannelCapability.IMAGE,
                "http://localhost:2/v1", null))));

        assertEquals("http://localhost:2/v1", updated.models().getFirst().baseUrl());
        assertEquals(storedCiphertext, updated.models().getFirst().apiKeyCiphertext());
        assertTrue(updated.enabled());
    }

    @Test
    void updateRejectsANewModelWithoutAnApiKey() {
        ChannelConfiguration created = service.create(draft("openai", true,
                model("gpt-image-1", ChannelCapability.IMAGE, "sk-secret")));

        BizException missing = assertThrows(BizException.class,
                () -> service.update(created.channelId(), new ChannelAdminService.ChannelDraft("openai", true,
                        List.of(new ChannelAdminService.ModelDraft("gpt-image-2", ChannelCapability.IMAGE,
                                "http://localhost:1/v1", "")))));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, missing.errorCode());
        assertEquals(List.of("apiKey:gpt-image-2"), missing.arguments());
    }

    @Test
    void updateRejectsANameTakenByAnotherChannel() {
        service.create(draft("openai", true, model("gpt-image-1", ChannelCapability.IMAGE, "sk-1")));
        ChannelConfiguration other = service.create(draft("other", true, model("gpt-image-2",
                ChannelCapability.IMAGE, "sk-2")));

        BizException conflict = assertThrows(BizException.class,
                () -> service.update(other.channelId(), new ChannelAdminService.ChannelDraft("openai", true,
                        other.models().stream().map(model -> new ChannelAdminService.ModelDraft(model.modelId(),
                                model.capability(), model.baseUrl(), "sk-3")).toList())));

        assertEquals(CommunalErrorCode.CONFLICT, conflict.errorCode());
    }

    @Test
    void togglesTheChannelWithoutTouchingItsModels() {
        ChannelConfiguration created = service.create(draft("openai", true,
                model("gpt-image-1", ChannelCapability.IMAGE, "sk-secret")));

        ChannelConfiguration disabled = service.setEnabled(created.channelId(), false);

        assertFalse(disabled.enabled());
        assertEquals(created.models(), disabled.models());
        assertFalse(repository.find(created.channelId()).orElseThrow().enabled());
    }

    @Test
    void deletesAnExistingChannelAndRejectsAnUnknownOne() {
        ChannelConfiguration created = service.create(draft("openai", true,
                model("gpt-image-1", ChannelCapability.IMAGE, "sk-secret")));

        service.delete(created.channelId());

        assertEquals(Optional.empty(), repository.find(created.channelId()));
        BizException absent = assertThrows(BizException.class, () -> service.find(created.channelId()));
        assertEquals(CommunalErrorCode.NOT_FOUND, absent.errorCode());
        assertThrows(BizException.class, () -> service.delete(created.channelId()));
    }

    @Test
    void listsAndFindsPersistedConfigurations() {
        ChannelConfiguration created = service.create(draft("openai", true,
                model("gpt-image-1", ChannelCapability.IMAGE, "sk-secret")));

        assertEquals(List.of(created), service.list());
        assertEquals(created, service.find(created.channelId()));
    }

    private static ChannelAdminService.ChannelDraft draft(String name, boolean enabled,
                                                          ChannelAdminService.ModelDraft model) {
        return new ChannelAdminService.ChannelDraft(name, enabled, List.of(model));
    }

    private static ChannelAdminService.ModelDraft model(String modelId, ChannelCapability capability,
                                                        String apiKey) {
        return new ChannelAdminService.ModelDraft(modelId, capability, "http://localhost:1/v1", apiKey);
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
