package cn.tolim.righthand.application.core.billing.estimate;

import cn.tolim.righthand.application.core.billing.dto.BillingInput;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;

public interface BillingEstimateStrategy {

    void enrichEstimate(BillingInput billingInput, AiModelConfigVo modelConfig);
}
