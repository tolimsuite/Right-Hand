package cn.tolim.righthand.application.core.billing.service;

import cn.tolim.righthand.application.core.billing.dto.BillingQuoteRequest;
import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;

public interface BillingQuoteService {
    BillingQuoteVO quote(BillingQuoteRequest request, Long userId);
}
