package cn.tolim.righthand.application.core.billing.estimate;

import cn.hutool.core.text.CharSequenceUtil;
import cn.tolim.righthand.application.core.billing.dto.BillingInput;
import cn.tolim.righthand.application.core.billing.enums.MeterType;
import cn.tolim.righthand.application.core.billing.model.BillingRule;
import cn.tolim.righthand.application.core.billing.model.BillingSku;
import cn.tolim.righthand.application.core.billing.service.BillingRuleResolver;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.EnumMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class BillingEstimateResolver {

    private final BillingRuleResolver billingRuleResolver;
    private final Map<MeterType, BillingEstimateStrategy> strategies;

    public BillingEstimateResolver(
            BillingRuleResolver billingRuleResolver,
            TokenBillingEstimateStrategy tokenStrategy,
            PerImageBillingEstimateStrategy perImageStrategy,
            PerSecondBillingEstimateStrategy perSecondStrategy,
            SkuPackageBillingEstimateStrategy skuPackageStrategy) {
        this.billingRuleResolver = billingRuleResolver;
        this.strategies = new EnumMap<>(MeterType.class);
        this.strategies.put(MeterType.TOKEN, tokenStrategy);
        this.strategies.put(MeterType.PER_IMAGE, perImageStrategy);
        this.strategies.put(MeterType.PER_SECOND, perSecondStrategy);
        this.strategies.put(MeterType.PER_CREDIT, perSecondStrategy);
        this.strategies.put(MeterType.SKU_PACKAGE, skuPackageStrategy);
    }

    public void enrichEstimate(BillingInput billingInput, AiModelConfigVo modelConfig) {
        if (billingInput == null || modelConfig == null) {
            return;
        }
        MeterType meterType = resolveMeterType(modelConfig, billingInput);
        BillingEstimateStrategy strategy = strategies.get(meterType);
        if (strategy != null) {
            log.info(Messages.get(
                    "log.application_core.billing.estimate.billing_estimate_resolver.1",
                    modelConfig.getModelCode(),
                    meterType,
                    strategy.getClass().getSimpleName()));
            strategy.enrichEstimate(billingInput, modelConfig);
        }
    }

    private MeterType resolveMeterType(AiModelConfigVo modelConfig, BillingInput billingInput) {
        String modelCode = modelConfig.getModelCode();
        if (CharSequenceUtil.isNotBlank(modelConfig.getBillingRuleJson())) {
            try {
                BillingRule rule = billingRuleResolver.parseRule(modelConfig);
                BillingSku matchedSku = rule == null || billingInput == null
                        ? null
                        : billingRuleResolver.resolve(rule, billingInput.getParams());
                if (matchedSku != null && CharSequenceUtil.isNotBlank(matchedSku.getMeterType())) {
                    MeterType skuMeterType = MeterType.of(matchedSku.getMeterType());
                    if (skuMeterType != null) {
                        return skuMeterType;
                    }
                    log.error(Messages.get(
                            "log.application_core.billing.estimate.billing_estimate_resolver.2",
                            modelCode,
                            matchedSku.getSkuCode(),
                            matchedSku.getMeterType()));
                }
                if (matchedSku == null && hasEnabledTokenSku(rule)) {
                    return MeterType.TOKEN;
                }
                if (rule != null && CharSequenceUtil.isNotBlank(rule.getMeterType())) {
                    MeterType mt = MeterType.of(rule.getMeterType());
                    if (mt != null) {
                        return mt;
                    }
                }
            } catch (Exception e) {
                log.warn(Messages.get("log.application_core.billing.estimate.billing_estimate_resolver.3", modelCode));
            }
        }

        String modelType = modelConfig.getModelType();
        if ("TEXT".equalsIgnoreCase(modelType)) {
            log.warn(Messages.get("log.application_core.billing.estimate.billing_estimate_resolver.4", modelCode));
            return MeterType.TOKEN;
        } else if ("IMAGE".equalsIgnoreCase(modelType)) {
            if (isKnownTokenImageModel(modelCode)) {
                log.warn(Messages.get("log.application_core.billing.estimate.billing_estimate_resolver.5", modelCode));
                return MeterType.TOKEN;
            }
            log.warn(Messages.get("log.application_core.billing.estimate.billing_estimate_resolver.6", modelCode));
            return MeterType.PER_IMAGE;
        } else if ("VIDEO".equalsIgnoreCase(modelType)) {
            log.warn(Messages.get("log.application_core.billing.estimate.billing_estimate_resolver.7", modelCode));
            return MeterType.SKU_PACKAGE;
        }
        log.warn(Messages.get(
                "log.application_core.billing.estimate.billing_estimate_resolver.8", modelCode, modelType));
        return MeterType.SKU_PACKAGE;
    }

    private boolean hasEnabledTokenSku(BillingRule rule) {
        return rule != null
                && rule.getSkus() != null
                && rule.getSkus().stream()
                        .filter(java.util.Objects::nonNull)
                        .filter(BillingSku::isEnabled)
                        .map(BillingSku::getMeterType)
                        .filter(CharSequenceUtil::isNotBlank)
                        .map(MeterType::of)
                        .anyMatch(MeterType.TOKEN::equals);
    }

    private boolean isKnownTokenImageModel(String modelCode) {
        if (CharSequenceUtil.isBlank(modelCode)) {
            return false;
        }
        String lower = modelCode.toLowerCase();
        if (lower.contains("gemini") && lower.contains("image")) {
            return true;
        }
        if (lower.contains("gpt") && lower.contains("image")) {
            return true;
        }
        return false;
    }
}
