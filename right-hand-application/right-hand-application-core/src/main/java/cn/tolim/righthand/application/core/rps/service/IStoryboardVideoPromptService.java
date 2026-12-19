package cn.tolim.righthand.application.core.rps.service;

import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.rps.dto.AssetExtractTaskVO;
import cn.tolim.righthand.application.core.rps.dto.StoryboardVideoPromptBatchRequest;
import cn.tolim.righthand.application.core.rps.dto.StoryboardVideoPromptImageBatchRequest;
import cn.tolim.righthand.application.core.rps.dto.StoryboardVideoWithPromptRequest;
import java.util.List;
import java.util.Map;

public interface IStoryboardVideoPromptService {
    AssetExtractTaskVO batchGenerateVideoPrompt(
            Long projectId,
            Long episodeId,
            Long userId,
            List<Long> storyboardIds,
            String agentCode,
            String modelCode,
            Boolean overwrite,
            String continuityMode,
            Long previousStoryboardId,
            Map<String, Object> chainNext);

    AssetExtractTaskVO batchGenerateVideoPromptImage(
            Long projectId,
            Long episodeId,
            Long userId,
            List<Long> storyboardIds,
            String agentCode,
            String modelCode,
            Boolean overwrite,
            String continuityMode,
            Long previousStoryboardId);

    AssetExtractTaskVO batchGenerateVideoPromptGrid(
            Long projectId,
            Long episodeId,
            Long userId,
            List<Long> storyboardIds,
            String agentCode,
            String modelCode,
            Boolean overwrite,
            String continuityMode,
            Long previousStoryboardId);

    BillingQuoteVO quoteVideoPrompt(StoryboardVideoPromptBatchRequest request, Long userId);

    BillingQuoteVO quoteVideoPromptImage(StoryboardVideoPromptImageBatchRequest request, Long userId);

    BillingQuoteVO quoteVideoPromptGrid(StoryboardVideoPromptImageBatchRequest request, Long userId);

    BillingQuoteVO quoteVideoWithPrompt(StoryboardVideoWithPromptRequest request, Long userId);

    AssetExtractTaskVO batchGenerateVideoWithPromptAuto(StoryboardVideoWithPromptRequest request, Long userId);

    String doStoryboardVideoPromptBatch(Long taskId, Long userId, String dispatchToken);

    AssetExtractTaskVO resumeVideoPrompt(Long taskId, Long userId);

    BillingQuoteVO quoteResumeVideoPrompt(Long taskId, Long userId);

    void saveManualVideoPrompt(Long storyboardId, String videoPrompt, Long userId);
}
