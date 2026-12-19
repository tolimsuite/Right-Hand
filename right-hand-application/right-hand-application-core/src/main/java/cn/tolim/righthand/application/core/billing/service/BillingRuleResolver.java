package cn.tolim.righthand.application.core.billing.service;

import cn.tolim.righthand.application.core.billing.model.BillingRule;
import cn.tolim.righthand.application.core.billing.model.BillingSku;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import java.util.Map;

public interface BillingRuleResolver {

    BillingRule parseRule(AiModelConfigVo modelConfig);

    BillingSku resolve(BillingRule rule, Map<String, Object> params);
}
