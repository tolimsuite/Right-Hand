package cn.tolim.righthand.application.core.billing.service;

import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import com.fasterxml.jackson.databind.JsonNode;

public interface BusinessBillingQuoteAdapter {
    boolean supports(String quoteType);

    BillingQuoteVO quote(String quoteType, JsonNode payload, Long userId);
}
