package cn.tolim.righthand.application.core.media.service;

import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;

public interface MediaBillingQuoteService {
    BillingQuoteVO quoteImage(String quoteType, MediaImageGenerateRequest request, int quantity);

    BillingQuoteVO quoteText(String quoteType, MediaTextGenerateRequest request, int quantity);

    BillingQuoteVO quoteVideo(String quoteType, MediaVideoGenerateRequest request, int quantity);

    BillingQuoteVO quoteReadOnlyVideo(String quoteType, MediaVideoGenerateRequest request, int quantity);

    BillingQuoteVO quotePlannedImage(String quoteType, MediaImageGenerateRequest request, int quantity);
}
