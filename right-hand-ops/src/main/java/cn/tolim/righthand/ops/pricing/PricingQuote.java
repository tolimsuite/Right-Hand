package cn.tolim.righthand.ops.pricing;

import cn.tolim.righthand.communal.validation.Validate;

public record PricingQuote(PricingCapability capability, String resolutionTier, String videoMode,
                           int count, int seconds, long inputTokens, long outputTokens) {

    public PricingQuote {
        Validate.notNull(capability, "capability");
        Validate.range(count, "count", 0, Integer.MAX_VALUE);
        Validate.range(seconds, "seconds", 0, Integer.MAX_VALUE);
        Validate.range(inputTokens, "inputTokens", 0, Long.MAX_VALUE);
        Validate.range(outputTokens, "outputTokens", 0, Long.MAX_VALUE);
    }
}
