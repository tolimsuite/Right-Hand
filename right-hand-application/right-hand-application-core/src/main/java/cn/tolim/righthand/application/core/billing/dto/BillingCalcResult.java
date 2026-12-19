package cn.tolim.righthand.application.core.billing.dto;

import cn.tolim.righthand.application.core.billing.model.BillingSnapshot;
import java.math.BigDecimal;
import lombok.Data;

@Data
public class BillingCalcResult {

    private boolean matched;

    private String skuCode;

    private String skuName;

    private BigDecimal amount;

    private BillingSnapshot snapshot;

    private String errorMessage;

    private boolean inputMetadataPending;

    public static BillingCalcResult fixed(BigDecimal amount, BillingSnapshot snapshot) {
        BillingCalcResult r = new BillingCalcResult();
        r.setMatched(true);
        r.setAmount(amount);
        r.setSnapshot(snapshot);
        return r;
    }

    public static BillingCalcResult sku(String skuCode, String skuName, BigDecimal amount, BillingSnapshot snapshot) {
        BillingCalcResult r = new BillingCalcResult();
        r.setMatched(true);
        r.setSkuCode(skuCode);
        r.setSkuName(skuName);
        r.setAmount(amount);
        r.setSnapshot(snapshot);
        return r;
    }

    public static BillingCalcResult notMatched(String errorMessage) {
        BillingCalcResult r = new BillingCalcResult();
        r.setMatched(false);
        r.setErrorMessage(errorMessage);
        return r;
    }
}
