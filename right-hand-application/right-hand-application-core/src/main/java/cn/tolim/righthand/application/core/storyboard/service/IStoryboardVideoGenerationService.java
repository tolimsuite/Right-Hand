package cn.tolim.righthand.application.core.storyboard.service;

import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskSlotReservation;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoEdgeGenerateRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoFromImageGenerateRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoGenerateRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoGenerateVO;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoGridGenerateRequest;

public interface IStoryboardVideoGenerationService {
    StoryboardVideoGenerateVO generateVideo(StoryboardVideoGenerateRequest request, Long userId);

    StoryboardVideoGenerateVO generateVideo(StoryboardVideoGenerateRequest request, Long userId, boolean batchMode);

    StoryboardVideoGenerateVO generateVideo(
            StoryboardVideoGenerateRequest request,
            Long userId,
            boolean batchMode,
            BatchTaskSlotReservation slotReservation);

    BillingQuoteVO quoteVideo(StoryboardVideoGenerateRequest request, Long userId);

    BillingQuoteVO quotePlannedVideo(StoryboardVideoGenerateRequest request, Long userId);

    StoryboardVideoGenerateVO generateVideoFromImage(StoryboardVideoFromImageGenerateRequest request, Long userId);

    StoryboardVideoGenerateVO generateVideoFromImage(
            StoryboardVideoFromImageGenerateRequest request, Long userId, boolean batchMode);

    StoryboardVideoGenerateVO generateVideoFromImage(
            StoryboardVideoFromImageGenerateRequest request,
            Long userId,
            boolean batchMode,
            BatchTaskSlotReservation slotReservation);

    BillingQuoteVO quoteVideoFromImage(StoryboardVideoFromImageGenerateRequest request, Long userId);

    BillingQuoteVO quotePlannedVideoFromImage(StoryboardVideoFromImageGenerateRequest request, Long userId);

    StoryboardVideoGenerateVO generateVideoFromGrid(StoryboardVideoGridGenerateRequest request, Long userId);

    StoryboardVideoGenerateVO generateVideoFromGrid(
            StoryboardVideoGridGenerateRequest request, Long userId, boolean batchMode);

    StoryboardVideoGenerateVO generateVideoFromGrid(
            StoryboardVideoGridGenerateRequest request,
            Long userId,
            boolean batchMode,
            BatchTaskSlotReservation slotReservation);

    BillingQuoteVO quoteVideoFromGrid(StoryboardVideoGridGenerateRequest request, Long userId);

    BillingQuoteVO quotePlannedVideoFromGrid(StoryboardVideoGridGenerateRequest request, Long userId);

    StoryboardVideoGenerateVO generateVideoFromEdge(StoryboardVideoEdgeGenerateRequest request, Long userId);

    StoryboardVideoGenerateVO generateVideoFromEdge(
            StoryboardVideoEdgeGenerateRequest request, Long userId, boolean batchMode);

    BillingQuoteVO quoteVideoFromEdge(StoryboardVideoEdgeGenerateRequest request, Long userId);

    StoryboardVideoGenerateVO resumeVideo(Long taskId, Long userId);

    BillingQuoteVO quoteResumeVideo(Long taskId, Long userId);

    void onMediaVideoTaskTerminal(Long mediaTaskId, boolean success, String ossUrl);

    void finalizeVideoBatchIfDone(Long taskId);
}
