package cn.tolim.righthand.application.core.billing.service;

import cn.tolim.righthand.application.core.billing.dto.BillingCalcResult;
import cn.tolim.righthand.application.core.billing.dto.BillingInput;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;

public interface BillingPreHoldCalculationService {
    BillingCalcResult calculate(AiModelConfigVo modelConfig, BillingInput billingInput);
}
