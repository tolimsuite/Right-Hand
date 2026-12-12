package cn.tolim.righthand.request.channel;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.channel.AsyncChannelGateway;
import cn.tolim.righthand.domain.channel.ChannelModelSettings;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

class AsyncChannelGatewayHolderTest {

    private static final Path WORK_DIRECTORY = Path.of("build", "test-channels");
    private static final String BASE_URL = "http://localhost:1/v1";

    private final RecordingChannelSettingsRepository repository = new RecordingChannelSettingsRepository();
    private final AsyncChannelGatewayHolder holder = new AsyncChannelGatewayHolder(repository, ciphertext -> "key",
            WORK_DIRECTORY);

    private static ChannelModelSettings settings(String modelId, ChannelCapability capability) {
        return new ChannelModelSettings(Id.generate(), "openai", modelId, capability, BASE_URL, "cipher-1");
    }

    @Test
    void buildsTheGatewayLazilyOnceAndCachesIt() {
        repository.setSettings(List.of(settings("video-1", ChannelCapability.VIDEO)));
        assertEquals(0, repository.reads());

        AsyncChannelGateway first = holder.gateway();
        AsyncChannelGateway second = holder.gateway();

        assertSame(first, second);
        assertEquals(1, repository.reads());
    }

    @Test
    void refreshForcesTheNextCallToReloadTheSettings() {
        repository.setSettings(List.of(settings("video-1", ChannelCapability.VIDEO)));
        AsyncChannelGateway first = holder.gateway();

        repository.setSettings(List.of(settings("video-2", ChannelCapability.VIDEO)));
        holder.refresh();
        AsyncChannelGateway second = holder.gateway();

        assertNotSame(first, second);
        assertEquals(2, repository.reads());
    }
}
