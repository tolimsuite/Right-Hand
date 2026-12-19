package cn.tolim.righthand.application.core.billing.service;

import cn.tolim.righthand.application.core.billing.dto.BillingCalcResult;
import cn.tolim.righthand.application.core.billing.dto.BillingInput;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import java.math.BigDecimal;
import java.util.Map;

public interface BillingAmountCalculator {

    BillingCalcResult calculatePreHoldAmount(AiModelConfigVo modelConfig, BillingInput billingInput);

    BillingCalcResult calculateSettleAmount(
            BigDecimal preHoldAmount, String snapshotJson, Map<String, Object> usageData);

    BillingCalcResult calculateFailedTextSettleAmount(
            BigDecimal preHoldAmount, String snapshotJson, Map<String, Object> usageData);
}
