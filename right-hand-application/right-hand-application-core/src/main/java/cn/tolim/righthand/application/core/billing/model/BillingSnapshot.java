package cn.tolim.righthand.application.core.billing.model;

import java.math.BigDecimal;
import java.util.Map;
import lombok.Data;

@Data
public class BillingSnapshot {
    private BigDecimal openAiWebSearchPricePerCall;
    private Integer openAiWebSearchLimit;
    private Integer actualOpenAiWebSearchCalls;

    private String settlementRecoverySource;
    private String settlementRecoveryLedgerDigest;

    private BigDecimal failedTextRefundOriginalAmount;
    private String failedTextRefundOperator;
    private String failedTextRefundTime;

    private Long modelId;

    private String modelName;

    private String modelType;

    private String meterType;

    private String billingMode;

    private Integer billingVersion;

    private Boolean isFree;

    private String payerType;

    private Long payerAdminId;

    private BigDecimal providerEstimatedCostCny;

    private BigDecimal providerActualCostCny;

    private Long providerActualCharacters;

    private BigDecimal fixedSurcharge;

    private String billingRuleJson;

    private String priceCurrency;
    private BigDecimal exchangeRateToCny;

    private String skuCode;

    private String skuName;

    private Map<String, Object> matchedRuleConditions;

    private Map<String, Object> requestParams;

    private Integer estimatedInputTokens;

    private Integer estimatedOutputTokens;

    private Integer providerOutputTokenCap;

    private Integer billingOutputTokenCeiling;

    private Integer actualInputTokens;

    private Integer actualOutputTokens;

    private Integer actualUncachedInputTokens;

    private Integer actualCachedInputTokens;

    private Integer actualCacheWriteInputTokens;

    private Integer actualVisibleOutputTokens;

    private Integer actualReasoningTokens;

    private Boolean providerUsageCaptured;

    private Boolean hasAnyProviderUsage;

    private Boolean inputUsageComplete;

    private Boolean outputUsageComplete;

    private Boolean inputTokenBucketsComplete;

    private Boolean outputTokenBucketsComplete;

    private BigDecimal inputPricePerMillion;

    private BigDecimal outputPricePerMillion;

    private BigDecimal cachedInputPricePerMillion;

    private BigDecimal cacheWritePricePerMillion;

    private BigDecimal reasoningPricePerMillion;

    private String usagePricingMode;

    private BigDecimal preHoldAmount;

    private BigDecimal actualAmount;

    private String budgetMode;

    private Long billingAuthorizationId;
    private Long billingAuthorizationRevision;

    private Long billingReservationId;
    private Long billingReservationRevision;

    private Long runtimeRunId;
    private Long runtimeStepId;
    private Long runtimeRunFencingToken;
    private Long runtimeStepFencingToken;
    private String stableStepKey;
    private Integer billingAttemptNo;

    private String logicalCallKey;
    private String requestDigest;
    private String quoteId;
    private String quoteDigest;
    private java.util.Date quoteExpiresAt;

    private BigDecimal authorizedChargeCap;

    private BigDecimal refundAmount;

    private String settleTime;

    private boolean textSettleDone;

    private BigDecimal modelBillingMultiplier;

    private BigDecimal globalBillingMultiplier;

    private BigDecimal finalBillingMultiplier;

    private BigDecimal baseAmount;
    private BigDecimal extraChargeRequired;

    private BigDecimal extraChargeActual;

    private Boolean partialExtraCharge;
    private Integer expectedImageCount;

    private Integer actualImageCount;

    private BigDecimal unitPrice;

    private Long outputPixels;
    private Long outputPixelsPerUnit;
    private Long outputBillingUnits;

    private String unitPriceType;

    private Integer settledImageCount;

    private String generateMode;
    private BigDecimal inputMediaAmount;

    private BigDecimal inputImageAmount;

    private BigDecimal inputVideoAmount;

    private BigDecimal inputImageUnitPrice;

    private Integer inputImageFreeCount;

    private BigDecimal inputVideoUnitPrice;

    private Integer billedInputImageCount;

    private Integer actualInputImageCount;

    private Integer billedInputVideoSeconds;

    private Integer actualInputVideoSeconds;

    private BigDecimal actualInputVideoExactSeconds;

    private Boolean inputVideoMinimumOutputDuration;
    private BigDecimal pricePerSecond;

    private CompositeVideoTokenPricing compositeVideoTokens;
    private BigDecimal estimatedCompositeInputAmount;
    private BigDecimal estimatedCompositeOutputAmount;
    private java.util.Map<String, Object> compositeProviderUsage;
    private String compositeUsageSource;
    private BigDecimal compositeInputAmount;
    private BigDecimal compositeTextAmount;
    private BigDecimal compositeReasoningAmount;
    private BigDecimal compositeVideoAmount;
    private Long actualMediaDurationMs;
    private BigDecimal officialVideoBillingSeconds;
    private BigDecimal compositeCalculatedCredits;
    private BigDecimal compositeAmountAboveHold;

    private Integer expectedDurationSeconds;

    private Integer actualDurationSeconds;

    private BigDecimal actualDurationExactSeconds;

    private Integer packageQuantity;
    private BigDecimal skuPackagePrice;
}
