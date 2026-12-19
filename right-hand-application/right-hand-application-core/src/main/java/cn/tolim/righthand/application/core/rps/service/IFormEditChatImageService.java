package cn.tolim.righthand.application.core.rps.service;

import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.rps.dto.AssetExtractTaskVO;
import cn.tolim.righthand.application.core.rps.dto.FormEditChatImageGenerateRequest;

public interface IFormEditChatImageService {
    AssetExtractTaskVO generateEditChatImage(FormEditChatImageGenerateRequest request, Long userId);

    BillingQuoteVO quoteEditChatImage(FormEditChatImageGenerateRequest request, Long userId);
}
