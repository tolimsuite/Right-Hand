package cn.tolim.righthand.application.core.billing.estimate;

import cn.tolim.righthand.application.core.billing.dto.BillingInput;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import org.springframework.stereotype.Component;

@Component
public class SkuPackageBillingEstimateStrategy implements BillingEstimateStrategy {

    @Override
    public void enrichEstimate(BillingInput billingInput, AiModelConfigVo modelConfig) {}
}
