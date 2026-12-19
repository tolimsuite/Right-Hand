package cn.tolim.righthand.application.core.rps.service;

import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.rps.dto.AssetExtractTaskVO;
import cn.tolim.righthand.application.core.rps.dto.FormMultiViewImageGenerateRequest;

public interface IFormMultiViewImageService {
    AssetExtractTaskVO generateMultiViewImage(FormMultiViewImageGenerateRequest request, Long userId);

    BillingQuoteVO quoteMultiViewImage(FormMultiViewImageGenerateRequest request, Long userId);
}
