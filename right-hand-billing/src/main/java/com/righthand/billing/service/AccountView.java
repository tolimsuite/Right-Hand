package com.righthand.billing.service;

import java.math.BigDecimal;

public record AccountView(long userId, BigDecimal availableBalance, BigDecimal frozenBalance) {
}
