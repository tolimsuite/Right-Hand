package com.righthand.billing.service.pricing;

import java.math.BigDecimal;

public record EffectiveMultiplierView(
        BigDecimal multiplier, Long ruleId, String scopeType, String scopeValue) {
}
