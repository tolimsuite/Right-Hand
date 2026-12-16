package com.righthand.billing.service;

import com.righthand.billing.infrastructure.persistence.BillingQuoteEntity;
import com.righthand.billing.infrastructure.persistence.BillingQuoteRepository;
import com.righthand.communal.page.PageResult;
import com.righthand.model.service.ModelCatalogService;
import com.righthand.model.service.PricedModelSpec;
import com.righthand.support.error.ValidationException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class BillingQuoteService {
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_QUANTITY = 1000;
    private static final BigDecimal MAX_MULTIPLIER = new BigDecimal("100000");
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("99999999999999.9999");

    private final BillingQuoteRepository quoteRepository;
    private final ModelCatalogService modelCatalogService;
    private final BillingPricingService pricingService;
    private final Clock clock;

    public BillingQuoteService(
            BillingQuoteRepository quoteRepository,
            ModelCatalogService modelCatalogService,
            BillingPricingService pricingService,
            Clock clock) {
        this.quoteRepository = quoteRepository;
        this.modelCatalogService = modelCatalogService;
        this.pricingService = pricingService;
        this.clock = clock;
    }

    @Transactional
    public BillingQuoteView quote(long userId, String modelCode, String capability, Integer quantity) {
        int resolvedQuantity = resolveQuantity(quantity);
        PricedModelSpec model = modelCatalogService.requirePricedModel(modelCode, capability);
        Instant now = clock.instant();
        EffectiveMultiplierView effective =
                pricingService.resolveEffective(model.capability(), model.modelCode(), now);
        QuoteNumbers numbers = calculate(model.unitCost(), effective.multiplier(), resolvedQuantity);
        BillingQuoteEntity saved = quoteRepository.save(new BillingQuoteEntity(
                userId,
                model.modelId(),
                model.modelCode(),
                model.displayName(),
                model.capability(),
                resolvedQuantity,
                numbers.unitCost(),
                numbers.multiplier(),
                effective.ruleId(),
                numbers.unitPrice(),
                numbers.baseAmount(),
                numbers.multiplierAdjustment(),
                numbers.amount(),
                numbers.amount(),
                now));
        return toView(saved);
    }

    @Transactional(readOnly = true)
    public BillingQuoteView preview(
            String modelCode,
            String capability,
            Integer quantity,
            BigDecimal unitCostOverride,
            BigDecimal multiplierOverride,
            Instant effectiveAt) {
        int resolvedQuantity = resolveQuantity(quantity);
        PricedModelSpec model = modelCatalogService.requirePricedModel(modelCode, capability);
        BigDecimal unitCost = unitCostOverride == null
                ? model.unitCost()
                : requireNonNegative(unitCostOverride, "unitCostOverride");
        Instant evaluatedAt = effectiveAt == null ? clock.instant() : effectiveAt;
        BigDecimal multiplier;
        Long ruleId;
        if (multiplierOverride == null) {
            EffectiveMultiplierView effective =
                    pricingService.resolveEffective(model.capability(), model.modelCode(), evaluatedAt);
            multiplier = effective.multiplier();
            ruleId = effective.ruleId();
        } else {
            multiplier = requireValidMultiplier(multiplierOverride);
            ruleId = null;
        }
        QuoteNumbers numbers = calculate(unitCost, multiplier, resolvedQuantity);
        return new BillingQuoteView(
                null,
                null,
                null,
                model.modelId(),
                model.modelCode(),
                model.displayName(),
                model.capability(),
                resolvedQuantity,
                numbers.unitCost(),
                numbers.multiplier(),
                ruleId,
                numbers.unitPrice(),
                numbers.baseAmount(),
                numbers.multiplierAdjustment(),
                numbers.amount(),
                numbers.amount(),
                numbers.amount().signum() == 0,
                false,
                breakdown(numbers, resolvedQuantity));
    }

    @Transactional(readOnly = true)
    public PageResult<BillingQuoteView> listQuotes(
            long userId, String modelCode, int page, int size) {
        validatePage(page, size);
        PageRequest pageRequest = PageRequest.of(page, size);
        Page<BillingQuoteEntity> result = StringUtils.hasText(modelCode)
                ? quoteRepository.findByUserIdAndModelCodeOrderByIdDesc(
                        userId, modelCode.trim(), pageRequest)
                : quoteRepository.findByUserIdOrderByIdDesc(userId, pageRequest);
        return new PageResult<>(
                result.getContent().stream().map(BillingQuoteService::toView).toList(),
                page,
                size,
                result.getTotalElements());
    }

    private static int resolveQuantity(Integer quantity) {
        int resolved = quantity == null ? 1 : quantity;
        if (resolved < 1 || resolved > MAX_QUANTITY) {
            throw new ValidationException(
                    "INVALID_QUANTITY", "Quantity must be between 1 and " + MAX_QUANTITY + ".");
        }
        return resolved;
    }

    private static BigDecimal requireNonNegative(BigDecimal value, String field) {
        if (value.signum() < 0) {
            throw new ValidationException("INVALID_QUOTE_OVERRIDE", field + " must not be negative.");
        }
        return value.setScale(4, RoundingMode.HALF_UP);
    }

    private static BigDecimal requireValidMultiplier(BigDecimal multiplier) {
        if (multiplier.signum() <= 0 || multiplier.compareTo(MAX_MULTIPLIER) > 0) {
            throw new ValidationException(
                    "INVALID_MULTIPLIER", "Multiplier must be greater than 0 and at most 100000.");
        }
        return multiplier.setScale(4, RoundingMode.HALF_UP);
    }

    private static QuoteNumbers calculate(BigDecimal requestedUnitCost, BigDecimal requestedMultiplier, int quantity) {
        BigDecimal unitCost = requestedUnitCost.setScale(4, RoundingMode.HALF_UP);
        BigDecimal multiplier = requestedMultiplier.setScale(4, RoundingMode.HALF_UP);
        BigDecimal unitPrice = unitCost.multiply(multiplier).setScale(4, RoundingMode.HALF_UP);
        BigDecimal baseAmount = unitCost.multiply(BigDecimal.valueOf(quantity)).setScale(4, RoundingMode.HALF_UP);
        BigDecimal amount = unitPrice.multiply(BigDecimal.valueOf(quantity)).setScale(4, RoundingMode.HALF_UP);
        BigDecimal multiplierAdjustment = amount.subtract(baseAmount).setScale(4, RoundingMode.HALF_UP);
        if (unitPrice.compareTo(MAX_AMOUNT) > 0 || amount.compareTo(MAX_AMOUNT) > 0) {
            throw new ValidationException(
                    "QUOTE_AMOUNT_OVERFLOW", "Quoted amount exceeds the supported range.");
        }
        return new QuoteNumbers(
                unitCost, multiplier, unitPrice, baseAmount, multiplierAdjustment, amount);
    }

    private static List<BillingQuoteLineView> breakdown(QuoteNumbers numbers, int quantity) {
        BigDecimal perUnitAdjustment = numbers.unitPrice().subtract(numbers.unitCost());
        String multiplierLabel = "Price multiplier x" + numbers.multiplier().stripTrailingZeros().toPlainString();
        return List.of(
                new BillingQuoteLineView(
                        "MODEL_UNIT_COST",
                        "Model list unit cost",
                        quantity,
                        numbers.unitCost(),
                        numbers.baseAmount()),
                new BillingQuoteLineView(
                        "PRICE_MULTIPLIER",
                        multiplierLabel,
                        quantity,
                        perUnitAdjustment,
                        numbers.multiplierAdjustment()));
    }

    private static BillingQuoteView toView(BillingQuoteEntity entity) {
        QuoteNumbers numbers = new QuoteNumbers(
                entity.getUnitCost(),
                entity.getMultiplier(),
                entity.getUnitPrice(),
                entity.getBaseAmount(),
                entity.getMultiplierAdjustment(),
                entity.getAmount());
        return new BillingQuoteView(
                entity.getId(),
                entity.getUserId(),
                entity.getCreatedAt(),
                entity.getModelId(),
                entity.getModelCode(),
                entity.getModelDisplayName(),
                entity.getCapability(),
                entity.getQuantity(),
                entity.getUnitCost(),
                entity.getMultiplier(),
                entity.getMultiplierRuleId(),
                entity.getUnitPrice(),
                entity.getBaseAmount(),
                entity.getMultiplierAdjustment(),
                entity.getAmount(),
                entity.getPreHoldAmount(),
                entity.getAmount().signum() == 0,
                true,
                breakdown(numbers, entity.getQuantity()));
    }

    private static void validatePage(int page, int size) {
        if (page < 0) {
            throw new ValidationException("INVALID_PAGE", "Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationException("INVALID_PAGE_SIZE", "Page size must be between 1 and 100.");
        }
    }

    private record QuoteNumbers(
            BigDecimal unitCost,
            BigDecimal multiplier,
            BigDecimal unitPrice,
            BigDecimal baseAmount,
            BigDecimal multiplierAdjustment,
            BigDecimal amount) {
    }
}
