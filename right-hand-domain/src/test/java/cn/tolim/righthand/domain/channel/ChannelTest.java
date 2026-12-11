package cn.tolim.righthand.domain.channel;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.communal.money.TokenAmount;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChannelTest {

    private static final ChannelModel IMAGE_MODEL = new ChannelModel("gpt-image-1", ChannelCapability.IMAGE);

    @Test
    void buildsChannelWithUniqueModels() {
        Channel channel = new Channel(Id.generate(), "openai", true, List.of(IMAGE_MODEL));
        assertEquals("openai", channel.name());
        assertTrue(channel.enabled());
        assertEquals(List.of(IMAGE_MODEL), channel.models());
        assertEquals(IMAGE_MODEL, new ChannelModel("gpt-image-1", ChannelCapability.IMAGE));
        assertEquals(IMAGE_MODEL.hashCode(), new ChannelModel("gpt-image-1", ChannelCapability.IMAGE).hashCode());
        assertFalse(IMAGE_MODEL.toString().isBlank());
    }

    @Test
    void rejectsInvalidChannelDefinitions() {
        assertThrows(BizException.class, () -> new Channel(Id.generate(), " ", true, List.of(IMAGE_MODEL)));
        assertThrows(BizException.class, () -> new Channel(Id.generate(), "openai", true, List.of()));
        assertThrows(BizException.class, () -> new Channel(Id.generate(), "openai", true,
                List.of(IMAGE_MODEL, new ChannelModel("gpt-image-1", ChannelCapability.VIDEO))));
        assertThrows(BizException.class, () -> new ChannelModel(" ", ChannelCapability.IMAGE));
    }

    @Test
    void requestsSupportPreferredModels() {
        assertEquals("hello", ChannelRequest.of("hello").prompt());
        assertNull(ChannelRequest.of("hello").modelId());
        assertEquals("gpt-image-1", ChannelRequest.of("gpt-image-1", "draw").modelId());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class,
                        () -> new ChannelRequest(" ", "draw", Map.of())).errorCode());
        assertThrows(BizException.class, () -> new ChannelRequest(null, " ", Map.of()));
    }

    @Test
    void responsesRequireTextArtifactsOrVectors() {
        GenerationArtifact artifact = new GenerationArtifact("file:///out.png", "image/png", Map.of("width", 512));
        ChannelResponse media = new ChannelResponse(null, List.of(artifact), List.of(), null,
                ChannelUsage.empty(), Map.of());
        assertEquals(List.of(artifact), media.artifacts());
        assertEquals(artifact, new GenerationArtifact("file:///out.png", "image/png", Map.of("width", 512)));
        assertEquals(artifact.hashCode(),
                new GenerationArtifact("file:///out.png", "image/png", Map.of("width", 512)).hashCode());

        ChannelResponse vectors = new ChannelResponse(null, List.of(),
                List.of(new TextVector("hello", List.of(0.1, 0.2))), null, ChannelUsage.empty(), Map.of());
        assertEquals(1, vectors.vectors().size());

        ChannelResponse text = ChannelResponse.ofText("ok");
        assertEquals("ok", text.output());
        assertTrue(text.vectors().isEmpty());
        assertEquals(ChannelUsage.empty(), text.usage());

        assertThrows(BizException.class,
                () -> new ChannelResponse(null, List.of(), List.of(), null, ChannelUsage.empty(), Map.of()));
        assertThrows(BizException.class, () -> new GenerationArtifact(" ", "image/png", Map.of()));
    }

    @Test
    void vectorAndUsageValueSemantics() {
        TextVector vector = new TextVector("hello", List.of(0.1, 0.2));
        assertEquals(vector, new TextVector("hello", List.of(0.1, 0.2)));
        assertEquals(vector.hashCode(), new TextVector("hello", List.of(0.1, 0.2)).hashCode());
        assertFalse(vector.toString().isBlank());
        assertThrows(BizException.class, () -> new TextVector(" ", List.of(0.1)));
        assertThrows(BizException.class, () -> new TextVector("hello", List.of()));

        ChannelUsage usage = new ChannelUsage(TokenAmount.of(10), TokenAmount.of(5));
        assertEquals(usage, new ChannelUsage(TokenAmount.of(10), TokenAmount.of(5)));
        assertEquals(usage.hashCode(), new ChannelUsage(TokenAmount.of(10), TokenAmount.of(5)).hashCode());
        assertEquals(TokenAmount.zero(), ChannelUsage.empty().inputTokens());
        assertThrows(BizException.class, () -> new ChannelUsage(null, TokenAmount.zero()));
    }

    @Test
    void costsCarryBaselineActualAndSavings() {
        ChannelCost cost = new ChannelCost(Money.of("1.00", "CNY"), Money.of("0.60", "CNY"));
        assertEquals(Money.of("0.40", "CNY"), cost.savings());
        assertEquals(cost, new ChannelCost(Money.of("1.00", "CNY"), Money.of("0.60", "CNY")));
        assertEquals(cost.hashCode(), new ChannelCost(Money.of("1.00", "CNY"), Money.of("0.60", "CNY")).hashCode());
        assertFalse(cost.toString().isBlank());
        assertEquals(CommunalErrorCode.CURRENCY_MISMATCH,
                assertThrows(BizException.class,
                        () -> new ChannelCost(Money.of("1.00", "CNY"), Money.of("1.00", "USD"))).errorCode());
    }
}
