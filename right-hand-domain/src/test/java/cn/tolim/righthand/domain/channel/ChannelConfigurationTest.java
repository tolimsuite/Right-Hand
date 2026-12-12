package cn.tolim.righthand.domain.channel;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ChannelConfigurationTest {

    private static final ChannelModelConfiguration MODEL = new ChannelModelConfiguration("gpt-image-1",
            ChannelCapability.IMAGE, "http://localhost:1/v1", "cipher-1");

    @Test
    void buildsAConfigurationWithItsModelSettings() {
        ChannelConfiguration channel = new ChannelConfiguration(Id.generate(), "openai", true, List.of(MODEL));

        assertEquals("openai", channel.name());
        assertEquals(List.of(MODEL), channel.models());
        assertEquals("http://localhost:1/v1", MODEL.baseUrl());
        assertEquals("cipher-1", MODEL.apiKeyCiphertext());
    }

    @Test
    void allowsAModelWithoutABaseUrlOrSecret() {
        ChannelModelConfiguration bare = new ChannelModelConfiguration("local", ChannelCapability.EMBEDDING, null,
                null);

        assertNull(bare.baseUrl());
        assertNull(bare.apiKeyCiphertext());
        assertEquals(new ChannelConfiguration(Id.generate(), "local", false, List.of(bare)).models(), List.of(bare));
    }

    @Test
    void rejectsInvalidConfigurations() {
        assertThrows(BizException.class, () -> new ChannelConfiguration(null, "openai", true, List.of(MODEL)));
        assertThrows(BizException.class, () -> new ChannelConfiguration(Id.generate(), " ", true, List.of(MODEL)));
        assertThrows(BizException.class, () -> new ChannelConfiguration(Id.generate(), "openai", true, null));
        assertThrows(BizException.class, () -> new ChannelConfiguration(Id.generate(), "openai", true, List.of()));
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new ChannelConfiguration(Id.generate(), "openai", true,
                        List.of(MODEL, new ChannelModelConfiguration("gpt-image-1", ChannelCapability.VIDEO,
                                "http://localhost:1/v1", "cipher-2")))).errorCode());
    }

    @Test
    void rejectsInvalidModelSettings() {
        assertThrows(BizException.class, () -> new ChannelModelConfiguration(" ", ChannelCapability.IMAGE,
                "http://localhost:1/v1", "cipher-1"));
        assertThrows(BizException.class, () -> new ChannelModelConfiguration("gpt-image-1", null,
                "http://localhost:1/v1", "cipher-1"));
        assertThrows(BizException.class, () -> new ChannelModelConfiguration("gpt-image-1", ChannelCapability.IMAGE,
                " ", "cipher-1"));
        assertThrows(BizException.class, () -> new ChannelModelConfiguration("gpt-image-1", ChannelCapability.IMAGE,
                "http://localhost:1/v1", " "));
    }
}
