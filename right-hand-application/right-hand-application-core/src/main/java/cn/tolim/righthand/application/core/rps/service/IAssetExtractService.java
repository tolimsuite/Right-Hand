package cn.tolim.righthand.application.core.rps.service;

import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.rps.dto.AssetExtractRequest;
import cn.tolim.righthand.application.core.rps.dto.AssetExtractTaskVO;
import cn.tolim.righthand.application.core.rps.dto.CancelBatchResult;
import cn.tolim.righthand.application.core.rps.dto.FormCardImageGenerateRequest;
import cn.tolim.righthand.application.core.rps.dto.FormGenerateRequest;
import cn.tolim.righthand.application.core.rps.dto.FormImageGenerateRequest;
import cn.tolim.righthand.application.core.rps.vo.RpsAssetVO;
import java.util.List;
import java.util.Map;

public interface IAssetExtractService {
    AssetExtractTaskVO extractAssets(AssetExtractRequest request, Long userId);

    BillingQuoteVO quoteExtractAssets(AssetExtractRequest request, Long userId);

    List<RpsAssetVO> doExtract(Long taskId, Long projectId, Long episodeId, Long userId);

    List<RpsAssetVO> doExtract(Long taskId, Long projectId, Long episodeId, Long userId, String dispatchToken);

    AssetExtractTaskVO batchGenerateForm(List<Long> assetIds, Long userId, String agentCode, String modelCode);

    BillingQuoteVO quoteFormGenerate(FormGenerateRequest request, Long userId);

    Map<String, Object> estimateCost(AssetExtractRequest request, Long userId);

    AssetExtractTaskVO batchGenerateFormImage(
            List<Long> formIds, Long userId, String agentCode, String modelCode, String resolution, String aspectRatio);

    BillingQuoteVO quoteFormImage(FormImageGenerateRequest request, Long userId);

    String doFormGenerateBatch(Long taskId, Long userId, String dispatchToken);

    String doFormImageBatch(Long taskId, Long userId, String dispatchToken);

    void releaseBatchFormLocks(Long taskId, String taskType, String dispatchToken);

    AssetExtractTaskVO batchGenerateCardImage(
            List<Long> imageIds,
            Long userId,
            String agentCode,
            String modelCode,
            String resolution,
            String aspectRatio);

    BillingQuoteVO quoteCardImage(FormCardImageGenerateRequest request, Long userId);

    String doFormCardImageBatch(Long taskId, Long userId, String dispatchToken);

    AssetExtractTaskVO resumeFormBatchTask(Long taskId, Long userId);

    BillingQuoteVO quoteResumeFormBatchTask(Long taskId, Long userId);

    void cancelTask(Long taskId, Long userId);

    CancelBatchResult cancelBatchTasks(java.util.List<Long> taskIds, Long userId);

    boolean isTaskCancelled(Long taskId);

    void setCancelFlag(Long taskId);

    void releaseExtractLockForTask(Long taskId, String expectedTraceId);

    void clearCancelFlag(Long taskId, String dispatchToken);

    int reclaimZombieExtractTasks(int staleMinutes, int batchSize);

    AssetExtractTaskVO resumeExtract(Long taskId, Long userId);

    BillingQuoteVO quoteResumeExtract(Long taskId, Long userId);

    void releaseTaskSlots(Long taskId, String dispatchToken);

    void markTaskProcessing(Long taskId);

    boolean claimTaskForExecution(Long taskId, String dispatchToken);

    void touchTaskProcessing(Long taskId);

    void deactivateTaskProcessingHeartbeat(Long taskId);

    Integer getTaskQueuePosition(Long taskId);

    int resetLeaselessProcessingTasks(int batchSize, boolean clearLeasesFirst);

    int resetStartupPendingQueuedTasks(int batchSize);
}
