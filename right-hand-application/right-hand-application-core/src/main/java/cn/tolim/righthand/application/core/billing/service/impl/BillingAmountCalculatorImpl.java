package cn.tolim.righthand.application.core.billing.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.billing.dto.BillingCalcResult;
import cn.tolim.righthand.application.core.billing.dto.BillingInput;
import cn.tolim.righthand.application.core.billing.enums.BillingConstants;
import cn.tolim.righthand.application.core.billing.enums.BillingMode;
import cn.tolim.righthand.application.core.billing.enums.MeterType;
import cn.tolim.righthand.application.core.billing.model.BillingRule;
import cn.tolim.righthand.application.core.billing.model.BillingSku;
import cn.tolim.righthand.application.core.billing.model.BillingSnapshot;
import cn.tolim.righthand.application.core.billing.model.InputMediaPricing;
import cn.tolim.righthand.application.core.billing.model.SettleRule;
import cn.tolim.righthand.application.core.billing.service.BillingAmountCalculator;
import cn.tolim.righthand.application.core.billing.service.BillingPriceMultiplierService;
import cn.tolim.righthand.application.core.billing.service.BillingRuleResolver;
import cn.tolim.righthand.application.core.billing.util.BillingRouteDimensions;
import cn.tolim.righthand.application.core.billing.util.BillingSettlementPolicy;
import cn.tolim.righthand.application.core.billing.util.TextTokenEstimator;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.provider.ProviderUsageSupport;
import cn.tolim.righthand.application.core.media.provider.TextOutputLimitResolver;
import cn.tolim.righthand.application.core.platform.service.support.ModelBillingRuleValidator;
import cn.tolim.righthand.support.i18n.Messages;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class BillingAmountCalculatorImpl implements BillingAmountCalculator {

    private static final BigDecimal MILLION = new BigDecimal("1000000");

    private final BillingRuleResolver billingRuleResolver;
    private final BillingPriceMultiplierService billingPriceMultiplierService;

    @Override
    public BillingCalcResult calculatePreHoldAmount(AiModelConfigVo modelConfig, BillingInput billingInput) {
        BillingRouteDimensions.apply(modelConfig, billingInput);
        if (BillingMode.of(modelConfig.getBillingMode()) == BillingMode.FIXED) {
            MeterType meterType = resolveMeterType(modelConfig, null, null);
            log.info(Messages.get(
                    "log.application_core.billing.service.impl.billing_amount_calculator_impl.1",
                    modelConfig.getModelCode(),
                    meterType));
            return applyFreeDecision(modelConfig, calculateFixedPreHold(modelConfig, billingInput, meterType));
        }

        BillingRule rule = billingRuleResolver.parseRule(modelConfig);
        if (rule == null) {
            log.error(Messages.get(
                    "log.application_core.billing.service.impl.billing_amount_calculator_impl.2",
                    modelConfig.getModelCode()));
            return BillingCalcResult.notMatched("计费规则缺失");
        }

        MeterType fallbackMeterType = resolveMeterType(modelConfig, rule, null);
        if (fallbackMeterType == null) {
            log.error(Messages.get(
                    "log.application_core.billing.service.impl.billing_amount_calculator_impl.3",
                    modelConfig.getModelCode(),
                    rule.getMeterType()));
            return BillingCalcResult.notMatched("计费规则无效");
        }
        if (fallbackMeterType == MeterType.TOKEN || hasEnabledTokenSku(rule)) {
            normalizeTextTokenPreHoldParams(modelConfig, billingInput, rule, MeterType.TOKEN);
        }

        BillingSku matchedSku = billingRuleResolver.resolve(rule, billingInput.getParams());
        if (matchedSku == null) {
            log.error(Messages.get(
                    "log.application_core.billing.service.impl.billing_amount_calculator_impl.4",
                    modelConfig.getModelCode(),
                    billingInput.getParams()));
            return BillingCalcResult.notMatched("计费规则缺失");
        }

        MeterType meterType = resolveMeterType(modelConfig, rule, matchedSku);
        if (meterType == null) {
            log.error(Messages.get(
                    "log.application_core.billing.service.impl.billing_amount_calculator_impl.5",
                    modelConfig.getModelCode(),
                    matchedSku.getSkuCode(),
                    matchedSku.getMeterType()));
            return BillingCalcResult.notMatched("计费规则无效");
        }
        if (!hasValidMatchedSkuPrice(matchedSku, meterType)) {
            log.error(Messages.get(
                    "log.application_core.billing.service.impl.billing_amount_calculator_impl.6",
                    modelConfig.getModelCode(),
                    matchedSku.getSkuCode(),
                    meterType));
            return BillingCalcResult.notMatched("计费规则无效");
        }
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_amount_calculator_impl.7",
                modelConfig.getModelCode(),
                matchedSku.getSkuCode(),
                meterType));

        BillingCalcResult result = switch (meterType) {
            case TOKEN -> preHoldToken(modelConfig, matchedSku, rule, billingInput);
            case PER_IMAGE -> preHoldPerImage(modelConfig, matchedSku, rule, billingInput);
            case PER_SECOND -> preHoldPerSecond(modelConfig, matchedSku, rule, billingInput);
            case PER_MINUTE -> BillingCalcResult.notMatched("分钟计价仅接受服务端合成报价");
            case PER_CREDIT -> preHoldPerCredit(modelConfig, matchedSku, rule, billingInput);
            case SKU_PACKAGE -> preHoldSkuPackage(modelConfig, matchedSku, rule, billingInput);
            case PER_CHAR -> preHoldPerChar(modelConfig, matchedSku, rule, billingInput);
        };
        BigDecimal surcharge = matchedSku.getFixedSurcharge();
        if (surcharge != null) {
            if (surcharge.signum() < 0 || (meterType != MeterType.PER_CHAR && meterType != MeterType.SKU_PACKAGE)) {
                return BillingCalcResult.notMatched("附加计费配置无效");
            }
            BillingSnapshot snapshot = result.getSnapshot();
            if (snapshot == null) return BillingCalcResult.notMatched("计费快照缺失");
            snapshot.setFixedSurcharge(surcharge);
            snapshot.setBaseAmount(snapshot.getBaseAmount().add(surcharge));
            BigDecimal amount =
                    result.getAmount().add(surcharge.multiply(resolveFinalMultiplierFromSnapshot(snapshot)));
            result.setAmount(amount);
            snapshot.setPreHoldAmount(amount);
        }
        return applyFreeDecision(modelConfig, result);
    }

    private BillingCalcResult applyFreeDecision(AiModelConfigVo modelConfig, BillingCalcResult result) {
        if (result == null || !result.isMatched()) {
            return result;
        }
        boolean free = Boolean.TRUE.equals(modelConfig.getIsFree());
        BillingSnapshot snapshot = result.getSnapshot();
        if (snapshot != null) {
            snapshot.setIsFree(free);
        }
        if (free) {
            result.setAmount(BigDecimal.ZERO);
            if (snapshot != null) {
                snapshot.setPreHoldAmount(BigDecimal.ZERO);
            }
        }
        return result;
    }

    private MeterType resolveMeterType(AiModelConfigVo modelConfig, BillingRule parsedRule, BillingSku matchedSku) {
        String modelCode = modelConfig.getModelCode();
        if (matchedSku != null && CharSequenceUtil.isNotBlank(matchedSku.getMeterType())) {
            MeterType skuMeterType = MeterType.of(matchedSku.getMeterType());
            if (skuMeterType != null) {
                return skuMeterType;
            }
            log.error(Messages.get(
                    "log.application_core.billing.service.impl.billing_amount_calculator_impl.8",
                    modelCode,
                    matchedSku.getSkuCode(),
                    matchedSku.getMeterType()));
            return null;
        }
        BillingRule rule = parsedRule;
        if (CharSequenceUtil.isNotBlank(modelConfig.getBillingRuleJson())) {
            try {
                if (rule == null) {
                    rule = billingRuleResolver.parseRule(modelConfig);
                }
                if (rule != null && CharSequenceUtil.isNotBlank(rule.getMeterType())) {
                    MeterType mt = MeterType.of(rule.getMeterType());
                    if (mt != null) {
                        return mt;
                    }
                    if (parsedRule != null || BillingMode.of(modelConfig.getBillingMode()) == BillingMode.SKU) {
                        log.error(Messages.get(
                                "log.application_core.billing.service.impl.billing_amount_calculator_impl.9",
                                modelCode,
                                rule.getMeterType()));
                        return null;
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
                        .filter(Objects::nonNull)
                        .filter(BillingSku::isEnabled)
                        .map(BillingSku::getMeterType)
                        .filter(CharSequenceUtil::isNotBlank)
                        .map(MeterType::of)
                        .anyMatch(MeterType.TOKEN::equals);
    }

    private boolean hasValidMatchedSkuPrice(BillingSku sku, MeterType meterType) {
        if (meterType == MeterType.TOKEN
                && Stream.of(
                                sku.getInputPricePerMillion(),
                                sku.getOutputPricePerMillion(),
                                sku.getCachedInputPricePerMillion(),
                                sku.getCacheWritePricePerMillion(),
                                sku.getReasoningPricePerMillion())
                        .anyMatch(value -> value != null && value.signum() < 0)) return false;
        boolean explicitMeterType = CharSequenceUtil.isNotBlank(sku.getMeterType());
        return switch (meterType) {
            case TOKEN -> isNonNegative(sku.getInputPricePerMillion()) && isNonNegative(sku.getOutputPricePerMillion());
            case PER_IMAGE, PER_CREDIT, SKU_PACKAGE -> isNonNegative(sku.getPrice());
            case PER_MINUTE -> false;
            case PER_SECOND ->
                isNonNegative(sku.getPricePerSecond())
                        || (!explicitMeterType
                                && isPositive(sku.getPrice())
                                && safeGetInt(sku.getMatch(), "durationMax", 0) > 0);
            case PER_CHAR -> isNonNegative(sku.getPricePerChar()) || (!explicitMeterType && isPositive(sku.getPrice()));
        };
    }

    private boolean isNonNegative(BigDecimal value) {
        return value != null && value.signum() >= 0;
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

    private BillingCalcResult calculateFixedPreHold(
            AiModelConfigVo modelConfig, BillingInput billingInput, MeterType meterType) {
        BigDecimal unitPrice = modelConfig.getCostCredits() == null ? BigDecimal.ZERO : modelConfig.getCostCredits();
        BigDecimal baseAmount;
        BillingSnapshot snapshot = buildFixedSnapshot(modelConfig, unitPrice);
        snapshot.setMeterType(meterType.name());

        if (meterType == MeterType.PER_IMAGE) {
            int expectedImageCount = Math.max(
                    1,
                    safeGetInt(
                            billingInput.getParams(),
                            "expectedImageCount",
                            safeGetInt(billingInput.getParams(), "imageCount", 1)));
            baseAmount = unitPrice.multiply(BigDecimal.valueOf(expectedImageCount));
            fillImageSnapshot(snapshot, unitPrice, expectedImageCount, billingInput.getParams());
        } else if (meterType == MeterType.PER_SECOND) {
            int duration = safeGetInt(billingInput.getParams(), "duration", 5);
            baseAmount = unitPrice.multiply(BigDecimal.valueOf(duration));
            snapshot.setPricePerSecond(unitPrice);
            snapshot.setExpectedDurationSeconds(duration);
        } else if (meterType == MeterType.PER_CREDIT) {
            BigDecimal credits = positiveProviderCredits(billingInput.getParams(), "estimatedProviderCredits");
            if (credits == null) return BillingCalcResult.notMatched("供应商积分用量缺失或无效");
            baseAmount = unitPrice.multiply(credits);
            snapshot.setUnitPrice(unitPrice);
            snapshot.setUnitPriceType("PER_CREDIT");
        } else {
            baseAmount = unitPrice;
        }
        snapshot.setPreHoldAmount(baseAmount);
        BigDecimal adjusted = applyMultipliersAndSnapshot(modelConfig, baseAmount, snapshot);
        logUnifiedPreHoldFormula(modelConfig, snapshot, meterType, baseAmount, adjusted);
        return BillingCalcResult.fixed(adjusted, snapshot);
    }

    private BillingCalcResult preHoldToken(
            AiModelConfigVo modelConfig, BillingSku matchedSku, BillingRule rule, BillingInput billingInput) {
        BigDecimal baseAmount = calcPreHoldForTokenPricing(matchedSku, rule.getSettleRule(), billingInput.getParams());
        BillingSnapshot snapshot =
                buildTokenPricingSnapshot(modelConfig, matchedSku, rule, billingInput.getParams(), baseAmount);
        snapshot.setMeterType(MeterType.TOKEN.name());
        int searchLimit = safeGetInt(billingInput.getParams(), "openAiWebSearchLimit", 0);
        if (searchLimit > 0) {
            BigDecimal searchPrice = rule.getOpenAiWebSearchPricePerCall();
            if (searchPrice == null || searchPrice.signum() <= 0) {
                throw new cn.tolim.righthand.support.exception.ServiceException(
                        Messages.get("error.application_core.billing.service.impl.billing_amount_calculator_impl.1"));
            }
            snapshot.setOpenAiWebSearchPricePerCall(searchPrice);
            snapshot.setOpenAiWebSearchLimit(searchLimit);
            baseAmount = baseAmount.add(searchPrice.multiply(BigDecimal.valueOf(searchLimit)));
        }
        baseAmount = addInputMediaCharge(baseAmount, rule, matchedSku, billingInput.getParams(), snapshot, modelConfig);
        snapshot.setPreHoldAmount(baseAmount);
        BigDecimal adjusted = applyMultipliersAndSnapshot(modelConfig, baseAmount, snapshot);
        logUnifiedPreHoldFormula(modelConfig, snapshot, MeterType.TOKEN, baseAmount, adjusted);
        return BillingCalcResult.sku(matchedSku.getSkuCode(), matchedSku.getSkuName(), adjusted, snapshot);
    }

    private BillingCalcResult preHoldPerImage(
            AiModelConfigVo modelConfig, BillingSku matchedSku, BillingRule rule, BillingInput billingInput) {
        BigDecimal unitPrice = matchedSku.getPrice() == null ? BigDecimal.ZERO : matchedSku.getPrice();
        Long pixelsPerUnit = matchedSku.getOutputPixelsPerUnit();
        long outputPixels = 0L;
        long units = 0L;
        if (pixelsPerUnit != null) {
            outputPixels = safeGetLong(billingInput.getParams(), "outputPixels", 0L);
            if (pixelsPerUnit <= 0 || outputPixels <= 0 || outputPixels == Long.MAX_VALUE) {
                return BillingCalcResult.notMatched("输出尺寸缺失或计费规则无效");
            }
            units = (outputPixels - 1) / pixelsPerUnit + 1;
            unitPrice = unitPrice.multiply(BigDecimal.valueOf(units));
        }
        int expectedImageCount = Math.max(
                1,
                safeGetInt(
                        billingInput.getParams(),
                        "expectedImageCount",
                        safeGetInt(billingInput.getParams(), "imageCount", 1)));
        BigDecimal baseAmount = unitPrice.multiply(BigDecimal.valueOf(expectedImageCount));
        BillingSnapshot snapshot = buildSkuSnapshot(modelConfig, matchedSku, rule, billingInput.getParams());
        snapshot.setMeterType(MeterType.PER_IMAGE.name());
        fillImageSnapshot(snapshot, unitPrice, expectedImageCount, billingInput.getParams());
        if (pixelsPerUnit != null) {
            snapshot.setOutputPixels(outputPixels);
            snapshot.setOutputPixelsPerUnit(pixelsPerUnit);
            snapshot.setOutputBillingUnits(units);
        }
        baseAmount = addInputMediaCharge(baseAmount, rule, matchedSku, billingInput.getParams(), snapshot, modelConfig);
        snapshot.setPreHoldAmount(baseAmount);
        BigDecimal adjusted = applyMultipliersAndSnapshot(modelConfig, baseAmount, snapshot);
        logUnifiedPreHoldFormula(modelConfig, snapshot, MeterType.PER_IMAGE, baseAmount, adjusted);
        return BillingCalcResult.sku(matchedSku.getSkuCode(), matchedSku.getSkuName(), adjusted, snapshot);
    }

    private BillingCalcResult preHoldPerSecond(
            AiModelConfigVo modelConfig, BillingSku matchedSku, BillingRule rule, BillingInput billingInput) {
        int duration = safeGetInt(billingInput.getParams(), "duration", 5);
        BigDecimal pps = resolvePerSecondPrice(matchedSku);
        BigDecimal baseAmount = pps.multiply(BigDecimal.valueOf(duration));
        BillingSnapshot snapshot = buildSkuSnapshot(modelConfig, matchedSku, rule, billingInput.getParams());
        snapshot.setMeterType(MeterType.PER_SECOND.name());
        snapshot.setPricePerSecond(pps);
        snapshot.setExpectedDurationSeconds(duration);
        baseAmount = addInputMediaCharge(baseAmount, rule, matchedSku, billingInput.getParams(), snapshot, modelConfig);
        baseAmount =
                baseAmount.add(cn.tolim.righthand.application.core.billing.util.CompositeVideoUsageCalculator.reserve(
                        matchedSku.getCompositeVideoTokens(), billingInput.getParams(), snapshot));
        snapshot.setPreHoldAmount(baseAmount);
        BigDecimal adjusted = applyMultipliersAndSnapshot(modelConfig, baseAmount, snapshot);
        logUnifiedPreHoldFormula(modelConfig, snapshot, MeterType.PER_SECOND, baseAmount, adjusted);
        return BillingCalcResult.sku(matchedSku.getSkuCode(), matchedSku.getSkuName(), adjusted, snapshot);
    }

    private BillingCalcResult preHoldPerCredit(
            AiModelConfigVo modelConfig, BillingSku matchedSku, BillingRule rule, BillingInput billingInput) {
        BigDecimal credits = positiveProviderCredits(billingInput.getParams(), "estimatedProviderCredits");
        if (credits == null) return BillingCalcResult.notMatched("供应商积分用量缺失或无效");
        BigDecimal baseAmount = matchedSku.getPrice().multiply(credits);
        BillingSnapshot snapshot = buildSkuSnapshot(modelConfig, matchedSku, rule, billingInput.getParams());
        snapshot.setMeterType(MeterType.PER_CREDIT.name());
        snapshot.setUnitPrice(matchedSku.getPrice());
        snapshot.setUnitPriceType("PER_CREDIT");
        snapshot.setPreHoldAmount(baseAmount);
        BigDecimal adjusted = applyMultipliersAndSnapshot(modelConfig, baseAmount, snapshot);
        logUnifiedPreHoldFormula(modelConfig, snapshot, MeterType.PER_CREDIT, baseAmount, adjusted);
        return BillingCalcResult.sku(matchedSku.getSkuCode(), matchedSku.getSkuName(), adjusted, snapshot);
    }

    private BigDecimal positiveProviderCredits(Map<String, Object> values, String key) {
        if (values == null || values.get(key) == null) return null;
        try {
            BigDecimal credits = new BigDecimal(String.valueOf(values.get(key)));
            return credits.signum() > 0 && credits.scale() <= 6 ? credits : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private BigDecimal resolvePerSecondPrice(BillingSku sku) {
        if (isNonNegative(sku.getPricePerSecond())) {
            return sku.getPricePerSecond();
        }
        BigDecimal totalPrice = sku.getPrice() == null ? BigDecimal.ZERO : sku.getPrice();
        int maxDur = safeGetInt(sku.getMatch(), "durationMax", 0);
        if (maxDur > 0 && totalPrice.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal pps = totalPrice.divide(BigDecimal.valueOf(maxDur), 6, RoundingMode.HALF_UP);
            log.info(Messages.get(
                    "log.application_core.billing.service.impl.billing_amount_calculator_impl.10",
                    sku.getSkuCode(),
                    totalPrice,
                    maxDur,
                    pps));
            return pps;
        }
        return totalPrice;
    }

    private BillingCalcResult preHoldPerChar(
            AiModelConfigVo modelConfig, BillingSku matchedSku, BillingRule rule, BillingInput billingInput) {
        BigDecimal pricePerChar = matchedSku.getPricePerChar();
        int chars =
                safeGetInt(billingInput.getParams(), "chars", safeGetInt(billingInput.getParams(), "textLength", 0));
        BigDecimal baseAmount;
        if (isNonNegative(pricePerChar) && chars >= 0) {
            baseAmount = pricePerChar.multiply(BigDecimal.valueOf(chars));
        } else {
            baseAmount = matchedSku.getPrice() == null ? BigDecimal.ZERO : matchedSku.getPrice();
        }
        BillingSnapshot snapshot = buildSkuSnapshot(modelConfig, matchedSku, rule, billingInput.getParams());
        snapshot.setMeterType(MeterType.PER_CHAR.name());
        snapshot.setUnitPrice(pricePerChar);
        snapshot.setUnitPriceType("PER_CHAR");
        baseAmount = addInputMediaCharge(baseAmount, rule, matchedSku, billingInput.getParams(), snapshot, modelConfig);
        snapshot.setPreHoldAmount(baseAmount);
        BigDecimal adjusted = applyMultipliersAndSnapshot(modelConfig, baseAmount, snapshot);
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_amount_calculator_impl.11",
                pricePerChar,
                chars,
                baseAmount,
                modelConfig.getModelCode()));
        BigDecimal finalAmount = adjusted;
        logUnifiedPreHoldFormula(modelConfig, snapshot, MeterType.PER_CHAR, baseAmount, finalAmount);
        return BillingCalcResult.sku(matchedSku.getSkuCode(), matchedSku.getSkuName(), finalAmount, snapshot);
    }

    private BillingCalcResult preHoldSkuPackage(
            AiModelConfigVo modelConfig, BillingSku matchedSku, BillingRule rule, BillingInput billingInput) {
        BigDecimal baseAmount = matchedSku.getPrice() == null ? BigDecimal.ZERO : matchedSku.getPrice();
        BillingSnapshot snapshot = buildSkuSnapshot(modelConfig, matchedSku, rule, billingInput.getParams());
        snapshot.setMeterType(MeterType.SKU_PACKAGE.name());
        snapshot.setSkuPackagePrice(baseAmount);
        int packageQuantity = safeGetInt(billingInput.getParams(), "packageQuantity", 1);
        if (packageQuantity < 1 || packageQuantity > 1000)
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.application_core.billing.service.impl.billing_amount_calculator_impl.2"));
        snapshot.setPackageQuantity(packageQuantity);
        baseAmount = baseAmount.multiply(BigDecimal.valueOf(packageQuantity));
        baseAmount = addInputMediaCharge(baseAmount, rule, matchedSku, billingInput.getParams(), snapshot, modelConfig);
        snapshot.setPreHoldAmount(baseAmount);
        BigDecimal adjusted = applyMultipliersAndSnapshot(modelConfig, baseAmount, snapshot);
        logUnifiedPreHoldFormula(modelConfig, snapshot, MeterType.SKU_PACKAGE, baseAmount, adjusted);
        return BillingCalcResult.sku(matchedSku.getSkuCode(), matchedSku.getSkuName(), adjusted, snapshot);
    }

    private BigDecimal addInputMediaCharge(
            BigDecimal baseAmount,
            BillingRule rule,
            BillingSku sku,
            Map<String, Object> params,
            BillingSnapshot snapshot,
            AiModelConfigVo modelConfig) {
        InputMediaPricing pricing = resolveInputPricing(rule, sku);
        if (pricing == null) {
            return baseAmount;
        }
        BigDecimal extra = BigDecimal.ZERO;
        InputMediaPricing.ImagePricing image = pricing.getImage();
        if (image != null && isPositive(image.getUnitPrice())) {
            int count = safeGetInt(params, "referenceImageCount", 0);
            if (image.getMaxCount() != null && image.getMaxCount() > 0) {
                count = Math.min(count, image.getMaxCount());
            }
            int freeCount = Math.max(image.getFreeCount() == null ? 0 : image.getFreeCount(), 0);
            int billedCount = Math.max(count - freeCount, 0);
            snapshot.setInputImageUnitPrice(image.getUnitPrice());
            snapshot.setInputImageFreeCount(freeCount);
            snapshot.setBilledInputImageCount(billedCount);
            if (billedCount > 0) {
                BigDecimal imageAmount = image.getUnitPrice().multiply(BigDecimal.valueOf(billedCount));
                snapshot.setInputImageAmount(imageAmount);
                extra = extra.add(imageAmount);
            }
        }
        InputMediaPricing.VideoPricing video = pricing.getVideo();
        if (video != null && isPositive(video.getUnitPrice())) {
            snapshot.setInputVideoUnitPrice(video.getUnitPrice());
            snapshot.setInputVideoMinimumOutputDuration(video.getMinimumOutputDuration());
            int seconds = safeGetInt(params, "inputVideoSeconds", 0);
            int videoCount = safeGetInt(params, "inputVideoCount", 0);
            int maxSeconds = video.getMaxSeconds() == null ? 0 : video.getMaxSeconds();
            if (seconds <= 0 && videoCount > 0 && maxSeconds > 0) {
                seconds = maxSeconds;
            }
            if (maxSeconds > 0 && seconds > maxSeconds) {
                seconds = maxSeconds;
            }
            if ((seconds > 0 || videoCount > 0) && Boolean.TRUE.equals(video.getMinimumOutputDuration())) {
                seconds = Math.max(
                        seconds,
                        snapshot.getExpectedDurationSeconds() == null
                                ? safeGetInt(params, "duration", 0)
                                : snapshot.getExpectedDurationSeconds());
            }
            if (seconds > 0) {
                BigDecimal videoAmount = video.getUnitPrice().multiply(BigDecimal.valueOf(seconds));
                snapshot.setInputVideoAmount(videoAmount);
                extra = extra.add(videoAmount);
                snapshot.setBilledInputVideoSeconds(seconds);
            }
        }
        if (extra.compareTo(BigDecimal.ZERO) <= 0) {
            return baseAmount;
        }
        snapshot.setInputMediaAmount(extra);
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_amount_calculator_impl.12",
                modelConfig.getModelCode(),
                snapshot.getBilledInputImageCount(),
                snapshot.getBilledInputVideoSeconds(),
                extra,
                image == null ? null : image.getUnitPrice(),
                video == null ? null : video.getUnitPrice()));
        return baseAmount.add(extra);
    }

    private InputMediaPricing resolveInputPricing(BillingRule rule, BillingSku sku) {
        InputMediaPricing skuLevel = sku == null ? null : sku.getInputPricing();
        InputMediaPricing ruleLevel = rule == null ? null : rule.getInputPricing();
        if (skuLevel == null) {
            return ruleLevel;
        }
        if (ruleLevel == null) {
            return skuLevel;
        }
        InputMediaPricing merged = new InputMediaPricing();
        merged.setImage(skuLevel.getImage() != null ? skuLevel.getImage() : ruleLevel.getImage());
        merged.setVideo(skuLevel.getVideo() != null ? skuLevel.getVideo() : ruleLevel.getVideo());
        return merged;
    }

    private BigDecimal snapshotInputMediaBase(BillingSnapshot snapshot) {
        if (snapshot != null
                && snapshot.getInputMediaAmount() != null
                && snapshot.getInputMediaAmount().compareTo(BigDecimal.ZERO) > 0) {
            return snapshot.getInputMediaAmount();
        }
        return BigDecimal.ZERO;
    }

    private boolean isPositive(BigDecimal value) {
        return value != null && value.compareTo(BigDecimal.ZERO) > 0;
    }

    private BigDecimal applyMultipliersAndSnapshot(
            AiModelConfigVo modelConfig, BigDecimal baseAmount, BillingSnapshot snapshot) {
        BigDecimal modelMultiplier = billingPriceMultiplierService.resolveModelMultiplier(
                modelConfig == null ? null : modelConfig.getBillingMultiplier());
        BigDecimal globalMultiplier = billingPriceMultiplierService.getGlobalMultiplier();
        BillingRule rule = billingRuleResolver.parseRule(modelConfig);
        if (rule != null) ModelBillingRuleValidator.requireCny(rule.getPriceCurrency());
        BigDecimal finalMultiplier = modelMultiplier.multiply(globalMultiplier);
        if (snapshot != null) {
            snapshot.setBaseAmount(baseAmount);
            snapshot.setModelBillingMultiplier(modelMultiplier);
            snapshot.setGlobalBillingMultiplier(globalMultiplier);
            snapshot.setFinalBillingMultiplier(finalMultiplier);
        }
        BigDecimal adjusted = baseAmount.multiply(finalMultiplier);
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_amount_calculator_impl.13",
                modelConfig.getModelCode(),
                baseAmount,
                modelMultiplier,
                globalMultiplier,
                finalMultiplier,
                adjusted));
        return adjusted;
    }

    private BigDecimal resolveFinalMultiplierFromSnapshot(BillingSnapshot snapshot) {
        if (snapshot != null
                && snapshot.getFinalBillingMultiplier() != null
                && snapshot.getFinalBillingMultiplier().compareTo(BigDecimal.ZERO) > 0) {
            return snapshot.getFinalBillingMultiplier();
        }
        return BigDecimal.ONE;
    }

    private void fillImageSnapshot(
            BillingSnapshot snapshot, BigDecimal unitPrice, int expectedImageCount, Map<String, Object> requestParams) {
        if (snapshot == null) {
            return;
        }
        snapshot.setUnitPrice(unitPrice);
        snapshot.setExpectedImageCount(expectedImageCount);
        snapshot.setUnitPriceType("PER_IMAGE");
        if (requestParams != null) {
            Object mode = requestParams.get("generateMode");
            if (mode != null) {
                snapshot.setGenerateMode(String.valueOf(mode));
            }
        }
    }

    @Override
    public BillingCalcResult calculateSettleAmount(
            BigDecimal preHoldAmount, String snapshotJson, Map<String, Object> usageData) {
        BillingSnapshot snapshot = parseSnapshot(snapshotJson);
        if (snapshot == null) {
            return BillingCalcResult.fixed(preHoldAmount, null);
        }

        if (Boolean.TRUE.equals(snapshot.getIsFree())) {
            snapshot.setPreHoldAmount(BigDecimal.ZERO);
            if (MeterType.of(snapshot.getMeterType()) == MeterType.TOKEN) {
                preserveFreeTokenUsageAndProviderCost(snapshot, usageData);
            }
            markSettleDone(snapshot, BigDecimal.ZERO, BigDecimal.ZERO);
            return BillingCalcResult.fixed(BigDecimal.ZERO, snapshot);
        }

        MeterType meterType = MeterType.of(snapshot.getMeterType());
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_amount_calculator_impl.14",
                snapshot.getModelName(),
                meterType));

        if (meterType == MeterType.PER_MINUTE) {
            BigDecimal rate = snapshot.getUnitPrice();
            int seconds = safeGetInt(usageData == null ? Map.of() : usageData, "actualDuration", 0);
            if (rate == null || rate.signum() < 0) {
                throw new cn.tolim.righthand.support.exception.ServiceException(
                        Messages.get("error.application_core.billing.service.impl.billing_amount_calculator_impl.3"));
            }
            BigDecimal actual = preHoldAmount;
            if (seconds > 0) {
                actual = rate.multiply(BigDecimal.valueOf((seconds + 59L) / 60L))
                        .multiply(resolveFinalMultiplierFromSnapshot(snapshot))
                        .min(preHoldAmount);
                snapshot.setActualDurationSeconds(seconds);
            }
            markSettleDone(snapshot, actual, preHoldAmount);
            return BillingCalcResult.fixed(actual, snapshot);
        }

        String billingMode = snapshot.getBillingMode();
        String ruleJson = snapshot.getBillingRuleJson();
        if (BillingMode.FIXED.name().equalsIgnoreCase(billingMode) || ruleJson == null || ruleJson.isBlank()) {
            markSettleDone(snapshot, preHoldAmount, preHoldAmount);
            return BillingCalcResult.fixed(preHoldAmount, snapshot);
        }

        if (meterType == MeterType.TOKEN) {
            return settleWithTokenPricing(preHoldAmount, snapshot, usageData);
        } else if (meterType == MeterType.PER_IMAGE) {
            markSettleDone(snapshot, preHoldAmount, preHoldAmount);
            return BillingCalcResult.fixed(preHoldAmount, snapshot);
        } else if (meterType == MeterType.PER_SECOND) {
            if (BillingSettlementPolicy.isEstimated(meterType.name(), billingMode, ruleJson)) {
                return settleWithPerSecondPricing(preHoldAmount, snapshot, usageData);
            }
            markSettleDone(snapshot, preHoldAmount, preHoldAmount);
            return BillingCalcResult.sku(snapshot.getSkuCode(), snapshot.getSkuName(), preHoldAmount, snapshot);
        } else if (meterType == MeterType.PER_CREDIT) {
            return settleWithPerCreditPricing(preHoldAmount, snapshot, usageData);
        } else if (meterType == MeterType.SKU_PACKAGE) {
            if (snapshot.getPackageQuantity() != null
                    && snapshot.getRequestParams() != null
                    && snapshot.getRequestParams().containsKey("operation")
                    && usageData != null
                    && usageData.get("actualOutputCount") instanceof Number count
                    && snapshot.getSkuPackagePrice() != null) {
                int actualCount = count.intValue();
                if (actualCount < 1 || actualCount > snapshot.getPackageQuantity())
                    throw new cn.tolim.righthand.support.exception.ServiceException(Messages.get(
                            "error.application_core.billing.service.impl.billing_amount_calculator_impl.4"));
                BigDecimal refund = snapshot.getSkuPackagePrice()
                        .multiply(BigDecimal.valueOf(snapshot.getPackageQuantity() - actualCount))
                        .multiply(resolveFinalMultiplierFromSnapshot(snapshot));
                BigDecimal amount = preHoldAmount.subtract(refund).max(BigDecimal.ZERO);
                markSettleDone(snapshot, amount, preHoldAmount);
                return BillingCalcResult.sku(snapshot.getSkuCode(), snapshot.getSkuName(), amount, snapshot);
            }
            markSettleDone(snapshot, preHoldAmount, preHoldAmount);
            return BillingCalcResult.fixed(preHoldAmount, snapshot);
        } else if (meterType == MeterType.PER_CHAR) {
            if (snapshot.getRequestParams() != null
                    && snapshot.getRequestParams().containsKey("operation")
                    && snapshot.getUnitPrice() != null
                    && usageData != null
                    && usageData.get("actualChars") instanceof Number chars) {
                BigDecimal actualChars = new BigDecimal(chars.toString());
                if (actualChars.signum() < 0 || actualChars.stripTrailingZeros().scale() > 0)
                    throw new cn.tolim.righthand.support.exception.ServiceException(Messages.get(
                            "error.application_core.billing.service.impl.billing_amount_calculator_impl.5"));
                BigDecimal actualAmount = snapshot.getUnitPrice()
                        .multiply(actualChars)
                        .multiply(resolveFinalMultiplierFromSnapshot(snapshot))
                        .min(preHoldAmount);
                snapshot.setProviderActualCharacters(actualChars.longValueExact());
                markSettleDone(snapshot, actualAmount, preHoldAmount);
                return BillingCalcResult.sku(snapshot.getSkuCode(), snapshot.getSkuName(), actualAmount, snapshot);
            }
            markSettleDone(snapshot, preHoldAmount, preHoldAmount);
            return BillingCalcResult.fixed(preHoldAmount, snapshot);
        }

        if (snapshot.getInputPricePerMillion() != null && snapshot.getOutputPricePerMillion() != null) {
            return settleWithTokenPricing(preHoldAmount, snapshot, usageData);
        }
        return settleWithFlatPrice(preHoldAmount, snapshot, ruleJson, usageData);
    }

    private void preserveFreeTokenUsageAndProviderCost(BillingSnapshot snapshot, Map<String, Object> usageData) {
        if (snapshot.getInputPricePerMillion() == null || snapshot.getOutputPricePerMillion() == null) {
            persistTokenUsageAudit(snapshot, resolveActualUsage(usageData, snapshot));
            return;
        }
        BillingSnapshot costSnapshot = parseSnapshot(JSONUtil.toJsonStr(snapshot));
        if (costSnapshot == null) {
            return;
        }
        String payerType = snapshot.getPayerType();
        Long payerAdminId = snapshot.getPayerAdminId();
        costSnapshot.setIsFree(false);
        costSnapshot.setPayerType("PROVIDER");
        BillingCalcResult cost = settleWithTokenPricing(BigDecimal.ZERO, costSnapshot, usageData);
        if (cost == null || cost.getSnapshot() == null) {
            return;
        }
        BeanUtil.copyProperties(cost.getSnapshot(), snapshot);
        snapshot.setIsFree(true);
        snapshot.setPayerType(payerType);
        snapshot.setPayerAdminId(payerAdminId);
        snapshot.setPreHoldAmount(BigDecimal.ZERO);
    }

    private BigDecimal calcPreHoldForTokenPricing(BillingSku sku, SettleRule settleRule, Map<String, Object> params) {
        int inputTokens =
                safeGetInt(params, "inputTokens", BillingConstants.charsToTokens(safeGetInt(params, "inputChars", 0)));
        int outputTokens = safeGetInt(
                params, "outputTokens", BillingConstants.charsToTokens(safeGetInt(params, "estimatedOutputChars", 0)));
        BigDecimal inputPrice = sku.getInputPricePerMillion();
        BigDecimal outputPrice = sku.getOutputPricePerMillion();
        if (settleRule != null && "BUCKETED".equals(normalizeUsagePricingMode(settleRule.getUsagePricingMode()))) {
            inputPrice = maxPrice(inputPrice, sku.getCachedInputPricePerMillion(), sku.getCacheWritePricePerMillion());
            outputPrice = maxPrice(outputPrice, sku.getReasoningPricePerMillion());
        }
        BigDecimal amount = calcTokenCost(inputTokens, outputTokens, inputPrice, outputPrice);
        int imageTextTokens = safeGetInt(params, "imageRequestEstimatedTextTokens", 0);
        if (imageTextTokens > 0
                && imageTextTokens <= inputTokens
                && inputPrice != null
                && sku.getImageRequestTextInputPricePerMillion() != null) {
            BigDecimal difference =
                    sku.getImageRequestTextInputPricePerMillion().subtract(inputPrice);
            amount = amount.add(
                    difference.multiply(BigDecimal.valueOf(imageTextTokens)).movePointLeft(6));
        }
        return amount;
    }

    private void normalizeTextTokenPreHoldParams(
            AiModelConfigVo modelConfig, BillingInput billingInput, BillingRule rule, MeterType meterType) {
        if (meterType != MeterType.TOKEN
                || billingInput == null
                || !"TEXT".equalsIgnoreCase(billingInput.getMediaType())
                || billingInput.getParams() == null) {
            return;
        }
        Map<String, Object> params = new LinkedHashMap<>(billingInput.getParams());
        billingInput.setParams(params);
        SettleRule settleRule = rule == null ? null : rule.getSettleRule();
        boolean allowExtraCharge = settleRule != null && settleRule.isAllowExtraCharge();
        int conservativeInput = safeGetInt(params, "conservativeInputTokens", 0);
        int balancedInput = safeGetInt(params, "balancedInputTokens", 0);
        if (!allowExtraCharge) {
            if (conservativeInput <= 0) {
                conservativeInput = TextTokenEstimator.estimateUnknownTextConservative(
                        safeGetInt(params, "inputChars", 0), safeGetInt(params, "messageCount", 1));
            }
            int estimatedInput = Math.max(safeGetInt(params, "inputTokens", 0), conservativeInput);
            int contextLimit = TextOutputLimitResolver.contextWindowTokens(modelConfig);
            if ("tokendance".equalsIgnoreCase(modelConfig.getProviderCode())
                    && contextLimit > 0
                    && Math.max(1, safeGetInt(params, "expectedCallCount", 1)) == 1
                    && (safeGetInt(params, "inputChars", 0) > 0
                            || safeGetInt(params, "conservativeInputTokens", 0) > 0)) {
                params.put("unboundedEstimatedInputTokens", estimatedInput);
                params.put("inputTokenEstimateContextBound", contextLimit);
                estimatedInput = Math.min(estimatedInput, contextLimit);
            }
            params.put("inputTokens", estimatedInput);

            int providerCap = safeGetInt(params, "providerOutputTokenCap", 0);
            if (providerCap <= 0) {
                providerCap = TextOutputLimitResolver.resolveProviderCap(modelConfig, null);
            }
            int ceiling = safeGetInt(
                    params, "billingOutputTokenCeiling", TextOutputLimitResolver.billingCeiling(providerCap));
            int callCount = Math.max(1, safeGetInt(params, "expectedCallCount", 1));
            long requiredOutput = (long) ceiling * callCount;
            int saturatedOutput = (int) Math.min(requiredOutput, Integer.MAX_VALUE);
            params.put("providerOutputTokenCap", providerCap);
            params.put("billingOutputTokenCeiling", ceiling);
            params.put("outputTokens", Math.max(safeGetInt(params, "outputTokens", 0), saturatedOutput));
        } else if (balancedInput > 0) {
            params.put("inputTokens", balancedInput);
        }
    }

    private static BigDecimal maxPrice(BigDecimal first, BigDecimal... candidates) {
        BigDecimal result = first == null ? BigDecimal.ZERO : first;
        if (candidates != null) {
            for (BigDecimal candidate : candidates) {
                if (candidate != null && candidate.compareTo(result) > 0) {
                    result = candidate;
                }
            }
        }
        return result;
    }

    private BillingSnapshot buildTokenPricingSnapshot(
            AiModelConfigVo modelConfig,
            BillingSku sku,
            BillingRule rule,
            Map<String, Object> params,
            BigDecimal amount) {
        BillingSnapshot snapshot = new BillingSnapshot();
        snapshot.setModelId(modelConfig.getId());
        snapshot.setModelName(modelConfig.getModelName());
        snapshot.setModelType(modelConfig.getModelType());
        snapshot.setBillingMode(BillingConstants.MODE_SKU);
        snapshot.setBillingVersion(modelConfig.getBillingVersion());
        snapshot.setBillingRuleJson(modelConfig.getBillingRuleJson());
        snapshot.setSkuCode(sku.getSkuCode());
        snapshot.setSkuName(sku.getSkuName());
        snapshot.setMatchedRuleConditions(sku.getMatch());
        snapshot.setRequestParams(params);
        snapshot.setPreHoldAmount(amount);
        snapshot.setInputPricePerMillion(sku.getInputPricePerMillion());
        snapshot.setOutputPricePerMillion(sku.getOutputPricePerMillion());
        snapshot.setCachedInputPricePerMillion(sku.getCachedInputPricePerMillion());
        snapshot.setCacheWritePricePerMillion(sku.getCacheWritePricePerMillion());
        snapshot.setReasoningPricePerMillion(sku.getReasoningPricePerMillion());
        snapshot.setUsagePricingMode(
                rule.getSettleRule() == null
                        ? "AGGREGATE"
                        : normalizeUsagePricingMode(rule.getSettleRule().getUsagePricingMode()));
        snapshot.setEstimatedInputTokens(
                safeGetInt(params, "inputTokens", BillingConstants.charsToTokens(safeGetInt(params, "inputChars", 0))));
        snapshot.setEstimatedOutputTokens(safeGetInt(
                params, "outputTokens", BillingConstants.charsToTokens(safeGetInt(params, "estimatedOutputChars", 0))));
        snapshot.setProviderOutputTokenCap(safeGetInt(params, "providerOutputTokenCap", 0));
        snapshot.setBillingOutputTokenCeiling(safeGetInt(params, "billingOutputTokenCeiling", 0));
        return snapshot;
    }

    @Override
    public BillingCalcResult calculateFailedTextSettleAmount(
            BigDecimal preHoldAmount, String snapshotJson, Map<String, Object> usageData) {
        BillingSnapshot snapshot = parseSnapshot(snapshotJson);
        Map<String, Object> actual = ProviderUsageSupport.actualUsage(usageData);
        if (snapshot == null) return BillingCalcResult.fixed(BigDecimal.ZERO, null);
        if (Boolean.TRUE.equals(snapshot.getIsFree())
                || MeterType.of(snapshot.getMeterType()) != MeterType.TOKEN
                || snapshot.getInputPricePerMillion() == null
                || snapshot.getOutputPricePerMillion() == null) {
            persistTokenUsageAudit(snapshot, resolveActualUsage(actual, snapshot));
            markSettleDone(snapshot, BigDecimal.ZERO, preHoldAmount);
            return BillingCalcResult.fixed(BigDecimal.ZERO, snapshot);
        }
        return settleWithTokenPricing(preHoldAmount, snapshot, actual, true);
    }

    private BillingCalcResult settleWithTokenPricing(
            BigDecimal preHoldAmount, BillingSnapshot snapshot, Map<String, Object> usageData) {
        return settleWithTokenPricing(preHoldAmount, snapshot, usageData, false);
    }

    private BillingCalcResult settleWithTokenPricing(
            BigDecimal preHoldAmount, BillingSnapshot snapshot, Map<String, Object> usageData, boolean failedText) {
        TokenUsage actualUsage = resolveActualUsage(usageData, snapshot);

        if (!actualUsage.providerUsageCaptured && !failedText) {
            persistTokenUsageAudit(snapshot, actualUsage);
            logTextSettleFallback(
                    snapshot,
                    preHoldAmount,
                    usageData,
                    actualUsage.hasAnyProviderUsage ? "TOKEN_USAGE_PARTIAL" : "TOKEN_USAGE_EMPTY");
            markSettleDone(snapshot, preHoldAmount, preHoldAmount);
            return BillingCalcResult.fixed(preHoldAmount, snapshot);
        }

        BillingSku actualSku = resolveActualTokenSku(snapshot, actualUsage, usageData);
        BigDecimal inputPrice = snapshot.getInputPricePerMillion();
        BigDecimal outputPrice = snapshot.getOutputPricePerMillion();
        if (Objects.nonNull(actualSku)
                && Objects.nonNull(actualSku.getInputPricePerMillion())
                && Objects.nonNull(actualSku.getOutputPricePerMillion())) {
            inputPrice = actualSku.getInputPricePerMillion();
            outputPrice = actualSku.getOutputPricePerMillion();
            snapshot.setSkuCode(actualSku.getSkuCode());
            snapshot.setSkuName(actualSku.getSkuName());
            snapshot.setMatchedRuleConditions(actualSku.getMatch());
            snapshot.setInputPricePerMillion(inputPrice);
            snapshot.setOutputPricePerMillion(outputPrice);
            snapshot.setCachedInputPricePerMillion(actualSku.getCachedInputPricePerMillion());
            snapshot.setCacheWritePricePerMillion(actualSku.getCacheWritePricePerMillion());
            snapshot.setReasoningPricePerMillion(actualSku.getReasoningPricePerMillion());
        }

        BigDecimal actualBase = calcTokenCost(actualUsage, snapshot, inputPrice, outputPrice)
                .add(failedText ? BigDecimal.ZERO : snapshotInputMediaBase(snapshot));
        if (snapshot.getOpenAiWebSearchPricePerCall() != null) {
            int calls = nonNegativeInt(
                    usageData,
                    cn.tolim.righthand.application.core.media.provider.OpenAiResponsesProtocol.WEB_SEARCH_CALLS,
                    -1);
            if (calls >= 0) {
                snapshot.setActualOpenAiWebSearchCalls(calls);
                actualBase =
                        actualBase.add(snapshot.getOpenAiWebSearchPricePerCall().multiply(BigDecimal.valueOf(calls)));
            }
        }
        if (actualSku != null
                && actualSku.getImageRequestTextInputPricePerMillion() != null
                && inputPrice != null
                && "IMAGE".equalsIgnoreCase(snapshot.getModelType())) {
            int textTokens = nonNegativeInt(usageData, "image_request_text_tokens", -1);
            int imageTokens = nonNegativeInt(usageData, "image_request_image_tokens", -1);
            if (textTokens >= 0 && imageTokens >= 0 && (long) textTokens + imageTokens == actualUsage.inputTokens) {
                BigDecimal difference =
                        actualSku.getImageRequestTextInputPricePerMillion().subtract(inputPrice);
                actualBase = actualBase.add(
                        difference.multiply(BigDecimal.valueOf(textTokens)).movePointLeft(6));
            }
        }
        snapshot.setProviderActualCostCny(actualBase);
        BigDecimal finalMultiplier = resolveFinalMultiplierFromSnapshot(snapshot);
        BigDecimal actualAmount = actualBase.multiply(finalMultiplier);

        persistTokenUsageAudit(snapshot, actualUsage);
        markSettleDone(snapshot, actualAmount, preHoldAmount);

        logTextTokenSettleFormula(
                snapshot,
                preHoldAmount,
                actualBase,
                actualAmount,
                actualUsage.inputTokens,
                actualUsage.outputTokens,
                usageData);

        return BillingCalcResult.sku(snapshot.getSkuCode(), snapshot.getSkuName(), actualAmount, snapshot);
    }

    private BillingSku resolveActualTokenSku(
            BillingSnapshot snapshot, TokenUsage actualUsage, Map<String, Object> usageData) {
        if (Objects.isNull(snapshot) || CharSequenceUtil.isBlank(snapshot.getBillingRuleJson())) {
            return null;
        }
        AiModelConfigVo snapshotConfig = new AiModelConfigVo();
        snapshotConfig.setBillingMode(BillingConstants.MODE_SKU);
        snapshotConfig.setBillingRuleJson(snapshot.getBillingRuleJson());
        snapshotConfig.setModelCode(snapshot.getModelName());
        BillingRule rule = billingRuleResolver.parseRule(snapshotConfig);
        if (Objects.isNull(rule)) {
            return null;
        }
        Map<String, Object> actualParams = Objects.isNull(snapshot.getRequestParams())
                ? new LinkedHashMap<>()
                : new LinkedHashMap<>(snapshot.getRequestParams());
        String deliveredPixels =
                cn.tolim.righthand.application.core.media.provider.MiniMaxH3ImageOptions.DELIVERED_IMAGE_PIXELS;
        actualParams.remove(deliveredPixels);
        if ("IMAGE".equalsIgnoreCase(snapshot.getModelType())
                && usageData != null
                && usageData.get(deliveredPixels) instanceof Number actualPixels) {
            actualParams.put(deliveredPixels, actualPixels);
        }
        if (actualParams.containsKey("openAiTier")
                && usageData != null
                && usageData.get("openai_actual_tier") instanceof String tier) {
            actualParams.put(
                    "openAiTier",
                    cn.tolim.righthand.application.core.media.provider.OpenAiResponsesProtocol.settlementTariff(
                            actualParams.get("openAiTier"), tier));
        }
        if (usageData != null
                && usageData.get("openai_background_window") instanceof String window
                && ("2h".equals(window) || "8h".equals(window))) {
            String discounted =
                    cn.tolim.righthand.application.core.media.provider.OpenAiResponsesProtocol.discountedTariff(
                            actualParams.get("openAiTier"), window);
            if (discounted != null) actualParams.put("openAiTier", discounted);
        }
        actualParams.put("inputTokens", actualUsage.inputTokens);
        actualParams.put("outputTokens", actualUsage.outputTokens);
        actualParams.put("totalTokens", (long) actualUsage.inputTokens + actualUsage.outputTokens);
        BillingSku matched = billingRuleResolver.resolve(rule, actualParams);
        if (Objects.nonNull(matched)) {
            MeterType actualMeterType = resolveFrozenSkuMeterType(rule, matched);
            if (actualMeterType != MeterType.TOKEN) {
                log.error(Messages.get(
                        "log.application_core.billing.service.impl.billing_amount_calculator_impl.15",
                        snapshot.getModelName(),
                        matched.getSkuCode(),
                        actualMeterType));
                return null;
            }
        }
        if (Objects.isNull(matched)) {
            log.error(Messages.get(
                    "log.application_core.billing.service.impl.billing_amount_calculator_impl.16",
                    snapshot.getModelName(),
                    actualUsage.inputTokens,
                    actualUsage.outputTokens));
        }
        return matched;
    }

    private MeterType resolveFrozenSkuMeterType(BillingRule rule, BillingSku sku) {
        String raw = CharSequenceUtil.isNotBlank(sku.getMeterType()) ? sku.getMeterType() : rule.getMeterType();
        return MeterType.of(raw);
    }

    private BillingCalcResult settleWithPerCreditPricing(
            BigDecimal preHoldAmount, BillingSnapshot snapshot, Map<String, Object> usageData) {
        BigDecimal actualCredits = positiveProviderCredits(usageData, "actualProviderCredits");
        if (actualCredits == null || snapshot.getUnitPrice() == null) {
            markSettleDone(snapshot, preHoldAmount, preHoldAmount);
            return BillingCalcResult.sku(snapshot.getSkuCode(), snapshot.getSkuName(), preHoldAmount, snapshot);
        }
        BigDecimal actualBase = snapshot.getUnitPrice().multiply(actualCredits);
        BigDecimal actualAmount = actualBase.multiply(resolveFinalMultiplierFromSnapshot(snapshot));
        if (actualAmount.compareTo(preHoldAmount) > 0) actualAmount = preHoldAmount;
        markSettleDone(snapshot, actualAmount, preHoldAmount);
        return BillingCalcResult.sku(snapshot.getSkuCode(), snapshot.getSkuName(), actualAmount, snapshot);
    }

    private BillingCalcResult settleWithPerSecondPricing(
            BigDecimal preHoldAmount, BillingSnapshot snapshot, Map<String, Object> usageData) {
        if (snapshot.getCompositeVideoTokens() != null) {
            cn.tolim.righthand.application.core.billing.util.CompositeVideoUsageCalculator.captureMediaDuration(
                    snapshot, usageData);
            if (usageData != null && usageData.containsKey("unpriced_output_modalities")) {
                snapshot.setCompositeProviderUsage(usageData);
                snapshot.setCompositeUsageSource("UNVERIFIED_PROVIDER_USAGE");
                markSettleDone(snapshot, preHoldAmount, preHoldAmount);
                return BillingCalcResult.sku(snapshot.getSkuCode(), snapshot.getSkuName(), preHoldAmount, snapshot);
            }
            if (!cn.tolim.righthand.application.core.billing.util.CompositeVideoUsageCalculator.hasObservedUsage(
                    usageData)) {
                snapshot.setCompositeUsageSource("ESTIMATED");
                markSettleDone(snapshot, preHoldAmount, preHoldAmount);
                return BillingCalcResult.sku(snapshot.getSkuCode(), snapshot.getSkuName(), preHoldAmount, snapshot);
            }
            BigDecimal base = cn.tolim.righthand.application.core.billing.util.CompositeVideoUsageCalculator.settle(
                    snapshot, usageData);
            if ("PROVIDER_USAGE".equals(snapshot.getCompositeUsageSource())) {
                snapshot.setProviderActualCostCny(base);
            }
            BigDecimal calculated = base.multiply(resolveFinalMultiplierFromSnapshot(snapshot));
            snapshot.setCompositeCalculatedCredits(calculated);
            snapshot.setCompositeAmountAboveHold(
                    calculated.subtract(preHoldAmount).max(BigDecimal.ZERO));
            BigDecimal actual = calculated.min(preHoldAmount);
            markSettleDone(snapshot, actual, preHoldAmount);
            return BillingCalcResult.sku(snapshot.getSkuCode(), snapshot.getSkuName(), actual, snapshot);
        }
        BigDecimal pps = snapshot.getPricePerSecond();
        if (pps == null || pps.compareTo(BigDecimal.ZERO) < 0) {
            log.info(Messages.get(
                    "log.application_core.billing.service.impl.billing_amount_calculator_impl.17", preHoldAmount));
            markSettleDone(snapshot, preHoldAmount, preHoldAmount);
            return BillingCalcResult.fixed(preHoldAmount, snapshot);
        }

        BigDecimal actualDuration = BigDecimal.ZERO;
        if (usageData != null) {
            Object durationValue = usageData.getOrDefault("actualDuration", usageData.get("duration"));
            if (durationValue != null) {
                try {
                    actualDuration = new BigDecimal(durationValue.toString());
                } catch (NumberFormatException ex) {
                    throw new cn.tolim.righthand.support.exception.ServiceException(Messages.get(
                            "error.application_core.billing.service.impl.billing_amount_calculator_impl.6"));
                }
            }
        }
        if (actualDuration.signum() <= 0) {
            log.info(Messages.get(
                    "log.application_core.billing.service.impl.billing_amount_calculator_impl.18", preHoldAmount));
            markSettleDone(snapshot, preHoldAmount, preHoldAmount);
            return BillingCalcResult.fixed(preHoldAmount, snapshot);
        }

        BigDecimal actualBase = pps.multiply(actualDuration).add(resolveSettledInputMediaBase(snapshot, usageData));
        BigDecimal finalMultiplier = resolveFinalMultiplierFromSnapshot(snapshot);
        BigDecimal actualAmount = actualBase.multiply(finalMultiplier);

        if (actualAmount.compareTo(preHoldAmount) > 0) {
            actualAmount = preHoldAmount;
        }

        snapshot.setProviderActualCostCny(actualBase);
        snapshot.setActualDurationExactSeconds(actualDuration);
        snapshot.setActualDurationSeconds(
                actualDuration.setScale(0, java.math.RoundingMode.CEILING).intValueExact());
        markSettleDone(snapshot, actualAmount, preHoldAmount);

        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_amount_calculator_impl.19",
                pps,
                snapshot.getExpectedDurationSeconds(),
                actualDuration,
                actualBase,
                finalMultiplier,
                actualAmount,
                preHoldAmount));

        return BillingCalcResult.sku(snapshot.getSkuCode(), snapshot.getSkuName(), actualAmount, snapshot);
    }

    private BigDecimal resolveSettledInputMediaBase(BillingSnapshot snapshot, Map<String, Object> usageData) {
        if (snapshot == null || usageData == null || usageData.isEmpty()) {
            return snapshotInputMediaBase(snapshot);
        }
        boolean hasImageUsage = usageData.containsKey("actualInputImageCount");
        boolean hasVideoUsage = usageData.containsKey("actualInputVideoSeconds");
        if (!hasImageUsage && !hasVideoUsage) {
            return snapshotInputMediaBase(snapshot);
        }

        BigDecimal imageAmount =
                snapshot.getInputImageAmount() == null ? BigDecimal.ZERO : snapshot.getInputImageAmount();
        if (hasImageUsage && isPositive(snapshot.getInputImageUnitPrice())) {
            int actualCount = Math.max(safeGetInt(usageData, "actualInputImageCount", 0), 0);
            int freeCount =
                    Math.max(snapshot.getInputImageFreeCount() == null ? 0 : snapshot.getInputImageFreeCount(), 0);
            int billedCount = Math.max(actualCount - freeCount, 0);
            imageAmount = snapshot.getInputImageUnitPrice().multiply(BigDecimal.valueOf(billedCount));
            snapshot.setActualInputImageCount(actualCount);
        }

        BigDecimal videoAmount =
                snapshot.getInputVideoAmount() == null ? BigDecimal.ZERO : snapshot.getInputVideoAmount();
        if (hasVideoUsage && isPositive(snapshot.getInputVideoUnitPrice())) {
            BigDecimal actualSeconds = nonNegativeMediaSeconds(usageData.get("actualInputVideoSeconds"));
            if (actualSeconds != null) {
                BigDecimal billedSeconds = actualSeconds;
                if (Boolean.TRUE.equals(snapshot.getInputVideoMinimumOutputDuration())) {
                    BigDecimal outputSeconds = nonNegativeMediaSeconds(
                            usageData.getOrDefault("actualDuration", usageData.get("duration")));
                    if (outputSeconds == null && snapshot.getExpectedDurationSeconds() != null) {
                        outputSeconds = BigDecimal.valueOf(snapshot.getExpectedDurationSeconds());
                    }
                    if (outputSeconds != null) billedSeconds = billedSeconds.max(outputSeconds);
                }
                videoAmount = snapshot.getInputVideoUnitPrice().multiply(billedSeconds);
                snapshot.setActualInputVideoExactSeconds(actualSeconds);
                snapshot.setActualInputVideoSeconds(actualSeconds
                        .setScale(0, java.math.RoundingMode.CEILING)
                        .intValueExact());
            }
        }

        if (snapshot.getInputImageUnitPrice() == null && snapshot.getInputVideoUnitPrice() == null) {
            return snapshotInputMediaBase(snapshot);
        }
        return imageAmount.add(videoAmount);
    }

    private static BigDecimal nonNegativeMediaSeconds(Object value) {
        if (value == null) return null;
        try {
            BigDecimal seconds = new BigDecimal(value.toString());
            return seconds.signum() >= 0 && seconds.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) <= 0
                    ? seconds
                    : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private BillingCalcResult settleWithFlatPrice(
            BigDecimal preHoldAmount, BillingSnapshot snapshot, String ruleJson, Map<String, Object> usageData) {
        AiModelConfigVo snapshotConfig = new AiModelConfigVo();
        snapshotConfig.setBillingMode(BillingConstants.MODE_SKU);
        snapshotConfig.setBillingRuleJson(ruleJson);
        snapshotConfig.setModelCode(snapshot.getModelName());

        BillingRule rule = billingRuleResolver.parseRule(snapshotConfig);
        if (rule == null) {
            logTextSettleFallback(snapshot, preHoldAmount, usageData, "RULE_PARSE_FAILED");
            markSettleDone(snapshot, preHoldAmount, preHoldAmount);
            return BillingCalcResult.fixed(preHoldAmount, snapshot);
        }

        int actualTotalChars = resolveActualTotalChars(usageData, rule.getSettleRule());
        if (actualTotalChars <= 0) {
            logTextSettleFallback(snapshot, preHoldAmount, usageData, "TOTAL_CHARS_EMPTY");
            markSettleDone(snapshot, preHoldAmount, preHoldAmount);
            return BillingCalcResult.fixed(preHoldAmount, snapshot);
        }

        BillingInput actualInput = new BillingInput("TEXT", Map.of("totalChars", actualTotalChars));
        BillingSku matchedSku = billingRuleResolver.resolve(rule, actualInput.getParams());

        BigDecimal actualBase;
        String skuCode = null;
        String skuName = null;
        if (matchedSku != null) {
            actualBase = matchedSku.getPrice().add(snapshotInputMediaBase(snapshot));
            skuCode = matchedSku.getSkuCode();
            skuName = matchedSku.getSkuName();
        } else {
            actualBase = preHoldAmount;
        }
        BigDecimal finalMultiplier = resolveFinalMultiplierFromSnapshot(snapshot);
        BigDecimal actualAmount = actualBase.multiply(finalMultiplier);

        if (actualAmount.compareTo(preHoldAmount) > 0) {
            actualAmount = preHoldAmount;
        }

        markSettleDone(snapshot, actualAmount, preHoldAmount);
        snapshot.setSkuCode(skuCode);
        snapshot.setSkuName(skuName);
        logTextFlatSettleFormula(
                snapshot, preHoldAmount, actualTotalChars, actualBase, actualAmount, matchedSku, usageData);

        return BillingCalcResult.sku(skuCode, skuName, actualAmount, snapshot);
    }

    private static class TokenUsage {
        int inputTokens;
        int outputTokens;
        int uncachedInputTokens;
        int cachedInputTokens;
        int cacheWriteInputTokens;
        int visibleOutputTokens;
        int reasoningTokens;
        boolean hasAnyProviderUsage;
        boolean providerUsageCaptured;
        boolean inputUsageCaptured;
        boolean outputUsageCaptured;
        boolean inputUsageComplete;
        boolean outputUsageComplete;
        boolean inputBucketsComplete;
        boolean outputBucketsComplete;
    }

    private TokenUsage resolveActualUsage(Map<String, Object> usageData, BillingSnapshot snapshot) {
        TokenUsage usage = new TokenUsage();

        if (usageData == null || usageData.isEmpty()) {
            return usage;
        }

        int inputTokens = 0;
        int outputTokens = 0;

        Object inputTokensObj = usageData.get("input_tokens");
        if (inputTokensObj != null) {
            inputTokens = toInt(inputTokensObj);
        }
        Object outputTokensObj = usageData.get("output_tokens");
        if (outputTokensObj != null) {
            outputTokens = toInt(outputTokensObj);
        }
        if (inputTokens == 0 && usageData.get("prompt_tokens") != null) {
            inputTokens = toInt(usageData.get("prompt_tokens"));
        }
        if (outputTokens == 0 && usageData.get("completion_tokens") != null) {
            outputTokens = toInt(usageData.get("completion_tokens"));
        }

        boolean hasInputParent = usageData.containsKey("input_tokens") || usageData.containsKey("prompt_tokens");
        boolean hasOutputParent = usageData.containsKey("output_tokens") || usageData.containsKey("completion_tokens");
        if (hasInputParent || hasOutputParent) {
            usage.inputTokens = inputTokens;
            usage.outputTokens = outputTokens;
            usage.hasAnyProviderUsage = true;
            usage.inputUsageCaptured = hasInputParent;
            usage.outputUsageCaptured = hasOutputParent;
            usage.inputUsageComplete = hasInputParent
                    && Boolean.parseBoolean(String.valueOf(usageData.getOrDefault("input_usage_complete", true)));
            usage.outputUsageComplete = hasOutputParent
                    && Boolean.parseBoolean(String.valueOf(usageData.getOrDefault("output_usage_complete", true)));
            usage.cachedInputTokens = nonNegativeInt(
                    usageData, "cached_input_tokens", nonNegativeInt(usageData, "cache_read_input_tokens", 0));
            usage.cacheWriteInputTokens = nonNegativeInt(usageData, "cache_write_input_tokens", 0);
            usage.uncachedInputTokens = nonNegativeInt(
                    usageData,
                    "uncached_input_tokens",
                    Math.max(inputTokens - usage.cachedInputTokens - usage.cacheWriteInputTokens, 0));
            usage.reasoningTokens = nonNegativeInt(usageData, "reasoning_tokens", 0);
            usage.visibleOutputTokens = nonNegativeInt(
                    usageData, "visible_output_tokens", Math.max(outputTokens - usage.reasoningTokens, 0));
            boolean providerMarkedComplete = Boolean.parseBoolean(String.valueOf(
                    usageData.getOrDefault("provider_usage_captured", hasInputParent && hasOutputParent)));
            usage.providerUsageCaptured =
                    usage.inputUsageComplete && usage.outputUsageComplete && providerMarkedComplete;
            if (!hasInputParent
                    && usage.outputUsageComplete
                    && !usageData.containsKey("input_usage_complete")
                    && Boolean.parseBoolean(String.valueOf(usageData.getOrDefault("provider_usage_captured", true)))
                    && usesOutputOnlyVideoTokens(snapshot)) {
                usage.providerUsageCaptured = true;
            }
            usage.inputBucketsComplete =
                    Boolean.parseBoolean(String.valueOf(usageData.getOrDefault("input_token_buckets_complete", false)));
            usage.outputBucketsComplete = Boolean.parseBoolean(
                    String.valueOf(usageData.getOrDefault("output_token_buckets_complete", false)));
            return usage;
        }

        usage.hasAnyProviderUsage = ProviderUsageSupport.hasAnyProviderUsage(usageData);

        Object inputEstimate = usageData.get("input_tokens_estimate");
        Object outputEstimate = usageData.get("output_tokens_estimate");
        if (inputEstimate != null || outputEstimate != null) {
            usage.inputTokens = inputEstimate != null ? toInt(inputEstimate) : 0;
            usage.outputTokens = outputEstimate != null ? toInt(outputEstimate) : 0;
            usage.uncachedInputTokens = usage.inputTokens;
            usage.visibleOutputTokens = usage.outputTokens;
            return usage;
        }

        Object totalCharsEstimate = usageData.get("total_chars_estimate");
        if (totalCharsEstimate != null) {
            int totalTokens = BillingConstants.charsToTokens(toInt(totalCharsEstimate));
            Integer estInput = snapshot.getEstimatedInputTokens();
            Integer estOutput = snapshot.getEstimatedOutputTokens();
            if (estInput != null && estOutput != null && estInput + estOutput > 0) {
                double inputRatio = (double) estInput / (estInput + estOutput);
                usage.inputTokens = (int) Math.round(totalTokens * inputRatio);
                usage.outputTokens = totalTokens - usage.inputTokens;
            } else {
                usage.inputTokens = (int) Math.round(totalTokens * 0.7);
                usage.outputTokens = totalTokens - usage.inputTokens;
            }
            usage.uncachedInputTokens = usage.inputTokens;
            usage.visibleOutputTokens = usage.outputTokens;
        }

        return usage;
    }

    private boolean usesOutputOnlyVideoTokens(BillingSnapshot snapshot) {
        if (!"video".equalsIgnoreCase(snapshot.getModelType())
                || CharSequenceUtil.isBlank(snapshot.getBillingRuleJson())) return false;
        AiModelConfigVo frozen = new AiModelConfigVo();
        frozen.setBillingMode(BillingConstants.MODE_SKU);
        frozen.setBillingRuleJson(snapshot.getBillingRuleJson());
        BillingRule rule = billingRuleResolver.parseRule(frozen);
        if (rule == null || rule.getVideoTokenEstimate() == null || rule.getSkus() == null) return false;
        List<BillingSku> active =
                rule.getSkus().stream().filter(BillingSku::isEnabled).toList();
        return !active.isEmpty()
                && active.stream()
                        .allMatch(sku -> sku.getInputPricePerMillion() != null
                                && sku.getInputPricePerMillion().signum() == 0
                                && (sku.getCachedInputPricePerMillion() == null
                                        || sku.getCachedInputPricePerMillion().signum() == 0)
                                && (sku.getCacheWritePricePerMillion() == null
                                        || sku.getCacheWritePricePerMillion().signum() == 0)
                                && (sku.getMatch() == null
                                        || sku.getMatch().keySet().stream().noneMatch(key -> {
                                            String normalized = key.toLowerCase(java.util.Locale.ROOT);
                                            return normalized.contains("inputtoken")
                                                    || normalized.contains("totaltoken")
                                                    || normalized.contains("cached")
                                                    || normalized.contains("cachewrite");
                                        })));
    }

    private void persistTokenUsageAudit(BillingSnapshot snapshot, TokenUsage usage) {
        snapshot.setActualInputTokens(usage.inputUsageCaptured ? usage.inputTokens : null);
        snapshot.setActualOutputTokens(usage.outputUsageCaptured ? usage.outputTokens : null);
        snapshot.setActualUncachedInputTokens(usage.inputUsageCaptured ? usage.uncachedInputTokens : null);
        snapshot.setActualCachedInputTokens(usage.inputUsageCaptured ? usage.cachedInputTokens : null);
        snapshot.setActualCacheWriteInputTokens(usage.inputUsageCaptured ? usage.cacheWriteInputTokens : null);
        snapshot.setActualVisibleOutputTokens(usage.outputUsageCaptured ? usage.visibleOutputTokens : null);
        snapshot.setActualReasoningTokens(usage.outputUsageCaptured ? usage.reasoningTokens : null);
        snapshot.setProviderUsageCaptured(usage.providerUsageCaptured);
        snapshot.setHasAnyProviderUsage(usage.hasAnyProviderUsage);
        snapshot.setInputUsageComplete(usage.inputUsageComplete);
        snapshot.setOutputUsageComplete(usage.outputUsageComplete);
        snapshot.setInputTokenBucketsComplete(usage.inputUsageComplete && usage.inputBucketsComplete);
        snapshot.setOutputTokenBucketsComplete(usage.outputUsageComplete && usage.outputBucketsComplete);
    }

    private int resolveActualTotalChars(Map<String, Object> usageData, SettleRule settleRule) {
        int ratio = resolveCharToTokenRatio(settleRule);

        if (usageData == null || usageData.isEmpty()) {
            return 0;
        }

        Object totalTokens = usageData.get("total_tokens");
        if (totalTokens != null) {
            return toInt(totalTokens) * ratio;
        }
        int input = usageData.get("input_tokens") != null ? toInt(usageData.get("input_tokens")) : 0;
        int output = usageData.get("output_tokens") != null ? toInt(usageData.get("output_tokens")) : 0;
        if (input + output > 0) {
            return (input + output) * ratio;
        }

        Object totalCharsEstimate = usageData.get("total_chars_estimate");
        if (totalCharsEstimate != null) {
            return toInt(totalCharsEstimate);
        }

        return 0;
    }

    private BigDecimal calcTokenCost(
            int inputTokens, int outputTokens, BigDecimal inputPricePerMillion, BigDecimal outputPricePerMillion) {
        BigDecimal inputCost =
                new BigDecimal(inputTokens).multiply(inputPricePerMillion).divide(MILLION, 6, RoundingMode.HALF_UP);
        BigDecimal outputCost =
                new BigDecimal(outputTokens).multiply(outputPricePerMillion).divide(MILLION, 6, RoundingMode.HALF_UP);
        return inputCost.add(outputCost);
    }

    private BigDecimal calcTokenCost(
            TokenUsage usage, BillingSnapshot snapshot, BigDecimal inputPrice, BigDecimal outputPrice) {
        if (!"BUCKETED".equals(normalizeUsagePricingMode(snapshot.getUsagePricingMode()))) {
            return calcTokenCost(usage.inputTokens, usage.outputTokens, inputPrice, outputPrice);
        }
        BigDecimal cacheReadPrice = Objects.requireNonNullElse(snapshot.getCachedInputPricePerMillion(), inputPrice);
        BigDecimal cacheWritePrice = Objects.requireNonNullElse(snapshot.getCacheWritePricePerMillion(), inputPrice);
        BigDecimal reasoningPrice = Objects.requireNonNullElse(snapshot.getReasoningPricePerMillion(), outputPrice);
        BigDecimal inputCost;
        long inputBucketSum = (long) usage.uncachedInputTokens + usage.cachedInputTokens + usage.cacheWriteInputTokens;
        if (!usage.inputBucketsComplete || inputBucketSum > usage.inputTokens) {
            inputCost = calcSingleTokenCost(usage.inputTokens, maxPrice(inputPrice, cacheReadPrice, cacheWritePrice));
        } else {
            int remaining = Math.max(usage.inputTokens - (int) inputBucketSum, 0);
            inputCost = calcSingleTokenCost(usage.uncachedInputTokens, inputPrice)
                    .add(calcSingleTokenCost(usage.cachedInputTokens, cacheReadPrice))
                    .add(calcSingleTokenCost(usage.cacheWriteInputTokens, cacheWritePrice))
                    .add(calcSingleTokenCost(remaining, maxPrice(inputPrice, cacheReadPrice, cacheWritePrice)));
        }

        BigDecimal outputCost;
        long outputBucketSum = (long) usage.visibleOutputTokens + usage.reasoningTokens;
        if (!usage.outputBucketsComplete || outputBucketSum > usage.outputTokens) {
            outputCost = calcSingleTokenCost(usage.outputTokens, maxPrice(outputPrice, reasoningPrice));
        } else {
            int remaining = Math.max(usage.outputTokens - (int) outputBucketSum, 0);
            outputCost = calcSingleTokenCost(usage.visibleOutputTokens, outputPrice)
                    .add(calcSingleTokenCost(usage.reasoningTokens, reasoningPrice))
                    .add(calcSingleTokenCost(remaining, maxPrice(outputPrice, reasoningPrice)));
        }
        return inputCost.add(outputCost);
    }

    private String normalizeUsagePricingMode(String value) {
        return "BUCKETED".equalsIgnoreCase(value) ? "BUCKETED" : "AGGREGATE";
    }

    private int nonNegativeInt(Map<String, Object> data, String key, int fallback) {
        Object value = data == null ? null : data.get(key);
        return value == null ? Math.max(fallback, 0) : Math.max(toInt(value), 0);
    }

    private Object resolveSnapshotSizeForLog(BillingSnapshot snapshot) {
        if (snapshot == null || snapshot.getRequestParams() == null) {
            return null;
        }
        Object size = snapshot.getRequestParams().get("size");
        return size != null ? size : snapshot.getRequestParams().get("resolution");
    }

    private void logUnifiedPreHoldFormula(
            AiModelConfigVo modelConfig,
            BillingSnapshot snapshot,
            MeterType meterType,
            BigDecimal baseAmount,
            BigDecimal adjustedAmount) {
        BigDecimal modelMultiplier = defaultMultiplier(snapshot == null ? null : snapshot.getModelBillingMultiplier());
        BigDecimal globalMultiplier =
                defaultMultiplier(snapshot == null ? null : snapshot.getGlobalBillingMultiplier());
        BigDecimal finalMultiplier = defaultMultiplier(snapshot == null ? null : snapshot.getFinalBillingMultiplier());
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_amount_calculator_impl.20",
                meterType,
                modelConfig.getModelCode(),
                modelConfig.getModelName(),
                snapshot == null ? null : snapshot.getBillingMode(),
                snapshot == null ? null : snapshot.getSkuCode(),
                snapshot == null ? null : snapshot.getSkuName()));
        switch (meterType) {
            case TOKEN -> {
                int inputTokens = snapshot.getEstimatedInputTokens() == null ? 0 : snapshot.getEstimatedInputTokens();
                int outputTokens =
                        snapshot.getEstimatedOutputTokens() == null ? 0 : snapshot.getEstimatedOutputTokens();
                BigDecimal inputPrice = defaultDecimal(snapshot.getInputPricePerMillion());
                BigDecimal outputPrice = defaultDecimal(snapshot.getOutputPricePerMillion());
                BigDecimal inputCost = calcSingleTokenCost(inputTokens, inputPrice);
                BigDecimal outputCost = calcSingleTokenCost(outputTokens, outputPrice);
                int inputChars = snapshot.getRequestParams() != null
                        ? safeGetInt(snapshot.getRequestParams(), "inputChars", 0)
                        : 0;
                int outputChars = snapshot.getRequestParams() != null
                        ? safeGetInt(snapshot.getRequestParams(), "estimatedOutputChars", 0)
                        : 0;
                log.info(Messages.get(
                        "log.application_core.billing.service.impl.billing_amount_calculator_impl.21",
                        inputChars,
                        inputTokens));
                log.info(Messages.get(
                        "log.application_core.billing.service.impl.billing_amount_calculator_impl.22",
                        outputChars,
                        outputTokens));
                log.info(Messages.get(
                        "log.application_core.billing.service.impl.billing_amount_calculator_impl.23",
                        inputTokens,
                        inputPrice,
                        inputCost));
                log.info(Messages.get(
                        "log.application_core.billing.service.impl.billing_amount_calculator_impl.24",
                        outputTokens,
                        outputPrice,
                        outputCost));
                log.info(Messages.get(
                        "log.application_core.billing.service.impl.billing_amount_calculator_impl.25", baseAmount));
            }
            case PER_IMAGE -> {
                BigDecimal unitPrice = snapshot == null ? BigDecimal.ZERO : defaultDecimal(snapshot.getUnitPrice());
                int count = snapshot != null && snapshot.getExpectedImageCount() != null
                        ? snapshot.getExpectedImageCount()
                        : 1;
                log.info(Messages.get(
                        "log.application_core.billing.service.impl.billing_amount_calculator_impl.26",
                        unitPrice,
                        count,
                        baseAmount,
                        snapshot == null ? null : snapshot.getGenerateMode(),
                        resolveSnapshotSizeForLog(snapshot)));
            }
            case PER_SECOND -> {
                BigDecimal pps = snapshot != null && snapshot.getPricePerSecond() != null
                        ? snapshot.getPricePerSecond()
                        : BigDecimal.ZERO;
                int dur = snapshot != null && snapshot.getExpectedDurationSeconds() != null
                        ? snapshot.getExpectedDurationSeconds()
                        : 0;
                log.info(Messages.get(
                        "log.application_core.billing.service.impl.billing_amount_calculator_impl.27",
                        baseAmount,
                        pps,
                        dur,
                        resolveSnapshotSizeForLog(snapshot)));
            }
            case PER_CREDIT ->
                log.info(
                        "[billing-PER_CREDIT] baseAmount={}, creditUnitPrice={}",
                        baseAmount,
                        snapshot == null ? null : snapshot.getUnitPrice());
            case SKU_PACKAGE -> {
                log.info(Messages.get(
                        "log.application_core.billing.service.impl.billing_amount_calculator_impl.28",
                        baseAmount,
                        resolveSnapshotSizeForLog(snapshot)));
            }
            case PER_CHAR -> {
                BigDecimal unitPrice = snapshot == null ? BigDecimal.ZERO : defaultDecimal(snapshot.getUnitPrice());
                int chars = snapshot != null && snapshot.getRequestParams() != null
                        ? safeGetInt(snapshot.getRequestParams(), "chars", 0)
                        : 0;
                log.info(Messages.get(
                        "log.application_core.billing.service.impl.billing_amount_calculator_impl.29",
                        unitPrice,
                        chars,
                        baseAmount));
            }
        }
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_amount_calculator_impl.30",
                baseAmount,
                globalMultiplier,
                modelMultiplier,
                finalMultiplier,
                adjustedAmount));
    }

    private void logTextTokenSettleFormula(
            BillingSnapshot snapshot,
            BigDecimal preHoldAmount,
            BigDecimal actualBase,
            BigDecimal actualAmount,
            int inputTokens,
            int outputTokens,
            Map<String, Object> usageData) {
        BigDecimal inputPrice = defaultDecimal(snapshot.getInputPricePerMillion());
        BigDecimal outputPrice = defaultDecimal(snapshot.getOutputPricePerMillion());
        BigDecimal inputCost = calcSingleTokenCost(inputTokens, inputPrice);
        BigDecimal outputCost = calcSingleTokenCost(outputTokens, outputPrice);
        BigDecimal modelMultiplier = defaultMultiplier(snapshot.getModelBillingMultiplier());
        BigDecimal globalMultiplier = defaultMultiplier(snapshot.getGlobalBillingMultiplier());
        BigDecimal finalMultiplier = defaultMultiplier(snapshot.getFinalBillingMultiplier());
        BigDecimal rawActualAmount = actualBase.multiply(finalMultiplier);
        String usageSource = resolveUsageSource(usageData);
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_amount_calculator_impl.31",
                snapshot.getModelName(),
                snapshot.getBillingMode(),
                snapshot.getSkuCode(),
                snapshot.getSkuName(),
                usageSource));
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_amount_calculator_impl.32",
                inputTokens,
                inputPrice,
                inputTokens,
                inputPrice,
                inputCost));
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_amount_calculator_impl.33",
                outputTokens,
                outputPrice,
                outputTokens,
                outputPrice,
                outputCost));
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_amount_calculator_impl.34",
                inputCost,
                outputCost,
                actualBase));
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_amount_calculator_impl.35",
                modelMultiplier,
                globalMultiplier,
                finalMultiplier,
                modelMultiplier,
                globalMultiplier));
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_amount_calculator_impl.36",
                rawActualAmount,
                actualBase,
                finalMultiplier,
                preHoldAmount,
                actualAmount));
    }

    private void logTextFlatSettleFormula(
            BillingSnapshot snapshot,
            BigDecimal preHoldAmount,
            int actualTotalChars,
            BigDecimal actualBase,
            BigDecimal actualAmount,
            BillingSku matchedSku,
            Map<String, Object> usageData) {
        BigDecimal modelMultiplier = defaultMultiplier(snapshot.getModelBillingMultiplier());
        BigDecimal globalMultiplier = defaultMultiplier(snapshot.getGlobalBillingMultiplier());
        BigDecimal finalMultiplier = defaultMultiplier(snapshot.getFinalBillingMultiplier());
        BigDecimal rawActualAmount = actualBase.multiply(finalMultiplier);
        String usageSource = resolveUsageSource(usageData);
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_amount_calculator_impl.31",
                snapshot.getModelName(),
                snapshot.getBillingMode(),
                snapshot.getSkuCode(),
                snapshot.getSkuName(),
                usageSource));
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_amount_calculator_impl.37",
                actualTotalChars,
                matchedSku == null ? null : matchedSku.getSkuCode(),
                matchedSku == null ? null : matchedSku.getSkuName(),
                actualBase));
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_amount_calculator_impl.38", actualBase));
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_amount_calculator_impl.35",
                modelMultiplier,
                globalMultiplier,
                finalMultiplier,
                modelMultiplier,
                globalMultiplier));
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_amount_calculator_impl.36",
                rawActualAmount,
                actualBase,
                finalMultiplier,
                preHoldAmount,
                actualAmount));
    }

    private void logTextSettleFallback(
            BillingSnapshot snapshot, BigDecimal preHoldAmount, Map<String, Object> usageData, String reason) {
        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_amount_calculator_impl.39",
                snapshot == null ? null : snapshot.getModelName(),
                snapshot == null ? null : snapshot.getBillingMode(),
                snapshot == null ? null : snapshot.getSkuCode(),
                snapshot == null ? null : snapshot.getSkuName(),
                reason,
                resolveUsageSource(usageData),
                preHoldAmount));
    }

    private String resolveUsageSource(Map<String, Object> usageData) {
        if (usageData == null || usageData.isEmpty()) {
            return "EMPTY";
        }
        if (usageData.get("input_tokens") != null
                || usageData.get("output_tokens") != null
                || usageData.get("prompt_tokens") != null
                || usageData.get("completion_tokens") != null) {
            return "PROVIDER_REAL_USAGE";
        }
        if (usageData.get("input_tokens_estimate") != null || usageData.get("output_tokens_estimate") != null) {
            return "TOKEN_ESTIMATE";
        }
        if (usageData.get("total_chars_estimate") != null || usageData.get("output_chars_estimate") != null) {
            return "CHAR_ESTIMATE";
        }
        return "UNKNOWN";
    }

    private BigDecimal calcSingleTokenCost(int tokens, BigDecimal pricePerMillion) {
        return BigDecimal.valueOf(tokens).multiply(pricePerMillion).divide(MILLION, 6, RoundingMode.HALF_UP);
    }

    private BigDecimal defaultDecimal(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private BigDecimal defaultMultiplier(BigDecimal value) {
        return value == null || value.compareTo(BigDecimal.ZERO) <= 0 ? BigDecimal.ONE : value;
    }

    private void markSettleDone(BillingSnapshot snapshot, BigDecimal actualAmount, BigDecimal preHoldAmount) {
        snapshot.setActualAmount(actualAmount);
        snapshot.setRefundAmount(preHoldAmount.subtract(actualAmount));
        snapshot.setTextSettleDone(true);
    }

    private int resolveCharToTokenRatio(SettleRule settleRule) {
        if (settleRule != null && settleRule.getCharToTokenRatio() > 0) {
            return settleRule.getCharToTokenRatio();
        }
        return BillingConstants.DEFAULT_CHAR_TO_TOKEN_RATIO;
    }

    private int resolveCharToTokenRatioFromSnapshot(BillingSnapshot snapshot) {
        if (snapshot != null && snapshot.getBillingRuleJson() != null) {
            try {
                BillingRule rule = billingRuleResolver.parseRule(new AiModelConfigVo() {
                    {
                        setBillingMode(BillingConstants.MODE_SKU);
                        setBillingRuleJson(snapshot.getBillingRuleJson());
                    }
                });
                if (rule != null
                        && rule.getSettleRule() != null
                        && rule.getSettleRule().getCharToTokenRatio() > 0) {
                    return rule.getSettleRule().getCharToTokenRatio();
                }
            } catch (Exception e) {
                log.warn(
                        Messages.get("log.application_core.billing.service.impl.billing_amount_calculator_impl.40"), e);
            }
        }
        return BillingConstants.DEFAULT_CHAR_TO_TOKEN_RATIO;
    }

    private BillingSnapshot buildFixedSnapshot(AiModelConfigVo modelConfig, BigDecimal amount) {
        BillingSnapshot snapshot = new BillingSnapshot();
        snapshot.setModelId(modelConfig.getId());
        snapshot.setModelName(modelConfig.getModelName());
        snapshot.setModelType(modelConfig.getModelType());
        snapshot.setBillingMode(BillingConstants.MODE_FIXED);
        snapshot.setBillingVersion(modelConfig.getBillingVersion());
        snapshot.setPreHoldAmount(amount);
        return snapshot;
    }

    private BillingSnapshot buildSkuSnapshot(
            AiModelConfigVo modelConfig, BillingSku sku, BillingRule rule, Map<String, Object> requestParams) {
        BillingSnapshot snapshot = new BillingSnapshot();
        snapshot.setModelId(modelConfig.getId());
        snapshot.setModelName(modelConfig.getModelName());
        snapshot.setModelType(modelConfig.getModelType());
        snapshot.setBillingMode(BillingConstants.MODE_SKU);
        snapshot.setBillingVersion(modelConfig.getBillingVersion());
        snapshot.setBillingRuleJson(modelConfig.getBillingRuleJson());
        snapshot.setSkuCode(sku.getSkuCode());
        snapshot.setSkuName(sku.getSkuName());
        snapshot.setMatchedRuleConditions(sku.getMatch());
        snapshot.setRequestParams(requestParams);
        snapshot.setPreHoldAmount(sku.getPrice());
        return snapshot;
    }

    private BillingSnapshot parseSnapshot(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return JSONUtil.toBean(json, BillingSnapshot.class);
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.billing.service.impl.billing_amount_calculator_impl.41"), e);
            return null;
        }
    }

    private int toInt(Object value) {
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private int safeGetInt(Map<String, Object> params, String key, int defaultValue) {
        if (params == null) {
            return defaultValue;
        }
        Object val = params.get(key);
        if (val == null) {
            return defaultValue;
        }
        int result = toInt(val);
        return result > 0 ? result : defaultValue;
    }

    private long safeGetLong(Map<String, Object> params, String key, long defaultValue) {
        if (params == null || params.get(key) == null) return defaultValue;
        try {
            return Long.parseLong(String.valueOf(params.get(key)));
        } catch (NumberFormatException ex) {
            return defaultValue;
        }
    }

    private static int ceilDiv(int a, int b) {
        if (b <= 0) {
            return a;
        }
        return (a + b - 1) / b;
    }
}
