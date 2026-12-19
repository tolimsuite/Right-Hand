package cn.tolim.righthand.application.core.billing.service.impl;

import cn.tolim.righthand.application.core.billing.dto.BillingCalcResult;
import cn.tolim.righthand.application.core.billing.dto.BillingInput;
import cn.tolim.righthand.application.core.billing.enums.BillingConstants;
import cn.tolim.righthand.application.core.billing.estimate.BillingEstimateResolver;
import cn.tolim.righthand.application.core.billing.service.BillingAmountCalculator;
import cn.tolim.righthand.application.core.billing.service.BillingPreHoldCalculationService;
import cn.tolim.righthand.application.core.billing.util.TextReasoningBillingResolver;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class BillingPreHoldCalculationServiceImpl implements BillingPreHoldCalculationService {
    private final BillingEstimateResolver billingEstimateResolver;
    private final BillingAmountCalculator billingAmountCalculator;

    @Override
    public BillingCalcResult calculate(AiModelConfigVo modelConfig, BillingInput billingInput) {
        TextReasoningBillingResolver.enrich(billingInput, modelConfig);
        billingEstimateResolver.enrichEstimate(billingInput, modelConfig);
        BillingCalcResult result = billingAmountCalculator.calculatePreHoldAmount(modelConfig, billingInput);
        if (result == null || !result.isMatched()) {
            return result;
        }
        BigDecimal normalized = BillingConstants.normalizeAccountAmount(result.getAmount());
        result.setInputMetadataPending(billingInput.isInputMetadataPending());
        result.setAmount(normalized);
        if (result.getSnapshot() != null) {
            result.getSnapshot().setPreHoldAmount(normalized);
        }
        return result;
    }
}
