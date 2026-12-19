package cn.tolim.righthand.application.core.storyboard.service;

import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.rps.dto.AssetExtractTaskVO;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardImageUpscaleRequest;

public interface IStoryboardImageUpscaleService {
    AssetExtractTaskVO upscaleStoryboardImage(StoryboardImageUpscaleRequest request, Long userId);

    BillingQuoteVO quoteUpscaleImage(StoryboardImageUpscaleRequest request, Long userId);
}
