package cn.tolim.righthand.application.core.billing.dto;

import java.math.BigDecimal;
import java.util.Map;
import lombok.Data;

@Data
public class BillingRulePreviewRequest {

    private String billingRuleJson;

    private Map<String, Object> testParams;

    private BigDecimal billingMultiplier;
}
