package cn.tolim.righthand.application.core.rps.service;

import cn.tolim.righthand.application.core.common.vo.BatchOperationResultVO;
import cn.tolim.righthand.application.core.rps.dto.RpsCreateRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsDeleteRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsFormCreateRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsFormListRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsQueryRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsUpdateFormRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsUpdateMainRequest;
import cn.tolim.righthand.application.core.rps.vo.RpsAssetVO;
import cn.tolim.righthand.application.core.rps.vo.RpsFormVO;
import java.util.List;

public interface IRpsBusinessService {

    RpsAssetVO createAsset(RpsCreateRequest request, Long userId);

    RpsAssetVO createForm(RpsFormCreateRequest request, Long userId);

    RpsAssetVO createAiForm(RpsFormCreateRequest request, Long userId);

    List<RpsAssetVO> queryAssetList(RpsQueryRequest request, Long userId);

    RpsAssetVO updateMainAsset(RpsUpdateMainRequest request, Long userId);

    RpsFormVO updateFormAsset(RpsUpdateFormRequest request, Long userId);

    void deleteAsset(RpsDeleteRequest request, Long userId);

    BatchOperationResultVO deleteAssetBatch(List<Long> ids, Long userId);

    void useForm(Long imageId, Long userId);

    void unuseForm(Long imageId, Long userId);

    BatchOperationResultVO useFormBatch(Long projectId, List<Long> imageIds, Long userId);

    BatchOperationResultVO unuseFormBatch(Long projectId, List<Long> imageIds, Long userId);

    List<RpsFormVO> queryFormList(RpsFormListRequest request, Long userId);
}
