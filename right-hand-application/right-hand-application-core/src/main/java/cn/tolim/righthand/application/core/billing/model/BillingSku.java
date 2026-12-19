package cn.tolim.righthand.application.core.billing.model;

import java.math.BigDecimal;
import java.util.Map;
import lombok.Data;

@Data
public class BillingSku {

    private String meterType;

    private String skuCode;

    private String skuName;

    private boolean enabled;

    private int priority;

    private Map<String, Object> match;

    private BigDecimal price;

    private Long outputPixelsPerUnit;

    private BigDecimal pricePerSecond;

    private BigDecimal pricePerChar;

    private BigDecimal fixedSurcharge;

    private BigDecimal inputPricePerMillion;

    private BigDecimal imageRequestTextInputPricePerMillion;

    private BigDecimal outputPricePerMillion;

    private BigDecimal cachedInputPricePerMillion;

    private BigDecimal cacheWritePricePerMillion;

    private BigDecimal reasoningPricePerMillion;

    private InputMediaPricing inputPricing;

    private CompositeVideoTokenPricing compositeVideoTokens;

    private String remark;
}
