package cn.tolim.righthand.application.core.billing.service.impl;

import cn.hutool.core.text.CharSequenceUtil;
import cn.tolim.righthand.application.core.billing.enums.BillingConstants;
import cn.tolim.righthand.application.core.billing.service.BillingPriceMultiplierService;
import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.support.i18n.Messages;
import java.math.BigDecimal;
import java.util.concurrent.atomic.AtomicLong;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class BillingPriceMultiplierServiceImpl implements BillingPriceMultiplierService {

    private static final BigDecimal MAX_MULTIPLIER = new BigDecimal("100000");

    private final IRightHandConfigService rightHandConfigService;

    private volatile BigDecimal cachedGlobalMultiplier = BillingConstants.DEFAULT_MODEL_PRICE_MULTIPLIER;
    private final AtomicLong globalMultiplierCacheTime = new AtomicLong(0);

    @Override
    public BigDecimal getGlobalMultiplier() {
        long now = System.currentTimeMillis();
        if (now - globalMultiplierCacheTime.get() < BillingConstants.MODEL_PRICE_MULTIPLIER_CACHE_TTL_MS) {
            return cachedGlobalMultiplier;
        }
        BigDecimal multiplier = BillingConstants.DEFAULT_MODEL_PRICE_MULTIPLIER;
        try {
            String raw = rightHandConfigService.getConfigValue(
                    BillingConstants.MODEL_PRICE_MULTIPLIER_CATEGORY, BillingConstants.MODEL_PRICE_MULTIPLIER_KEY);
            if (CharSequenceUtil.isNotBlank(raw)) {
                BigDecimal parsed = new BigDecimal(raw.trim());
                if (parsed.compareTo(BigDecimal.ZERO) > 0) {
                    multiplier = parsed.min(MAX_MULTIPLIER);
                }
            }
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.billing.service.impl.billing_price_multiplier_service_impl.1",
                    e.getMessage()));
        }
        cachedGlobalMultiplier = multiplier;
        globalMultiplierCacheTime.set(now);
        return multiplier;
    }

    @Override
    public BigDecimal resolveModelMultiplier(BigDecimal modelMultiplier) {
        if (modelMultiplier != null && modelMultiplier.compareTo(BigDecimal.ZERO) > 0) {
            return modelMultiplier.min(MAX_MULTIPLIER);
        }
        return BigDecimal.ONE;
    }

    @Override
    public BigDecimal apply(BigDecimal rawPrice, BigDecimal modelMultiplier) {
        if (rawPrice == null) {
            return BigDecimal.ZERO;
        }
        return rawPrice.multiply(getGlobalMultiplier()).multiply(resolveModelMultiplier(modelMultiplier));
    }
}
