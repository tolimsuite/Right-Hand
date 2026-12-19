package cn.tolim.righthand.application.core.billing.util;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.billing.model.BillingRule;
import cn.tolim.righthand.application.core.billing.model.SettleRule;
import com.fasterxml.jackson.databind.ObjectMapper;

public final class BillingSettlementPolicy {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private BillingSettlementPolicy() {}

    public static boolean isEstimated(String meterType, String billingMode, String billingRuleJson) {
        if ("TOKEN".equalsIgnoreCase(meterType) || "PER_MINUTE".equalsIgnoreCase(meterType)) {
            return true;
        }
        if (!"PER_SECOND".equalsIgnoreCase(meterType) || "FIXED".equalsIgnoreCase(billingMode)) {
            return false;
        }
        SettleRule settleRule = parseSettleRule(billingRuleJson);
        if (settleRule == null) {
            return true;
        }
        boolean providerUsage = "PROVIDER_USAGE".equalsIgnoreCase(settleRule.getUsageSource());
        boolean refundOnly = "REFUND_ONLY".equalsIgnoreCase(settleRule.getSettleMode());
        return providerUsage || refundOnly || settleRule.isAllowRefund();
    }

    private static SettleRule parseSettleRule(String billingRuleJson) {
        if (StrUtil.isBlank(billingRuleJson)) {
            return null;
        }
        try {
            BillingRule rule = OBJECT_MAPPER.readValue(billingRuleJson, BillingRule.class);
            return rule == null ? null : rule.getSettleRule();
        } catch (Exception ignored) {
            return null;
        }
    }
}
