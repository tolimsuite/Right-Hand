package cn.tolim.righthand.application.core.billing.service;

import cn.tolim.righthand.application.core.billing.dto.BillingCalcResult;
import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import java.util.List;

public interface BillingQuoteAssembler {
    BillingQuoteVO single(String quoteType, AiModelConfigVo modelConfig, BillingCalcResult result, int quantity);

    BillingQuoteVO aggregate(String quoteType, List<BillingQuoteVO> items);

    BillingQuoteVO zero(String quoteType, String displayText);

    BillingQuoteVO asEstimated(BillingQuoteVO quote);
}
