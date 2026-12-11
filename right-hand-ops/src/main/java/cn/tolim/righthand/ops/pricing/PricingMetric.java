package cn.tolim.righthand.ops.pricing;

public enum PricingMetric {

    IMAGE_GENERATION(PricingCapability.IMAGE),
    VIDEO_SECOND(PricingCapability.VIDEO),
    LLM_1K_INPUT(PricingCapability.LLM),
    LLM_1K_OUTPUT(PricingCapability.LLM);

    private final PricingCapability capability;

    PricingMetric(PricingCapability capability) {
        this.capability = capability;
    }

    public PricingCapability capability() {
        return capability;
    }
}
