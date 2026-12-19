package cn.tolim.righthand.application.core.rps.service;

import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.rps.dto.AssetExtractTaskVO;
import cn.tolim.righthand.application.core.rps.dto.RpsFormImageCreateRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsFormImageListRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsFormImageUpdateRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsFormImageUpscaleRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsSceneFormImageSplitRequest;
import cn.tolim.righthand.application.core.rps.vo.RpsAssetVO;
import cn.tolim.righthand.application.core.rps.vo.RpsFormImageDetailVO;
import cn.tolim.righthand.application.core.rps.vo.RpsSceneFormImageBatchSplitVO;
import cn.tolim.righthand.application.core.rps.vo.RpsSceneFormImageSplitVO;
import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface IRpsFormImageBusinessService {
    record ReferenceEnablePlan(Long projectId, List<String> missingNames, List<Long> imageIdsToEnable) {
        public ReferenceEnablePlan {
            missingNames = missingNames == null ? List.of() : List.copyOf(missingNames);
            imageIdsToEnable = imageIdsToEnable == null ? List.of() : List.copyOf(imageIdsToEnable);
        }
    }

    RpsAssetVO createImage(RpsFormImageCreateRequest request, Long userId);

    void deleteImage(Long imageId, Long userId);

    List<String> enableReferencesAndCollectMissing(Long projectId, Long userId, Collection<String> names);

    ReferenceEnablePlan planReferenceEnable(Long projectId, Long userId, Collection<String> names);

    void applyReferenceEnablePlan(ReferenceEnablePlan plan, Long userId);

    RpsFormImageDetailVO updateImage(RpsFormImageUpdateRequest request, Long userId);

    List<RpsFormImageDetailVO> queryImageList(RpsFormImageListRequest request, Long userId);

    AssetExtractTaskVO upscaleImage(RpsFormImageUpscaleRequest request, Long userId);

    BillingQuoteVO quoteUpscaleImage(RpsFormImageUpscaleRequest request, Long userId);

    Map<String, Object> doUpscaleImage(Long taskId, Long userId);

    RpsSceneFormImageSplitVO splitSceneImage(RpsSceneFormImageSplitRequest request, Long userId);

    RpsSceneFormImageBatchSplitVO splitSceneImageBatch(Long projectId, List<Long> sourceImageIds, Long userId);
}
