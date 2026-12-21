package cn.tolim.righthand.application.core.platform.service.support;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class ModelBillingRuleValidator {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Set<String> METER_TYPES =
            Set.of("TOKEN", "PER_IMAGE", "PER_SECOND", "PER_CREDIT", "SKU_PACKAGE", "PER_CHAR");
    private static final String CLIENT_MESSAGE = "计费规则无效";

    private ModelBillingRuleValidator() {}

    public static void requireCny(String currency) {
        if (StrUtil.isNotBlank(currency) && !"CNY".equalsIgnoreCase(currency.trim())) {
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.support.model_billing_rule_validator.1"));
        }
    }

    public static void validate(RightHandAiModel model) {
        if (model == null || !"SKU".equalsIgnoreCase(StrUtil.trim(model.getBillingMode()))) {
            return;
        }
        if (StrUtil.isBlank(model.getBillingRuleJson())) {
            if ("0".equals(model.getStatus())) {
                reject(
                        model,
                        null,
                        Messages.get("error.application_core.platform.service.support.model_billing_rule_validator.2"));
            }
            return;
        }
        try {
            JsonNode root = MAPPER.readTree(model.getBillingRuleJson());
            requireCny(root.path("priceCurrency").asText(null));
            String fallbackMeterType = normalizeMeterType(root.path("meterType").asText(null));
            if (fallbackMeterType == null) {
                reject(
                        model,
                        null,
                        Messages.get("error.application_core.platform.service.support.model_billing_rule_validator.3"));
            }
            JsonNode skus = root.path("skus");
            if (!skus.isArray()) {
                reject(
                        model,
                        null,
                        Messages.get("error.application_core.platform.service.support.model_billing_rule_validator.4"));
            }
            int enabledCount = 0;
            BigDecimal minimumEnabledImagePrice = null;
            for (JsonNode sku : skus) {
                if (!sku.path("enabled").asBoolean(false)) {
                    continue;
                }
                enabledCount++;
                String skuCode = sku.path("skuCode").asText(null);
                String configuredMeterType = StrUtil.trim(sku.path("meterType").asText(null));
                boolean explicitMeterType = StrUtil.isNotBlank(configuredMeterType);
                String meterType = explicitMeterType ? normalizeMeterType(configuredMeterType) : fallbackMeterType;
                if (meterType == null) {
                    reject(
                            model,
                            skuCode,
                            Messages.get(
                                    "error.application_core.platform.service.support.model_billing_rule_validator.5"));
                }
                if (!hasValidMainPrice(sku, meterType, explicitMeterType)) {
                    reject(
                            model,
                            skuCode,
                            Messages.get(
                                    "error.application_core.platform.service.support.model_billing_rule_validator.6",
                                    meterType));
                }
                JsonNode composite = sku.get("compositeVideoTokens");
                if (composite != null && !composite.isNull()) {
                    if (!"PER_SECOND".equals(meterType) || !composite.isObject())
                        reject(
                                model,
                                skuCode,
                                Messages.get(
                                        "error.application_core.platform.service.support.model_billing_rule_validator.7"));
                    for (String field : java.util.List.of(
                            "inputPricePerMillion",
                            "textOutputPricePerMillion",
                            "reasoningPricePerMillion",
                            "videoOutputPricePerMillion")) {
                        if (!nonNegative(composite.get(field)))
                            reject(
                                    model,
                                    skuCode,
                                    Messages.get(
                                            "error.application_core.platform.service.support.model_billing_rule_validator.8"));
                    }
                    if (!positive(composite.get("videoTokensPerSecond")))
                        reject(
                                model,
                                skuCode,
                                Messages.get(
                                        "error.application_core.platform.service.support.model_billing_rule_validator.9"));
                    for (String field : java.util.List.of("estimatedTextOutputTokens", "estimatedReasoningTokens")) {
                        JsonNode tokens = composite.path(field);
                        if (!tokens.isIntegralNumber() || !tokens.canConvertToInt() || tokens.intValue() < 0)
                            reject(
                                    model,
                                    skuCode,
                                    Messages.get(
                                            "error.application_core.platform.service.support.model_billing_rule_validator.10"));
                    }
                }
                if ("PER_IMAGE".equals(meterType)) {
                    BigDecimal configuredPrice = sku.path("price").decimalValue();
                    minimumEnabledImagePrice = minimumEnabledImagePrice == null
                            ? configuredPrice
                            : minimumEnabledImagePrice.min(configuredPrice);
                }
                if (sku.hasNonNull("outputPixelsPerUnit")
                        && (!"PER_IMAGE".equals(meterType)
                                || !positive(sku.get("outputPixelsPerUnit"))
                                || !sku.get("outputPixelsPerUnit").isIntegralNumber()
                                || !sku.get("outputPixelsPerUnit").canConvertToLong())) {
                    reject(
                            model,
                            skuCode,
                            Messages.get(
                                    "error.application_core.platform.service.support.model_billing_rule_validator.11"));
                }
                if (sku.hasNonNull("fixedSurcharge")
                        && (!nonNegative(sku.get("fixedSurcharge"))
                                || !("PER_CHAR".equals(meterType) || "SKU_PACKAGE".equals(meterType)))) {
                    reject(
                            model,
                            skuCode,
                            Messages.get(
                                    "error.application_core.platform.service.support.model_billing_rule_validator.12"));
                }
                for (String price : Set.of(
                        "inputPricePerMillion",
                        "imageRequestTextInputPricePerMillion",
                        "outputPricePerMillion",
                        "cachedInputPricePerMillion",
                        "cacheWritePricePerMillion",
                        "reasoningPricePerMillion")) {
                    if (sku.hasNonNull(price) && !nonNegative(sku.get(price)))
                        reject(
                                model,
                                skuCode,
                                Messages.get(
                                        "error.application_core.platform.service.support.model_billing_rule_validator.13"));
                }
            }
            if (enabledCount == 0 && "0".equals(model.getStatus())) {
                reject(
                        model,
                        null,
                        Messages.get(
                                "error.application_core.platform.service.support.model_billing_rule_validator.14"));
            }
            JsonNode tiers = root.path("settleRule").path("imageOutputPixelTiers");
            if (!tiers.isMissingNode() && !tiers.isNull()) {
                if (!"PER_IMAGE".equals(fallbackMeterType)
                        || !tiers.isArray()
                        || tiers.isEmpty()
                        || minimumEnabledImagePrice == null) {
                    reject(
                            model,
                            null,
                            Messages.get(
                                    "error.application_core.platform.service.support.model_billing_rule_validator.15"));
                }
                boolean pixelMatchedQuote = pixelQuotePricesCoverSettlement(skus, tiers, fallbackMeterType);
                long previousLimit = 0;
                for (int index = 0; index < tiers.size(); index++) {
                    JsonNode tier = tiers.get(index);
                    JsonNode limit = tier.path("maxPixels");
                    JsonNode price = tier.path("price");
                    boolean last = index == tiers.size() - 1;
                    if (!tier.isObject()
                            || !nonNegative(price)
                            || !pixelMatchedQuote && price.decimalValue().compareTo(minimumEnabledImagePrice) > 0
                            || (last
                                    ? !(limit.isNull() || limit.isMissingNode())
                                    : !limit.isIntegralNumber()
                                            || !limit.canConvertToLong()
                                            || limit.longValue() <= previousLimit)) {
                        reject(
                                model,
                                null,
                                Messages.get(
                                        "error.application_core.platform.service.support.model_billing_rule_validator.16"));
                    }
                    if (!last) previousLimit = limit.longValue();
                }
            }
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            reject(
                    model,
                    null,
                    Messages.get(
                            "error.application_core.platform.service.support.model_billing_rule_validator.17",
                            ex.getMessage()));
        }
    }

    private static boolean pixelQuotePricesCoverSettlement(JsonNode skus, JsonNode tiers, String fallbackMeterType) {
        List<JsonNode> enabled = new ArrayList<>();
        skus.forEach(sku -> {
            if (sku.path("enabled").asBoolean(false)) enabled.add(sku);
        });
        if (enabled.size() != tiers.size()) return false;
        enabled.sort(Comparator.comparingInt(sku -> sku.path("priority").asInt()));
        for (int index = 0; index < enabled.size(); index++) {
            JsonNode sku = enabled.get(index);
            JsonNode tier = tiers.get(index);
            JsonNode match = sku.path("match");
            boolean last = index == enabled.size() - 1;
            String meter = sku.path("meterType").asText(fallbackMeterType);
            if (!"PER_IMAGE".equalsIgnoreCase(meter)
                    || !match.isObject()
                    || !sku.path("price").isNumber()
                    || !tier.path("price").isNumber()
                    || sku.path("price")
                                    .decimalValue()
                                    .compareTo(tier.path("price").decimalValue())
                            < 0) {
                return false;
            }
            if (last) {
                if (!match.isEmpty()) return false;
            } else {
                JsonNode maximum = match.path("outputPixelsMax");
                if (match.size() != 1
                        || !maximum.isIntegralNumber()
                        || !maximum.canConvertToLong()
                        || maximum.longValue() != tier.path("maxPixels").longValue()) return false;
            }
        }
        return true;
    }

    private static boolean hasValidMainPrice(JsonNode sku, String meterType, boolean explicitMeterType) {
        return switch (meterType) {
            case "TOKEN" ->
                nonNegative(sku.get("inputPricePerMillion")) && nonNegative(sku.get("outputPricePerMillion"));
            case "PER_IMAGE", "PER_CREDIT", "SKU_PACKAGE" -> nonNegative(sku.get("price"));
            case "PER_SECOND" ->
                nonNegative(sku.get("pricePerSecond"))
                        || (!explicitMeterType
                                && positive(sku.get("price"))
                                && positive(sku.path("match").get("durationMax")));
            case "PER_CHAR" ->
                nonNegative(sku.get("pricePerChar")) || (!explicitMeterType && positive(sku.get("price")));
            default -> false;
        };
    }

    private static String normalizeMeterType(String raw) {
        if (StrUtil.isBlank(raw)) {
            return null;
        }
        String normalized = raw.trim().toUpperCase();
        return METER_TYPES.contains(normalized) ? normalized : null;
    }

    private static boolean positive(JsonNode node) {
        try {
            if (node == null) {
                return false;
            }
            BigDecimal value = node.isNumber() ? node.decimalValue() : new BigDecimal(node.asText());
            return value.compareTo(BigDecimal.ZERO) > 0;
        } catch (Exception ex) {
            return false;
        }
    }

    private static boolean nonNegative(JsonNode node) {
        try {
            if (node == null || node.isNull()) return false;
            BigDecimal value = node.isNumber() ? node.decimalValue() : new BigDecimal(node.asText());
            return value.signum() >= 0;
        } catch (Exception ex) {
            return false;
        }
    }

    private static void reject(RightHandAiModel model, String skuCode, String reason) {
        log.warn(Messages.get(
                "log.application_core.platform.service.support.model_billing_rule_validator.1",
                model == null ? null : model.getModelCode(),
                skuCode,
                reason));
        throw new ServiceException(CLIENT_MESSAGE);
    }
}
