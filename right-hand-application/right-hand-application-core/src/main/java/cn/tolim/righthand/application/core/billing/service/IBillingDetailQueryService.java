package cn.tolim.righthand.application.core.billing.service;

import cn.tolim.righthand.application.core.billing.dto.BillingDetailRequest;
import cn.tolim.righthand.application.core.billing.vo.BillingDetailGroupVO;
import cn.tolim.righthand.application.core.billing.vo.ModelBillingDetailVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import java.math.BigDecimal;

public interface IBillingDetailQueryService {
    BillingDetailGroupVO queryBillingDetail(BillingDetailRequest request);

    BigDecimal readGlobalPriceFactor();

    ModelBillingDetailVO buildModelBillingDetail(
            RightHandAiModel model, String providerName, String providerLogo, BigDecimal globalFactor);

    BigDecimal displayCostCredits(RightHandAiModel model, BigDecimal globalFactor);
}
