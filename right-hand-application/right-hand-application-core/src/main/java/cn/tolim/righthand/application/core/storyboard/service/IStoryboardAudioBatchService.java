package cn.tolim.righthand.application.core.storyboard.service;

import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.rps.dto.AssetExtractTaskVO;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardAudioBatchRequest;

public interface IStoryboardAudioBatchService {

    AssetExtractTaskVO batchGenerateAudio(StoryboardAudioBatchRequest request, Long userId);

    BillingQuoteVO quoteBatchAudio(StoryboardAudioBatchRequest request, Long userId);
}
