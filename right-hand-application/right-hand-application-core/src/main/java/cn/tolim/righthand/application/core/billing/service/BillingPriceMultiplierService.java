package cn.tolim.righthand.application.core.billing.service;

import java.math.BigDecimal;

public interface BillingPriceMultiplierService {

    BigDecimal getGlobalMultiplier();

    BigDecimal resolveModelMultiplier(BigDecimal modelMultiplier);

    BigDecimal apply(BigDecimal rawPrice, BigDecimal modelMultiplier);
}
