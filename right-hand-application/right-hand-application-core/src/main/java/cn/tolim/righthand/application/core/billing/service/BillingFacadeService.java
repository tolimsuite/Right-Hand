package cn.tolim.righthand.application.core.billing.service;

import cn.tolim.righthand.application.core.billing.dto.BillingInput;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import java.util.Map;

public interface BillingFacadeService {

    void prepareBilling(RightHandMediaTask task, AiModelConfigVo modelConfig, BillingInput billingInput);

    void prepareBilling(
            RightHandMediaTask task,
            AiModelConfigVo modelConfig,
            BillingInput billingInput,
            java.math.BigDecimal authorizedPreHoldCap);

    void prepareServiceBilling(
            RightHandMediaTask task,
            cn.tolim.righthand.application.core.billing.dto.BillingCalcResult calculation,
            cn.tolim.righthand.application.core.billing.dto.BillingBudgetContext budgetContext);

    void prepareOperatorBilling(
            RightHandMediaTask task, AiModelConfigVo modelConfig, BillingInput billingInput, Long adminId);

    boolean settleBilling(RightHandMediaTask task, Map<String, Object> usageData);

    boolean refundBilling(RightHandMediaTask task);

    int retryPartialExtraCharges(int batchSize);
}
