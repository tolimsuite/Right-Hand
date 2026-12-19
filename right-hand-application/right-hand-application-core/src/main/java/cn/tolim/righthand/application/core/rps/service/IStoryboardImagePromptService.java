package cn.tolim.righthand.application.core.rps.service;

import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.rps.dto.AssetExtractTaskVO;
import cn.tolim.righthand.application.core.rps.dto.StoryboardImagePromptBatchRequest;
import cn.tolim.righthand.application.core.rps.dto.StoryboardImageWithPromptRequest;
import java.util.List;
import java.util.Map;

public interface IStoryboardImagePromptService {
    AssetExtractTaskVO batchGenerateImagePrompt(
            Long projectId,
            Long episodeId,
            Long userId,
            List<Long> storyboardIds,
            String agentCode,
            String modelCode,
            Boolean overwrite,
            Map<String, Object> chainNext);

    BillingQuoteVO quoteImagePrompt(StoryboardImagePromptBatchRequest request, Long userId);

    BillingQuoteVO quoteImageWithPrompt(StoryboardImageWithPromptRequest request, Long userId);

    String doStoryboardImagePromptBatch(Long taskId, Long userId, String dispatchToken);

    AssetExtractTaskVO resumeImagePrompt(Long taskId, Long userId);

    BillingQuoteVO quoteResumeImagePrompt(Long taskId, Long userId);
}
