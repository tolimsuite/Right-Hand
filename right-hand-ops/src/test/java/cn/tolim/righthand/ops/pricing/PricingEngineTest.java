package cn.tolim.righthand.ops.pricing;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.domain.channel.ChannelCost;
import cn.tolim.righthand.domain.channel.ChannelResponse;
import cn.tolim.righthand.domain.channel.ChannelUsage;
import cn.tolim.righthand.domain.channel.GenerationArtifact;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PricingEngineTest {

    private final PricingRules rules = new PricingRules(List.of(
            imageRule(null, "0.10"),
            imageRule("2K", "0.40"),
            videoRule(null, "0.25"),
            videoRule("PRO", "0.75"),
            new PriceRule(PricingCapability.LLM, PricingMetric.LLM_1K_INPUT, null, null,
                    Money.of("0.03", "USD")),
            new PriceRule(PricingCapability.LLM, PricingMetric.LLM_1K_OUTPUT, null, null,
                    Money.of("0.06", "USD"))));
    private final PricingEngine engine = new PricingEngine(rules);

    @Test
    void imageQuoteMultipliesTheTierPriceByTheCount() {
        assertEquals(Money.of("1.20", "USD"), engine.quoteImage("2K", 3));
    }

    @Test
    void imageQuoteFallsBackToTheUntieredRule() {
        assertEquals(Money.of("0.20", "USD"), engine.quoteImage("4K", 2));
        assertEquals(Money.of("0.10", "USD"), engine.quoteImage(null, 1));
    }

    @Test
    void imageQuoteNormalizesTheTierCode() {
        assertEquals(Money.of("0.40", "USD"), engine.quoteImage(" 2k ", 1));
    }

    @Test
    void videoQuoteSelectsTheModeRule() {
        assertEquals(Money.of("2.50", "USD"), engine.quoteVideo(null, 10));
        assertEquals(Money.of("2.50", "USD"), engine.quoteVideo("standard", 10));
        assertEquals(Money.of("7.50", "USD"), engine.quoteVideo("pro", 10));
        assertEquals(Money.of("3.00", "USD"), engine.quoteVideo("PRO", 4));
    }

    @Test
    void llmQuotePricesInputAndOutputPerThousandTokens() {
        assertEquals(Money.of("0.09", "USD"), engine.quoteLlm(1000, 1000));
        assertEquals(Money.of("0.03", "USD"), engine.quoteLlm(1000, 0));
    }

    @Test
    void llmQuoteRoundsEachSideToTheMoneyScale() {
        assertEquals(Money.of("0.02", "USD"), engine.quoteLlm(500, 0));
        assertEquals(Money.of("0.04", "USD"), engine.quoteLlm(500, 400));
    }

    @Test
    void zeroUsageQuotesZero() {
        assertEquals(Money.of("0.00", "USD"), engine.quoteImage("2K", 0));
        assertEquals(Money.of("0.00", "USD"), engine.quoteVideo("pro", 0));
        assertEquals(Money.of("0.00", "USD"), engine.quoteLlm(0, 0));
    }

    @Test
    void quoteDispatchesOnTheCapability() {
        assertEquals(Money.of("0.20", "USD"),
                engine.quote(new PricingQuote(PricingCapability.IMAGE, null, null, 2, 0, 0, 0)));
        assertEquals(Money.of("0.25", "USD"),
                engine.quote(new PricingQuote(PricingCapability.VIDEO, null, null, 0, 1, 0, 0)));
        assertEquals(Money.of("0.03", "USD"),
                engine.quote(new PricingQuote(PricingCapability.LLM, null, null, 0, 0, 1000, 0)));
    }

    @Test
    void rejectsAMissingImageRule() {
        PricingEngine videoOnly = new PricingEngine(new PricingRules(List.of(videoRule(null, "0.25"))));

        BizException exception = assertThrows(BizException.class, () -> videoOnly.quoteImage("1K", 1));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
        assertEquals(List.of("image", "IMAGE_GENERATION"), exception.arguments());
    }

    @Test
    void rejectsAMissingLlmOutputRule() {
        PricingEngine inputOnly = new PricingEngine(new PricingRules(List.of(
                new PriceRule(PricingCapability.LLM, PricingMetric.LLM_1K_INPUT, null, null,
                        Money.of("0.03", "USD")))));

        BizException exception = assertThrows(BizException.class, () -> inputOnly.quoteLlm(1000, 1000));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
        assertEquals(List.of("llm", "LLM_1K_OUTPUT"), exception.arguments());
    }

    @Test
    void rejectsNegativeUsage() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> engine.quoteImage(null, -1)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> engine.quoteVideo(null, -1)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> engine.quoteLlm(-1, 0)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> engine.quoteLlm(0, -1)).errorCode());
    }

    @Test
    void rejectsANullRuleSet() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new PricingEngine(null)).errorCode());
    }

    @Test
    void mediaCostPricesVideoArtifactsByWholeSeconds() {
        ChannelResponse response = mediaResponse(List.of(
                artifact("video/mp4", Map.of("durationMillis", 2500L))), null, Map.of());

        assertEquals(Money.of("0.75", "USD"), engine.mediaCost(response, null, null));
        assertEquals(Money.of("2.25", "USD"), engine.mediaCost(response, null, "pro"));
    }

    @Test
    void mediaCostPricesImagesByTheArtifactCount() {
        ChannelResponse response = mediaResponse(List.of(
                artifact("image/png", Map.of()), artifact("image/png", Map.of())), null, Map.of());

        assertEquals(Money.of("0.20", "USD"), engine.mediaCost(response, null, null));
        assertEquals(Money.of("0.80", "USD"), engine.mediaCost(response, "2K", null));
    }

    @Test
    void mediaCostUsesTheDeclaredCountAndTier() {
        ChannelResponse response = mediaResponse(List.of(artifact("image/png", Map.of())), null,
                Map.of("imageCount", 3, "resolutionTier", "2K"));

        assertEquals(Money.of("1.20", "USD"), engine.mediaCost(response, null, null));
        assertEquals(Money.of("0.30", "USD"), engine.mediaCost(response, "1K", null));
    }

    @Test
    void mediaCostPrefersTheUsageQuoteOverTheReportedCost() {
        ChannelResponse response = mediaResponse(List.of(artifact("image/png", Map.of())),
                new ChannelCost(Money.of("1.00", "USD"), Money.of("0.90", "USD")), Map.of());

        assertEquals(Money.of("0.10", "USD"), engine.mediaCost(response, null, null));
    }

    @Test
    void mediaCostFallsBackToTheReportedActualCost() {
        ChannelResponse response = mediaResponse(List.of(),
                new ChannelCost(Money.of("1.00", "USD"), Money.of("0.90", "USD")), Map.of());

        assertEquals(Money.of("0.90", "USD"), engine.mediaCost(response, null, null));
    }

    @Test
    void mediaCostRejectsAResponseWithoutUsageOrCost() {
        ChannelResponse response = mediaResponse(List.of(), null, Map.of());

        BizException exception = assertThrows(BizException.class, () -> engine.mediaCost(response, null, null));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
        assertEquals(List.of("mediaUsage"), exception.arguments());
    }

    @Test
    void mediaCostRejectsANonNumericDuration() {
        ChannelResponse response = mediaResponse(List.of(), null, Map.of("durationMillis", "soon"));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> engine.mediaCost(response, null, null)).errorCode());
    }

    private static PriceRule imageRule(String resolutionTier, String unitPrice) {
        return new PriceRule(PricingCapability.IMAGE, PricingMetric.IMAGE_GENERATION, resolutionTier, null,
                Money.of(unitPrice, "USD"));
    }

    private static PriceRule videoRule(String videoMode, String unitPrice) {
        return new PriceRule(PricingCapability.VIDEO, PricingMetric.VIDEO_SECOND, null, videoMode,
                Money.of(unitPrice, "USD"));
    }

    private static GenerationArtifact artifact(String mediaType, Map<String, Object> metadata) {
        return new GenerationArtifact("s3://assets/artifact", mediaType, metadata);
    }

    private static ChannelResponse mediaResponse(List<GenerationArtifact> artifacts, ChannelCost cost,
                                                 Map<String, Object> metadata) {
        return new ChannelResponse(artifacts.isEmpty() ? "" : null, artifacts, List.of(), cost,
                ChannelUsage.empty(), metadata);
    }
}
