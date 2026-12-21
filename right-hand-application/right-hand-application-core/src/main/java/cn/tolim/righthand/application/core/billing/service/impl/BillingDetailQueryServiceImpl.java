package cn.tolim.righthand.application.core.billing.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.billing.dto.BillingDetailRequest;
import cn.tolim.righthand.application.core.billing.model.BillingRule;
import cn.tolim.righthand.application.core.billing.model.BillingSku;
import cn.tolim.righthand.application.core.billing.model.InputMediaPricing;
import cn.tolim.righthand.application.core.billing.service.BillingPriceMultiplierService;
import cn.tolim.righthand.application.core.billing.service.IBillingDetailQueryService;
import cn.tolim.righthand.application.core.billing.util.BillingSettlementPolicy;
import cn.tolim.righthand.application.core.billing.vo.BillingColumnVO;
import cn.tolim.righthand.application.core.billing.vo.BillingDetailGroupVO;
import cn.tolim.righthand.application.core.billing.vo.BillingRuleItemVO;
import cn.tolim.righthand.application.core.billing.vo.InputPricingVO;
import cn.tolim.righthand.application.core.billing.vo.ModelBillingDetailVO;
import cn.tolim.righthand.application.core.heart.HeartModelCapabilityHydrator;
import cn.tolim.righthand.application.core.model.util.BuiltInBrandIcons;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.application.core.platform.service.support.ModelBillingRuleValidator;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class BillingDetailQueryServiceImpl implements IBillingDetailQueryService {
    private static final String STATUS_NORMAL = "0";
    private static final String DEL_FLAG_NORMAL = "0";

    private static final String CREDIT_UNIT = "Credits";
    private static final String UNIT_PER_MILLION_TOKEN = "Credits/百万Token";
    private static final String UNIT_SECOND = "秒";
    private static final int DISPLAY_PRICE_SCALE = 6;

    private static final String MODEL_TYPE_TEXT = "text";
    private static final String MODEL_TYPE_IMAGE = "image";
    private static final String MODEL_TYPE_VIDEO = "video";
    private static final String MODEL_TYPE_AUDIO = "audio";

    private static final String METER_TOKEN = "TOKEN";
    private static final String METER_PER_IMAGE = "PER_IMAGE";
    private static final String METER_PER_SECOND = "PER_SECOND";
    private static final String METER_PER_CREDIT = "PER_CREDIT";
    private static final String METER_SKU_PACKAGE = "SKU_PACKAGE";
    private static final String METER_PER_CHAR = "PER_CHAR";
    private static final String METER_FIXED = "FIXED";
    private static final String METER_MIXED = "MIXED";
    private static final String METER_INVALID = "INVALID";

    private static final String BILLING_MODE_SKU = "SKU";

    private final IRightHandAiModelService aiModelService;
    private final IRightHandAiProviderService aiProviderService;
    private final BillingPriceMultiplierService billingPriceMultiplierService;
    private final HeartModelCapabilityHydrator modelCapabilities;

    @Override
    public BillingDetailGroupVO queryBillingDetail(BillingDetailRequest request) {
        String modelType = Objects.isNull(request) ? null : request.getModelType();
        String modelName = Objects.isNull(request) ? null : request.getModelName();

        BillingDetailGroupVO group = new BillingDetailGroupVO();
        group.setCreditUnit(CREDIT_UNIT);

        LambdaQueryWrapper<RightHandAiProvider> providerWrapper = Wrappers.lambdaQuery();
        providerWrapper.select(
                RightHandAiProvider::getId,
                RightHandAiProvider::getProviderCode,
                RightHandAiProvider::getProviderName,
                RightHandAiProvider::getLogoUrl);
        providerWrapper.eq(RightHandAiProvider::getStatus, STATUS_NORMAL);
        providerWrapper.eq(RightHandAiProvider::getDelFlag, DEL_FLAG_NORMAL);
        List<RightHandAiProvider> providers = aiProviderService.list(providerWrapper);
        Set<Long> availableProviderIds =
                providers.stream().map(RightHandAiProvider::getId).collect(Collectors.toSet());
        Map<Long, String> providerNameMap = providers.stream()
                .collect(Collectors.toMap(RightHandAiProvider::getId, RightHandAiProvider::getProviderName));
        Map<Long, String> providerLogoMap = providers.stream()
                .filter(p -> BuiltInBrandIcons.resolve(p.getProviderCode(), p.getLogoUrl()) != null)
                .collect(Collectors.toMap(
                        RightHandAiProvider::getId,
                        p -> BuiltInBrandIcons.resolve(p.getProviderCode(), p.getLogoUrl())));
        if (CollectionUtil.isEmpty(availableProviderIds)) {
            log.info(Messages.get("log.application_core.billing.service.impl.billing_detail_query_service_impl.1"));
            return group;
        }

        BigDecimal globalFactor = readGlobalPriceFactor();

        LambdaQueryWrapper<RightHandAiModel> modelWrapper = Wrappers.lambdaQuery();
        modelWrapper.select(
                RightHandAiModel::getId,
                RightHandAiModel::getModelCode,
                RightHandAiModel::getModelName,
                RightHandAiModel::getModelType,
                RightHandAiModel::getGenerateMode,
                RightHandAiModel::getProviderId,
                RightHandAiModel::getCostCredits,
                RightHandAiModel::getBillingMultiplier,
                RightHandAiModel::getBillingMode,
                RightHandAiModel::getBillingRuleJson,
                RightHandAiModel::getIsFree,
                RightHandAiModel::getHeartRouteKey,
                RightHandAiModel::getPriority);
        modelWrapper.eq(RightHandAiModel::getStatus, STATUS_NORMAL);
        modelWrapper.eq(RightHandAiModel::getDelFlag, DEL_FLAG_NORMAL);
        modelWrapper.in(RightHandAiModel::getProviderId, availableProviderIds);
        if (StrUtil.isNotBlank(modelType)) {
            modelWrapper.eq(RightHandAiModel::getModelType, modelType);
        }
        if (StrUtil.isNotBlank(modelName)) {
            modelWrapper.and(w -> w.like(RightHandAiModel::getModelName, modelName)
                    .or()
                    .like(RightHandAiModel::getModelCode, modelName));
        }
        modelWrapper.orderByDesc(RightHandAiModel::getPriority);
        List<RightHandAiModel> models = aiModelService.list(modelWrapper);
        if (CollectionUtil.isEmpty(models)) {
            log.info(Messages.get(
                    "log.application_core.billing.service.impl.billing_detail_query_service_impl.2",
                    modelType,
                    modelName));
            return group;
        }

        for (RightHandAiModel model : models) {
            ModelBillingDetailVO vo = buildModelDetail(
                    model,
                    providerNameMap.get(model.getProviderId()),
                    providerLogoMap.get(model.getProviderId()),
                    globalFactor);
            String type = model.getModelType();
            if (Objects.equals(MODEL_TYPE_TEXT, type)) {
                group.getLlm().add(vo);
            } else if (Objects.equals(MODEL_TYPE_IMAGE, type)) {
                group.getImage().add(vo);
            } else if (Objects.equals(MODEL_TYPE_VIDEO, type)) {
                group.getVideo().add(vo);
            } else if (Objects.equals(MODEL_TYPE_AUDIO, type)) {
                group.getVoice().add(vo);
            } else {
                log.info(Messages.get(
                        "log.application_core.billing.service.impl.billing_detail_query_service_impl.3",
                        model.getId(),
                        type));
            }
        }

        log.info(Messages.get(
                "log.application_core.billing.service.impl.billing_detail_query_service_impl.4",
                modelType,
                modelName,
                group.getLlm().size(),
                group.getImage().size(),
                group.getVideo().size(),
                group.getVoice().size()));
        return group;
    }

    @Override
    public BigDecimal readGlobalPriceFactor() {
        return billingPriceMultiplierService.getGlobalMultiplier();
    }

    @Override
    public ModelBillingDetailVO buildModelBillingDetail(
            RightHandAiModel model, String providerName, String providerLogo, BigDecimal globalFactor) {
        BigDecimal factor = resolvePositive(globalFactor);
        return buildModelDetail(model, providerName, providerLogo, factor);
    }

    @Override
    public BigDecimal displayCostCredits(RightHandAiModel model, BigDecimal globalFactor) {
        if (Boolean.TRUE.equals(model.getIsFree())) {
            return BigDecimal.ZERO;
        }
        BigDecimal modelMultiplier = resolvePositive(model.getBillingMultiplier());
        BigDecimal priceMultiplier = modelMultiplier.multiply(resolvePositive(globalFactor));
        return display(model.getCostCredits(), priceMultiplier);
    }

    private ModelBillingDetailVO buildModelDetail(
            RightHandAiModel model, String providerName, String providerLogo, BigDecimal globalFactor) {
        if (model.getCapabilities() == null) modelCapabilities.hydrate(model);
        ModelBillingDetailVO vo = new ModelBillingDetailVO();
        vo.setId(model.getId());
        vo.setModelCode(model.getModelCode());
        vo.setModelName(model.getModelName());
        vo.setProviderName(providerName);
        vo.setProviderLogo(providerLogo);
        vo.setModelType(model.getModelType());
        vo.setModelTypeName(resolveModelTypeName(model.getModelType()));
        vo.setGenerateMode(model.getGenerateMode());
        vo.setBillingMode(model.getBillingMode());
        vo.setIsFree(Boolean.TRUE.equals(model.getIsFree()));
        vo.setCreditUnit(CREDIT_UNIT);

        BigDecimal modelMultiplier = resolvePositive(model.getBillingMultiplier());
        BigDecimal priceMultiplier =
                Boolean.TRUE.equals(model.getIsFree()) ? BigDecimal.ZERO : modelMultiplier.multiply(globalFactor);

        boolean isSku = Objects.equals(BILLING_MODE_SKU, model.getBillingMode())
                && StrUtil.isNotBlank(model.getBillingRuleJson());
        if (isSku) {
            BillingRule rule = parseRuleSafely(model);
            if (Objects.nonNull(rule)) {
                ModelBillingRuleValidator.requireCny(rule.getPriceCurrency());
                vo.setPriceCurrency("CNY");
                String fallbackMeterType = StrUtil.isNotBlank(rule.getMeterType())
                        ? rule.getMeterType().toUpperCase()
                        : inferMeterType(model.getModelType());
                String meterType = resolveModelMeterType(rule, fallbackMeterType);
                vo.setMeterType(meterType);
                vo.setMeterTypeName(resolveMeterTypeName(meterType));
                vo.setBillingDesc(resolveBillingDesc(meterType, rule));
                vo.setColumns(buildColumns(meterType, rule));
                vo.setRules(buildSkuRules(rule, fallbackMeterType, priceMultiplier));
                vo.setInputPricing(buildInputPricingVo(model, rule, priceMultiplier));
                return vo;
            }
            log.info(Messages.get(
                    "log.application_core.billing.service.impl.billing_detail_query_service_impl.5", model.getId()));
        }

        buildFixedRule(vo, model, priceMultiplier);
        vo.setInputPricing(buildInputPricingVo(model, null, priceMultiplier));
        return vo;
    }

    private InputPricingVO buildInputPricingVo(RightHandAiModel model, BillingRule rule, BigDecimal priceMultiplier) {
        InputMediaPricing pricing = Objects.isNull(rule) ? null : rule.getInputPricing();
        boolean mediaModel = Objects.equals(MODEL_TYPE_IMAGE, model.getModelType())
                || Objects.equals(MODEL_TYPE_VIDEO, model.getModelType());
        if (Objects.isNull(pricing) && !mediaModel) {
            return null;
        }
        InputPricingVO vo = new InputPricingVO();
        vo.setImageSupported(Boolean.TRUE.equals(model.getSupportsImageInput()) || hasInputPricing(rule, true));
        vo.setVideoSupported(readVideoInputSupported(model.getCapabilityJson()) || hasInputPricing(rule, false));
        if (Objects.nonNull(pricing)) {
            if (Objects.nonNull(pricing.getImage())) {
                vo.setImageUnitPrice(display(pricing.getImage().getUnitPrice(), priceMultiplier));
                vo.setImageFreeCount(pricing.getImage().getFreeCount());
                vo.setImageMaxCount(pricing.getImage().getMaxCount());
            }
            if (Objects.nonNull(pricing.getVideo())) {
                vo.setVideoUnitPrice(display(pricing.getVideo().getUnitPrice(), priceMultiplier));
                vo.setVideoMaxSeconds(pricing.getVideo().getMaxSeconds());
                vo.setVideoMaxCount(pricing.getVideo().getMaxCount());
            }
        }
        fillSkuInputPricingLimits(vo, rule);
        return vo;
    }

    private void fillSkuInputPricingLimits(InputPricingVO vo, BillingRule rule) {
        if (Objects.isNull(rule) || CollectionUtil.isEmpty(rule.getSkus())) {
            return;
        }
        for (BillingSku sku : rule.getSkus()) {
            if (Objects.isNull(sku) || !sku.isEnabled() || Objects.isNull(sku.getInputPricing())) {
                continue;
            }
            InputMediaPricing skuPricing = sku.getInputPricing();
            if (Objects.nonNull(skuPricing.getImage())) {
                vo.setImageFreeCount(maxNullable(
                        vo.getImageFreeCount(), skuPricing.getImage().getFreeCount()));
                vo.setImageMaxCount(
                        maxNullable(vo.getImageMaxCount(), skuPricing.getImage().getMaxCount()));
            }
            if (Objects.nonNull(skuPricing.getVideo())) {
                vo.setVideoMaxSeconds(maxNullable(
                        vo.getVideoMaxSeconds(), skuPricing.getVideo().getMaxSeconds()));
                vo.setVideoMaxCount(
                        maxNullable(vo.getVideoMaxCount(), skuPricing.getVideo().getMaxCount()));
            }
        }
    }

    private Integer maxNullable(Integer left, Integer right) {
        if (Objects.isNull(left)) {
            return right;
        }
        if (Objects.isNull(right)) {
            return left;
        }
        return Math.max(left, right);
    }

    private boolean readVideoInputSupported(String capabilityJson) {
        if (StrUtil.isBlank(capabilityJson)) {
            return false;
        }
        try {
            JSONObject obj = JSONUtil.parseObj(capabilityJson);
            if (Boolean.TRUE.equals(obj.getBool("supportsVideoInput"))) {
                return true;
            }
            Integer maxVideos = obj.getInt("maxReferenceVideos");
            return Objects.nonNull(maxVideos) && maxVideos > 0;
        } catch (Exception e) {
            log.info(Messages.get(
                    "log.application_core.billing.service.impl.billing_detail_query_service_impl.6", e.getMessage()));
            return false;
        }
    }

    private void buildFixedRule(ModelBillingDetailVO vo, RightHandAiModel model, BigDecimal priceMultiplier) {
        String type = model.getModelType();
        vo.setMeterType(METER_FIXED);
        vo.setMeterTypeName("固定单价");
        boolean perImage = Objects.equals(MODEL_TYPE_IMAGE, type);
        vo.setBillingDesc(perImage ? "固定单价，每张按下方价格扣费" : "固定单价，每次生成按下方价格扣费");
        vo.setColumns(buildFixedColumns(perImage));

        BigDecimal unit = display(model.getCostCredits(), priceMultiplier);
        BillingRuleItemVO item = new BillingRuleItemVO();
        item.setSkuName("固定单价");
        item.setMeterType(METER_FIXED);
        item.setMeterTypeName(resolveMeterTypeName(METER_FIXED));
        fillUnitAndEstimate(item, METER_FIXED, null, model.getModelType());
        item.setUnitPrice(unit);
        List<BillingRuleItemVO> rules = new ArrayList<>();
        rules.add(item);
        vo.setRules(rules);
    }

    private List<BillingRuleItemVO> buildSkuRules(
            BillingRule rule, String fallbackMeterType, BigDecimal priceMultiplier) {
        List<BillingRuleItemVO> rules = new ArrayList<>();
        if (CollectionUtil.isEmpty(rule.getSkus())) {
            return rules;
        }
        List<BillingSku> skus = rule.getSkus().stream()
                .filter(Objects::nonNull)
                .filter(BillingSku::isEnabled)
                .sorted(Comparator.comparingInt(BillingSku::getPriority))
                .collect(Collectors.toList());
        for (BillingSku sku : skus) {
            BillingRuleItemVO item = new BillingRuleItemVO();
            item.setSkuCode(sku.getSkuCode());
            item.setSkuName(sku.getSkuName());
            String meterType = resolveSkuMeterType(sku, fallbackMeterType);
            item.setMeterType(meterType);
            item.setMeterTypeName(resolveMeterTypeName(meterType));
            item.setMatchConditions(
                    CollectionUtil.isEmpty(sku.getMatch())
                            ? new LinkedHashMap<>()
                            : new LinkedHashMap<>(sku.getMatch()));
            fillUnitAndEstimate(item, meterType, rule, null);
            fillCondition(item, sku.getMatch());
            fillSkuPrice(item, sku, meterType, priceMultiplier);
            if (Objects.equals(METER_PER_IMAGE, meterType) && sku.getOutputPixelsPerUnit() != null) {
                item.setUnitName("输出像素单位/张");
            }
            fillSkuInputPricing(item, sku, priceMultiplier);
            rules.add(item);
        }
        return rules;
    }

    private void fillUnitAndEstimate(BillingRuleItemVO item, String meterType, BillingRule rule, String modelType) {
        switch (meterType) {
            case METER_TOKEN -> {
                item.setUnit("TOKEN");
                item.setUnitName("Token");
                item.setEstimated(Boolean.TRUE);
            }
            case METER_PER_IMAGE -> {
                item.setUnit("IMAGE");
                item.setUnitName("张");
                item.setEstimated(Boolean.FALSE);
            }
            case METER_PER_SECOND -> {
                item.setUnit("SECOND");
                item.setUnitName("秒");
                item.setEstimated(
                        BillingSettlementPolicy.isEstimated(meterType, BILLING_MODE_SKU, JSONUtil.toJsonStr(rule)));
            }
            case METER_PER_CREDIT -> {
                item.setUnit("PROVIDER_CREDIT");
                item.setUnitName("供应商积分");
                item.setEstimated(Boolean.TRUE);
            }
            case METER_PER_CHAR -> {
                item.setUnit("CHAR");
                item.setUnitName("字符");
                item.setEstimated(Boolean.FALSE);
            }
            default -> {
                boolean fixedImage =
                        Objects.equals(METER_FIXED, meterType) && Objects.equals(MODEL_TYPE_IMAGE, modelType);
                item.setUnit(fixedImage ? "IMAGE" : "CALL");
                item.setUnitName(fixedImage ? "张" : "次");
                item.setEstimated(Boolean.FALSE);
            }
        }
    }

    private void fillCondition(BillingRuleItemVO item, Map<String, Object> match) {
        if (CollectionUtil.isEmpty(match)) {
            return;
        }
        Object resolution = match.get("resolution");
        if (Objects.nonNull(resolution)) {
            item.setResolution(String.valueOf(resolution));
        }
        Object genMode = match.get("generateMode");
        if (Objects.nonNull(genMode)) {
            item.setGenerateMode(String.valueOf(genMode));
        }
        item.setDurationMin(matchIntOrNull(match, "durationMin"));
        item.setDurationMax(matchIntOrNull(match, "durationMax"));
        item.setInputTokensMin(matchIntOrNull(match, "inputTokensMin"));
        item.setInputTokensMax(matchIntOrNull(match, "inputTokensMax"));
        item.setOutputPixelsMin(matchLongOrNull(match, "outputPixelsMin"));
        item.setOutputPixelsMax(matchLongOrNull(match, "outputPixelsMax"));
        item.setReferenceImageCountMin(matchIntOrNull(match, "referenceImageCountMin"));
        item.setReferenceImageCountMax(matchIntOrNull(match, "referenceImageCountMax"));
        item.setInputVideoCountMin(matchIntOrNull(match, "inputVideoCountMin"));
        item.setInputVideoCountMax(matchIntOrNull(match, "inputVideoCountMax"));
        Object audioMode = match.get("audioMode");
        if (Objects.nonNull(audioMode)) {
            item.setAudioMode(String.valueOf(audioMode));
        }
    }

    private void fillSkuPrice(BillingRuleItemVO item, BillingSku sku, String meterType, BigDecimal priceMultiplier) {
        switch (meterType) {
            case METER_TOKEN -> {
                item.setInputPricePerMillion(display(sku.getInputPricePerMillion(), priceMultiplier));
                item.setOutputPricePerMillion(display(sku.getOutputPricePerMillion(), priceMultiplier));
            }
            case METER_PER_IMAGE -> {
                item.setUnitPrice(display(sku.getPrice(), priceMultiplier));
                item.setOutputPixelsPerUnit(sku.getOutputPixelsPerUnit());
            }
            case METER_PER_SECOND -> {
                item.setPricePerSecond(
                        display(resolvePerSecondRaw(sku, StrUtil.isBlank(sku.getMeterType())), priceMultiplier));
            }
            case METER_PER_CREDIT -> item.setUnitPrice(display(sku.getPrice(), priceMultiplier));
            case METER_SKU_PACKAGE -> item.setPackagePrice(display(sku.getPrice(), priceMultiplier));
            case METER_PER_CHAR -> item.setUnitPrice(display(sku.getPricePerChar(), priceMultiplier));
            default -> item.setUnitPrice(display(sku.getPrice(), priceMultiplier));
        }
    }

    private void fillSkuInputPricing(BillingRuleItemVO item, BillingSku sku, BigDecimal priceMultiplier) {
        InputMediaPricing pricing = sku.getInputPricing();
        if (Objects.isNull(pricing)) {
            return;
        }
        if (Objects.nonNull(pricing.getImage())) {
            item.setInputImagePrice(display(pricing.getImage().getUnitPrice(), priceMultiplier));
            item.setInputImageFreeCount(pricing.getImage().getFreeCount());
        }
        if (Objects.nonNull(pricing.getVideo())) {
            item.setInputVideoPricePerSecond(display(pricing.getVideo().getUnitPrice(), priceMultiplier));
        }
    }

    private BigDecimal resolvePerSecondRaw(BillingSku sku, boolean allowLegacyFallback) {
        if (Objects.nonNull(sku.getPricePerSecond()) && sku.getPricePerSecond().compareTo(BigDecimal.ZERO) > 0) {
            return sku.getPricePerSecond();
        }
        if (!allowLegacyFallback) {
            return null;
        }
        BigDecimal total = Objects.isNull(sku.getPrice()) ? BigDecimal.ZERO : sku.getPrice();
        int maxDur = Objects.isNull(matchIntOrNull(sku.getMatch(), "durationMax"))
                ? 0
                : matchIntOrNull(sku.getMatch(), "durationMax");
        if (maxDur > 0 && total.compareTo(BigDecimal.ZERO) > 0) {
            return total.divide(BigDecimal.valueOf(maxDur), 6, RoundingMode.HALF_UP);
        }
        return total;
    }

    private List<BillingColumnVO> buildColumns(String meterType, BillingRule rule) {
        List<BillingColumnVO> cols = new ArrayList<>();
        cols.add(new BillingColumnVO("skuName", "档位", null, "text"));
        if (Objects.equals(METER_MIXED, meterType)) {
            cols.add(new BillingColumnVO("meterTypeName", "计费方式", null, "text"));
            Map<String, BillingColumnVO> mixedColumns = new LinkedHashMap<>();
            if (CollectionUtil.isNotEmpty(rule.getSkus())) {
                String fallback = StrUtil.isNotBlank(rule.getMeterType())
                        ? rule.getMeterType().toUpperCase()
                        : METER_FIXED;
                rule.getSkus().stream()
                        .filter(Objects::nonNull)
                        .filter(BillingSku::isEnabled)
                        .map(sku -> resolveSkuMeterType(sku, fallback))
                        .forEach(type -> meterColumns(type)
                                .forEach(column -> mixedColumns.putIfAbsent(column.getKey(), column)));
            }
            cols.addAll(mixedColumns.values());
        } else {
            cols.addAll(meterColumns(meterType));
        }
        if (Objects.equals(METER_PER_IMAGE, meterType) && hasOutputPixelUnitPricing(rule)) {
            cols.add(cols.size() - 1, new BillingColumnVO("outputPixelsPerUnit", "每价格单位输出像素", "像素", "number"));
            cols.set(cols.size() - 1, new BillingColumnVO("unitPrice", "像素单位价", CREDIT_UNIT, "number"));
        }
        appendInputPricingColumns(cols, rule);
        return cols;
    }

    private boolean hasOutputPixelUnitPricing(BillingRule rule) {
        return rule != null
                && CollectionUtil.isNotEmpty(rule.getSkus())
                && rule.getSkus().stream()
                        .anyMatch(sku -> sku != null
                                && sku.isEnabled()
                                && sku.getOutputPixelsPerUnit() != null
                                && sku.getOutputPixelsPerUnit() > 0);
    }

    private List<BillingColumnVO> meterColumns(String meterType) {
        List<BillingColumnVO> cols = new ArrayList<>();
        switch (meterType) {
            case METER_TOKEN -> {
                cols.add(new BillingColumnVO("inputTokensMin", "输入Token下限", null, "number"));
                cols.add(new BillingColumnVO("inputTokensMax", "输入Token上限", null, "number"));
                cols.add(new BillingColumnVO("inputPricePerMillion", "输入单价", UNIT_PER_MILLION_TOKEN, "number"));
                cols.add(new BillingColumnVO("outputPricePerMillion", "输出单价", UNIT_PER_MILLION_TOKEN, "number"));
            }
            case METER_PER_IMAGE -> {
                cols.add(new BillingColumnVO("resolution", "分辨率", null, "text"));
                cols.add(new BillingColumnVO("generateMode", "生成模式", null, "text"));
                cols.add(new BillingColumnVO("outputPixelsMin", "输出像素下限", null, "number"));
                cols.add(new BillingColumnVO("outputPixelsMax", "输出像素上限", null, "number"));
                cols.add(new BillingColumnVO("unitPrice", "每张单价", CREDIT_UNIT, "number"));
            }
            case METER_PER_SECOND -> {
                cols.add(new BillingColumnVO("resolution", "分辨率", null, "text"));
                cols.add(new BillingColumnVO("durationMin", "时长下限", UNIT_SECOND, "number"));
                cols.add(new BillingColumnVO("durationMax", "时长上限", UNIT_SECOND, "number"));
                cols.add(new BillingColumnVO("pricePerSecond", "每秒单价", CREDIT_UNIT, "number"));
            }
            case METER_PER_CREDIT -> cols.add(new BillingColumnVO("unitPrice", "每供应商积分单价", CREDIT_UNIT, "number"));
            case METER_SKU_PACKAGE -> {
                cols.add(new BillingColumnVO("resolution", "分辨率", null, "text"));
                cols.add(new BillingColumnVO("durationMin", "时长下限", UNIT_SECOND, "number"));
                cols.add(new BillingColumnVO("durationMax", "时长上限", UNIT_SECOND, "number"));
                cols.add(new BillingColumnVO("packagePrice", "整包价", CREDIT_UNIT, "number"));
            }
            case METER_PER_CHAR -> cols.add(new BillingColumnVO("unitPrice", "每字符单价", CREDIT_UNIT, "number"));
            default -> cols.add(new BillingColumnVO("unitPrice", "单价", CREDIT_UNIT, "number"));
        }
        return cols;
    }

    private void appendInputPricingColumns(List<BillingColumnVO> cols, BillingRule rule) {
        if (hasInputPricing(rule, true)) {
            cols.add(new BillingColumnVO("inputImagePrice", "输入图片单价", CREDIT_UNIT + "/张", "number"));
            cols.add(new BillingColumnVO("inputImageFreeCount", "输入图片免费张数", "张", "number"));
        }
        if (hasInputPricing(rule, false)) {
            cols.add(new BillingColumnVO("inputVideoPricePerSecond", "输入视频单价", CREDIT_UNIT + "/秒", "number"));
        }
    }

    private boolean hasInputPricing(BillingRule rule, boolean image) {
        if (Objects.isNull(rule)) {
            return false;
        }
        if (Objects.nonNull(rule.getInputPricing())
                && Objects.nonNull(
                        image
                                ? rule.getInputPricing().getImage()
                                : rule.getInputPricing().getVideo())) {
            return true;
        }
        if (CollectionUtil.isEmpty(rule.getSkus())) {
            return false;
        }
        return rule.getSkus().stream()
                .filter(Objects::nonNull)
                .filter(BillingSku::isEnabled)
                .map(BillingSku::getInputPricing)
                .filter(Objects::nonNull)
                .anyMatch(p -> Objects.nonNull(image ? p.getImage() : p.getVideo()));
    }

    private List<BillingColumnVO> buildFixedColumns(boolean perImage) {
        List<BillingColumnVO> cols = new ArrayList<>();
        cols.add(new BillingColumnVO("unitPrice", perImage ? "每张单价" : "每次单价", CREDIT_UNIT, "number"));
        return cols;
    }

    private String resolveModelTypeName(String type) {
        if (Objects.equals(MODEL_TYPE_TEXT, type)) {
            return "文本生成模型";
        }
        if (Objects.equals(MODEL_TYPE_IMAGE, type)) {
            return "图片生成模型";
        }
        if (Objects.equals(MODEL_TYPE_VIDEO, type)) {
            return "视频生成模型";
        }
        if (Objects.equals(MODEL_TYPE_AUDIO, type)) {
            return "配音模型";
        }
        return type;
    }

    private String resolveMeterTypeName(String meterType) {
        if (METER_PER_CREDIT.equals(meterType)) return "按供应商积分计费";
        return switch (meterType) {
            case METER_TOKEN -> "按Token阶梯计费";
            case METER_PER_IMAGE -> "按张计费";
            case METER_PER_SECOND -> "按秒计费";
            case METER_SKU_PACKAGE -> "按套餐计费";
            case METER_PER_CHAR -> "按字符计费";
            case METER_MIXED -> "按档位混合计费";
            case METER_INVALID -> "计费配置错误";
            default -> "固定单价";
        };
    }

    private String resolveBillingDesc(String meterType, BillingRule rule) {
        if (METER_PER_CREDIT.equals(meterType)) return "按供应商实际积分用量与配置的人民币单价计费，提交前显示估算金额";
        if (Objects.equals(METER_PER_IMAGE, meterType) && hasOutputPixelUnitPricing(rule)) {
            return "按目标输出像素向上取整计算每张价格，再按实际生成张数结算；每单位像素数及价格见下方";
        }
        if (Objects.equals(METER_PER_SECOND, meterType)
                && (hasInputPricing(rule, true) || hasInputPricing(rule, false))) {
            return "总费用由输出费用与适用的输入媒体费用组成，具体按下方场景和档位计算";
        }
        if (Objects.equals(METER_MIXED, meterType)) {
            return "不同分辨率档位可按次或按秒计费，以每条档位标注的计费方式为准";
        }
        return switch (meterType) {
            case METER_TOKEN -> "按输入 / 输出 Token 用量计费，根据输入窗口命中对应档位单价结算";
            case METER_PER_IMAGE -> "按实际生成张数计费，每张单价见下方档位";
            case METER_PER_SECOND -> "按生成时长（秒）× 对应分辨率档位的每秒单价计费";
            case METER_SKU_PACKAGE -> "按分辨率 + 时长匹配套餐整包价计费";
            case METER_PER_CHAR -> "按输入文本字符数 × 每字符单价计费";
            case METER_INVALID -> "计费配置错误，请联系管理员检查档位计费口径";
            default -> "固定单价，每次生成按下方价格扣费";
        };
    }

    private String inferMeterType(String modelType) {
        if (Objects.equals(MODEL_TYPE_TEXT, modelType)) {
            return METER_TOKEN;
        }
        if (Objects.equals(MODEL_TYPE_IMAGE, modelType)) {
            return METER_PER_IMAGE;
        }
        if (Objects.equals(MODEL_TYPE_VIDEO, modelType)) {
            return METER_SKU_PACKAGE;
        }
        return METER_FIXED;
    }

    private String resolveModelMeterType(BillingRule rule, String fallbackMeterType) {
        if (Objects.isNull(rule) || CollectionUtil.isEmpty(rule.getSkus())) {
            return fallbackMeterType;
        }
        List<String> meterTypes = rule.getSkus().stream()
                .filter(Objects::nonNull)
                .filter(BillingSku::isEnabled)
                .map(sku -> resolveSkuMeterType(sku, fallbackMeterType))
                .distinct()
                .toList();
        if (meterTypes.size() > 1) {
            return METER_MIXED;
        }
        return meterTypes.isEmpty() ? fallbackMeterType : meterTypes.get(0);
    }

    private String resolveSkuMeterType(BillingSku sku, String fallbackMeterType) {
        String configured = Objects.nonNull(sku) && StrUtil.isNotBlank(sku.getMeterType())
                ? sku.getMeterType().trim().toUpperCase()
                : null;
        if (configured != null) {
            return isSupportedMeterType(configured) ? configured : METER_INVALID;
        }
        return isSupportedMeterType(fallbackMeterType) ? fallbackMeterType : METER_INVALID;
    }

    private boolean isSupportedMeterType(String meterType) {
        return Objects.equals(METER_TOKEN, meterType)
                || Objects.equals(METER_PER_IMAGE, meterType)
                || Objects.equals(METER_PER_SECOND, meterType)
                || Objects.equals(METER_PER_CREDIT, meterType)
                || Objects.equals(METER_SKU_PACKAGE, meterType)
                || Objects.equals(METER_PER_CHAR, meterType);
    }

    private BillingRule parseRuleSafely(RightHandAiModel model) {
        try {
            return JSONUtil.toBean(model.getBillingRuleJson(), BillingRule.class);
        } catch (Exception e) {
            log.error(Messages.get(
                    "log.application_core.billing.service.impl.billing_detail_query_service_impl.7",
                    model.getId(),
                    e.getMessage()));
            return null;
        }
    }

    private BigDecimal resolvePositive(BigDecimal value) {
        if (Objects.nonNull(value) && value.compareTo(BigDecimal.ZERO) > 0) {
            return value;
        }
        return BigDecimal.ONE;
    }

    private BigDecimal display(BigDecimal raw, BigDecimal multiplier) {
        if (Objects.isNull(raw)) {
            return BigDecimal.ZERO;
        }
        return scale(raw.multiply(multiplier));
    }

    private BigDecimal scale(BigDecimal v) {
        if (Objects.isNull(v) || v.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ZERO;
        }
        return v.setScale(DISPLAY_PRICE_SCALE, RoundingMode.HALF_UP).stripTrailingZeros();
    }

    private Integer matchIntOrNull(Map<String, Object> match, String key) {
        if (CollectionUtil.isEmpty(match) || !match.containsKey(key)) {
            return null;
        }
        Object v = match.get(key);
        if (v instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.valueOf(String.valueOf(v).trim());
        } catch (NumberFormatException ignore) {
            return null;
        }
    }

    private Long matchLongOrNull(Map<String, Object> match, String key) {
        if (CollectionUtil.isEmpty(match) || !match.containsKey(key)) {
            return null;
        }
        Object value = match.get(key);
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.valueOf(String.valueOf(value).trim());
        } catch (NumberFormatException ignore) {
            return null;
        }
    }
}
