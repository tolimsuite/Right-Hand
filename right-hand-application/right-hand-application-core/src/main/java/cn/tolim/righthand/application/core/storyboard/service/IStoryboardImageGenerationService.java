package cn.tolim.righthand.application.core.storyboard.service;

import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskSlotReservation;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardImageGenerateRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardImageGenerateVO;

public interface IStoryboardImageGenerationService {
    StoryboardImageGenerateVO generateImage(StoryboardImageGenerateRequest request, Long userId);

    StoryboardImageGenerateVO generateImage(StoryboardImageGenerateRequest request, Long userId, boolean batchMode);

    StoryboardImageGenerateVO generateImage(
            StoryboardImageGenerateRequest request,
            Long userId,
            boolean batchMode,
            BatchTaskSlotReservation slotReservation);

    BillingQuoteVO quoteImage(StoryboardImageGenerateRequest request, Long userId);

    BillingQuoteVO quotePlannedImage(StoryboardImageGenerateRequest request, Long userId);

    StoryboardImageGenerateVO resumeImage(Long taskId, Long userId);

    BillingQuoteVO quoteResumeImage(Long taskId, Long userId);

    void onMediaImageTaskTerminal(Long mediaTaskId, boolean success, String ossUrl);

    void finalizeImageBatchIfDone(Long taskId);
}
