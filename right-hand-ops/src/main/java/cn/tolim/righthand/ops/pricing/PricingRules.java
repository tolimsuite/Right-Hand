package cn.tolim.righthand.ops.pricing;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public record PricingRules(List<PriceRule> rules) {

    public PricingRules {
        Validate.notNull(rules, "rules");
        for (PriceRule rule : rules) {
            Validate.notNull(rule, "rule");
        }
        rules = List.copyOf(rules);
        Validate.isTrue(!rules.isEmpty(), CommunalErrorCode.INVALID_ARGUMENT, "rules");
        Set<String> keys = new HashSet<>();
        for (PriceRule rule : rules) {
            Validate.isTrue(rule.unitPrice().currency().equals(rules.get(0).unitPrice().currency()),
                    CommunalErrorCode.INVALID_ARGUMENT, "currency");
            if (!keys.add(key(rule))) {
                throw new BizException(CommunalErrorCode.INVALID_ARGUMENT,
                        rule.capability().code(), rule.metric().name());
            }
        }
    }

    private static String key(PriceRule rule) {
        return rule.capability() + "|" + rule.metric() + "|" + rule.resolutionTier() + "|" + rule.videoMode();
    }
}
