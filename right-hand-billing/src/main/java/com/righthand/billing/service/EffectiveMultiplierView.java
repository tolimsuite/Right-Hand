package com.righthand.billing.service;

import java.math.BigDecimal;

public record EffectiveMultiplierView(
        BigDecimal multiplier, Long ruleId, String scopeType, String scopeValue) {
}
