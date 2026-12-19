package cn.tolim.righthand.application.core.storyboard.service;

import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardMultiViewGridImageGenerateRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardMultiViewGridImageGenerateVO;

public interface IStoryboardMultiViewGridImageService {
    StoryboardMultiViewGridImageGenerateVO generateMultiViewGridImage(
            StoryboardMultiViewGridImageGenerateRequest request, Long userId);

    BillingQuoteVO quoteMultiViewGridImage(StoryboardMultiViewGridImageGenerateRequest request, Long userId);
}
