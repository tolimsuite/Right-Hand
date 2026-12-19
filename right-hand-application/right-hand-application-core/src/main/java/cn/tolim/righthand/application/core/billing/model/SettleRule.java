package cn.tolim.righthand.application.core.billing.model;

import java.util.List;
import lombok.Data;

@Data
public class SettleRule {

    private String settleMode;

    private String usageSource;

    private int charToTokenRatio;

    private boolean allowRefund;

    private boolean allowExtraCharge;

    private String usagePricingMode;

    private List<ImageOutputPixelTier> imageOutputPixelTiers;
}
