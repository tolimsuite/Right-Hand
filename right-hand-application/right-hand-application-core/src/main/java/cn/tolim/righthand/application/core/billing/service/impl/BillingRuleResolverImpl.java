package cn.tolim.righthand.application.core.billing.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.text.CharSequenceUtil;
import cn.tolim.righthand.application.core.billing.enums.BillingMode;
import cn.tolim.righthand.application.core.billing.model.BillingRule;
import cn.tolim.righthand.application.core.billing.model.BillingSku;
import cn.tolim.righthand.application.core.billing.service.BillingRuleResolver;
import cn.tolim.righthand.application.core.billing.util.SkuMatchUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class BillingRuleResolverImpl implements BillingRuleResolver {

    private final ObjectMapper objectMapper;

    @Override
    public BillingRule parseRule(AiModelConfigVo modelConfig) {
        if (BillingMode.of(modelConfig.getBillingMode()) == BillingMode.FIXED) {
            return null;
        }
        String json = modelConfig.getBillingRuleJson();
        if (CharSequenceUtil.isBlank(json)) {
            log.warn(Messages.get(
                    "log.application_core.billing.service.impl.billing_rule_resolver_impl.1",
                    modelConfig.getModelCode()));
            return null;
        }
        try {
            BillingRule rule = objectMapper
                    .readerFor(BillingRule.class)
                    .without(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .readValue(json);
            if (CollectionUtil.isEmpty(rule.getSkus())) {
                log.error(Messages.get(
                        "log.application_core.billing.service.impl.billing_rule_resolver_impl.2",
                        modelConfig.getModelCode()));
                return null;
            }
            return rule;
        } catch (JsonProcessingException e) {
            log.error(
                    Messages.get(
                            "log.application_core.billing.service.impl.billing_rule_resolver_impl.3",
                            modelConfig.getModelCode(),
                            CharSequenceUtil.length(json)),
                    e);
            return null;
        }
    }

    @Override
    public BillingSku resolve(BillingRule rule, Map<String, Object> params) {
        if (rule == null || CollectionUtil.isEmpty(rule.getSkus())) {
            return null;
        }
        List<BillingSku> sortedSkus = rule.getSkus().stream()
                .filter(BillingSku::isEnabled)
                .sorted(Comparator.comparingInt(BillingSku::getPriority))
                .collect(Collectors.toList());

        for (BillingSku sku : sortedSkus) {
            if (SkuMatchUtil.isMatch(sku.getMatch(), params)) {
                return sku;
            }
        }
        return null;
    }
}
