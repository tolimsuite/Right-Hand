package cn.tolim.righthand.application.core.billing.model;

import java.math.BigDecimal;
import lombok.Data;

@Data
public class CompositeVideoTokenPricing {
    private BigDecimal inputPricePerMillion;
    private BigDecimal textOutputPricePerMillion;
    private BigDecimal reasoningPricePerMillion;
    private BigDecimal videoOutputPricePerMillion;
    private BigDecimal videoTokensPerSecond;
    private Integer estimatedTextOutputTokens;
    private Integer estimatedReasoningTokens;
}
