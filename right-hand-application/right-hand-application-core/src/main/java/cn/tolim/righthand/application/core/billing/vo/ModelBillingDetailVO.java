package cn.tolim.righthand.application.core.billing.vo;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;
import lombok.Data;

@Data
public class ModelBillingDetailVO implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    private Long id;

    private String modelCode;

    private String modelName;

    private String providerName;

    @cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl
    private String providerLogo;

    private String modelType;

    private String modelTypeName;

    private String generateMode;

    private String billingMode;

    private Boolean isFree;

    private String meterType;

    private String meterTypeName;

    private String billingDesc;

    private String creditUnit;

    private String priceCurrency;

    private List<BillingColumnVO> columns;

    private List<BillingRuleItemVO> rules;

    private InputPricingVO inputPricing;
}
