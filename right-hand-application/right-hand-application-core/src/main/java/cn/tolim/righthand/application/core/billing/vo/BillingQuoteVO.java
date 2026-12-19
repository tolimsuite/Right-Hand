package cn.tolim.righthand.application.core.billing.vo;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import lombok.Data;

@Data
public class BillingQuoteVO {
    private String quoteType;
    private String modelCode;
    private Boolean isFree;
    private Boolean matched;
    private String skuCode;
    private String skuName;
    private String meterType;
    private String unit;
    private String unitName;
    private Map<String, Object> matchConditions;
    private Integer quantity;
    private BigDecimal amount;
    private BigDecimal preHoldAmount;
    private Boolean determined;
    private Boolean estimated;
    private String displayText;

    private List<BillingQuoteVO> items;
}
