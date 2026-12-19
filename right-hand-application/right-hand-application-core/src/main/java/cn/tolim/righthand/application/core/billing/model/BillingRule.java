package cn.tolim.righthand.application.core.billing.model;

import java.util.List;
import lombok.Data;

@Data
public class BillingRule {
    private java.math.BigDecimal openAiWebSearchPricePerCall;

    private String priceCurrency;

    private String mode;

    private String meterType;

    private String chargeType;

    private boolean preHold;

    private String matchStrategy;

    private List<BillingParamDef> params;

    private List<BillingSku> skus;

    private SettleRule settleRule;

    private InputMediaPricing inputPricing;

    private VideoTokenEstimateRule videoTokenEstimate;
}
