package cn.tolim.righthand.application.core.storyboard.service;

import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.rps.dto.AssetExtractTaskVO;
import cn.tolim.righthand.application.core.storyboard.dto.LipSyncRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardLipSyncBatchRequest;

public interface IStoryboardLipSyncService {

    AssetExtractTaskVO lipSync(LipSyncRequest request, Long userId);

    AssetExtractTaskVO batchLipSync(StoryboardLipSyncBatchRequest request, Long userId);

    BillingQuoteVO quoteLipSync(LipSyncRequest request, Long userId);

    BillingQuoteVO quoteBatchLipSync(StoryboardLipSyncBatchRequest request, Long userId);

    void onChildMediaTaskChanged(Long mediaTaskId);

    void reconcileParentTask(Long parentTaskId);
}
