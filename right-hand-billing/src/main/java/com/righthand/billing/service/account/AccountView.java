package com.righthand.billing.service.account;

import java.math.BigDecimal;

public record AccountView(long userId, BigDecimal availableBalance, BigDecimal frozenBalance) {
}
