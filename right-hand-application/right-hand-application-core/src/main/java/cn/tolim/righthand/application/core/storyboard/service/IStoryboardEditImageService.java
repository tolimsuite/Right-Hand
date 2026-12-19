package cn.tolim.righthand.application.core.storyboard.service;

import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardEditImageGenerateRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardEditImageGenerateVO;

public interface IStoryboardEditImageService {
    StoryboardEditImageGenerateVO generateEditImage(StoryboardEditImageGenerateRequest request, Long userId);

    BillingQuoteVO quoteEditImage(StoryboardEditImageGenerateRequest request, Long userId);
}
