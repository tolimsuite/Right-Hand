package cn.tolim.righthand.plugin.cuckoo4j;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MediaModelConfigTest {

    @Test
    void describesAMediaModelWithOptionalPricing() {
        MediaModelConfig config = new MediaModelConfig("openai", "image-1", ChannelCapability.IMAGE,
                "http://localhost:1/v1", null, "USD", Map.of("IMAGE", new BigDecimal("0.04")));

        assertEquals("openai", config.channelName());
        assertEquals("image-1", config.modelId());
        assertEquals(ChannelCapability.IMAGE, config.capability());
        assertEquals("http://localhost:1/v1", config.baseUrl());
        assertNull(config.apiKey());
        assertEquals("USD", config.priceCurrency());
        assertEquals(Map.of("IMAGE", new BigDecimal("0.04")), config.priceRates());
    }

    @Test
    void rejectsTheLlmCapabilityAndInvalidIdentifiers() {
        assertThrows(BizException.class, () -> new MediaModelConfig("openai", "chat-1", ChannelCapability.LLM,
                "http://localhost:1/v1", "key", null, Map.of()));
        assertThrows(BizException.class, () -> new MediaModelConfig(" ", "image-1", ChannelCapability.IMAGE,
                "http://localhost:1/v1", "key", null, Map.of()));
        assertThrows(BizException.class, () -> new MediaModelConfig("openai", " ", ChannelCapability.IMAGE,
                "http://localhost:1/v1", "key", null, Map.of()));
        assertThrows(BizException.class, () -> new MediaModelConfig("openai", "image-1", null,
                "http://localhost:1/v1", "key", null, Map.of()));
    }

    @Test
    void rejectsABlankCurrencyOrMissingPriceRates() {
        Map<String, BigDecimal> nullRate = new HashMap<>();
        nullRate.put("IMAGE", null);

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new MediaModelConfig("openai", "image-1", ChannelCapability.IMAGE,
                        "http://localhost:1/v1", "key", " ", Map.of())).errorCode());
        assertThrows(BizException.class, () -> new MediaModelConfig("openai", "image-1", ChannelCapability.IMAGE,
                "http://localhost:1/v1", "key", "USD", null));
        assertThrows(BizException.class, () -> new MediaModelConfig("openai", "image-1", ChannelCapability.IMAGE,
                "http://localhost:1/v1", "key", "USD", nullRate));
        assertThrows(BizException.class, () -> new MediaModelConfig("openai", "image-1", ChannelCapability.IMAGE,
                "http://localhost:1/v1", "key", "USD", Map.of(" ", BigDecimal.ONE)));
    }
}
