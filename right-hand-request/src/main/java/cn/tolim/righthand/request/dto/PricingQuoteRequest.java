package cn.tolim.righthand.request.dto;

import cn.tolim.righthand.ops.pricing.PricingCapability;
import cn.tolim.righthand.ops.pricing.PricingQuote;
import jakarta.validation.constraints.NotBlank;

public record PricingQuoteRequest(@NotBlank String capability, String resolutionTier, String videoMode,
                                  Integer count, Integer seconds, Long inputTokens, Long outputTokens) {

    public PricingQuote toQuote() {
        return new PricingQuote(PricingCapability.fromCode(capability), resolutionTier, videoMode,
                count == null ? 1 : count, seconds == null ? 1 : seconds,
                inputTokens == null ? 0 : inputTokens, outputTokens == null ? 0 : outputTokens);
    }
}
