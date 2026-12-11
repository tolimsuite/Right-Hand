package cn.tolim.righthand.request.channel;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.channel.ChannelModel;
import cn.tolim.righthand.domain.channel.ChannelModelSettings;
import cn.tolim.righthand.plugin.ChannelGatewayRouter;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChannelGatewayHolderTest {

    private static final Path WORK_DIRECTORY = Path.of("build", "test-channels");
    private static final String BASE_URL = "http://localhost:1/v1";

    private final RecordingChannelSettingsRepository repository = new RecordingChannelSettingsRepository();
    private final ChannelGatewayHolder holder = new ChannelGatewayHolder(repository, ciphertext -> "key",
            WORK_DIRECTORY);

    private static ChannelModelSettings settings(String channelName, String modelId,
                                                ChannelCapability capability) {
        return new ChannelModelSettings(Id.generate(), channelName, modelId, capability, BASE_URL, "cipher-1");
    }

    @Test
    void buildsTheRouterLazilyOnceAndCachesIt() {
        repository.setSettings(List.of(settings("openai", "image-1", ChannelCapability.IMAGE)));
        assertEquals(0, repository.reads());

        ChannelGatewayRouter first = holder.router();
        ChannelGatewayRouter second = holder.router();

        assertTrue(first.supports(ChannelCapability.IMAGE));
        assertSame(first, second);
        assertEquals(1, repository.reads());
        assertEquals(Map.of("openai", List.of(new ChannelModel("image-1", ChannelCapability.IMAGE))),
                holder.capabilities());
        assertEquals(1, repository.reads());
    }

    @Test
    void refreshForcesTheNextCallToReloadSettings() {
        repository.setSettings(List.of(settings("openai", "image-1", ChannelCapability.IMAGE)));
        holder.router();

        holder.refresh();
        holder.router();

        assertEquals(2, repository.reads());
    }

    @Test
    void summarizesSettingsFromAFreshReadBeforeTheFirstAssembly() {
        repository.setSettings(List.of(
                settings("openai", "chat-1", ChannelCapability.LLM),
                settings("openai", "image-1", ChannelCapability.IMAGE),
                settings("local", "embed-1", ChannelCapability.EMBEDDING)));

        assertEquals(Map.of(
                        "openai", List.of(new ChannelModel("chat-1", ChannelCapability.LLM),
                                new ChannelModel("image-1", ChannelCapability.IMAGE)),
                        "local", List.of(new ChannelModel("embed-1", ChannelCapability.EMBEDDING))),
                holder.capabilities());
        assertEquals(1, repository.reads());
    }

    @Test
    void mergesLlmAndMediaChannelsIntoTheRouter() {
        repository.setSettings(List.of(
                settings("openai", "chat-1", ChannelCapability.LLM),
                settings("openai", "image-1", ChannelCapability.IMAGE),
                settings("local", "embed-1", ChannelCapability.EMBEDDING)));

        ChannelGatewayRouter router = holder.router();

        assertTrue(router.supports(ChannelCapability.LLM));
        assertTrue(router.supports(ChannelCapability.IMAGE));
        assertTrue(router.supports(ChannelCapability.EMBEDDING));
    }

    @Test
    void returnsAnEmptyRouterWithoutChannelSettings() {
        ChannelGatewayRouter router = holder.router();

        assertFalse(router.supports(ChannelCapability.IMAGE));
        assertFalse(router.supports(ChannelCapability.LLM));
        assertTrue(holder.capabilities().isEmpty());
    }

    @Test
    void doesNotCacheAFailedAssembly() {
        ChannelGatewayHolder withoutKey = new ChannelGatewayHolder(repository, new ChannelSecretResolver(null),
                WORK_DIRECTORY);
        repository.setSettings(List.of(settings("openai", "image-1", ChannelCapability.IMAGE)));

        assertEquals(CommunalErrorCode.SERVICE_UNAVAILABLE,
                assertThrows(BizException.class, withoutKey::router).errorCode());
        assertEquals(CommunalErrorCode.SERVICE_UNAVAILABLE,
                assertThrows(BizException.class, withoutKey::router).errorCode());
        assertEquals(2, repository.reads());
    }

    @Test
    void requiresItsCollaborators() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new ChannelGatewayHolder(null, ciphertext -> "key", WORK_DIRECTORY)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new ChannelGatewayHolder(repository, null, WORK_DIRECTORY)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new ChannelGatewayHolder(repository, ciphertext -> "key", null)).errorCode());
    }
}
