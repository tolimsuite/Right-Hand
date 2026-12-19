package cn.tolim.righthand.application.core.billing.vo;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Map;
import lombok.Data;

@Data
public class BillingRuleItemVO implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    private String skuCode;

    private String skuName;

    private String meterType;

    private String meterTypeName;

    private Map<String, Object> matchConditions;

    private String unit;

    private String unitName;

    private Boolean estimated;

    private String resolution;

    private String generateMode;

    private Integer durationMin;

    private Integer durationMax;

    private Integer inputTokensMin;

    private Integer inputTokensMax;

    private Long outputPixelsMin;

    private Long outputPixelsMax;

    private Long outputPixelsPerUnit;

    private Integer referenceImageCountMin;

    private Integer referenceImageCountMax;

    private Integer inputVideoCountMin;

    private Integer inputVideoCountMax;

    private String audioMode;
    private BigDecimal unitPrice;

    private BigDecimal pricePerSecond;

    private BigDecimal packagePrice;

    private BigDecimal inputPricePerMillion;

    private BigDecimal outputPricePerMillion;

    private BigDecimal inputImagePrice;

    private Integer inputImageFreeCount;

    private BigDecimal inputVideoPricePerSecond;
}
