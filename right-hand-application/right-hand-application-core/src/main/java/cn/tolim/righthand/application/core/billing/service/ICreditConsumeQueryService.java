package cn.tolim.righthand.application.core.billing.service;

import cn.tolim.righthand.application.core.billing.dto.CreditConsumeQueryRequest;
import cn.tolim.righthand.support.result.AjaxResult;

public interface ICreditConsumeQueryService {
    AjaxResult queryConsumeDetail(CreditConsumeQueryRequest request, Long userId);
}
