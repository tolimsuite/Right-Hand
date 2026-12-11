package cn.tolim.righthand.ops.pricing;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.communal.validation.Validate;

import java.util.Locale;

public record PriceRule(PricingCapability capability, PricingMetric metric, String resolutionTier,
                        String videoMode, Money unitPrice) {

    public PriceRule {
        Validate.notNull(capability, "capability");
        Validate.notNull(metric, "metric");
        Validate.notNull(unitPrice, "unitPrice");
        Validate.isTrue(metric.capability() == capability, CommunalErrorCode.INVALID_ARGUMENT, "metric");
        resolutionTier = normalizeTier(resolutionTier);
        videoMode = normalizeMode(videoMode);
        Validate.isTrue(resolutionTier == null || capability == PricingCapability.IMAGE,
                CommunalErrorCode.INVALID_ARGUMENT, "resolutionTier");
        Validate.isTrue(videoMode == null || capability == PricingCapability.VIDEO,
                CommunalErrorCode.INVALID_ARGUMENT, "videoMode");
        Validate.isTrue(!unitPrice.isNegative(), CommunalErrorCode.INVALID_ARGUMENT, "unitPrice");
    }

    static String normalizeTier(String resolutionTier) {
        return resolutionTier == null || resolutionTier.isBlank()
                ? null
                : resolutionTier.trim().toUpperCase(Locale.ROOT);
    }

    static String normalizeMode(String videoMode) {
        return videoMode == null || videoMode.isBlank()
                ? null
                : videoMode.trim().toLowerCase(Locale.ROOT);
    }
}
