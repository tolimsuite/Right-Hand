package cn.tolim.righthand.domain.channel;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ChannelModelSettingsTest {

    private static final Id CHANNEL_ID = Id.generate();

    @Test
    void buildsSettingsFromAChannelModelRow() {
        ChannelModelSettings settings = new ChannelModelSettings(CHANNEL_ID, "openai", "gpt-image-1",
                ChannelCapability.IMAGE, "http://localhost:1/v1", "cipher-1");

        assertEquals(CHANNEL_ID, settings.channelId());
        assertEquals("openai", settings.channelName());
        assertEquals("gpt-image-1", settings.modelId());
        assertEquals(ChannelCapability.IMAGE, settings.capability());
        assertEquals("http://localhost:1/v1", settings.baseUrl());
        assertEquals("cipher-1", settings.apiKeyCiphertext());
    }

    @Test
    void allowsMissingCredentialsAndBaseUrl() {
        ChannelModelSettings settings = new ChannelModelSettings(CHANNEL_ID, "local", "embed-1",
                ChannelCapability.EMBEDDING, null, null);

        assertNull(settings.baseUrl());
        assertNull(settings.apiKeyCiphertext());
    }

    @Test
    void comparesByValue() {
        ChannelModelSettings settings = new ChannelModelSettings(CHANNEL_ID, "openai", "chat-1",
                ChannelCapability.LLM, "http://localhost:1/v1", "cipher-1");
        ChannelModelSettings same = new ChannelModelSettings(CHANNEL_ID, "openai", "chat-1",
                ChannelCapability.LLM, "http://localhost:1/v1", "cipher-1");

        assertEquals(settings, same);
        assertEquals(settings.hashCode(), same.hashCode());
        assertFalse(settings.toString().isBlank());
    }

    @Test
    void rejectsInvalidRows() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new ChannelModelSettings(null, "openai", "chat-1",
                        ChannelCapability.LLM, null, null)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new ChannelModelSettings(CHANNEL_ID, " ", "chat-1",
                        ChannelCapability.LLM, null, null)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new ChannelModelSettings(CHANNEL_ID, "openai", " ",
                        ChannelCapability.LLM, null, null)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new ChannelModelSettings(CHANNEL_ID, "openai", "chat-1",
                        null, null, null)).errorCode());
    }

    @Test
    void repositoryContractReturnsEnabledModels() {
        ChannelModelSettings settings = new ChannelModelSettings(CHANNEL_ID, "openai", "chat-1",
                ChannelCapability.LLM, "http://localhost:1/v1", "cipher-1");
        ChannelSettingsRepository repository = () -> List.of(settings);

        assertEquals(List.of(settings), repository.findEnabledModels());
    }
}
