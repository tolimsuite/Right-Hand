package cn.tolim.righthand.ops.pricing;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.channel.ChannelResponse;
import cn.tolim.righthand.domain.channel.GenerationArtifact;

import java.math.BigDecimal;
import java.util.Optional;

public final class PricingEngine {

    private static final BigDecimal TOKENS_PER_PRICE_UNIT = BigDecimal.valueOf(1000);
    private static final String IMAGE_COUNT = "imageCount";
    private static final String DURATION_MILLIS = "durationMillis";
    private static final String RESOLUTION_TIER = "resolutionTier";

    private final PricingRules rules;

    public PricingEngine(PricingRules rules) {
        this.rules = Validate.notNull(rules, "rules");
    }

    public Money quote(PricingQuote quote) {
        Validate.notNull(quote, "quote");
        return switch (quote.capability()) {
            case IMAGE -> quoteImage(quote.resolutionTier(), quote.count());
            case VIDEO -> quoteVideo(quote.videoMode(), quote.seconds());
            case LLM -> quoteLlm(quote.inputTokens(), quote.outputTokens());
        };
    }

    public Money quoteImage(String resolutionTier, int count) {
        Validate.range(count, "count", 0, Integer.MAX_VALUE);
        PriceRule rule = requireRule(PricingCapability.IMAGE, PricingMetric.IMAGE_GENERATION, resolutionTier, null);
        return total(rule.unitPrice(), count);
    }

    public Money quoteVideo(String videoMode, int seconds) {
        Validate.range(seconds, "seconds", 0, Integer.MAX_VALUE);
        PriceRule rule = requireRule(PricingCapability.VIDEO, PricingMetric.VIDEO_SECOND, null, videoMode);
        return total(rule.unitPrice(), seconds);
    }

    public Money quoteLlm(long inputTokens, long outputTokens) {
        Validate.range(inputTokens, "inputTokens", 0, Long.MAX_VALUE);
        Validate.range(outputTokens, "outputTokens", 0, Long.MAX_VALUE);
        PriceRule inputRule = requireRule(PricingCapability.LLM, PricingMetric.LLM_1K_INPUT, null, null);
        PriceRule outputRule = requireRule(PricingCapability.LLM, PricingMetric.LLM_1K_OUTPUT, null, null);
        return perThousand(inputRule.unitPrice(), inputTokens)
                .plus(perThousand(outputRule.unitPrice(), outputTokens));
    }

    public Money mediaCost(ChannelResponse response, String resolutionTier, String videoMode) {
        Validate.notNull(response, "response");
        long durationMillis = durationMillis(response);
        if (durationMillis > 0) {
            long seconds = Math.ceilDiv(durationMillis, 1000L);
            return quoteVideo(videoMode, (int) Validate.range(seconds, "durationMillis", 0, Integer.MAX_VALUE));
        }
        int imageCount = imageCount(response);
        if (imageCount > 0) {
            return quoteImage(resolutionTier == null ? declaredTier(response) : resolutionTier, imageCount);
        }
        if (response.cost() != null) {
            return response.cost().actual();
        }
        throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, "mediaUsage");
    }

    private PriceRule requireRule(PricingCapability capability, PricingMetric metric, String resolutionTier,
                                  String videoMode) {
        String tier = PriceRule.normalizeTier(resolutionTier);
        String mode = PriceRule.normalizeMode(videoMode);
        PriceRule selected = null;
        for (PriceRule rule : rules.rules()) {
            if (rule.capability() != capability || rule.metric() != metric) {
                continue;
            }
            if (rule.resolutionTier() != null && !rule.resolutionTier().equals(tier)) {
                continue;
            }
            if (rule.videoMode() != null && !rule.videoMode().equals(mode)) {
                continue;
            }
            if (selected == null || specificity(rule) > specificity(selected)) {
                selected = rule;
            }
        }
        if (selected == null) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, capability.code(), metric.name());
        }
        return selected;
    }

    private static int specificity(PriceRule rule) {
        return (rule.resolutionTier() == null ? 0 : 1) + (rule.videoMode() == null ? 0 : 1);
    }

    private static Money total(Money unitPrice, long quantity) {
        return Money.of(unitPrice.amount().multiply(BigDecimal.valueOf(quantity)), unitPrice.currency());
    }

    private static Money perThousand(Money unitPrice, long tokens) {
        BigDecimal amount = unitPrice.amount()
                .multiply(BigDecimal.valueOf(tokens))
                .divide(TOKENS_PER_PRICE_UNIT, Money.SCALE, Money.ROUNDING);
        return Money.of(amount, unitPrice.currency());
    }

    private static long durationMillis(ChannelResponse response) {
        Optional<Long> declared = longValue(response.metadata().get(DURATION_MILLIS), DURATION_MILLIS);
        if (declared.isPresent()) {
            return declared.get();
        }
        long artifactTotal = 0;
        for (GenerationArtifact artifact : response.artifacts()) {
            artifactTotal += longValue(artifact.metadata().get(DURATION_MILLIS), DURATION_MILLIS).orElse(0L);
        }
        return artifactTotal;
    }

    private static int imageCount(ChannelResponse response) {
        Optional<Long> declared = longValue(response.metadata().get(IMAGE_COUNT), IMAGE_COUNT);
        if (declared.isPresent()) {
            return (int) Validate.range(declared.get(), IMAGE_COUNT, 0, Integer.MAX_VALUE);
        }
        int artifacts = 0;
        for (GenerationArtifact artifact : response.artifacts()) {
            if (artifact.mediaType().startsWith("image/")) {
                artifacts++;
            }
        }
        return artifacts;
    }

    private static String declaredTier(ChannelResponse response) {
        Object tier = response.metadata().get(RESOLUTION_TIER);
        return tier == null ? null : tier.toString();
    }

    private static Optional<Long> longValue(Object raw, String name) {
        if (raw instanceof Number number) {
            return Optional.of(number.longValue());
        }
        if (raw instanceof String text && !text.isBlank()) {
            try {
                return Optional.of(Long.parseLong(text.trim()));
            } catch (NumberFormatException exception) {
                throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, name);
            }
        }
        return Optional.empty();
    }
}
