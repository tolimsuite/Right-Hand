package cn.tolim.righthand.application.core.rps.service;

import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.rps.dto.AssetExtractTaskVO;
import cn.tolim.righthand.application.core.rps.dto.StoryboardScriptBatchRequest;
import java.util.List;

public interface IStoryboardScriptService {
    AssetExtractTaskVO batchGenerateStoryboardScript(
            Long projectId,
            Long episodeId,
            Long userId,
            List<Long> requestSceneIds,
            String agentCode,
            String modelCode,
            String mode,
            Boolean overwrite);

    BillingQuoteVO quoteStoryboardScript(StoryboardScriptBatchRequest request, Long userId);

    String doStoryboardScriptBatch(Long taskId, Long userId, String dispatchToken);

    AssetExtractTaskVO resumeStoryboardScript(Long taskId, Long userId);

    BillingQuoteVO quoteResumeStoryboardScript(Long taskId, Long userId);
}
