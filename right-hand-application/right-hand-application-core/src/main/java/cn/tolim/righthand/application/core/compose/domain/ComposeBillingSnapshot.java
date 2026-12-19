package cn.tolim.righthand.application.core.compose.domain;

import java.math.BigDecimal;
import lombok.Data;

@Data
public class ComposeBillingSnapshot {

    private String resolution;

    private String codec;

    private BigDecimal unitPriceYuan;

    private int creditRate;

    private BigDecimal profitMultiplier;

    private BigDecimal creditPerMinute;

    private long estimatedSeconds;

    private BigDecimal frozenCredits;
}
